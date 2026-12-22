package com.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cms.dto.certificate.CertificateClearanceItem;
import com.cms.dto.certificate.CertificateClearanceSummary;
import com.cms.model.Cohort;
import com.cms.model.Course;
import com.cms.model.ExamResult;
import com.cms.model.Examination;
import com.cms.model.LibraryBook;
import com.cms.model.LibraryIssue;
import com.cms.model.PaymentInstrument;
import com.cms.model.Penalty;
import com.cms.model.Program;
import com.cms.model.Student;
import com.cms.model.StudentTermEnrollment;
import com.cms.model.Subject;
import com.cms.model.TermInstance;
import com.cms.model.enums.CertificateType;
import com.cms.model.enums.ExamOutcome;
import com.cms.model.enums.ExamResultStatus;
import com.cms.model.enums.Gender;
import com.cms.model.enums.IssueStatus;
import com.cms.model.enums.PaymentInstrumentStatus;
import com.cms.model.enums.RoomAllocationStatus;
import com.cms.model.enums.StudentStatus;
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

@ExtendWith(MockitoExtension.class)
class CertificateClearanceServiceTest {

    @Mock private FeeExplorerService feeExplorerService;
    @Mock private FeeDemandService feeDemandService;
    @Mock private PaymentInstrumentRepository paymentInstrumentRepository;
    @Mock private LibraryIssueRepository libraryIssueRepository;
    @Mock private LibraryFineRepository libraryFineRepository;
    @Mock private RoomAllocationRepository roomAllocationRepository;
    @Mock private EnquiryDocumentRepository enquiryDocumentRepository;
    @Mock private StudentTermEnrollmentRepository termEnrollmentRepository;
    @Mock private StudentPromotionDecisionRepository promotionDecisionRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private PenaltyRepository penaltyRepository;
    @Mock private ExamResultRepository examResultRepository;

    private CertificateClearanceService service;
    private Student student;

    @BeforeEach
    void setUp() {
        service = new CertificateClearanceService(
            feeExplorerService, feeDemandService, paymentInstrumentRepository,
            libraryIssueRepository, libraryFineRepository, roomAllocationRepository,
            enquiryDocumentRepository, termEnrollmentRepository, promotionDecisionRepository,
            courseRepository, penaltyRepository, examResultRepository);

        Program program = new Program("Bachelor", "BACHELOR", 4);
        program.setId(1L);
        Course course = new Course("B.Sc Nursing – Generalist", "BSC-NURS-GEN", null, program);
        course.setId(10L);
        course.setCertificateCode("B.Sc.(N)");
        course.setCertificateShortName("B.Sc. Nursing");
        course.setCertificateFullName("Bachelor of Science in Nursing");

        student = new Student();
        student.setId(1L);
        student.setFirstName("ABARNA");
        student.setLastName("E");
        student.setStatus(StudentStatus.GRADUATED);
        student.setGender(Gender.FEMALE);
        student.setDateOfBirth(LocalDate.of(2004, 6, 4));
        student.setFatherName("ELAMURUGAN K");
        student.setMotherName("AMUTHA E");
        student.setNationality("INDIAN");
        student.setReligion("HINDU");
        student.setCommunityCategory("BC");
        student.setAdmissionNumber("959662021002");
        student.setUniversityRegistrationNumber("660021607002");
        student.setAdmissionDate(LocalDate.of(2022, 3, 21));
        student.setProgram(program);
        student.setCourse(course);
    }

    @Test
    void cleanStudentPassesAllSixClearanceChecks() {
        when(feeExplorerService.calculateStudentFeeLedgerDues(anyList()))
            .thenReturn(Map.of(1L, FeeExplorerService.StudentFeeLedgerDues.ZERO));
        when(feeDemandService.getOutstandingDuesForStudent(1L)).thenReturn(BigDecimal.ZERO);
        when(paymentInstrumentRepository.sumActiveGroupedByStudentIds(any(), any())).thenReturn(List.of());
        when(libraryIssueRepository.countByStudentIdAndStatusIn(any(), anyList())).thenReturn(0L);
        when(libraryFineRepository.sumPendingFineGroupedByStudentIds(any())).thenReturn(List.of());
        when(roomAllocationRepository.existsByStudentIdAndStatus(1L, RoomAllocationStatus.ACTIVE)).thenReturn(false);
        when(enquiryDocumentRepository.countUnreturnedVerifiedDocumentsByStudentId(1L)).thenReturn(2L);

        CertificateClearanceSummary summary = service.evaluateClearance(student);

        assertTrue(summary.cleared());
        assertTrue(summary.blockers().isEmpty());
        assertEquals(2L, summary.unreturnedOriginalDocumentCount());
    }

