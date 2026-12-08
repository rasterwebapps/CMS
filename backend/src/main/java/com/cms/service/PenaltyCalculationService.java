package com.cms.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.dto.CollectPenaltyRequest;
import com.cms.dto.CollectPenaltyResponse;
import com.cms.dto.PenaltyResponse;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AcademicYear;
import com.cms.model.Penalty;
import com.cms.model.SemesterFee;
import com.cms.model.Student;
import com.cms.model.TermBillingSchedule;
import com.cms.model.enums.LateFeeType;
import com.cms.model.enums.PaymentInstrumentStatus;
import com.cms.model.enums.PaymentMode;
import com.cms.model.enums.TermType;
import com.cms.repository.AcademicYearRepository;
import com.cms.repository.EnquiryPaymentRepository;
import com.cms.repository.EnquiryRepository;
import com.cms.repository.FeeInstallmentRepository;
import com.cms.repository.PaymentInstrumentRepository;
import com.cms.repository.PenaltyRepository;
import com.cms.repository.SemesterFeeRepository;
import com.cms.repository.StudentFeeAllocationRepository;
import com.cms.repository.StudentRepository;
import com.cms.repository.TermBillingScheduleRepository;
import com.cms.util.CurrentUserResolver;
import com.cms.util.FeeCascadeUtil;

@Service
@Transactional(readOnly = true)
public class PenaltyCalculationService {

    /** Immediate payment modes allowed for late-fee penalty collection (no deferred Cheque/DD). */
    public static final Set<PaymentMode> ALLOWED_PENALTY_MODES = EnumSet.of(
        PaymentMode.CASH, PaymentMode.UPI, PaymentMode.CARD, PaymentMode.BANK_TRANSFER
    );

    private final PenaltyRepository penaltyRepository;
    private final SemesterFeeRepository semesterFeeRepository;
    private final FeeInstallmentRepository installmentRepository;
    private final StudentFeeAllocationRepository allocationRepository;
    private final StudentRepository studentRepository;

    @Autowired(required = false)
    private TermBillingScheduleRepository billingScheduleRepository;

    @Autowired(required = false)
    private AcademicYearRepository academicYearRepository;

    @Autowired(required = false)
    private TermInstanceService termInstanceService;

    @Autowired(required = false)
    private EnquiryRepository enquiryRepository;

    @Autowired(required = false)
    private EnquiryPaymentRepository enquiryPaymentRepository;

    @Autowired(required = false)
    private PaymentInstrumentRepository paymentInstrumentRepository;

    @Autowired(required = false)
    private UnifiedReceiptService unifiedReceiptService;

    @Autowired(required = false)
    private CashSettlementService cashSettlementService;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Autowired(required = false)
    private CurrentUserResolver currentUserResolver;

    public PenaltyCalculationService(PenaltyRepository penaltyRepository,
                                      SemesterFeeRepository semesterFeeRepository,
                                      FeeInstallmentRepository installmentRepository,
                                      StudentFeeAllocationRepository allocationRepository,
                                      StudentRepository studentRepository) {
        this.penaltyRepository = penaltyRepository;
        this.semesterFeeRepository = semesterFeeRepository;
        this.installmentRepository = installmentRepository;
        this.allocationRepository = allocationRepository;
        this.studentRepository = studentRepository;
    }

    // Setters for targeted unit testing without Spring context
    public void setBillingScheduleRepository(TermBillingScheduleRepository billingScheduleRepository) {
        this.billingScheduleRepository = billingScheduleRepository;
    }

    public void setAcademicYearRepository(AcademicYearRepository academicYearRepository) {
        this.academicYearRepository = academicYearRepository;
    }

    public void setTermInstanceService(TermInstanceService termInstanceService) {
        this.termInstanceService = termInstanceService;
    }

    public void setEnquiryRepository(EnquiryRepository enquiryRepository) {
        this.enquiryRepository = enquiryRepository;
    }

    public void setEnquiryPaymentRepository(EnquiryPaymentRepository enquiryPaymentRepository) {
        this.enquiryPaymentRepository = enquiryPaymentRepository;
    }

    public void setPaymentInstrumentRepository(PaymentInstrumentRepository paymentInstrumentRepository) {
        this.paymentInstrumentRepository = paymentInstrumentRepository;
    }

    public void setUnifiedReceiptService(UnifiedReceiptService unifiedReceiptService) {
        this.unifiedReceiptService = unifiedReceiptService;
    }

    public void setCashSettlementService(CashSettlementService cashSettlementService) {
        this.cashSettlementService = cashSettlementService;
    }

    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    public void setCurrentUserResolver(CurrentUserResolver currentUserResolver) {
        this.currentUserResolver = currentUserResolver;
    }

