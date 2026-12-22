package com.cms.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.config.ModuleConfig;
import com.cms.dto.certificate.CertificateClearanceItem;
import com.cms.dto.certificate.CertificateClearanceSummary;
import com.cms.model.Course;
import com.cms.model.ExamResult;
import com.cms.model.LibraryIssue;
import com.cms.model.PaymentInstrument;
import com.cms.model.Penalty;
import com.cms.model.Program;
import com.cms.model.Student;
import com.cms.model.StudentPromotionDecision;
import com.cms.model.StudentTermEnrollment;
import com.cms.model.enums.CertificateType;
import com.cms.model.enums.ExamOutcome;
import com.cms.model.enums.ExamResultStatus;
import com.cms.model.enums.IssueStatus;
import com.cms.model.enums.PaymentInstrumentStatus;
import com.cms.model.enums.PromotionOutcome;
import com.cms.model.enums.RoomAllocationStatus;
import com.cms.model.enums.StudentStatus;
import com.cms.module.ModuleRegistry;
import com.cms.repository.CourseRepository;
import com.cms.repository.EnquiryDocumentRepository;
import com.cms.repository.ExamResultRepository;
import com.cms.repository.LibraryFineRepository;
import com.cms.repository.LibraryIssueRepository;
import com.cms.repository.PaymentInstrumentRepository;
import com.cms.repository.PenaltyRepository;
import com.cms.repository.RoomAllocationRepository;
import com.cms.repository.StudentPromotionDecisionRepository;
import com.cms.repository.StudentTermEnrollmentRepository;

@Service
@Transactional(readOnly = true)
public class CertificateClearanceService {

    public static final Set<StudentStatus> TC_ELIGIBLE_STATUSES = EnumSet.of(
        StudentStatus.GRADUATED,
        StudentStatus.WITHDRAWN,
        StudentStatus.EXPELLED
    );

    public static final Set<StudentStatus> CCC_ELIGIBLE_STATUSES = EnumSet.of(
        StudentStatus.GRADUATED
    );