    @Test
    void blocksOnSemesterFeePenaltyUnclearedChequeLibraryAndHostel() {
        when(feeExplorerService.calculateStudentFeeLedgerDues(anyList()))
            .thenReturn(Map.of(1L, new FeeExplorerService.StudentFeeLedgerDues(
                new BigDecimal("12000"), new BigDecimal("500"))));
        when(feeDemandService.getOutstandingDuesForStudent(1L)).thenReturn(BigDecimal.ZERO);
        when(paymentInstrumentRepository.sumActiveGroupedByStudentIds(any(), any()))
            .thenReturn(List.<Object[]>of(new Object[]{1L, new BigDecimal("10000"), 1L}));
        when(libraryIssueRepository.countByStudentIdAndStatusIn(any(), anyList())).thenReturn(1L);
        when(libraryFineRepository.sumPendingFineGroupedByStudentIds(any()))
            .thenReturn(List.<Object[]>of(new Object[]{1L, new BigDecimal("150")}));
        when(roomAllocationRepository.existsByStudentIdAndStatus(1L, RoomAllocationStatus.ACTIVE)).thenReturn(true);
        when(enquiryDocumentRepository.countUnreturnedVerifiedDocumentsByStudentId(1L)).thenReturn(0L);

        CertificateClearanceSummary summary = service.evaluateClearance(student);

        assertFalse(summary.cleared());
        assertEquals(6, summary.blockers().size());
        assertEquals(new BigDecimal("22650"), summary.totalFinancialDue());
    }

    @Test
    void buildsCollisionFreeCertificateNumberWithFullRegistrationNumber() {
        String tcNo = service.buildCertificateNumber(
            "SKSCON", "B.Sc.(N)", CertificateType.TRANSFER_CERTIFICATE,
            LocalDate.of(2026, 3, 31), " 660021607002 ");
        String cccNo = service.buildCertificateNumber(
            "SKSCON", "B.Sc.(N)", CertificateType.COURSE_COMPLETION_CERTIFICATE,
            LocalDate.of(2026, 3, 31), "660021607002");

        assertEquals("SKSCON/B.Sc.(N)/TC-2026/660021607002", tcNo);
        assertEquals("SKSCON/B.Sc.(N)/CC-2026/660021607002", cccNo);
    }

    @Test
    void resolvesCourseStartDateFromCurrentCourseTermIgnoringOldProgramTransfer() {
        Course oldCourse = new Course();
        oldCourse.setId(99L);
        Cohort oldCohort = new Cohort();
        oldCohort.setCourse(oldCourse);
        TermInstance oldTerm = new TermInstance();
        oldTerm.setStartDate(LocalDate.of(2020, 7, 1));
        StudentTermEnrollment oldEnroll = new StudentTermEnrollment();
        oldEnroll.setCohort(oldCohort);
        oldEnroll.setTermInstance(oldTerm);
        oldEnroll.setSemesterNumber(1);

        Cohort currentCohort = new Cohort();
        currentCohort.setCourse(student.getCourse());
        TermInstance currTerm1 = new TermInstance();
        currTerm1.setStartDate(LocalDate.of(2022, 3, 21));
        StudentTermEnrollment currEnroll = new StudentTermEnrollment();
        currEnroll.setCohort(currentCohort);
        currEnroll.setTermInstance(currTerm1);
        currEnroll.setSemesterNumber(1);

        when(termEnrollmentRepository.findByStudentId(1L)).thenReturn(List.of(oldEnroll, currEnroll));

        CertificateClearanceService.ResolvedDate resolved = service.resolveCourseStartDate(student);
        assertEquals(LocalDate.of(2022, 3, 21), resolved.date());
        assertEquals("TERM_1_START", resolved.source());
    }

    @Test
    void rejectsNonGraduatedStudentInProfileCompleteness() {
        student.setStatus(StudentStatus.ACTIVE);
        Map<String, String> branding = Map.of(
            "college.short_code", "SKSCON",
            "college.affiliating_university", "The Tamil Nadu Dr. M.G.R. Medical University, Chennai."
        );

        List<String> issues = service.validateProfileCompleteness(student, CertificateType.TRANSFER_CERTIFICATE, branding);
        assertFalse(issues.isEmpty());
        assertTrue(issues.get(0).contains("GRADUATED"));
    }

    @Test
    void resolveCourseFallsBackToCohortCourseWhenStudentCourseIsNull() {
        Course cohortCourse = student.getCourse();
        Cohort cohort = new Cohort();
        cohort.setCourse(cohortCourse);
        student.setCourse(null);
        student.setCohort(cohort);

        Course resolved = service.resolveCourse(student);
        assertEquals(cohortCourse, resolved);

        Map<String, String> branding = Map.of(
            "college.short_code", "SKSCON",
            "college.affiliating_university", "The Tamil Nadu Dr. M.G.R. Medical University, Chennai."
        );
        List<String> issues = service.validateProfileCompleteness(student, CertificateType.TRANSFER_CERTIFICATE, branding);
        assertTrue(issues.isEmpty());
    }

