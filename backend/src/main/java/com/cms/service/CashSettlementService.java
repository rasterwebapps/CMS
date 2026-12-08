package com.cms.service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.config.PermSecurityBean;
import com.cms.dto.CashSettlementDtos.*;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AppUser;
import com.cms.model.CashBankDeposit;
import com.cms.model.CashDrawerHandover;
import com.cms.model.CashSettlementBatch;
import com.cms.model.CashSettlementDenomination;
import com.cms.model.CashSettlementInstrument;
import com.cms.model.FeeInstallment;
import com.cms.model.FeeRefund;
import com.cms.model.MiscCashCollection;
import com.cms.model.PaymentInstrument;
import com.cms.model.PaymentReceipt;
import com.cms.model.SettlementAdminOverride;
import com.cms.model.enums.DrawerHandoverStatus;
import com.cms.model.enums.HandoverMode;
import com.cms.model.enums.PaymentInstrumentStatus;
import com.cms.model.enums.SettlementBatchStatus;
import com.cms.repository.AppUserRepository;
import com.cms.repository.CashBankDepositRepository;
import com.cms.repository.CashDrawerHandoverRepository;
import com.cms.repository.CashSettlementBatchRepository;
import com.cms.repository.CashSettlementDenominationRepository;
import com.cms.repository.CashSettlementInstrumentRepository;
import com.cms.repository.FeeInstallmentRepository;
import com.cms.repository.FeeRefundRepository;
import com.cms.repository.MiscCashCollectionRepository;
import com.cms.repository.PaymentInstrumentRepository;
import com.cms.repository.PaymentReceiptRepository;
import com.cms.repository.SettlementAdminOverrideRepository;
import com.cms.util.CurrentUserResolver;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
@Transactional(readOnly = true)
public class CashSettlementService {

    public static final Set<String> PHYSICAL_MODES = Set.of("CASH", "CHEQUE", "DEMAND_DRAFT");
    public static final List<String> HANDOVER_RECEIVER_PERMISSIONS = List.of("CASH_SETTLEMENT_CREATE");
    private static final ZoneId INSTITUTION_ZONE = ZoneId.of("Asia/Kolkata");
    private static final String OVERRIDE_MAX_AMOUNT_CONFIG_KEY = "finance.settlement_override_max_amount";
    private static final BigDecimal DEFAULT_OVERRIDE_MAX_AMOUNT = new BigDecimal("50000");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PaymentReceiptRepository receiptRepository;
    private final CashSettlementBatchRepository batchRepository;
    private final CashSettlementDenominationRepository denominationRepository;
    private final CashSettlementInstrumentRepository instrumentRepository;
    private final CashBankDepositRepository bankDepositRepository;
    private final CashDrawerHandoverRepository drawerHandoverRepository;
    private final SettlementAdminOverrideRepository overrideRepository;
    private final FeeInstallmentRepository installmentRepository;
    private final FeeRefundRepository refundRepository;
    private final AppUserRepository appUserRepository;
    private final ApplicationNumberSequenceService numberSequenceService;
    private final SystemConfigurationService systemConfigurationService;
    private final AuditLogService auditLogService;
    private final CurrentUserResolver currentUserResolver;
    private final PermSecurityBean permSecurityBean;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private PaymentInstrumentRepository paymentInstrumentRepository;

    @Autowired(required = false)
    private MiscCashCollectionRepository miscCashCollectionRepository;

    public void setPaymentInstrumentRepository(PaymentInstrumentRepository paymentInstrumentRepository) {
        this.paymentInstrumentRepository = paymentInstrumentRepository;
    }

    public void setMiscCashCollectionRepository(MiscCashCollectionRepository miscCashCollectionRepository) {
        this.miscCashCollectionRepository = miscCashCollectionRepository;
    }

