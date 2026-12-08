package com.cms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.cms.dto.FeeExplorerResponse;
import com.cms.dto.FeeExplorerSemesterWiseRow;
import com.cms.model.Enquiry;
import com.cms.model.Program;
import com.cms.model.SemesterFee;
import com.cms.model.Student;
import com.cms.model.StudentFeeAllocation;
import com.cms.model.StudentTermEnrollment;
import com.cms.model.enums.AdmissionCategory;
import com.cms.model.enums.EnrollmentStatus;
import com.cms.model.enums.FeeAllocationStatus;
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
import com.cms.repository.StudentTermEnrollmentRepository;

@ExtendWith(MockitoExtension.class)
class FeeExplorerServiceTest {

    @Mock
    private StudentRepository studentRepository;
    @Mock
    private StudentFeeAllocationRepository allocationRepository;
    @Mock
    private SemesterFeeRepository semesterFeeRepository;
    @Mock
    private FeeInstallmentRepository installmentRepository;
    @Mock
    private PenaltyRepository penaltyRepository;
    @Mock
    private EnquiryRepository enquiryRepository;
    @Mock
    private EnquiryPaymentRepository enquiryPaymentRepository;
    @Mock
    private EnquiryCreditApplicationRepository creditApplicationRepository;
    @Mock
    private AdmissionRepository admissionRepository;
    @Mock
    private PaymentCollectionService paymentCollectionService;
    @Mock
    private StudentTermEnrollmentRepository studentTermEnrollmentRepository;

    private FeeExplorerService service;

    private Student testStudent;
    private Program testProgram;

    @BeforeEach
    void setUp() {
        service = new FeeExplorerService(studentRepository, allocationRepository,
            semesterFeeRepository, installmentRepository, penaltyRepository,
            enquiryRepository, enquiryPaymentRepository, creditApplicationRepository,
            admissionRepository, paymentCollectionService, studentTermEnrollmentRepository);
        lenient().when(admissionRepository.findByStudentIdInFetchJoiningYear(any())).thenReturn(List.of());
        lenient().when(studentTermEnrollmentRepository.findByStudentIdInAndStatus(any(), any())).thenReturn(List.of());
        lenient().when(allocationRepository.findByStudentIdIn(anyCollection())).thenReturn(List.of());
        lenient().when(enquiryRepository.findByConvertedStudentIdIn(anyCollection())).thenReturn(List.of());
        lenient().when(installmentRepository.sumAmountPaidGroupedBySemesterFeeIds(anyCollection())).thenReturn(List.of());
        lenient().when(penaltyRepository.sumUnpaidPenaltyGroupedBySemesterFeeIds(anyCollection())).thenReturn(List.of());
        lenient().when(creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIds(anyCollection())).thenReturn(List.of());
        lenient().when(creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIdsAndSemesterFeeId(anyCollection())).thenReturn(List.of());
        lenient().when(enquiryPaymentRepository.paidTotalsForIds(any())).thenReturn(Map.of());
        lenient().when(paymentCollectionService.getCollectibleOutstanding(any())).thenReturn(BigDecimal.ZERO);
        lenient().when(paymentCollectionService.getCurrentInstallmentDue(any())).thenReturn(BigDecimal.ZERO);

        testProgram = new Program();
        testProgram.setId(1L);
        testProgram.setName("B.Sc CS");

        testStudent = new Student("CS2024001", "John", "Doe", "john@college.edu",
            testProgram, 1, LocalDate.of(2024, 6, 1), StudentStatus.ACTIVE);
        testStudent.setId(1L);
    }

    @Test
    void shouldResolveStudentStatusesWithActiveAndOnLeaveAsDefault() {
        assertThat(FeeExplorerService.resolveStudentStatuses(null))
            .containsExactly(StudentStatus.ACTIVE, StudentStatus.ON_LEAVE);
        assertThat(FeeExplorerService.resolveStudentStatuses(""))
            .containsExactly(StudentStatus.ACTIVE, StudentStatus.ON_LEAVE);
        assertThat(FeeExplorerService.resolveStudentStatuses("ACTIVE_AND_ON_LEAVE"))
            .containsExactly(StudentStatus.ACTIVE, StudentStatus.ON_LEAVE);
        assertThat(FeeExplorerService.resolveStudentStatuses("ALL")).isNull();
        assertThat(FeeExplorerService.resolveStudentStatuses("GRADUATED"))
            .containsExactly(StudentStatus.GRADUATED);
        assertThat(FeeExplorerService.resolveStudentStatuses("UNKNOWN_STATUS")).isEmpty();
    }

