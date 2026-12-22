package com.cms.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.dto.FeeExplorerResponse;
import com.cms.dto.FeeExplorerSemesterWiseRow;
import com.cms.model.Admission;
import com.cms.model.Enquiry;
import com.cms.model.SemesterFee;
import com.cms.model.Student;
import com.cms.model.StudentFeeAllocation;
import com.cms.model.StudentTermEnrollment;
import com.cms.model.enums.EnrollmentStatus;
import com.cms.model.enums.StudentStatus;
import com.cms.repository.AdmissionRepository;
import com.cms.repository.EnquiryCreditApplicationRepository;
import com.cms.repository.EnquiryPaymentRepository;
import com.cms.repository.EnquiryRepository;
import com.cms.repository.FeeInstallmentRepository;
import com.cms.repository.PenaltyRepository;
import com.cms.repository.SemesterFeeRepository;
import com.cms.repository.StudentFeeAllocationRepository;
import com.cms.repository.StudentRepository;
import com.cms.repository.StudentSpecification;
import com.cms.repository.StudentTermEnrollmentRepository;
import com.cms.util.FeeCascadeUtil;

@Service
@Transactional(readOnly = true)
public class FeeExplorerService {

    public static final String DEFAULT_STUDENT_STATUS_FILTER = "ACTIVE_AND_ON_LEAVE";
    public static final List<StudentStatus> DEFAULT_STUDENT_STATUSES =
        List.of(StudentStatus.ACTIVE, StudentStatus.ON_LEAVE);

    private final StudentRepository studentRepository;
    private final StudentFeeAllocationRepository allocationRepository;
    private final SemesterFeeRepository semesterFeeRepository;
    private final FeeInstallmentRepository installmentRepository;
    private final PenaltyRepository penaltyRepository;
    private final EnquiryRepository enquiryRepository;
    private final EnquiryPaymentRepository enquiryPaymentRepository;
    private final EnquiryCreditApplicationRepository creditApplicationRepository;
    private final AdmissionRepository admissionRepository;
    private final PaymentCollectionService paymentCollectionService;
    private final StudentTermEnrollmentRepository studentTermEnrollmentRepository;

    @Autowired(required = false)
    private com.cms.repository.PaymentInstrumentRepository paymentInstrumentRepository;

    @Autowired
    public FeeExplorerService(StudentRepository studentRepository,
                               StudentFeeAllocationRepository allocationRepository,
                               SemesterFeeRepository semesterFeeRepository,
                               FeeInstallmentRepository installmentRepository,
                               PenaltyRepository penaltyRepository,
                               EnquiryRepository enquiryRepository,
                               EnquiryPaymentRepository enquiryPaymentRepository,
                               EnquiryCreditApplicationRepository creditApplicationRepository,
                               AdmissionRepository admissionRepository,
                               PaymentCollectionService paymentCollectionService,
                               StudentTermEnrollmentRepository studentTermEnrollmentRepository) {
        this.studentRepository = studentRepository;
        this.allocationRepository = allocationRepository;
        this.semesterFeeRepository = semesterFeeRepository;
        this.installmentRepository = installmentRepository;
        this.penaltyRepository = penaltyRepository;
        this.enquiryRepository = enquiryRepository;
        this.enquiryPaymentRepository = enquiryPaymentRepository;
        this.creditApplicationRepository = creditApplicationRepository;
        this.admissionRepository = admissionRepository;
        this.paymentCollectionService = paymentCollectionService;
        this.studentTermEnrollmentRepository = studentTermEnrollmentRepository;
    }

    public FeeExplorerService(StudentRepository studentRepository,
                               StudentFeeAllocationRepository allocationRepository,
                               SemesterFeeRepository semesterFeeRepository,
                               FeeInstallmentRepository installmentRepository,
                               PenaltyRepository penaltyRepository,
                               EnquiryRepository enquiryRepository,
                               EnquiryPaymentRepository enquiryPaymentRepository,
                               EnquiryCreditApplicationRepository creditApplicationRepository,
                               AdmissionRepository admissionRepository,
                               PaymentCollectionService paymentCollectionService) {
        this(studentRepository, allocationRepository, semesterFeeRepository, installmentRepository,
            penaltyRepository, enquiryRepository, enquiryPaymentRepository, creditApplicationRepository,
            admissionRepository, paymentCollectionService, null);
    }

