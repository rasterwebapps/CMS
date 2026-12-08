package com.cms.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.config.PermSecurityBean;
import com.cms.dto.CollectPaymentRequest;
import com.cms.dto.CollectPaymentResponse;
import com.cms.dto.EnquiryCreditApplicationDto;
import com.cms.dto.ReceiptResponse;
import com.cms.dto.ReceiptSummaryResponse;
import com.cms.dto.SemesterPaymentDetail;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.Enquiry;
import com.cms.model.EnquiryCreditApplication;
import com.cms.model.EnquiryPayment;
import com.cms.model.FeeInstallment;
import com.cms.model.FeeRefund;
import com.cms.model.PaymentInstrument;
import com.cms.model.PaymentReceipt;
import com.cms.model.SemesterFee;
import com.cms.model.Student;
import com.cms.model.StudentFeeAllocation;
import com.cms.model.enums.FeeAllocationStatus;
import com.cms.model.enums.PaymentMode;
import com.cms.repository.EnquiryCreditApplicationRepository;
import com.cms.repository.EnquiryPaymentRepository;
import com.cms.repository.EnquiryRepository;
import com.cms.repository.FeeInstallmentRepository;
import com.cms.repository.FeeRefundRepository;
import com.cms.repository.PaymentReceiptRepository;
import com.cms.repository.SemesterFeeRepository;
import com.cms.repository.StudentFeeAllocationRepository;
import com.cms.repository.StudentRepository;
import com.cms.util.CurrentUserResolver;
import com.cms.util.FeeCascadeUtil;

@Service
@Transactional(readOnly = true)
public class PaymentCollectionService {

    private final StudentFeeAllocationRepository allocationRepository;
    private final SemesterFeeRepository semesterFeeRepository;
    private final FeeInstallmentRepository installmentRepository;
    private final StudentRepository studentRepository;
    private final EnquiryRepository enquiryRepository;
    private final EnquiryPaymentRepository enquiryPaymentRepository;
    private final FeeRefundRepository refundRepository;
    private final UnifiedReceiptService unifiedReceiptService;
    private final EnquiryCreditApplicationRepository creditApplicationRepository;
    private final TermInstanceService termInstanceService;
    private final FeeRefundService feeRefundService;
    private final PermSecurityBean permSecurityBean;
    private final PaymentReceiptRepository paymentReceiptRepository;
    private final CurrentUserResolver currentUserResolver;

    @Autowired(required = false)
    private CashSettlementService cashSettlementService;

    @Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private PaymentInstrumentService paymentInstrumentService;

    @Autowired(required = false)
    private com.cms.repository.PenaltyRepository penaltyRepository;

    public void setPaymentInstrumentService(PaymentInstrumentService paymentInstrumentService) {
        this.paymentInstrumentService = paymentInstrumentService;
    }

    public static boolean isDeferredInstrumentMode(PaymentMode mode) {
        return mode == PaymentMode.CHEQUE || mode == PaymentMode.DEMAND_DRAFT;
    }

    public record RealizedInstrumentResult(PaymentReceipt receipt, CollectPaymentResponse response) {}

    public PaymentCollectionService(StudentFeeAllocationRepository allocationRepository,
                                     SemesterFeeRepository semesterFeeRepository,
                                     FeeInstallmentRepository installmentRepository,
                                     StudentRepository studentRepository,
                                     EnquiryRepository enquiryRepository,
                                     EnquiryPaymentRepository enquiryPaymentRepository,
                                     FeeRefundRepository refundRepository,
                                     UnifiedReceiptService unifiedReceiptService,
                                     EnquiryCreditApplicationRepository creditApplicationRepository,
                                     TermInstanceService termInstanceService,
                                     FeeRefundService feeRefundService,
                                     PermSecurityBean permSecurityBean,
                                     PaymentReceiptRepository paymentReceiptRepository,
                                     CurrentUserResolver currentUserResolver) {
        this.allocationRepository = allocationRepository;
        this.semesterFeeRepository = semesterFeeRepository;
        this.installmentRepository = installmentRepository;
        this.studentRepository = studentRepository;
        this.enquiryRepository = enquiryRepository;
        this.enquiryPaymentRepository = enquiryPaymentRepository;
        this.refundRepository = refundRepository;
        this.unifiedReceiptService = unifiedReceiptService;
        this.creditApplicationRepository = creditApplicationRepository;
        this.termInstanceService = termInstanceService;
        this.feeRefundService = feeRefundService;
        this.permSecurityBean = permSecurityBean;
        this.paymentReceiptRepository = paymentReceiptRepository;
        this.currentUserResolver = currentUserResolver;
    }