    /**
     * On-demand late-fee penalty calculation & recalculation for a student, driven exclusively
     * by Academic Year -> Fee Billing Schedule ({@link TermBillingSchedule}).
     *
     * <p>Rules:
     * <ul>
     *   <li>Already {@code PAID} or {@code WAIVED} penalties are immutable and never modified.</li>
     *   <li>If no schedule exists or {@code lateFeeAmount <= 0}, no penalty accrues (stale unpaid rows are removed).</li>
     *   <li>{@code effectiveDueDate = semesterFee.dueDate + graceDays}.</li>
     *   <li>{@code FLAT}: one-time {@code lateFeeAmount} once past {@code effectiveDueDate}.</li>
     *   <li>{@code PER_DAY}: {@code lateFeeAmount * daysLate} accruing on any unpaid/partial principal balance
     *       until 100% of that semester's principal is paid, then frozen at the final payment date.</li>
     *   <li>Timely in-clearance Cheque/DD instruments submitted on/before {@code effectiveDueDate}
     *       protect the student from bank/accounts clearing delays (consumed sequentially).</li>
     * </ul>
     */
    @Transactional
    public PenaltyResponse calculatePenalties(Long studentId) {
        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));

        var allocation = allocationRepository.findByStudentId(studentId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Fee allocation not found for student: " + student.getRollNumber()));

        List<SemesterFee> semesterFees = semesterFeeRepository
            .findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(allocation.getId());
        LocalDate today = LocalDate.now();

        Map<Long, BigDecimal> cascadedPaid = FeeCascadeUtil.cascadePaid(
            semesterFees, installmentRepository::sumAmountPaidBySemesterFeeId);

        BigDecimal remainingEnquiryCredit = BigDecimal.ZERO;
        if (enquiryRepository != null && enquiryPaymentRepository != null) {
            remainingEnquiryCredit = enquiryRepository.findByConvertedStudentId(studentId)
                .map(e -> {
                    BigDecimal sum = enquiryPaymentRepository.sumAmountPaidByEnquiryId(e.getId());
                    return sum != null ? sum : BigDecimal.ZERO;
                })
                .orElse(BigDecimal.ZERO);
        }

        int joiningStartYear = resolveJoiningStartYear(student, today);
        Long admissionAyId = resolveAdmissionAcademicYearId(student, joiningStartYear);
        BigDecimal timelyConsumed = BigDecimal.ZERO;

        for (SemesterFee sf : semesterFees) {
            BigDecimal feeInstallmentPaid = cascadedPaid.getOrDefault(sf.getId(), BigDecimal.ZERO);
            BigDecimal maxCredit = sf.getAmount().subtract(feeInstallmentPaid).max(BigDecimal.ZERO);
            BigDecimal creditForThis = remainingEnquiryCredit.min(maxCredit);
            remainingEnquiryCredit = remainingEnquiryCredit.subtract(creditForThis);
            BigDecimal principalPending = sf.getAmount().subtract(feeInstallmentPaid).subtract(creditForThis)
                .max(BigDecimal.ZERO);

            List<Penalty> existingList = penaltyRepository.findBySemesterFeeId(sf.getId());
            Penalty existing = existingList.isEmpty() ? null : existingList.getFirst();

            // Immutable terminal states: PAID or WAIVED penalties are never touched
            if (existing != null && (Boolean.TRUE.equals(existing.getIsPaid()) || Boolean.TRUE.equals(existing.getIsWaived()))) {
                continue;
            }

            TermBillingSchedule schedule = resolveBillingSchedule(sf, joiningStartYear, admissionAyId).orElse(null);
            if (schedule == null || schedule.getLateFeeAmount() == null
                    || schedule.getLateFeeAmount().compareTo(BigDecimal.ZERO) <= 0) {
                if (existing != null) {
                    penaltyRepository.delete(existing);
                }
                continue;
            }

            int graceDays = schedule.getGraceDays() != null ? Math.max(0, schedule.getGraceDays()) : 0;
            LocalDate effectiveDueDate = sf.getDueDate().plusDays(graceDays);
            LateFeeType lateFeeType = schedule.getLateFeeType() != null ? schedule.getLateFeeType() : LateFeeType.PER_DAY;
            BigDecimal rate = schedule.getLateFeeAmount();

            LocalDate accrualEndDate;
            if (principalPending.compareTo(BigDecimal.ZERO) > 0) {
                // Consume timely in-clearance Cheque/DD sequentially across overdue semesters
                BigDecimal totalTimelyUpToDue = paymentInstrumentRepository != null
                    ? paymentInstrumentRepository.sumTimelyAmountByStudentIdAndStatusIn(
                        studentId, PaymentInstrumentStatus.ACTIVE_IN_CLEARANCE, effectiveDueDate)
                    : BigDecimal.ZERO;
                if (totalTimelyUpToDue == null) {
                    totalTimelyUpToDue = BigDecimal.ZERO;
                }
                BigDecimal availableTimely = totalTimelyUpToDue.subtract(timelyConsumed).max(BigDecimal.ZERO);
                BigDecimal timelyForThis = availableTimely.min(principalPending);
                timelyConsumed = timelyConsumed.add(timelyForThis);

                BigDecimal effectivePending = principalPending.subtract(timelyForThis).max(BigDecimal.ZERO);
                if (effectivePending.compareTo(BigDecimal.ZERO) <= 0) {
                    // Covered by timely in-clearance cheque/DD — freeze accrual
                    continue;
                }
                if (!today.isAfter(effectiveDueDate)) {
                    if (existing != null) {
                        penaltyRepository.delete(existing);
                    }
                    continue;
                }
                accrualEndDate = today;
            } else {
                // Principal paid in full: freeze deterministically at last installment payment date
                LocalDate lastPaymentDate = installmentRepository.findMaxPaymentDateBySemesterFeeId(sf.getId());
                if (lastPaymentDate == null || !lastPaymentDate.isAfter(effectiveDueDate)) {
                    if (existing != null) {
                        penaltyRepository.delete(existing);
                    }
                    continue;
                }
                accrualEndDate = lastPaymentDate;
            }

            long overdueDays = ChronoUnit.DAYS.between(effectiveDueDate, accrualEndDate);
            if (overdueDays <= 0) {
                if (existing != null) {
                    penaltyRepository.delete(existing);
                }
                continue;
            }

            BigDecimal totalPenalty = lateFeeType == LateFeeType.FLAT
                ? rate
                : rate.multiply(BigDecimal.valueOf(overdueDays));

            if (existing == null) {
                Penalty penalty = new Penalty(sf, student, rate, sf.getDueDate(), totalPenalty);
                penalty.setLateFeeType(lateFeeType);
                penalty.setGraceDays(graceDays);
                penalty.setEffectiveDueDate(effectiveDueDate);
                penalty.setPenaltyEndDate(accrualEndDate);
                penaltyRepository.save(penalty);
            } else {
                existing.setDailyRate(rate);
                existing.setLateFeeType(lateFeeType);
                existing.setGraceDays(graceDays);
                existing.setPenaltyStartDate(sf.getDueDate());
                existing.setEffectiveDueDate(effectiveDueDate);
                existing.setPenaltyEndDate(accrualEndDate);
                existing.setTotalPenalty(totalPenalty);
                penaltyRepository.save(existing);
            }
        }

        return getPenalties(studentId);
    }

    /**
     * Collects a single unpaid late-fee penalty via an immediate payment mode
     * ({@code CASH}, {@code UPI}, {@code CARD}, {@code BANK_TRANSFER}).
     *
     * <p>Completely isolated from principal fee collection ({@code FeeInstallment}):
     * issues a standard sequential {@code RCP-YYYY-NNNNN} receipt with {@code feeCategory = "LATE_FEE"}
     * in {@code payment_receipts} so Cash Drawer / EOD Settlement and Finance Receipts reconcile 1:1.
     */
    @Transactional
    public CollectPenaltyResponse collectPenalty(Long penaltyId, CollectPenaltyRequest request) {
        if (request == null || request.paymentMode() == null || request.paymentDate() == null) {
            throw new IllegalStateException("Payment date and payment mode are required.");
        }
        if (!ALLOWED_PENALTY_MODES.contains(request.paymentMode())) {
            throw new IllegalStateException(
                "Late-fee penalties can only be collected via Cash, UPI, Card, or Bank Transfer.");
        }
        String trimmedRef = request.transactionReference() != null ? request.transactionReference().trim() : "";
        if ((request.paymentMode() == PaymentMode.UPI || request.paymentMode() == PaymentMode.BANK_TRANSFER)
                && trimmedRef.isEmpty()) {
            throw new IllegalStateException(
                "Transaction reference is required for " + request.paymentMode().name() + " payments.");
        }

        Long activeOverrideId = cashSettlementService != null
            ? cashSettlementService.assertEligibleToCollectAndGetOverrideId() : null;

        Penalty penalty = penaltyRepository.findByIdForUpdate(penaltyId)
            .or(() -> penaltyRepository.findById(penaltyId))
            .orElseThrow(() -> new ResourceNotFoundException("Penalty not found with id: " + penaltyId));

        if (Boolean.TRUE.equals(penalty.getIsPaid())) {
            throw new IllegalStateException("This late-fee penalty has already been paid.");
        }
        if (Boolean.TRUE.equals(penalty.getIsWaived())) {
            throw new IllegalStateException("Cannot collect a late-fee penalty that has already been waived.");
        }
        if (penalty.getTotalPenalty() == null || penalty.getTotalPenalty().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Penalty amount must be greater than zero to collect.");
        }

        Student student = penalty.getStudent();
        SemesterFee sf = penalty.getSemesterFee();
        BigDecimal amountToCollect = penalty.getTotalPenalty();
        String collectedBy = currentUserResolver != null ? currentUserResolver.resolveFullName() : "System";
        Long collectedByUserId = currentUserResolver != null ? currentUserResolver.resolveCurrentUserId() : null;
        String trimmedRemarks = request.remarks() != null && !request.remarks().isBlank()
            ? request.remarks().trim() : null;

        String receiptNumber = unifiedReceiptService != null
            ? unifiedReceiptService.generateReceiptNumber(request.paymentDate().getYear())
            : "RCP-" + request.paymentDate().getYear() + "-PEN" + penalty.getId();

        String programName = student.getCourse() != null ? student.getCourse().getName()
            : student.getProgram() != null ? student.getProgram().getName() : null;
        String installmentsCovered = "Late Fee Penalty — " + sf.getSemesterLabel();

        if (unifiedReceiptService != null) {
            unifiedReceiptService.saveStudentReceipt(
                receiptNumber,
                student.getId(), student.getFullName(), student.getRollNumber(), student.getAdmissionNumber(),
                programName, amountToCollect,
                request.paymentDate(), request.paymentMode().name(),
                trimmedRef.isEmpty() ? null : trimmedRef, trimmedRemarks,
                installmentsCovered, collectedBy, "LATE_FEE",
                collectedByUserId, activeOverrideId,
                null, null, null, null
            );
        }

        Instant paidAt = Instant.now();
        penalty.setIsPaid(true);
        penalty.setPaidAmount(amountToCollect);
        penalty.setPaidAt(paidAt);
        penalty.setPaymentDate(request.paymentDate());
        penalty.setPaymentMode(request.paymentMode().name());
        penalty.setTransactionReference(trimmedRef.isEmpty() ? null : trimmedRef);
        penalty.setReceiptNumber(receiptNumber);
        penalty.setCollectedBy(collectedBy);
        penalty.setPaymentRemarks(trimmedRemarks);
        penaltyRepository.save(penalty);

        if (auditLogService != null) {
            auditLogService.record(
                collectedBy,
                "FEE_PENALTY_COLLECTED",
                "Penalty",
                String.valueOf(penalty.getId()),
                "Collected late-fee penalty of ₹" + amountToCollect.toPlainString()
                    + " for student " + student.getRollNumber()
                    + " (" + sf.getSemesterLabel() + ") via " + request.paymentMode().name()
                    + ". Receipt: " + receiptNumber);
        }

        PenaltyResponse updated = getPenalties(student.getId());
        return new CollectPenaltyResponse(
            receiptNumber,
            penalty.getId(),
            student.getId(),
            student.getFullName(),
            student.getRollNumber(),
            sf.getSemesterLabel(),
            amountToCollect,
            request.paymentDate(),
            request.paymentMode(),
            trimmedRef.isEmpty() ? null : trimmedRef,
            trimmedRemarks,
            "LATE_FEE",
            collectedBy,
            paidAt,
            updated
        );
    }

    @Transactional
    public PenaltyResponse waivePenalty(Long penaltyId, String reason) {
        if (reason == null || reason.trim().length() < 5) {
            throw new IllegalStateException("Waiver reason is mandatory (minimum 5 characters).");
        }
        Penalty penalty = penaltyRepository.findByIdForUpdate(penaltyId)
            .or(() -> penaltyRepository.findById(penaltyId))
            .orElseThrow(() -> new ResourceNotFoundException("Penalty not found with id: " + penaltyId));
        if (Boolean.TRUE.equals(penalty.getIsPaid())) {
            throw new IllegalStateException("Cannot waive a penalty that has already been paid.");
        }
        if (Boolean.TRUE.equals(penalty.getIsWaived())) {
            throw new IllegalStateException("This penalty has already been waived.");
        }

        String actorName = currentUserResolver != null ? currentUserResolver.resolveFullName() : "System";
        penalty.setIsWaived(true);
        penalty.setWaivedAmount(penalty.getTotalPenalty());
        penalty.setWaivedBy(actorName);
        penalty.setWaivedAt(Instant.now());
        penalty.setWaiveReason(reason.trim());
        penaltyRepository.save(penalty);

        if (auditLogService != null) {
            auditLogService.record(
                actorName,
                "FEE_PENALTY_WAIVED",
                "Penalty",
                String.valueOf(penalty.getId()),
                "Waived late-fee penalty of ₹" + penalty.getTotalPenalty().toPlainString()
                    + " for student " + penalty.getStudent().getRollNumber()
                    + " (" + penalty.getSemesterFee().getSemesterLabel() + "). Reason: " + reason.trim());
        }

        return getPenalties(penalty.getStudent().getId());
    }

    public PenaltyResponse getPenalties(Long studentId) {
        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));

        List<Penalty> penalties = penaltyRepository.findByStudentId(studentId);
        LocalDate today = LocalDate.now();

        BigDecimal totalPenalty = penalties.stream()
            .filter(p -> !Boolean.TRUE.equals(p.getIsPaid()) && !Boolean.TRUE.equals(p.getIsWaived()))
            .map(Penalty::getTotalPenalty)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<PenaltyResponse.PenaltyDetail> details = penalties.stream()
            .map(p -> {
                LocalDate effectiveDue = p.getEffectiveDueDate();
                long overdueDays = 0;
                if (p.getPenaltyEndDate() != null && effectiveDue != null) {
                    overdueDays = Math.max(0, ChronoUnit.DAYS.between(effectiveDue, p.getPenaltyEndDate()));
                }
                boolean isFrozen = !Boolean.TRUE.equals(p.getIsPaid())
                    && !Boolean.TRUE.equals(p.getIsWaived())
                    && p.getPenaltyEndDate() != null
                    && p.getPenaltyEndDate().isBefore(today);

                return new PenaltyResponse.PenaltyDetail(
                    p.getId(),
                    p.getSemesterFee().getId(),
                    p.getSemesterFee().getSemesterLabel(),
                    p.getSemesterFee().getYearNumber(),
                    p.getDailyRate(),
                    p.getPenaltyStartDate(),
                    p.getPenaltyEndDate(),
                    overdueDays,
                    p.getTotalPenalty(),
                    p.getIsPaid(),
                    p.getIsWaived(),
                    p.getWaivedBy(),
                    p.getWaivedAt(),
                    p.getWaiveReason(),
                    p.getLateFeeType(),
                    p.getGraceDays(),
                    effectiveDue,
                    p.getReceiptNumber(),
                    p.getPaymentDate(),
                    p.getPaymentMode(),
                    p.getCollectedBy(),
                    isFrozen
                );
            })
            .toList();

        return new PenaltyResponse(student.getId(), student.getFullName(), student.getRollNumber(),
            totalPenalty, details);
    }

    private int resolveJoiningStartYear(Student student, LocalDate today) {
        if (termInstanceService != null) {
            return termInstanceService.resolveJoiningStartYear(student);
        }
        return student.getCohort() != null && student.getCohort().getAdmissionAcademicYear() != null
            ? student.getCohort().getAdmissionAcademicYear().getStartYear()
            : today.getYear();
    }

    private Long resolveAdmissionAcademicYearId(Student student, int joiningStartYear) {
        if (student.getCohort() != null && student.getCohort().getAdmissionAcademicYear() != null) {
            return student.getCohort().getAdmissionAcademicYear().getId();
        }
        if (academicYearRepository != null) {
            return academicYearRepository.findByNameStartingWith(String.valueOf(joiningStartYear))
                .map(AcademicYear::getId)
                .orElse(null);
        }
        return null;
    }

    private Optional<TermBillingSchedule> resolveBillingSchedule(SemesterFee sf, int joiningStartYear, Long admissionAyId) {
        if (billingScheduleRepository == null) {
            return Optional.empty();
        }
        TermType termType = (sf.getSemesterSequence() != null && sf.getSemesterSequence() == 2)
            ? TermType.EVEN : TermType.ODD;
        int targetStartYear = joiningStartYear + (sf.getYearNumber() - 1);

        if (academicYearRepository != null) {
            Optional<TermBillingSchedule> targetSchedule = academicYearRepository
                .findByNameStartingWith(String.valueOf(targetStartYear))
                .flatMap(ay -> billingScheduleRepository.findByAcademicYearIdAndTermType(ay.getId(), termType));
            if (targetSchedule.isPresent()) {
                return targetSchedule;
            }
        }
        if (admissionAyId != null) {
            return billingScheduleRepository.findByAcademicYearIdAndTermType(admissionAyId, termType);
        }
        return Optional.empty();
    }
}