    private static final List<IssueStatus> BLOCKING_LIBRARY_STATUSES =
        List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE, IssueStatus.LOST);

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record ResolvedDate(LocalDate date, String source) {}

    public record BulkPreviewContext(
        Map<Long, List<StudentTermEnrollment>> enrollmentsByStudent,
        Map<Long, StudentPromotionDecision> latestGradDecisionByStudent,
        Map<Long, List<ExamResult>> examResultsByStudent
    ) {}

    public BulkPreviewContext prefetchBulkContext(List<Student> students) {
        if (students == null || students.isEmpty()) {
            return new BulkPreviewContext(Map.of(), Map.of(), Map.of());
        }
        List<Long> studentIds = students.stream().map(Student::getId).toList();

        Map<Long, List<StudentTermEnrollment>> enrollmentsMap = new HashMap<>();
        List<StudentTermEnrollment> allEnrollments = termEnrollmentRepository.findByStudentIdIn(studentIds);
        if (allEnrollments != null) {
            for (StudentTermEnrollment e : allEnrollments) {
                if (e.getStudent() != null && e.getStudent().getId() != null) {
                    enrollmentsMap.computeIfAbsent(e.getStudent().getId(), k -> new ArrayList<>()).add(e);
                }
            }
        }

        Map<Long, StudentPromotionDecision> gradMap = new HashMap<>();
        List<StudentPromotionDecision> allDecisions = promotionDecisionRepository.findByStudentIdIn(studentIds);
        if (allDecisions != null) {
            for (StudentPromotionDecision d : allDecisions) {
                if (d.getOutcome() != PromotionOutcome.GRADUATED || d.getStudent() == null || d.getStudent().getId() == null) {
                    continue;
                }
                Long sid = d.getStudent().getId();
                StudentPromotionDecision existing = gradMap.get(sid);
                java.time.Instant candAt = d.getDecidedAt() != null ? d.getDecidedAt() : java.time.Instant.EPOCH;
                java.time.Instant curAt = existing != null && existing.getDecidedAt() != null
                    ? existing.getDecidedAt() : java.time.Instant.EPOCH;
                if (existing == null || candAt.isAfter(curAt)) {
                    gradMap.put(sid, d);
                }
            }
        }

        Map<Long, List<ExamResult>> examMap = new HashMap<>();
        if (examResultRepository != null) {
            List<ExamResult> allResults = examResultRepository.findByStudentIdIn(studentIds);
            if (allResults != null) {
                for (ExamResult r : allResults) {
                    if (r.getStudent() != null && r.getStudent().getId() != null) {
                        examMap.computeIfAbsent(r.getStudent().getId(), k -> new ArrayList<>()).add(r);
                    }
                }
            }
        }

        return new BulkPreviewContext(enrollmentsMap, gradMap, examMap);
    }

    private final FeeExplorerService feeExplorerService;
    private final FeeDemandService feeDemandService;
    private final PaymentInstrumentRepository paymentInstrumentRepository;
    private final LibraryIssueRepository libraryIssueRepository;
    private final LibraryFineRepository libraryFineRepository;
    private final RoomAllocationRepository roomAllocationRepository;
    private final EnquiryDocumentRepository enquiryDocumentRepository;
    private final StudentTermEnrollmentRepository termEnrollmentRepository;
    private final StudentPromotionDecisionRepository promotionDecisionRepository;
    private final CourseRepository courseRepository;
    private final PenaltyRepository penaltyRepository;
    private final ExamResultRepository examResultRepository;

    @Autowired(required = false)
    private ModuleConfig moduleConfig;

    @Autowired
    public CertificateClearanceService(
            FeeExplorerService feeExplorerService,
            FeeDemandService feeDemandService,
            PaymentInstrumentRepository paymentInstrumentRepository,
            LibraryIssueRepository libraryIssueRepository,
            LibraryFineRepository libraryFineRepository,
            RoomAllocationRepository roomAllocationRepository,
            EnquiryDocumentRepository enquiryDocumentRepository,
            StudentTermEnrollmentRepository termEnrollmentRepository,
            StudentPromotionDecisionRepository promotionDecisionRepository,
            CourseRepository courseRepository,
            PenaltyRepository penaltyRepository,
            ExamResultRepository examResultRepository) {
        this.feeExplorerService = feeExplorerService;
        this.feeDemandService = feeDemandService;
        this.paymentInstrumentRepository = paymentInstrumentRepository;
        this.libraryIssueRepository = libraryIssueRepository;
        this.libraryFineRepository = libraryFineRepository;
        this.roomAllocationRepository = roomAllocationRepository;
        this.enquiryDocumentRepository = enquiryDocumentRepository;
        this.termEnrollmentRepository = termEnrollmentRepository;
        this.promotionDecisionRepository = promotionDecisionRepository;
        this.courseRepository = courseRepository;
        this.penaltyRepository = penaltyRepository;
        this.examResultRepository = examResultRepository;
    }

    public CertificateClearanceService(
            FeeExplorerService feeExplorerService,
            FeeDemandService feeDemandService,
            PaymentInstrumentRepository paymentInstrumentRepository,
            LibraryIssueRepository libraryIssueRepository,
            LibraryFineRepository libraryFineRepository,
            RoomAllocationRepository roomAllocationRepository,
            EnquiryDocumentRepository enquiryDocumentRepository,
            StudentTermEnrollmentRepository termEnrollmentRepository,
            StudentPromotionDecisionRepository promotionDecisionRepository,
            CourseRepository courseRepository) {
        this(
            feeExplorerService,
            feeDemandService,
            paymentInstrumentRepository,
            libraryIssueRepository,
            libraryFineRepository,
            roomAllocationRepository,
            enquiryDocumentRepository,
            termEnrollmentRepository,
            promotionDecisionRepository,
            courseRepository,
            null,
            null
        );
    }

    /**
     * Resolves a student's effective Course defensively:
     * 1. student.course (direct assignment)
     * 2. student.cohort.course (cohort-level assignment)
     * 3. Unambiguous single active course (or single course total) under student.program
     */
    public Course resolveCourse(Student student) {
        if (student == null) {
            return null;
        }
        if (student.getCourse() != null) {
            return student.getCourse();
        }
        if (student.getCohort() != null && student.getCohort().getCourse() != null) {
            return student.getCohort().getCourse();
        }
        Program program = student.getProgram();
        if (program == null || program.getId() == null) {
            return null;
        }
        List<Course> courses = courseRepository.findByProgramId(program.getId());
        if (courses == null || courses.isEmpty()) {
            return null;
        }
        List<Course> activeCourses = courses.stream()
            .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
            .toList();
        if (activeCourses.size() == 1) {
            return activeCourses.get(0);
        }
        return courses.size() == 1 ? courses.get(0) : null;
    }

    /**
     * Type-specific Academic Eligibility check:
     * - TC: GRADUATED, WITHDRAWN, or EXPELLED (graduation not mandatory).
     * - CCC: GRADUATED + zero unresolved FAIL exam results (allows LEGACY_MANUAL graduated without exam records).
     */
    public CertificateClearanceItem evaluateAcademicEligibility(Student student, CertificateType type) {
        return evaluateAcademicEligibility(student, type, null);
    }

    public CertificateClearanceItem evaluateAcademicEligibility(
            Student student, CertificateType type, BulkPreviewContext bulkCtx) {
        StudentStatus status = student.getStatus();
        if (type == CertificateType.TRANSFER_CERTIFICATE) {
            if (status == null || !TC_ELIGIBLE_STATUSES.contains(status)) {
                String msg = "Student status is " + status
                    + ". Mark student as WITHDRAWN (or GRADUATED/EXPELLED) on Student Profile before issuing TC.";
                return new CertificateClearanceItem(
                    "ACADEMIC_ELIGIBILITY",
                    "Academic Eligibility",
                    "Academics",
                    "PENDING",
                    true,
                    msg,
                    List.of(msg)
                );
            }
            String summary = status == StudentStatus.GRADUATED
                ? "Eligible for TC (Graduated)"
                : "Eligible for TC (" + status.name() + ")";
            return new CertificateClearanceItem(
                "ACADEMIC_ELIGIBILITY",
                "Academic Eligibility",
                "Academics",
                "CLEARED",
                false,
                summary,
                List.of()
            );
        }

        // Course Completion Certificate (CCC)
        if (status != StudentStatus.GRADUATED) {
            String msg = "Course Completion Certificate requires GRADUATED status (current: " + status + ").";
            return new CertificateClearanceItem(
                "ACADEMIC_ELIGIBILITY",
                "Academic Eligibility",
                "Academics",
                "PENDING",
                true,
                msg,
                List.of(msg)
            );
        }

        List<ExamResult> studentExams = bulkCtx != null
            ? bulkCtx.examResultsByStudent().getOrDefault(student.getId(), List.of())
            : null;
        List<String> arrearDetails = bulkCtx != null
            ? findUnresolvedArrearSubjects(studentExams)
            : findUnresolvedArrearSubjects(student.getId());
        if (!arrearDetails.isEmpty()) {
            return new CertificateClearanceItem(
                "ACADEMIC_ELIGIBILITY",
                "Academic Eligibility",
                "Academics",
                "PENDING",
                true,
                arrearDetails.size() + " unresolved academic arrear(s) — CCC blocked",
                arrearDetails
            );
        }

        StudentPromotionDecision gradDecision = bulkCtx != null
            ? bulkCtx.latestGradDecisionByStudent().get(student.getId())
            : findLatestGraduationDecision(student.getId());
        boolean systemVerified = gradDecision != null;
        String summary = systemVerified
            ? "Graduated — all academic & exam requirements verified"
            : "Eligible (Graduated — Legacy / Manual record)";
        return new CertificateClearanceItem(
            "ACADEMIC_ELIGIBILITY",
            "Academic Eligibility",
            "Academics",
            "CLEARED",
            false,
            summary,
            List.of()
        );
    }

    public CertificateClearanceSummary evaluateClearance(Student student) {
        return evaluateClearanceInternal(student, true);
    }

    public CertificateClearanceSummary evaluateClearance(Student student, CertificateType type) {
        CertificateClearanceSummary common = evaluateClearanceInternal(student, true);
        CertificateClearanceItem academicItem = evaluateAcademicEligibility(student, type);
        return common.withPrependedItem(academicItem);
    }

    private CertificateClearanceSummary evaluateClearanceInternal(Student student, boolean includeItemizedDetails) {
        Map<Long, CertificateClearanceSummary> batch = evaluateClearanceBatch(List.of(student));
        CertificateClearanceSummary base = batch.get(student.getId());
        if (!includeItemizedDetails || base == null) {
            return base;
        }
        return enrichWithItemizedClearance(student, base);
    }

    /**
     * Batch-optimized 6-point clearance evaluation (zero N+1 for bulk cohort preview).
     */
    public Map<Long, CertificateClearanceSummary> evaluateClearanceBatch(List<Student> students) {
        if (students == null || students.isEmpty()) {
            return Map.of();
        }
        List<Long> studentIds = students.stream().map(Student::getId).toList();

        boolean financeEnabled = isModuleEnabled(ModuleRegistry.FINANCE);
        boolean libraryEnabled = isModuleEnabled(ModuleRegistry.LIBRARY);
        boolean hostelEnabled = isModuleEnabled(ModuleRegistry.HOSTEL);

        Map<Long, FeeExplorerService.StudentFeeLedgerDues> ledgerDuesByStudent = financeEnabled
            ? feeExplorerService.calculateStudentFeeLedgerDues(students)
            : Map.of();

        Map<Long, BigDecimal> pendingInstAmountByStudent = new HashMap<>();
        Map<Long, Long> pendingInstCountByStudent = new HashMap<>();
        if (financeEnabled) {
            for (Object[] row : paymentInstrumentRepository.sumActiveGroupedByStudentIds(
                    studentIds, PaymentInstrumentStatus.ACTIVE_IN_CLEARANCE)) {
                Long sid = (Long) row[0];
                pendingInstAmountByStudent.put(sid, toBigDecimal(row[1]));
                pendingInstCountByStudent.put(sid, ((Number) row[2]).longValue());
            }
        }

        Map<Long, BigDecimal> pendingLibFineByStudent = new HashMap<>();
        Map<Long, Long> activeLibIssuesByStudent = new HashMap<>();
        boolean useBatchQueries = students.size() > 1;

        Map<Long, BigDecimal> standalonePenaltyByStudent = new HashMap<>();
        if (financeEnabled && useBatchQueries && penaltyRepository != null) {
            List<Penalty> batchPenalties = penaltyRepository.findByStudentIdInAndIsPaidFalse(studentIds);
            if (batchPenalties != null) {
                for (Penalty p : batchPenalties) {
                    if (Boolean.TRUE.equals(p.getIsWaived()) || p.getStudent() == null || p.getStudent().getId() == null) {
                        continue;
                    }
                    standalonePenaltyByStudent.merge(p.getStudent().getId(), remainingPenaltyAmount(p), BigDecimal::add);
                }
            }
        }
        if (libraryEnabled) {
            for (Object[] row : libraryFineRepository.sumPendingFineGroupedByStudentIds(studentIds)) {
                pendingLibFineByStudent.put((Long) row[0], toBigDecimal(row[1]));
            }
            if (useBatchQueries) {
                for (Object[] row : libraryIssueRepository.countGroupedByStudentIdsAndStatusIn(
                        studentIds, BLOCKING_LIBRARY_STATUSES)) {
                    activeLibIssuesByStudent.put((Long) row[0], ((Number) row[1]).longValue());
                }
            }
        }

        Set<Long> activeHostelStudentIds = Set.of();
        if (hostelEnabled && useBatchQueries) {
            List<Long> found = roomAllocationRepository.findStudentIdsWithStatus(
                studentIds, RoomAllocationStatus.ACTIVE);
            if (found != null) {
                activeHostelStudentIds = Set.copyOf(found);
            }
        }

        Map<Long, Long> unreturnedDocsByStudent = new HashMap<>();
        if (useBatchQueries) {
            for (Object[] row : enquiryDocumentRepository.countUnreturnedVerifiedDocumentsGroupedByStudentIds(studentIds)) {
                unreturnedDocsByStudent.put((Long) row[0], ((Number) row[1]).longValue());
            }
        }

        Map<Long, CertificateClearanceSummary> result = new HashMap<>();
        for (Student s : students) {
            Long sid = s.getId();
            List<String> blockers = new ArrayList<>();

            BigDecimal semFeeUnpaid = BigDecimal.ZERO;
            BigDecimal unpaidPenalty = BigDecimal.ZERO;
            BigDecimal feeDemandOut = BigDecimal.ZERO;
            BigDecimal pendingInstAmt = BigDecimal.ZERO;
            long pendingInstCount = 0;

            if (financeEnabled) {
                FeeExplorerService.StudentFeeLedgerDues ledger = ledgerDuesByStudent.getOrDefault(
                    sid, FeeExplorerService.StudentFeeLedgerDues.ZERO);
                semFeeUnpaid = nonNull(ledger.unpaidPrincipal());
                unpaidPenalty = nonNull(ledger.unpaidPenalty());
                if (penaltyRepository != null) {
                    BigDecimal standalonePenalty = useBatchQueries
                        ? standalonePenaltyByStudent.getOrDefault(sid, BigDecimal.ZERO)
                        : sumUnpaidPenalties(sid);
                    if (standalonePenalty.compareTo(unpaidPenalty) > 0) {
                        unpaidPenalty = standalonePenalty;
                    }
                }
                feeDemandOut = nonNull(feeDemandService.getOutstandingDuesForStudent(sid));
                pendingInstAmt = pendingInstAmountByStudent.getOrDefault(sid, BigDecimal.ZERO);
                pendingInstCount = pendingInstCountByStudent.getOrDefault(sid, 0L);

                if (semFeeUnpaid.compareTo(BigDecimal.ZERO) > 0) {
                    blockers.add("Unpaid Semester/Installment Fee: Rs. " + semFeeUnpaid.toPlainString());
                }
                if (unpaidPenalty.compareTo(BigDecimal.ZERO) > 0) {
                    blockers.add("Unpaid Penalty / Late Fee: Rs. " + unpaidPenalty.toPlainString());
                }
                if (feeDemandOut.compareTo(BigDecimal.ZERO) > 0 && semFeeUnpaid.compareTo(BigDecimal.ZERO) == 0) {
                    blockers.add("Outstanding Fee Demand: Rs. " + feeDemandOut.toPlainString());
                } else if (feeDemandOut.compareTo(semFeeUnpaid) > 0) {
                    blockers.add("Outstanding Fee Demand: Rs. " + feeDemandOut.toPlainString());
                }
                if (pendingInstCount > 0 || pendingInstAmt.compareTo(BigDecimal.ZERO) > 0) {
                    blockers.add(pendingInstCount + " uncleared Cheque/DD (Rs. " + pendingInstAmt.toPlainString() + ") pending bank realization");
                }
            }

            long activeLibIssues = 0;
            BigDecimal pendingLibFine = BigDecimal.ZERO;
            if (libraryEnabled) {
                activeLibIssues = useBatchQueries
                    ? activeLibIssuesByStudent.getOrDefault(sid, 0L)
                    : libraryIssueRepository.countByStudentIdAndStatusIn(sid, BLOCKING_LIBRARY_STATUSES);
                pendingLibFine = pendingLibFineByStudent.getOrDefault(sid, BigDecimal.ZERO);
                if (activeLibIssues > 0) {
                    blockers.add(activeLibIssues + " unreturned/overdue/lost library book(s)");
                }
                if (pendingLibFine.compareTo(BigDecimal.ZERO) > 0) {
                    blockers.add("Pending Library Fine: Rs. " + pendingLibFine.toPlainString());
                }
            }

            boolean activeHostel = false;
            if (hostelEnabled) {
                activeHostel = useBatchQueries
                    ? activeHostelStudentIds.contains(sid)
                    : roomAllocationRepository.existsByStudentIdAndStatus(sid, RoomAllocationStatus.ACTIVE);
                if (activeHostel) {
                    blockers.add("Active hostel room allocation (room not vacated)");
                }
            }

            long unreturnedDocs = useBatchQueries
                ? unreturnedDocsByStudent.getOrDefault(sid, 0L)
                : enquiryDocumentRepository.countUnreturnedVerifiedDocumentsByStudentId(sid);

            result.put(sid, new CertificateClearanceSummary(
                blockers.isEmpty(),
                semFeeUnpaid,
                unpaidPenalty,
                feeDemandOut,
                pendingInstAmt,
                pendingInstCount,
                activeLibIssues,
                pendingLibFine,
                activeHostel,
                unreturnedDocs,
                blockers,
                List.of()
            ));
        }
        return result;
    }

    private CertificateClearanceSummary enrichWithItemizedClearance(Student student, CertificateClearanceSummary base) {
        Long sid = student.getId();
        boolean financeEnabled = isModuleEnabled(ModuleRegistry.FINANCE);
        boolean libraryEnabled = isModuleEnabled(ModuleRegistry.LIBRARY);
        boolean hostelEnabled = isModuleEnabled(ModuleRegistry.HOSTEL);

        List<CertificateClearanceItem> items = new ArrayList<>();

        // 1. College Fees
        if (!financeEnabled) {
            items.add(new CertificateClearanceItem(
                "COLLEGE_FEES", "College Fees", "Accounts", "NOT_APPLICABLE", false,
                "Finance module disabled", List.of()));
        } else {
            List<String> feeDetails = new ArrayList<>();
            if (base.semesterFeeUnpaid().compareTo(BigDecimal.ZERO) > 0) {
                feeDetails.add("Semester / Tuition / Installment Fees: Rs. " + base.semesterFeeUnpaid().toPlainString());
            }
            if (base.feeDemandOutstanding().compareTo(BigDecimal.ZERO) > 0
                    && (base.semesterFeeUnpaid().compareTo(BigDecimal.ZERO) == 0
                        || base.feeDemandOutstanding().compareTo(base.semesterFeeUnpaid()) > 0)) {
                feeDetails.add("Term Fee Demands Outstanding: Rs. " + base.feeDemandOutstanding().toPlainString());
            }
            BigDecimal maxFee = base.semesterFeeUnpaid().max(base.feeDemandOutstanding());
            boolean feePending = !feeDetails.isEmpty();
            items.add(new CertificateClearanceItem(
                "COLLEGE_FEES",
                "College Fees",
                "Accounts",
                feePending ? "PENDING" : "CLEARED",
                feePending,
                feePending ? "Rs. " + maxFee.toPlainString() + " outstanding" : "No pending college fees",
                feeDetails
            ));
        }

        // 2. Penalties / Fines
        if (!financeEnabled) {
            items.add(new CertificateClearanceItem(
                "PENALTIES", "Penalties / Fines", "Accounts", "NOT_APPLICABLE", false,
                "Finance module disabled", List.of()));
        } else {
            List<String> penaltyDetails = new ArrayList<>();
            if (penaltyRepository != null) {
                List<Penalty> unpaidPenalties = penaltyRepository.findByStudentIdAndIsPaidFalse(sid);
                if (unpaidPenalties != null) {
                    for (Penalty p : unpaidPenalties) {
                        if (Boolean.TRUE.equals(p.getIsWaived())) continue;
                        BigDecimal remaining = remainingPenaltyAmount(p);
                        if (remaining.compareTo(BigDecimal.ZERO) > 0) {
                            String dueStr = p.getEffectiveDueDate() != null
                                ? " (Due " + DATE_FMT.format(p.getEffectiveDueDate()) + ")"
                                : "";
                            penaltyDetails.add("Penalty #" + p.getId() + dueStr + ": Rs. " + remaining.toPlainString());
                        }
                    }
                }
            }
            boolean penaltyPending = base.unpaidPenalty().compareTo(BigDecimal.ZERO) > 0;
            if (penaltyPending && penaltyDetails.isEmpty()) {
                penaltyDetails.add("Late Fee Penalty: Rs. " + base.unpaidPenalty().toPlainString());
            }
            items.add(new CertificateClearanceItem(
                "PENALTIES",
                "Penalties / Fines",
                "Accounts",
                penaltyPending ? "PENDING" : "CLEARED",
                penaltyPending,
                penaltyPending ? "Rs. " + base.unpaidPenalty().toPlainString() + " unpaid" : "No pending penalties",
                penaltyDetails
            ));
        }

        // 3. Cheque / DD Settlement
        if (!financeEnabled) {
            items.add(new CertificateClearanceItem(
                "CHEQUE_DD", "Cheque / DD Settlement", "Accounts", "NOT_APPLICABLE", false,
                "Finance module disabled", List.of()));
        } else {
            List<String> instDetails = new ArrayList<>();
            List<PaymentInstrument> pendingInstruments = paymentInstrumentRepository
                .findByStudentIdAndStatusInOrderBySubmittedDateAsc(sid, PaymentInstrumentStatus.ACTIVE_IN_CLEARANCE);
            if (pendingInstruments != null) {
                for (PaymentInstrument pi : pendingInstruments) {
                    String type = pi.getInstrumentType() != null ? pi.getInstrumentType() : "Instrument";
                    String num = pi.getInstrumentNumber() != null ? "#" + pi.getInstrumentNumber() : "";
                    String bank = pi.getBankName() != null && !pi.getBankName().isBlank() ? " (" + pi.getBankName() + ")" : "";
                    String date = pi.getSubmittedDate() != null ? " · " + DATE_FMT.format(pi.getSubmittedDate()) : "";
                    String amt = pi.getAmount() != null ? " · Rs. " + pi.getAmount().toPlainString() : "";
                    String st = pi.getStatus() != null ? " · " + pi.getStatus().name().replace('_', ' ') : "";
                    instDetails.add((type + " " + num + bank + amt + date + st).trim());
                }
            }
            boolean instPending = base.pendingInstrumentCount() > 0
                || base.pendingInstrumentAmount().compareTo(BigDecimal.ZERO) > 0
                || !instDetails.isEmpty();
            long count = Math.max(base.pendingInstrumentCount(), instDetails.size());
            items.add(new CertificateClearanceItem(
                "CHEQUE_DD",
                "Cheque / DD Settlement",
                "Accounts",
                instPending ? "PENDING" : "CLEARED",
                instPending,
                instPending
                    ? count + " unsettled instrument(s) (Rs. " + base.pendingInstrumentAmount().toPlainString() + ")"
                    : "All cheque/DD payments settled",
                instDetails
            ));
        }

        // 4. Library Books
        if (!libraryEnabled) {
            items.add(new CertificateClearanceItem(
                "LIBRARY_BOOKS", "Library Books", "Library", "NOT_APPLICABLE", false,
                "Library module disabled", List.of()));
        } else {
            List<String> bookDetails = new ArrayList<>();
            List<LibraryIssue> allIssues = libraryIssueRepository.findByStudentId(sid);
            if (allIssues != null) {
                for (LibraryIssue li : allIssues) {
                    if (li.getStatus() != null && BLOCKING_LIBRARY_STATUSES.contains(li.getStatus())) {
                        String title = li.getItemTitle() != null ? li.getItemTitle() : "Library Item";
                        String acc = li.getItemAccessionNumber() != null ? " [Acc: " + li.getItemAccessionNumber() + "]" : "";
                        String issued = li.getIssuedDate() != null ? " · Issued " + DATE_FMT.format(li.getIssuedDate()) : "";
                        bookDetails.add(title + acc + issued + " · " + li.getStatus().name());
                    }
                }
            }
            boolean booksPending = base.activeLibraryIssueCount() > 0 || !bookDetails.isEmpty();
            long count = Math.max(base.activeLibraryIssueCount(), bookDetails.size());
            items.add(new CertificateClearanceItem(
                "LIBRARY_BOOKS",
                "Library Books",
                "Library",
                booksPending ? "PENDING" : "CLEARED",
                booksPending,
                booksPending ? count + " book(s) not returned" : "All library books returned",
                bookDetails
            ));
        }

        // 5. Library Fines
        if (!libraryEnabled) {
            items.add(new CertificateClearanceItem(
                "LIBRARY_FINES", "Library Fines", "Library", "NOT_APPLICABLE", false,
                "Library module disabled", List.of()));
        } else {
            boolean libFinePending = base.pendingLibraryFine().compareTo(BigDecimal.ZERO) > 0;
            items.add(new CertificateClearanceItem(
                "LIBRARY_FINES",
                "Library Fines",
                "Library",
                libFinePending ? "PENDING" : "CLEARED",
                libFinePending,
                libFinePending ? "Rs. " + base.pendingLibraryFine().toPlainString() + " unpaid" : "No pending library fines",
                libFinePending ? List.of("Outstanding Library Fine: Rs. " + base.pendingLibraryFine().toPlainString()) : List.of()
            ));
        }

        // 6. Hostel Room Vacation
        if (!hostelEnabled) {
            items.add(new CertificateClearanceItem(
                "HOSTEL", "Hostel Clearance", "Hostel", "NOT_APPLICABLE", false,
                "Hostel module disabled", List.of()));
        } else {
            items.add(new CertificateClearanceItem(
                "HOSTEL",
                "Hostel Clearance",
                "Hostel",
                base.activeHostelAllocation() ? "PENDING" : "CLEARED",
                base.activeHostelAllocation(),
                base.activeHostelAllocation() ? "Active hostel room not vacated" : "No active hostel allocation",
                base.activeHostelAllocation() ? List.of("Student currently holds an active hostel room allocation") : List.of()
            ));
        }

        // 7. Original Admission Documents (Non-blocking Reminder)
        boolean hasUnreturnedDocs = base.unreturnedOriginalDocumentCount() > 0;
        items.add(new CertificateClearanceItem(
            "ORIGINAL_DOCUMENTS",
            "Original Admission Documents",
            "Admissions Office",
            hasUnreturnedDocs ? "REMINDER" : "CLEARED",
            false,
            hasUnreturnedDocs
                ? base.unreturnedOriginalDocumentCount() + " verified original document(s) not yet marked Returned"
                : "No unreturned original documents",
            List.of()
        ));

        return new CertificateClearanceSummary(
            base.cleared(),
            base.semesterFeeUnpaid(),
            base.unpaidPenalty(),
            base.feeDemandOutstanding(),
            base.pendingInstrumentAmount(),
            base.pendingInstrumentCount(),
            base.activeLibraryIssueCount(),
            base.pendingLibraryFine(),
            base.activeHostelAllocation(),
            base.unreturnedOriginalDocumentCount(),
            base.blockers(),
            items
        );
    }

    /**
     * Resolves Course Start Date without ever mutating Student.admissionDate:
     * 1. Earliest StudentTermEnrollment for student's current course -> termInstance.startDate
     * 2. Student's cohort.admissionAcademicYear.startDate
     * 3. Fallback: Student.admissionDate
     */
    public ResolvedDate resolveCourseStartDate(Student student) {
        return resolveCourseStartDate(student, null);
    }

    public ResolvedDate resolveCourseStartDate(Student student, BulkPreviewContext bulkCtx) {
        Course resolvedCourse = resolveCourse(student);
        Long currentCourseId = resolvedCourse != null ? resolvedCourse.getId() : null;
        List<StudentTermEnrollment> enrollments = bulkCtx != null
            ? bulkCtx.enrollmentsByStudent().getOrDefault(student.getId(), List.of())
            : termEnrollmentRepository.findByStudentId(student.getId());

        StudentTermEnrollment earliest = enrollments.stream()
            .filter(e -> e.getTermInstance() != null && e.getTermInstance().getStartDate() != null)
            .filter(e -> currentCourseId == null
                || (e.getCohort() != null && e.getCohort().getCourse() != null
                    && currentCourseId.equals(e.getCohort().getCourse().getId())))
            .min(Comparator
                .comparing((StudentTermEnrollment e) -> e.getSemesterNumber() != null ? e.getSemesterNumber() : Integer.MAX_VALUE)
                .thenComparing(e -> e.getTermInstance().getStartDate()))
            .orElse(null);

        if (earliest != null) {
            String src = Integer.valueOf(1).equals(earliest.getSemesterNumber())
                ? "TERM_1_START"
                : "EARLIEST_TERM_START";
            return new ResolvedDate(earliest.getTermInstance().getStartDate(), src);
        }

        if (student.getCohort() != null
                && student.getCohort().getAdmissionAcademicYear() != null
                && student.getCohort().getAdmissionAcademicYear().getStartDate() != null) {
            return new ResolvedDate(student.getCohort().getAdmissionAcademicYear().getStartDate(), "COHORT_START");
        }

        return new ResolvedDate(student.getAdmissionDate(), "ADMISSION_DATE_FALLBACK");
    }

    /**
     * Resolves Date of Leaving in priority order:
     * 1. Student.leavingDate (shared single source of truth across TC & CCC)
     * 2. Final completed TermInstance.endDate from GRADUATED promotion decision
     * 3. GRADUATED promotion decision date
     * 4. Null (MANUAL_REQUIRED)
     */
    public ResolvedDate resolveDateOfLeaving(Student student) {
        return resolveDateOfLeaving(student, null);
    }

    public ResolvedDate resolveDateOfLeaving(Student student, BulkPreviewContext bulkCtx) {
        if (student.getLeavingDate() != null) {
            return new ResolvedDate(student.getLeavingDate(), "STUDENT_LEAVING_DATE");
        }
        StudentPromotionDecision gradDecision = bulkCtx != null
            ? bulkCtx.latestGradDecisionByStudent().get(student.getId())
            : findLatestGraduationDecision(student.getId());
        if (gradDecision != null) {
            if (gradDecision.getFromTermInstance() != null && gradDecision.getFromTermInstance().getEndDate() != null) {
                return new ResolvedDate(gradDecision.getFromTermInstance().getEndDate(), "FINAL_TERM_END");
            }
            if (gradDecision.getDecidedAt() != null) {
                LocalDate decided = gradDecision.getDecidedAt().atZone(ZoneId.systemDefault()).toLocalDate();
                return new ResolvedDate(decided, "GRADUATION_DECISION_DATE");
            }
        }
        return new ResolvedDate(null, "MANUAL_REQUIRED");
    }

    public String resolveGraduationVerification(Long studentId) {
        return findLatestGraduationDecision(studentId) != null ? "SYSTEM_VERIFIED" : "LEGACY_MANUAL";
    }

    public String resolveGraduationVerification(Long studentId, BulkPreviewContext bulkCtx) {
        if (bulkCtx != null) {
            return bulkCtx.latestGradDecisionByStudent().containsKey(studentId) ? "SYSTEM_VERIFIED" : "LEGACY_MANUAL";
        }
        return resolveGraduationVerification(studentId);
    }

    /**
     * Resolves the unique student identifier segment used in deterministic certificate numbering:
     * - University Register Number when present.
     * - Admission Number fallback ONLY for non-graduated (WITHDRAWN/EXPELLED) Transfer Certificates.
     */
    public String resolveCertificateIdentifier(Student student, CertificateType type) {
        if (student == null) return null;
        if (!isBlank(student.getUniversityRegistrationNumber())) {
            return student.getUniversityRegistrationNumber().trim();
        }
        if (type == CertificateType.TRANSFER_CERTIFICATE
                && student.getStatus() != StudentStatus.GRADUATED
                && !isBlank(student.getAdmissionNumber())) {
            return student.getAdmissionNumber().trim();
        }
        return null;
    }

    public List<String> validateProfileCompleteness(Student student, CertificateType type, Map<String, String> branding) {
        return validateProfileCompleteness(student, type, branding, null);
    }

    public List<String> validateProfileCompleteness(
            Student student, CertificateType type, Map<String, String> branding, BulkPreviewContext bulkCtx) {
        List<String> issues = new ArrayList<>();
        CertificateClearanceItem academicItem = evaluateAcademicEligibility(student, type, bulkCtx);
        if (academicItem.blocking()) {
            if (!academicItem.details().isEmpty()) {
                issues.addAll(academicItem.details());
            } else {
                issues.add(academicItem.summary());
            }
        }

        boolean allowAdmissionFallback = type == CertificateType.TRANSFER_CERTIFICATE
            && student.getStatus() != StudentStatus.GRADUATED;
        if (isBlank(student.getUniversityRegistrationNumber()) && !allowAdmissionFallback) {
            issues.add("University Register Number is missing on student profile");
        }
        if (isBlank(student.getAdmissionNumber())) {
            issues.add("Admission Number is missing on student profile");
        }
        if (student.getGender() == null) {
            issues.add("Gender is missing on student profile");
        }
        if (type == CertificateType.TRANSFER_CERTIFICATE) {
            if (student.getDateOfBirth() == null) issues.add("Date of Birth is missing on student profile");
            if (isBlank(student.getFatherName())) issues.add("Father's Name is missing on student profile");
            if (isBlank(student.getMotherName())) issues.add("Mother's Name is missing on student profile");
            if (isBlank(student.getNationality())) issues.add("Nationality is missing on student profile");
            if (isBlank(student.getReligion())) issues.add("Religion is missing on student profile");
            if (isBlank(student.getCommunityCategory())) issues.add("Community is missing on student profile");
        }
        Course course = resolveCourse(student);
        if (course == null) {
            issues.add("Student is not assigned to a Course");
        } else {
            if (isBlank(course.getCertificateCode())) {
                issues.add("Course '" + course.getName() + "' is missing Certificate Code (e.g. B.Sc.(N)) in Academics -> Courses");
            }
            if (isBlank(course.getCertificateShortName())) {
                issues.add("Course '" + course.getName() + "' is missing Certificate Short Name (e.g. B.Sc. Nursing) in Academics -> Courses");
            }
            if (type == CertificateType.COURSE_COMPLETION_CERTIFICATE && isBlank(course.getCertificateFullName())) {
                issues.add("Course '" + course.getName() + "' is missing Certificate Full Name (e.g. Bachelor of Science in Nursing) in Academics -> Courses");
            }
            int duration = resolveDurationYears(course, student.getProgram());
            if (duration <= 0) {
                issues.add("Course/Program duration in years is not configured");
            }
        }
        if (isBlank(branding.get("college.short_code"))) {
            issues.add("College Short Code (e.g. SKSCON) is missing in Settings -> Branding");
        }
        if (isBlank(branding.get("college.affiliating_university"))) {
            issues.add("Affiliating University is missing in Settings -> Branding");
        }
        return issues;
    }

    public int resolveDurationYears(Course course, Program program) {
        if (course != null && course.getCertificateDurationYears() != null && course.getCertificateDurationYears() > 0) {
            return course.getCertificateDurationYears();
        }
        if (program != null && program.getDurationYears() != null && program.getDurationYears() > 0) {
            return program.getDurationYears();
        }
        return 0;
    }

    /**
     * Collision-free deterministic certificate number using FULL registration number (or Admission No fallback for non-graduated TC):
     * {college.short_code}/{course.certificate_code}/{TC|CC}-{leavingYear}/{trimmedRegisterOrAdmissionNo}
     */
    public String buildCertificateNumber(String shortCode, String courseCode, CertificateType type,
                                         LocalDate leavingDate, String registerNo) {
        if (isBlank(shortCode) || isBlank(courseCode) || type == null || leavingDate == null || isBlank(registerNo)) {
            return null;
        }
        return shortCode.trim() + "/" + courseCode.trim() + "/"
            + type.getCodeSegment() + "-" + leavingDate.getYear() + "/"
            + registerNo.trim();
    }

    private List<String> findUnresolvedArrearSubjects(Long studentId) {
        if (examResultRepository == null || studentId == null) {
            return List.of();
        }
        return findUnresolvedArrearSubjects(examResultRepository.findByStudentId(studentId));
    }

    private List<String> findUnresolvedArrearSubjects(List<ExamResult> results) {
        if (results == null || results.isEmpty()) {
            return List.of();
        }
        Map<Long, ExamResult> latestBySubject = new HashMap<>();
        for (ExamResult r : results) {
            if (r.getStatus() != ExamResultStatus.PUBLISHED || r.getOutcome() == null) {
                continue;
            }
            if (r.getExamination() == null || r.getExamination().getSubject() == null) {
                continue;
            }
            Long subjectId = r.getExamination().getSubject().getId();
            ExamResult current = latestBySubject.get(subjectId);
            if (current == null || isLaterExamResult(r, current)) {
                latestBySubject.put(subjectId, r);
            }
        }
        List<String> arrears = new ArrayList<>();
        for (ExamResult latest : latestBySubject.values()) {
            if (latest.getOutcome() == ExamOutcome.FAIL) {
                var subj = latest.getExamination().getSubject();
                String code = subj.getCode() != null && !subj.getCode().isBlank() ? " (" + subj.getCode() + ")" : "";
                arrears.add("Arrear subject: " + subj.getName() + code);
            }
        }
        return arrears;
    }

    private boolean isLaterExamResult(ExamResult candidate, ExamResult current) {
        LocalDate cDate = candidate.getExamination().getDate();
        LocalDate curDate = current.getExamination().getDate();
        if (cDate == null || curDate == null || cDate.isEqual(curDate)) {
            Long cid = candidate.getId() != null ? candidate.getId() : 0L;
            Long curId = current.getId() != null ? current.getId() : 0L;
            return cid > curId;
        }
        return cDate.isAfter(curDate);
    }

    private BigDecimal sumUnpaidPenalties(Long studentId) {
        List<Penalty> unpaid = penaltyRepository.findByStudentIdAndIsPaidFalse(studentId);
        if (unpaid == null || unpaid.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Penalty p : unpaid) {
            if (Boolean.TRUE.equals(p.getIsWaived())) continue;
            total = total.add(remainingPenaltyAmount(p));
        }
        return total;
    }

    private BigDecimal remainingPenaltyAmount(Penalty p) {
        BigDecimal total = nonNull(p.getTotalPenalty());
        BigDecimal paid = nonNull(p.getPaidAmount());
        BigDecimal waived = nonNull(p.getWaivedAmount());
        BigDecimal rem = total.subtract(paid).subtract(waived);
        return rem.compareTo(BigDecimal.ZERO) > 0 ? rem : BigDecimal.ZERO;
    }

    private StudentPromotionDecision findLatestGraduationDecision(Long studentId) {
        return promotionDecisionRepository.findByStudentId(studentId).stream()
            .filter(d -> d.getOutcome() == PromotionOutcome.GRADUATED)
            .max(Comparator.comparing(
                d -> d.getDecidedAt() != null ? d.getDecidedAt() : java.time.Instant.EPOCH))
            .orElse(null);
    }

    private boolean isModuleEnabled(String code) {
        return moduleConfig == null || moduleConfig.isEnabled(code);
    }

    private static BigDecimal nonNull(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal toBigDecimal(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
