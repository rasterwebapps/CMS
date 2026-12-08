package com.cms.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.dto.FeeRefundApprovalRequest;
import com.cms.dto.FeeRefundRejectionRequest;
import com.cms.dto.FeeRefundRequest;
import com.cms.dto.FeeRefundResponse;
import com.cms.dto.FeeRefundSummaryResponse;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AcademicYear;
import com.cms.model.Cohort;
import com.cms.model.Enquiry;
import com.cms.model.EnquiryPayment;
import com.cms.model.FeeInstallment;
import com.cms.model.FeeRefund;
import com.cms.model.OneBookPaymentRequest;
import com.cms.model.PaymentReceipt;
import com.cms.model.Student;
import com.cms.repository.EnquiryPaymentRepository;
import com.cms.repository.EnquiryRepository;
import com.cms.repository.FeeInstallmentRepository;
import com.cms.repository.FeeRefundRepository;
import com.cms.repository.FeeRefundSpecification;
import com.cms.repository.PaymentReceiptRepository;
import com.cms.repository.StudentRepository;

@Service
@Transactional(readOnly = true)
public class FeeRefundService {

    private final StudentRepository studentRepository;
    private final EnquiryRepository enquiryRepository;
    private final PaymentReceiptRepository receiptRepository;
    private final FeeInstallmentRepository installmentRepository;
    private final EnquiryPaymentRepository enquiryPaymentRepository;
    private final FeeRefundRepository refundRepository;
    private final UnifiedReceiptService unifiedReceiptService;

    public FeeRefundService(StudentRepository studentRepository,
                             EnquiryRepository enquiryRepository,
                             PaymentReceiptRepository receiptRepository,
                             FeeInstallmentRepository installmentRepository,
                             EnquiryPaymentRepository enquiryPaymentRepository,
                             FeeRefundRepository refundRepository,
                             UnifiedReceiptService unifiedReceiptService) {
        this.studentRepository = studentRepository;
        this.enquiryRepository = enquiryRepository;
        this.receiptRepository = receiptRepository;
        this.installmentRepository = installmentRepository;
        this.enquiryPaymentRepository = enquiryPaymentRepository;
        this.refundRepository = refundRepository;
        this.unifiedReceiptService = unifiedReceiptService;
    }

    /**
     * Unified Step 1 — initiate a refund request for any receipt (STUDENT or ENQUIRY).
     * Looks up the entity type from the unified receipt ledger; routes to the correct path.
     * Creates a PENDING record; does NOT touch payment rows yet.
     */
    @Transactional
    public FeeRefundResponse initiateRefund(FeeRefundRequest request, String requestedBy) {
        PaymentReceipt receipt = receiptRepository.findByReceiptNumber(request.receiptNumber())
            .orElseThrow(() -> new ResourceNotFoundException("Receipt not found: " + request.receiptNumber()));

        if ("BOUNCED".equals(receipt.getInstrumentStatus())) {
            throw new IllegalStateException(
                "Cannot initiate a refund for a bounced Cheque/DD receipt — its fee payment has already been reversed.");
        }

        if (refundRepository.existsByOriginalReceiptNumberAndStatusNot(request.receiptNumber(), "REJECTED")) {
            throw new IllegalStateException("An active refund request already exists for receipt: " + request.receiptNumber());
        }

        return switch (receipt.getPayerType()) {
            case "STUDENT" -> initiateStudentRefund(receipt, request, requestedBy);
            case "ENQUIRY" -> initiateEnquiryRefund(receipt, request, requestedBy);
            default -> throw new IllegalArgumentException("Unsupported payer type: " + receipt.getPayerType());
        };
    }

