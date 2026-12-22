package com.cms.service;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.cms.config.PermSecurityBean;
import com.cms.dto.certificate.CertificateApprovalDecisionRequest;
import com.cms.dto.certificate.CertificateApprovalRequestResponse;
import com.cms.dto.certificate.CertificateBulkIssueRequest;
import com.cms.dto.certificate.CertificateBulkIssueResponse;
import com.cms.dto.certificate.CertificateBulkPreviewRow;
import com.cms.dto.certificate.CertificateClearanceSummary;
import com.cms.dto.certificate.CertificateEligibilityResponse;
import com.cms.dto.certificate.CertificateGraduatedStudentOption;
import com.cms.dto.certificate.CertificateIssueRequest;
import com.cms.dto.certificate.CertificateReissueRequest;
import com.cms.dto.certificate.CertificateResponse;
import com.cms.dto.certificate.CertificateSnapshot;
import com.cms.dto.certificate.CertificateSummaryStats;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.Admission;
import com.cms.model.CertificateApprovalRequest;
import com.cms.model.Course;
import com.cms.model.Student;
import com.cms.model.StudentCertificate;
import com.cms.model.StudentPromotionDecision;
import com.cms.model.SystemConfiguration;
import com.cms.model.enums.CertificateApprovalRequestType;
import com.cms.model.enums.CertificateApprovalStatus;
import com.cms.model.enums.CertificateStatus;
import com.cms.model.enums.CertificateType;
import com.cms.model.enums.ConductRating;
import com.cms.model.enums.PromotionOutcome;
import com.cms.model.enums.StudentStatus;
import com.cms.repository.CertificateApprovalRequestRepository;
import com.cms.repository.StudentCertificateRepository;
import com.cms.repository.StudentRepository;
import com.cms.repository.SystemConfigurationRepository;
import com.cms.util.CurrentUserResolver;
import com.cms.util.DateToWordsFormatter;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

@Service
@Transactional(readOnly = true)
public class StudentCertificateService {

    private static final Logger log = LoggerFactory.getLogger(StudentCertificateService.class);

    public static final String DEFAULT_PROMOTION_QUALIFICATION = "REFER THE MARK STATEMENT";
    public static final String DEFAULT_REASON_FOR_LEAVING = "COURSE COMPLETED";

    private static final Set<String> BRANDING_KEYS = Set.of(
        "college.name", "college.trust_name", "college.registration_number",
        "college.address", "college.phone", "college.email", "college.logo_data",
        "college.short_code", "college.govt_approval", "college.affiliating_university",
        "college.recognition_details", "college.website",
        "college.certificate_letterhead_mode", "college.certificate_preprinted_top_margin_mm"
    );

    private static final Set<String> ALLOWED_REGISTER_SORTS = Set.of(
        "issuedAt", "certificateNumber", "certificateType", "dateOfLeaving",
        "issueDate", "status", "reprintCount", "issuedBy", "version", "createdAt"
    );

    private static final Set<String> ALLOWED_STUDENT_SORTS = Set.of(
        "firstName", "lastName", "admissionNumber", "rollNumber", "universityRegistrationNumber",
        "leavingDate", "updatedAt", "createdAt", "status"
    );

    private static final Set<String> ALLOWED_APPROVAL_SORTS = Set.of(
        "requestedAt", "reviewedAt", "status", "requestType", "certificateType", "createdAt"
    );

    public record DownloadedPdf(byte[] bytes, String fileName) {}

    private final StudentCertificateRepository certificateRepository;
    private final CertificateApprovalRequestRepository approvalRequestRepository;
    private final StudentRepository studentRepository;
    private final SystemConfigurationRepository systemConfigurationRepository;
    private final CertificateClearanceService clearanceService;
    private final CertificatePdfGenerator pdfGenerator;
    private final StorageService storageService;
    private final AuditLogService auditLogService;
    private final CurrentUserResolver currentUserResolver;
    private final PermSecurityBean permSecurityBean;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTx;

