package com.cms.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.dto.CashSettlementDtos.BankDepositSummaryDto;
import com.cms.dto.CollectPaymentRequest;
import com.cms.dto.CollectPaymentResponse;
import com.cms.dto.PaymentInstrumentDtos.BounceInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.CancelInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.ClearInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.ClearInstrumentResponse;
import com.cms.dto.PaymentInstrumentDtos.InstrumentKpiSummaryDto;
import com.cms.dto.PaymentInstrumentDtos.PaymentInstrumentSummaryDto;
import com.cms.dto.PaymentInstrumentDtos.RecordInstrumentDepositRequest;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AppUser;
import com.cms.model.CashBankDeposit;
import com.cms.model.CashSettlementBatch;
import com.cms.model.PaymentInstrument;
import com.cms.model.Student;
import com.cms.model.StudentFeeAllocation;
import com.cms.model.enums.PaymentInstrumentStatus;
import com.cms.model.enums.PaymentMode;
import com.cms.model.enums.SettlementBatchStatus;
import com.cms.repository.CashBankDepositRepository;
import com.cms.repository.CashSettlementBatchRepository;
import com.cms.repository.CashSettlementInstrumentRepository;
import com.cms.repository.PaymentInstrumentRepository;
import com.cms.repository.PaymentReceiptRepository;
import com.cms.config.PermSecurityBean;
import com.cms.util.CurrentUserResolver;

import jakarta.persistence.criteria.Predicate;

@Service
@Transactional(readOnly = true)
public class PaymentInstrumentService {

    private static final Pattern SIX_DIGIT_CHEQUE = Pattern.compile("^\\d{6}$");
    private static final long RBI_MAX_VALIDITY_DAYS = 90L;

    private final PaymentInstrumentRepository instrumentRepository;
    private final PaymentReceiptRepository receiptRepository;
    private final CashSettlementBatchRepository batchRepository;
    private final CashBankDepositRepository depositRepository;
    private final CashSettlementInstrumentRepository legacyInstrumentRepository;
    private final ApplicationNumberSequenceService numberSequenceService;
    private final CurrentUserResolver currentUserResolver;
    private final PermSecurityBean permSecurityBean;
    private final AuditLogService auditLogService;
    private final PaymentCollectionService paymentCollectionService;

    public PaymentInstrumentService(
            PaymentInstrumentRepository instrumentRepository,
            PaymentReceiptRepository receiptRepository,
            CashSettlementBatchRepository batchRepository,
            CashBankDepositRepository depositRepository,
            CashSettlementInstrumentRepository legacyInstrumentRepository,
            ApplicationNumberSequenceService numberSequenceService,
            CurrentUserResolver currentUserResolver,
            PermSecurityBean permSecurityBean,
            AuditLogService auditLogService,
            @Lazy PaymentCollectionService paymentCollectionService) {
        this.instrumentRepository = instrumentRepository;
        this.receiptRepository = receiptRepository;
        this.batchRepository = batchRepository;
        this.depositRepository = depositRepository;
        this.legacyInstrumentRepository = legacyInstrumentRepository;
        this.numberSequenceService = numberSequenceService;
        this.currentUserResolver = currentUserResolver;
        this.permSecurityBean = permSecurityBean;
        this.auditLogService = auditLogService;
        this.paymentCollectionService = paymentCollectionService;
    }