    @Test
    void shouldSearchByRollNumber() {
        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("200000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("200000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        SemesterFee sf = new SemesterFee(allocation, 1, "Year 1", new BigDecimal("200000"), LocalDate.of(2024, 7, 31));
        sf.setId(1L);

        when(studentRepository.findByRollNumber("CS2024001")).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of(sf));
        when(installmentRepository.sumAmountPaidGroupedBySemesterFeeIds(List.of(1L)))
            .thenReturn(List.<Object[]>of(new Object[] { 1L, new BigDecimal("50000") }));

        FeeExplorerResponse response = service.search("CS2024001");

        assertThat(response.students()).hasSize(1);
        assertThat(response.students().get(0).rollNumber()).isEqualTo("CS2024001");
        assertThat(response.students().get(0).totalPaid()).isEqualByComparingTo("50000");
        assertThat(response.students().get(0).studentStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void shouldSearchByProgramId() {
        when(studentRepository.findByRollNumber("1")).thenReturn(Optional.empty());
        when(studentRepository.findByProgramId(1L)).thenReturn(List.of(testStudent));

        FeeExplorerResponse response = service.search("1");

        assertThat(response.students()).hasSize(1);
        assertThat(response.students().get(0).allocationStatus()).isEqualTo("NOT_ALLOCATED");
    }

    @Test
    void shouldSearchByPartialRollNumber() {
        when(studentRepository.findByRollNumber("CS2024")).thenReturn(Optional.empty());
        when(studentRepository.findByRollNumberContainingIgnoreCase("CS2024")).thenReturn(List.of(testStudent));

        FeeExplorerResponse response = service.search("CS2024");

        assertThat(response.students()).hasSize(1);
    }

    @Test
    void shouldReturnAllStudentsWhenSearchIsNull() {
        when(studentRepository.findAll()).thenReturn(List.of(testStudent));

        FeeExplorerResponse response = service.search(null);

        assertThat(response.students()).hasSize(1);
    }

    @Test
    void shouldReturnAllStudentsWhenSearchIsBlank() {
        when(studentRepository.findAll()).thenReturn(List.of(testStudent));

        FeeExplorerResponse response = service.search("  ");

        assertThat(response.students()).hasSize(1);
    }

    @Test
    void shouldIncludePenaltyInSummary() {
        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("200000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("200000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        SemesterFee sf = new SemesterFee(allocation, 1, "Year 1", new BigDecimal("200000"), LocalDate.of(2024, 7, 31));
        sf.setId(1L);

        when(studentRepository.findByRollNumber("CS2024001")).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of(sf));
        when(penaltyRepository.sumUnpaidPenaltyGroupedBySemesterFeeIds(List.of(1L)))
            .thenReturn(List.<Object[]>of(new Object[] { 1L, new BigDecimal("3000") }));

        FeeExplorerResponse response = service.search("CS2024001");

        assertThat(response.students().get(0).totalPenalty()).isEqualByComparingTo("3000");
    }

    @Test
    void shouldIncludeUnappliedEnquiryCreditInPaidAndPending() {
        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("300000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("300000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        SemesterFee sf = new SemesterFee(allocation, 1, "Year 1", new BigDecimal("300000"), LocalDate.of(2024, 7, 31));
        sf.setId(1L);

        Enquiry enquiry = new Enquiry();
        enquiry.setId(8L);
        enquiry.setConvertedStudentId(1L);

        when(studentRepository.findByRollNumber("CS2024001")).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of(sf));
        when(enquiryRepository.findByConvertedStudentIdIn(List.of(1L))).thenReturn(List.of(enquiry));
        when(enquiryPaymentRepository.paidTotalsForIds(List.of(8L)))
            .thenReturn(Map.of(8L, new BigDecimal("50000")));

        FeeExplorerResponse response = service.search("CS2024001");

        FeeExplorerResponse.StudentFeeSummary summary = response.students().get(0);
        assertThat(summary.totalPaid()).isEqualByComparingTo("50000");
        assertThat(summary.totalPending()).isEqualByComparingTo("250000");
        assertThat(summary.totalPaid().add(summary.totalPending())).isEqualByComparingTo(allocation.getNetFee());
    }

    @Test
    void shouldIncludeAlreadyAppliedEnquiryCreditInPaidWithoutDoubleCounting() {
        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("110000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("110000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        SemesterFee sf1 = new SemesterFee(allocation, 1, "Year 1 - Sem 1", new BigDecimal("55000"), LocalDate.of(2024, 7, 31), 1);
        sf1.setId(1L);
        SemesterFee sf2 = new SemesterFee(allocation, 1, "Year 1 - Sem 2", new BigDecimal("55000"), LocalDate.of(2025, 1, 31), 2);
        sf2.setId(2L);

        Enquiry enquiry = new Enquiry();
        enquiry.setId(8L);
        enquiry.setConvertedStudentId(1L);

        when(studentRepository.findByRollNumber("CS2024001")).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of(sf1, sf2));
        when(installmentRepository.sumAmountPaidGroupedBySemesterFeeIds(List.of(1L, 2L)))
            .thenReturn(List.of(
                new Object[] { 1L, new BigDecimal("50000") },
                new Object[] { 2L, new BigDecimal("45000") }
            ));
        when(enquiryRepository.findByConvertedStudentIdIn(List.of(1L))).thenReturn(List.of(enquiry));
        when(enquiryPaymentRepository.paidTotalsForIds(List.of(8L)))
            .thenReturn(Map.of(8L, new BigDecimal("5000")));
        when(creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIds(List.of(8L)))
            .thenReturn(List.<Object[]>of(new Object[] { 8L, new BigDecimal("5000") }));
        when(creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIdsAndSemesterFeeId(List.of(8L)))
            .thenReturn(List.<Object[]>of(new Object[] { 8L, 1L, new BigDecimal("5000") }));

        FeeExplorerResponse response = service.search("CS2024001");

        FeeExplorerResponse.StudentFeeSummary summary = response.students().get(0);
        assertThat(summary.totalPaid()).isEqualByComparingTo("100000");
        assertThat(summary.totalPending()).isEqualByComparingTo("10000");
        assertThat(summary.totalPaid().add(summary.totalPending())).isEqualByComparingTo(allocation.getNetFee());
    }

    @Test
    void shouldReturnEmptyForNoResults() {
        when(studentRepository.findByRollNumber("NONEXISTENT")).thenReturn(Optional.empty());
        when(studentRepository.findByRollNumberContainingIgnoreCase("NONEXISTENT")).thenReturn(List.of());

        FeeExplorerResponse response = service.search("NONEXISTENT");

        assertThat(response.students()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldAlwaysUseDbPaginationEvenWhenDropdownFiltersAreActiveAndSkipCollectibleCalc() {
        Pageable pageable = PageRequest.of(0, 25, Sort.by("rollNumber"));
        Page<Student> idPage = new PageImpl<>(List.of(testStudent), pageable, 1);

        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("200000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("200000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        when(studentRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(idPage);
        when(studentRepository.findByIdInWithRelations(List.of(1L))).thenReturn(List.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of());

        Page<FeeExplorerResponse.StudentFeeSummary> page = service.searchPageable(
            null, "B.Sc CS", "2024-2025", 1, "FINALIZED", "ACTIVE_AND_ON_LEAVE", pageable);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).rollNumber()).isEqualTo("CS2024001");
        assertThat(page.getContent().get(0).studentStatus()).isEqualTo("ACTIVE");
        // Never falls back to unbounded findAll(spec, Sort) or findAll()
        verify(studentRepository, never()).findAll(any(Specification.class), any(Sort.class));
        verify(studentRepository, never()).findAll();
        // Skips collectibleOutstanding / currentInstallmentDue on paginated Fee Explorer
        verify(paymentCollectionService, never()).getCollectibleOutstanding(any());
        verify(paymentCollectionService, never()).getCurrentInstallmentDue(any());
    }

    @Test
    void shouldComputeFilterOptionsViaDistinctSqlQueriesWithoutFullTableScan() {
        List<StudentStatus> defaultStatuses = FeeExplorerService.DEFAULT_STUDENT_STATUSES;
        when(studentRepository.findDistinctEffectiveProgramNamesByStatusIn(defaultStatuses))
            .thenReturn(List.of("B.Sc IT", "B.Sc CS"));
        when(studentRepository.findDistinctYearsOfStudyByStatusIn(defaultStatuses))
            .thenReturn(List.of(3, 1));
        when(admissionRepository.findDistinctJoiningAcademicYearsByStudentStatusIn(defaultStatuses))
            .thenReturn(List.of("2024-2025"));
        when(studentRepository.findDistinctCohortAcademicYearsByStatusIn(defaultStatuses))
            .thenReturn(List.of("2023-2024"));

        FeeExplorerService.FilterOptions options = service.getFilterOptions();

        assertThat(options.programs()).containsExactly("B.Sc CS", "B.Sc IT");
        assertThat(options.academicYears()).containsExactly("2023-2024", "2024-2025");
        assertThat(options.yearsOfStudy()).containsExactly(1, 3);
        verify(studentRepository, never()).findAll();
        verify(admissionRepository, never()).findByStudentIdInFetchJoiningYear(any());
    }

    @Test
    void shouldComputeFilterOptionsAcrossAllStatusesWhenRequested() {
        when(studentRepository.findDistinctEffectiveProgramNames()).thenReturn(List.of("B.Sc CS"));
        when(studentRepository.findDistinctYearsOfStudy()).thenReturn(List.of(1, 4));
        when(admissionRepository.findDistinctJoiningAcademicYears()).thenReturn(List.of("2021-2022"));
        when(studentRepository.findDistinctCohortAcademicYears()).thenReturn(List.of());

        FeeExplorerService.FilterOptions options = service.getFilterOptions("ALL");

        assertThat(options.programs()).containsExactly("B.Sc CS");
        assertThat(options.academicYears()).containsExactly("2021-2022");
        assertThat(options.yearsOfStudy()).containsExactly(1, 4);
    }

    // ── Sem-wise export: one row per student, semesters pivoted into columns ───────────────────

    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnOneRowPerStudentWithSemestersPivoted() {
        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("300000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("300000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        SemesterFee sf1 = new SemesterFee(allocation, 1, "Sem 1", new BigDecimal("150000"), LocalDate.of(2024, 7, 31), 1);
        sf1.setId(1L);
        SemesterFee sf2 = new SemesterFee(allocation, 1, "Sem 2", new BigDecimal("150000"), LocalDate.of(2025, 1, 31), 2);
        sf2.setId(2L);

        when(studentRepository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(testStudent));
        when(studentRepository.findByIdInWithRelations(List.of(1L))).thenReturn(List.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of(sf1, sf2));
        when(installmentRepository.sumAmountPaidGroupedBySemesterFeeIds(List.of(1L, 2L)))
            .thenReturn(List.of(
                new Object[] { 1L, new BigDecimal("150000") },
                new Object[] { 2L, new BigDecimal("50000") }
            ));

        List<FeeExplorerSemesterWiseRow> rows =
            service.searchAllSemesterWise(null, null, null, null, null, Sort.by("rollNumber"));

        assertThat(rows).hasSize(1);
        FeeExplorerSemesterWiseRow row = rows.get(0);
        assertThat(row.rollNumber()).isEqualTo("CS2024001");
        assertThat(row.semesters()).hasSize(2);
        assertThat(row.semesters().get(0).semesterLabel()).isEqualTo("Sem 1");
        assertThat(row.semesters().get(0).fee()).isEqualByComparingTo("150000");
        assertThat(row.semesters().get(0).paid()).isEqualByComparingTo("150000");
        assertThat(row.semesters().get(0).pending()).isEqualByComparingTo("0");
        assertThat(row.semesters().get(1).semesterLabel()).isEqualTo("Sem 2");
        assertThat(row.semesters().get(1).fee()).isEqualByComparingTo("150000");
        assertThat(row.semesters().get(1).paid()).isEqualByComparingTo("50000");
        assertThat(row.semesters().get(1).pending()).isEqualByComparingTo("100000");
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipNotAllocatedStudentsInSemesterWiseExport() {
        when(studentRepository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(testStudent));
        when(studentRepository.findByIdInWithRelations(List.of(1L))).thenReturn(List.of(testStudent));

        List<FeeExplorerSemesterWiseRow> rows =
            service.searchAllSemesterWise(null, null, null, null, null, Sort.by("rollNumber"));

        assertThat(rows).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCarryEnquiryCreditAcrossSemestersInSemesterWiseRows() {
        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("110000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("110000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        SemesterFee sf1 = new SemesterFee(allocation, 1, "Sem 1", new BigDecimal("55000"), LocalDate.of(2024, 7, 31), 1);
        sf1.setId(1L);
        SemesterFee sf2 = new SemesterFee(allocation, 1, "Sem 2", new BigDecimal("55000"), LocalDate.of(2025, 1, 31), 2);
        sf2.setId(2L);

        Enquiry enquiry = new Enquiry();
        enquiry.setId(8L);
        enquiry.setConvertedStudentId(1L);

        when(studentRepository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(testStudent));
        when(studentRepository.findByIdInWithRelations(List.of(1L))).thenReturn(List.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of(sf1, sf2));
        when(installmentRepository.sumAmountPaidGroupedBySemesterFeeIds(List.of(1L, 2L)))
            .thenReturn(List.of(
                new Object[] { 1L, new BigDecimal("50000") },
                new Object[] { 2L, new BigDecimal("45000") }
            ));
        when(enquiryRepository.findByConvertedStudentIdIn(List.of(1L))).thenReturn(List.of(enquiry));
        when(enquiryPaymentRepository.paidTotalsForIds(List.of(8L)))
            .thenReturn(Map.of(8L, new BigDecimal("5000")));
        when(creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIds(List.of(8L)))
            .thenReturn(List.<Object[]>of(new Object[] { 8L, new BigDecimal("5000") }));
        when(creditApplicationRepository.sumAmountAppliedGroupedByEnquiryIdsAndSemesterFeeId(List.of(8L)))
            .thenReturn(List.<Object[]>of(new Object[] { 8L, 1L, new BigDecimal("5000") }));

        List<FeeExplorerSemesterWiseRow> rows =
            service.searchAllSemesterWise(null, null, null, null, null, Sort.by("rollNumber"));

        assertThat(rows).hasSize(1);
        List<FeeExplorerSemesterWiseRow.SemesterAmount> semesters = rows.get(0).semesters();
        assertThat(semesters).hasSize(2);
        assertThat(semesters.get(0).paid()).isEqualByComparingTo("55000");
        assertThat(semesters.get(0).pending()).isEqualByComparingTo("0");
        assertThat(semesters.get(1).paid()).isEqualByComparingTo("45000");
        assertThat(semesters.get(1).pending()).isEqualByComparingTo("10000");
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldPadShorterProgramWithFewerSemesterEntriesForPivoting() {
        StudentFeeAllocation allocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("150000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("150000"),
            FeeAllocationStatus.FINALIZED
        );
        allocation.setId(1L);

        SemesterFee sf1 = new SemesterFee(allocation, 1, "Sem 1", new BigDecimal("150000"), LocalDate.of(2024, 7, 31), 1);
        sf1.setId(1L);

        when(studentRepository.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(testStudent));
        when(studentRepository.findByIdInWithRelations(List.of(1L))).thenReturn(List.of(testStudent));
        when(allocationRepository.findByStudentIdIn(List.of(1L))).thenReturn(List.of(allocation));
        when(semesterFeeRepository.findByAllocationIdInOrderByYearNumberAscSemesterSequenceAsc(List.of(1L)))
            .thenReturn(List.of(sf1));

        List<FeeExplorerSemesterWiseRow> rows =
            service.searchAllSemesterWise(null, null, null, null, null, Sort.by("rollNumber"));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).semesters()).hasSize(1);
    }

    @Test
    void shouldIncludeAdmissionCategoryAndHighestEnrolledTermNumber() {
        testStudent.setAdmissionCategory(AdmissionCategory.COUNSELLING);

        StudentTermEnrollment older = new StudentTermEnrollment();
        older.setStudent(testStudent);
        older.setSemesterNumber(4);
        older.setStatus(EnrollmentStatus.ENROLLED);

        StudentTermEnrollment current = new StudentTermEnrollment();
        current.setStudent(testStudent);
        current.setSemesterNumber(5);
        current.setStatus(EnrollmentStatus.ENROLLED);

        when(studentRepository.findByRollNumber("CS2024001")).thenReturn(Optional.of(testStudent));
        when(studentTermEnrollmentRepository.findByStudentIdInAndStatus(List.of(1L), EnrollmentStatus.ENROLLED))
            .thenReturn(List.of(older, current));

        FeeExplorerResponse response = service.search("CS2024001");

        assertThat(response.students()).hasSize(1);
        FeeExplorerResponse.StudentFeeSummary summary = response.students().get(0);
        assertThat(summary.admissionCategory()).isEqualTo("COUNSELLING");
        assertThat(summary.currentTermNumber()).isEqualTo(5);
    }
}