    @Test
    void resolveCourseFallsBackToSingleActiveProgramCourseWhenCourseAndCohortAreNull() {
        Course programCourse = student.getCourse();
        programCourse.setIsActive(true);
        student.setCourse(null);
        student.setCohort(null);
        when(courseRepository.findByProgramId(1L)).thenReturn(List.of(programCourse));

        Course resolved = service.resolveCourse(student);
        assertEquals(programCourse, resolved);
    }

    @Test
    void resolveCourseReturnsNullAndReportsIssueWhenProgramHasMultipleActiveCourses() {
        Course c1 = new Course("B.Sc Nursing", "BSC-N", null, student.getProgram());
        c1.setId(10L);
        c1.setIsActive(true);
        Course c2 = new Course("P.B.B.Sc Nursing", "PBBSC-N", null, student.getProgram());
        c2.setId(11L);
        c2.setIsActive(true);
        student.setCourse(null);
        student.setCohort(null);
        when(courseRepository.findByProgramId(1L)).thenReturn(List.of(c1, c2));

        assertNull(service.resolveCourse(student));

        Map<String, String> branding = Map.of(
            "college.short_code", "SKSCON",
            "college.affiliating_university", "The Tamil Nadu Dr. M.G.R. Medical University, Chennai."
        );
        List<String> issues = service.validateProfileCompleteness(student, CertificateType.TRANSFER_CERTIFICATE, branding);
        assertTrue(issues.contains("Student is not assigned to a Course"));
    }

    @Test
    void withdrawnStudentIsEligibleForTcWithAdmissionFallbackButBlockedForCcc() {
        student.setStatus(StudentStatus.WITHDRAWN);
        student.setUniversityRegistrationNumber(null);

        Map<String, String> branding = Map.of(
            "college.short_code", "SKSCON",
            "college.affiliating_university", "The Tamil Nadu Dr. M.G.R. Medical University, Chennai."
        );

        // TC: WITHDRAWN without University Register No falls back to Admission No
        List<String> tcIssues = service.validateProfileCompleteness(student, CertificateType.TRANSFER_CERTIFICATE, branding);
        assertTrue(tcIssues.isEmpty(), "Expected no TC issues for WITHDRAWN student, got: " + tcIssues);
        assertEquals("959662021002", service.resolveCertificateIdentifier(student, CertificateType.TRANSFER_CERTIFICATE));

        // CCC: WITHDRAWN must be blocked
        List<String> cccIssues = service.validateProfileCompleteness(student, CertificateType.COURSE_COMPLETION_CERTIFICATE, branding);
        assertFalse(cccIssues.isEmpty());
        assertTrue(cccIssues.stream().anyMatch(m -> m.contains("GRADUATED")));
    }

    @Test
    void activeStudentIsBlockedForTcUntilMarkedWithdrawn() {
        student.setStatus(StudentStatus.ACTIVE);
        CertificateClearanceItem academic = service.evaluateAcademicEligibility(student, CertificateType.TRANSFER_CERTIFICATE);
        assertTrue(academic.blocking());
        assertEquals("PENDING", academic.status());
    }

    @Test
    void cccBlocksGraduatedStudentWithUnresolvedFailExamResult() {
        student.setStatus(StudentStatus.GRADUATED);
        Subject anatomy = new Subject();
        anatomy.setId(5L);
        anatomy.setName("Anatomy");
        anatomy.setCode("ANAT101");

        Examination exam = new Examination();
        exam.setId(99L);
        exam.setSubject(anatomy);
        exam.setDate(LocalDate.of(2025, 11, 10));

        ExamResult fail = new ExamResult();
        fail.setId(1L);
        fail.setExamination(exam);
        fail.setStatus(ExamResultStatus.PUBLISHED);
        fail.setOutcome(ExamOutcome.FAIL);

        when(examResultRepository.findByStudentId(1L)).thenReturn(List.of(fail));

        CertificateClearanceItem academic = service.evaluateAcademicEligibility(student, CertificateType.COURSE_COMPLETION_CERTIFICATE);
        assertTrue(academic.blocking());
        assertEquals("PENDING", academic.status());
        assertTrue(academic.details().stream().anyMatch(d -> d.contains("Anatomy")));
    }