    private FeeRefundResponse initiateStudentRefund(PaymentReceipt receipt,
                                                     FeeRefundRequest request,
                                                     String requestedBy) {
        if ("LATE_FEE".equals(receipt.getFeeCategory())) {
            throw new IllegalStateException("Late-fee penalty receipts are non-refundable.");
        }
        var student = studentRepository.findById(receipt.getPayerId())
            .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + receipt.getPayerId()));

        List<FeeInstallment> installments = installmentRepository.findByReceiptNumber(request.receiptNumber()).stream()
            .filter(fi -> fi.getRefundedAt() == null)
            .toList();
        if (installments.isEmpty()) {
            throw new IllegalStateException("No active un-refunded installment records found for receipt: " + request.receiptNumber());
        }

        BigDecimal refundAmount = installments.stream()
            .map(FeeInstallment::getAmountPaid)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        String programName = student.getCourse() != null ? student.getCourse().getName()
            : student.getProgram() != null ? student.getProgram().getName() : null;

        FeeRefund refund = new FeeRefund();
        refund.setEntityType("STUDENT");
        refund.setOriginalReceiptNumber(request.receiptNumber());
        refund.setStudentId(receipt.getPayerId());
        refund.setStudentName(student.getFullName());
        refund.setRollNumber(student.getRollNumber());
        refund.setAdmissionNumber(student.getAdmissionNumber());
        refund.setProgramName(programName);
        refund.setRefundAmount(refundAmount);
        refund.setReason(request.reason());
        refund.setStatus("PENDING");
        refund.setRequestedBy(requestedBy);
        refund.setRequestedAt(Instant.now());

        FeeRefund saved = refundRepository.save(refund);
        return new FeeRefundResponse(
            saved.getId(), request.receiptNumber(),
            refundAmount, request.reason(),
            student.getFullName(), student.getRollNumber(), "PENDING");
    }

    private FeeRefundResponse initiateEnquiryRefund(PaymentReceipt receipt,
                                                      FeeRefundRequest request,
                                                      String requestedBy) {
        var enquiry = enquiryRepository.findById(receipt.getPayerId())
            .orElseThrow(() -> new ResourceNotFoundException("Enquiry not found: " + receipt.getPayerId()));

        EnquiryPayment payment = enquiryPaymentRepository.findByReceiptNumber(request.receiptNumber())
            .orElseThrow(() -> new IllegalStateException("No payment record found for receipt: " + request.receiptNumber()));

        if (payment.getRefundedAt() != null) {
            throw new IllegalStateException("This enquiry payment has already been refunded");
        }

        FeeRefund refund = new FeeRefund();
        refund.setEntityType("ENQUIRY");
        refund.setOriginalReceiptNumber(request.receiptNumber());
        refund.setEnquiryId(enquiry.getId());
        refund.setStudentName(enquiry.getName());
        refund.setRefundAmount(payment.getAmountPaid());
        refund.setReason(request.reason());
        refund.setStatus("PENDING");
        refund.setRequestedBy(requestedBy);
        refund.setRequestedAt(Instant.now());

        FeeRefund saved = refundRepository.save(refund);
        return new FeeRefundResponse(
            saved.getId(), request.receiptNumber(),
            payment.getAmountPaid(), request.reason(),
            enquiry.getName(), null, "PENDING");
    }

    /**
     * System-generated refund for the portion of a bank-transfer/DD advance payment that
     * exceeded total outstanding (FEE_COLLECT_EXCESS). Unlike a manual refund, this amount was
     * never allocated to any FeeInstallment row, so there is nothing to soft-flag on approval —
     * and it can never be rejected/deleted by staff (see rejectRefund()); only paid out.
     */
    @Transactional
    public void createAutoExcessRefund(Student student, String receiptNumber, BigDecimal excessAmount) {
        String programName = student.getCourse() != null ? student.getCourse().getName()
            : student.getProgram() != null ? student.getProgram().getName() : null;

        FeeRefund refund = new FeeRefund();
        refund.setEntityType("STUDENT");
        refund.setOriginalReceiptNumber(receiptNumber);
        refund.setStudentId(student.getId());
        refund.setStudentName(student.getFullName());
        refund.setRollNumber(student.getRollNumber());
        refund.setAdmissionNumber(student.getAdmissionNumber());
        refund.setProgramName(programName);
        refund.setRefundAmount(excessAmount);
        refund.setReason("Auto-generated: payment exceeded total outstanding by ₹" + excessAmount.toPlainString());
        refund.setStatus("PENDING");
        refund.setSource("AUTO_EXCESS");
        refund.setRequestedBy("SYSTEM");
        refund.setRequestedAt(Instant.now());

        refundRepository.save(refund);
    }

    /** Same as {@link #createAutoExcessRefund(Student, String, BigDecimal)} but for a payment
     *  collected against an Enquiry (pre-admission) rather than an admitted Student. */
    @Transactional
    public void createAutoExcessRefund(Enquiry enquiry, String receiptNumber, BigDecimal excessAmount) {
        String programName = enquiry.getCourse() != null ? enquiry.getCourse().getName()
            : enquiry.getProgram() != null ? enquiry.getProgram().getName() : null;

        FeeRefund refund = new FeeRefund();
        refund.setEntityType("ENQUIRY");
        refund.setOriginalReceiptNumber(receiptNumber);
        refund.setEnquiryId(enquiry.getId());
        refund.setStudentName(enquiry.getName());
        refund.setProgramName(programName);
        refund.setRefundAmount(excessAmount);
        refund.setReason("Auto-generated: payment exceeded the full course fee by ₹" + excessAmount.toPlainString());
        refund.setStatus("PENDING");
        refund.setSource("AUTO_EXCESS");
        refund.setRequestedBy("SYSTEM");
        refund.setRequestedAt(Instant.now());

        refundRepository.save(refund);
    }

    /** Step 2a — approver confirms the refund and records how the money was returned. */
    @Transactional
    public FeeRefundSummaryResponse approveRefund(Long refundId,
                                                   FeeRefundApprovalRequest request,
                                                   String approvedBy) {
        FeeRefund refund = refundRepository.findById(refundId)
            .orElseThrow(() -> new ResourceNotFoundException("Refund request not found: " + refundId));
        if (!"PENDING".equals(refund.getStatus())) {
            throw new IllegalStateException("Only PENDING refund requests can be approved");
        }

        // Client Rule #1 & Decision #6: Block CASH refund payout for ALL refunds
        if ("CASH".equalsIgnoreCase(request.paymentMode())) {
            throw new IllegalStateException(
                "Refund payout in CASH mode is not permitted. Please select UPI, Bank Transfer, Cheque, or Demand Draft.");
        }
        if (request.transactionReference() == null || request.transactionReference().isBlank()) {
            throw new IllegalStateException(
                "Transaction reference (UTR / Cheque / DD number) is required for refund approval.");
        }

        // Decision #9 & Cheque Clearance Guardrail: Enforce Settlement-First / Clearance-First before payout
        receiptRepository.findByReceiptNumber(refund.getOriginalReceiptNumber())
            .ifPresent(FeeRefundService::assertReceiptEligibleForRefundPayout);

        LocalDate paymentDate = request.paymentDate() != null ? request.paymentDate() : LocalDate.now();
        String refundNumber = unifiedReceiptService.generateRefundNumber(paymentDate.getYear());
        Instant now = Instant.now();

        if ("AUTO_EXCESS".equals(refund.getSource())) {
            // The excess was never allocated to a FeeInstallment/EnquiryPayment row — nothing to soft-flag.
        } else if ("ENQUIRY".equals(refund.getEntityType())) {
            // Soft-flag the enquiry payment row so outstanding queries exclude it
            EnquiryPayment payment = enquiryPaymentRepository
                .findByReceiptNumber(refund.getOriginalReceiptNumber())
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Payment not found for receipt: " + refund.getOriginalReceiptNumber()));
            payment.setRefundedAt(now);
            payment.setRefundNumber(refundNumber);
            enquiryPaymentRepository.save(payment);
        } else {
            // Soft-flag the fee_installments so they are excluded from outstanding calculations
            List<FeeInstallment> installments =
                installmentRepository.findByReceiptNumber(refund.getOriginalReceiptNumber());
            installments.forEach(fi -> {
                fi.setRefundedAt(now);
                fi.setRefundNumber(refundNumber);
            });
            installmentRepository.saveAll(installments);
        }

        refund.setStatus("APPROVED");
        refund.setRefundNumber(refundNumber);
        refund.setPaymentMode(request.paymentMode());
        refund.setPaymentDate(paymentDate);
        refund.setTransactionReference(request.transactionReference());
        refund.setApprovedBy(approvedBy);
        refund.setApprovedAt(now);

        return toSummaryResponse(refundRepository.save(refund));
    }

    /**
     * Called by OneBookWebhookService when OneBook confirms a refund payment or reports failure.
     * PAID → generate refundNumber, soft-flag installments/payment row, set APPROVED.
     * FAILED → set PAYMENT_FAILED.
     * PROCESSING → no-op; wait for a follow-up callback.
     */
    @Transactional
    public void completeOneBookRefund(OneBookPaymentRequest obRequest, String internalStatus) {
        FeeRefund refund = refundRepository.findById(obRequest.getEntityId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Refund not found: " + obRequest.getEntityId()));

        if ("PAID".equals(internalStatus)) {
            if ("APPROVED".equals(refund.getStatus())) {
                return; // Idempotent webhook replay guard
            }
            receiptRepository.findByReceiptNumber(refund.getOriginalReceiptNumber())
                    .ifPresent(FeeRefundService::assertReceiptEligibleForRefundPayout);

            LocalDate paymentDate = obRequest.getOnebookPaidDate() != null
                    ? obRequest.getOnebookPaidDate() : LocalDate.now();
            // Reuse the number already generated and sent to OneBook as invoiceNumber at push
            // time, rather than generating a second one now — they must be the same number.
            String refundNumber = obRequest.getInvoiceNumber();
            Instant now = Instant.now();

            if ("AUTO_EXCESS".equals(refund.getSource())) {
                // The excess was never allocated to a FeeInstallment/EnquiryPayment row — nothing to soft-flag.
            } else if ("ENQUIRY".equals(refund.getEntityType())) {
                EnquiryPayment payment = enquiryPaymentRepository
                        .findByReceiptNumber(refund.getOriginalReceiptNumber())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Payment not found for receipt: " + refund.getOriginalReceiptNumber()));
                payment.setRefundedAt(now);
                payment.setRefundNumber(refundNumber);
                enquiryPaymentRepository.save(payment);
            } else {
                List<FeeInstallment> installments =
                        installmentRepository.findByReceiptNumber(refund.getOriginalReceiptNumber());
                installments.forEach(fi -> {
                    fi.setRefundedAt(now);
                    fi.setRefundNumber(refundNumber);
                });
                installmentRepository.saveAll(installments);
            }

            refund.setStatus("APPROVED");
            refund.setRefundNumber(refundNumber);
            refund.setPaymentMode(obRequest.getOnebookPaymentMode() != null
                    ? obRequest.getOnebookPaymentMode() : "ONLINE");
            refund.setPaymentDate(paymentDate);
            refund.setTransactionReference(obRequest.getOnebookTxnId());
            refund.setApprovedBy(obRequest.getApprovedBy());
            refund.setApprovedAt(now);
            refundRepository.save(refund);
        } else if ("FAILED".equals(internalStatus)) {
            refund.setStatus("PAYMENT_FAILED");
            refundRepository.save(refund);
        }
        // PROCESSING: no status change — await further callback
    }

    /** Step 2b — approver rejects the refund request. No payment rows are touched. */
    @Transactional
    public FeeRefundSummaryResponse rejectRefund(Long refundId,
                                                  FeeRefundRejectionRequest request,
                                                  String rejectedBy) {
        FeeRefund refund = refundRepository.findById(refundId)
            .orElseThrow(() -> new ResourceNotFoundException("Refund request not found: " + refundId));
        if ("AUTO_EXCESS".equals(refund.getSource())) {
            throw new IllegalStateException("Auto-generated excess refunds cannot be rejected");
        }
        if (!"PENDING".equals(refund.getStatus())) {
            throw new IllegalStateException("Only PENDING refund requests can be rejected");
        }

        refund.setStatus("REJECTED");
        refund.setRejectionReason(request.rejectionReason());
        refund.setApprovedBy(rejectedBy);
        refund.setApprovedAt(Instant.now());

        return toSummaryResponse(refundRepository.save(refund));
    }

    public List<FeeRefundSummaryResponse> getPendingRefunds() {
        return refundRepository.findByStatusOrderByRequestedAtDescIdDesc("PENDING")
            .stream()
            .map(this::toSummaryResponse)
            .toList();
    }

    public List<FeeRefundSummaryResponse> getAllRefunds() {
        return refundRepository.findAllOrderedByStatusAndDate()
            .stream()
            .map(this::toSummaryResponse)
            .toList();
    }

    public List<FeeRefundSummaryResponse> getAllRefundsAll(
            String search, String status, String entityType,
            LocalDate fromDate, LocalDate toDate, Sort sort) {
        Specification<FeeRefund> spec = Specification.where(null);
        if (search != null && search.length() >= 2)       spec = spec.and(FeeRefundSpecification.bySearch(search));
        if (status != null && !status.isBlank())          spec = spec.and(FeeRefundSpecification.byStatus(status));
        if (entityType != null && !entityType.isBlank())  spec = spec.and(FeeRefundSpecification.byEntityType(entityType));
        if (fromDate != null)                             spec = spec.and(FeeRefundSpecification.byDateFrom(fromDate));
        if (toDate != null)                               spec = spec.and(FeeRefundSpecification.byDateTo(toDate));
        return refundRepository.findAll(spec, sort).stream().map(this::toSummaryResponse).toList();
    }

    public Page<FeeRefundSummaryResponse> getAllRefundsPage(
            String search, String status, String entityType,
            LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        Specification<FeeRefund> spec = Specification.where(null);
        if (search != null && search.length() >= 2)     spec = spec.and(FeeRefundSpecification.bySearch(search));
        if (status != null && !status.isBlank())        spec = spec.and(FeeRefundSpecification.byStatus(status));
        if (entityType != null && !entityType.isBlank()) spec = spec.and(FeeRefundSpecification.byEntityType(entityType));
        if (fromDate != null)                           spec = spec.and(FeeRefundSpecification.byDateFrom(fromDate));
        if (toDate != null)                             spec = spec.and(FeeRefundSpecification.byDateTo(toDate));
        Page<FeeRefund> page = refundRepository.findAll(spec, pageable);
        List<FeeRefundSummaryResponse> content = page.getContent().stream().map(this::toSummaryResponse).toList();
        return new PageImpl<>(content, pageable, page.getTotalElements());
    }

    /**
     * Shared Decision #9 & Cheque Clearance guardrail used by both manual refund approval
     * and OneBook refund transmission.
     */
    public static void assertReceiptEligibleForRefundPayout(PaymentReceipt orig) {
        if (orig == null) {
            return;
        }
        if ("CASH".equals(orig.getPaymentMode())
                && !"SETTLED".equals(orig.getSettlementStatus())
                && !"BANK_DEPOSITED".equals(orig.getSettlementStatus())
                && !"NOT_APPLICABLE".equals(orig.getSettlementStatus())) {
            throw new IllegalStateException(
                "Cannot approve refund yet: the original Cash receipt (" + orig.getReceiptNumber()
                + ") is currently " + orig.getSettlementStatus()
                + " and must be acknowledged as SETTLED by Accounts before disbursing a refund.");
        }
        if (("CHEQUE".equals(orig.getPaymentMode()) || "DEMAND_DRAFT".equals(orig.getPaymentMode()))
                && !"CLEARED".equals(orig.getInstrumentStatus())
                && !"NOT_APPLICABLE".equals(orig.getInstrumentStatus())) {
            throw new IllegalStateException(
                "Cannot approve refund yet: the original " + orig.getPaymentMode() + " receipt (" + orig.getReceiptNumber()
                + ") must be deposited in the bank and marked CLEARED before disbursing a refund (current: "
                + orig.getInstrumentStatus() + ").");
        }
    }

    private FeeRefundSummaryResponse toSummaryResponse(FeeRefund r) {
        var origReceiptOpt = receiptRepository.findByReceiptNumber(r.getOriginalReceiptNumber());
        // For PENDING refunds paymentMode is null; pre-fill with original mode ONLY when not CASH
        // (Client Rule #1 prohibits CASH refund payouts).
        String origMode = origReceiptOpt.map(PaymentReceipt::getPaymentMode).orElse(null);
        String effectivePaymentMode = r.getPaymentMode() != null ? r.getPaymentMode()
            : ("CASH".equalsIgnoreCase(origMode) ? null : origMode);
        String entityType = r.getEntityType() != null ? r.getEntityType() : "STUDENT";
        AcademicYear academicYear = "ENQUIRY".equals(entityType)
            ? (r.getEnquiryId() != null ? enquiryRepository.findById(r.getEnquiryId()).map(Enquiry::getAcademicYear).orElse(null) : null)
            : (r.getStudentId() != null ? studentRepository.findById(r.getStudentId())
                .map(Student::getCohort).map(Cohort::getAdmissionAcademicYear).orElse(null) : null);
        return new FeeRefundSummaryResponse(
            r.getId(), r.getOriginalReceiptNumber(),
            entityType,
            r.getStudentName(), r.getRollNumber(), r.getAdmissionNumber(), r.getProgramName(),
            academicYear != null ? academicYear.getId() : null,
            academicYear != null ? academicYear.getName() : null,
            r.getRefundAmount(), r.getReason(), r.getRequestedBy(),
            r.getRequestedAt() != null ? r.getRequestedAt().toString() : null,
            r.getStatus(),
            r.getSource(),
            r.getRefundNumber(),
            effectivePaymentMode,
            r.getPaymentDate() != null ? r.getPaymentDate().toString() : null,
            r.getTransactionReference(),
            r.getApprovedBy(),
            r.getApprovedAt() != null ? r.getApprovedAt().toString() : null,
            r.getRejectionReason(),
            origReceiptOpt.map(PaymentReceipt::getSettlementStatus).orElse(null),
            origReceiptOpt.map(PaymentReceipt::getInstrumentStatus).orElse(null));
    }
}