    public CashSettlementService(PaymentReceiptRepository receiptRepository,
                                  CashSettlementBatchRepository batchRepository,
                                  CashSettlementDenominationRepository denominationRepository,
                                  CashSettlementInstrumentRepository instrumentRepository,
                                  CashBankDepositRepository bankDepositRepository,
                                  CashDrawerHandoverRepository drawerHandoverRepository,
                                  SettlementAdminOverrideRepository overrideRepository,
                                  FeeInstallmentRepository installmentRepository,
                                  FeeRefundRepository refundRepository,
                                  AppUserRepository appUserRepository,
                                  ApplicationNumberSequenceService numberSequenceService,
                                  SystemConfigurationService systemConfigurationService,
                                  AuditLogService auditLogService,
                                  CurrentUserResolver currentUserResolver,
                                  PermSecurityBean permSecurityBean,
                                  ObjectMapper objectMapper) {
        this.receiptRepository = receiptRepository;
        this.batchRepository = batchRepository;
        this.denominationRepository = denominationRepository;
        this.instrumentRepository = instrumentRepository;
        this.bankDepositRepository = bankDepositRepository;
        this.drawerHandoverRepository = drawerHandoverRepository;
        this.overrideRepository = overrideRepository;
        this.installmentRepository = installmentRepository;
        this.refundRepository = refundRepository;
        this.appUserRepository = appUserRepository;
        this.numberSequenceService = numberSequenceService;
        this.systemConfigurationService = systemConfigurationService;
        this.auditLogService = auditLogService;
        this.currentUserResolver = currentUserResolver;
        this.permSecurityBean = permSecurityBean;
        this.objectMapper = objectMapper;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. Pre-Collection Eligibility Gate (Rule #3 + Decision #1 + Rule #8)
    // ─────────────────────────────────────────────────────────────────────────

    public CollectorStatusResponse getMyStatus() {
        AppUser user = requireCurrentUser();
        return buildCollectorStatus(user);
    }

    public CollectorStatusResponse getCollectorStatus(Long userId) {
        AppUser user = appUserRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return buildCollectorStatus(user);
    }

    /**
     * Called at the start of Student and Enquiry payment collection.
     * Enforces mandatory daily settlement before next-day collection (unless a valid 24h override is active)
     * and blocks collection while an outgoing peer drawer handover is awaiting acceptance.
     */
    public Long assertEligibleToCollectAndGetOverrideId() {
        Optional<AppUser> currentOpt = currentUserResolver.resolveCurrentUser();
        if (currentOpt.isEmpty()) {
            return null;
        }
        AppUser user = currentOpt.get();
        if (drawerHandoverRepository.existsByFromUserIdAndStatus(user.getId(), DrawerHandoverStatus.PENDING_ACCEPTANCE)) {
            throw new IllegalStateException(
                "Collection is paused while your Mid-Shift Drawer Handover is awaiting receiver acceptance. "
                + "Have the receiver accept the handover or cancel it first.");
        }

        // V3 (Option B) + V5 + V6: Prior-day unconfirmed Misc Cash drafts block next-day collection
        // and CANNOT be bypassed by a 24h Emergency Override (confirming takes 2 seconds in the UI).
        List<MiscCashCollection> priorDayDrafts = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findPriorDayDraftsByCollector(user.getId(), startOfToday())
            : List.of();
        if (!priorDayDrafts.isEmpty()) {
            BigDecimal draftTotal = priorDayDrafts.stream()
                .map(MiscCashCollection::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            throw new IllegalStateException(
                "Collection blocked: You have " + priorDayDrafts.size()
                + " unconfirmed prior-day Misc Cash draft(s) totaling ₹" + draftTotal.toPlainString()
                + ". Please confirm (or have Admin void) all pending drafts in Misc Cash Collections before collecting new payments.");
        }

        List<PaymentReceipt> priorDayUnsettled = receiptRepository
            .findPriorDayUnsettledByCustodian(user.getId(), startOfToday());
        List<PaymentInstrument> priorDayInstruments = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findPriorDayUnsettledByCustodian(user.getId(), LocalDate.now(INSTITUTION_ZONE))
            : List.of();
        List<MiscCashCollection> priorDayMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findPriorDayUnsettledByCustodian(user.getId(), startOfToday())
            : List.of();
        if (priorDayUnsettled.isEmpty() && priorDayInstruments.isEmpty() && priorDayMisc.isEmpty()) {
            return null;
        }

        List<SettlementAdminOverride> activeOverrides = overrideRepository
            .findActiveOverrides(user.getId(), Instant.now());
        if (!activeOverrides.isEmpty()) {
            return activeOverrides.getFirst().getId();
        }

        BigDecimal priorTotal = priorDayUnsettled.stream()
            .map(PaymentReceipt::getAmountPaid)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .add(priorDayInstruments.stream()
                .map(PaymentInstrument::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add))
            .add(priorDayMisc.stream()
                .map(MiscCashCollection::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        int priorCount = priorDayUnsettled.size() + priorDayInstruments.size() + priorDayMisc.size();
        LocalDate oldestDate = resolveOldestDate(priorDayUnsettled, priorDayInstruments, priorDayMisc);
        throw new IllegalStateException(
            "Collection blocked: You have " + priorCount
            + " unsettled physical receipt(s)/misc cash/instrument(s) totaling ₹" + priorTotal.toPlainString()
            + " from " + oldestDate + ". Please settle with Accounts (or obtain a 24-hour College Admin Override) before collecting new payments.");
    }

    private CollectorStatusResponse buildCollectorStatus(AppUser user) {
        List<PaymentReceipt> unsettled = receiptRepository.findByCustodianAndSettlementStatus(user.getId(), "UNSETTLED");
        List<PaymentReceipt> priorDay = receiptRepository.findPriorDayUnsettledByCustodian(user.getId(), startOfToday());
        List<PaymentInstrument> unsettledInstruments = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findByCustodianAndStatus(user.getId(), PaymentInstrumentStatus.RECEIVED)
            : List.of();
        List<PaymentInstrument> priorDayInstruments = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findPriorDayUnsettledByCustodian(user.getId(), LocalDate.now(INSTITUTION_ZONE))
            : List.of();
        List<MiscCashCollection> unsettledMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findByCustodianAndSettlementStatus(user.getId(), "UNSETTLED")
            : List.of();
        List<MiscCashCollection> priorDayMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findPriorDayUnsettledByCustodian(user.getId(), startOfToday())
            : List.of();
        List<MiscCashCollection> allDrafts = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findDraftsByCollector(user.getId())
            : List.of();
        List<MiscCashCollection> priorDayDrafts = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findPriorDayDraftsByCollector(user.getId(), startOfToday())
            : List.of();
        boolean hasPendingOutgoing = drawerHandoverRepository
            .existsByFromUserIdAndStatus(user.getId(), DrawerHandoverStatus.PENDING_ACCEPTANCE);
        int incomingCount = drawerHandoverRepository
            .findByToUserIdAndStatusOrderByCreatedAtDesc(user.getId(), DrawerHandoverStatus.PENDING_ACCEPTANCE).size();

        BigDecimal cashSum = BigDecimal.ZERO;
        BigDecimal chequeSum = BigDecimal.ZERO;
        BigDecimal ddSum = BigDecimal.ZERO;
        for (PaymentReceipt r : unsettled) {
            if ("CASH".equals(r.getPaymentMode())) cashSum = cashSum.add(r.getAmountPaid());
            else if ("CHEQUE".equals(r.getPaymentMode())) chequeSum = chequeSum.add(r.getAmountPaid());
            else if ("DEMAND_DRAFT".equals(r.getPaymentMode())) ddSum = ddSum.add(r.getAmountPaid());
        }
        for (PaymentInstrument pi : unsettledInstruments) {
            if ("CHEQUE".equals(pi.getInstrumentType())) chequeSum = chequeSum.add(pi.getAmount());
            else if ("DEMAND_DRAFT".equals(pi.getInstrumentType())) ddSum = ddSum.add(pi.getAmount());
        }
        for (MiscCashCollection mc : unsettledMisc) {
            cashSum = cashSum.add(mc.getTotalAmount());
        }
        BigDecimal totalUnsettled = cashSum.add(chequeSum).add(ddSum);
        LocalDate oldestDate = (!priorDay.isEmpty() || !priorDayInstruments.isEmpty() || !priorDayMisc.isEmpty())
            ? resolveOldestDate(priorDay, priorDayInstruments, priorDayMisc)
            : resolveOldestDate(unsettled, unsettledInstruments, unsettledMisc);

        BigDecimal unconfirmedMiscAmount = allDrafts.stream()
            .map(MiscCashCollection::getTotalAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<SettlementAdminOverride> activeOverrides = overrideRepository.findActiveOverrides(user.getId(), Instant.now());
        ActiveOverrideInfo overrideInfo = activeOverrides.isEmpty() ? null : toOverrideInfo(activeOverrides.getFirst());

        int totalPriorCount = priorDay.size() + priorDayInstruments.size() + priorDayMisc.size();
        boolean eligible = true;
        String blockReason = null;
        if (hasPendingOutgoing) {
            eligible = false;
            blockReason = "Collection paused while your Mid-Shift Drawer Handover is pending receiver acceptance.";
        } else if (!priorDayDrafts.isEmpty()) {
            eligible = false;
            BigDecimal priorDraftTotal = priorDayDrafts.stream()
                .map(MiscCashCollection::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            blockReason = "You have " + priorDayDrafts.size() + " unconfirmed prior-day Misc Cash draft(s) totaling ₹"
                + priorDraftTotal.toPlainString() + ". Confirm them in Misc Cash Collections to unlock collection.";
        } else if (totalPriorCount > 0 && overrideInfo == null) {
            eligible = false;
            BigDecimal priorTotal = priorDay.stream().map(PaymentReceipt::getAmountPaid).reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(priorDayInstruments.stream().map(PaymentInstrument::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add))
                .add(priorDayMisc.stream().map(MiscCashCollection::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            blockReason = "You have " + totalPriorCount + " unsettled prior-day Fee/Misc item(s) totaling ₹"
                + priorTotal.toPlainString() + " (oldest: " + oldestDate
                + "). Settle with Accounts to unlock collection.";
        }

        List<CollectorReceiptItem> combinedItems = new ArrayList<>();
        unsettled.stream().map(this::toReceiptItem).forEach(combinedItems::add);
        unsettledMisc.stream().map(this::toCollectorItemFromMisc).forEach(combinedItems::add);
        unsettledInstruments.stream().map(this::toCollectorItemFromInstrument).forEach(combinedItems::add);

        return new CollectorStatusResponse(
            user.getId(),
            user.getFullName(),
            eligible,
            blockReason,
            combinedItems.size(),
            cashSum,
            chequeSum,
            ddSum,
            totalUnsettled,
            totalPriorCount,
            oldestDate,
            hasPendingOutgoing,
            incomingCount,
            overrideInfo,
            combinedItems,
            allDrafts.size(),
            unconfirmedMiscAmount
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. Phase 1 — Evening Settlement Batch Creation, Runner Transit & Accounts Ack
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public SettlementBatchDetailDto createSettlementBatch(CreateSettlementBatchRequest request) {
        AppUser user = requireCurrentUser();
        if (drawerHandoverRepository.existsByFromUserIdAndStatus(user.getId(), DrawerHandoverStatus.PENDING_ACCEPTANCE)) {
            throw new IllegalStateException("Cannot create a settlement batch while a Mid-Shift Drawer Handover is pending acceptance.");
        }
        // Unconfirmed Misc Cash Draft Guard (Option B + V6): ALL drafts must be confirmed before EOD settlement
        List<MiscCashCollection> unconfirmedDrafts = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findDraftsByCollector(user.getId())
            : List.of();
        if (!unconfirmedDrafts.isEmpty()) {
            BigDecimal draftSum = unconfirmedDrafts.stream()
                .map(MiscCashCollection::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            throw new IllegalStateException(
                "Cannot create EOD settlement batch: You have " + unconfirmedDrafts.size()
                + " unconfirmed Misc Cash draft(s) totaling ₹" + draftSum.toPlainString()
                + ". Please confirm (or have Admin void) all pending drafts in Misc Cash Collections first.");
        }

        List<PaymentReceipt> unsettled = receiptRepository
            .findByCustodianAndSettlementStatusForUpdate(user.getId(), "UNSETTLED");
        List<PaymentInstrument> unsettledInstruments = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findByCustodianAndStatusForUpdate(user.getId(), PaymentInstrumentStatus.RECEIVED)
            : List.of();
        List<MiscCashCollection> unsettledMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findByCustodianAndSettlementStatusForUpdate(user.getId(), "UNSETTLED")
            : List.of();
        if (unsettled.isEmpty() && unsettledInstruments.isEmpty() && unsettledMisc.isEmpty()) {
            throw new IllegalStateException("No unsettled physical receipts, misc cash collections, or cheques/DDs found in your drawer.");
        }

        BigDecimal cashSum = BigDecimal.ZERO;
        BigDecimal chequeSum = BigDecimal.ZERO;
        BigDecimal ddSum = BigDecimal.ZERO;
        LocalDate fromDate = null;
        LocalDate toDate = null;

        for (PaymentReceipt r : unsettled) {
            if ("CASH".equals(r.getPaymentMode())) cashSum = cashSum.add(r.getAmountPaid());
            else if ("CHEQUE".equals(r.getPaymentMode())) chequeSum = chequeSum.add(r.getAmountPaid());
            else if ("DEMAND_DRAFT".equals(r.getPaymentMode())) ddSum = ddSum.add(r.getAmountPaid());

            if (fromDate == null || r.getPaymentDate().isBefore(fromDate)) fromDate = r.getPaymentDate();
            if (toDate == null || r.getPaymentDate().isAfter(toDate)) toDate = r.getPaymentDate();
        }
        for (PaymentInstrument pi : unsettledInstruments) {
            if ("CHEQUE".equals(pi.getInstrumentType())) chequeSum = chequeSum.add(pi.getAmount());
            else if ("DEMAND_DRAFT".equals(pi.getInstrumentType())) ddSum = ddSum.add(pi.getAmount());

            if (fromDate == null || pi.getSubmittedDate().isBefore(fromDate)) fromDate = pi.getSubmittedDate();
            if (toDate == null || pi.getSubmittedDate().isAfter(toDate)) toDate = pi.getSubmittedDate();
        }
        for (MiscCashCollection mc : unsettledMisc) {
            cashSum = cashSum.add(mc.getTotalAmount());
            if (fromDate == null || mc.getPaymentDate().isBefore(fromDate)) fromDate = mc.getPaymentDate();
            if (toDate == null || mc.getPaymentDate().isAfter(toDate)) toDate = mc.getPaymentDate();
        }
        BigDecimal totalBatch = cashSum.add(chequeSum).add(ddSum);

        // Validate Cash Denominations match totalCashAmount exactly
        if (cashSum.compareTo(BigDecimal.ZERO) > 0) {
            validateDenominations(request.denominations(), cashSum, "Cash denomination breakdown");
        }

        if (request.handoverMode() == HandoverMode.COURIER_RUNNER) {
            if (request.pouchSealNumber() == null || request.pouchSealNumber().isBlank()) {
                throw new IllegalStateException("Pouch seal number is mandatory when sending via Transit Runner.");
            }
        }

        String settlementNumber = numberSequenceService.nextCashSettlementNumber(LocalDate.now().getYear());
        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));

        CashSettlementBatch batch = new CashSettlementBatch();
        batch.setSettlementNumber(settlementNumber);
        batch.setCollectorUserId(user.getId());
        batch.setCollectorName(user.getFullName());
        batch.setCollectionLocation(
            request.collectionLocation() != null && !request.collectionLocation().isBlank()
                ? request.collectionLocation().trim() : "FRONT_OFFICE");
        batch.setFromDate(fromDate);
        batch.setToDate(toDate);
        batch.setReceiptCount(unsettled.size() + unsettledInstruments.size() + unsettledMisc.size());
        batch.setTotalCashAmount(cashSum);
        batch.setTotalChequeAmount(chequeSum);
        batch.setTotalDdAmount(ddSum);
        batch.setTotalBatchAmount(totalBatch);
        batch.setHandoverMode(request.handoverMode());
        batch.setPouchSealNumber(request.pouchSealNumber() != null ? request.pouchSealNumber().trim() : null);
        batch.setHandoverOtp(otp);

        boolean courierImmediate = request.handoverMode() == HandoverMode.COURIER_RUNNER
            && request.courierName() != null && !request.courierName().isBlank();
        if (courierImmediate) {
            batch.setStatus(SettlementBatchStatus.IN_TRANSIT);
            batch.setCourierUserId(request.courierUserId());
            batch.setCourierName(request.courierName().trim());
            batch.setCourierRole(request.courierRole() != null ? request.courierRole().trim() : "RUNNER");
            batch.setCourierPhone(request.courierPhone() != null ? request.courierPhone().trim() : null);
            batch.setCourierPickedUpAt(Instant.now());
        } else {
            batch.setStatus(SettlementBatchStatus.PENDING_HANDOVER);
        }

        CashSettlementBatch savedBatch = batchRepository.save(batch);

        // Save cash denomination lines
        if (request.denominations() != null) {
            List<CashSettlementDenomination> denomEntities = new ArrayList<>();
            for (Map.Entry<Integer, Integer> e : request.denominations().entrySet()) {
                int count = e.getValue() != null ? e.getValue() : 0;
                if (count > 0) {
                    denomEntities.add(new CashSettlementDenomination(savedBatch.getId(), "COLLECTOR_DECLARED", e.getKey(), count));
                }
            }
            denominationRepository.saveAll(denomEntities);
        }

        // Link all receipts & create instrument entries for CHEQUE / DEMAND_DRAFT
        List<CashSettlementInstrument> instruments = new ArrayList<>();
        for (PaymentReceipt r : unsettled) {
            r.setSettlementStatus("IN_SETTLEMENT");
            r.setSettlementBatchId(savedBatch.getId());
            if ("CHEQUE".equals(r.getPaymentMode()) || "DEMAND_DRAFT".equals(r.getPaymentMode())) {
                CashSettlementInstrument inst = new CashSettlementInstrument();
                inst.setSettlementBatchId(savedBatch.getId());
                inst.setReceiptId(r.getId());
                inst.setReceiptNumber(r.getReceiptNumber());
                inst.setStudentId("STUDENT".equals(r.getPayerType()) ? r.getPayerId() : null);
                inst.setStudentName(r.getPayerName());
                inst.setRollNumber(r.getPayerIdentifier());
                inst.setInstrumentType(r.getPaymentMode());
                inst.setInstrumentNumber(r.getTransactionReference() != null ? r.getTransactionReference() : "—");
                inst.setBankName(r.getInstrumentBankName());
                inst.setBranchName(r.getInstrumentBranch());
                inst.setInstrumentDate(r.getInstrumentDate());
                inst.setDrawerName(r.getDrawerName() != null ? r.getDrawerName() : r.getPayerName());
                inst.setAmount(r.getAmountPaid());
                inst.setClearanceStatus(courierImmediate ? "IN_TRANSIT" : "IN_SETTLEMENT");
                instruments.add(inst);
            }
        }
        receiptRepository.saveAll(unsettled);
        if (!instruments.isEmpty()) {
            instrumentRepository.saveAll(instruments);
        }
        if (!unsettledInstruments.isEmpty() && paymentInstrumentRepository != null) {
            PaymentInstrumentStatus nextStatus = courierImmediate
                ? PaymentInstrumentStatus.IN_TRANSIT : PaymentInstrumentStatus.IN_SETTLEMENT;
            for (PaymentInstrument pi : unsettledInstruments) {
                pi.setSettlementBatchId(savedBatch.getId());
                pi.setStatus(nextStatus);
            }
            paymentInstrumentRepository.saveAll(unsettledInstruments);
        }
        if (!unsettledMisc.isEmpty() && miscCashCollectionRepository != null) {
            for (MiscCashCollection mc : unsettledMisc) {
                mc.setSettlementStatus("IN_SETTLEMENT");
                mc.setSettlementBatchId(savedBatch.getId());
            }
            miscCashCollectionRepository.saveAll(unsettledMisc);
        }

        auditLogService.record(
            user.getKeycloakUsername(),
            "CASH_SETTLEMENT_CREATED",
            "CashSettlementBatch",
            String.valueOf(savedBatch.getId()),
            "Created batch " + settlementNumber + " with " + unsettled.size()
                + " fee receipt(s)"
                + (!unsettledMisc.isEmpty() ? ", " + unsettledMisc.size() + " misc cash entry(s)" : "")
                + (!unsettledInstruments.isEmpty() ? " and " + unsettledInstruments.size() + " instrument(s)" : "")
                + ", total ₹" + totalBatch.toPlainString()
                + " (Cash ₹" + cashSum.toPlainString() + ", Cheque ₹" + chequeSum.toPlainString()
                + ", DD ₹" + ddSum.toPlainString() + ")");

        return getBatchDetail(savedBatch.getId());
    }

    @Transactional
    public SettlementBatchDetailDto recordCourierPickup(Long batchId, CourierPickupRequest request) {
        AppUser user = requireCurrentUser();
        CashSettlementBatch batch = batchRepository.findByIdForUpdate(batchId)
            .orElseThrow(() -> new ResourceNotFoundException("Settlement batch not found: " + batchId));

        if (!Objects.equals(batch.getCollectorUserId(), user.getId()) && !permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")) {
            throw new AccessDeniedException("Only the batch owner or College Admin can record Transit Runner pickup for this batch.");
        }
        if (batch.getStatus() != SettlementBatchStatus.PENDING_HANDOVER) {
            throw new IllegalStateException("Only PENDING_HANDOVER batches can be handed over to a Transit Runner.");
        }
        if (request.otp() != null && !request.otp().isBlank() && batch.getHandoverOtp() != null
                && !batch.getHandoverOtp().equals(request.otp().trim())) {
            throw new IllegalStateException("Invalid handover OTP provided.");
        }

        batch.setHandoverMode(HandoverMode.COURIER_RUNNER);
        if (request.pouchSealNumber() != null && !request.pouchSealNumber().isBlank()) {
            batch.setPouchSealNumber(request.pouchSealNumber().trim());
        }
        if (batch.getPouchSealNumber() == null || batch.getPouchSealNumber().isBlank()) {
            throw new IllegalStateException("Pouch seal number is required for courier transit.");
        }
        batch.setCourierUserId(request.courierUserId());
        batch.setCourierName(request.courierName().trim());
        batch.setCourierRole(request.courierRole().trim());
        batch.setCourierPhone(request.courierPhone() != null ? request.courierPhone().trim() : null);
        batch.setCourierPickedUpAt(Instant.now());
        batch.setStatus(SettlementBatchStatus.IN_TRANSIT);
        batchRepository.save(batch);

        List<CashSettlementInstrument> instruments = instrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId);
        instruments.forEach(i -> i.setClearanceStatus("IN_TRANSIT"));
        instrumentRepository.saveAll(instruments);
        if (paymentInstrumentRepository != null) {
            List<PaymentInstrument> newInsts = paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId);
            newInsts.stream()
                .filter(i -> i.getStatus() == PaymentInstrumentStatus.IN_SETTLEMENT)
                .forEach(i -> i.setStatus(PaymentInstrumentStatus.IN_TRANSIT));
            if (!newInsts.isEmpty()) paymentInstrumentRepository.saveAll(newInsts);
        }

        auditLogService.record(
            user.getKeycloakUsername(),
            "CASH_SETTLEMENT_IN_TRANSIT",
            "CashSettlementBatch",
            String.valueOf(batch.getId()),
            "Batch " + batch.getSettlementNumber() + " handed over to " + batch.getCourierName()
                + " (" + batch.getCourierRole() + "), Seal #" + batch.getPouchSealNumber());

        return getBatchDetail(batchId);
    }

    @Transactional
    public SettlementBatchDetailDto acknowledgeBatch(Long batchId, AcknowledgeSettlementRequest request) {
        AppUser verifier = requireCurrentUser();
        CashSettlementBatch batch = batchRepository.findByIdForUpdate(batchId)
            .orElseThrow(() -> new ResourceNotFoundException("Settlement batch not found: " + batchId));

        if (batch.getStatus() != SettlementBatchStatus.PENDING_HANDOVER
                && batch.getStatus() != SettlementBatchStatus.IN_TRANSIT) {
            throw new IllegalStateException("Only PENDING_HANDOVER or IN_TRANSIT batches can be acknowledged.");
        }

        // Rule #4 + Decision #5: 4-eyes for regular cashiers; College Admin (CASH_SETTLEMENT_OVERRIDE) allowed direct settlement
        boolean isSelf = Objects.equals(batch.getCollectorUserId(), verifier.getId());
        if (isSelf && !permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")) {
            throw new AccessDeniedException(
                "Self-acknowledgment is not permitted. Another authorized Accounts Officer or College Admin must verify and acknowledge your settlement batch.");
        }

        // Verify recounted cash denominations if provided or when cash > 0
        if (batch.getTotalCashAmount().compareTo(BigDecimal.ZERO) > 0 && request.verifiedDenominations() != null
                && !request.verifiedDenominations().isEmpty()) {
            validateDenominations(request.verifiedDenominations(), batch.getTotalCashAmount(), "Verified cash denominations");
            List<CashSettlementDenomination> verifiedLines = new ArrayList<>();
            for (Map.Entry<Integer, Integer> e : request.verifiedDenominations().entrySet()) {
                int count = e.getValue() != null ? e.getValue() : 0;
                if (count > 0) {
                    verifiedLines.add(new CashSettlementDenomination(batch.getId(), "ACCOUNTS_VERIFIED", e.getKey(), count));
                }
            }
            denominationRepository.saveAll(verifiedLines);
        }

        batch.setStatus(SettlementBatchStatus.SETTLED);
        batch.setVerifiedByUserId(verifier.getId());
        batch.setVerifiedByName(verifier.getFullName());
        batch.setVerifiedAt(Instant.now());
        batch.setAdminDirectSettlement(isSelf);
        batch.setVerificationRemarks(request.remarks() != null ? request.remarks().trim() : null);
        batchRepository.save(batch);

        List<PaymentReceipt> receipts = receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(batchId);
        receipts.forEach(r -> r.setSettlementStatus("SETTLED"));
        receiptRepository.saveAll(receipts);

        List<CashSettlementInstrument> instruments = instrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId);
        instruments.forEach(i -> i.setClearanceStatus("ACKNOWLEDGED"));
        instrumentRepository.saveAll(instruments);
        if (paymentInstrumentRepository != null) {
            List<PaymentInstrument> newInsts = paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId);
            newInsts.stream()
                .filter(i -> i.getStatus() == PaymentInstrumentStatus.IN_SETTLEMENT
                    || i.getStatus() == PaymentInstrumentStatus.IN_TRANSIT)
                .forEach(i -> i.setStatus(PaymentInstrumentStatus.ACKNOWLEDGED));
            if (!newInsts.isEmpty()) paymentInstrumentRepository.saveAll(newInsts);
        }
        if (miscCashCollectionRepository != null) {
            List<MiscCashCollection> miscItems = miscCashCollectionRepository
                .findBySettlementBatchIdOrderByPaymentDateAscIdAsc(batchId);
            miscItems.forEach(mc -> mc.setSettlementStatus("SETTLED"));
            if (!miscItems.isEmpty()) miscCashCollectionRepository.saveAll(miscItems);
        }

        // Consume active override only when collector has zero remaining prior-day unsettled receipts, misc cash, or instruments
        List<PaymentReceipt> remainingPriorDay = receiptRepository
            .findPriorDayUnsettledByCustodian(batch.getCollectorUserId(), startOfToday());
        List<PaymentInstrument> remainingPriorInst = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findPriorDayUnsettledByCustodian(batch.getCollectorUserId(), LocalDate.now(INSTITUTION_ZONE))
            : List.of();
        List<MiscCashCollection> remainingPriorMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findPriorDayUnsettledByCustodian(batch.getCollectorUserId(), startOfToday())
            : List.of();
        if (remainingPriorDay.isEmpty() && remainingPriorInst.isEmpty() && remainingPriorMisc.isEmpty()) {
            List<SettlementAdminOverride> activeOverrides = overrideRepository
                .findActiveOverrides(batch.getCollectorUserId(), Instant.now());
            for (SettlementAdminOverride ov : activeOverrides) {
                ov.setStatus("CONSUMED_BY_SETTLEMENT");
            }
            if (!activeOverrides.isEmpty()) {
                overrideRepository.saveAll(activeOverrides);
            }
        }

        auditLogService.record(
            verifier.getKeycloakUsername(),
            isSelf ? "CASH_SETTLEMENT_ADMIN_DIRECT_ACKNOWLEDGED" : "CASH_SETTLEMENT_ACKNOWLEDGED",
            "CashSettlementBatch",
            String.valueOf(batch.getId()),
            "Acknowledged batch " + batch.getSettlementNumber() + " (₹" + batch.getTotalBatchAmount().toPlainString()
                + ", " + batch.getReceiptCount() + " receipts)" + (isSelf ? " [Admin Direct Settlement]" : ""));

        return getBatchDetail(batchId);
    }

    @Transactional
    public SettlementBatchDetailDto rejectBatch(Long batchId, RejectSettlementRequest request) {
        AppUser verifier = requireCurrentUser();
        CashSettlementBatch batch = batchRepository.findByIdForUpdate(batchId)
            .orElseThrow(() -> new ResourceNotFoundException("Settlement batch not found: " + batchId));

        if (batch.getStatus() != SettlementBatchStatus.PENDING_HANDOVER
                && batch.getStatus() != SettlementBatchStatus.IN_TRANSIT) {
            throw new IllegalStateException("Only PENDING_HANDOVER or IN_TRANSIT batches can be rejected.");
        }

        // 4-eyes check on rejection matching acknowledgeBatch
        boolean isSelf = Objects.equals(batch.getCollectorUserId(), verifier.getId());
        if (isSelf && !permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")) {
            throw new AccessDeniedException(
                "Self-rejection is not permitted. Another authorized Accounts Officer or College Admin must reject this batch.");
        }

        // Preserve itemized receipt, misc cash & instrument snapshot before releasing back to collector's drawer
        List<PaymentReceipt> receipts = receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(batchId);
        List<PaymentInstrument> newInsts = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId)
            : List.of();
        List<MiscCashCollection> miscItems = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(batchId)
            : List.of();
        List<CollectorReceiptItem> snapshot = new ArrayList<>();
        receipts.stream().map(this::toReceiptItem).forEach(snapshot::add);
        miscItems.stream().map(this::toCollectorItemFromMisc).forEach(snapshot::add);
        newInsts.stream().map(this::toCollectorItemFromInstrument).forEach(snapshot::add);
        try {
            batch.setRejectedReceiptsJson(objectMapper.writeValueAsString(snapshot));
        } catch (JsonProcessingException ignored) {
            // Best-effort audit snapshot
        }

        // Decision #5: Reject entire batch & release receipts/misc cash back to UNSETTLED so cashier stays blocked until exact amount is settled
        batch.setStatus(SettlementBatchStatus.REJECTED);
        batch.setVerifiedByUserId(verifier.getId());
        batch.setVerifiedByName(verifier.getFullName());
        batch.setVerifiedAt(Instant.now());
        batch.setRejectionReason(request.rejectionReason().trim());
        batchRepository.save(batch);

        for (PaymentReceipt r : receipts) {
            r.setSettlementStatus("UNSETTLED");
            r.setSettlementBatchId(null);
        }
        receiptRepository.saveAll(receipts);

        if (!miscItems.isEmpty() && miscCashCollectionRepository != null) {
            for (MiscCashCollection mc : miscItems) {
                mc.setSettlementStatus("UNSETTLED");
                mc.setSettlementBatchId(null);
            }
            miscCashCollectionRepository.saveAll(miscItems);
        }

        // Preserve instrument audit rows by soft-marking BATCH_REJECTED instead of hard-deleting
        List<CashSettlementInstrument> instruments = instrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId);
        instruments.forEach(i -> i.setClearanceStatus("BATCH_REJECTED"));
        instrumentRepository.saveAll(instruments);

        if (!newInsts.isEmpty() && paymentInstrumentRepository != null) {
            for (PaymentInstrument pi : newInsts) {
                if (pi.getStatus() == PaymentInstrumentStatus.IN_SETTLEMENT
                        || pi.getStatus() == PaymentInstrumentStatus.IN_TRANSIT) {
                    pi.setStatus(PaymentInstrumentStatus.RECEIVED);
                    pi.setSettlementBatchId(null);
                }
            }
            paymentInstrumentRepository.saveAll(newInsts);
        }

        auditLogService.record(
            verifier.getKeycloakUsername(),
            "CASH_SETTLEMENT_REJECTED",
            "CashSettlementBatch",
            String.valueOf(batch.getId()),
            "Rejected batch " + batch.getSettlementNumber() + ": " + request.rejectionReason().trim());

        return getBatchDetail(batchId);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. Phase 2 — Decoupled Bank Deposit Recording (Cash vs. Cheque/DD Instruments)
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public BankDepositSummaryDto recordBankDeposit(CreateBankDepositRequest request) {
        AppUser user = requireCurrentUser();
        List<Long> uniqueIds = request.settlementBatchIds().stream().distinct().toList();
        List<CashSettlementBatch> batches = batchRepository.findAllByIdInForUpdate(uniqueIds);
        if (batches.size() != uniqueIds.size()) {
            throw new ResourceNotFoundException("One or more settlement batches were not found.");
        }

        BigDecimal cashSum = BigDecimal.ZERO;
        BigDecimal chequeSum = BigDecimal.ZERO;
        BigDecimal ddSum = BigDecimal.ZERO;
        boolean depositCashOnly = batches.stream().anyMatch(b -> b.getTotalCashAmount().compareTo(BigDecimal.ZERO) > 0);

        for (CashSettlementBatch b : batches) {
            if (b.getStatus() != SettlementBatchStatus.SETTLED) {
                throw new IllegalStateException(
                    "Batch " + b.getSettlementNumber() + " must be in SETTLED status before recording a bank deposit (current: " + b.getStatus() + ").");
            }
            if (b.getBankDepositId() != null) {
                throw new IllegalStateException(
                    "Cash deposit has already been recorded for batch " + b.getSettlementNumber() + ".");
            }
            if (b.getTotalCashAmount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException(
                    "Batch " + b.getSettlementNumber() + " has ₹0 cash. Deposit its Cheques/DDs from the Cheque & DD Clearance tab.");
            }
            cashSum = cashSum.add(b.getTotalCashAmount());
        }
        BigDecimal totalDeposit = cashSum.add(chequeSum).add(ddSum);
        if (totalDeposit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Selected batches have no undeposited cash amount.");
        }

        String depositNumber = numberSequenceService.nextBankDepositNumber(request.depositDate().getYear());
        CashBankDeposit deposit = new CashBankDeposit();
        deposit.setDepositNumber(depositNumber);
        deposit.setDepositType(depositCashOnly ? "CASH" : "MIXED");
        deposit.setBankName(request.bankName().trim());
        deposit.setBankAccountNumber(request.bankAccountNumber().trim());
        deposit.setDepositDate(request.depositDate());
        deposit.setDepositMode(request.depositMode().trim());
        deposit.setChallanNumber(request.challanNumber().trim());
        deposit.setUtrReference(request.utrReference() != null ? request.utrReference().trim() : null);
        deposit.setTotalCashAmount(cashSum);
        deposit.setTotalChequeAmount(BigDecimal.ZERO);
        deposit.setTotalDdAmount(BigDecimal.ZERO);
        deposit.setTotalAmount(totalDeposit);
        deposit.setCounterfoilUrl(request.counterfoilUrl() != null ? request.counterfoilUrl().trim() : null);
        deposit.setRemarks(request.remarks() != null ? request.remarks().trim() : null);
        deposit.setDepositedByUserId(user.getId());
        deposit.setDepositedByName(user.getFullName());

        CashBankDeposit saved = bankDepositRepository.save(deposit);

        for (CashSettlementBatch b : batches) {
            b.setBankDepositId(saved.getId());

            List<PaymentReceipt> receipts = receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(b.getId());
            List<PaymentReceipt> cashReceipts = receipts.stream()
                .filter(r -> "CASH".equals(r.getPaymentMode()))
                .toList();
            cashReceipts.forEach(r -> r.setSettlementStatus("BANK_DEPOSITED"));
            if (!cashReceipts.isEmpty()) {
                receiptRepository.saveAll(cashReceipts);
            }
            if (miscCashCollectionRepository != null) {
                List<MiscCashCollection> batchMisc = miscCashCollectionRepository
                    .findBySettlementBatchIdOrderByPaymentDateAscIdAsc(b.getId());
                batchMisc.forEach(mc -> mc.setSettlementStatus("BANK_DEPOSITED"));
                if (!batchMisc.isEmpty()) {
                    miscCashCollectionRepository.saveAll(batchMisc);
                }
            }

            // Transition batch to BANK_DEPOSITED only if no instruments remain awaiting deposit
            List<CashSettlementInstrument> batchInstruments = instrumentRepository.findBySettlementBatchIdOrderByIdAsc(b.getId());
            boolean hasUndepositedLegacy = batchInstruments.stream()
                .anyMatch(i -> "ACKNOWLEDGED".equals(i.getClearanceStatus()));
            boolean hasUndepositedNew = paymentInstrumentRepository != null
                && paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(b.getId()).stream()
                    .anyMatch(i -> i.getStatus() == PaymentInstrumentStatus.ACKNOWLEDGED);
            if (!hasUndepositedLegacy && !hasUndepositedNew) {
                b.setStatus(SettlementBatchStatus.BANK_DEPOSITED);
            }
        }
        batchRepository.saveAll(batches);

        auditLogService.record(
            user.getKeycloakUsername(),
            "CASH_BANK_DEPOSIT_RECORDED",
            "CashBankDeposit",
            String.valueOf(saved.getId()),
            "Recorded CASH bank deposit " + depositNumber + " for ₹" + totalDeposit.toPlainString()
                + " (Challan #" + saved.getChallanNumber() + ", " + batches.size() + " batches)");

        return toBankDepositSummary(saved, batches, List.of());
    }

    @Transactional
    public BankDepositSummaryDto recordInstrumentBankDeposit(CreateInstrumentBankDepositRequest request) {
        AppUser user = requireCurrentUser();
        List<Long> uniqueIds = request.instrumentIds().stream().distinct().toList();
        List<CashSettlementInstrument> instruments = instrumentRepository.findAllByIdInForUpdate(uniqueIds);
        if (instruments.size() != uniqueIds.size()) {
            throw new ResourceNotFoundException("One or more Cheque/DD instruments were not found.");
        }

        BigDecimal chequeSum = BigDecimal.ZERO;
        BigDecimal ddSum = BigDecimal.ZERO;
        for (CashSettlementInstrument inst : instruments) {
            if (!"ACKNOWLEDGED".equals(inst.getClearanceStatus())) {
                throw new IllegalStateException(
                    "Instrument #" + inst.getInstrumentNumber() + " must be ACKNOWLEDGED before recording a bank deposit (current: " + inst.getClearanceStatus() + ").");
            }
            if (inst.getBankDepositId() != null) {
                throw new IllegalStateException(
                    "Instrument #" + inst.getInstrumentNumber() + " has already been linked to a bank deposit.");
            }
            if ("CHEQUE".equals(inst.getInstrumentType())) chequeSum = chequeSum.add(inst.getAmount());
            else ddSum = ddSum.add(inst.getAmount());
        }
        BigDecimal totalDeposit = chequeSum.add(ddSum);

        String depositNumber = numberSequenceService.nextBankDepositNumber(request.depositDate().getYear());
        CashBankDeposit deposit = new CashBankDeposit();
        deposit.setDepositNumber(depositNumber);
        deposit.setDepositType("INSTRUMENT");
        deposit.setBankName(request.bankName().trim());
        deposit.setBankAccountNumber(request.bankAccountNumber().trim());
        deposit.setDepositDate(request.depositDate());
        deposit.setDepositMode(request.depositMode().trim());
        deposit.setChallanNumber(request.challanNumber().trim());
        deposit.setUtrReference(request.utrReference() != null ? request.utrReference().trim() : null);
        deposit.setTotalCashAmount(BigDecimal.ZERO);
        deposit.setTotalChequeAmount(chequeSum);
        deposit.setTotalDdAmount(ddSum);
        deposit.setTotalAmount(totalDeposit);
        deposit.setCounterfoilUrl(request.counterfoilUrl() != null ? request.counterfoilUrl().trim() : null);
        deposit.setRemarks(request.remarks() != null ? request.remarks().trim() : null);
        deposit.setDepositedByUserId(user.getId());
        deposit.setDepositedByName(user.getFullName());

        CashBankDeposit saved = bankDepositRepository.save(deposit);

        List<Long> affectedBatchIds = new ArrayList<>();
        for (CashSettlementInstrument inst : instruments) {
            inst.setClearanceStatus("BANK_DEPOSITED");
            inst.setBankDepositId(saved.getId());
            if (!affectedBatchIds.contains(inst.getSettlementBatchId())) {
                affectedBatchIds.add(inst.getSettlementBatchId());
            }
            receiptRepository.findById(inst.getReceiptId()).ifPresent(r -> {
                r.setSettlementStatus("BANK_DEPOSITED");
                receiptRepository.save(r);
            });
        }
        instrumentRepository.saveAll(instruments);

        // Auto-transition any parent batch to BANK_DEPOSITED once both its cash (if > 0) and all instruments are deposited
        List<CashSettlementBatch> affectedBatches = batchRepository.findAllByIdInForUpdate(affectedBatchIds);
        for (CashSettlementBatch b : affectedBatches) {
            if (b.getStatus() == SettlementBatchStatus.SETTLED) {
                boolean cashDepositedOrZero = b.getTotalCashAmount().compareTo(BigDecimal.ZERO) <= 0
                    || b.getBankDepositId() != null;
                List<CashSettlementInstrument> batchInstruments = instrumentRepository.findBySettlementBatchIdOrderByIdAsc(b.getId());
                boolean hasUndepositedInstruments = batchInstruments.stream()
                    .anyMatch(i -> "ACKNOWLEDGED".equals(i.getClearanceStatus()));
                if (cashDepositedOrZero && !hasUndepositedInstruments) {
                    b.setStatus(SettlementBatchStatus.BANK_DEPOSITED);
                    if (b.getBankDepositId() == null) {
                        b.setBankDepositId(saved.getId());
                    }
                }
            }
        }
        batchRepository.saveAll(affectedBatches);

        auditLogService.record(
            user.getKeycloakUsername(),
            "INSTRUMENT_BANK_DEPOSIT_RECORDED",
            "CashBankDeposit",
            String.valueOf(saved.getId()),
            "Recorded INSTRUMENT bank deposit " + depositNumber + " for ₹" + totalDeposit.toPlainString()
                + " (Challan #" + saved.getChallanNumber() + ", " + instruments.size() + " instrument(s))");

        return toBankDepositSummary(saved, affectedBatches, instruments);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. Student Cheque / DD Clearance & Automated Bounce Reversal (Rule #3 + Decisions #4, #7, #8)
    // ─────────────────────────────────────────────────────────────────────────

    public List<InstrumentDto> searchInstruments(String query, String status, boolean mineOnly) {
        List<CashSettlementInstrument> list;
        if (mineOnly || !canViewAllSettlements()) {
            AppUser current = requireCurrentUser();
            list = instrumentRepository.searchInstrumentsByCollector(current.getId(), query, status);
        } else {
            list = instrumentRepository.searchInstruments(query, status);
        }
        List<Long> batchIds = list.stream()
            .map(CashSettlementInstrument::getSettlementBatchId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        Map<Long, String> batchNumbers = batchIds.isEmpty()
            ? Collections.emptyMap()
            : batchRepository.findAllById(batchIds)
                .stream().collect(Collectors.toMap(CashSettlementBatch::getId, CashSettlementBatch::getSettlementNumber));

        List<Long> depositIds = list.stream()
            .map(CashSettlementInstrument::getBankDepositId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        Map<Long, CashBankDeposit> depositsById = depositIds.isEmpty()
            ? Collections.emptyMap()
            : bankDepositRepository.findAllById(depositIds)
                .stream().collect(Collectors.toMap(CashBankDeposit::getId, d -> d));

        return list.stream()
            .map(i -> toInstrumentDto(
                i,
                i.getSettlementBatchId() != null ? batchNumbers.get(i.getSettlementBatchId()) : null,
                i.getBankDepositId() != null ? depositsById.get(i.getBankDepositId()) : null))
            .toList();
    }

    @Transactional
    public InstrumentDto markInstrumentCleared(Long instrumentId, ClearInstrumentRequest request) {
        AppUser user = requireCurrentUser();
        CashSettlementInstrument inst = instrumentRepository.findByIdForUpdate(instrumentId)
            .orElseThrow(() -> new ResourceNotFoundException("Instrument not found: " + instrumentId));

        if (!"BANK_DEPOSITED".equals(inst.getClearanceStatus())) {
            throw new IllegalStateException("Instrument must be BANK_DEPOSITED before marking cleared (current: " + inst.getClearanceStatus() + ").");
        }

        CashSettlementBatch parentBatch = batchRepository.findById(inst.getSettlementBatchId()).orElse(null);
        if (parentBatch != null && Objects.equals(parentBatch.getCollectorUserId(), user.getId())
                && !permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")) {
            throw new AccessDeniedException(
                "Self-clearance is not permitted. Another authorized Accounts Officer or College Admin must mark this cheque cleared.");
        }

        Instant now = Instant.now();
        inst.setClearanceStatus("CLEARED");
        inst.setClearedAt(now);
        inst.setClearedByName(user.getFullName());
        inst.setBankValueDate(request.bankValueDate());
        instrumentRepository.save(inst);

        receiptRepository.findById(inst.getReceiptId()).ifPresent(r -> {
            r.setInstrumentStatus("CLEARED");
            r.setClearedAt(now);
            receiptRepository.save(r);
        });

        auditLogService.record(
            user.getKeycloakUsername(),
            "STUDENT_CHEQUE_CLEARED",
            "CashSettlementInstrument",
            String.valueOf(inst.getId()),
            "Marked " + inst.getInstrumentType() + " #" + inst.getInstrumentNumber()
                + " (Receipt " + inst.getReceiptNumber() + ", ₹" + inst.getAmount().toPlainString() + ") CLEARED on " + request.bankValueDate());

        CashBankDeposit dep = inst.getBankDepositId() != null ? bankDepositRepository.findById(inst.getBankDepositId()).orElse(null) : null;
        return toInstrumentDto(inst, parentBatch != null ? parentBatch.getSettlementNumber() : null, dep);
    }

    @Transactional
    public InstrumentDto markInstrumentBounced(Long instrumentId, BounceInstrumentRequest request) {
        AppUser user = requireCurrentUser();
        CashSettlementInstrument inst = instrumentRepository.findByIdForUpdate(instrumentId)
            .orElseThrow(() -> new ResourceNotFoundException("Instrument not found: " + instrumentId));

        if (!"BANK_DEPOSITED".equals(inst.getClearanceStatus())) {
            throw new IllegalStateException(
                "Instrument must be BANK_DEPOSITED before marking bounced with a Bank Return Memo (current: " + inst.getClearanceStatus() + ").");
        }

        CashSettlementBatch parentBatch = batchRepository.findById(inst.getSettlementBatchId()).orElse(null);
        if (parentBatch != null && Objects.equals(parentBatch.getCollectorUserId(), user.getId())
                && !permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")) {
            throw new AccessDeniedException(
                "Self-bounce is not permitted. Another authorized Accounts Officer or College Admin must mark this cheque bounced.");
        }

        // Guard against double-reversal if an APPROVED or in-flight OneBook refund already exists for this receipt
        List<FeeRefund> activeOrPaidRefunds = refundRepository.findByStatusIn(List.of("APPROVED", "PAYMENT_IN_PROGRESS")).stream()
            .filter(rf -> inst.getReceiptNumber().equals(rf.getOriginalReceiptNumber()))
            .toList();
        if (!activeOrPaidRefunds.isEmpty()) {
            throw new IllegalStateException(
                "Cannot mark cheque bounced: an APPROVED or in-progress refund already exists for receipt "
                + inst.getReceiptNumber() + ". Please reconcile with Accounts before reversing.");
        }

        Instant now = Instant.now();
        String reasonLabel = request.bounceReasonCode().name() + ": " + request.bounceRemarks().trim();

        inst.setClearanceStatus("BOUNCED");
        inst.setBouncedAt(now);
        inst.setBouncedByName(user.getFullName());
        inst.setBounceReasonCode(request.bounceReasonCode().name());
        inst.setBounceRemarks(request.bounceRemarks().trim());
        inst.setBankReturnMemoRef(request.bankReturnMemoRef().trim());
        instrumentRepository.save(inst);

        // 1. Update PaymentReceipt status
        receiptRepository.findById(inst.getReceiptId()).ifPresent(r -> {
            r.setInstrumentStatus("BOUNCED");
            r.setBouncedAt(now);
            r.setBounceReason(reasonLabel);
            r.setBankReturnMemoRef(request.bankReturnMemoRef().trim());
            receiptRepository.save(r);
        });

        // 2. Soft-reverse Student FeeInstallment rows -> automatically restores student's exact pending due balance (Decision #8: no auto-penalty)
        List<FeeInstallment> installments = installmentRepository.findByReceiptNumber(inst.getReceiptNumber());
        for (FeeInstallment fi : installments) {
            if (fi.getRefundedAt() == null) {
                fi.setRefundedAt(now);
                fi.setRefundNumber("BOUNCED-" + inst.getReceiptNumber());
                fi.setRemarks((fi.getRemarks() != null ? fi.getRemarks() + " | " : "")
                    + "CHEQUE BOUNCED (" + request.bounceReasonCode().name() + ", Memo: " + request.bankReturnMemoRef().trim() + ")");
            }
        }
        installmentRepository.saveAll(installments);

        // 3. Auto-cancel any PENDING or PAYMENT_FAILED refund (e.g. AUTO_EXCESS) linked to this bounced instrument
        List<FeeRefund> cancellableRefunds = refundRepository.findByStatusIn(List.of("PENDING", "PAYMENT_FAILED")).stream()
            .filter(rf -> inst.getReceiptNumber().equals(rf.getOriginalReceiptNumber()))
            .toList();
        for (FeeRefund rf : cancellableRefunds) {
            rf.setStatus("REJECTED");
            rf.setRejectionReason("Auto-cancelled: underlying " + inst.getInstrumentType() + " bounced at bank (" + request.bankReturnMemoRef().trim() + ")");
            rf.setApprovedBy(user.getFullName());
            rf.setApprovedAt(now);
        }
        if (!cancellableRefunds.isEmpty()) {
            refundRepository.saveAll(cancellableRefunds);
        }

        auditLogService.record(
            user.getKeycloakUsername(),
            "STUDENT_CHEQUE_BOUNCED_FEE_REVERSED",
            "CashSettlementInstrument",
            String.valueOf(inst.getId()),
            "Marked " + inst.getInstrumentType() + " #" + inst.getInstrumentNumber()
                + " (Student: " + inst.getStudentName() + ", Receipt: " + inst.getReceiptNumber()
                + ", ₹" + inst.getAmount().toPlainString() + ") BOUNCED [" + reasonLabel
                + "]. Reversed " + installments.size() + " installment(s).");

        CashBankDeposit dep = inst.getBankDepositId() != null ? bankDepositRepository.findById(inst.getBankDepositId()).orElse(null) : null;
        return toInstrumentDto(inst, parentBatch != null ? parentBatch.getSettlementNumber() : null, dep);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 5. Mid-Shift Cashier Drawer Handover (Rule #4 / Rule #8)
    // ─────────────────────────────────────────────────────────────────────────

    public List<EligibleReceiverDto> getEligibleHandoverReceivers() {
        AppUser current = requireCurrentUser();
        return appUserRepository.findActiveUsersWithAnyPermission(current.getId(), HANDOVER_RECEIVER_PERMISSIONS)
            .stream()
            .filter(u -> u.getAppRole() != null)
            .sorted(Comparator.comparing(AppUser::getFullName, Comparator.nullsLast(String::compareToIgnoreCase)))
            .map(u -> new EligibleReceiverDto(
                u.getId(),
                u.getFullName(),
                u.getKeycloakUsername(),
                u.getAppRole().getDisplayName() != null ? u.getAppRole().getDisplayName() : u.getAppRole().getName()))
            .toList();
    }

    @Transactional
    public DrawerHandoverDto initiateDrawerHandover(CreateDrawerHandoverRequest request) {
        AppUser fromUser = requireCurrentUser();
        if (Objects.equals(fromUser.getId(), request.toUserId())) {
            throw new IllegalStateException("You cannot hand over your drawer to yourself.");
        }
        AppUser toUser = appUserRepository.findById(request.toUserId())
            .orElseThrow(() -> new ResourceNotFoundException("Receiver user not found: " + request.toUserId()));
        if (!toUser.isActive()) {
            throw new IllegalStateException("Receiver user account is not active.");
        }
        if (!appUserRepository.userHasAnyPermission(toUser.getId(), HANDOVER_RECEIVER_PERMISSIONS)) {
            throw new IllegalStateException(
                "Selected receiver (" + toUser.getFullName() + ") is not authorized to accept a cash drawer handover. "
                + "Please select an active Cashier or College Admin.");
        }
        if (drawerHandoverRepository.existsByFromUserIdAndStatus(fromUser.getId(), DrawerHandoverStatus.PENDING_ACCEPTANCE)) {
            throw new IllegalStateException("You already have a pending drawer handover awaiting acceptance.");
        }
        if (drawerHandoverRepository.existsByFromUserIdAndStatus(toUser.getId(), DrawerHandoverStatus.PENDING_ACCEPTANCE)) {
            throw new IllegalStateException(
                "Selected receiver (" + toUser.getFullName() + ") currently has an outgoing drawer handover pending acceptance.");
        }

        // Unconfirmed Misc Cash Draft Guard (Option B + V6): block handover if outgoing collector has any unconfirmed drafts
        List<MiscCashCollection> outgoingDrafts = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findDraftsByCollector(fromUser.getId())
            : List.of();
        if (!outgoingDrafts.isEmpty()) {
            BigDecimal draftSum = outgoingDrafts.stream()
                .map(MiscCashCollection::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            throw new IllegalStateException(
                "Cannot initiate drawer handover: You have " + outgoingDrafts.size()
                + " unconfirmed Misc Cash draft(s) totaling ₹" + draftSum.toPlainString()
                + ". Please confirm (or have Admin void) all pending drafts first.");
        }

        // Decision #5 (Anti Hot-Potato): Prior-day unsettled receipts/misc cash/instruments cannot be handed over peer-to-peer;
        // only emergency handover to a College Admin (CASH_SETTLEMENT_OVERRIDE) is allowed.
        List<PaymentReceipt> priorDay = receiptRepository.findPriorDayUnsettledByCustodian(fromUser.getId(), startOfToday());
        List<PaymentInstrument> priorDayInst = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findPriorDayUnsettledByCustodian(fromUser.getId(), LocalDate.now(INSTITUTION_ZONE))
            : List.of();
        List<MiscCashCollection> priorDayMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findPriorDayUnsettledByCustodian(fromUser.getId(), startOfToday())
            : List.of();
        if ((!priorDay.isEmpty() || !priorDayInst.isEmpty() || !priorDayMisc.isEmpty())
                && !appUserRepository.userHasAnyPermission(toUser.getId(), List.of("CASH_SETTLEMENT_OVERRIDE"))) {
            throw new IllegalStateException(
                "You have " + (priorDay.size() + priorDayInst.size() + priorDayMisc.size()) + " prior-day unsettled receipt(s)/misc cash. Prior-day collections must be settled directly with Accounts "
                + "(or handed over in an emergency to College Admin only — peer cashier handover is not permitted).");
        }

        List<PaymentReceipt> unsettled = receiptRepository
            .findByCustodianAndSettlementStatusForUpdate(fromUser.getId(), "UNSETTLED");
        List<PaymentInstrument> unsettledInst = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findByCustodianAndStatusForUpdate(fromUser.getId(), PaymentInstrumentStatus.RECEIVED)
            : List.of();
        List<MiscCashCollection> unsettledMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findByCustodianAndSettlementStatusForUpdate(fromUser.getId(), "UNSETTLED")
            : List.of();
        if (unsettled.isEmpty() && unsettledInst.isEmpty() && unsettledMisc.isEmpty()) {
            throw new IllegalStateException("You have no unsettled physical receipts, misc cash collections, or cheques/DDs to hand over.");
        }

        BigDecimal cashSum = BigDecimal.ZERO;
        BigDecimal chequeSum = BigDecimal.ZERO;
        BigDecimal ddSum = BigDecimal.ZERO;
        for (PaymentReceipt r : unsettled) {
            if ("CASH".equals(r.getPaymentMode())) cashSum = cashSum.add(r.getAmountPaid());
            else if ("CHEQUE".equals(r.getPaymentMode())) chequeSum = chequeSum.add(r.getAmountPaid());
            else if ("DEMAND_DRAFT".equals(r.getPaymentMode())) ddSum = ddSum.add(r.getAmountPaid());
        }
        for (PaymentInstrument pi : unsettledInst) {
            if ("CHEQUE".equals(pi.getInstrumentType())) chequeSum = chequeSum.add(pi.getAmount());
            else if ("DEMAND_DRAFT".equals(pi.getInstrumentType())) ddSum = ddSum.add(pi.getAmount());
        }
        for (MiscCashCollection mc : unsettledMisc) {
            cashSum = cashSum.add(mc.getTotalAmount());
        }
        BigDecimal total = cashSum.add(chequeSum).add(ddSum);

        if (cashSum.compareTo(BigDecimal.ZERO) > 0) {
            validateDenominations(request.denominations(), cashSum, "Handover cash denomination breakdown");
        }

        String handoverNumber = numberSequenceService.nextCashHandoverNumber(LocalDate.now().getYear());
        CashDrawerHandover handover = new CashDrawerHandover();
        handover.setHandoverNumber(handoverNumber);
        handover.setFromUserId(fromUser.getId());
        handover.setFromUserName(fromUser.getFullName());
        handover.setToUserId(toUser.getId());
        handover.setToUserName(toUser.getFullName());
        handover.setReceiptCount(unsettled.size() + unsettledInst.size() + unsettledMisc.size());
        handover.setInstrumentCount(unsettledInst.size());
        handover.setTotalCashAmount(cashSum);
        handover.setTotalChequeAmount(chequeSum);
        handover.setTotalDdAmount(ddSum);
        handover.setTotalAmount(total);
        handover.setDenominationJson(serializeDenominations(request.denominations()));
        handover.setHandoverReason(request.handoverReason().trim());
        handover.setStatus(DrawerHandoverStatus.PENDING_ACCEPTANCE);

        CashDrawerHandover saved = drawerHandoverRepository.save(handover);
        for (PaymentReceipt r : unsettled) {
            r.setSettlementStatus("PENDING_PEER_HANDOVER");
            r.setLastHandoverId(saved.getId());
        }
        receiptRepository.saveAll(unsettled);
        if (!unsettledInst.isEmpty() && paymentInstrumentRepository != null) {
            for (PaymentInstrument pi : unsettledInst) {
                pi.setStatus(PaymentInstrumentStatus.PENDING_PEER_HANDOVER);
                pi.setLastHandoverId(saved.getId());
            }
            paymentInstrumentRepository.saveAll(unsettledInst);
        }
        if (!unsettledMisc.isEmpty() && miscCashCollectionRepository != null) {
            for (MiscCashCollection mc : unsettledMisc) {
                mc.setSettlementStatus("PENDING_PEER_HANDOVER");
                mc.setLastHandoverId(saved.getId());
            }
            miscCashCollectionRepository.saveAll(unsettledMisc);
        }

        auditLogService.record(
            fromUser.getKeycloakUsername(),
            "CASH_DRAWER_HANDOVER_INITIATED",
            "CashDrawerHandover",
            String.valueOf(saved.getId()),
            "Initiated drawer handover " + handoverNumber + " to " + toUser.getFullName()
                + " (" + unsettled.size() + " receipts, " + unsettledMisc.size() + " misc cash, "
                + unsettledInst.size() + " instruments, ₹" + total.toPlainString() + ")");

        return toHandoverDto(saved, unsettled, unsettledInst, unsettledMisc);
    }

    @Transactional
    public DrawerHandoverDto acceptDrawerHandover(Long handoverId, RespondDrawerHandoverRequest request) {
        AppUser receiver = requireCurrentUser();
        CashDrawerHandover handover = drawerHandoverRepository.findByIdForUpdate(handoverId)
            .orElseThrow(() -> new ResourceNotFoundException("Drawer handover not found: " + handoverId));

        if (!Objects.equals(handover.getToUserId(), receiver.getId())) {
            throw new AccessDeniedException("Only the designated receiver (" + handover.getToUserName() + ") can accept this handover.");
        }
        if (handover.getStatus() != DrawerHandoverStatus.PENDING_ACCEPTANCE) {
            throw new IllegalStateException("This handover is already " + handover.getStatus());
        }

        handover.setStatus(DrawerHandoverStatus.ACCEPTED);
        handover.setRespondedAt(Instant.now());
        handover.setResponseRemarks(request != null && request.remarks() != null ? request.remarks().trim() : null);
        drawerHandoverRepository.save(handover);

        // Transfer physical custody (current_custodian_user_id) while preserving original collected_by_user_id
        List<PaymentReceipt> receipts = receiptRepository.findByLastHandoverIdOrderByPaymentDateAscIdAsc(handoverId);
        for (PaymentReceipt r : receipts) {
            if ("PENDING_PEER_HANDOVER".equals(r.getSettlementStatus())) {
                r.setCurrentCustodianUserId(receiver.getId());
                r.setCurrentCustodianName(receiver.getFullName());
                r.setSettlementStatus("UNSETTLED");
            }
        }
        receiptRepository.saveAll(receipts);

        List<PaymentInstrument> handoverInst = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findByLastHandoverIdAndStatus(handoverId, PaymentInstrumentStatus.PENDING_PEER_HANDOVER)
            : List.of();
        for (PaymentInstrument pi : handoverInst) {
            pi.setCurrentCustodianUserId(receiver.getId());
            pi.setCurrentCustodianName(receiver.getFullName());
            pi.setStatus(PaymentInstrumentStatus.RECEIVED);
        }
        if (!handoverInst.isEmpty()) paymentInstrumentRepository.saveAll(handoverInst);

        List<MiscCashCollection> handoverMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findByLastHandoverIdOrderByPaymentDateAscIdAsc(handoverId)
            : List.of();
        for (MiscCashCollection mc : handoverMisc) {
            if ("PENDING_PEER_HANDOVER".equals(mc.getSettlementStatus())) {
                mc.setCurrentCustodianUserId(receiver.getId());
                mc.setCurrentCustodianName(receiver.getFullName());
                mc.setSettlementStatus("UNSETTLED");
            }
        }
        if (!handoverMisc.isEmpty() && miscCashCollectionRepository != null) {
            miscCashCollectionRepository.saveAll(handoverMisc);
        }

        auditLogService.record(
            receiver.getKeycloakUsername(),
            "CASH_DRAWER_HANDOVER_ACCEPTED",
            "CashDrawerHandover",
            String.valueOf(handover.getId()),
            "Accepted drawer handover " + handover.getHandoverNumber() + " from " + handover.getFromUserName()
                + " (" + receipts.size() + " receipts, " + handoverMisc.size() + " misc cash, "
                + handoverInst.size() + " instruments, ₹" + handover.getTotalAmount().toPlainString() + ")");

        return toHandoverDto(handover, receipts, handoverInst, handoverMisc);
    }

    @Transactional
    public DrawerHandoverDto rejectOrCancelDrawerHandover(Long handoverId, boolean isCancel, RespondDrawerHandoverRequest request) {
        AppUser actor = requireCurrentUser();
        CashDrawerHandover handover = drawerHandoverRepository.findByIdForUpdate(handoverId)
            .orElseThrow(() -> new ResourceNotFoundException("Drawer handover not found: " + handoverId));

        if (handover.getStatus() != DrawerHandoverStatus.PENDING_ACCEPTANCE) {
            throw new IllegalStateException("Only PENDING_ACCEPTANCE handovers can be " + (isCancel ? "cancelled" : "rejected") + ".");
        }
        if (isCancel && !Objects.equals(handover.getFromUserId(), actor.getId())) {
            throw new AccessDeniedException("Only the initiating cashier can cancel this handover.");
        }
        if (!isCancel && !Objects.equals(handover.getToUserId(), actor.getId())) {
            throw new AccessDeniedException("Only the designated receiver can reject this handover.");
        }

        handover.setStatus(isCancel ? DrawerHandoverStatus.CANCELLED : DrawerHandoverStatus.REJECTED);
        handover.setRespondedAt(Instant.now());
        handover.setResponseRemarks(request != null && request.remarks() != null ? request.remarks().trim() : null);
        drawerHandoverRepository.save(handover);

        List<PaymentReceipt> receipts = receiptRepository.findByLastHandoverIdOrderByPaymentDateAscIdAsc(handoverId);
        for (PaymentReceipt r : receipts) {
            if ("PENDING_PEER_HANDOVER".equals(r.getSettlementStatus())) {
                r.setSettlementStatus("UNSETTLED");
                r.setLastHandoverId(null);
            }
        }
        receiptRepository.saveAll(receipts);

        List<PaymentInstrument> handoverInst = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findByLastHandoverIdAndStatus(handoverId, PaymentInstrumentStatus.PENDING_PEER_HANDOVER)
            : List.of();
        for (PaymentInstrument pi : handoverInst) {
            pi.setStatus(PaymentInstrumentStatus.RECEIVED);
            pi.setLastHandoverId(null);
        }
        if (!handoverInst.isEmpty()) paymentInstrumentRepository.saveAll(handoverInst);

        List<MiscCashCollection> handoverMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findByLastHandoverIdOrderByPaymentDateAscIdAsc(handoverId)
            : List.of();
        for (MiscCashCollection mc : handoverMisc) {
            if ("PENDING_PEER_HANDOVER".equals(mc.getSettlementStatus())) {
                mc.setSettlementStatus("UNSETTLED");
                mc.setLastHandoverId(null);
            }
        }
        if (!handoverMisc.isEmpty() && miscCashCollectionRepository != null) {
            miscCashCollectionRepository.saveAll(handoverMisc);
        }

        auditLogService.record(
            actor.getKeycloakUsername(),
            isCancel ? "CASH_DRAWER_HANDOVER_CANCELLED" : "CASH_DRAWER_HANDOVER_REJECTED",
            "CashDrawerHandover",
            String.valueOf(handover.getId()),
            (isCancel ? "Cancelled" : "Rejected") + " drawer handover " + handover.getHandoverNumber());

        return toHandoverDto(handover, receipts, handoverInst, handoverMisc);
    }

    public List<DrawerHandoverDto> getMyHandovers() {
        AppUser user = requireCurrentUser();
        return drawerHandoverRepository.findByFromUserIdOrToUserIdOrderByCreatedAtDesc(user.getId(), user.getId())
            .stream()
            .map(h -> toHandoverDto(
                h,
                receiptRepository.findByLastHandoverIdOrderByPaymentDateAscIdAsc(h.getId()),
                paymentInstrumentRepository != null
                    ? paymentInstrumentRepository.findByLastHandoverIdAndStatus(h.getId(), PaymentInstrumentStatus.PENDING_PEER_HANDOVER)
                    : List.of(),
                miscCashCollectionRepository != null
                    ? miscCashCollectionRepository.findByLastHandoverIdOrderByPaymentDateAscIdAsc(h.getId())
                    : List.of()))
            .toList();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 6. College Admin 24-Hour Emergency Override (Decision #3)
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public ActiveOverrideInfo grantOverride(GrantOverrideRequest request) {
        AppUser admin = requireCurrentUser();
        AppUser collector = appUserRepository.findById(request.collectorUserId())
            .orElseThrow(() -> new ResourceNotFoundException("Collector user not found: " + request.collectorUserId()));

        // Guardrail 1: No back-to-back override without intermediate settlement
        Optional<SettlementAdminOverride> latestOpt = overrideRepository
            .findTopByCollectorUserIdOrderByCreatedAtDescIdDesc(collector.getId());
        if (latestOpt.isPresent()) {
            SettlementAdminOverride latest = latestOpt.get();
            if ("ACTIVE".equals(latest.getStatus()) && latest.getValidUntil().isAfter(Instant.now())) {
                throw new IllegalStateException("This collector already has an active override valid until " + latest.getValidUntil());
            }
            if (!"CONSUMED_BY_SETTLEMENT".equals(latest.getStatus()) && !"REVOKED".equals(latest.getStatus())) {
                throw new IllegalStateException(
                    "Back-to-back emergency overrides are strictly prohibited. "
                    + collector.getFullName() + " must settle their pending batch before another override can be granted.");
            }
        }

        // Guardrail 2: Collector must actually have prior-day unsettled receipts/misc cash/instruments, and TOTAL unsettled custody must be within cap
        List<PaymentReceipt> priorDay = receiptRepository
            .findPriorDayUnsettledByCustodian(collector.getId(), startOfToday());
        List<PaymentInstrument> priorDayInst = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findPriorDayUnsettledByCustodian(collector.getId(), LocalDate.now(INSTITUTION_ZONE))
            : List.of();
        List<MiscCashCollection> priorDayMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findPriorDayUnsettledByCustodian(collector.getId(), startOfToday())
            : List.of();
        if (priorDay.isEmpty() && priorDayInst.isEmpty() && priorDayMisc.isEmpty()) {
            throw new IllegalStateException(
                collector.getFullName() + " has no prior-day unsettled receipts or misc cash and is not blocked — an emergency override is not required.");
        }
        List<PaymentReceipt> allUnsettled = receiptRepository.findAllUnsettledByCustodian(collector.getId());
        List<PaymentInstrument> allUnsettledInst = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findByCustodianAndStatus(collector.getId(), PaymentInstrumentStatus.RECEIVED)
            : List.of();
        List<MiscCashCollection> allUnsettledMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findAllUnsettledByCustodian(collector.getId())
            : List.of();
        BigDecimal totalUnsettled = allUnsettled.stream()
            .map(PaymentReceipt::getAmountPaid)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .add(allUnsettledInst.stream()
                .map(PaymentInstrument::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add))
            .add(allUnsettledMisc.stream()
                .map(MiscCashCollection::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        BigDecimal maxExposure = resolveOverrideMaxAmount();
        if (totalUnsettled.compareTo(maxExposure) > 0) {
            throw new IllegalStateException(
                "Total unsettled exposure (₹" + totalUnsettled.toPlainString()
                + ") exceeds the configured emergency override cap of ₹" + maxExposure.toPlainString()
                + ". The pending cash must be settled before collecting further payments.");
        }

        // Guardrail 3: Max 24-hour validity (expires at end of today 23:59:59 IST)
        Instant now = Instant.now();
        Instant endOfToday = ZonedDateTime.now(INSTITUTION_ZONE)
            .toLocalDate().atTime(23, 59, 59).atZone(INSTITUTION_ZONE).toInstant();
        Instant validUntil = endOfToday.isAfter(now) ? endOfToday : now.plusSeconds(86400);

        SettlementAdminOverride override = new SettlementAdminOverride();
        override.setCollectorUserId(collector.getId());
        override.setCollectorName(collector.getFullName());
        override.setApprovedByUserId(admin.getId());
        override.setApprovedByName(admin.getFullName());
        override.setUnsettledAmountAtGrant(totalUnsettled);
        override.setUnsettledReceiptCount(allUnsettled.size() + allUnsettledMisc.size());
        override.setReasonCode(request.reasonCode());
        override.setReasonRemarks(request.reasonRemarks().trim());
        override.setValidFrom(now);
        override.setValidUntil(validUntil);
        override.setStatus("ACTIVE");

        SettlementAdminOverride saved = overrideRepository.save(override);

        auditLogService.record(
            admin.getKeycloakUsername(),
            "CASH_SETTLEMENT_OVERRIDE_GRANTED",
            "SettlementAdminOverride",
            String.valueOf(saved.getId()),
            "Granted 24h emergency override to " + collector.getFullName()
                + " (Total Unsettled: ₹" + totalUnsettled.toPlainString() + ", Reason: " + request.reasonCode()
                + " — " + request.reasonRemarks().trim() + ")");

        return toOverrideInfo(saved);
    }

    @Transactional
    public ActiveOverrideInfo revokeOverride(Long overrideId, RevokeOverrideRequest request) {
        AppUser admin = requireCurrentUser();
        SettlementAdminOverride override = overrideRepository.findByIdForUpdate(overrideId)
            .orElseThrow(() -> new ResourceNotFoundException("Override not found: " + overrideId));

        if (!"ACTIVE".equals(override.getStatus())) {
            throw new IllegalStateException("Only ACTIVE overrides can be revoked (current: " + override.getStatus() + ").");
        }
        if (override.getValidUntil() != null && !override.getValidUntil().isAfter(Instant.now())) {
            override.setStatus("EXPIRED");
            overrideRepository.save(override);
            throw new IllegalStateException("This override has already expired.");
        }

        override.setStatus("REVOKED");
        override.setRevokedByName(admin.getFullName());
        override.setRevokedAt(Instant.now());
        override.setRevokeReason(request.reason().trim());
        SettlementAdminOverride saved = overrideRepository.save(override);

        auditLogService.record(
            admin.getKeycloakUsername(),
            "CASH_SETTLEMENT_OVERRIDE_REVOKED",
            "SettlementAdminOverride",
            String.valueOf(saved.getId()),
            "Revoked emergency override for " + saved.getCollectorName() + ": " + request.reason().trim());

        return toOverrideInfo(saved);
    }

    public OverrideConfigDto getOverrideConfig() {
        return new OverrideConfigDto(resolveOverrideMaxAmount(), OVERRIDE_MAX_AMOUNT_CONFIG_KEY);
    }

    public List<ActiveOverrideInfo> listOverrides() {
        return overrideRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
            .map(this::toOverrideInfo)
            .toList();
    }

    public List<CollectorUnsettledSummaryDto> getUnsettledCollectorsSummary() {
        Instant todayStart = startOfToday();
        List<PaymentReceipt> allUnsettled = receiptRepository.findAllUnsettledPhysicalReceipts();
        List<MiscCashCollection> allUnsettledMisc = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findAllUnsettledCashCollections()
            : List.of();
        List<MiscCashCollection> allPriorDrafts = miscCashCollectionRepository != null
            ? miscCashCollectionRepository.findAllPriorDayDrafts(todayStart)
            : List.of();

        Map<Long, List<PaymentReceipt>> receiptsByCustodian = allUnsettled.stream()
            .collect(Collectors.groupingBy(PaymentReceipt::getCurrentCustodianUserId));
        Map<Long, List<MiscCashCollection>> miscByCustodian = allUnsettledMisc.stream()
            .collect(Collectors.groupingBy(MiscCashCollection::getCurrentCustodianUserId));
        Map<Long, List<MiscCashCollection>> draftsByCollector = allPriorDrafts.stream()
            .collect(Collectors.groupingBy(MiscCashCollection::getCollectedByUserId));

        Set<Long> allUserIds = new java.util.LinkedHashSet<>();
        allUserIds.addAll(receiptsByCustodian.keySet());
        allUserIds.addAll(miscByCustodian.keySet());
        allUserIds.addAll(draftsByCollector.keySet());

        List<CollectorUnsettledSummaryDto> result = new ArrayList<>();
        for (Long userId : allUserIds) {
            List<PaymentReceipt> receipts = receiptsByCustodian.getOrDefault(userId, List.of());
            List<MiscCashCollection> miscs = miscByCustodian.getOrDefault(userId, List.of());
            List<MiscCashCollection> priorDrafts = draftsByCollector.getOrDefault(userId, List.of());

            String fallbackName = !receipts.isEmpty() ? receipts.getFirst().getCurrentCustodianName()
                : (!miscs.isEmpty() ? miscs.getFirst().getCurrentCustodianName()
                    : priorDrafts.getFirst().getCollectedByName());
            String name = appUserRepository.findById(userId).map(AppUser::getFullName).orElse(fallbackName);

            int priorCount = (int) receipts.stream().filter(r -> r.getCreatedAt() != null && r.getCreatedAt().isBefore(todayStart)).count()
                + (int) miscs.stream().filter(m -> m.getCreatedAt() != null && m.getCreatedAt().isBefore(todayStart)).count();
            BigDecimal sum = receipts.stream().map(PaymentReceipt::getAmountPaid).reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(miscs.stream().map(MiscCashCollection::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            LocalDate oldest = resolveOldestDate(receipts, List.of(), miscs);
            if (oldest == null && !priorDrafts.isEmpty()) {
                oldest = priorDrafts.stream().map(MiscCashCollection::getPaymentDate).min(LocalDate::compareTo).orElse(null);
            }

            List<SettlementAdminOverride> active = overrideRepository.findActiveOverrides(userId, Instant.now());
            ActiveOverrideInfo ov = active.isEmpty() ? null : toOverrideInfo(active.getFirst());
            boolean blocked = !priorDrafts.isEmpty() || (priorCount > 0 && ov == null);

            result.add(new CollectorUnsettledSummaryDto(
                userId, name, receipts.size() + miscs.size(), priorCount, sum, oldest, blocked, ov, priorDrafts.size()));
        }
        result.sort(Comparator.comparing(CollectorUnsettledSummaryDto::blocked).reversed()
            .thenComparing(CollectorUnsettledSummaryDto::totalUnsettledAmount).reversed());
        return result;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 7. Query Helpers (Batches & Bank Deposits)
    // ─────────────────────────────────────────────────────────────────────────

    public List<SettlementBatchSummaryDto> listBatches(boolean mineOnly, String statusFilter) {
        AppUser current = requireCurrentUser();
        boolean effectiveMineOnly = mineOnly || !canViewAllSettlements();

        List<CashSettlementBatch> batches;
        if (effectiveMineOnly) {
            batches = batchRepository.findByCollectorUserIdOrderByCreatedAtDescIdDesc(current.getId());
        } else if (statusFilter != null && !statusFilter.isBlank()) {
            List<SettlementBatchStatus> statuses = List.of(statusFilter.split(",")).stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(SettlementBatchStatus::valueOf)
                .toList();
            batches = batchRepository.findByStatusInOrderByCreatedAtDescIdDesc(statuses);
        } else {
            batches = batchRepository.findAllByOrderByCreatedAtDescIdDesc();
        }

        List<Long> depositIds = batches.stream()
            .map(CashSettlementBatch::getBankDepositId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        Map<Long, CashBankDeposit> depositsById = depositIds.isEmpty()
            ? Collections.emptyMap()
            : bankDepositRepository.findAllById(depositIds)
                .stream().collect(Collectors.toMap(CashBankDeposit::getId, d -> d));

        return batches.stream()
            .map(b -> toBatchSummary(
                b,
                b.getBankDepositId() != null ? depositsById.get(b.getBankDepositId()) : null,
                current.getId()))
            .toList();
    }

    public SettlementBatchDetailDto getBatchDetail(Long batchId) {
        AppUser current = requireCurrentUser();
        CashSettlementBatch batch = batchRepository.findById(batchId)
            .orElseThrow(() -> new ResourceNotFoundException("Settlement batch not found: " + batchId));

        if (!canViewAllSettlements() && !Objects.equals(batch.getCollectorUserId(), current.getId())) {
            throw new AccessDeniedException("You do not have permission to view another collector's settlement batch.");
        }

        CashBankDeposit deposit = batch.getBankDepositId() != null
            ? bankDepositRepository.findById(batch.getBankDepositId()).orElse(null) : null;

        List<CollectorReceiptItem> receipts = new ArrayList<>();
        receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(batchId)
            .stream().map(this::toReceiptItem).forEach(receipts::add);
        if (miscCashCollectionRepository != null) {
            miscCashCollectionRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(batchId)
                .stream().map(this::toCollectorItemFromMisc).forEach(receipts::add);
        }
        if (receipts.isEmpty() && batch.getStatus() == SettlementBatchStatus.REJECTED
                && batch.getRejectedReceiptsJson() != null && !batch.getRejectedReceiptsJson().isBlank()) {
            receipts = deserializeRejectedReceipts(batch.getRejectedReceiptsJson());
        }

        List<DenominationLineDto> denoms = denominationRepository
            .findBySettlementBatchIdOrderByDenominationValueDesc(batchId)
            .stream().map(d -> new DenominationLineDto(d.getStage(), d.getDenominationValue(), d.getNoteCount(), d.getLineTotal()))
            .toList();

        List<CashSettlementInstrument> instEntities = instrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId);
        List<PaymentInstrument> newInstEntities = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(batchId)
            : List.of();

        List<Long> allInstDepIds = new ArrayList<>();
        instEntities.stream().map(CashSettlementInstrument::getBankDepositId).filter(Objects::nonNull).forEach(allInstDepIds::add);
        newInstEntities.stream().map(PaymentInstrument::getBankDepositId).filter(Objects::nonNull).forEach(allInstDepIds::add);
        Map<Long, CashBankDeposit> instDeposits = allInstDepIds.isEmpty()
            ? Collections.emptyMap()
            : bankDepositRepository.findAllById(allInstDepIds.stream().distinct().toList())
                .stream().collect(Collectors.toMap(CashBankDeposit::getId, d -> d));

        List<InstrumentDto> instruments = new ArrayList<>();
        newInstEntities.stream()
            .map(pi -> toInstrumentDtoFromPaymentInstrument(
                pi,
                batch.getSettlementNumber(),
                pi.getBankDepositId() != null ? instDeposits.get(pi.getBankDepositId()) : null))
            .forEach(instruments::add);
        instEntities.stream()
            .map(i -> toInstrumentDto(
                i,
                batch.getSettlementNumber(),
                i.getBankDepositId() != null ? instDeposits.get(i.getBankDepositId()) : null))
            .forEach(instruments::add);

        BankDepositSummaryDto depositDto = deposit != null
            ? toBankDepositSummary(deposit, batchRepository.findByBankDepositId(deposit.getId()), instrumentRepository.findByBankDepositId(deposit.getId()))
            : null;

        return new SettlementBatchDetailDto(toBatchSummary(batch, deposit, current.getId()), receipts, denoms, instruments, depositDto);
    }

    public List<BankDepositSummaryDto> listBankDeposits() {
        List<CashBankDeposit> deposits = bankDepositRepository.findAllByOrderByDepositDateDescIdDesc();
        return deposits.stream()
            .map(d -> toBankDepositSummary(d, batchRepository.findByBankDepositId(d.getId()), instrumentRepository.findByBankDepositId(d.getId())))
            .toList();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Internal Utilities
    // ─────────────────────────────────────────────────────────────────────────

    private Instant startOfToday() {
        return LocalDate.now(INSTITUTION_ZONE).atStartOfDay(INSTITUTION_ZONE).toInstant();
    }

    private boolean canViewAllSettlements() {
        return permSecurityBean.hasAny(
            "CASH_SETTLEMENT_VIEW",
            "CASH_SETTLEMENT_ACKNOWLEDGE",
            "CASH_SETTLEMENT_BANK_DEPOSIT",
            "CASH_SETTLEMENT_OVERRIDE");
    }

    private List<CollectorReceiptItem> deserializeRejectedReceipts(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<CollectorReceiptItem>>() {});
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private AppUser requireCurrentUser() {
        return currentUserResolver.resolveCurrentUser()
            .orElseThrow(() -> new AccessDeniedException("Unable to resolve current authenticated user account."));
    }

    private BigDecimal resolveOverrideMaxAmount() {
        return systemConfigurationService.findByKey(OVERRIDE_MAX_AMOUNT_CONFIG_KEY)
            .map(cfg -> {
                try {
                    return new BigDecimal(cfg.configValue().trim());
                } catch (Exception ignored) {
                    return DEFAULT_OVERRIDE_MAX_AMOUNT;
                }
            })
            .orElse(DEFAULT_OVERRIDE_MAX_AMOUNT);
    }

    private void validateDenominations(Map<Integer, Integer> denominations, BigDecimal expectedCash, String label) {
        if (denominations == null || denominations.isEmpty()) {
            throw new IllegalStateException(label + " is required when cash amount is greater than zero.");
        }
        long sum = 0L;
        for (Map.Entry<Integer, Integer> e : denominations.entrySet()) {
            int denom = e.getKey() != null ? e.getKey() : 0;
            int count = e.getValue() != null ? e.getValue() : 0;
            if (count < 0) {
                throw new IllegalStateException("Denomination count cannot be negative.");
            }
            sum += (long) denom * count;
        }
        if (BigDecimal.valueOf(sum).compareTo(expectedCash) != 0) {
            throw new IllegalStateException(
                label + " total (₹" + sum + ") does not match expected cash amount (₹" + expectedCash.toPlainString() + ").");
        }
    }

    private String serializeDenominations(Map<Integer, Integer> denominations) {
        if (denominations == null) return null;
        try {
            Map<Integer, Integer> nonZero = new LinkedHashMap<>();
            denominations.entrySet().stream()
                .filter(e -> e.getValue() != null && e.getValue() > 0)
                .sorted(Map.Entry.<Integer, Integer>comparingByKey().reversed())
                .forEach(e -> nonZero.put(e.getKey(), e.getValue()));
            return objectMapper.writeValueAsString(nonZero);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private CollectorReceiptItem toReceiptItem(PaymentReceipt r) {
        return new CollectorReceiptItem(
            r.getId(), r.getReceiptNumber(), r.getPayerType(), r.getPayerName(),
            r.getPayerIdentifier(), r.getAdmissionNumber(), r.getAmountPaid(),
            r.getPaymentDate(), r.getPaymentMode(), r.getTransactionReference(),
            r.getInstrumentBankName(), r.getInstrumentBranch(), r.getInstrumentDate(),
            r.getDrawerName(), r.getCollectedBy(), r.getCurrentCustodianName(),
            r.getSettlementStatus(), r.getInstrumentStatus());
    }

    private SettlementBatchSummaryDto toBatchSummary(CashSettlementBatch b, CashBankDeposit d, Long viewerUserId) {
        // Expose handoverOtp ONLY to the batch owner while PENDING_HANDOVER
        String visibleOtp = (Objects.equals(b.getCollectorUserId(), viewerUserId)
            && b.getStatus() == SettlementBatchStatus.PENDING_HANDOVER) ? b.getHandoverOtp() : null;

        // G1: Compute Fee Cash vs Misc Cash split for 1:1 Accounts reconciliation
        BigDecimal miscCash = computeMiscCashForBatch(b);
        BigDecimal feeCash = b.getTotalCashAmount().subtract(miscCash).max(BigDecimal.ZERO);

        return new SettlementBatchSummaryDto(
            b.getId(), b.getSettlementNumber(), b.getCollectorUserId(), b.getCollectorName(),
            b.getCollectionLocation(), b.getFromDate(), b.getToDate(), b.getReceiptCount(),
            b.getTotalCashAmount(), b.getTotalChequeAmount(), b.getTotalDdAmount(), b.getTotalBatchAmount(),
            b.getStatus().name(), b.getHandoverMode().name(), b.getPouchSealNumber(), visibleOtp,
            b.getCourierName(), b.getCourierRole(), b.getCourierPhone(), b.getCourierPickedUpAt(),
            b.getVerifiedByName(), b.getVerifiedAt(), b.isAdminDirectSettlement(),
            b.getVerificationRemarks(), b.getRejectionReason(),
            b.getBankDepositId(),
            d != null ? d.getDepositNumber() : null,
            d != null ? d.getBankName() : null,
            d != null ? d.getChallanNumber() : null,
            d != null ? d.getUtrReference() : null,
            d != null ? d.getDepositDate() : null,
            b.getCreatedAt(),
            feeCash,
            miscCash);
    }

    private BigDecimal computeMiscCashForBatch(CashSettlementBatch b) {
        if (b.getTotalCashAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        if (b.getStatus() == SettlementBatchStatus.REJECTED
                && b.getRejectedReceiptsJson() != null && !b.getRejectedReceiptsJson().isBlank()) {
            return deserializeRejectedReceipts(b.getRejectedReceiptsJson()).stream()
                .filter(item -> "MISC".equals(item.collectionSource()))
                .map(CollectorReceiptItem::amountPaid)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        if (miscCashCollectionRepository == null) {
            return BigDecimal.ZERO;
        }
        return miscCashCollectionRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(b.getId()).stream()
            .map(MiscCashCollection::getTotalAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BankDepositSummaryDto toBankDepositSummary(CashBankDeposit d, List<CashSettlementBatch> batches,
                                                        List<CashSettlementInstrument> depositInstruments) {
        List<PaymentInstrument> newDepositInstruments = paymentInstrumentRepository != null
            ? paymentInstrumentRepository.findByBankDepositIdOrderByIdAsc(d.getId())
            : List.of();
        int receiptCount;
        List<String> numbers;
        if ("INSTRUMENT".equals(d.getDepositType()) && (!depositInstruments.isEmpty() || !newDepositInstruments.isEmpty())) {
            receiptCount = depositInstruments.size() + newDepositInstruments.size();
            List<Long> batchIds = new ArrayList<>();
            depositInstruments.stream().map(CashSettlementInstrument::getSettlementBatchId)
                .filter(Objects::nonNull).forEach(batchIds::add);
            newDepositInstruments.stream().map(PaymentInstrument::getSettlementBatchId)
                .filter(Objects::nonNull).forEach(batchIds::add);
            numbers = batchIds.isEmpty() ? List.of()
                : batchRepository.findAllById(batchIds.stream().distinct().toList()).stream()
                    .map(CashSettlementBatch::getSettlementNumber).toList();
        } else {
            receiptCount = batches.stream().mapToInt(CashSettlementBatch::getReceiptCount).sum();
            numbers = batches.stream().map(CashSettlementBatch::getSettlementNumber).toList();
        }
        BigDecimal bouncedAmount = depositInstruments.stream()
            .filter(i -> "BOUNCED".equals(i.getClearanceStatus()))
            .map(CashSettlementInstrument::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .add(newDepositInstruments.stream()
                .filter(i -> i.getStatus() == PaymentInstrumentStatus.BOUNCED)
                .map(PaymentInstrument::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        BigDecimal miscCash = BigDecimal.ZERO;
        if (miscCashCollectionRepository != null && !batches.isEmpty()
                && d.getTotalCashAmount().compareTo(BigDecimal.ZERO) > 0) {
            List<Long> batchIds = batches.stream().map(CashSettlementBatch::getId).toList();
            miscCash = miscCashCollectionRepository.findBySettlementBatchIdIn(batchIds).stream()
                .map(MiscCashCollection::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        BigDecimal feeCash = d.getTotalCashAmount().subtract(miscCash).max(BigDecimal.ZERO);

        return new BankDepositSummaryDto(
            d.getId(), d.getDepositNumber(), d.getDepositType(), d.getBankName(), d.getBankAccountNumber(),
            d.getDepositDate(), d.getDepositMode(), d.getChallanNumber(), d.getUtrReference(),
            d.getTotalCashAmount(), d.getTotalChequeAmount(), d.getTotalDdAmount(), d.getTotalAmount(),
            bouncedAmount, d.getCounterfoilUrl(), d.getRemarks(), d.getDepositedByName(), d.getCreatedAt(),
            numbers.size(), receiptCount, numbers, feeCash, miscCash);
    }

    private InstrumentDto toInstrumentDto(CashSettlementInstrument i, String batchNo, CashBankDeposit dep) {
        return new InstrumentDto(
            i.getId(), i.getSettlementBatchId(), batchNo, i.getReceiptId(), i.getReceiptNumber(),
            i.getStudentId(), i.getStudentName(), i.getRollNumber(), i.getInstrumentType(),
            i.getInstrumentNumber(), i.getBankName(), i.getBranchName(), i.getInstrumentDate(),
            i.getDrawerName(), i.getAmount(), i.getClearanceStatus(),
            i.getClearedAt(), i.getClearedByName(), i.getBankValueDate(),
            i.getBouncedAt(), i.getBouncedByName(), i.getBounceReasonCode(),
            i.getBounceRemarks(), i.getBankReturnMemoRef(),
            i.getBankDepositId(),
            dep != null ? dep.getDepositNumber() : null,
            dep != null ? dep.getBankName() : null,
            dep != null ? dep.getChallanNumber() : null,
            dep != null ? dep.getDepositDate() : null);
    }

    private DrawerHandoverDto toHandoverDto(CashDrawerHandover h, List<PaymentReceipt> receipts,
                                            List<PaymentInstrument> instruments,
                                            List<MiscCashCollection> miscCollections) {
        List<CollectorReceiptItem> items = new ArrayList<>();
        receipts.stream().map(this::toReceiptItem).forEach(items::add);
        if (miscCollections != null) {
            miscCollections.stream().map(this::toCollectorItemFromMisc).forEach(items::add);
        }
        if (instruments != null) {
            instruments.stream().map(this::toCollectorItemFromInstrument).forEach(items::add);
        }
        return new DrawerHandoverDto(
            h.getId(), h.getHandoverNumber(), h.getFromUserId(), h.getFromUserName(),
            h.getToUserId(), h.getToUserName(), h.getReceiptCount(),
            h.getTotalCashAmount(), h.getTotalChequeAmount(), h.getTotalDdAmount(), h.getTotalAmount(),
            h.getDenominationJson(), h.getHandoverReason(), h.getStatus().name(),
            h.getRespondedAt(), h.getResponseRemarks(), h.getCreatedAt(),
            items);
    }

    private LocalDate resolveOldestDate(List<PaymentReceipt> receipts, List<PaymentInstrument> instruments,
                                        List<MiscCashCollection> miscCollections) {
        LocalDate oldest = null;
        for (PaymentReceipt r : receipts) {
            if (oldest == null || r.getPaymentDate().isBefore(oldest)) oldest = r.getPaymentDate();
        }
        for (PaymentInstrument pi : instruments) {
            if (oldest == null || pi.getSubmittedDate().isBefore(oldest)) oldest = pi.getSubmittedDate();
        }
        if (miscCollections != null) {
            for (MiscCashCollection mc : miscCollections) {
                if (oldest == null || mc.getPaymentDate().isBefore(oldest)) oldest = mc.getPaymentDate();
            }
        }
        return oldest;
    }

    private CollectorReceiptItem toCollectorItemFromMisc(MiscCashCollection mc) {
        String categoryName = mc.getCategory() != null ? mc.getCategory().getName() : "Miscellaneous";
        return new CollectorReceiptItem(
            mc.getId(),
            mc.getReferenceNumber(),
            "MISC_" + mc.getSourceType().name(),
            mc.getPayerName(),
            mc.getPayerIdentifier(),
            null,
            mc.getTotalAmount(),
            mc.getPaymentDate(),
            mc.getPaymentMode().name(),
            mc.getTransactionReference(),
            null,
            null,
            null,
            null,
            mc.getCollectedByName(),
            mc.getCurrentCustodianName(),
            mc.getSettlementStatus(),
            "NOT_APPLICABLE",
            "MISC",
            categoryName,
            mc.isAmountOrModeEdited()
        );
    }

    private CollectorReceiptItem toCollectorItemFromInstrument(PaymentInstrument pi) {
        return new CollectorReceiptItem(
            pi.getId(),
            pi.getAcknowledgmentNumber(),
            pi.getPayerType(),
            pi.getStudentName(),
            pi.getRollNumber(),
            pi.getAdmissionNumber(),
            pi.getAmount(),
            pi.getSubmittedDate(),
            pi.getInstrumentType(),
            pi.getInstrumentNumber(),
            pi.getBankName(),
            pi.getBranchName(),
            pi.getInstrumentDate(),
            pi.getDrawerName(),
            pi.getCollectedByName(),
            pi.getCurrentCustodianName(),
            pi.getStatus().name(),
            pi.getStatus().name()
        );
    }

    private InstrumentDto toInstrumentDtoFromPaymentInstrument(PaymentInstrument pi, String batchNo, CashBankDeposit dep) {
        return new InstrumentDto(
            pi.getId(),
            pi.getSettlementBatchId(),
            batchNo,
            pi.getReceiptId(),
            pi.getReceiptNumber() != null ? pi.getReceiptNumber() : pi.getAcknowledgmentNumber(),
            pi.getStudentId(),
            pi.getStudentName(),
            pi.getRollNumber(),
            pi.getInstrumentType(),
            pi.getInstrumentNumber(),
            pi.getBankName(),
            pi.getBranchName(),
            pi.getInstrumentDate(),
            pi.getDrawerName(),
            pi.getAmount(),
            pi.getStatus().name(),
            pi.getClearedAt(),
            pi.getClearedByName(),
            pi.getBankValueDate(),
            pi.getBouncedAt(),
            pi.getBouncedByName(),
            pi.getBounceReasonCode(),
            pi.getBounceRemarks(),
            pi.getBankReturnMemoRef(),
            pi.getBankDepositId(),
            dep != null ? dep.getDepositNumber() : null,
            dep != null ? dep.getBankName() : null,
            dep != null ? dep.getChallanNumber() : null,
            dep != null ? dep.getDepositDate() : null
        );
    }

    private ActiveOverrideInfo toOverrideInfo(SettlementAdminOverride o) {
        String effectiveStatus = o.getStatus();
        if ("ACTIVE".equals(effectiveStatus) && o.getValidUntil() != null && !o.getValidUntil().isAfter(Instant.now())) {
            effectiveStatus = "EXPIRED";
        }
        return new ActiveOverrideInfo(
            o.getId(), o.getCollectorName(), o.getApprovedByName(),
            o.getUnsettledAmountAtGrant(), o.getReasonCode().name(), o.getReasonRemarks(),
            o.getValidFrom(), o.getValidUntil(), effectiveStatus,
            o.getRevokedByName(), o.getRevokedAt(), o.getRevokeReason());
    }
}