    @Transactional
    public CollectPaymentResponse collectPayment(Long studentId, CollectPaymentRequest request) {
        validateInstrumentMetadata(request);
        Long activeOverrideId = cashSettlementService != null
            ? cashSettlementService.assertEligibleToCollectAndGetOverrideId() : null;

        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));

        StudentFeeAllocation allocation = allocationRepository.findByStudentIdForUpdate(studentId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Fee allocation not found for student: " + student.getRollNumber()));

        if (allocation.getStatus() != FeeAllocationStatus.FINALIZED) {
            throw new IllegalStateException(
                "Fee allocation is not finalized for student: " + student.getRollNumber());
        }

        List<SemesterFee> semesterFees = semesterFeeRepository
            .findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(allocation.getId());
        int joiningStartYear = termInstanceService.resolveJoiningStartYear(student);

        // Enquiry payments act as pre-payment credit — distribute in installment order before accepting new payment.
        Optional<Enquiry> sourceEnquiry = enquiryRepository.findByConvertedStudentId(studentId);
        BigDecimal totalEnquiryCredit = sourceEnquiry
            .map(e -> enquiryPaymentRepository.sumAmountPaidByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal alreadyAppliedCredit = sourceEnquiry
            .map(e -> creditApplicationRepository.sumAmountAppliedByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal remainingEnquiryCredit = totalEnquiryCredit.subtract(alreadyAppliedCredit).max(BigDecimal.ZERO);
        Map<Long, BigDecimal> cascadedPaid = FeeCascadeUtil.cascadePaid(
            semesterFees, installmentRepository::sumAmountPaidBySemesterFeeId);

        BigDecimal collectibleOutstanding = calculateCollectibleOutstanding(
            semesterFees, cascadedPaid, remainingEnquiryCredit, sourceEnquiry, joiningStartYear);
        if (collectibleOutstanding.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("No fees are currently due for collection for student: " + student.getRollNumber());
        }

        // Deferred Realization (Track C): live Cheque/DD submissions issue ACK-YYYY-NNNNN only
        // and do NOT post FeeInstallment rows or generate RCP-YYYY-NNNNN until bank clearance.
        boolean isLegacyImport = request.receiptNumber() != null && !request.receiptNumber().isBlank();
        if (isDeferredInstrumentMode(request.paymentMode()) && !isLegacyImport && paymentInstrumentService != null) {
            BigDecimal totalOutstanding = calculateTotalOutstanding(
                semesterFees, cascadedPaid, remainingEnquiryCredit, sourceEnquiry);
            return paymentInstrumentService.recordSubmission(
                student, allocation, request, false, activeOverrideId, collectibleOutstanding, totalOutstanding);
        }

        if (request.amount().compareTo(collectibleOutstanding) > 0) {
            throw new IllegalStateException(
                "Payment amount (" + request.amount() + ") exceeds the amount currently due: " + collectibleOutstanding
            );
        }

        BigDecimal remaining = request.amount();
        List<String> allocationDetails = new ArrayList<>();
        List<SemesterPaymentDetail> installmentBreakdown = new ArrayList<>();
        // Use caller-supplied receipt number (import migration) or auto-generate using the payment date's period
        String receiptNumber = isLegacyImport
            ? request.receiptNumber()
            : unifiedReceiptService.generateReceiptNumber(request.paymentDate().getYear());

        // Source receipt(s) for credit applications — the pre-admission payment receipts, not the new collection receipt
        String creditSourceReceipts = sourceEnquiry
            .map(e -> enquiryPaymentRepository.findByEnquiryIdOrderByPaymentDateDesc(e.getId())
                .stream()
                .sorted(Comparator.comparing(EnquiryPayment::getPaymentDate))
                .map(EnquiryPayment::getReceiptNumber)
                .collect(Collectors.joining(", ")))
            .orElse(receiptNumber);

        for (SemesterFee sf : semesterFees) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            if (!termInstanceService.isSemesterFeeCollectibleNow(joiningStartYear, sf.getYearNumber(), sf.getSemesterSequence())) {
                // If this non-open semester has outstanding balance, block all later semesters —
                // a student cannot collect future-year fees while an earlier year is still due.
                BigDecimal skippedPaid = cascadedPaid.get(sf.getId());
                BigDecimal skippedCredited = sourceEnquiry.isPresent()
                    ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                        sourceEnquiry.get().getId(), sf.getId())
                    : BigDecimal.ZERO;
                if (sf.getAmount().subtract(skippedPaid).subtract(skippedCredited).compareTo(BigDecimal.ZERO) > 0) {
                    break;
                }
                continue;
            }

            BigDecimal alreadyPaid = cascadedPaid.get(sf.getId());
            BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                    sourceEnquiry.get().getId(), sf.getId())
                : BigDecimal.ZERO;
            BigDecimal capacity = sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);
            BigDecimal creditForThis = remainingEnquiryCredit.min(capacity);
            remainingEnquiryCredit = remainingEnquiryCredit.subtract(creditForThis);

            if (creditForThis.compareTo(BigDecimal.ZERO) > 0 && sourceEnquiry.isPresent()) {
                creditApplicationRepository.save(new EnquiryCreditApplication(
                    sourceEnquiry.get(), student, sf, creditForThis, creditSourceReceipts, Instant.now()));
            }

            BigDecimal pendingForSemester = capacity.subtract(creditForThis).max(BigDecimal.ZERO);

            if (pendingForSemester.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal payForThisSemester = remaining.min(pendingForSemester);

            FeeInstallment installment = new FeeInstallment(
                sf, student, payForThisSemester,
                request.paymentDate(), request.paymentMode(), receiptNumber
            );
            installment.setTransactionReference(request.transactionReference());
            installment.setRemarks(request.remarks());
            installmentRepository.save(installment);

            allocationDetails.add(sf.getSemesterLabel() + ": ₹" + payForThisSemester.toPlainString());
            installmentBreakdown.add(new SemesterPaymentDetail(
                sf.getSemesterLabel(), sf.getYearNumber(), sf.getSemesterSequence(), payForThisSemester
            ));
            remaining = remaining.subtract(payForThisSemester);
        }

        if (allocationDetails.isEmpty()) {
            throw new IllegalStateException("No pending fees found for student: " + student.getRollNumber());
        }

        BigDecimal amountActuallyPaid = request.amount().subtract(remaining);
        String installmentsCovered = installmentBreakdown.stream()
            .map(SemesterPaymentDetail::installmentLabel)
            .collect(Collectors.joining(", "));

        String feeCategory = allocation.isHasHostelFee() ? "TUITION_AND_HOSTEL" : "TUITION_ONLY";
        String collectedBy = currentUserResolver.resolveFullName();
        Long collectedByUserId = currentUserResolver.resolveCurrentUserId();

        // Persist to the unified receipts table
        unifiedReceiptService.saveStudentReceipt(
            receiptNumber,
            student.getId(), student.getFullName(), student.getRollNumber(), student.getAdmissionNumber(),
            student.getCourse() != null ? student.getCourse().getName()
                : student.getProgram() != null ? student.getProgram().getName() : null,
            amountActuallyPaid,
            request.paymentDate(), request.paymentMode().name(),
            request.transactionReference(), request.remarks(),
            installmentsCovered, collectedBy, feeCategory,
            collectedByUserId, activeOverrideId,
            request.instrumentBankName(), request.instrumentBranch(),
            request.instrumentDate(), request.drawerName());

        return new CollectPaymentResponse(
            receiptNumber, student.getId(), student.getFullName(), student.getRollNumber(),
            amountActuallyPaid, request.paymentDate(), request.paymentMode(),
            request.transactionReference(), request.remarks(),
            String.join("; ", allocationDetails),
            installmentBreakdown,
            feeCategory,
            java.time.Instant.now(),
            remaining.max(BigDecimal.ZERO),
            collectedBy
        );
    }

    /**
     * Collects a payment without the term gate — the amount can cover any semester (past, current,
     * or future/PLANNED) up to the student's total outstanding balance. Used for advance payments
     * initiated from the per-student Finance tab, not the bulk Collect Payment list.
     */
    @Transactional
    public CollectPaymentResponse collectAdvancePayment(Long studentId, CollectPaymentRequest request) {
        validateInstrumentMetadata(request);
        Long activeOverrideId = cashSettlementService != null
            ? cashSettlementService.assertEligibleToCollectAndGetOverrideId() : null;

        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));

        StudentFeeAllocation allocation = allocationRepository.findByStudentIdForUpdate(studentId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Fee allocation not found for student: " + student.getRollNumber()));

        if (allocation.getStatus() != FeeAllocationStatus.FINALIZED) {
            throw new IllegalStateException(
                "Fee allocation is not finalized for student: " + student.getRollNumber());
        }

        List<SemesterFee> semesterFees = semesterFeeRepository
            .findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(allocation.getId());

        Optional<Enquiry> sourceEnquiry = enquiryRepository.findByConvertedStudentId(studentId);
        BigDecimal totalEnquiryCredit = sourceEnquiry
            .map(e -> enquiryPaymentRepository.sumAmountPaidByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal alreadyAppliedCredit = sourceEnquiry
            .map(e -> creditApplicationRepository.sumAmountAppliedByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal remainingEnquiryCredit = totalEnquiryCredit.subtract(alreadyAppliedCredit).max(BigDecimal.ZERO);
        Map<Long, BigDecimal> cascadedPaid = FeeCascadeUtil.cascadePaid(
            semesterFees, installmentRepository::sumAmountPaidBySemesterFeeId);

        BigDecimal totalOutstanding = calculateTotalOutstanding(semesterFees, cascadedPaid, remainingEnquiryCredit, sourceEnquiry);
        if (totalOutstanding.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("No outstanding fees for student: " + student.getRollNumber());
        }

        boolean excessRequested = request.amount().compareTo(totalOutstanding) > 0;
        if (excessRequested) {
            if (!request.isAllowExcess()) {
                throw new IllegalStateException(
                    "Payment amount (" + request.amount() + ") exceeds total outstanding: " + totalOutstanding);
            }
            if (request.paymentMode() != PaymentMode.DEMAND_DRAFT && request.paymentMode() != PaymentMode.BANK_TRANSFER) {
                throw new IllegalStateException(
                    "Excess payment is only allowed for Demand Draft or Bank Transfer payments");
            }
            if (!permSecurityBean.has("FEE_COLLECT_EXCESS")) {
                throw new AccessDeniedException("Collecting an excess payment requires the FEE_COLLECT_EXCESS permission");
            }
        }

        // Deferred Realization (Track C): live Cheque/DD advance submissions issue ACK-YYYY-NNNNN only
        boolean isLegacyImport = request.receiptNumber() != null && !request.receiptNumber().isBlank();
        if (isDeferredInstrumentMode(request.paymentMode()) && !isLegacyImport && paymentInstrumentService != null) {
            return paymentInstrumentService.recordSubmission(
                student, allocation, request, true, activeOverrideId, totalOutstanding, totalOutstanding);
        }

        BigDecimal remaining = request.amount();
        List<String> allocationDetails = new ArrayList<>();
        List<SemesterPaymentDetail> installmentBreakdown = new ArrayList<>();
        String receiptNumber = isLegacyImport
            ? request.receiptNumber()
            : unifiedReceiptService.generateReceiptNumber(request.paymentDate().getYear());

        String creditSourceReceipts = sourceEnquiry
            .map(e -> enquiryPaymentRepository.findByEnquiryIdOrderByPaymentDateDesc(e.getId())
                .stream()
                .sorted(Comparator.comparing(EnquiryPayment::getPaymentDate))
                .map(EnquiryPayment::getReceiptNumber)
                .collect(Collectors.joining(", ")))
            .orElse(receiptNumber);

        for (SemesterFee sf : semesterFees) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) break;

            BigDecimal alreadyPaid = cascadedPaid.get(sf.getId());
            BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                    sourceEnquiry.get().getId(), sf.getId())
                : BigDecimal.ZERO;
            BigDecimal capacity = sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);
            BigDecimal creditForThis = remainingEnquiryCredit.min(capacity);
            remainingEnquiryCredit = remainingEnquiryCredit.subtract(creditForThis);

            if (creditForThis.compareTo(BigDecimal.ZERO) > 0 && sourceEnquiry.isPresent()) {
                creditApplicationRepository.save(new EnquiryCreditApplication(
                    sourceEnquiry.get(), student, sf, creditForThis, creditSourceReceipts, Instant.now()));
            }

            BigDecimal pendingForSemester = capacity.subtract(creditForThis).max(BigDecimal.ZERO);
            if (pendingForSemester.compareTo(BigDecimal.ZERO) <= 0) continue;

            BigDecimal payForThisSemester = remaining.min(pendingForSemester);
            FeeInstallment installment = new FeeInstallment(
                sf, student, payForThisSemester,
                request.paymentDate(), request.paymentMode(), receiptNumber
            );
            installment.setTransactionReference(request.transactionReference());
            installment.setRemarks(request.remarks());
            installmentRepository.save(installment);

            allocationDetails.add(sf.getSemesterLabel() + ": ₹" + payForThisSemester.toPlainString());
            installmentBreakdown.add(new SemesterPaymentDetail(
                sf.getSemesterLabel(), sf.getYearNumber(), sf.getSemesterSequence(), payForThisSemester
            ));
            remaining = remaining.subtract(payForThisSemester);
        }

        if (allocationDetails.isEmpty()) {
            throw new IllegalStateException("No pending fees found for student: " + student.getRollNumber());
        }

        BigDecimal amountActuallyPaid = request.amount().subtract(remaining);
        // With excess allowed, the receipt records the FULL amount physically received (matches
        // the bank/DD reference) — the unallocated portion is carved out as an auto refund below,
        // not silently dropped from the receipt.
        BigDecimal receiptAmount = excessRequested ? request.amount() : amountActuallyPaid;
        String installmentsCovered = installmentBreakdown.stream()
            .map(SemesterPaymentDetail::installmentLabel)
            .collect(Collectors.joining(", "));

        String feeCategory = allocation.isHasHostelFee() ? "TUITION_AND_HOSTEL" : "TUITION_ONLY";
        String collectedBy = currentUserResolver.resolveFullName();
        Long collectedByUserId = currentUserResolver.resolveCurrentUserId();

        unifiedReceiptService.saveStudentReceipt(
            receiptNumber,
            student.getId(), student.getFullName(), student.getRollNumber(), student.getAdmissionNumber(),
            student.getCourse() != null ? student.getCourse().getName()
                : student.getProgram() != null ? student.getProgram().getName() : null,
            receiptAmount,
            request.paymentDate(), request.paymentMode().name(),
            request.transactionReference(), request.remarks(),
            installmentsCovered, collectedBy, feeCategory,
            collectedByUserId, activeOverrideId,
            request.instrumentBankName(), request.instrumentBranch(),
            request.instrumentDate(), request.drawerName());

        if (excessRequested && remaining.compareTo(BigDecimal.ZERO) > 0) {
            feeRefundService.createAutoExcessRefund(student, receiptNumber, remaining);
        }

        return new CollectPaymentResponse(
            receiptNumber, student.getId(), student.getFullName(), student.getRollNumber(),
            receiptAmount, request.paymentDate(), request.paymentMode(),
            request.transactionReference(), request.remarks(),
            String.join("; ", allocationDetails),
            installmentBreakdown,
            feeCategory,
            java.time.Instant.now(),
            remaining.max(BigDecimal.ZERO),
            collectedBy
        );
    }

    /**
     * Atomically realizes a cleared Cheque/DD instrument onto the student's fee ledger
     * and generates the official sequential RCP-YYYY-NNNNN receipt using Bank Value Date.
     * If concurrent payments reduced outstanding below the instrument amount, any surplus
     * is automatically carved out into an AUTO_EXCESS FeeRefund so clearance never fails.
     */
    @Transactional
    public RealizedInstrumentResult realizeClearedInstrument(PaymentInstrument instrument, LocalDate bankValueDate) {
        Student student = studentRepository.findById(instrument.getStudentId())
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + instrument.getStudentId()));

        StudentFeeAllocation allocation = allocationRepository.findByStudentIdForUpdate(student.getId())
            .orElseThrow(() -> new ResourceNotFoundException(
                "Fee allocation not found for student: " + student.getRollNumber()));

        if (allocation.getStatus() != FeeAllocationStatus.FINALIZED) {
            throw new IllegalStateException(
                "Fee allocation is not finalized for student: " + student.getRollNumber());
        }

        List<SemesterFee> semesterFees = semesterFeeRepository
            .findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(allocation.getId());
        int joiningStartYear = termInstanceService.resolveJoiningStartYear(student);

        Optional<Enquiry> sourceEnquiry = enquiryRepository.findByConvertedStudentId(student.getId());
        BigDecimal totalEnquiryCredit = sourceEnquiry
            .map(e -> enquiryPaymentRepository.sumAmountPaidByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal alreadyAppliedCredit = sourceEnquiry
            .map(e -> creditApplicationRepository.sumAmountAppliedByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal remainingEnquiryCredit = totalEnquiryCredit.subtract(alreadyAppliedCredit).max(BigDecimal.ZERO);
        Map<Long, BigDecimal> cascadedPaid = FeeCascadeUtil.cascadePaid(
            semesterFees, installmentRepository::sumAmountPaidBySemesterFeeId);

        String receiptNumber = unifiedReceiptService.generateReceiptNumber(bankValueDate);
        PaymentMode mode = PaymentMode.valueOf(instrument.getInstrumentType());
        boolean isAdvance = "ADVANCE".equalsIgnoreCase(instrument.getCollectionType());

        String creditSourceReceipts = sourceEnquiry
            .map(e -> enquiryPaymentRepository.findByEnquiryIdOrderByPaymentDateDesc(e.getId())
                .stream()
                .sorted(Comparator.comparing(EnquiryPayment::getPaymentDate))
                .map(EnquiryPayment::getReceiptNumber)
                .collect(Collectors.joining(", ")))
            .orElse(receiptNumber);

        BigDecimal remaining = instrument.getAmount();
        List<String> allocationDetails = new ArrayList<>();
        List<SemesterPaymentDetail> installmentBreakdown = new ArrayList<>();

        for (SemesterFee sf : semesterFees) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) break;
            if (!isAdvance && !termInstanceService.isSemesterFeeCollectibleNow(
                    joiningStartYear, sf.getYearNumber(), sf.getSemesterSequence())) {
                BigDecimal skippedPaid = cascadedPaid.get(sf.getId());
                BigDecimal skippedCredited = sourceEnquiry.isPresent()
                    ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                        sourceEnquiry.get().getId(), sf.getId())
                    : BigDecimal.ZERO;
                if (sf.getAmount().subtract(skippedPaid).subtract(skippedCredited).compareTo(BigDecimal.ZERO) > 0) {
                    break;
                }
                continue;
            }

            BigDecimal alreadyPaid = cascadedPaid.get(sf.getId());
            BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                    sourceEnquiry.get().getId(), sf.getId())
                : BigDecimal.ZERO;
            BigDecimal capacity = sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);
            BigDecimal creditForThis = remainingEnquiryCredit.min(capacity);
            remainingEnquiryCredit = remainingEnquiryCredit.subtract(creditForThis);

            if (creditForThis.compareTo(BigDecimal.ZERO) > 0 && sourceEnquiry.isPresent()) {
                creditApplicationRepository.save(new EnquiryCreditApplication(
                    sourceEnquiry.get(), student, sf, creditForThis, creditSourceReceipts, Instant.now()));
            }

            BigDecimal pendingForSemester = capacity.subtract(creditForThis).max(BigDecimal.ZERO);
            if (pendingForSemester.compareTo(BigDecimal.ZERO) <= 0) continue;

            BigDecimal payForThisSemester = remaining.min(pendingForSemester);
            FeeInstallment installment = new FeeInstallment(
                sf, student, payForThisSemester,
                bankValueDate, mode, receiptNumber
            );
            installment.setTransactionReference(instrument.getInstrumentNumber());
            installment.setRemarks(instrument.getRemarks());
            installmentRepository.save(installment);

            allocationDetails.add(sf.getSemesterLabel() + ": ₹" + payForThisSemester.toPlainString());
            installmentBreakdown.add(new SemesterPaymentDetail(
                sf.getSemesterLabel(), sf.getYearNumber(), sf.getSemesterSequence(), payForThisSemester
            ));
            remaining = remaining.subtract(payForThisSemester);
        }

        // Concurrent payment overflow safety net: if standard allocation left surplus, allocate to remaining future semesters
        if (remaining.compareTo(BigDecimal.ZERO) > 0 && !isAdvance) {
            Map<Long, BigDecimal> refreshedPaid = FeeCascadeUtil.cascadePaid(
                semesterFees, installmentRepository::sumAmountPaidBySemesterFeeId);
            for (SemesterFee sf : semesterFees) {
                if (remaining.compareTo(BigDecimal.ZERO) <= 0) break;
                BigDecimal alreadyPaid = refreshedPaid.get(sf.getId());
                BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                    ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                        sourceEnquiry.get().getId(), sf.getId())
                    : BigDecimal.ZERO;
                BigDecimal pendingForSemester = sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);
                if (pendingForSemester.compareTo(BigDecimal.ZERO) <= 0) continue;

                BigDecimal payForThisSemester = remaining.min(pendingForSemester);
                FeeInstallment installment = new FeeInstallment(
                    sf, student, payForThisSemester,
                    bankValueDate, mode, receiptNumber
                );
                installment.setTransactionReference(instrument.getInstrumentNumber());
                installment.setRemarks(instrument.getRemarks());
                installmentRepository.save(installment);

                allocationDetails.add(sf.getSemesterLabel() + ": ₹" + payForThisSemester.toPlainString());
                installmentBreakdown.add(new SemesterPaymentDetail(
                    sf.getSemesterLabel(), sf.getYearNumber(), sf.getSemesterSequence(), payForThisSemester
                ));
                remaining = remaining.subtract(payForThisSemester);
            }
        }

        String installmentsCovered = installmentBreakdown.isEmpty()
            ? "Excess / Overpayment (Auto-Refund)"
            : installmentBreakdown.stream()
                .map(SemesterPaymentDetail::installmentLabel)
                .collect(Collectors.joining(", "));

        String feeCategory = allocation.isHasHostelFee() ? "TUITION_AND_HOSTEL" : "TUITION_ONLY";
        String collectedBy = instrument.getCollectedByName() != null
            ? instrument.getCollectedByName() : currentUserResolver.resolveFullName();

        PaymentReceipt savedReceipt = unifiedReceiptService.saveClearedInstrumentReceipt(
            receiptNumber,
            student.getId(), student.getFullName(), student.getRollNumber(), student.getAdmissionNumber(),
            student.getCourse() != null ? student.getCourse().getName()
                : student.getProgram() != null ? student.getProgram().getName() : null,
            instrument.getAmount(),
            bankValueDate,
            instrument.getInstrumentType(),
            instrument.getInstrumentNumber(),
            instrument.getRemarks(),
            installmentsCovered,
            collectedBy,
            feeCategory,
            instrument.getCollectedByUserId(),
            instrument.getIssuedUnderOverrideId(),
            instrument.getBankName(),
            instrument.getBranchName(),
            instrument.getInstrumentDate(),
            instrument.getDrawerName(),
            instrument.getId(),
            instrument.getSettlementBatchId()
        );

        // If any surplus remains (allowExcess or concurrent payment), create AUTO_EXCESS refund (immediately eligible!)
        if (remaining.compareTo(BigDecimal.ZERO) > 0) {
            feeRefundService.createAutoExcessRefund(student, receiptNumber, remaining);
        }

        CollectPaymentResponse response = new CollectPaymentResponse(
            receiptNumber, student.getId(), student.getFullName(), student.getRollNumber(),
            instrument.getAmount(), bankValueDate, mode,
            instrument.getInstrumentNumber(), instrument.getRemarks(),
            allocationDetails.isEmpty() ? "Overpayment routed to Auto-Excess Refund" : String.join("; ", allocationDetails),
            installmentBreakdown,
            feeCategory,
            Instant.now(),
            remaining.max(BigDecimal.ZERO),
            collectedBy,
            "RECEIPT",
            instrument.getAcknowledgmentNumber(),
            instrument.getId(),
            "CLEARED"
        );

        return new RealizedInstrumentResult(savedReceipt, response);
    }

    /**
     * Public entry point for screens (e.g. Collect Payment list) that need the same
     * currently-due figure used at actual collection time, without performing a collection.
     * Returns ZERO for students with no finalized allocation.
     */
    public BigDecimal getCollectibleOutstanding(Student student) {
        StudentFeeAllocation allocation = allocationRepository.findByStudentId(student.getId()).orElse(null);
        if (allocation == null) {
            return BigDecimal.ZERO;
        }

        List<SemesterFee> semesterFees = semesterFeeRepository
            .findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(allocation.getId());
        int joiningStartYear = termInstanceService.resolveJoiningStartYear(student);

        Optional<Enquiry> sourceEnquiry = enquiryRepository.findByConvertedStudentId(student.getId());
        BigDecimal totalEnquiryCredit = sourceEnquiry
            .map(e -> enquiryPaymentRepository.sumAmountPaidByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal alreadyAppliedCredit = sourceEnquiry
            .map(e -> creditApplicationRepository.sumAmountAppliedByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal remainingEnquiryCredit = totalEnquiryCredit.subtract(alreadyAppliedCredit).max(BigDecimal.ZERO);
        Map<Long, BigDecimal> cascadedPaid = FeeCascadeUtil.cascadePaid(
            semesterFees, installmentRepository::sumAmountPaidBySemesterFeeId);

        return calculateCollectibleOutstanding(semesterFees, cascadedPaid, remainingEnquiryCredit, sourceEnquiry, joiningStartYear);
    }

    /**
     * Returns the outstanding amount of just the single next unpaid, currently-open semester fee
     * — the figure a front-desk collector actually asks for right now. Differs from
     * {@link #getCollectibleOutstanding}, which sums EVERY currently-open semester fee (the upper
     * bound one payment may cover, e.g. two already-open semesters paid together).
     * Returns ZERO for students with no finalized allocation.
     */
    public BigDecimal getCurrentInstallmentDue(Student student) {
        StudentFeeAllocation allocation = allocationRepository.findByStudentId(student.getId()).orElse(null);
        if (allocation == null) {
            return BigDecimal.ZERO;
        }

        List<SemesterFee> semesterFees = semesterFeeRepository
            .findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(allocation.getId());
        int joiningStartYear = termInstanceService.resolveJoiningStartYear(student);

        Optional<Enquiry> sourceEnquiry = enquiryRepository.findByConvertedStudentId(student.getId());
        BigDecimal totalEnquiryCredit = sourceEnquiry
            .map(e -> enquiryPaymentRepository.sumAmountPaidByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal alreadyAppliedCredit = sourceEnquiry
            .map(e -> creditApplicationRepository.sumAmountAppliedByEnquiryId(e.getId()))
            .orElse(BigDecimal.ZERO);
        BigDecimal remainingCredit = totalEnquiryCredit.subtract(alreadyAppliedCredit).max(BigDecimal.ZERO);
        Map<Long, BigDecimal> cascadedPaid = FeeCascadeUtil.cascadePaid(
            semesterFees, installmentRepository::sumAmountPaidBySemesterFeeId);

        for (SemesterFee sf : semesterFees) {
            boolean collectibleNow = termInstanceService.isSemesterFeeCollectibleNow(
                joiningStartYear, sf.getYearNumber(), sf.getSemesterSequence());
            BigDecimal alreadyPaid = cascadedPaid.get(sf.getId());
            BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                    sourceEnquiry.get().getId(), sf.getId())
                : BigDecimal.ZERO;
            BigDecimal capacity = sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);

            if (!collectibleNow) {
                // Mirror calculateCollectibleOutstanding()'s break logic: a non-open semester
                // with real outstanding stops the search — later semesters aren't open either.
                if (capacity.compareTo(BigDecimal.ZERO) > 0) {
                    break;
                }
                continue;
            }

            BigDecimal creditForThis = remainingCredit.min(capacity);
            remainingCredit = remainingCredit.subtract(creditForThis);
            BigDecimal outstanding = capacity.subtract(creditForThis).max(BigDecimal.ZERO);
            if (outstanding.compareTo(BigDecimal.ZERO) > 0) {
                return outstanding;
            }
        }
        return BigDecimal.ZERO;
    }

    /**
     * Sums outstanding only across installments that are currently open for collection
     * (their TermInstance is OPEN or LOCKED, not still PLANNED) — future terms are excluded
     * from the collectible cap even though they still count toward the student's full balance
     * shown elsewhere (e.g. the Fee Explorer).
     */
    /**
     * Client Rule #3 & Decision #4: Enforce mandatory Student Cheque / Demand Draft instrument metadata
     * on live collections (skipped only for legacy migration imports that supply a pre-assigned receiptNumber).
     */
    private void validateInstrumentMetadata(CollectPaymentRequest request) {
        if (request == null || request.paymentMode() == null) {
            return;
        }
        if (request.receiptNumber() != null && !request.receiptNumber().isBlank()) {
            if (!permSecurityBean.has("FINANCE_LEGACY_BACKFILL_RUN")) {
                throw new AccessDeniedException(
                    "Supplying a custom receipt number is restricted to legacy backfill migrations.");
            }
            return;
        }
        if (request.paymentMode() == PaymentMode.CHEQUE || request.paymentMode() == PaymentMode.DEMAND_DRAFT) {
            String ref = request.transactionReference() != null ? request.transactionReference().trim() : "";
            if (ref.isEmpty()) {
                throw new IllegalStateException(
                    request.paymentMode() == PaymentMode.CHEQUE
                        ? "6-digit Cheque number is required for Cheque payments."
                        : "Demand Draft number is required for Demand Draft payments.");
            }
            if (request.paymentMode() == PaymentMode.CHEQUE && !ref.matches("^\\d{6}$")) {
                throw new IllegalStateException("Cheque number must be a valid 6-digit number.");
            }
            if (request.instrumentBankName() == null || request.instrumentBankName().isBlank()) {
                throw new IllegalStateException("Issuing Bank Name is required for Cheque / Demand Draft payments.");
            }
            if (request.instrumentDate() == null) {
                throw new IllegalStateException("Instrument Date is required for Cheque / Demand Draft payments.");
            }
            if (request.drawerName() == null || request.drawerName().isBlank()) {
                throw new IllegalStateException("Drawer / Account Holder Name is required for Cheque / Demand Draft payments.");
            }
            if (request.amount() != null && paymentReceiptRepository.existsActiveDuplicateInstrument(
                    ref, request.instrumentBankName().trim(), request.amount())) {
                throw new IllegalStateException(
                    "Duplicate " + request.paymentMode().name() + " #" + ref + " (" + request.instrumentBankName().trim()
                    + ", ₹" + request.amount().toPlainString() + ") is already recorded as active/cleared. "
                    + "Verify the instrument number or wait for prior bounce reversal.");
            }
        }
    }

    private BigDecimal calculateCollectibleOutstanding(List<SemesterFee> semesterFees,
                                                         Map<Long, BigDecimal> cascadedPaid,
                                                         BigDecimal netRemainingEnquiryCredit,
                                                         Optional<Enquiry> sourceEnquiry,
                                                         int joiningStartYear) {
        BigDecimal totalOutstanding = BigDecimal.ZERO;
        BigDecimal remainingCredit = netRemainingEnquiryCredit;

        for (SemesterFee sf : semesterFees) {
            // Mirror collectPayment()'s loop exactly: a not-yet-open installment is skipped
            // entirely, including credit consumption, so credit carries forward to the next
            // collectible installment instead of being absorbed by a future, untouched one.
            boolean collectibleNow = termInstanceService.isSemesterFeeCollectibleNow(
                joiningStartYear, sf.getYearNumber(), sf.getSemesterSequence());
            if (!collectibleNow) {
                // Mirror collectPayment()'s break logic: if this non-open semester has outstanding
                // balance, stop counting — later semesters are not collectible either.
                BigDecimal alreadyPaid = cascadedPaid.get(sf.getId());
                BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                    ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                        sourceEnquiry.get().getId(), sf.getId())
                    : BigDecimal.ZERO;
                if (sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).compareTo(BigDecimal.ZERO) > 0) {
                    break;
                }
                continue;
            }

            BigDecimal alreadyPaid = cascadedPaid.get(sf.getId());
            BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                    sourceEnquiry.get().getId(), sf.getId())
                : BigDecimal.ZERO;
            BigDecimal capacity = sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);
            BigDecimal creditForThis = remainingCredit.min(capacity);
            remainingCredit = remainingCredit.subtract(creditForThis);

            totalOutstanding = totalOutstanding.add(capacity.subtract(creditForThis).max(BigDecimal.ZERO));
        }

        return totalOutstanding;
    }

    /** Same as calculateCollectibleOutstanding but without the term-gate — covers all semesters. */
    private BigDecimal calculateTotalOutstanding(List<SemesterFee> semesterFees,
                                                  Map<Long, BigDecimal> cascadedPaid,
                                                  BigDecimal netRemainingEnquiryCredit,
                                                  Optional<Enquiry> sourceEnquiry) {
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal remainingCredit = netRemainingEnquiryCredit;

        for (SemesterFee sf : semesterFees) {
            BigDecimal alreadyPaid = cascadedPaid.get(sf.getId());
            BigDecimal alreadyCredited = sourceEnquiry.isPresent()
                ? creditApplicationRepository.sumAmountAppliedByEnquiryIdAndSemesterFeeId(
                    sourceEnquiry.get().getId(), sf.getId())
                : BigDecimal.ZERO;
            BigDecimal capacity = sf.getAmount().subtract(alreadyPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);
            BigDecimal creditForThis = remainingCredit.min(capacity);
            remainingCredit = remainingCredit.subtract(creditForThis);

            total = total.add(capacity.subtract(creditForThis).max(BigDecimal.ZERO));
        }

        return total;
    }

    public List<ReceiptResponse> getReceipts(Long studentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new ResourceNotFoundException("Student not found with id: " + studentId);
        }

        List<FeeInstallment> installments = installmentRepository.findByStudentIdOrderByPaymentDateDesc(studentId);
        // Keyed by the receipt itself, not directly by getCollectedBy() -- Collectors.toMap rejects
        // null values outright (regardless of merge function), and collected_by is legitimately
        // null for legacy/backfilled receipts (see V122 migration), which crashed this with an NPE.
        Map<String, com.cms.model.PaymentReceipt> receiptsByNumber = paymentReceiptRepository
            .findByReceiptNumberIn(installments.stream().map(FeeInstallment::getReceiptNumber).distinct().toList())
            .stream()
            .collect(Collectors.toMap(com.cms.model.PaymentReceipt::getReceiptNumber, r -> r, (a, b) -> a));

        List<ReceiptResponse> receipts = installments.stream()
            .map(fi -> toReceiptResponse(fi, receiptsByNumber.get(fi.getReceiptNumber())))
            .collect(Collectors.toCollection(ArrayList::new));

        // Double-entry paired CHEQUE_BOUNCE reversal rows so Payment History reconciles 1:1 with Paid KPI
        Map<String, List<FeeInstallment>> bouncedByReceipt = new LinkedHashMap<>();
        for (FeeInstallment fi : installments) {
            com.cms.model.PaymentReceipt receipt = receiptsByNumber.get(fi.getReceiptNumber());
            boolean isBounced = (receipt != null && "BOUNCED".equals(receipt.getInstrumentStatus()))
                || (fi.getRefundNumber() != null && fi.getRefundNumber().startsWith("BOUNCED-"));
            if (isBounced) {
                bouncedByReceipt.computeIfAbsent(fi.getReceiptNumber(), k -> new ArrayList<>()).add(fi);
            }
        }
        bouncedByReceipt.forEach((receiptNumber, bouncedItems) ->
            receipts.add(toChequeBounceReceiptResponse(receiptNumber, bouncedItems, receiptsByNumber.get(receiptNumber)))
        );

        // Approved student refund vouchers
        refundRepository.findByStudentIdAndStatusOrderByPaymentDateDescIdDesc(studentId, "APPROVED")
            .stream()
            .map(r -> toRefundReceiptResponse(r, studentId))
            .forEach(receipts::add);

        // Enquiry-stage payments for the converted student
        enquiryRepository.findByConvertedStudentId(studentId).ifPresent(enquiry -> {
            enquiryPaymentRepository.findByEnquiryIdOrderByPaymentDateDesc(enquiry.getId()).stream()
                .map(p -> toEnquiryPaymentReceiptResponse(p, studentId))
                .forEach(receipts::add);
            refundRepository.findByEnquiryIdAndStatusOrderByPaymentDateDescIdDesc(enquiry.getId(), "APPROVED")
                .stream()
                .map(r -> toRefundReceiptResponse(r, studentId))
                .forEach(receipts::add);
        });

        // Paid late-fee penalty receipts (isolated from FeeInstallment principal ledger)
        if (penaltyRepository != null) {
            penaltyRepository.findByStudentIdAndIsPaidTrueOrderByPaymentDateDescIdDesc(studentId)
                .stream()
                .filter(p -> p.getReceiptNumber() != null && !p.getReceiptNumber().isBlank())
                .map(this::toLateFeeReceiptResponse)
                .forEach(receipts::add);
        }

        receipts.sort(
            Comparator.comparing(ReceiptResponse::paymentDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ReceiptResponse::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ReceiptResponse::id, Comparator.nullsLast(Comparator.reverseOrder()))
        );

        return receipts;
    }

    private ReceiptResponse toEnquiryPaymentReceiptResponse(EnquiryPayment p, Long studentId) {
        String feeCategory = p.getEnquiry().getStudentType() == com.cms.model.enums.StudentType.HOSTELER
            ? "TUITION_AND_HOSTEL" : "TUITION_ONLY";
        return new ReceiptResponse(
            p.getId(), p.getReceiptNumber(),
            studentId, p.getEnquiry().getName(), null,
            null, null, null,
            p.getAmountPaid(), p.getPaymentDate(), p.getPaymentMode().name(),
            p.getTransactionReference(), p.getRemarks(), p.getCreatedAt(),
            "ENQUIRY_PAYMENT", null, feeCategory, p.getCollectedBy()
        );
    }

    private ReceiptResponse toRefundReceiptResponse(FeeRefund refund, Long studentId) {
        return new ReceiptResponse(
            refund.getId(), refund.getRefundNumber(),
            studentId, refund.getStudentName(), refund.getRollNumber(),
            null, null, null,
            refund.getRefundAmount().negate(), refund.getPaymentDate(), refund.getPaymentMode(),
            refund.getTransactionReference(), refund.getReason(), refund.getApprovedAt(),
            "REFUND", refund.getOriginalReceiptNumber(), null, refund.getApprovedBy()
        );
    }

    private ReceiptResponse toLateFeeReceiptResponse(com.cms.model.Penalty penalty) {
        BigDecimal paid = penalty.getPaidAmount() != null ? penalty.getPaidAmount() : penalty.getTotalPenalty();
        return new ReceiptResponse(
            penalty.getId(),
            penalty.getReceiptNumber(),
            penalty.getStudent().getId(),
            penalty.getStudent().getFullName(),
            penalty.getStudent().getRollNumber(),
            penalty.getSemesterFee().getId(),
            "Late Fee Penalty — " + penalty.getSemesterFee().getSemesterLabel(),
            penalty.getSemesterFee().getYearNumber(),
            paid,
            penalty.getPaymentDate() != null ? penalty.getPaymentDate() : penalty.getPenaltyEndDate(),
            penalty.getPaymentMode(),
            penalty.getTransactionReference(),
            penalty.getPaymentRemarks(),
            penalty.getPaidAt() != null ? penalty.getPaidAt() : penalty.getUpdatedAt(),
            "LATE_FEE",
            null,
            "LATE_FEE",
            penalty.getCollectedBy()
        );
    }

    public ReceiptResponse getReceiptById(Long studentId, Long installmentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new ResourceNotFoundException("Student not found with id: " + studentId);
        }
        FeeInstallment installment = installmentRepository.findById(installmentId)
            .orElseThrow(() -> new ResourceNotFoundException("Receipt not found with id: " + installmentId));

        if (!installment.getStudent().getId().equals(studentId)) {
            throw new ResourceNotFoundException("Receipt not found for student with id: " + studentId);
        }

        com.cms.model.PaymentReceipt receipt = paymentReceiptRepository.findByReceiptNumber(installment.getReceiptNumber())
            .orElse(null);
        return toReceiptResponse(installment, receipt);
    }

    public List<ReceiptSummaryResponse> getAllReceiptSummaries() {
        Map<String, List<FeeInstallment>> grouped =
            installmentRepository.findAllByOrderByPaymentDateDescIdDesc().stream()
                .filter(fi -> fi.getRefundedAt() == null)
                .collect(Collectors.groupingBy(
                    FeeInstallment::getReceiptNumber, LinkedHashMap::new, Collectors.toList()));

        return grouped.values().stream().map(items -> {
            FeeInstallment first = items.getFirst();

            BigDecimal total = items.stream()
                .map(FeeInstallment::getAmountPaid)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

            List<SemesterPaymentDetail> breakdown = items.stream()
                .map(fi -> new SemesterPaymentDetail(
                    fi.getSemesterFee().getSemesterLabel(),
                    fi.getSemesterFee().getYearNumber(),
                    fi.getSemesterFee().getSemesterSequence(),
                    fi.getAmountPaid()))
                .toList();

            String covered = breakdown.stream()
                .map(SemesterPaymentDetail::installmentLabel)
                .collect(Collectors.joining(", "));

            return new ReceiptSummaryResponse(
                first.getReceiptNumber(),
                first.getStudent().getId(),
                first.getStudent().getFullName(),
                first.getStudent().getRollNumber(),
                total,
                first.getPaymentDate(),
                first.getPaymentMode(),
                first.getTransactionReference(),
                first.getRemarks(),
                covered,
                breakdown,
                first.getCreatedAt());
        }).toList();
    }

    private ReceiptResponse toReceiptResponse(FeeInstallment fi, com.cms.model.PaymentReceipt receipt) {
        String feeCategory = fi.getSemesterFee().getAllocation().isHasHostelFee()
            ? "TUITION_AND_HOSTEL" : "TUITION_ONLY";
        String instrumentStatus = receipt != null ? receipt.getInstrumentStatus() : null;
        if (instrumentStatus == null && fi.getRefundNumber() != null && fi.getRefundNumber().startsWith("BOUNCED-")) {
            instrumentStatus = "BOUNCED";
        }
        return new ReceiptResponse(
            fi.getId(), fi.getReceiptNumber(),
            fi.getStudent().getId(), fi.getStudent().getFullName(), fi.getStudent().getRollNumber(),
            fi.getSemesterFee().getId(), fi.getSemesterFee().getSemesterLabel(),
            fi.getSemesterFee().getYearNumber(),
            fi.getAmountPaid(), fi.getPaymentDate(), fi.getPaymentMode().name(),
            fi.getTransactionReference(), fi.getRemarks(), fi.getCreatedAt(),
            "PAYMENT", null, feeCategory,
            receipt != null ? receipt.getCollectedBy() : null,
            instrumentStatus,
            receipt != null ? receipt.getInstrumentBankName() : null,
            receipt != null ? receipt.getBouncedAt() : fi.getRefundedAt(),
            receipt != null ? receipt.getBounceReason() : null,
            receipt != null ? receipt.getBankReturnMemoRef() : null
        );
    }

    private ReceiptResponse toChequeBounceReceiptResponse(String originalReceiptNumber,
                                                           List<FeeInstallment> bouncedItems,
                                                           com.cms.model.PaymentReceipt receipt) {
        FeeInstallment first = bouncedItems.getFirst();
        BigDecimal totalBounced = bouncedItems.stream()
            .map(FeeInstallment::getAmountPaid)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        Instant bouncedAt = receipt != null && receipt.getBouncedAt() != null
            ? receipt.getBouncedAt()
            : first.getRefundedAt();
        java.time.LocalDate bounceDate = bouncedAt != null
            ? bouncedAt.atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate()
            : first.getPaymentDate();
        String labels = bouncedItems.stream()
            .map(fi -> fi.getSemesterFee().getSemesterLabel())
            .distinct()
            .collect(Collectors.joining(", "));
        String bounceNumber = first.getRefundNumber() != null && !first.getRefundNumber().isBlank()
            ? first.getRefundNumber()
            : "BOUNCED-" + originalReceiptNumber;
        String feeCategory = first.getSemesterFee().getAllocation().isHasHostelFee()
            ? "TUITION_AND_HOSTEL" : "TUITION_ONLY";

        return new ReceiptResponse(
            -first.getId(),
            bounceNumber,
            first.getStudent().getId(),
            first.getStudent().getFullName(),
            first.getStudent().getRollNumber(),
            first.getSemesterFee().getId(),
            labels,
            first.getSemesterFee().getYearNumber(),
            totalBounced.negate(),
            bounceDate,
            first.getPaymentMode().name(),
            first.getTransactionReference(),
            receipt != null && receipt.getBounceReason() != null ? receipt.getBounceReason() : first.getRemarks(),
            bouncedAt != null ? bouncedAt : first.getCreatedAt(),
            "CHEQUE_BOUNCE",
            originalReceiptNumber,
            feeCategory,
            receipt != null ? receipt.getCollectedBy() : null,
            "BOUNCED",
            receipt != null ? receipt.getInstrumentBankName() : null,
            bouncedAt,
            receipt != null ? receipt.getBounceReason() : null,
            receipt != null ? receipt.getBankReturnMemoRef() : null
        );
    }

    public List<EnquiryCreditApplicationDto> getCreditApplicationsByStudent(Long studentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new ResourceNotFoundException("Student not found with id: " + studentId);
        }
        return creditApplicationRepository.findByStudentIdOrderByAppliedAtDesc(studentId)
            .stream().map(this::toCreditApplicationDto).toList();
    }

    public List<EnquiryCreditApplicationDto> getCreditApplicationsByEnquiry(Long enquiryId) {
        return creditApplicationRepository.findByEnquiryIdOrderByAppliedAtDesc(enquiryId)
            .stream().map(this::toCreditApplicationDto).toList();
    }

    private EnquiryCreditApplicationDto toCreditApplicationDto(EnquiryCreditApplication a) {
        return new EnquiryCreditApplicationDto(
            a.getId(),
            a.getEnquiry().getId(),
            a.getEnquiry().getName(),
            a.getStudent().getId(),
            a.getStudent().getFullName(),
            a.getStudent().getRollNumber(),
            a.getSemesterFee().getId(),
            a.getSemesterFee().getSemesterLabel(),
            a.getAmountApplied(),
            a.getReceiptNumber(),
            a.getAppliedAt()
        );
    }

}
