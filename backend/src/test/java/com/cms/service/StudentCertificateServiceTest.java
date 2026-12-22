package com.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import com.cms.config.PermSecurityBean;
import com.cms.dto.certificate.CertificateApprovalDecisionRequest;
import com.cms.dto.certificate.CertificateClearanceSummary;
import com.cms.dto.certificate.CertificateGraduatedStudentOption;
import com.cms.dto.certificate.CertificateIssueRequest;
import com.cms.dto.certificate.CertificateReissueRequest;
import com.cms.dto.certificate.CertificateResponse;
import com.cms.dto.certificate.CertificateSnapshot;
import com.cms.model.CertificateApprovalRequest;
import com.cms.model.Course;
import com.cms.model.Program;
import com.cms.model.Student;
import com.cms.model.StudentCertificate;
import com.cms.model.SystemConfiguration;
import com.cms.model.enums.CertificateApprovalRequestType;
import com.cms.model.enums.CertificateApprovalStatus;
import com.cms.model.enums.CertificateStatus;
import com.cms.model.enums.CertificateType;
import com.cms.model.enums.ConfigDataType;
import com.cms.model.enums.Gender;
import com.cms.model.enums.StudentStatus;
import com.cms.repository.CertificateApprovalRequestRepository;
import com.cms.repository.StudentCertificateRepository;
import com.cms.repository.StudentRepository;
import com.cms.repository.SystemConfigurationRepository;
import com.cms.util.CurrentUserResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

@ExtendWith(MockitoExtension.class)
class StudentCertificateServiceTest {

    @Mock private StudentCertificateRepository certificateRepository;
    @Mock private CertificateApprovalRequestRepository approvalRequestRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private SystemConfigurationRepository systemConfigurationRepository;
    @Mock private CertificateClearanceService clearanceService;
    @Mock private CertificatePdfGenerator pdfGenerator;
    @Mock private StorageService storageService;
    @Mock private AuditLogService auditLogService;
    @Mock private CurrentUserResolver currentUserResolver;
    @Mock private PermSecurityBean permSecurityBean;
    @Mock private PlatformTransactionManager transactionManager;

    private ObjectMapper objectMapper;
    private StudentCertificateService service;
    private Student student;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        service = new StudentCertificateService(
            certificateRepository, approvalRequestRepository, studentRepository,
            systemConfigurationRepository, clearanceService, pdfGenerator, storageService,
            auditLogService, currentUserResolver, permSecurityBean, objectMapper, transactionManager);