    public StudentCertificateService(
            StudentCertificateRepository certificateRepository,
            CertificateApprovalRequestRepository approvalRequestRepository,
            StudentRepository studentRepository,
            SystemConfigurationRepository systemConfigurationRepository,
            CertificateClearanceService clearanceService,
            CertificatePdfGenerator pdfGenerator,
            StorageService storageService,
            AuditLogService auditLogService,
            CurrentUserResolver currentUserResolver,
            PermSecurityBean permSecurityBean,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.certificateRepository = certificateRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.studentRepository = studentRepository;
        this.systemConfigurationRepository = systemConfigurationRepository;
        this.clearanceService = clearanceService;
        this.pdfGenerator = pdfGenerator;
        this.storageService = storageService;
        this.auditLogService = auditLogService;
        this.currentUserResolver = currentUserResolver;
        this.permSecurityBean = permSecurityBean;
        this.objectMapper = objectMapper;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Summary & Register Queries
    // ─────────────────────────────────────────────────────────────────────────

    public CertificateSummaryStats getSummaryStats() {
        long activeTc = certificateRepository.countByStatusAndCertificateType(
            CertificateStatus.ISSUED, CertificateType.TRANSFER_CERTIFICATE);
        long activeCcc = certificateRepository.countByStatusAndCertificateType(
            CertificateStatus.ISSUED, CertificateType.COURSE_COMPLETION_CERTIFICATE);
        long pendingApprovals = approvalRequestRepository.countByStatus(CertificateApprovalStatus.PENDING);
        long archived = certificateRepository.countByStatusIn(
            List.of(CertificateStatus.SUPERSEDED, CertificateStatus.CANCELLED));
        return new CertificateSummaryStats(activeTc, activeCcc, pendingApprovals, archived);
    }

    public Page<CertificateResponse> findPage(String search, CertificateType type, CertificateStatus status,
                                              Long courseId, Long cohortId, Pageable pageable) {
        Pageable safePageable = sanitizePageable(pageable, ALLOWED_REGISTER_SORTS, Sort.by(Sort.Direction.DESC, "issuedAt"));
        Specification<StudentCertificate> spec = buildSpec(search, type, status, courseId, cohortId);
        return certificateRepository.findAll(spec, safePageable).map(this::toResponse);
    }

    public List<CertificateResponse> findAllForExport(String search, CertificateType type, CertificateStatus status,
                                                      Long courseId, Long cohortId, Pageable pageable) {
        Specification<StudentCertificate> spec = buildSpec(search, type, status, courseId, cohortId);
        return certificateRepository.findAll(spec, pageable).stream().map(this::toResponse).toList();
    }

    public List<CertificateResponse> getVersionHistory(Long studentId, CertificateType type) {
        return certificateRepository.findByStudentIdAndCertificateTypeOrderByVersionDesc(studentId, type)
            .stream().map(this::toResponse).toList();
    }

    public Page<CertificateGraduatedStudentOption> searchGraduatedStudents(String search, Pageable pageable) {
        return searchGraduatedStudents(search, null, null, null, null, null, false, 180, true, pageable);
    }

    public Page<CertificateGraduatedStudentOption> searchGraduatedStudents(
            String search, Long academicYearId, Long programId, Long courseId, Pageable pageable) {
        return searchGraduatedStudents(search, academicYearId, programId, courseId, null, null, false, 180, true, pageable);
    }

    public Page<CertificateGraduatedStudentOption> searchGraduatedStudents(
            String search,
            Long academicYearId,
            Long programId,
            Long courseId,
            CertificateType certificateType,
            StudentStatus studentStatus,
            boolean recentOnly,
            int recentDays,
            Pageable pageable) {
        return searchGraduatedStudents(
            search, academicYearId, programId, courseId,
            certificateType, studentStatus, recentOnly, recentDays, true, pageable);
    }

    public Page<CertificateGraduatedStudentOption> searchGraduatedStudents(
            String search,
            Long academicYearId,
            Long programId,
            Long courseId,
            CertificateType certificateType,
            StudentStatus studentStatus,
            boolean recentOnly,
            int recentDays,
            boolean excludeAlreadyIssued,
            Pageable pageable) {
        int clampedSize = Math.min(Math.max(pageable.getPageSize(), 1), 100);
        // Strip any NullHandling & reject unknown sort properties — Spring Data JPA Criteria Queries throw
        // UnsupportedOperationException on NullPrecedence and PropertyReferenceException on invalid fields.
        Sort sanitizedSort = sanitizeSort(pageable.getSort(), ALLOWED_STUDENT_SORTS, Sort.unsorted());
        Pageable boundedPageable = PageRequest.of(Math.max(pageable.getPageNumber(), 0), clampedSize, sanitizedSort);

        Set<StudentStatus> eligibleStatuses = certificateType == CertificateType.TRANSFER_CERTIFICATE
            ? CertificateClearanceService.TC_ELIGIBLE_STATUSES
            : CertificateClearanceService.CCC_ELIGIBLE_STATUSES;

        int safeRecentDays = Math.min(Math.max(recentDays, 1), 3650);
        LocalDate cutoffDate = LocalDate.now().minusDays(safeRecentDays);
        Instant cutoffInstant = cutoffDate.atStartOfDay().toInstant(ZoneOffset.UTC);

        Specification<Student> spec = (root, query, cb) -> {
            boolean isCountQuery = query.getResultType() == Long.class || query.getResultType() == long.class;
            if (!isCountQuery) {
                root.fetch("program", JoinType.LEFT);
                root.fetch("course", JoinType.LEFT);
                var cohortFetch = root.fetch("cohort", JoinType.LEFT);
                cohortFetch.fetch("course", JoinType.LEFT);
                cohortFetch.fetch("admissionAcademicYear", JoinType.LEFT);
                if (sanitizedSort.isUnsorted()) {
                    query.orderBy(
                        cb.asc(cb.selectCase().when(cb.isNull(root.get("leavingDate")), 1).otherwise(0)),
                        cb.desc(root.get("leavingDate")),
                        cb.desc(root.get("updatedAt"))
                    );
                }
            }
            List<Predicate> predicates = new ArrayList<>();
            if (studentStatus != null) {
                if (eligibleStatuses.contains(studentStatus)) {
                    predicates.add(cb.equal(root.get("status"), studentStatus));
                } else {
                    predicates.add(cb.disjunction());
                }
            } else {
                predicates.add(root.get("status").in(eligibleStatuses));
            }

            if (certificateType != null && excludeAlreadyIssued) {
                Subquery<Long> activeCertSubquery = query.subquery(Long.class);
                Root<StudentCertificate> certRoot = activeCertSubquery.from(StudentCertificate.class);
                activeCertSubquery.select(cb.literal(1L))
                    .where(
                        cb.equal(certRoot.get("student"), root),
                        cb.equal(certRoot.get("certificateType"), certificateType),
                        cb.equal(certRoot.get("status"), CertificateStatus.ISSUED)
                    );
                predicates.add(cb.not(cb.exists(activeCertSubquery)));
            }

            if (recentOnly) {
                Subquery<Long> recentGradDecision = query.subquery(Long.class);
                Root<StudentPromotionDecision> decRoot = recentGradDecision.from(StudentPromotionDecision.class);
                recentGradDecision.select(cb.literal(1L))
                    .where(
                        cb.equal(decRoot.get("student"), root),
                        cb.equal(decRoot.get("outcome"), PromotionOutcome.GRADUATED),
                        cb.greaterThanOrEqualTo(decRoot.get("decidedAt"), cutoffInstant)
                    );

                Subquery<Long> anyGradDecision = query.subquery(Long.class);
                Root<StudentPromotionDecision> anyDecRoot = anyGradDecision.from(StudentPromotionDecision.class);
                anyGradDecision.select(cb.literal(1L))
                    .where(
                        cb.equal(anyDecRoot.get("student"), root),
                        cb.equal(anyDecRoot.get("outcome"), PromotionOutcome.GRADUATED)
                    );

                predicates.add(cb.or(
                    cb.greaterThanOrEqualTo(root.get("leavingDate"), cutoffDate),
                    cb.exists(recentGradDecision),
                    cb.and(
                        cb.isNull(root.get("leavingDate")),
                        cb.not(cb.exists(anyGradDecision)),
                        cb.greaterThanOrEqualTo(root.get("updatedAt"), cutoffInstant)
                    )
                ));
            }

            Join<?, ?> cohortJoin = null;
            if (academicYearId != null) {
                cohortJoin = root.join("cohort", JoinType.LEFT);
                Join<?, ?> cohortAyJoin = cohortJoin.join("admissionAcademicYear", JoinType.LEFT);

                Subquery<Long> matchingAdmission = query.subquery(Long.class);
                Root<Admission> admRoot = matchingAdmission.from(Admission.class);
                matchingAdmission.select(cb.literal(1L))
                    .where(
                        cb.equal(admRoot.get("student"), root),
                        cb.isNotNull(admRoot.get("joiningAcademicYear")),
                        cb.equal(admRoot.get("joiningAcademicYear").get("id"), academicYearId)
                    );

                predicates.add(cb.or(
                    cb.equal(cohortAyJoin.get("id"), academicYearId),
                    cb.exists(matchingAdmission)
                ));
            }

            if (programId != null) {
                predicates.add(cb.equal(root.get("program").get("id"), programId));
            }

            if (courseId != null) {
                Join<?, ?> courseJoin = root.join("course", JoinType.LEFT);
                if (cohortJoin == null) {
                    cohortJoin = root.join("cohort", JoinType.LEFT);
                }
                Join<?, ?> cohortCourseJoin = cohortJoin.join("course", JoinType.LEFT);
                predicates.add(cb.or(
                    cb.equal(courseJoin.get("id"), courseId),
                    cb.and(cb.isNull(root.get("course")), cb.equal(cohortCourseJoin.get("id"), courseId))
                ));
            }

            if (!isBlank(search)) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                var fullNameExpr = cb.lower(
                    cb.concat(
                        cb.concat(cb.coalesce(root.get("firstName"), ""), " "),
                        cb.coalesce(root.get("lastName"), "")
                    )
                );
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("firstName")), pattern),
                    cb.like(cb.lower(root.get("lastName")), pattern),
                    cb.like(fullNameExpr, pattern),
                    cb.like(cb.lower(root.get("admissionNumber")), pattern),
                    cb.like(cb.lower(root.get("rollNumber")), pattern),
                    cb.like(cb.lower(root.get("universityRegistrationNumber")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return studentRepository.findAll(spec, boundedPageable).map(s -> {
            Course resolvedCourse = clearanceService.resolveCourse(s);
            String academicYearName = (s.getCohort() != null && s.getCohort().getAdmissionAcademicYear() != null)
                ? s.getCohort().getAdmissionAcademicYear().getName()
                : null;
            return new CertificateGraduatedStudentOption(
                s.getId(),
                s.getFirstName(),
                s.getLastName(),
                s.getFullName(),
                s.getAdmissionNumber(),
                s.getRollNumber(),
                s.getUniversityRegistrationNumber(),
                s.getProgram() != null ? s.getProgram().getName() : null,
                resolvedCourse != null ? resolvedCourse.getName() : null,
                s.getCohort() != null ? s.getCohort().getDisplayName() : null,
                academicYearName,
                s.getStatus() != null ? s.getStatus().name() : null,
                s.getLeavingDate()
            );
        });
    }

    public CertificateEligibilityResponse checkEligibility(Long studentId, CertificateType type) {
        Student student = loadStudent(studentId);
        Map<String, String> branding = loadBrandingMap();

        List<String> profileIssues = clearanceService.validateProfileCompleteness(student, type, branding);
        CertificateClearanceSummary clearance = evaluateClearanceForType(student, type);
        CertificateClearanceService.ResolvedDate startRes = clearanceService.resolveCourseStartDate(student);
        CertificateClearanceService.ResolvedDate leaveRes = clearanceService.resolveDateOfLeaving(student);
        String gradVerif = clearanceService.resolveGraduationVerification(studentId);

        Optional<StudentCertificate> active = certificateRepository
            .findByStudentIdAndCertificateTypeAndStatus(studentId, type, CertificateStatus.ISSUED);

        CertificateType siblingType = type == CertificateType.TRANSFER_CERTIFICATE
            ? CertificateType.COURSE_COMPLETION_CERTIFICATE
            : CertificateType.TRANSFER_CERTIFICATE;
        Optional<StudentCertificate> siblingActive = certificateRepository
            .findByStudentIdAndCertificateTypeAndStatus(studentId, siblingType, CertificateStatus.ISSUED);

        String siblingWarning = null;
        if (siblingActive.isPresent() && leaveRes.date() != null
                && !leaveRes.date().equals(siblingActive.get().getDateOfLeaving())) {
            siblingWarning = "Active " + siblingType.getDisplayName() + " ("
                + siblingActive.get().getCertificateNumber() + ") has Leaving Date "
                + siblingActive.get().getDateOfLeaving() + ".";
        }

        List<CertificateApprovalRequest> pendingReqs = approvalRequestRepository
            .findByStudentIdAndStatus(studentId, CertificateApprovalStatus.PENDING)
            .stream().filter(r -> r.getCertificateType() == type).toList();

        LocalDate previewLeaveDate = leaveRes.date() != null ? leaveRes.date() : LocalDate.now();
        Course resolvedCourse = clearanceService.resolveCourse(student);
        String courseCode = resolvedCourse != null ? resolvedCourse.getCertificateCode() : null;
        String identifier = resolveEffectiveIdentifier(student, type);
        String previewNo = clearanceService.buildCertificateNumber(
            branding.get("college.short_code"), courseCode, type, previewLeaveDate, identifier);

        boolean eligibleDirectly = profileIssues.isEmpty() && clearance.cleared() && active.isEmpty();

        return new CertificateEligibilityResponse(
            student.getId(),
            student.getFullName(),
            student.getAdmissionNumber(),
            student.getUniversityRegistrationNumber(),
            student.getStatus() != null ? student.getStatus().name() : null,
            gradVerif,
            resolvedCourse != null ? resolvedCourse.getName() : null,
            courseCode,
            student.getCohort() != null ? student.getCohort().getDisplayName() : null,
            type,
            eligibleDirectly,
            profileIssues.isEmpty(),
            profileIssues,
            clearance,
            startRes.date(),
            startRes.source(),
            leaveRes.date(),
            leaveRes.source(),
            LocalDate.now(),
            previewNo,
            active.map(StudentCertificate::getId).orElse(null),
            active.map(StudentCertificate::getCertificateNumber).orElse(null),
            !pendingReqs.isEmpty(),
            pendingReqs.isEmpty() ? null : pendingReqs.get(0).getId(),
            siblingWarning
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Single Issuance (Direct Cleared OR Direct College Admin Override)
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public CertificateResponse issueCertificate(CertificateIssueRequest req) {
        String actor = currentUserResolver.resolve();
        Student student = loadStudent(req.studentId());
        Map<String, String> branding = loadBrandingMap();

        validateBaseIssuancePreconditions(student, req.certificateType(), branding,
            req.courseStartDate(), req.dateOfLeaving(), req.issueDate());

        if (certificateRepository.existsByStudentIdAndCertificateTypeAndStatus(
                student.getId(), req.certificateType(), CertificateStatus.ISSUED)) {
            throw new IllegalStateException(
                "An active " + req.certificateType().getDisplayName()
                + " has already been issued for this student. Use Admin Re-issue for edits.");
        }

        // Re-evaluate live 6-point clearance inside transaction (prevents TOCTOU race)
        CertificateClearanceSummary clearance = evaluateClearanceForType(student, req.certificateType());
        String clearanceOverrideReason = null;
        String clearanceApprovedBy = null;
        String clearanceRequestedBy = null;

        if (!clearance.cleared()) {
            if (!permSecurityBean.has("CERTIFICATE_CLEARANCE_OVERRIDE")) {
                throw new AccessDeniedException(
                    "Student has pending dues/clearance blockers. Submit a Clearance Override approval request for College Admin.");
            }
            if (isBlank(req.clearanceOverrideReason())) {
                throw new IllegalArgumentException("Clearance override reason is mandatory when releasing with pending dues.");
            }
            clearanceOverrideReason = req.clearanceOverrideReason().trim();
            clearanceRequestedBy = actor;
            clearanceApprovedBy = actor;
        }

        DateOverrideInfo dateInfo = evaluateAndAuthorizeDateOverride(
            student, req.courseStartDate(), req.dateOfLeaving(), req.dateOverrideReason(), actor);

        StudentCertificate saved = persistNewCertificateVersion(
            student, req.certificateType(), branding, null,
            req.courseStartDate(), dateInfo.startSource(), req.dateOfLeaving(), req.issueDate(),
            req.conductAndCharacter(), req.reasonForLeaving(), req.promotionQualification(),
            dateInfo.overridden(), dateInfo.reason(), dateInfo.overriddenBy(),
            clearance, clearanceOverrideReason, clearanceRequestedBy, clearanceApprovedBy,
            null, null, null, null, actor);

        autoClosePendingClearanceOverrides(student.getId(), req.certificateType(), actor);

        auditLogService.record(actor, "CERTIFICATE_ISSUED", "StudentCertificate",
            String.valueOf(saved.getId()),
            "Issued " + saved.getCertificateType() + " " + saved.getCertificateNumber()
            + " (v" + saved.getVersion() + ") for student " + student.getId()
            + (clearance.cleared() ? "" : " [CLEARANCE OVERRIDE: " + clearanceOverrideReason + "]")
            + (dateInfo.overridden() ? " [DATE OVERRIDE: " + dateInfo.reason() + "]" : ""));

        return toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Direct College Admin Edited Re-issue (Supersede old + Issue v+1)
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public CertificateResponse reissueCertificateDirect(Long targetCertId, CertificateReissueRequest req) {
        if (!permSecurityBean.has("CERTIFICATE_REISSUE_APPROVE")) {
            throw new AccessDeniedException(
                "Special College Admin approval (CERTIFICATE_REISSUE_APPROVE) is required to re-issue an edited certificate.");
        }
        String actor = currentUserResolver.resolve();
        StudentCertificate target = certificateRepository.findWithStudentById(targetCertId)
            .orElseThrow(() -> new ResourceNotFoundException("Certificate not found: " + targetCertId));

        if (target.getStatus() != CertificateStatus.ISSUED) {
            throw new IllegalStateException("Only an active ISSUED certificate can be superseded and re-issued.");
        }
        if (isBlank(req.reissueReason())) {
            throw new IllegalArgumentException("Re-issue reason is mandatory.");
        }

        Student student = target.getStudent();
        Map<String, String> branding = loadBrandingMap();
        validateBaseIssuancePreconditions(student, target.getCertificateType(), branding,
            req.courseStartDate(), req.dateOfLeaving(), req.issueDate());

        boolean dateChanged = !req.courseStartDate().equals(target.getCourseStartDate())
            || !req.dateOfLeaving().equals(target.getDateOfLeaving());
        String dateOverrideReason = null;
        if (dateChanged) {
            if (!permSecurityBean.has("CERTIFICATE_DATE_OVERRIDE")) {
                throw new AccessDeniedException(
                    "Permission CERTIFICATE_DATE_OVERRIDE is required to alter Course Start Date or Date of Leaving during re-issue.");
            }
            if (isBlank(req.dateOverrideReason())) {
                throw new IllegalArgumentException(
                    "Date override reason is mandatory when altering Course Start Date or Date of Leaving during re-issue.");
            }
            dateOverrideReason = req.dateOverrideReason().trim();
        }

        CertificateClearanceSummary clearance = evaluateClearanceForType(student, target.getCertificateType());
        String clearanceOverrideReason = clearance.cleared() ? null
            : (!isBlank(target.getClearanceOverrideReason()) ? target.getClearanceOverrideReason() : req.reissueReason().trim());
        String clearanceRequestedBy = clearance.cleared() ? null
            : (!isBlank(target.getClearanceRequestedBy()) ? target.getClearanceRequestedBy() : actor);
        String clearanceApprovedBy = clearance.cleared() ? null
            : (!isBlank(target.getClearanceApprovedBy()) ? target.getClearanceApprovedBy() : actor);

        // Mark old version SUPERSEDED — NEVER delete or overwrite its MinIO PDF!
        target.setStatus(CertificateStatus.SUPERSEDED);
        target.setSupersededBy(actor);
        target.setSupersededAt(Instant.now());
        certificateRepository.saveAndFlush(target);

        StudentCertificate saved = persistNewCertificateVersion(
            student, target.getCertificateType(), branding, target,
            req.courseStartDate(), target.getCourseStartDateSource(), req.dateOfLeaving(), req.issueDate(),
            req.conductAndCharacter(), req.reasonForLeaving(), req.promotionQualification(),
            dateChanged, dateOverrideReason, dateChanged ? actor : null,
            clearance, clearanceOverrideReason, clearanceRequestedBy, clearanceApprovedBy,
            req.reissueReason().trim(), actor, actor, null, actor);

        auditLogService.record(actor, "CERTIFICATE_REISSUED", "StudentCertificate",
            String.valueOf(saved.getId()),
            "Superseded v" + target.getVersion() + " (id=" + target.getId() + ", key=" + target.getStorageKey()
            + ") and issued v" + saved.getVersion() + " " + saved.getCertificateNumber()
            + " | Reason: " + req.reissueReason().trim());

        return toResponse(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2-Step Maker-Checker Approval Workflow
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public CertificateApprovalRequestResponse submitClearanceOverrideRequest(CertificateIssueRequest req) {
        String actor = currentUserResolver.resolve();
        Student student = loadStudent(req.studentId());
        Map<String, String> branding = loadBrandingMap();

        validateBaseIssuancePreconditions(student, req.certificateType(), branding,
            req.courseStartDate(), req.dateOfLeaving(), req.issueDate());

        if (certificateRepository.existsByStudentIdAndCertificateTypeAndStatus(
                student.getId(), req.certificateType(), CertificateStatus.ISSUED)) {
            throw new IllegalStateException("An active " + req.certificateType().getDisplayName() + " is already issued.");
        }
        if (approvalRequestRepository.existsByStudentIdAndCertificateTypeAndRequestTypeAndStatus(
                student.getId(), req.certificateType(),
                CertificateApprovalRequestType.CLEARANCE_OVERRIDE, CertificateApprovalStatus.PENDING)) {
            throw new IllegalStateException("A pending Clearance Override approval request already exists for this student.");
        }
        if (isBlank(req.clearanceOverrideReason())) {
            throw new IllegalArgumentException("Reason is required when requesting College Admin clearance approval.");
        }

        CertificateClearanceSummary clearance = evaluateClearanceForType(student, req.certificateType());
        if (clearance.cleared()) {
            throw new IllegalStateException("Student has zero pending dues — issue the certificate directly without an override request.");
        }

        // Still enforce date override permission if Maker also altered dates
        evaluateAndAuthorizeDateOverride(student, req.courseStartDate(), req.dateOfLeaving(), req.dateOverrideReason(), actor);

        CertificateApprovalRequest approval = new CertificateApprovalRequest();
        approval.setRequestType(CertificateApprovalRequestType.CLEARANCE_OVERRIDE);
        approval.setStatus(CertificateApprovalStatus.PENDING);
        approval.setStudent(student);
        approval.setCertificateType(req.certificateType());
        approval.setProposedPayloadJson(toJson(req));
        approval.setClearanceSnapshotJson(toJson(clearance));
        approval.setRequestReason(req.clearanceOverrideReason().trim());
        approval.setRequestedBy(actor);
        approval.setRequestedAt(Instant.now());

        CertificateApprovalRequest saved = approvalRequestRepository.save(approval);
        auditLogService.record(actor, "CERTIFICATE_APPROVAL_REQUESTED", "CertificateApprovalRequest",
            String.valueOf(saved.getId()),
            "Requested CLEARANCE_OVERRIDE for student " + student.getId() + " (" + req.certificateType()
            + ") | Reason: " + saved.getRequestReason());

        return toApprovalResponse(saved);
    }

    @Transactional
    public CertificateApprovalRequestResponse submitEditedReissueRequest(Long targetCertId, CertificateReissueRequest req) {
        String actor = currentUserResolver.resolve();
        StudentCertificate target = certificateRepository.findWithStudentById(targetCertId)
            .orElseThrow(() -> new ResourceNotFoundException("Certificate not found: " + targetCertId));
        if (target.getStatus() != CertificateStatus.ISSUED) {
            throw new IllegalStateException("Only an active ISSUED certificate can be requested for edited re-issue.");
        }
        if (approvalRequestRepository.existsByStudentIdAndCertificateTypeAndRequestTypeAndStatus(
                target.getStudent().getId(), target.getCertificateType(),
                CertificateApprovalRequestType.EDITED_REISSUE, CertificateApprovalStatus.PENDING)) {
            throw new IllegalStateException("A pending Edited Re-issue approval request already exists for this certificate.");
        }
        if (isBlank(req.reissueReason())) {
            throw new IllegalArgumentException("Reason is required when requesting Edited Re-issue approval.");
        }

        Map<String, String> branding = loadBrandingMap();
        validateBaseIssuancePreconditions(target.getStudent(), target.getCertificateType(), branding,
            req.courseStartDate(), req.dateOfLeaving(), req.issueDate());

        boolean dateChanged = !req.courseStartDate().equals(target.getCourseStartDate())
            || !req.dateOfLeaving().equals(target.getDateOfLeaving());
        if (dateChanged) {
            if (!permSecurityBean.has("CERTIFICATE_DATE_OVERRIDE")) {
                throw new AccessDeniedException(
                    "Permission CERTIFICATE_DATE_OVERRIDE is required to alter Course Start Date or Date of Leaving during re-issue.");
            }
            if (isBlank(req.dateOverrideReason())) {
                throw new IllegalArgumentException(
                    "Date override reason is mandatory when altering Course Start Date or Date of Leaving during re-issue.");
            }
        }

        CertificateApprovalRequest approval = new CertificateApprovalRequest();
        approval.setRequestType(CertificateApprovalRequestType.EDITED_REISSUE);
        approval.setStatus(CertificateApprovalStatus.PENDING);
        approval.setStudent(target.getStudent());
        approval.setCertificateType(target.getCertificateType());
        approval.setTargetCertificate(target);
        approval.setProposedPayloadJson(toJson(req));
        approval.setRequestReason(req.reissueReason().trim());
        approval.setRequestedBy(actor);
        approval.setRequestedAt(Instant.now());

        CertificateApprovalRequest saved = approvalRequestRepository.save(approval);
        auditLogService.record(actor, "CERTIFICATE_APPROVAL_REQUESTED", "CertificateApprovalRequest",
            String.valueOf(saved.getId()),
            "Requested EDITED_REISSUE for certificate " + target.getCertificateNumber()
            + " | Reason: " + saved.getRequestReason());

        return toApprovalResponse(saved);
    }

    public Page<CertificateApprovalRequestResponse> findApprovalRequestsPage(
            CertificateApprovalStatus status, CertificateApprovalRequestType requestType, Pageable pageable) {
        Pageable safePageable = sanitizePageable(pageable, ALLOWED_APPROVAL_SORTS, Sort.by(Sort.Direction.DESC, "requestedAt"));
        Specification<CertificateApprovalRequest> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (requestType != null) {
                predicates.add(cb.equal(root.get("requestType"), requestType));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return approvalRequestRepository.findAll(spec, safePageable).map(this::toApprovalResponse);
    }

    @Transactional
    public CertificateApprovalRequestResponse approveRequest(Long requestId, CertificateApprovalDecisionRequest decision) {
        String actor = currentUserResolver.resolve();
        CertificateApprovalRequest req = approvalRequestRepository.findWithDetailsById(requestId)
            .orElseThrow(() -> new ResourceNotFoundException("Approval request not found: " + requestId));

        if (req.getStatus() != CertificateApprovalStatus.PENDING) {
            throw new IllegalStateException("Only PENDING approval requests can be approved (current: " + req.getStatus() + ").");
        }

        // Enforce exact Checker permission per request type
        if (req.getRequestType() == CertificateApprovalRequestType.CLEARANCE_OVERRIDE
                && !permSecurityBean.has("CERTIFICATE_CLEARANCE_OVERRIDE")) {
            throw new AccessDeniedException("Permission CERTIFICATE_CLEARANCE_OVERRIDE is required to approve clearance overrides.");
        }
        if (req.getRequestType() == CertificateApprovalRequestType.EDITED_REISSUE
                && !permSecurityBean.has("CERTIFICATE_REISSUE_APPROVE")) {
            throw new AccessDeniedException("Permission CERTIFICATE_REISSUE_APPROVE is required to approve edited re-issues.");
        }

        Student student = req.getStudent();
        Map<String, String> branding = loadBrandingMap();
        StudentCertificate createdCert;

        if (req.getRequestType() == CertificateApprovalRequestType.CLEARANCE_OVERRIDE) {
            if (certificateRepository.existsByStudentIdAndCertificateTypeAndStatus(
                    student.getId(), req.getCertificateType(), CertificateStatus.ISSUED)) {
                throw new IllegalStateException(
                    "An active " + req.getCertificateType().getDisplayName()
                    + " has already been issued for this student. Withdraw or reject this stale approval request.");
            }
            CertificateIssueRequest payload = fromJson(req.getProposedPayloadJson(), CertificateIssueRequest.class);
            CertificateClearanceSummary liveClearance = evaluateClearanceForType(student, req.getCertificateType());

            // Stale Dues Delta Guard (P0-3 / Grill-Me Decision #3)
            if (hasDuesIncreased(req.getClearanceSnapshotJson(), liveClearance)
                    && (decision == null || !decision.acknowledgeDuesIncrease())) {
                throw new IllegalStateException(
                    "Student dues or clearance blockers have INCREASED since this request was submitted "
                    + "(current financial due: Rs. " + liveClearance.totalFinancialDue().toPlainString()
                    + "). Review the updated dues and explicitly acknowledge the increase to approve.");
            }

            validateBaseIssuancePreconditions(student, req.getCertificateType(), branding,
                payload.courseStartDate(), payload.dateOfLeaving(), payload.issueDate());

            CertificateClearanceService.ResolvedDate startRes = clearanceService.resolveCourseStartDate(student);
            CertificateClearanceService.ResolvedDate leaveRes = clearanceService.resolveDateOfLeaving(student);
            boolean startChanged = startRes.date() != null && !Objects.equals(payload.courseStartDate(), startRes.date());
            boolean leaveChanged = leaveRes.date() != null && !Objects.equals(payload.dateOfLeaving(), leaveRes.date());
            boolean dateOverridden = startChanged || leaveChanged;

            createdCert = persistNewCertificateVersion(
                student, req.getCertificateType(), branding, null,
                payload.courseStartDate(), startRes.source(), payload.dateOfLeaving(), payload.issueDate(),
                payload.conductAndCharacter(), payload.reasonForLeaving(), payload.promotionQualification(),
                dateOverridden, trimOrNull(payload.dateOverrideReason()), dateOverridden ? req.getRequestedBy() : null,
                liveClearance, req.getRequestReason(), req.getRequestedBy(), actor,
                null, null, null, req.getId(), actor);
        } else {
            CertificateReissueRequest payload = fromJson(req.getProposedPayloadJson(), CertificateReissueRequest.class);
            StudentCertificate target = req.getTargetCertificate();
            if (target == null || target.getStatus() != CertificateStatus.ISSUED) {
                throw new IllegalStateException("Target certificate is no longer active (cannot supersede).");
            }
            validateBaseIssuancePreconditions(student, req.getCertificateType(), branding,
                payload.courseStartDate(), payload.dateOfLeaving(), payload.issueDate());

            CertificateClearanceSummary liveClearance = evaluateClearanceForType(student, target.getCertificateType());
            boolean dateChanged = !payload.courseStartDate().equals(target.getCourseStartDate())
                || !payload.dateOfLeaving().equals(target.getDateOfLeaving());
            String clearanceOverrideReason = liveClearance.cleared() ? null
                : (!isBlank(target.getClearanceOverrideReason()) ? target.getClearanceOverrideReason() : req.getRequestReason());
            String clearanceRequestedBy = liveClearance.cleared() ? null
                : (!isBlank(target.getClearanceRequestedBy()) ? target.getClearanceRequestedBy() : req.getRequestedBy());
            String clearanceApprovedBy = liveClearance.cleared() ? null
                : (!isBlank(target.getClearanceApprovedBy()) ? target.getClearanceApprovedBy() : actor);

            // Mark old version SUPERSEDED — old MinIO PDF stays intact
            target.setStatus(CertificateStatus.SUPERSEDED);
            target.setSupersededBy(actor);
            target.setSupersededAt(Instant.now());
            certificateRepository.saveAndFlush(target);

            createdCert = persistNewCertificateVersion(
                student, target.getCertificateType(), branding, target,
                payload.courseStartDate(), target.getCourseStartDateSource(), payload.dateOfLeaving(), payload.issueDate(),
                payload.conductAndCharacter(), payload.reasonForLeaving(), payload.promotionQualification(),
                dateChanged, trimOrNull(payload.dateOverrideReason()), dateChanged ? actor : null,
                liveClearance, clearanceOverrideReason, clearanceRequestedBy, clearanceApprovedBy,
                req.getRequestReason(), req.getRequestedBy(), actor, req.getId(), actor);
        }

        req.setStatus(CertificateApprovalStatus.APPROVED);
        req.setReviewedBy(actor);
        req.setReviewedAt(Instant.now());
        req.setReviewRemarks(decision != null ? trimOrNull(decision.remarks()) : null);
        req.setResultingCertificate(createdCert);
        approvalRequestRepository.save(req);

        auditLogService.record(actor, "CERTIFICATE_APPROVAL_APPROVED", "CertificateApprovalRequest",
            String.valueOf(req.getId()),
            "Approved " + req.getRequestType() + " request #" + req.getId()
            + " → issued " + createdCert.getCertificateNumber() + " (v" + createdCert.getVersion() + ")");

        return toApprovalResponse(req);
    }

    @Transactional
    public CertificateApprovalRequestResponse rejectRequest(Long requestId, String remarks) {
        String actor = currentUserResolver.resolve();
        CertificateApprovalRequest req = approvalRequestRepository.findWithDetailsById(requestId)
            .orElseThrow(() -> new ResourceNotFoundException("Approval request not found: " + requestId));
        if (req.getStatus() != CertificateApprovalStatus.PENDING) {
            throw new IllegalStateException("Only PENDING approval requests can be rejected.");
        }
        if (req.getRequestType() == CertificateApprovalRequestType.CLEARANCE_OVERRIDE
                && !permSecurityBean.has("CERTIFICATE_CLEARANCE_OVERRIDE")) {
            throw new AccessDeniedException("Permission CERTIFICATE_CLEARANCE_OVERRIDE is required to reject this request.");
        }
        if (req.getRequestType() == CertificateApprovalRequestType.EDITED_REISSUE
                && !permSecurityBean.has("CERTIFICATE_REISSUE_APPROVE")) {
            throw new AccessDeniedException("Permission CERTIFICATE_REISSUE_APPROVE is required to reject this request.");
        }
        if (isBlank(remarks)) {
            throw new IllegalArgumentException("Rejection remarks are required.");
        }

        req.setStatus(CertificateApprovalStatus.REJECTED);
        req.setReviewedBy(actor);
        req.setReviewedAt(Instant.now());
        req.setReviewRemarks(remarks.trim());
        approvalRequestRepository.save(req);

        auditLogService.record(actor, "CERTIFICATE_APPROVAL_REJECTED", "CertificateApprovalRequest",
            String.valueOf(req.getId()),
            "Rejected " + req.getRequestType() + " request #" + req.getId() + " | Remarks: " + remarks.trim());

        return toApprovalResponse(req);
    }

    @Transactional
    public CertificateApprovalRequestResponse withdrawRequest(Long requestId) {
        String actor = currentUserResolver.resolve();
        CertificateApprovalRequest req = approvalRequestRepository.findWithDetailsById(requestId)
            .orElseThrow(() -> new ResourceNotFoundException("Approval request not found: " + requestId));
        if (req.getStatus() != CertificateApprovalStatus.PENDING) {
            throw new IllegalStateException("Only PENDING approval requests can be withdrawn.");
        }
        boolean isRequester = actor.equalsIgnoreCase(req.getRequestedBy());
        boolean isAdmin = permSecurityBean.has("CERTIFICATE_CLEARANCE_OVERRIDE")
            || permSecurityBean.has("CERTIFICATE_REISSUE_APPROVE");
        if (!isRequester && !isAdmin) {
            throw new AccessDeniedException("Only the requester or College Admin can withdraw this pending request.");
        }

        req.setStatus(CertificateApprovalStatus.CANCELLED);
        req.setReviewedBy(actor);
        req.setReviewedAt(Instant.now());
        req.setReviewRemarks("Withdrawn by " + actor);
        approvalRequestRepository.save(req);

        auditLogService.record(actor, "CERTIFICATE_APPROVAL_WITHDRAWN", "CertificateApprovalRequest",
            String.valueOf(req.getId()), "Withdrew pending approval request #" + req.getId());

        return toApprovalResponse(req);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Cancellation
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public CertificateResponse cancelCertificate(Long certificateId, String reason) {
        String actor = currentUserResolver.resolve();
        if (isBlank(reason)) {
            throw new IllegalArgumentException("Cancellation reason is required.");
        }
        StudentCertificate cert = certificateRepository.findWithStudentById(certificateId)
            .orElseThrow(() -> new ResourceNotFoundException("Certificate not found: " + certificateId));
        if (cert.getStatus() != CertificateStatus.ISSUED) {
            throw new IllegalStateException("Only an active ISSUED certificate can be cancelled.");
        }

        cert.setStatus(CertificateStatus.CANCELLED);
        cert.setCancelledBy(actor);
        cert.setCancelledAt(Instant.now());
        cert.setCancellationReason(reason.trim());
        certificateRepository.save(cert);

        auditLogService.record(actor, "CERTIFICATE_CANCELLED", "StudentCertificate",
            String.valueOf(cert.getId()),
            "Cancelled " + cert.getCertificateNumber() + " (v" + cert.getVersion() + ") | Reason: " + reason.trim());

        return toResponse(cert);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Strict MinIO-Only Download / Reprint & Merged Print Pack
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Read-only preview of the archived PDF from MinIO — does NOT mutate print/reprint counters.
     */
    public DownloadedPdf previewPdf(Long certificateId) {
        if (!permSecurityBean.has("CERTIFICATE_VIEW")) {
            throw new AccessDeniedException("Permission CERTIFICATE_VIEW is required to preview certificates.");
        }
        StudentCertificate cert = certificateRepository.findWithStudentById(certificateId)
            .orElseThrow(() -> new ResourceNotFoundException("Certificate not found: " + certificateId));

        byte[] pdfBytes = storageService.downloadBytes(cert.getStorageKey());
        String safeFile = cert.getCertificateNumber().replaceAll("[^A-Za-z0-9._-]", "_")
            + "_v" + cert.getVersion() + ".pdf";
        return new DownloadedPdf(pdfBytes, safeFile);
    }

    /**
     * Read-only merged preview of up to 100 active ISSUED archived PDFs from MinIO — does NOT mutate print/reprint counters.
     */
    public DownloadedPdf previewBatchMergedPdf(List<Long> certificateIds) {
        if (!permSecurityBean.has("CERTIFICATE_VIEW")) {
            throw new AccessDeniedException("Permission CERTIFICATE_VIEW is required to preview certificates.");
        }
        if (certificateIds == null || certificateIds.isEmpty()) {
            throw new IllegalArgumentException("At least one certificate ID is required.");
        }
        List<Long> uniqueIds = new ArrayList<>(new LinkedHashSet<>(certificateIds));
        if (uniqueIds.size() > 100) {
            throw new IllegalArgumentException("Maximum 100 certificates can be merged per batch preview.");
        }
        List<byte[]> pdfs = new ArrayList<>();
        for (Long id : uniqueIds) {
            StudentCertificate cert = certificateRepository.findWithStudentById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Certificate not found: " + id));
            if (cert.getStatus() != CertificateStatus.ISSUED) {
                throw new IllegalStateException(
                    "Certificate " + cert.getCertificateNumber() + " is " + cert.getStatus()
                    + " — only active ISSUED certificates can be included in a Merged Print Pack.");
            }
            pdfs.add(storageService.downloadBytes(cert.getStorageKey()));
        }
        byte[] merged = pdfGenerator.mergePdfs(pdfs);
        return new DownloadedPdf(merged, "Certificates_Print_Pack_" + LocalDate.now() + ".pdf");
    }

    /**
     * Strictly streams the archived PDF from MinIO — NEVER regenerates a new PDF.
     */
    @Transactional
    public DownloadedPdf downloadPdf(Long certificateId) {
        String actor = currentUserResolver.resolve();
        StudentCertificate cert = certificateRepository.findWithStudentById(certificateId)
            .orElseThrow(() -> new ResourceNotFoundException("Certificate not found: " + certificateId));

        if (cert.getStatus() == CertificateStatus.ISSUED) {
            if (cert.getFirstPrintedAt() == null) {
                // First official print: allowed for issuer or reprinter; reprint_count stays 0
                if (!permSecurityBean.has("CERTIFICATE_ISSUE") && !permSecurityBean.has("CERTIFICATE_REPRINT")) {
                    throw new AccessDeniedException("Permission CERTIFICATE_ISSUE or CERTIFICATE_REPRINT is required.");
                }
                cert.setFirstPrintedBy(actor);
                cert.setFirstPrintedAt(Instant.now());
                certificateRepository.save(cert);
                auditLogService.record(actor, "CERTIFICATE_ORIGINAL_PRINTED", "StudentCertificate",
                    String.valueOf(cert.getId()),
                    "First official print of " + cert.getCertificateNumber() + " (v" + cert.getVersion() + ") from MinIO");
            } else {
                // Subsequent download = Reprint
                if (!permSecurityBean.has("CERTIFICATE_REPRINT")) {
                    throw new AccessDeniedException("Permission CERTIFICATE_REPRINT is required to reprint an issued certificate.");
                }
                cert.setReprintCount((cert.getReprintCount() != null ? cert.getReprintCount() : 0) + 1);
                cert.setLastReprintedBy(actor);
                cert.setLastReprintedAt(Instant.now());
                certificateRepository.save(cert);
                auditLogService.record(actor, "CERTIFICATE_REPRINTED", "StudentCertificate",
                    String.valueOf(cert.getId()),
                    "Reprinted " + cert.getCertificateNumber() + " (v" + cert.getVersion()
                    + ", reprint #" + cert.getReprintCount() + ") from MinIO");
            }
        } else {
            // Archived SUPERSEDED or CANCELLED copy — view/audit download
            if (!permSecurityBean.has("CERTIFICATE_VIEW")) {
                throw new AccessDeniedException("Permission CERTIFICATE_VIEW is required to view archived certificates.");
            }
            auditLogService.record(actor, "CERTIFICATE_ARCHIVE_DOWNLOADED", "StudentCertificate",
                String.valueOf(cert.getId()),
                "Downloaded archived " + cert.getStatus() + " copy of " + cert.getCertificateNumber()
                + " (v" + cert.getVersion() + ") from MinIO");
        }

        byte[] pdfBytes = storageService.downloadBytes(cert.getStorageKey());
        String safeFile = cert.getCertificateNumber().replaceAll("[^A-Za-z0-9._-]", "_")
            + "_v" + cert.getVersion() + ".pdf";
        return new DownloadedPdf(pdfBytes, safeFile);
    }

    /**
     * Merges archived MinIO PDFs for up to 100 active ISSUED certificates into a single printable PDF.
     */
    @Transactional
    public DownloadedPdf downloadBatchMergedPdf(List<Long> certificateIds) {
        if (certificateIds == null || certificateIds.isEmpty()) {
            throw new IllegalArgumentException("At least one certificate ID is required.");
        }
        List<Long> uniqueIds = new ArrayList<>(new LinkedHashSet<>(certificateIds));
        if (uniqueIds.size() > 100) {
            throw new IllegalArgumentException("Maximum 100 certificates can be merged per batch print.");
        }
        String actor = currentUserResolver.resolve();
        List<byte[]> pdfs = new ArrayList<>();

        for (Long id : uniqueIds) {
            StudentCertificate cert = certificateRepository.findWithStudentById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Certificate not found: " + id));
            if (cert.getStatus() != CertificateStatus.ISSUED) {
                throw new IllegalStateException(
                    "Certificate " + cert.getCertificateNumber() + " is " + cert.getStatus()
                    + " — only active ISSUED certificates can be included in a Merged Print Pack.");
            }
            if (cert.getFirstPrintedAt() == null) {
                if (!permSecurityBean.has("CERTIFICATE_ISSUE") && !permSecurityBean.has("CERTIFICATE_REPRINT")) {
                    throw new AccessDeniedException("Permission CERTIFICATE_ISSUE or CERTIFICATE_REPRINT is required.");
                }
                cert.setFirstPrintedBy(actor);
                cert.setFirstPrintedAt(Instant.now());
            } else {
                if (!permSecurityBean.has("CERTIFICATE_REPRINT")) {
                    throw new AccessDeniedException("Permission CERTIFICATE_REPRINT is required to reprint certificates.");
                }
                cert.setReprintCount((cert.getReprintCount() != null ? cert.getReprintCount() : 0) + 1);
                cert.setLastReprintedBy(actor);
                cert.setLastReprintedAt(Instant.now());
            }
            certificateRepository.save(cert);
            pdfs.add(storageService.downloadBytes(cert.getStorageKey()));
        }

        byte[] merged = pdfGenerator.mergePdfs(pdfs);
        auditLogService.record(actor, "CERTIFICATE_BATCH_PRINTED", "StudentCertificate",
            String.valueOf(uniqueIds.size()),
            "Merged Print Pack downloaded for " + uniqueIds.size() + " certificates from MinIO");
        return new DownloadedPdf(merged, "Certificates_Print_Pack_" + LocalDate.now() + ".pdf");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Bulk Cohort Preview & Isolated Per-Student Bulk Issue
    // ─────────────────────────────────────────────────────────────────────────

    public List<CertificateBulkPreviewRow> getBulkPreview(Long cohortId, CertificateType type, LocalDate batchLeavingDate) {
        List<Student> graduated = studentRepository.findByCohortIdAndStatus(cohortId, StudentStatus.GRADUATED);
        if (graduated.isEmpty()) {
            return List.of();
        }
        Map<String, String> branding = loadBrandingMap();
        List<Long> studentIds = graduated.stream().map(Student::getId).toList();

        Map<Long, StudentCertificate> activeByStudent = certificateRepository
            .findByStudentIdInAndTypeAndStatus(studentIds, type, CertificateStatus.ISSUED)
            .stream().collect(Collectors.toMap(c -> c.getStudent().getId(), c -> c, (a, b) -> a));

        Map<Long, CertificateClearanceSummary> clearanceByStudent = clearanceService.evaluateClearanceBatch(graduated);
        CertificateClearanceService.BulkPreviewContext bulkCtx = clearanceService.prefetchBulkContext(graduated);

        List<CertificateBulkPreviewRow> rows = new ArrayList<>();
        for (Student s : graduated) {
            StudentCertificate existing = activeByStudent.get(s.getId());
            List<String> profileIssues = clearanceService.validateProfileCompleteness(s, type, branding, bulkCtx);
            CertificateClearanceSummary clearance = clearanceByStudent.get(s.getId());
            CertificateClearanceService.ResolvedDate startRes = clearanceService.resolveCourseStartDate(s, bulkCtx);
            CertificateClearanceService.ResolvedDate leaveRes = clearanceService.resolveDateOfLeaving(s, bulkCtx);
            String gradVerif = clearanceService.resolveGraduationVerification(s.getId(), bulkCtx);

            List<String> blockReasons = new ArrayList<>();
            if (existing != null) {
                blockReasons.add("Already issued: " + existing.getCertificateNumber());
            }
            blockReasons.addAll(profileIssues);
            if (clearance != null && !clearance.cleared()) {
                blockReasons.addAll(clearance.blockers());
            }

            LocalDate effectiveLeaving = batchLeavingDate != null
                ? batchLeavingDate
                : (leaveRes.date() != null ? leaveRes.date() : LocalDate.now());
            Course resolvedCourse = clearanceService.resolveCourse(s);
            String courseCode = resolvedCourse != null ? resolvedCourse.getCertificateCode() : null;
            String previewNo = clearanceService.buildCertificateNumber(
                branding.get("college.short_code"), courseCode, type, effectiveLeaving,
                resolveEffectiveIdentifier(s, type));

            boolean selectable = existing == null && profileIssues.isEmpty() && clearance != null && clearance.cleared();

            rows.add(new CertificateBulkPreviewRow(
                s.getId(),
                s.getFullName(),
                s.getAdmissionNumber(),
                s.getUniversityRegistrationNumber(),
                gradVerif,
                selectable,
                existing != null,
                existing != null ? existing.getCertificateNumber() : null,
                profileIssues.isEmpty(),
                clearance != null && clearance.cleared(),
                blockReasons,
                startRes.date(),
                startRes.source(),
                leaveRes.date(),
                previewNo
            ));
        }
        return rows;
    }

    /**
     * Issues TC or CCC (separately) for selected GRADUATED students.
     * Bulk Issue NEVER allows Clearance Override or Date Override, and isolates every student
     * in its own REQUIRES_NEW transaction so one failure never rolls back the batch.
     */
    public CertificateBulkIssueResponse bulkIssue(CertificateBulkIssueRequest req) {
        String actor = currentUserResolver.resolve();
        Map<String, String> branding = loadBrandingMap();
        List<CertificateBulkIssueResponse.ItemResult> results = new ArrayList<>();
        List<Long> issuedIds = new ArrayList<>();
        int issuedCount = 0;

        for (Long studentId : req.studentIds()) {
            CertificateBulkIssueResponse.ItemResult item = requiresNewTx.execute(status -> {
                Student student = studentRepository.findById(studentId).orElse(null);
                if (student == null) {
                    return new CertificateBulkIssueResponse.ItemResult(studentId, "Unknown", false, null, null, "Student not found");
                }
                try {
                    if (certificateRepository.existsByStudentIdAndCertificateTypeAndStatus(
                            student.getId(), req.certificateType(), CertificateStatus.ISSUED)) {
                        return new CertificateBulkIssueResponse.ItemResult(
                            studentId, student.getFullName(), false, null, null, "Already issued");
                    }
                    CertificateClearanceService.ResolvedDate startRes = clearanceService.resolveCourseStartDate(student);
                    validateBaseIssuancePreconditions(student, req.certificateType(), branding,
                        startRes.date(), req.dateOfLeaving(), req.issueDate());

                    CertificateClearanceSummary clearance = evaluateClearanceForType(student, req.certificateType());
                    if (!clearance.cleared()) {
                        return new CertificateBulkIssueResponse.ItemResult(
                            studentId, student.getFullName(), false, null, null,
                            "Pending clearance: " + String.join("; ", clearance.blockers()));
                    }

                    StudentCertificate saved = persistNewCertificateVersion(
                        student, req.certificateType(), branding, null,
                        startRes.date(), startRes.source(), req.dateOfLeaving(), req.issueDate(),
                        req.conductAndCharacter(), req.reasonForLeaving(), req.promotionQualification(),
                        false, null, null,
                        clearance, null, null, null,
                        null, null, null, null, actor);

                    autoClosePendingClearanceOverrides(student.getId(), req.certificateType(), actor);

                    auditLogService.record(actor, "CERTIFICATE_BULK_ISSUED", "StudentCertificate",
                        String.valueOf(saved.getId()),
                        "Bulk issued " + saved.getCertificateType() + " " + saved.getCertificateNumber()
                        + " for student " + student.getId());

                    return new CertificateBulkIssueResponse.ItemResult(
                        studentId, student.getFullName(), true, saved.getId(), saved.getCertificateNumber(), null);
                } catch (Exception ex) {
                    status.setRollbackOnly();
                    return new CertificateBulkIssueResponse.ItemResult(
                        studentId, student.getFullName(), false, null, null, ex.getMessage());
                }
            });

            if (item != null) {
                results.add(item);
                if (item.issued() && item.certificateId() != null) {
                    issuedCount++;
                    issuedIds.add(item.certificateId());
                }
            }
        }

        return new CertificateBulkIssueResponse(
            req.studentIds().size(),
            issuedCount,
            req.studentIds().size() - issuedCount,
            issuedIds,
            results
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Core Persistence + MinIO Atomicity Helper
    // ─────────────────────────────────────────────────────────────────────────

    private StudentCertificate persistNewCertificateVersion(
            Student student,
            CertificateType type,
            Map<String, String> branding,
            StudentCertificate previousCert,
            LocalDate courseStartDate,
            String courseStartDateSource,
            LocalDate dateOfLeaving,
            LocalDate issueDate,
            String conduct,
            String reasonForLeaving,
            String promotionQualification,
            boolean dateOverridden,
            String dateOverrideReason,
            String dateOverriddenBy,
            CertificateClearanceSummary clearance,
            String clearanceOverrideReason,
            String clearanceRequestedBy,
            String clearanceApprovedBy,
            String reissueReason,
            String reissueRequestedBy,
            String reissueApprovedBy,
            Long approvalRequestId,
            String actor) {

        Course course = clearanceService.resolveCourse(student);
        if (course == null) {
            throw new IllegalStateException("Student is not assigned to a Course");
        }
        int nextVersion = certificateRepository.findMaxVersionByStudentIdAndType(student.getId(), type) + 1;
        String identifier = resolveEffectiveIdentifier(student, type);
        String certNumber = clearanceService.buildCertificateNumber(
            branding.get("college.short_code"),
            course.getCertificateCode(),
            type,
            dateOfLeaving,
            identifier);

        int durationYears = clearanceService.resolveDurationYears(course, student.getProgram());
        String normalizedConduct = ConductRating.normalizeDisplay(conduct);
        String effectiveReason = isBlank(reasonForLeaving) ? DEFAULT_REASON_FOR_LEAVING : reasonForLeaving.trim().toUpperCase();
        String effectivePromotion = isBlank(promotionQualification) ? DEFAULT_PROMOTION_QUALIFICATION : promotionQualification.trim().toUpperCase();
        String letterheadMode = branding.getOrDefault("college.certificate_letterhead_mode", "FULL_LETTERHEAD");
        int topMarginMm = parseIntOrDefault(branding.get("college.certificate_preprinted_top_margin_mm"), 45);

        CertificateSnapshot snapshot = new CertificateSnapshot(
            branding.getOrDefault("college.name", ""),
            branding.getOrDefault("college.short_code", ""),
            branding.getOrDefault("college.trust_name", ""),
            branding.getOrDefault("college.registration_number", ""),
            branding.getOrDefault("college.govt_approval", ""),
            branding.getOrDefault("college.affiliating_university", ""),
            branding.getOrDefault("college.recognition_details", ""),
            branding.getOrDefault("college.address", ""),
            branding.getOrDefault("college.phone", ""),
            branding.getOrDefault("college.email", ""),
            branding.getOrDefault("college.website", ""),
            letterheadMode,
            topMarginMm,
            type.name(),
            certNumber,
            nextVersion,
            student.getFullName(),
            student.getFatherName(),
            student.getMotherName(),
            student.getGender() != null ? student.getGender().name() : "",
            student.getDateOfBirth(),
            DateToWordsFormatter.formatDateInWords(student.getDateOfBirth()),
            student.getNationality(),
            student.getReligion(),
            student.getCommunityCategory(),
            student.getAdmissionNumber(),
            student.getRollNumber(),
            identifier != null ? identifier : "",
            course.getCertificateFullName(),
            course.getCertificateShortName(),
            course.getCertificateCode(),
            durationYears,
            DateToWordsFormatter.durationYearsToWordsUpper(durationYears),
            DateToWordsFormatter.durationYearsToWordsLower(durationYears),
            courseStartDate,
            dateOfLeaving,
            issueDate,
            effectivePromotion,
            effectiveReason,
            normalizedConduct
        );

        byte[] pdfBytes = pdfGenerator.generatePdf(snapshot, branding.get("college.logo_data"));
        String storageKey = String.format("certificates/%s/%d/%d/v%d_%s.pdf",
            type.getCodeSegment().toLowerCase(), dateOfLeaving.getYear(), student.getId(), nextVersion, UUID.randomUUID());

        // Upload to MinIO before DB commit + register rollback orphan cleanup
        storageService.upload(storageKey, new ByteArrayInputStream(pdfBytes), pdfBytes.length, "application/pdf");
        registerMinioRollbackCleanup(storageKey);

        // Persist Student.leavingDate if unset, or sync when a re-issue explicitly corrects dateOfLeaving (never mutate Student.admissionDate!)
        boolean leavingDateChangedOnReissue = previousCert != null
            && !Objects.equals(dateOfLeaving, previousCert.getDateOfLeaving());
        if (student.getLeavingDate() == null || leavingDateChangedOnReissue) {
            student.setLeavingDate(dateOfLeaving);
            studentRepository.save(student);
        }

        // If previousCert is null (e.g. issuing after CANCELLED), link to latest prior cert in chain
        StudentCertificate linkPrev = previousCert;
        if (linkPrev == null && nextVersion > 1) {
            List<StudentCertificate> prior = certificateRepository
                .findByStudentIdAndCertificateTypeOrderByVersionDesc(student.getId(), type);
            if (!prior.isEmpty()) {
                linkPrev = prior.get(0);
            }
        }

        StudentCertificate entity = new StudentCertificate();
        entity.setStudent(student);
        entity.setCertificateType(type);
        entity.setCertificateNumber(certNumber);
        entity.setVersion(nextVersion);
        entity.setStatus(CertificateStatus.ISSUED);
        entity.setPreviousCertificate(linkPrev);
        entity.setCourseStartDate(courseStartDate);
        entity.setCourseStartDateSource(courseStartDateSource);
        entity.setDateOfLeaving(dateOfLeaving);
        entity.setIssueDate(issueDate);
        entity.setConductAndCharacter(normalizedConduct);
        entity.setReasonForLeaving(effectiveReason);
        entity.setPromotionQualification(effectivePromotion);
        entity.setStorageKey(storageKey);
        entity.setSnapshotJson(toJson(snapshot));
        entity.setDateOverridden(dateOverridden);
        entity.setDateOverrideReason(dateOverrideReason);
        entity.setDateOverriddenBy(dateOverriddenBy);
        entity.setClearancePassed(clearance.cleared());
        entity.setClearanceSummaryJson(toJson(clearance));
        entity.setClearanceOverrideReason(clearanceOverrideReason);
        entity.setClearanceRequestedBy(clearanceRequestedBy);
        entity.setClearanceApprovedBy(clearanceApprovedBy);
        entity.setReissueReason(reissueReason);
        entity.setReissueRequestedBy(reissueRequestedBy);
        entity.setReissueApprovedBy(reissueApprovedBy);
        entity.setApprovalRequestId(approvalRequestId);
        entity.setReprintCount(0);
        entity.setIssuedBy(actor);
        entity.setIssuedAt(Instant.now());

        try {
            return certificateRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException(
                "An active " + type.getDisplayName() + " or certificate number '" + certNumber
                + "' already exists (concurrent issuance detected).");
        }
    }

    private void registerMinioRollbackCleanup(String storageKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        try {
                            storageService.delete(storageKey);
                        } catch (Exception e) {
                            log.warn("Failed to clean up orphaned MinIO certificate PDF '{}': {}", storageKey, e.getMessage());
                        }
                    }
                }
            });
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Validation & Mapping Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private record DateOverrideInfo(boolean overridden, String reason, String overriddenBy, String startSource) {}

    private DateOverrideInfo evaluateAndAuthorizeDateOverride(
            Student student, LocalDate chosenStart, LocalDate chosenLeaving, String overrideReason, String actor) {
        CertificateClearanceService.ResolvedDate startRes = clearanceService.resolveCourseStartDate(student);
        CertificateClearanceService.ResolvedDate leaveRes = clearanceService.resolveDateOfLeaving(student);

        boolean startChanged = startRes.date() != null && !startRes.date().equals(chosenStart);
        boolean leaveChanged = leaveRes.date() != null && !leaveRes.date().equals(chosenLeaving);

        if (startChanged || leaveChanged) {
            if (!permSecurityBean.has("CERTIFICATE_DATE_OVERRIDE")) {
                throw new AccessDeniedException(
                    "Permission CERTIFICATE_DATE_OVERRIDE is required to edit auto-prefilled Course Start Date or Date of Leaving.");
            }
            if (isBlank(overrideReason)) {
                throw new IllegalArgumentException(
                    "A reason is mandatory when overriding auto-prefilled Course Start Date or Date of Leaving.");
            }
            return new DateOverrideInfo(true, overrideReason.trim(), actor, startRes.source());
        }
        return new DateOverrideInfo(false, null, null, startRes.source());
    }

    private void validateBaseIssuancePreconditions(Student student, CertificateType type, Map<String, String> branding,
                                                   LocalDate startDate, LocalDate leavingDate, LocalDate issueDate) {
        List<String> profileIssues = clearanceService.validateProfileCompleteness(student, type, branding);
        if (!profileIssues.isEmpty()) {
            throw new IllegalStateException("Cannot issue certificate: " + String.join("; ", profileIssues));
        }
        if (startDate == null || leavingDate == null || issueDate == null) {
            throw new IllegalArgumentException("Course start date, date of leaving, and issue date are all required.");
        }
        if (leavingDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Date of leaving cannot be earlier than course start date.");
        }
    }

    private boolean hasDuesIncreased(String snapshotJson, CertificateClearanceSummary live) {
        if (isBlank(snapshotJson) || live == null) {
            return false;
        }
        try {
            CertificateClearanceSummary prev = objectMapper.readValue(snapshotJson, CertificateClearanceSummary.class);
            boolean finIncreased = live.totalFinancialDue().compareTo(prev.totalFinancialDue()) > 0;
            boolean libIncreased = live.activeLibraryIssueCount() > prev.activeLibraryIssueCount();
            boolean hostelAdded = live.activeHostelAllocation() && !prev.activeHostelAllocation();
            return finIncreased || libIncreased || hostelAdded;
        } catch (Exception e) {
            return false;
        }
    }

    private List<CertificateApprovalRequestResponse.FieldDiff> buildReissueDiff(CertificateApprovalRequest req) {
        if (req.getRequestType() != CertificateApprovalRequestType.EDITED_REISSUE
                || req.getTargetCertificate() == null) {
            return List.of();
        }
        try {
            StudentCertificate target = req.getTargetCertificate();
            CertificateReissueRequest proposed = fromJson(req.getProposedPayloadJson(), CertificateReissueRequest.class);
            List<CertificateApprovalRequestResponse.FieldDiff> diffs = new ArrayList<>();
            addDiffIfChanged(diffs, "Course Start Date", String.valueOf(target.getCourseStartDate()), String.valueOf(proposed.courseStartDate()));
            addDiffIfChanged(diffs, "Date of Leaving", String.valueOf(target.getDateOfLeaving()), String.valueOf(proposed.dateOfLeaving()));
            addDiffIfChanged(diffs, "Issue Date", String.valueOf(target.getIssueDate()), String.valueOf(proposed.issueDate()));
            addDiffIfChanged(diffs, "Conduct", target.getConductAndCharacter(), ConductRating.normalizeDisplay(proposed.conductAndCharacter()));
            addDiffIfChanged(diffs, "Reason for Leaving", target.getReasonForLeaving(),
                isBlank(proposed.reasonForLeaving()) ? DEFAULT_REASON_FOR_LEAVING : proposed.reasonForLeaving().trim().toUpperCase());
            addDiffIfChanged(diffs, "Qualified for Promotion", target.getPromotionQualification(),
                isBlank(proposed.promotionQualification()) ? DEFAULT_PROMOTION_QUALIFICATION : proposed.promotionQualification().trim().toUpperCase());

            // Also show any master Student profile changes refreshed since v1 snapshot
            if (!isBlank(target.getSnapshotJson())) {
                CertificateSnapshot oldSnap = objectMapper.readValue(target.getSnapshotJson(), CertificateSnapshot.class);
                Student s = req.getStudent();
                addDiffIfChanged(diffs, "Student Name (Profile)", oldSnap.studentFullName(), s.getFullName());
                addDiffIfChanged(diffs, "Father's Name (Profile)", oldSnap.fatherName(), s.getFatherName());
                addDiffIfChanged(diffs, "Mother's Name (Profile)", oldSnap.motherName(), s.getMotherName());
                addDiffIfChanged(diffs, "Date of Birth (Profile)", String.valueOf(oldSnap.dateOfBirth()), String.valueOf(s.getDateOfBirth()));
                addDiffIfChanged(diffs, "Roll No (Profile)", oldSnap.rollNumber(), s.getRollNumber());
                addDiffIfChanged(diffs, "Register No (Profile)", oldSnap.universityRegistrationNumber(), s.getUniversityRegistrationNumber());
            }
            return diffs;
        } catch (Exception e) {
            return List.of();
        }
    }

    private void addDiffIfChanged(List<CertificateApprovalRequestResponse.FieldDiff> diffs,
                                  String label, String oldVal, String newVal) {
        String a = oldVal == null ? "" : oldVal.trim();
        String b = newVal == null ? "" : newVal.trim();
        if (!a.equals(b)) {
            diffs.add(new CertificateApprovalRequestResponse.FieldDiff(label, a, b));
        }
    }

    private Specification<StudentCertificate> buildSpec(String search, CertificateType type,
                                                        CertificateStatus status, Long courseId, Long cohortId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (type != null) {
                predicates.add(cb.equal(root.get("certificateType"), type));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (courseId != null) {
                var stuJoin = root.join("student", JoinType.INNER);
                var courseJoin = stuJoin.join("course", JoinType.LEFT);
                var cohortJoin = stuJoin.join("cohort", JoinType.LEFT);
                var cohortCourseJoin = cohortJoin.join("course", JoinType.LEFT);
                predicates.add(cb.or(
                    cb.equal(courseJoin.get("id"), courseId),
                    cb.and(cb.isNull(stuJoin.get("course")), cb.equal(cohortCourseJoin.get("id"), courseId))
                ));
            }
            if (cohortId != null) {
                predicates.add(cb.equal(root.join("student", JoinType.INNER).join("cohort", JoinType.LEFT).get("id"), cohortId));
            }
            if (!isBlank(search)) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                var stu = root.join("student", JoinType.INNER);
                var fullNameExpr = cb.lower(
                    cb.concat(
                        cb.concat(cb.coalesce(stu.get("firstName"), ""), " "),
                        cb.coalesce(stu.get("lastName"), "")
                    )
                );
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("certificateNumber")), pattern),
                    cb.like(cb.lower(stu.get("firstName")), pattern),
                    cb.like(cb.lower(stu.get("lastName")), pattern),
                    cb.like(fullNameExpr, pattern),
                    cb.like(cb.lower(stu.get("admissionNumber")), pattern),
                    cb.like(cb.lower(stu.get("universityRegistrationNumber")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private Student loadStudent(Long studentId) {
        return studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));
    }

    private Map<String, String> loadBrandingMap() {
        Map<String, String> map = new HashMap<>();
        for (SystemConfiguration cfg : systemConfigurationRepository.findByCategory("BRANDING")) {
            if (BRANDING_KEYS.contains(cfg.getConfigKey()) && cfg.getConfigValue() != null) {
                map.put(cfg.getConfigKey(), cfg.getConfigValue());
            }
        }
        return map;
    }

    private CertificateResponse toResponse(StudentCertificate c) {
        Student s = c.getStudent();
        Course resolvedCourse = s != null ? clearanceService.resolveCourse(s) : null;
        return new CertificateResponse(
            c.getId(),
            s != null ? s.getId() : null,
            s != null ? s.getFullName() : null,
            s != null ? s.getAdmissionNumber() : null,
            s != null ? s.getUniversityRegistrationNumber() : null,
            resolvedCourse != null ? resolvedCourse.getName() : null,
            s != null && s.getCohort() != null ? s.getCohort().getDisplayName() : null,
            c.getCertificateType(),
            c.getCertificateNumber(),
            c.getVersion() != null ? c.getVersion() : 1,
            c.getStatus(),
            c.getPreviousCertificate() != null ? c.getPreviousCertificate().getId() : null,
            c.getCourseStartDate(),
            c.getCourseStartDateSource(),
            c.getDateOfLeaving(),
            c.getIssueDate(),
            c.getConductAndCharacter(),
            c.getReasonForLeaving(),
            c.getPromotionQualification(),
            c.isDateOverridden(),
            c.getDateOverrideReason(),
            c.getDateOverriddenBy(),
            c.isClearancePassed(),
            c.getClearanceOverrideReason(),
            c.getClearanceRequestedBy(),
            c.getClearanceApprovedBy(),
            c.getReissueReason(),
            c.getReissueRequestedBy(),
            c.getReissueApprovedBy(),
            c.getFirstPrintedBy(),
            c.getFirstPrintedAt(),
            c.getReprintCount() != null ? c.getReprintCount() : 0,
            c.getLastReprintedBy(),
            c.getLastReprintedAt(),
            c.getIssuedBy(),
            c.getIssuedAt(),
            c.getSupersededBy(),
            c.getSupersededAt(),
            c.getCancelledBy(),
            c.getCancelledAt(),
            c.getCancellationReason()
        );
    }

    private CertificateApprovalRequestResponse toApprovalResponse(CertificateApprovalRequest r) {
        Student s = r.getStudent();
        CertificateClearanceSummary liveClearance = null;
        boolean duesIncreased = false;
        if (r.getStatus() == CertificateApprovalStatus.PENDING
                && r.getRequestType() == CertificateApprovalRequestType.CLEARANCE_OVERRIDE
                && s != null) {
            liveClearance = evaluateClearanceForType(s, r.getCertificateType());
            duesIncreased = hasDuesIncreased(r.getClearanceSnapshotJson(), liveClearance);
        }
        Course resolvedCourse = s != null ? clearanceService.resolveCourse(s) : null;
        return new CertificateApprovalRequestResponse(
            r.getId(),
            r.getRequestType(),
            r.getStatus(),
            s != null ? s.getId() : null,
            s != null ? s.getFullName() : null,
            s != null ? s.getAdmissionNumber() : null,
            s != null ? s.getUniversityRegistrationNumber() : null,
            resolvedCourse != null ? resolvedCourse.getName() : null,
            s != null && s.getCohort() != null ? s.getCohort().getDisplayName() : null,
            r.getCertificateType(),
            r.getTargetCertificate() != null ? r.getTargetCertificate().getId() : null,
            r.getTargetCertificate() != null ? r.getTargetCertificate().getCertificateNumber() : null,
            r.getProposedPayloadJson(),
            r.getClearanceSnapshotJson(),
            liveClearance,
            duesIncreased,
            buildReissueDiff(r),
            r.getRequestReason(),
            r.getRequestedBy(),
            r.getRequestedAt(),
            r.getReviewedBy(),
            r.getReviewedAt(),
            r.getReviewRemarks(),
            r.getResultingCertificate() != null ? r.getResultingCertificate().getId() : null,
            r.getResultingCertificate() != null ? r.getResultingCertificate().getCertificateNumber() : null
        );
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize JSON: " + e.getMessage(), e);
        }
    }

    private <T> T fromJson(String json, Class<T> clazz) {
        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize JSON: " + e.getMessage(), e);
        }
    }

    private static int parseIntOrDefault(String val, int fallback) {
        if (isBlank(val)) return fallback;
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String trimOrNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private CertificateClearanceSummary evaluateClearanceForType(Student student, CertificateType type) {
        CertificateClearanceSummary clearance = type != null
            ? clearanceService.evaluateClearance(student, type)
            : null;
        return clearance != null ? clearance : clearanceService.evaluateClearance(student);
    }

    private String resolveEffectiveIdentifier(Student student, CertificateType type) {
        String resolved = clearanceService.resolveCertificateIdentifier(student, type);
        if (!isBlank(resolved)) {
            return resolved.trim();
        }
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

    private void autoClosePendingClearanceOverrides(Long studentId, CertificateType type, String actor) {
        List<CertificateApprovalRequest> pending = approvalRequestRepository
            .findByStudentIdAndStatus(studentId, CertificateApprovalStatus.PENDING);
        if (pending == null || pending.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        for (CertificateApprovalRequest req : pending) {
            if (req.getCertificateType() == type
                    && req.getRequestType() == CertificateApprovalRequestType.CLEARANCE_OVERRIDE) {
                req.setStatus(CertificateApprovalStatus.CANCELLED);
                req.setReviewedBy(actor);
                req.setReviewedAt(now);
                req.setReviewRemarks("Auto-closed: certificate issued directly");
                approvalRequestRepository.save(req);
            }
        }
    }

    private Pageable sanitizePageable(Pageable pageable, Set<String> allowedProperties, Sort defaultSort) {
        int clampedSize = Math.min(Math.max(pageable.getPageSize(), 1), 100);
        Sort safeSort = sanitizeSort(pageable.getSort(), allowedProperties, defaultSort);
        return PageRequest.of(Math.max(pageable.getPageNumber(), 0), clampedSize, safeSort);
    }

    private Sort sanitizeSort(Sort sort, Set<String> allowedProperties, Sort defaultSort) {
        if (sort == null || sort.isUnsorted()) {
            return defaultSort;
        }
        List<Sort.Order> validOrders = sort.stream()
            .filter(o -> allowedProperties.contains(o.getProperty()))
            .map(o -> new Sort.Order(o.getDirection(), o.getProperty()))
            .toList();
        return validOrders.isEmpty() ? defaultSort : Sort.by(validOrders);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