    /**
     * Records a deferred Cheque / Demand Draft submission at the fee counter.
     * Issues a provisional Acknowledgment Number (ACK-YYYY-NNNNN) ONLY —
     * does NOT post FeeInstallment rows, does NOT generate RCP-YYYY-NNNNN,
     * and does NOT create AUTO_EXCESS refunds until bank clearance.
     */
    @Transactional
    public CollectPaymentResponse recordSubmission(
            Student student,
            StudentFeeAllocation allocation,
            CollectPaymentRequest request,
            boolean isAdvance,
            Long activeOverrideId,
            BigDecimal collectibleOutstanding,
            BigDecimal totalAllocationPending) {

        validateSubmissionRequest(request);

        BigDecimal activePendingClearance = getActivePendingClearanceAmount(student.getId());
        boolean allowExcess = isAdvance && Boolean.TRUE.equals(request.allowExcess())
            && request.paymentMode() == PaymentMode.DEMAND_DRAFT
            && permSecurityBean.has("FEE_COLLECT_EXCESS");

        BigDecimal baseLimit = isAdvance ? totalAllocationPending : collectibleOutstanding;
        BigDecimal effectiveRemaining = baseLimit.subtract(activePendingClearance).max(BigDecimal.ZERO);

        if (!allowExcess) {
            if (effectiveRemaining.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException(
                    "No remaining balance available for cheque/DD submission — ₹"
                    + activePendingClearance.toPlainString() + " is already in bank clearance.");
            }
            if (request.amount().compareTo(effectiveRemaining) > 0) {
                throw new IllegalStateException(
                    "Instrument amount (₹" + request.amount().toPlainString()
                    + ") exceeds remaining collectible balance after accounting for ₹"
                    + activePendingClearance.toPlainString() + " already in clearance (available: ₹"
                    + effectiveRemaining.toPlainString() + ").");
            }
        }

        // Duplicate active instrument guard across both new payment_instruments and legacy payment_receipts
        if (instrumentRepository.existsActiveDuplicateInstrument(
                request.transactionReference(), request.instrumentBankName(), request.amount())
            || receiptRepository.existsActiveDuplicateInstrument(
                request.transactionReference(), request.instrumentBankName(), request.amount())) {
            throw new IllegalStateException(
                "An active Cheque/DD with number '" + request.transactionReference().trim()
                + "' from bank '" + request.instrumentBankName().trim() + "' for ₹"
                + request.amount().toPlainString()
                + " already exists (in clearance or cleared). Duplicate entry is blocked.");
        }

        LocalDate submittedDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();
        String ackNumber = numberSequenceService.nextInstrumentAckNumber(submittedDate);

        AppUser actor = currentUserResolver.resolveCurrentUser().orElse(null);
        String actorName = actor != null ? actor.getFullName() : currentUserResolver.resolveFullName();
        Long actorId = actor != null ? actor.getId() : null;

        String feeCategory = allocation.isHasHostelFee()
            ? "TUITION_AND_HOSTEL" : "TUITION_ONLY";

        PaymentInstrument pi = new PaymentInstrument();
        pi.setAcknowledgmentNumber(ackNumber);
        pi.setPayerType("STUDENT");
        pi.setStudentId(student.getId());
        pi.setStudentName(student.getFullName());
        pi.setRollNumber(student.getRollNumber());
        pi.setAdmissionNumber(student.getAdmissionNumber());
        pi.setProgramName(student.getProgram() != null ? student.getProgram().getName() : null);
        pi.setInstrumentType(request.paymentMode().name());
        pi.setInstrumentNumber(request.transactionReference().trim());
        pi.setBankName(request.instrumentBankName().trim());
        pi.setBranchName(request.instrumentBranch() != null && !request.instrumentBranch().isBlank()
            ? request.instrumentBranch().trim() : null);
        pi.setInstrumentDate(request.instrumentDate());
        pi.setDrawerName(request.drawerName().trim());
        pi.setAmount(request.amount());
        pi.setCollectionType(isAdvance ? "ADVANCE" : "STANDARD");
        pi.setAllowExcess(allowExcess);
        pi.setSubmittedDate(submittedDate);
        pi.setRemarks(request.remarks() != null && !request.remarks().isBlank() ? request.remarks().trim() : null);
        pi.setFeeCategory(feeCategory);
        pi.setCollectedByUserId(actorId);
        pi.setCollectedByName(actorName);
        pi.setCurrentCustodianUserId(actorId);
        pi.setCurrentCustodianName(actorName);
        pi.setIssuedUnderOverrideId(activeOverrideId);
        pi.setStatus(PaymentInstrumentStatus.RECEIVED);

        PaymentInstrument saved = instrumentRepository.save(pi);

        auditLogService.record(
            actor != null ? actor.getKeycloakUsername() : actorName,
            "STUDENT_INSTRUMENT_RECEIVED",
            "PaymentInstrument",
            String.valueOf(saved.getId()),
            "Recorded " + saved.getInstrumentType() + " #" + saved.getInstrumentNumber()
                + " (" + saved.getBankName() + ") for ₹" + saved.getAmount().toPlainString()
                + " — Student " + student.getRollNumber() + ". Issued provisional Ack " + ackNumber
                + " (fee NOT posted until bank clearance).");

        return new CollectPaymentResponse(
            null, // NO official RCP-... generated until bank clearance
            student.getId(),
            student.getFullName(),
            student.getRollNumber(),
            saved.getAmount(),
            saved.getSubmittedDate(),
            request.paymentMode(),
            saved.getInstrumentNumber(),
            saved.getRemarks(),
            "Provisional Acknowledgment " + ackNumber + " — Pending Bank Realization",
            List.of(),
            feeCategory,
            saved.getCreatedAt() != null ? saved.getCreatedAt() : Instant.now(),
            BigDecimal.ZERO,
            actorName,
            "INSTRUMENT_ACK",
            ackNumber,
            saved.getId(),
            saved.getStatus().name()
        );
    }