        Program program = new Program("Bachelor", "BACHELOR", 4);
        Course course = new Course("B.Sc Nursing", "BSC-NURS-GEN", null, program);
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
        student.setAdmissionNumber("2021660002");
        student.setRollNumber("959662021002");
        student.setUniversityRegistrationNumber("660021607002");
        student.setAdmissionDate(LocalDate.of(2022, 3, 21));
        student.setProgram(program);
        student.setCourse(course);
    }

    private List<SystemConfiguration> sampleBranding() {
        return List.of(
            new SystemConfiguration("college.name", "SKS COLLEGE OF NURSING", "", ConfigDataType.STRING, "BRANDING", true),
            new SystemConfiguration("college.short_code", "SKSCON", "", ConfigDataType.STRING, "BRANDING", true),
            new SystemConfiguration("college.affiliating_university", "The Tamil Nadu Dr. M.G.R. Medical University, Chennai.", "", ConfigDataType.STRING, "BRANDING", true)
        );
    }

    private CertificateClearanceSummary cleanClearance() {
        return new CertificateClearanceSummary(true, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, false, 0, List.of());
    }

    @Test
    void reprintStrictlyStreamsMinioAndNeverRegeneratesPdf() {
        StudentCertificate cert = new StudentCertificate();
        cert.setId(50L);
        cert.setStudent(student);
        cert.setCertificateType(CertificateType.TRANSFER_CERTIFICATE);
        cert.setCertificateNumber("SKSCON/B.Sc.(N)/TC-2026/660021607002");
        cert.setVersion(1);
        cert.setStatus(CertificateStatus.ISSUED);
        cert.setStorageKey("certificates/tc/2026/1/v1_abc.pdf");
        cert.setReprintCount(0);

        when(currentUserResolver.resolve()).thenReturn("registrar");
        when(certificateRepository.findWithStudentById(50L)).thenReturn(Optional.of(cert));
        when(permSecurityBean.has("CERTIFICATE_ISSUE")).thenReturn(true);
        when(permSecurityBean.has("CERTIFICATE_REPRINT")).thenReturn(true);
        when(storageService.downloadBytes("certificates/tc/2026/1/v1_abc.pdf")).thenReturn(new byte[]{1, 2, 3});

        // First official print -> reprintCount remains 0
        service.downloadPdf(50L);
        assertEquals(0, cert.getReprintCount());
        assertNotNull(cert.getFirstPrintedAt());

        // Second download -> reprintCount increments to 1
        service.downloadPdf(50L);
        assertEquals(1, cert.getReprintCount());

        // PDF generator must NEVER be called during download/reprint
        verify(pdfGenerator, never()).generatePdf(any(), any());
    }

    @Test
    void dateOverrideRequiresPermissionAndReason() {
        when(currentUserResolver.resolve()).thenReturn("clerk");
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(systemConfigurationRepository.findByCategory("BRANDING")).thenReturn(sampleBranding());
        when(clearanceService.validateProfileCompleteness(any(), any(), any())).thenReturn(List.of());
        when(certificateRepository.existsByStudentIdAndCertificateTypeAndStatus(1L, CertificateType.TRANSFER_CERTIFICATE, CertificateStatus.ISSUED))
            .thenReturn(false);
        when(clearanceService.evaluateClearance(student, CertificateType.TRANSFER_CERTIFICATE)).thenReturn(cleanClearance());
        when(clearanceService.resolveCourseStartDate(student))
            .thenReturn(new CertificateClearanceService.ResolvedDate(LocalDate.of(2022, 3, 21), "TERM_1_START"));
        when(clearanceService.resolveDateOfLeaving(student))
            .thenReturn(new CertificateClearanceService.ResolvedDate(LocalDate.of(2026, 3, 31), "FINAL_TERM_END"));
        when(permSecurityBean.has("CERTIFICATE_DATE_OVERRIDE")).thenReturn(false);

        CertificateIssueRequest req = new CertificateIssueRequest(
            1L, CertificateType.TRANSFER_CERTIFICATE,
            LocalDate.of(2022, 4, 1), // altered!
            LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 31),
            "GOOD", "COURSE COMPLETED", "REFER THE MARK STATEMENT", "University start date", null);

        assertThrows(AccessDeniedException.class, () -> service.issueCertificate(req));
    }

    @Test
    void approveClearanceOverrideBlocksWhenLiveDuesIncreasedUnlessAcknowledged() throws Exception {
        CertificateClearanceSummary oldDues = new CertificateClearanceSummary(
            false, new BigDecimal("10000"), BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, false, 0, List.of("Unpaid Fee: Rs. 10000"));
        CertificateClearanceSummary increasedDues = new CertificateClearanceSummary(
            false, new BigDecimal("15000"), BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, false, 0, List.of("Unpaid Fee: Rs. 15000"));

        CertificateIssueRequest payload = new CertificateIssueRequest(
            1L, CertificateType.TRANSFER_CERTIFICATE,
            LocalDate.of(2022, 3, 21), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 31),
            "GOOD", "COURSE COMPLETED", "REFER THE MARK STATEMENT", null, "Principal approved");

        CertificateApprovalRequest approval = new CertificateApprovalRequest();
        approval.setId(9L);
        approval.setRequestType(CertificateApprovalRequestType.CLEARANCE_OVERRIDE);
        approval.setStatus(CertificateApprovalStatus.PENDING);
        approval.setStudent(student);
        approval.setCertificateType(CertificateType.TRANSFER_CERTIFICATE);
        approval.setProposedPayloadJson(objectMapper.writeValueAsString(payload));
        approval.setClearanceSnapshotJson(objectMapper.writeValueAsString(oldDues));
        approval.setRequestReason("Principal approved");
        approval.setRequestedBy("clerk");
        approval.setRequestedAt(Instant.now());

        when(currentUserResolver.resolve()).thenReturn("collegeadmin");
        when(approvalRequestRepository.findWithDetailsById(9L)).thenReturn(Optional.of(approval));
        when(permSecurityBean.has("CERTIFICATE_CLEARANCE_OVERRIDE")).thenReturn(true);
        when(systemConfigurationRepository.findByCategory("BRANDING")).thenReturn(sampleBranding());
        when(clearanceService.evaluateClearance(student, CertificateType.TRANSFER_CERTIFICATE)).thenReturn(increasedDues);

        assertThrows(IllegalStateException.class,
            () -> service.approveRequest(9L, new CertificateApprovalDecisionRequest("OK", false)));
    }

    @Test
    void directReissueSupersedesV1WithoutDeletingOldMinioPdfAndCreatesV2() {
        StudentCertificate v1 = new StudentCertificate();
        v1.setId(100L);
        v1.setStudent(student);
        v1.setCertificateType(CertificateType.TRANSFER_CERTIFICATE);
        v1.setCertificateNumber("SKSCON/B.Sc.(N)/TC-2026/660021607002");
        v1.setVersion(1);
        v1.setStatus(CertificateStatus.ISSUED);
        v1.setCourseStartDate(LocalDate.of(2022, 3, 21));
        v1.setDateOfLeaving(LocalDate.of(2026, 3, 31));
        v1.setStorageKey("certificates/tc/2026/1/v1_old.pdf");

        when(currentUserResolver.resolve()).thenReturn("collegeadmin");
        when(permSecurityBean.has("CERTIFICATE_REISSUE_APPROVE")).thenReturn(true);
        when(certificateRepository.findWithStudentById(100L)).thenReturn(Optional.of(v1));
        when(systemConfigurationRepository.findByCategory("BRANDING")).thenReturn(sampleBranding());
        when(clearanceService.validateProfileCompleteness(any(), any(), any())).thenReturn(List.of());
        when(clearanceService.evaluateClearance(student, CertificateType.TRANSFER_CERTIFICATE)).thenReturn(cleanClearance());
        when(clearanceService.resolveCourse(student)).thenReturn(student.getCourse());
        when(certificateRepository.findMaxVersionByStudentIdAndType(1L, CertificateType.TRANSFER_CERTIFICATE)).thenReturn(1);
        when(clearanceService.buildCertificateNumber(any(), any(), any(), any(), any()))
            .thenReturn("SKSCON/B.Sc.(N)/TC-2026/660021607002");
        when(clearanceService.resolveDurationYears(any(), any())).thenReturn(4);
        when(pdfGenerator.generatePdf(any(), any())).thenReturn(new byte[]{9, 9, 9});
        when(certificateRepository.saveAndFlush(any(StudentCertificate.class))).thenAnswer(inv -> {
            StudentCertificate c = inv.getArgument(0);
            if (c.getId() == null) c.setId(101L);
            return c;
        });

        CertificateReissueRequest req = new CertificateReissueRequest(
            LocalDate.of(2022, 3, 21), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 2),
            "EXCELLENT", "COURSE COMPLETED", "REFER THE MARK STATEMENT", null, "Updated conduct after Principal review");

        CertificateResponse v2 = service.reissueCertificateDirect(100L, req);

        assertEquals(CertificateStatus.SUPERSEDED, v1.getStatus());
        assertEquals(2, v2.version());
        assertEquals(100L, v2.previousCertificateId());
        // Old MinIO PDF must NEVER be deleted
        verify(storageService, never()).delete("certificates/tc/2026/1/v1_old.pdf");
        verify(storageService).upload(anyString(), any(), anyLong(), eq("application/pdf"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchGraduatedStudentsMapsPageOptions() {
        Pageable pageable = PageRequest.of(0, 25);
        when(studentRepository.findAll(any(Specification.class), eq(pageable)))
            .thenReturn(new PageImpl<>(List.of(student), pageable, 1));
        when(clearanceService.resolveCourse(student)).thenReturn(student.getCourse());

        Page<CertificateGraduatedStudentOption> page = service.searchGraduatedStudents("660021", 2021L, 1L, 10L, pageable);

        assertEquals(1, page.getTotalElements());
        CertificateGraduatedStudentOption opt = page.getContent().get(0);
        assertEquals(student.getId(), opt.id());
        assertEquals(student.getFirstName(), opt.firstName());
        assertEquals(student.getAdmissionNumber(), opt.admissionNumber());
        assertEquals(student.getRollNumber(), opt.rollNumber());
        assertEquals(student.getUniversityRegistrationNumber(), opt.universityRegistrationNumber());
        assertEquals("Bachelor", opt.programName());
        assertEquals("B.Sc Nursing", opt.courseName());
        assertEquals("GRADUATED", opt.status());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchGraduatedStudentsIncludesRollNumberInSearchPredicate() {
        Pageable pageable = PageRequest.of(0, 15);
        when(studentRepository.findAll(any(Specification.class), eq(pageable)))
            .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        service.searchGraduatedStudents(
            "959662021002", null, null, null, CertificateType.TRANSFER_CERTIFICATE, null, false, 180, false, pageable);

        ArgumentCaptor<Specification<Student>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        verify(studentRepository).findAll(specCaptor.capture(), eq(pageable));

        Root<Student> root = mock(Root.class);
        CriteriaQuery<Long> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path statusPath = mock(Path.class);
        Path stringPath = mock(Path.class);

        when(query.getResultType()).thenReturn(Long.class);
        when(root.get("status")).thenReturn(statusPath);
        when(statusPath.in(any(java.util.Collection.class))).thenReturn(mock(Predicate.class));
        when(root.get("firstName")).thenReturn(stringPath);
        when(root.get("lastName")).thenReturn(stringPath);
        when(root.get("admissionNumber")).thenReturn(stringPath);
        when(root.get("rollNumber")).thenReturn(stringPath);
        when(root.get("universityRegistrationNumber")).thenReturn(stringPath);
        when(cb.coalesce(any(), anyString())).thenReturn(mock(Expression.class));
        when(cb.concat(any(Expression.class), anyString())).thenReturn(mock(Expression.class));
        when(cb.concat(any(Expression.class), any(Expression.class))).thenReturn(mock(Expression.class));
        when(cb.lower(any())).thenReturn(mock(Expression.class));
        when(cb.like(any(Expression.class), anyString())).thenReturn(mock(Predicate.class));
        when(cb.or(any(Predicate[].class))).thenReturn(mock(Predicate.class));
        when(cb.and(any(Predicate[].class))).thenReturn(mock(Predicate.class));

        specCaptor.getValue().toPredicate(root, query, cb);

        verify(root).get("rollNumber");
        verify(cb, times(6)).like(any(Expression.class), eq("%959662021002%"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchGraduatedStudentsClampsPageSizeTo100AndMapsLeavingDate() {
        student.setLeavingDate(LocalDate.of(2026, 5, 30));
        Pageable huge = PageRequest.of(0, 500);
        Pageable expectedClamped = PageRequest.of(0, 100);
        when(studentRepository.findAll(any(Specification.class), eq(expectedClamped)))
            .thenReturn(new PageImpl<>(List.of(student), expectedClamped, 1));
        when(clearanceService.resolveCourse(student)).thenReturn(student.getCourse());

        Page<CertificateGraduatedStudentOption> page = service.searchGraduatedStudents(
            null, null, null, null, CertificateType.TRANSFER_CERTIFICATE, null, true, 180, huge);

        assertEquals(1, page.getTotalElements());
        assertEquals(LocalDate.of(2026, 5, 30), page.getContent().get(0).leavingDate());
        verify(studentRepository).findAll(any(Specification.class), eq(expectedClamped));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchGraduatedStudentsStripsNullHandlingFromSortOrders() {
        Pageable withNullsLast = PageRequest.of(
            0, 15, Sort.by(Sort.Order.desc("leavingDate").nullsLast(), Sort.Order.desc("updatedAt")));
        Pageable expectedSanitized = PageRequest.of(
            0, 15, Sort.by(Sort.Order.desc("leavingDate"), Sort.Order.desc("updatedAt")));
        when(studentRepository.findAll(any(Specification.class), eq(expectedSanitized)))
            .thenReturn(new PageImpl<>(List.of(student), expectedSanitized, 1));
        when(clearanceService.resolveCourse(student)).thenReturn(student.getCourse());

        Page<CertificateGraduatedStudentOption> page = service.searchGraduatedStudents(
            null, null, null, null, CertificateType.TRANSFER_CERTIFICATE, null, false, 180, withNullsLast);

        assertEquals(1, page.getTotalElements());
        verify(studentRepository).findAll(any(Specification.class), eq(expectedSanitized));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchGraduatedStudentsExcludesActiveIssuedCertificatesByDefault() {
        Pageable pageable = PageRequest.of(0, 15);
        when(studentRepository.findAll(any(Specification.class), eq(pageable)))
            .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        service.searchGraduatedStudents(
            null, null, null, null, CertificateType.TRANSFER_CERTIFICATE, null, false, 180, true, pageable);

        ArgumentCaptor<Specification<Student>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        verify(studentRepository).findAll(specCaptor.capture(), eq(pageable));

        Root<Student> root = mock(Root.class);
        CriteriaQuery<Long> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Subquery<Long> subquery = mock(Subquery.class);
        Root<StudentCertificate> certRoot = mock(Root.class);
        Path statusPath = mock(Path.class);

        when(query.getResultType()).thenReturn(Long.class);
        when(root.get("status")).thenReturn(statusPath);
        when(statusPath.in(any(java.util.Collection.class))).thenReturn(mock(Predicate.class));
        when(query.subquery(Long.class)).thenReturn(subquery);
        when(subquery.from(StudentCertificate.class)).thenReturn(certRoot);
        when(cb.literal(1L)).thenReturn(mock(Expression.class));
        when(subquery.select(any())).thenReturn(subquery);
        when(certRoot.get(anyString())).thenReturn(mock(Path.class));
        when(cb.equal(any(), any())).thenReturn(mock(Predicate.class));
        when(subquery.where(any(Predicate[].class))).thenReturn(subquery);
        when(cb.exists(subquery)).thenReturn(mock(Predicate.class));
        when(cb.not(any())).thenReturn(mock(Predicate.class));
        when(cb.and(any(Predicate[].class))).thenReturn(mock(Predicate.class));

        specCaptor.getValue().toPredicate(root, query, cb);

        verify(subquery).from(StudentCertificate.class);
        verify(cb).not(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchGraduatedStudentsDropsDisallowedSortProperties() {
        Pageable badSort = PageRequest.of(0, 15, Sort.by(Sort.Order.desc("nonExistentEvilField")));
        Pageable expectedFallback = PageRequest.of(0, 15, Sort.unsorted());
        when(studentRepository.findAll(any(Specification.class), eq(expectedFallback)))
            .thenReturn(new PageImpl<>(List.of(student), expectedFallback, 1));
        when(clearanceService.resolveCourse(student)).thenReturn(student.getCourse());

        Page<CertificateGraduatedStudentOption> page = service.searchGraduatedStudents(
            null, null, null, null, CertificateType.TRANSFER_CERTIFICATE, null, false, 180, true, badSort);

        assertEquals(1, page.getTotalElements());
        verify(studentRepository).findAll(any(Specification.class), eq(expectedFallback));
    }

    @Test
    void approveClearanceOverrideFailsFastWhenActiveCertificateAlreadyExists() {
        CertificateApprovalRequest approval = new CertificateApprovalRequest();
        approval.setId(12L);
        approval.setRequestType(CertificateApprovalRequestType.CLEARANCE_OVERRIDE);
        approval.setStatus(CertificateApprovalStatus.PENDING);
        approval.setStudent(student);
        approval.setCertificateType(CertificateType.TRANSFER_CERTIFICATE);
        approval.setRequestReason("Urgent");
        approval.setRequestedBy("clerk");
        approval.setRequestedAt(Instant.now());

        when(currentUserResolver.resolve()).thenReturn("collegeadmin");
        when(approvalRequestRepository.findWithDetailsById(12L)).thenReturn(Optional.of(approval));
        when(permSecurityBean.has("CERTIFICATE_CLEARANCE_OVERRIDE")).thenReturn(true);
        when(systemConfigurationRepository.findByCategory("BRANDING")).thenReturn(sampleBranding());
        when(certificateRepository.existsByStudentIdAndCertificateTypeAndStatus(
            1L, CertificateType.TRANSFER_CERTIFICATE, CertificateStatus.ISSUED)).thenReturn(true);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
            () -> service.approveRequest(12L, new CertificateApprovalDecisionRequest("OK", true)));
        assertTrue(ex.getMessage().contains("already been issued"));
        verify(pdfGenerator, never()).generatePdf(any(), any());
    }

    @Test
    void directIssueAutoClosesPendingClearanceOverrideRequest() {
        CertificateApprovalRequest staleReq = new CertificateApprovalRequest();
        staleReq.setId(33L);
        staleReq.setRequestType(CertificateApprovalRequestType.CLEARANCE_OVERRIDE);
        staleReq.setStatus(CertificateApprovalStatus.PENDING);
        staleReq.setStudent(student);
        staleReq.setCertificateType(CertificateType.TRANSFER_CERTIFICATE);

        when(currentUserResolver.resolve()).thenReturn("registrar");
        when(studentRepository.findById(1L)).thenReturn(Optional.of(student));
        when(systemConfigurationRepository.findByCategory("BRANDING")).thenReturn(sampleBranding());
        when(clearanceService.validateProfileCompleteness(any(), any(), any())).thenReturn(List.of());
        when(certificateRepository.existsByStudentIdAndCertificateTypeAndStatus(
            1L, CertificateType.TRANSFER_CERTIFICATE, CertificateStatus.ISSUED)).thenReturn(false);
        when(clearanceService.evaluateClearance(student, CertificateType.TRANSFER_CERTIFICATE)).thenReturn(cleanClearance());
        when(clearanceService.resolveCourseStartDate(student))
            .thenReturn(new CertificateClearanceService.ResolvedDate(LocalDate.of(2022, 3, 21), "TERM_1_START"));
        when(clearanceService.resolveDateOfLeaving(student))
            .thenReturn(new CertificateClearanceService.ResolvedDate(LocalDate.of(2026, 3, 31), "FINAL_TERM_END"));
        when(clearanceService.resolveCourse(student)).thenReturn(student.getCourse());
        when(certificateRepository.findMaxVersionByStudentIdAndType(1L, CertificateType.TRANSFER_CERTIFICATE)).thenReturn(0);
        when(clearanceService.buildCertificateNumber(any(), any(), any(), any(), any()))
            .thenReturn("SKSCON/B.Sc.(N)/TC-2026/660021607002");
        when(clearanceService.resolveDurationYears(any(), any())).thenReturn(4);
        when(pdfGenerator.generatePdf(any(), any())).thenReturn(new byte[]{1, 2, 3});
        when(certificateRepository.saveAndFlush(any(StudentCertificate.class))).thenAnswer(inv -> {
            StudentCertificate c = inv.getArgument(0);
            c.setId(200L);
            return c;
        });
        when(approvalRequestRepository.findByStudentIdAndStatus(1L, CertificateApprovalStatus.PENDING))
            .thenReturn(List.of(staleReq));

        CertificateIssueRequest req = new CertificateIssueRequest(
            1L, CertificateType.TRANSFER_CERTIFICATE,
            LocalDate.of(2022, 3, 21), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 31),
            "GOOD", "COURSE COMPLETED", "REFER THE MARK STATEMENT", null, null);

        service.issueCertificate(req);

        ArgumentCaptor<CertificateSnapshot> snapshotCaptor = ArgumentCaptor.forClass(CertificateSnapshot.class);
        verify(pdfGenerator).generatePdf(snapshotCaptor.capture(), any());
        assertEquals("959662021002", snapshotCaptor.getValue().rollNumber());
        assertEquals("2021660002", snapshotCaptor.getValue().admissionNumber());

        assertEquals(CertificateStatus.ISSUED.name(), "ISSUED");
        assertEquals(CertificateApprovalStatus.CANCELLED, staleReq.getStatus());
        verify(approvalRequestRepository).save(staleReq);
    }

    @Test
    void reissueWithModifiedDatesRequiresDateOverridePermissionAndReason() {
        StudentCertificate v1 = new StudentCertificate();
        v1.setId(100L);
        v1.setStudent(student);
        v1.setCertificateType(CertificateType.TRANSFER_CERTIFICATE);
        v1.setCertificateNumber("SKSCON/B.Sc.(N)/TC-2026/660021607002");
        v1.setVersion(1);
        v1.setStatus(CertificateStatus.ISSUED);
        v1.setCourseStartDate(LocalDate.of(2022, 3, 21));
        v1.setDateOfLeaving(LocalDate.of(2026, 3, 31));

        when(currentUserResolver.resolve()).thenReturn("collegeadmin");
        when(permSecurityBean.has("CERTIFICATE_REISSUE_APPROVE")).thenReturn(true);
        when(permSecurityBean.has("CERTIFICATE_DATE_OVERRIDE")).thenReturn(false);
        when(certificateRepository.findWithStudentById(100L)).thenReturn(Optional.of(v1));
        when(systemConfigurationRepository.findByCategory("BRANDING")).thenReturn(sampleBranding());
        when(clearanceService.validateProfileCompleteness(any(), any(), any())).thenReturn(List.of());

        CertificateReissueRequest req = new CertificateReissueRequest(
            LocalDate.of(2022, 3, 21), LocalDate.of(2026, 4, 15), LocalDate.of(2026, 4, 15),
            "GOOD", "COURSE COMPLETED", "REFER THE MARK STATEMENT", "Corrected leaving date", "Typo fix");

        assertThrows(AccessDeniedException.class, () -> service.reissueCertificateDirect(100L, req));
    }

    @Test
    void downloadBatchMergedPdfDeduplicatesCertificateIds() {
        StudentCertificate cert = new StudentCertificate();
        cert.setId(50L);
        cert.setStudent(student);
        cert.setCertificateType(CertificateType.TRANSFER_CERTIFICATE);
        cert.setCertificateNumber("SKSCON/B.Sc.(N)/TC-2026/660021607002");
        cert.setVersion(1);
        cert.setStatus(CertificateStatus.ISSUED);
        cert.setStorageKey("certificates/tc/2026/1/v1_abc.pdf");
        cert.setReprintCount(0);

        when(currentUserResolver.resolve()).thenReturn("registrar");
        when(certificateRepository.findWithStudentById(50L)).thenReturn(Optional.of(cert));
        when(permSecurityBean.has("CERTIFICATE_ISSUE")).thenReturn(true);
        when(storageService.downloadBytes("certificates/tc/2026/1/v1_abc.pdf")).thenReturn(new byte[]{1, 2, 3});
        when(pdfGenerator.mergePdfs(any())).thenReturn(new byte[]{9, 9});

        service.downloadBatchMergedPdf(List.of(50L, 50L));

        verify(storageService, times(1)).downloadBytes("certificates/tc/2026/1/v1_abc.pdf");
        assertEquals(0, cert.getReprintCount());
    }

    @Test
    void legacyCertificateSnapshotJsonWithoutRollNumberDeserializesCleanly() throws Exception {
        String legacyJson = """
            {
              "collegeName": "SKS COLLEGE OF NURSING",
              "certificateType": "TRANSFER_CERTIFICATE",
              "certificateNumber": "SKSCON/B.Sc.(N)/TC-2026/660021607002",
              "version": 1,
              "studentFullName": "ABARNA E",
              "admissionNumber": "2021660002",
              "universityRegistrationNumber": "660021607002",
              "durationYears": 4,
              "preprintedTopMarginMm": 45
            }
            """;
        CertificateSnapshot snap = objectMapper.readValue(legacyJson, CertificateSnapshot.class);
        assertEquals("2021660002", snap.admissionNumber());
        assertEquals(null, snap.rollNumber());
        assertEquals("660021607002", snap.universityRegistrationNumber());
    }
}