    @Test
    void itemizedClearanceIncludesPenaltiesInstrumentsAndLibraryBooks() {
        when(feeExplorerService.calculateStudentFeeLedgerDues(anyList()))
            .thenReturn(Map.of(1L, new FeeExplorerService.StudentFeeLedgerDues(BigDecimal.ZERO, BigDecimal.ZERO)));
        when(feeDemandService.getOutstandingDuesForStudent(1L)).thenReturn(BigDecimal.ZERO);

        Penalty pen = new Penalty();
        pen.setId(77L);
        pen.setTotalPenalty(new BigDecimal("500.00"));
        pen.setPaidAmount(BigDecimal.ZERO);
        pen.setWaivedAmount(BigDecimal.ZERO);
        pen.setIsPaid(false);
        pen.setIsWaived(false);
        pen.setEffectiveDueDate(LocalDate.of(2026, 2, 1));
        when(penaltyRepository.findByStudentIdAndIsPaidFalse(1L)).thenReturn(List.of(pen));

        PaymentInstrument cheque = new PaymentInstrument();
        cheque.setInstrumentType("CHEQUE");
        cheque.setInstrumentNumber("CHQ-8891");
        cheque.setBankName("SBI");
        cheque.setAmount(new BigDecimal("12000.00"));
        cheque.setSubmittedDate(LocalDate.of(2026, 3, 1));
        cheque.setStatus(PaymentInstrumentStatus.BANK_DEPOSITED);
        when(paymentInstrumentRepository.sumActiveGroupedByStudentIds(anyList(), any()))
            .thenReturn(List.<Object[]>of(new Object[]{1L, new BigDecimal("12000.00"), 1L}));
        when(paymentInstrumentRepository.findByStudentIdAndStatusInOrderBySubmittedDateAsc(any(), any()))
            .thenReturn(List.of(cheque));

        LibraryBook book = new LibraryBook();
        book.setTitle("Fundamentals of Nursing");
        book.setAccessionNumber("ACC-402");
        LibraryIssue issue = new LibraryIssue();
        issue.setBook(book);
        issue.setIssuedDate(LocalDate.of(2026, 1, 15));
        issue.setStatus(IssueStatus.ISSUED);
        when(libraryIssueRepository.countByStudentIdAndStatusIn(any(), anyList())).thenReturn(1L);
        when(libraryIssueRepository.findByStudentId(1L)).thenReturn(List.of(issue));
        when(libraryFineRepository.sumPendingFineGroupedByStudentIds(anyList())).thenReturn(List.of());
        when(roomAllocationRepository.existsByStudentIdAndStatus(1L, RoomAllocationStatus.ACTIVE)).thenReturn(false);
        when(enquiryDocumentRepository.countUnreturnedVerifiedDocumentsByStudentId(1L)).thenReturn(0L);

        CertificateClearanceSummary summary = service.evaluateClearance(student, CertificateType.TRANSFER_CERTIFICATE);
        assertFalse(summary.cleared());
        assertEquals(new BigDecimal("500.00"), summary.unpaidPenalty());
        assertTrue(summary.items().stream().anyMatch(i ->
            i.categoryKey().equals("PENALTIES") && i.status().equals("PENDING")
            && i.details().stream().anyMatch(d -> d.contains("500.00"))));
        assertTrue(summary.items().stream().anyMatch(i ->
            i.categoryKey().equals("CHEQUE_DD") && i.status().equals("PENDING")
            && i.details().stream().anyMatch(d -> d.contains("CHQ-8891"))));
        assertTrue(summary.items().stream().anyMatch(i ->
            i.categoryKey().equals("LIBRARY_BOOKS") && i.status().equals("PENDING")
            && i.details().stream().anyMatch(d -> d.contains("Fundamentals of Nursing") && d.contains("ACC-402"))));
    }

    @Test
    void evaluateAcademicEligibilityBreaksSameDateExamTieByHigherId() {
        Subject subj = new Subject();
        subj.setId(501L);
        subj.setName("Anatomy");
        subj.setCode("ANAT-101");

        Examination exam1 = new Examination();
        exam1.setSubject(subj);
        exam1.setDate(LocalDate.of(2025, 5, 10));

        Examination exam2 = new Examination();
        exam2.setSubject(subj);
        exam2.setDate(LocalDate.of(2025, 5, 10));

        ExamResult failFirst = new ExamResult();
        failFirst.setId(10L);
        failFirst.setExamination(exam1);
        failFirst.setStatus(ExamResultStatus.PUBLISHED);
        failFirst.setOutcome(ExamOutcome.FAIL);

        ExamResult passLater = new ExamResult();
        passLater.setId(20L);
        passLater.setExamination(exam2);
        passLater.setStatus(ExamResultStatus.PUBLISHED);
        passLater.setOutcome(ExamOutcome.PASS);

        when(examResultRepository.findByStudentId(1L)).thenReturn(List.of(failFirst, passLater));
        when(promotionDecisionRepository.findByStudentId(1L)).thenReturn(List.of());

        CertificateClearanceItem item = service.evaluateAcademicEligibility(student, CertificateType.COURSE_COMPLETION_CERTIFICATE);
        assertFalse(item.blocking());
        assertEquals("CLEARED", item.status());
    }
}