    /**
     * Resolves the {@code studentStatus} query parameter to a list of {@link StudentStatus} values:
     * <ul>
     *   <li>{@code null} / blank / {@code ACTIVE_AND_ON_LEAVE} → {@link #DEFAULT_STUDENT_STATUSES}</li>
     *   <li>{@code ALL} → {@code null} (no status filter)</li>
     *   <li>A valid {@link StudentStatus} name → singleton list</li>
     *   <li>Any unknown value → empty list (matches nothing)</li>
     * </ul>
     */
    static List<StudentStatus> resolveStudentStatuses(String studentStatus) {
        if (studentStatus == null || studentStatus.isBlank()
                || DEFAULT_STUDENT_STATUS_FILTER.equalsIgnoreCase(studentStatus.trim())) {
            return DEFAULT_STUDENT_STATUSES;
        }
        String trimmed = studentStatus.trim();
        if ("ALL".equalsIgnoreCase(trimmed)) {
            return null;
        }
        try {
            return List.of(StudentStatus.valueOf(trimmed.toUpperCase()));
        } catch (IllegalArgumentException e) {
            return List.of();
        }
    }

    private record SpecAndSort(Specification<Student> spec, Sort effectiveSort) {}

    private SpecAndSort buildExplorerSpecAndSort(
            String search, String program, String academicYear, Integer yearOfStudy,
            String allocationStatus, String studentStatus, Sort sort) {
        Specification<Student> spec = Specification.where(null);

        List<StudentStatus> statuses = resolveStudentStatuses(studentStatus);
        if (statuses != null) {
            spec = spec.and(StudentSpecification.byStatuses(statuses));
        }
        if (search != null && search.length() >= 2) {
            spec = spec.and(StudentSpecification.bySearch(search));
        }
        if (program != null && !program.isBlank() && !"ALL".equalsIgnoreCase(program)) {
            spec = spec.and(StudentSpecification.byEffectiveProgramName(program));
        }
        if (academicYear != null && !academicYear.isBlank() && !"ALL".equalsIgnoreCase(academicYear)) {
            spec = spec.and(StudentSpecification.byEffectiveAcademicYearName(academicYear));
        }
        if (yearOfStudy != null) {
            spec = spec.and(StudentSpecification.byYearOfStudy(yearOfStudy));
        }
        if (allocationStatus != null && !allocationStatus.isBlank() && !"ALL".equalsIgnoreCase(allocationStatus)) {
            spec = spec.and(StudentSpecification.byAllocationStatus(allocationStatus));
        }

        // Program column displays COALESCE(course.name, program.name), so sorting by program.name
        // must order by the same COALESCE expression rather than raw program.name.
        Sort effectiveSort = sort != null ? sort : Sort.unsorted();
        Sort.Order programOrder = effectiveSort.getOrderFor("program.name");
        if (programOrder != null) {
            spec = spec.and(StudentSpecification.orderByEffectiveProgramName(programOrder.getDirection()));
            List<Sort.Order> remaining = effectiveSort.stream()
                .filter(o -> !"program.name".equals(o.getProperty()))
                .toList();
            effectiveSort = remaining.isEmpty() ? Sort.unsorted() : Sort.by(remaining);
        }

        return new SpecAndSort(spec, effectiveSort);
    }