    /**
     * Records a Phase 2 Bank Deposit specifically for selected ACKNOWLEDGED instruments.
     * Enforces RBI 90-day stale-instrument rule and PDC date guard at deposit time.
     */
    @Transactional
    public BankDepositSummaryDto recordInstrumentDeposit(RecordInstrumentDepositRequest request) {
        AppUser actor = requireCurrentUser();
        LocalDate today = LocalDate.now();
        if (request.depositDate().isAfter(today)) {
            throw new IllegalStateException("Bank deposit date cannot be in the future.");
        }

        List<PaymentInstrument> instruments = instrumentRepository.findAllByIdInForUpdate(request.instrumentIds());
        if (instruments.size() != request.instrumentIds().size()) {
            throw new ResourceNotFoundException("One or more selected instruments were not found.");
        }

        BigDecimal chequeTotal = BigDecimal.ZERO;
        BigDecimal ddTotal = BigDecimal.ZERO;
        Set<Long> affectedBatchIds = new HashSet<>();

        for (PaymentInstrument inst : instruments) {
            if (inst.getStatus() != PaymentInstrumentStatus.ACKNOWLEDGED) {
                throw new IllegalStateException(
                    "Instrument " + inst.getAcknowledgmentNumber() + " (#" + inst.getInstrumentNumber()
                    + ") must be in ACKNOWLEDGED status before bank deposit (current: " + inst.getStatus() + ").");
            }
            if (inst.getBankDepositId() != null) {
                throw new IllegalStateException(
                    "Instrument " + inst.getAcknowledgmentNumber() + " has already been deposited in bank.");
            }
            if (request.depositDate().isBefore(inst.getInstrumentDate())) {
                throw new IllegalStateException(
                    "Bank deposit date (" + request.depositDate() + ") cannot be earlier than instrument date ("
                    + inst.getInstrumentDate() + ") for " + inst.getAcknowledgmentNumber() + ".");
            }
            long ageDays = ChronoUnit.DAYS.between(inst.getInstrumentDate(), request.depositDate());
            if (ageDays > RBI_MAX_VALIDITY_DAYS) {
                throw new IllegalStateException(
                    "Instrument " + inst.getAcknowledgmentNumber() + " (#" + inst.getInstrumentNumber()
                    + ") is stale (" + ageDays + " days old > RBI 90-day limit). Cancel/return to student instead of depositing.");
            }
            if ("DEMAND_DRAFT".equals(inst.getInstrumentType())) {
                ddTotal = ddTotal.add(inst.getAmount());
            } else {
                chequeTotal = chequeTotal.add(inst.getAmount());
            }
            if (inst.getSettlementBatchId() != null) {
                affectedBatchIds.add(inst.getSettlementBatchId());
            }
        }

        BigDecimal totalAmount = chequeTotal.add(ddTotal);
        String depositNumber = numberSequenceService.nextBankDepositNumber(request.depositDate().getYear());

        CashBankDeposit deposit = new CashBankDeposit();
        deposit.setDepositNumber(depositNumber);
        deposit.setBankName(request.bankName().trim());
        deposit.setBankAccountNumber(request.bankAccountNumber().trim());
        deposit.setDepositDate(request.depositDate());
        deposit.setDepositMode(request.depositMode().trim());
        deposit.setDepositType("INSTRUMENT");
        deposit.setChallanNumber(request.challanNumber().trim());
        deposit.setUtrReference(request.utrReference() != null && !request.utrReference().isBlank()
            ? request.utrReference().trim() : null);
        deposit.setTotalCashAmount(BigDecimal.ZERO);
        deposit.setTotalChequeAmount(chequeTotal);
        deposit.setTotalDdAmount(ddTotal);
        deposit.setTotalAmount(totalAmount);
        deposit.setRemarks(request.remarks() != null && !request.remarks().isBlank() ? request.remarks().trim() : null);
        deposit.setDepositedByUserId(actor.getId());
        deposit.setDepositedByName(actor.getFullName());

        CashBankDeposit savedDeposit = depositRepository.save(deposit);

        for (PaymentInstrument inst : instruments) {
            inst.setBankDepositId(savedDeposit.getId());
            inst.setStatus(PaymentInstrumentStatus.BANK_DEPOSITED);
        }
        instrumentRepository.saveAll(instruments);

        // Auto-transition any parent settlement batch to BANK_DEPOSITED when all cash + instruments are deposited
        for (Long batchId : affectedBatchIds) {
            batchRepository.findByIdForUpdate(batchId).ifPresent(batch -> {
                if (batch.getStatus() == SettlementBatchStatus.SETTLED) {
                    boolean cashDeposited = batch.getTotalCashAmount().compareTo(BigDecimal.ZERO) <= 0
                        || batch.getBankDepositId() != null;
                    boolean allNewInstDeposited = instrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId)
                        .stream().allMatch(i -> i.getBankDepositId() != null
                            || i.getStatus() == PaymentInstrumentStatus.CANCELLED_RETURNED);
                    boolean allLegacyInstDeposited = legacyInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId)
                        .stream().allMatch(i -> i.getBankDepositId() != null);
                    if (cashDeposited && allNewInstDeposited && allLegacyInstDeposited) {
                        batch.setStatus(SettlementBatchStatus.BANK_DEPOSITED);
                        batchRepository.save(batch);
                    }
                }
            });
        }

        auditLogService.record(
            actor.getKeycloakUsername(),
            "INSTRUMENT_BANK_DEPOSIT_RECORDED",
            "CashBankDeposit",
            String.valueOf(savedDeposit.getId()),
            "Recorded instrument bank deposit " + depositNumber + " for " + instruments.size()
                + " instrument(s) totaling ₹" + totalAmount.toPlainString() + " at " + savedDeposit.getBankName());

        List<String> batchNumbers = affectedBatchIds.isEmpty()
            ? List.of()
            : batchRepository.findAllById(affectedBatchIds).stream()
                .map(CashSettlementBatch::getSettlementNumber).toList();

        return new BankDepositSummaryDto(
            savedDeposit.getId(),
            savedDeposit.getDepositNumber(),
            savedDeposit.getDepositType(),
            savedDeposit.getBankName(),
            savedDeposit.getBankAccountNumber(),
            savedDeposit.getDepositDate(),
            savedDeposit.getDepositMode(),
            savedDeposit.getChallanNumber(),
            savedDeposit.getUtrReference(),
            savedDeposit.getTotalCashAmount(),
            savedDeposit.getTotalChequeAmount(),
            savedDeposit.getTotalDdAmount(),
            savedDeposit.getTotalAmount(),
            BigDecimal.ZERO,
            savedDeposit.getCounterfoilUrl(),
            savedDeposit.getRemarks(),
            savedDeposit.getDepositedByName(),
            savedDeposit.getCreatedAt(),
            batchNumbers.size(),
            instruments.size(),
            batchNumbers
        );
    }

    /**
     * Marks a BANK_DEPOSITED instrument as CLEARED with Bank Value Date.
     * Atomically invokes PaymentCollectionService.realizeClearedInstrument(...) to
     * post FeeInstallment rows and generate the official RCP-YYYY-NNNNN receipt.
     */
    @Transactional
    public ClearInstrumentResponse clearInstrument(Long instrumentId, ClearInstrumentRequest request) {
        AppUser actor = requireCurrentUser();
        PaymentInstrument inst = instrumentRepository.findByIdForUpdate(instrumentId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment instrument not found: " + instrumentId));

        if (inst.getStatus() != PaymentInstrumentStatus.BANK_DEPOSITED) {
            throw new IllegalStateException(
                "Only BANK_DEPOSITED instruments can be marked CLEARED (current status: " + inst.getStatus() + ").");
        }
        assertFourEyes(inst, actor, "clear");

        LocalDate valueDate = request.bankValueDate();
        LocalDate today = LocalDate.now();
        if (valueDate == null) {
            throw new IllegalStateException("Bank value date is mandatory to mark an instrument cleared.");
        }
        if (valueDate.isAfter(today)) {
            throw new IllegalStateException("Bank value date cannot be in the future.");
        }
        if (valueDate.isBefore(inst.getInstrumentDate())) {
            throw new IllegalStateException(
                "Bank value date (" + valueDate + ") cannot be earlier than instrument date (" + inst.getInstrumentDate() + ").");
        }
        if (inst.getBankDepositId() != null) {
            CashBankDeposit deposit = depositRepository.findById(inst.getBankDepositId()).orElse(null);
            if (deposit != null && valueDate.isBefore(deposit.getDepositDate())) {
                throw new IllegalStateException(
                    "Bank value date (" + valueDate + ") cannot be earlier than bank deposit date ("
                    + deposit.getDepositDate() + ").");
            }
        } else if (valueDate.isBefore(inst.getSubmittedDate())) {
            throw new IllegalStateException(
                "Bank value date (" + valueDate + ") cannot be earlier than submission date (" + inst.getSubmittedDate() + ").");
        }

        // RBI 90-day clearing grace: allow genuine Day 91+ bank credits with mandatory audit note
        long daysSinceInstrument = ChronoUnit.DAYS.between(inst.getInstrumentDate(), valueDate);
        if (daysSinceInstrument > RBI_MAX_VALIDITY_DAYS
                && (request.remarks() == null || request.remarks().isBlank())) {
            throw new IllegalStateException(
                "Bank value date is " + daysSinceInstrument + " days after instrument date (> RBI 90-day window). "
                + "Please enter an audit note in Remarks confirming bank clearing delay.");
        }

        // Atomic realization: allocates FeeInstallment rows + generates official RCP-YYYY-NNNNN
        PaymentCollectionService.RealizedInstrumentResult realized =
            paymentCollectionService.realizeClearedInstrument(inst, valueDate);

        inst.setStatus(PaymentInstrumentStatus.CLEARED);
        inst.setReceiptId(realized.receipt().getId());
        inst.setReceiptNumber(realized.receipt().getReceiptNumber());
        inst.setClearedAt(Instant.now());
        inst.setClearedByUserId(actor.getId());
        inst.setClearedByName(actor.getFullName());
        inst.setBankValueDate(valueDate);
        inst.setClearanceRemarks(request.remarks() != null && !request.remarks().isBlank() ? request.remarks().trim() : null);

        PaymentInstrument saved = instrumentRepository.save(inst);

        auditLogService.record(
            actor.getKeycloakUsername(),
            "STUDENT_INSTRUMENT_CLEARED_RECEIPT_ISSUED",
            "PaymentInstrument",
            String.valueOf(saved.getId()),
            "Cleared " + saved.getInstrumentType() + " #" + saved.getInstrumentNumber()
                + " (" + saved.getAcknowledgmentNumber() + ") for ₹" + saved.getAmount().toPlainString()
                + " with Bank Value Date " + valueDate + ". Issued Official Receipt " + saved.getReceiptNumber() + ".");

        return new ClearInstrumentResponse(toSummaryDto(saved), realized.response());
    }

    /**
     * Marks a BANK_DEPOSITED instrument as BOUNCED (Dishonoured).
     * ZERO REVERSAL: no FeeInstallment, PaymentReceipt, or FeeRefund ever existed!
     */
    @Transactional
    public PaymentInstrumentSummaryDto bounceInstrument(Long instrumentId, BounceInstrumentRequest request) {
        AppUser actor = requireCurrentUser();
        PaymentInstrument inst = instrumentRepository.findByIdForUpdate(instrumentId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment instrument not found: " + instrumentId));

        if (inst.getStatus() != PaymentInstrumentStatus.BANK_DEPOSITED) {
            throw new IllegalStateException(
                "Only BANK_DEPOSITED instruments can be marked BOUNCED (current status: " + inst.getStatus() + ").");
        }
        assertFourEyes(inst, actor, "bounce");

        inst.setStatus(PaymentInstrumentStatus.BOUNCED);
        inst.setBouncedAt(Instant.now());
        inst.setBouncedByUserId(actor.getId());
        inst.setBouncedByName(actor.getFullName());
        inst.setBounceReasonCode(request.bounceReasonCode().name());
        inst.setBounceRemarks(request.bounceRemarks().trim());
        inst.setBankReturnMemoRef(request.bankReturnMemoRef().trim());

        PaymentInstrument saved = instrumentRepository.save(inst);

        auditLogService.record(
            actor.getKeycloakUsername(),
            "STUDENT_INSTRUMENT_BOUNCED",
            "PaymentInstrument",
            String.valueOf(saved.getId()),
            "Marked " + saved.getInstrumentType() + " #" + saved.getInstrumentNumber()
                + " (" + saved.getAcknowledgmentNumber() + ") BOUNCED (" + request.bounceReasonCode().name()
                + ", Memo: " + request.bankReturnMemoRef().trim()
                + "). Zero fee reversal required; student balance remains untouched.");

        return toSummaryDto(saved);
    }

    /**
     * Cancels or returns an instrument before bank deposit (RECEIVED or ACKNOWLEDGED).
     */
    @Transactional
    public PaymentInstrumentSummaryDto cancelOrReturnInstrument(Long instrumentId, CancelInstrumentRequest request) {
        AppUser actor = requireCurrentUser();
        PaymentInstrument inst = instrumentRepository.findByIdForUpdate(instrumentId)
            .orElseThrow(() -> new ResourceNotFoundException("Payment instrument not found: " + instrumentId));

        if (!inst.getStatus().isCancellable()) {
            throw new IllegalStateException(
                "Instrument " + inst.getAcknowledgmentNumber()
                + " can only be cancelled/returned while RECEIVED or ACKNOWLEDGED (current: " + inst.getStatus() + ").");
        }

        boolean isAccountsOrAdmin = permSecurityBean.has("CASH_SETTLEMENT_BANK_DEPOSIT")
            || permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE");
        if (inst.getStatus() == PaymentInstrumentStatus.ACKNOWLEDGED && !isAccountsOrAdmin) {
            throw new IllegalStateException("Only Accounts or Admin can cancel/return an ACKNOWLEDGED instrument.");
        }
        if (inst.getStatus() == PaymentInstrumentStatus.RECEIVED
                && !isAccountsOrAdmin
                && !actor.getId().equals(inst.getCurrentCustodianUserId())) {
            throw new IllegalStateException("Only the current custodian, Accounts, or Admin can cancel this instrument.");
        }

        inst.setStatus(PaymentInstrumentStatus.CANCELLED_RETURNED);
        inst.setCancelledAt(Instant.now());
        inst.setCancelledByName(actor.getFullName());
        inst.setCancellationReason(request.reason().trim());

        PaymentInstrument saved = instrumentRepository.save(inst);

        auditLogService.record(
            actor.getKeycloakUsername(),
            "STUDENT_INSTRUMENT_CANCELLED_RETURNED",
            "PaymentInstrument",
            String.valueOf(saved.getId()),
            "Cancelled/returned " + saved.getInstrumentType() + " #" + saved.getInstrumentNumber()
                + " (" + saved.getAcknowledgmentNumber() + ") before bank deposit. Reason: " + request.reason().trim());

        return toSummaryDto(saved);
    }

    public Page<PaymentInstrumentSummaryDto> listInstruments(
            String search,
            String status,
            String instrumentType,
            LocalDate fromDate,
            LocalDate toDate,
            boolean mineOnly,
            Pageable pageable) {

        AppUser currentUser = mineOnly ? requireCurrentUser() : null;

        Specification<PaymentInstrument> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (mineOnly && currentUser != null) {
                predicates.add(cb.or(
                    cb.equal(root.get("collectedByUserId"), currentUser.getId()),
                    cb.equal(root.get("currentCustodianUserId"), currentUser.getId())
                ));
            }
            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                if ("ACTIVE".equalsIgnoreCase(status)) {
                    predicates.add(root.get("status").in(PaymentInstrumentStatus.ACTIVE_IN_CLEARANCE));
                } else {
                    try {
                        predicates.add(cb.equal(root.get("status"), PaymentInstrumentStatus.valueOf(status.trim().toUpperCase())));
                    } catch (IllegalArgumentException ignored) {
                        // ignore invalid filter
                    }
                }
            }
            if (instrumentType != null && !instrumentType.isBlank() && !"ALL".equalsIgnoreCase(instrumentType)) {
                predicates.add(cb.equal(root.get("instrumentType"), instrumentType.trim().toUpperCase()));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("submittedDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("submittedDate"), toDate));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("acknowledgmentNumber")), pattern),
                    cb.like(cb.lower(root.get("instrumentNumber")), pattern),
                    cb.like(cb.lower(root.get("bankName")), pattern),
                    cb.like(cb.lower(root.get("drawerName")), pattern),
                    cb.like(cb.lower(root.get("studentName")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("rollNumber"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("receiptNumber"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<PaymentInstrument> page = instrumentRepository.findAll(spec, pageable);
        List<PaymentInstrumentSummaryDto> dtos = toSummaryDtos(page.getContent());
        return new PageImpl<>(dtos, pageable, page.getTotalElements());
    }

    public InstrumentKpiSummaryDto getKpiSummary() {
        List<Object[]> rows = instrumentRepository.countAndSumGroupedByStatus();
        Map<PaymentInstrumentStatus, Long> counts = new HashMap<>();
        Map<PaymentInstrumentStatus, BigDecimal> sums = new HashMap<>();
        for (Object[] row : rows) {
            PaymentInstrumentStatus st = (PaymentInstrumentStatus) row[0];
            counts.put(st, ((Number) row[1]).longValue());
            sums.put(st, row[2] != null ? (BigDecimal) row[2] : BigDecimal.ZERO);
        }

        long receivedCount = counts.getOrDefault(PaymentInstrumentStatus.RECEIVED, 0L)
            + counts.getOrDefault(PaymentInstrumentStatus.PENDING_PEER_HANDOVER, 0L);
        BigDecimal receivedAmt = sums.getOrDefault(PaymentInstrumentStatus.RECEIVED, BigDecimal.ZERO)
            .add(sums.getOrDefault(PaymentInstrumentStatus.PENDING_PEER_HANDOVER, BigDecimal.ZERO));

        long inTransitCount = counts.getOrDefault(PaymentInstrumentStatus.IN_SETTLEMENT, 0L)
            + counts.getOrDefault(PaymentInstrumentStatus.IN_TRANSIT, 0L);
        BigDecimal inTransitAmt = sums.getOrDefault(PaymentInstrumentStatus.IN_SETTLEMENT, BigDecimal.ZERO)
            .add(sums.getOrDefault(PaymentInstrumentStatus.IN_TRANSIT, BigDecimal.ZERO));

        long legacyPendingCount = receiptRepository.countByInstrumentStatus("PENDING_CLEARANCE");

        return new InstrumentKpiSummaryDto(
            receivedCount, receivedAmt,
            inTransitCount, inTransitAmt,
            counts.getOrDefault(PaymentInstrumentStatus.ACKNOWLEDGED, 0L),
            sums.getOrDefault(PaymentInstrumentStatus.ACKNOWLEDGED, BigDecimal.ZERO),
            counts.getOrDefault(PaymentInstrumentStatus.BANK_DEPOSITED, 0L),
            sums.getOrDefault(PaymentInstrumentStatus.BANK_DEPOSITED, BigDecimal.ZERO),
            counts.getOrDefault(PaymentInstrumentStatus.CLEARED, 0L),
            sums.getOrDefault(PaymentInstrumentStatus.CLEARED, BigDecimal.ZERO),
            counts.getOrDefault(PaymentInstrumentStatus.BOUNCED, 0L),
            sums.getOrDefault(PaymentInstrumentStatus.BOUNCED, BigDecimal.ZERO),
            counts.getOrDefault(PaymentInstrumentStatus.CANCELLED_RETURNED, 0L),
            sums.getOrDefault(PaymentInstrumentStatus.CANCELLED_RETURNED, BigDecimal.ZERO),
            legacyPendingCount
        );
    }

    public List<PaymentInstrumentSummaryDto> getStudentInstruments(Long studentId) {
        return toSummaryDtos(instrumentRepository.findByStudentIdOrderByCreatedAtDesc(studentId));
    }

    public PaymentInstrumentSummaryDto getInstrumentById(Long id) {
        PaymentInstrument pi = instrumentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment instrument not found: " + id));
        return toSummaryDto(pi);
    }

    public BigDecimal getActivePendingClearanceAmount(Long studentId) {
        BigDecimal sum = instrumentRepository.sumAmountByStudentIdAndStatusIn(
            studentId, PaymentInstrumentStatus.ACTIVE_IN_CLEARANCE);
        return sum != null ? sum : BigDecimal.ZERO;
    }

    public Map<Long, BigDecimal> getActivePendingClearanceGrouped(Collection<Long> studentIds) {
        Map<Long, BigDecimal> result = new HashMap<>();
        if (studentIds == null || studentIds.isEmpty()) return result;
        for (Object[] row : instrumentRepository.sumActiveGroupedByStudentIds(
                studentIds, PaymentInstrumentStatus.ACTIVE_IN_CLEARANCE)) {
            result.put((Long) row[0], row[1] != null ? (BigDecimal) row[1] : BigDecimal.ZERO);
        }
        return result;
    }

    public PaymentInstrumentSummaryDto toSummaryDto(PaymentInstrument pi) {
        return toSummaryDtos(List.of(pi)).getFirst();
    }

    public List<PaymentInstrumentSummaryDto> toSummaryDtos(List<PaymentInstrument> list) {
        if (list == null || list.isEmpty()) return List.of();
        Set<Long> batchIds = new HashSet<>();
        Set<Long> depositIds = new HashSet<>();
        for (PaymentInstrument pi : list) {
            if (pi.getSettlementBatchId() != null) batchIds.add(pi.getSettlementBatchId());
            if (pi.getBankDepositId() != null) depositIds.add(pi.getBankDepositId());
        }
        Map<Long, String> batchNumbers = new HashMap<>();
        if (!batchIds.isEmpty()) {
            batchRepository.findAllById(batchIds)
                .forEach(b -> batchNumbers.put(b.getId(), b.getSettlementNumber()));
        }
        Map<Long, CashBankDeposit> deposits = new HashMap<>();
        if (!depositIds.isEmpty()) {
            depositRepository.findAllById(depositIds)
                .forEach(d -> deposits.put(d.getId(), d));
        }

        return list.stream().map(pi -> {
            CashBankDeposit dep = pi.getBankDepositId() != null ? deposits.get(pi.getBankDepositId()) : null;
            return new PaymentInstrumentSummaryDto(
                pi.getId(),
                pi.getAcknowledgmentNumber(),
                pi.getStudentId(),
                pi.getStudentName(),
                pi.getRollNumber(),
                pi.getAdmissionNumber(),
                pi.getProgramName(),
                pi.getInstrumentType(),
                pi.getInstrumentNumber(),
                pi.getBankName(),
                pi.getBranchName(),
                pi.getInstrumentDate(),
                pi.getDrawerName(),
                pi.getAmount(),
                pi.getCollectionType(),
                pi.isAllowExcess(),
                pi.getSubmittedDate(),
                pi.getRemarks(),
                pi.getFeeCategory(),
                pi.getCollectedByUserId(),
                pi.getCollectedByName(),
                pi.getCurrentCustodianUserId(),
                pi.getCurrentCustodianName(),
                pi.getSettlementBatchId(),
                pi.getSettlementBatchId() != null ? batchNumbers.get(pi.getSettlementBatchId()) : null,
                pi.getBankDepositId(),
                dep != null ? dep.getDepositNumber() : null,
                dep != null ? dep.getBankName() : null,
                dep != null ? dep.getChallanNumber() : null,
                dep != null ? dep.getDepositDate() : null,
                pi.getStatus().name(),
                pi.getReceiptId(),
                pi.getReceiptNumber(),
                pi.getClearedAt(),
                pi.getClearedByName(),
                pi.getBankValueDate(),
                pi.getClearanceRemarks(),
                pi.getBouncedAt(),
                pi.getBouncedByName(),
                pi.getBounceReasonCode(),
                pi.getBounceRemarks(),
                pi.getBankReturnMemoRef(),
                pi.getCancelledAt(),
                pi.getCancelledByName(),
                pi.getCancellationReason(),
                pi.getCreatedAt()
            );
        }).toList();
    }

    private void validateSubmissionRequest(CollectPaymentRequest request) {
        PaymentMode mode = request.paymentMode();
        if (mode != PaymentMode.CHEQUE && mode != PaymentMode.DEMAND_DRAFT) {
            throw new IllegalStateException("Only CHEQUE and DEMAND_DRAFT are deferred instruments.");
        }
        String label = mode == PaymentMode.CHEQUE ? "Cheque" : "Demand Draft (DD)";
        if (request.transactionReference() == null || request.transactionReference().isBlank()) {
            throw new IllegalStateException(label + " number is mandatory.");
        }
        if (mode == PaymentMode.CHEQUE && !SIX_DIGIT_CHEQUE.matcher(request.transactionReference().trim()).matches()) {
            throw new IllegalStateException("Cheque number must be a valid 6-digit number (e.g., 452910).");
        }
        if (request.instrumentBankName() == null || request.instrumentBankName().isBlank()) {
            throw new IllegalStateException("Issuing bank name is mandatory for " + label + " payments.");
        }
        if (request.instrumentDate() == null) {
            throw new IllegalStateException(label + " instrument date is mandatory.");
        }
        if (request.drawerName() == null || request.drawerName().isBlank()) {
            throw new IllegalStateException("Drawer / Account Holder name is mandatory for " + label + " payments.");
        }
        LocalDate submittedDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();
        long ageDays = ChronoUnit.DAYS.between(request.instrumentDate(), submittedDate);
        if (ageDays > RBI_MAX_VALIDITY_DAYS) {
            throw new IllegalStateException(
                label + " dated " + request.instrumentDate() + " is stale (" + ageDays
                + " days old > RBI 90-day validity limit) and cannot be accepted.");
        }
    }

    private void assertFourEyes(PaymentInstrument inst, AppUser actor, String actionLabel) {
        if (inst.getCollectedByUserId() != null
                && inst.getCollectedByUserId().equals(actor.getId())
                && !permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")) {
            throw new IllegalStateException(
                "4-Eyes Separation: You collected this instrument (" + inst.getAcknowledgmentNumber()
                + ") and cannot " + actionLabel + " it yourself.");
        }
    }

    private AppUser requireCurrentUser() {
        return currentUserResolver.resolveCurrentUser()
            .orElseThrow(() -> new IllegalStateException("Unable to resolve current authenticated user."));
    }
}