    /**
     * Paginated Fee Explorer query. All filters (search, studentStatus, program, academicYear,
     * yearOfStudy, allocationStatus) are pushed down to SQL via JPA {@link Specification} so
     * pagination always happens at the database level, and per-page fee summaries are batch-loaded
     * in O(1) queries.
     */
    public Page<FeeExplorerResponse.StudentFeeSummary> searchPageable(
            String search, String program, String academicYear, Integer yearOfStudy,
            String allocationStatus, String studentStatus, Pageable pageable) {
        SpecAndSort sas = buildExplorerSpecAndSort(
            search, program, academicYear, yearOfStudy, allocationStatus, studentStatus, pageable.getSort());

        Pageable idPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sas.effectiveSort());
        Page<Student> idPage = studentRepository.findAll(sas.spec(), idPageable);
        if (idPage.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, idPage.getTotalElements());
        }

        List<Long> ids = idPage.getContent().stream().map(Student::getId).toList();
        List<Student> pageStudents = fetchStudentsPreservingOrder(ids, idPage.getContent());

        // Paginated Fee Explorer does not display collectibleOutstanding / currentInstallmentDue
        // (only Collect Payment's ?legacy=true path uses them), so skip those extra calculations.
        List<FeeExplorerResponse.StudentFeeSummary> content = buildSummaries(pageStudents, false);
        return new PageImpl<>(content, pageable, idPage.getTotalElements());
    }

    public Page<FeeExplorerResponse.StudentFeeSummary> searchPageable(
            String search, String program, String academicYear, Integer yearOfStudy,
            String allocationStatus, Pageable pageable) {
        return searchPageable(search, program, academicYear, yearOfStudy, allocationStatus, null, pageable);
    }

    public Page<FeeExplorerResponse.StudentFeeSummary> searchPageable(String search, Pageable pageable) {
        return searchPageable(search, null, null, null, null, null, pageable);
    }

    /**
     * Distinct filter-dropdown values queried directly via {@code SELECT DISTINCT} in SQL
     * (no full-table entity hydration), scoped to the active {@code studentStatus} filter.
     */
    public FilterOptions getFilterOptions(String studentStatus) {
        List<StudentStatus> statuses = resolveStudentStatuses(studentStatus);
        if (statuses != null && statuses.isEmpty()) {
            return new FilterOptions(List.of(), List.of(), List.of());
        }

        Set<String> programs = new TreeSet<>(
            statuses == null
                ? studentRepository.findDistinctEffectiveProgramNames()
                : studentRepository.findDistinctEffectiveProgramNamesByStatusIn(statuses));

        Set<Integer> years = new TreeSet<>(
            statuses == null
                ? studentRepository.findDistinctYearsOfStudy()
                : studentRepository.findDistinctYearsOfStudyByStatusIn(statuses));

        Set<String> academicYears = new TreeSet<>();
        academicYears.addAll(
            statuses == null
                ? admissionRepository.findDistinctJoiningAcademicYears()
                : admissionRepository.findDistinctJoiningAcademicYearsByStudentStatusIn(statuses));
        academicYears.addAll(
            statuses == null
                ? studentRepository.findDistinctCohortAcademicYears()
                : studentRepository.findDistinctCohortAcademicYearsByStatusIn(statuses));

        return new FilterOptions(
            new ArrayList<>(programs), new ArrayList<>(academicYears), new ArrayList<>(years));
    }

    public FilterOptions getFilterOptions() {
        return getFilterOptions(null);
    }

    public record FilterOptions(List<String> programs, List<String> academicYears, List<Integer> yearsOfStudy) {}

    /**
     * Unbounded version for export: applies all filters in SQL via {@link Specification} and
     * batch-loads fee summaries for the matching students.
     */
    public List<FeeExplorerResponse.StudentFeeSummary> searchAll(
            String search, String program, String academicYear, Integer yearOfStudy,
            String allocationStatus, String studentStatus, Sort sort) {
        SpecAndSort sas = buildExplorerSpecAndSort(
            search, program, academicYear, yearOfStudy, allocationStatus, studentStatus, sort);

        List<Student> matched = studentRepository.findAll(sas.spec(), sas.effectiveSort());
        if (matched.isEmpty()) return List.of();

        List<Long> ids = matched.stream().map(Student::getId).toList();
        List<Student> students = fetchStudentsPreservingOrder(ids, matched);
        return buildSummaries(students, false);
    }

    public List<FeeExplorerResponse.StudentFeeSummary> searchAll(
            String search, String program, String academicYear, Integer yearOfStudy,
            String allocationStatus, Sort sort) {
        return searchAll(search, program, academicYear, yearOfStudy, allocationStatus, null, sort);
    }

    /**
     * Semester-wise breakdown for the Fee Explorer "Sem-wise" export: one row per student, with
     * each semester's Fee/Paid/Pending pivoted into its own column block.
     */
    public List<FeeExplorerSemesterWiseRow> searchAllSemesterWise(
            String search, String program, String academicYear, Integer yearOfStudy,
            String allocationStatus, String studentStatus, Sort sort) {
        SpecAndSort sas = buildExplorerSpecAndSort(
            search, program, academicYear, yearOfStudy, allocationStatus, studentStatus, sort);

        List<Student> matched = studentRepository.findAll(sas.spec(), sas.effectiveSort());
        if (matched.isEmpty()) return List.of();

        List<Long> ids = matched.stream().map(Student::getId).toList();
        List<Student> students = fetchStudentsPreservingOrder(ids, matched);
        BatchFeeData batch = loadBatchFeeData(students);

        List<FeeExplorerSemesterWiseRow> rows = new ArrayList<>();
        for (Student student : students) {
            StudentFeeAllocation allocation = batch.allocationByStudentId.get(student.getId());
            if (allocation == null) continue;

            List<SemesterFee> semesterFees = batch.semesterFeesByAllocationId
                .getOrDefault(allocation.getId(), List.of());
            SemesterAmountsResult amounts = computeSemesterAmounts(student, semesterFees, batch);

            String programName = effectiveProgramName(student);
            String academicYearName = effectiveAcademicYearName(student, batch.admissionByStudentId.get(student.getId()));

            List<FeeExplorerSemesterWiseRow.SemesterAmount> semesterAmounts = amounts.perSemester().stream()
                .map(sa -> new FeeExplorerSemesterWiseRow.SemesterAmount(
                    sa.semesterFee().getSemesterLabel(), sa.semesterFee().getAmount(), sa.paid(), sa.pending()))
                .toList();

            rows.add(new FeeExplorerSemesterWiseRow(
                student.getId(), student.getRollNumber(), student.getFullName(), programName,
                academicYearName, semesterAmounts
            ));
        }
        return rows;
    }

    public List<FeeExplorerSemesterWiseRow> searchAllSemesterWise(
            String search, String program, String academicYear, Integer yearOfStudy,
            String allocationStatus, Sort sort) {
        return searchAllSemesterWise(search, program, academicYear, yearOfStudy, allocationStatus, null, sort);
    }

    /**
     * Legacy unpaged search used by Collect Payment ({@code ?legacy=true}). Intentionally spans
     * all student statuses so staff can still collect pending arrears from graduated/withdrawn
     * students, and populates {@code collectibleOutstanding} / {@code currentInstallmentDue}.
     */
    public FeeExplorerResponse search(String query) {
        List<Student> students = findStudents(query);
        List<FeeExplorerResponse.StudentFeeSummary> summaries = buildSummaries(students, true);
        return new FeeExplorerResponse(summaries);
    }

    private List<Student> fetchStudentsPreservingOrder(List<Long> ids, List<Student> fallback) {
        List<Student> fetched = studentRepository.findByIdInWithRelations(ids);
        if (fetched == null || fetched.isEmpty()) {
            return fallback;
        }
        Map<Long, Student> byId = fetched.stream()
            .collect(Collectors.toMap(Student::getId, s -> s, (a, b) -> a));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    private List<FeeExplorerResponse.StudentFeeSummary> buildSummaries(
            List<Student> students, boolean includeCollectible) {
        if (students == null || students.isEmpty()) {
            return List.of();
        }
        BatchFeeData batch = loadBatchFeeData(students);
        List<FeeExplorerResponse.StudentFeeSummary> summaries = new ArrayList<>(students.size());
        for (Student student : students) {
            summaries.add(buildSummary(student, batch, includeCollectible));
        }
        return summaries;
    }

    private record EnquirySemKey(Long enquiryId, Long semesterFeeId) {}

    private static final class BatchFeeData {
        final Map<Long, Admission> admissionByStudentId;
        final Map<Long, Integer> currentTermByStudentId;
        final Map<Long, StudentFeeAllocation> allocationByStudentId;
        final Map<Long, List<SemesterFee>> semesterFeesByAllocationId;
        final Map<Long, BigDecimal> installmentPaidBySemesterFeeId;
        final Map<Long, BigDecimal> unpaidPenaltyBySemesterFeeId;
        final Map<Long, Enquiry> enquiryByStudentId;
        final Map<Long, BigDecimal> enquiryPaidByEnquiryId;
        final Map<Long, BigDecimal> creditAppliedByEnquiryId;
        final Map<EnquirySemKey, BigDecimal> creditAppliedByEnquiryAndSem;

        BatchFeeData(
                Map<Long, Admission> admissionByStudentId,
                Map<Long, Integer> currentTermByStudentId,
                Map<Long, StudentFeeAllocation> allocationByStudentId,
                Map<Long, List<SemesterFee>> semesterFeesByAllocationId,
                Map<Long, BigDecimal> installmentPaidBySemesterFeeId,
                Map<Long, BigDecimal> unpaidPenaltyBySemesterFeeId,
                Map<Long, Enquiry> enquiryByStudentId,
                Map<Long, BigDecimal> enquiryPaidByEnquiryId,
                Map<Long, BigDecimal> creditAppliedByEnquiryId,
                Map<EnquirySemKey, BigDecimal> creditAppliedByEnquiryAndSem) {
            this.admissionByStudentId = admissionByStudentId;
            this.currentTermByStudentId = currentTermByStudentId;
            this.allocationByStudentId = allocationByStudentId;
            this.semesterFeesByAllocationId = semesterFeesByAllocationId;
            this.installmentPaidBySemesterFeeId = installmentPaidBySemesterFeeId;
            this.unpaidPenaltyBySemesterFeeId = unpaidPenaltyBySemesterFeeId;
            this.enquiryByStudentId = enquiryByStudentId;
            this.enquiryPaidByEnquiryId = enquiryPaidByEnquiryId;
            this.creditAppliedByEnquiryId = creditAppliedByEnquiryId;
            this.creditAppliedByEnquiryAndSem = creditAppliedByEnquiryAndSem;
        }
    }

    private BatchFeeData loadBatchFeeData(List<Student> students) {
        List<Long> studentIds = students.stream().map(Student::getId).toList();

        Map<Long, Admission> admByStudent = admissionRepository
            .findByStudentIdInFetchJoiningYear(studentIds)
            .stream().collect(Collectors.toMap(a -> a.getStudent().getId(), a -> a, (a, b) -> a));

        Map<Long, Integer> currentTermByStudent = resolveCurrentTerms(studentIds);

        List<StudentFeeAllocation> allocations = allocationRepository.findByStudentIdIn(studentIds);
        Map<Long, StudentFeeAllocation> allocationByStudent = allocations.stream()
            .collect(Collectors.toMap(a -> a.getStudent().getId(), a -> a, (a, b) -> a));

        Map<Long, List<SemesterFee>> semFeesByAlloc = new HashMap<>();
        List<Long> semesterFeeIds = new ArrayList<>();
        if (!allocations.isEmpty()) {
            List<Long> allocIds = allocations.stream().map(StudentFeeAllocation::getId).toList();
            List<SemesterFee> allSemFees = semesterFeeRepository
                .findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(allocIds);
            for (SemesterFee sf : allSemFees) {
                semFeesByAlloc.computeIfAbsent(sf.getAllocation().getId(), k -> new ArrayList<>()).add(sf);
                semesterFeeIds.add(sf.getId());
            }
        }

        Map<Long, BigDecimal> installmentPaidBySem = new HashMap<>();
        Map<Long, BigDecimal> unpaidPenaltyBySem = new HashMap<>();
        if (!semesterFeeIds.isEmpty()) {
            for (Object[] row : installmentRepository.sumAmountPaidGroupedBySemesterFeeIds(semesterFeeIds)) {
                installmentPaidBySem.put((Long) row[0], toBigDecimal(row[1]));
            }
            for (Object[] row : penaltyRepository.sumUnpaidPenaltyGroupedBySemesterFeeIds(semesterFeeIds)) {
                unpaidPenaltyBySem.put((Long) row[0], toBigDecimal(row[1]));
            }
        }

        List<Enquiry> enquiries = enquiryRepository.findByConvertedStudentIdIn(studentIds);
        Map<Long, Enquiry> enquiryByStudent = enquiries.stream()
            .filter(e -> e.getConvertedStudentId() != null)
            .collect(Collectors.toMap(Enquiry::getConvertedStudentId, e -> e, (a, b) -> a));

        Map<Long, BigDecimal> enquiryPaidByEnquiry = new HashMap<>();
        Map<Long, BigDecimal> creditAppliedByEnquiry = new HashMap<>();
        Map<EnquirySemKey, BigDecimal> creditAppliedByEnquiryAndSem = new HashMap<>();
        if (!enquiries.isEmpty()) {
            List<Long> enquiryIds = enquiries.stream().map(Enquiry::getId).toList();
            enquiryPaidByEnquiry.putAll(enquiryPaymentRepository.paidTotalsForIds(enquiryIds));
            for (Object[] row : creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIds(enquiryIds)) {
                creditAppliedByEnquiry.put((Long) row[0], toBigDecimal(row[1]));
            }
            for (Object[] row : creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIdsAndSemesterFeeId(enquiryIds)) {
                creditAppliedByEnquiryAndSem.put(
                    new EnquirySemKey((Long) row[0], (Long) row[1]), toBigDecimal(row[2]));
            }
        }

        return new BatchFeeData(
            admByStudent, currentTermByStudent, allocationByStudent, semFeesByAlloc,
            installmentPaidBySem, unpaidPenaltyBySem, enquiryByStudent,
            enquiryPaidByEnquiry, creditAppliedByEnquiry, creditAppliedByEnquiryAndSem);
    }

    private static BigDecimal toBigDecimal(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return new BigDecimal(val.toString());
    }

    private Map<Long, Integer> resolveCurrentTerms(Collection<Long> studentIds) {
        if (studentIds == null || studentIds.isEmpty() || studentTermEnrollmentRepository == null) {
            return Map.of();
        }
        return studentTermEnrollmentRepository
            .findByStudentIdInAndStatus(studentIds, EnrollmentStatus.ENROLLED)
            .stream()
            .filter(e -> e.getStudent() != null && e.getSemesterNumber() != null)
            .collect(Collectors.toMap(
                e -> e.getStudent().getId(),
                StudentTermEnrollment::getSemesterNumber,
                Math::max
            ));
    }

    private static String effectiveProgramName(Student student) {
        return student.getCourse() != null ? student.getCourse().getName()
            : student.getProgram() != null ? student.getProgram().getName() : null;
    }

    private static String effectiveAcademicYearName(Student student, Admission adm) {
        return adm != null && adm.getJoiningAcademicYear() != null
            ? adm.getJoiningAcademicYear().getName()
            : (student.getCohort() != null && student.getCohort().getAdmissionAcademicYear() != null
                ? student.getCohort().getAdmissionAcademicYear().getName() : null);
    }

    private FeeExplorerResponse.StudentFeeSummary buildSummary(
            Student student, BatchFeeData batch, boolean includeCollectible) {
        String programName = effectiveProgramName(student);
        Integer yearOfStudy = student.getYearOfStudy();
        String academicYearName = effectiveAcademicYearName(student, batch.admissionByStudentId.get(student.getId()));
        String admissionCategory = student.getAdmissionCategory() != null
            ? student.getAdmissionCategory().name() : null;
        Integer currentTermNumber = batch.currentTermByStudentId.get(student.getId());
        String studentStatus = student.getStatus() != null ? student.getStatus().name() : null;

        StudentFeeAllocation allocation = batch.allocationByStudentId.get(student.getId());
        if (allocation != null) {
            List<SemesterFee> semesterFees = batch.semesterFeesByAllocationId
                .getOrDefault(allocation.getId(), List.of());

            SemesterAmountsResult amounts = computeSemesterAmounts(student, semesterFees, batch);
            BigDecimal totalPaid = amounts.totalPaid();
            BigDecimal totalPenalty = amounts.totalPenalty();
            BigDecimal totalPending = allocation.getNetFee().subtract(totalPaid).max(BigDecimal.ZERO);

            BigDecimal collectibleOutstanding = includeCollectible
                ? paymentCollectionService.getCollectibleOutstanding(student) : BigDecimal.ZERO;
            BigDecimal currentInstallmentDue = includeCollectible
                ? paymentCollectionService.getCurrentInstallmentDue(student) : BigDecimal.ZERO;

            BigDecimal pendingClearance = paymentInstrumentRepository != null
                ? paymentInstrumentRepository.sumAmountByStudentIdAndStatusIn(
                    student.getId(), com.cms.model.enums.PaymentInstrumentStatus.ACTIVE_IN_CLEARANCE)
                : BigDecimal.ZERO;

            return new FeeExplorerResponse.StudentFeeSummary(
                student.getId(), student.getFullName(), student.getRollNumber(),
                programName,
                student.getProgram() != null ? student.getProgram().getDurationYears() : null,
                allocation.getNetFee(), totalPaid, totalPending, totalPenalty,
                allocation.getStatus().name(), yearOfStudy, academicYearName,
                collectibleOutstanding, currentInstallmentDue,
                admissionCategory, currentTermNumber, studentStatus,
                pendingClearance != null ? pendingClearance : BigDecimal.ZERO
            );
        }
        return new FeeExplorerResponse.StudentFeeSummary(
            student.getId(), student.getFullName(), student.getRollNumber(),
            programName,
            student.getProgram() != null ? student.getProgram().getDurationYears() : null,
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            "NOT_ALLOCATED", yearOfStudy, academicYearName, BigDecimal.ZERO, BigDecimal.ZERO,
            admissionCategory, currentTermNumber, studentStatus
        );
    }

    /** One semester's computed paid/pending/penalty, alongside the {@link SemesterFee} it came from. */
    private record SemesterFeeAmounts(SemesterFee semesterFee, BigDecimal paid, BigDecimal pending, BigDecimal penalty) {}

    private record SemesterAmountsResult(List<SemesterFeeAmounts> perSemester, BigDecimal totalPaid, BigDecimal totalPenalty) {}

    /**
     * Walks a student's semester fees in order, carrying forward any unapplied enquiry
     * pre-admission credit across semesters using the pre-fetched {@link BatchFeeData} maps.
     */
    private SemesterAmountsResult computeSemesterAmounts(
            Student student, List<SemesterFee> semesterFees, BatchFeeData batch) {
        Enquiry sourceEnquiry = batch.enquiryByStudentId.get(student.getId());
        BigDecimal totalEnquiryCredit = sourceEnquiry != null
            ? batch.enquiryPaidByEnquiryId.getOrDefault(sourceEnquiry.getId(), BigDecimal.ZERO)
            : BigDecimal.ZERO;
        BigDecimal alreadyAppliedCredit = sourceEnquiry != null
            ? batch.creditAppliedByEnquiryId.getOrDefault(sourceEnquiry.getId(), BigDecimal.ZERO)
            : BigDecimal.ZERO;
        BigDecimal remainingEnquiryCredit = totalEnquiryCredit.subtract(alreadyAppliedCredit).max(BigDecimal.ZERO);

        Map<Long, BigDecimal> cascadedPaid = FeeCascadeUtil.cascadePaid(
            semesterFees,
            sfId -> batch.installmentPaidBySemesterFeeId.getOrDefault(sfId, BigDecimal.ZERO));

        List<SemesterFeeAmounts> perSemester = new ArrayList<>();
        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal totalPenalty = BigDecimal.ZERO;

        for (SemesterFee sf : semesterFees) {
            BigDecimal installmentPaid = cascadedPaid.getOrDefault(sf.getId(), BigDecimal.ZERO);
            BigDecimal alreadyCredited = sourceEnquiry != null
                ? batch.creditAppliedByEnquiryAndSem.getOrDefault(
                    new EnquirySemKey(sourceEnquiry.getId(), sf.getId()), BigDecimal.ZERO)
                : BigDecimal.ZERO;
            BigDecimal capacity = sf.getAmount().subtract(installmentPaid).subtract(alreadyCredited).max(BigDecimal.ZERO);
            BigDecimal creditForThis = remainingEnquiryCredit.min(capacity);
            remainingEnquiryCredit = remainingEnquiryCredit.subtract(creditForThis);

            BigDecimal semPaid = installmentPaid.add(alreadyCredited).add(creditForThis);
            BigDecimal semPending = sf.getAmount().subtract(semPaid).max(BigDecimal.ZERO);
            BigDecimal semPenalty = batch.unpaidPenaltyBySemesterFeeId.getOrDefault(sf.getId(), BigDecimal.ZERO);

            perSemester.add(new SemesterFeeAmounts(sf, semPaid, semPending, semPenalty));
            totalPaid = totalPaid.add(semPaid);
            totalPenalty = totalPenalty.add(semPenalty);
        }
        return new SemesterAmountsResult(perSemester, totalPaid, totalPenalty);
    }

    /**
     * Exact unpaid principal & unpaid penalty from the StudentFeeAllocation / SemesterFee ledger,
     * reusing the same cascade + enquiry-credit math as Fee Explorer (batch-safe, zero N+1).
     */
    public record StudentFeeLedgerDues(BigDecimal unpaidPrincipal, BigDecimal unpaidPenalty) {
        public static final StudentFeeLedgerDues ZERO = new StudentFeeLedgerDues(BigDecimal.ZERO, BigDecimal.ZERO);
    }

    public Map<Long, StudentFeeLedgerDues> calculateStudentFeeLedgerDues(List<Student> students) {
        if (students == null || students.isEmpty()) {
            return Map.of();
        }
        BatchFeeData batch = loadBatchFeeData(students);
        Map<Long, StudentFeeLedgerDues> result = new HashMap<>();
        for (Student student : students) {
            StudentFeeAllocation allocation = batch.allocationByStudentId.get(student.getId());
            if (allocation == null) {
                result.put(student.getId(), StudentFeeLedgerDues.ZERO);
                continue;
            }
            List<SemesterFee> semFees = batch.semesterFeesByAllocationId.getOrDefault(allocation.getId(), List.of());
            SemesterAmountsResult amounts = computeSemesterAmounts(student, semFees, batch);
            BigDecimal unpaidPrincipal = amounts.perSemester.stream()
                .map(s -> s.pending)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            result.put(student.getId(), new StudentFeeLedgerDues(unpaidPrincipal, amounts.totalPenalty));
        }
        return result;
    }

    private List<Student> findStudents(String query) {
        if (query == null || query.isBlank()) {
            return studentRepository.findAll();
        }

        // Try roll number first
        var byRoll = studentRepository.findByRollNumber(query.trim());
        if (byRoll.isPresent()) {
            return List.of(byRoll.get());
        }

        // Try program ID
        try {
            Long programId = Long.parseLong(query.trim());
            List<Student> byProgram = studentRepository.findByProgramId(programId);
            if (!byProgram.isEmpty()) {
                return byProgram;
            }
        } catch (NumberFormatException ignored) {
            // Not a number, continue
        }

        // Fallback: search by roll number containing (partial match)
        return studentRepository.findByRollNumberContainingIgnoreCase(query.trim());
    }
}
