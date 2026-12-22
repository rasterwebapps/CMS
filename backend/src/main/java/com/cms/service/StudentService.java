package com.cms.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.repository.StudentSpecification;

import com.cms.dto.AddressRequest;
import com.cms.dto.AdmissionCategoryHistoryRecord;
import com.cms.dto.BoardingStatusSwitchAnalysis;
import com.cms.dto.BoardingStatusSwitchRecord;
import com.cms.dto.BoardingStatusSwitchRequest;
import com.cms.dto.BulkRollNumberItem;
import com.cms.dto.ProgramTransferAnalysis;
import com.cms.dto.ProgramTransferDocumentInfo;
import com.cms.dto.ProgramTransferRecord;
import com.cms.dto.ProgramTransferRequest;
import com.cms.dto.StudentRequest;
import com.cms.dto.StudentResponse;
import com.cms.dto.TermFeeRow;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.Address;
import com.cms.model.Admission;
import com.cms.model.Course;
import com.cms.model.Speciality;
import com.cms.model.EnquiryDocument;
import com.cms.model.EnquiryDocumentHistory;
import com.cms.model.Program;
import com.cms.model.Student;
import com.cms.model.StudentAdmissionCategoryHistory;
import com.cms.model.StudentBoardingStatusSwitch;
import com.cms.model.StudentProgramTransfer;
import com.cms.model.StudentTermEnrollment;
import com.cms.model.TermBillingSchedule;
import com.cms.model.FeeDemand;
import com.cms.model.enums.AdmissionCategory;
import com.cms.model.enums.DemandStatus;
import com.cms.model.enums.CertificateStatus;
import com.cms.model.enums.DocumentType;
import com.cms.model.enums.DocumentVerificationStatus;
import com.cms.model.enums.EnrollmentStatus;
import com.cms.model.enums.RoomAllocationStatus;
import com.cms.model.enums.StudentStatus;
import com.cms.model.enums.StudentType;
import com.cms.repository.AdmissionRepository;
import com.cms.repository.CourseRepository;
import com.cms.repository.SpecialityRepository;
import com.cms.repository.EnquiryDocumentHistoryRepository;
import com.cms.repository.EnquiryDocumentRepository;
import com.cms.repository.FeeDemandRepository;
import com.cms.repository.ProgramRepository;
import com.cms.repository.LibraryIssueRepository;
import com.cms.repository.RoomAllocationRepository;
import com.cms.repository.StudentAdmissionCategoryHistoryRepository;
import com.cms.repository.StudentBoardingStatusSwitchRepository;
import com.cms.repository.StudentCertificateRepository;
import com.cms.repository.StudentProgramTransferRepository;
import com.cms.repository.StudentRepository;
import com.cms.repository.StudentTermEnrollmentRepository;
import com.cms.repository.TermBillingScheduleRepository;
import com.cms.util.CurrentUserResolver;
import com.cms.model.enums.IssueStatus;
import java.time.LocalDate;

@Service
@Transactional(readOnly = true)
public class StudentService {

    private final StudentRepository studentRepository;
    private final ProgramRepository programRepository;
    private final CourseRepository courseRepository;
    private final SpecialityRepository specialityRepository;
    private final AdmissionRepository admissionRepository;
    private final EnquiryDocumentRepository enquiryDocumentRepository;
    private final EnquiryDocumentHistoryRepository documentHistoryRepository;
    private final StudentProgramTransferRepository transferRepository;
    private final FeeDemandRepository feeDemandRepository;
    private final LibraryIssueRepository libraryIssueRepository;
    private final CurrentUserResolver currentUserResolver;
    private final RoomAllocationRepository roomAllocationRepository;
    private final StudentBoardingStatusSwitchRepository boardingStatusSwitchRepository;
    private final FeeDemandService feeDemandService;
    private final StudentTermEnrollmentRepository studentTermEnrollmentRepository;
    private final TermBillingScheduleRepository termBillingScheduleRepository;
    private final FeeFinalizationService feeFinalizationService;
    private final StudentAdmissionCategoryHistoryRepository admissionCategoryHistoryRepository;
    private final AuditLogService auditLogService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private StudentCertificateRepository studentCertificateRepository;

    private static final List<IssueStatus> ACTIVE_ISSUE_STATUSES =
        List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE);

    public StudentService(StudentRepository studentRepository, ProgramRepository programRepository,
                          CourseRepository courseRepository, SpecialityRepository specialityRepository,
                          AdmissionRepository admissionRepository,
                          EnquiryDocumentRepository enquiryDocumentRepository,
                          EnquiryDocumentHistoryRepository documentHistoryRepository,
                          StudentProgramTransferRepository transferRepository,
                          FeeDemandRepository feeDemandRepository,
                          LibraryIssueRepository libraryIssueRepository,
                          CurrentUserResolver currentUserResolver,
                          RoomAllocationRepository roomAllocationRepository,
                          StudentBoardingStatusSwitchRepository boardingStatusSwitchRepository,
                          FeeDemandService feeDemandService,
                          StudentTermEnrollmentRepository studentTermEnrollmentRepository,
                          TermBillingScheduleRepository termBillingScheduleRepository,
                          FeeFinalizationService feeFinalizationService,
                          StudentAdmissionCategoryHistoryRepository admissionCategoryHistoryRepository,
                          AuditLogService auditLogService) {
        this.studentRepository = studentRepository;
        this.programRepository = programRepository;
        this.courseRepository = courseRepository;
        this.specialityRepository = specialityRepository;
        this.admissionRepository = admissionRepository;
        this.enquiryDocumentRepository = enquiryDocumentRepository;
        this.documentHistoryRepository = documentHistoryRepository;
        this.transferRepository = transferRepository;
        this.feeDemandRepository = feeDemandRepository;
        this.libraryIssueRepository = libraryIssueRepository;
        this.currentUserResolver = currentUserResolver;
        this.roomAllocationRepository = roomAllocationRepository;
        this.boardingStatusSwitchRepository = boardingStatusSwitchRepository;
        this.feeDemandService = feeDemandService;
        this.studentTermEnrollmentRepository = studentTermEnrollmentRepository;
        this.termBillingScheduleRepository = termBillingScheduleRepository;
        this.feeFinalizationService = feeFinalizationService;
        this.admissionCategoryHistoryRepository = admissionCategoryHistoryRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public StudentResponse create(StudentRequest request) {
        Program program = programRepository.findById(request.programId())
            .orElseThrow(() -> new ResourceNotFoundException("Program not found with id: " + request.programId()));

        StudentStatus status = request.status() != null ? request.status() : StudentStatus.ACTIVE;

        Student student = new Student(
            request.rollNumber(),
            request.firstName(),
            request.lastName(),
            request.email(),
            program,
            request.yearOfStudy(),
            request.admissionDate(),
            status
        );

        student.setPhone(request.phone());
        // University identification numbers
        student.setUniversityRegistrationNumber(request.universityRegistrationNumber());
        student.setUmisNumber(request.umisNumber());
        // Course and specialization speciality
        if (request.courseId() != null) {
            Course course = courseRepository.findById(request.courseId())
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + request.courseId()));
            student.setCourse(course);
        }
        if (request.specialityId() != null) {
            Speciality speciality = specialityRepository.findById(request.specialityId())
                .orElseThrow(() -> new ResourceNotFoundException("Speciality not found with id: " + request.specialityId()));
            student.setSpeciality(speciality);
        }

        student.setLabBatch(request.labBatch());
        validateEnquiryAdmissionCategory(request.admissionCategory());
        student.setAdmissionCategory(request.admissionCategory());
        student.setFinalAdmissionCategory(
            request.finalAdmissionCategory() != null
                ? request.finalAdmissionCategory()
                : request.admissionCategory()
        );

        // Personal information
        student.setDateOfBirth(request.dateOfBirth());
        student.setGender(request.gender());
        student.setAadharNumber(request.aadharNumber());

        // Demographics
        student.setNationality(request.nationality());
        student.setReligion(request.religion());
        student.setCommunityCategory(request.communityCategory());
        student.setCaste(request.caste());
        student.setBloodGroup(request.bloodGroup());
        student.setPhysicalDisability(Boolean.TRUE.equals(request.physicalDisability()));

        // Family information
        student.setFatherName(request.fatherName());
        student.setFatherPhone(request.fatherPhone());
        student.setFatherEmail(request.fatherEmail());
        student.setMotherName(request.motherName());
        student.setMotherPhone(request.motherPhone());
        student.setMotherEmail(request.motherEmail());
        student.setParentMobile(request.parentMobile());
        student.setFirstGraduate(Boolean.TRUE.equals(request.isFirstGraduate()));
        student.setFatherEducation(request.fatherEducation());
        student.setMotherEducation(request.motherEducation());

        // Address
        if (request.address() != null) {
            student.setAddress(toAddress(request.address()));
        }

        // Bank details
        student.setBankAccountHolder(request.bankAccountHolder());
        student.setBankAccountNumber(request.bankAccountNumber());
        student.setBankIfscCode(request.bankIfscCode());
        student.setBankBranch(request.bankBranch());
        student.setBankName(request.bankName());
        student.setBankAccountType(request.bankAccountType());

        Student saved = studentRepository.save(student);
        return toResponse(saved);
    }

    public List<StudentResponse> findAll() {
        List<Student> students = studentRepository.findAll();
        return enrichAndMap(students);
    }

    /** Explorer: filter by academicYearId and/or feeStatus. Null params = no filter. */
    public List<StudentResponse> findExplorer(Long academicYearId, String feeStatus) {
        List<Student> students = academicYearId != null
            ? studentRepository.findByCohortAdmissionAcademicYearId(academicYearId)
            : studentRepository.findAll();
        List<StudentResponse> responses = enrichAndMap(students);
        if (feeStatus != null && !feeStatus.isBlank()) {
            responses = responses.stream()
                .filter(r -> feeStatus.equalsIgnoreCase(r.feeStatus()))
                .toList();
        }
        return responses;
    }

    /** Unbounded export: same spec as paginated explorer, returns all matching rows. */
    public List<StudentResponse> findExplorerAll(Long programId, Long courseId, Long academicYearId,
            String status, String studentType, String search, Sort sort) {
        Specification<Student> spec = Specification.where(null);
        if (programId != null)                              spec = spec.and(StudentSpecification.byProgramId(programId));
        if (courseId != null)                               spec = spec.and(StudentSpecification.byCourseId(courseId));
        if (academicYearId != null)                         spec = spec.and(StudentSpecification.byAcademicYearId(academicYearId));
        if (status != null && !status.isBlank())            spec = spec.and(StudentSpecification.byStatus(status));
        if (studentType != null && !studentType.isBlank())  spec = spec.and(StudentSpecification.byStudentType(studentType));
        if (search != null && search.length() >= 3)         spec = spec.and(StudentSpecification.bySearch(search));
        return enrichAndMap(studentRepository.findAll(spec, sort));
    }

    /** Paginated explorer: server-side filtering + 3-query fetch pattern. */
    public Page<StudentResponse> findExplorer(
            Long programId, Long courseId, Long academicYearId,
            String status, String studentType, String search,
            Pageable pageable) {

        Specification<Student> spec = Specification.where(null);
        if (programId != null)                              spec = spec.and(StudentSpecification.byProgramId(programId));
        if (courseId != null)                               spec = spec.and(StudentSpecification.byCourseId(courseId));
        if (academicYearId != null)                         spec = spec.and(StudentSpecification.byAcademicYearId(academicYearId));
        if (status != null && !status.isBlank())            spec = spec.and(StudentSpecification.byStatus(status));
        if (studentType != null && !studentType.isBlank())  spec = spec.and(StudentSpecification.byStudentType(studentType));
        if (search != null && search.length() >= 3)         spec = spec.and(StudentSpecification.bySearch(search));

        return fetchPage(spec, pageable);
    }

    /**
     * Paginated fetch against an arbitrary, caller-built {@link Specification}, using the same
     * 3-query fetch pattern as {@link #findExplorer}. Used by the AI-assisted search feature,
     * whose filters are composed dynamically from a validated {@code SearchIntent} rather than
     * a fixed set of parameters -- see {@code com.cms.ai.StudentSearchIntentTranslator}.
     */
    public Page<StudentResponse> findBySpecification(Specification<Student> spec, Pageable pageable) {
        return fetchPage(spec, pageable);
    }

    private Page<StudentResponse> fetchPage(Specification<Student> spec, Pageable pageable) {
        // Step 1: Lightweight ID + count query via spec
        Page<Student> idPage = studentRepository.findAll(spec, pageable);
        if (idPage.isEmpty()) return idPage.map(s -> toResponseWithExtras(s, null, null, null, false));

        // Step 2: Fetch full entity graph for this page's IDs
        List<Long> ids = idPage.getContent().stream().map(Student::getId).toList();
        Map<Long, Student> byId = studentRepository.findByIdInWithRelations(ids)
            .stream().collect(Collectors.toMap(Student::getId, s -> s));
        List<Student> orderedPage = ids.stream().map(byId::get).filter(Objects::nonNull).toList();

        // Step 3: Bulk fee status + bulk admission academic year (for students without cohort)
        Collection<Long> studentIds = orderedPage.stream().map(Student::getId).toList();
        Map<Long, String> feeStatusMap = computeFeeStatusMap(studentIds);
        Map<Long, Admission> admissionMap = admissionRepository.findByStudentIdInFetchJoiningYear(studentIds)
            .stream().collect(Collectors.toMap(a -> a.getStudent().getId(), a -> a, (a, b) -> a));
        Set<Long> rawTermGtOne = studentTermEnrollmentRepository.findStudentIdsWithTermGreaterThanOne(studentIds);
        Set<Long> termGtOneIds = rawTermGtOne != null ? rawTermGtOne : Set.of();

        List<StudentResponse> content = orderedPage.stream()
            .map(s -> {
                String fs = feeStatusMap.getOrDefault(s.getId(), "NOT_ASSIGNED");
                Admission adm = admissionMap.get(s.getId());
                Long fallbackAyId = (adm != null && adm.getJoiningAcademicYear() != null)
                    ? adm.getJoiningAcademicYear().getId() : null;
                String fallbackAyName = (adm != null && adm.getJoiningAcademicYear() != null)
                    ? adm.getJoiningAcademicYear().getName() : null;
                boolean canEditFinal = s.getYearOfStudy() != null
                    && s.getYearOfStudy() == 1
                    && !termGtOneIds.contains(s.getId());
                return toResponseWithExtras(s, fs, fallbackAyId, fallbackAyName, canEditFinal);
            })
            .toList();

        return new PageImpl<>(content, pageable, idPage.getTotalElements());
    }

    /** Load demands and admission academic years in bulk, then map to response. */
    private List<StudentResponse> enrichAndMap(List<Student> students) {
        if (students.isEmpty()) return List.of();
        Collection<Long> ids = students.stream().map(Student::getId).toList();
        Map<Long, String> feeStatusByStudent = computeFeeStatusMap(ids);
        // Bulk-fetch admissions so we can derive academic year for students without a cohort
        Map<Long, Admission> admissionByStudent = admissionRepository.findByStudentIdInFetchJoiningYear(ids)
            .stream().collect(Collectors.toMap(a -> a.getStudent().getId(), a -> a, (a, b) -> a));
        Set<Long> rawTermGtOne = studentTermEnrollmentRepository.findStudentIdsWithTermGreaterThanOne(ids);
        Set<Long> termGtOneIds = rawTermGtOne != null ? rawTermGtOne : Set.of();
        return students.stream()
            .map(s -> {
                String fs = feeStatusByStudent.getOrDefault(s.getId(), "NOT_ASSIGNED");
                Admission adm = admissionByStudent.get(s.getId());
                Long fallbackAyId = (adm != null && adm.getJoiningAcademicYear() != null)
                    ? adm.getJoiningAcademicYear().getId() : null;
                String fallbackAyName = (adm != null && adm.getJoiningAcademicYear() != null)
                    ? adm.getJoiningAcademicYear().getName() : null;
                boolean canEditFinal = s.getYearOfStudy() != null
                    && s.getYearOfStudy() == 1
                    && !termGtOneIds.contains(s.getId());
                return toResponseWithExtras(s, fs, fallbackAyId, fallbackAyName, canEditFinal);
            })
            .toList();
    }

    /** Bulk compute fee status for a set of student IDs. Returns "PAID", "PARTIAL", "UNPAID", "NOT_ASSIGNED". */
    private Map<Long, String> computeFeeStatusMap(Collection<Long> studentIds) {
        List<FeeDemand> demands = feeDemandRepository.findByStudentIdIn(studentIds);
        Map<Long, List<DemandStatus>> byStudent = new HashMap<>();
        for (FeeDemand d : demands) {
            Long sid = d.getStudentTermEnrollment().getStudent().getId();
            byStudent.computeIfAbsent(sid, k -> new ArrayList<>()).add(d.getStatus());
        }
        Map<Long, String> result = new HashMap<>();
        for (Map.Entry<Long, List<DemandStatus>> entry : byStudent.entrySet()) {
            result.put(entry.getKey(), aggregateFeeStatus(entry.getValue()));
        }
        return result;
    }

    private String aggregateFeeStatus(List<DemandStatus> statuses) {
        if (statuses.isEmpty()) return "NOT_ASSIGNED";
        boolean allPaidOrWaived = statuses.stream().allMatch(s -> s == DemandStatus.PAID || s == DemandStatus.WAIVED);
        if (allPaidOrWaived) return "PAID";
        boolean anyPartial = statuses.stream().anyMatch(s -> s == DemandStatus.PARTIAL);
        if (anyPartial) return "PARTIAL";
        return "UNPAID";
    }

    public StudentResponse findById(Long id) {
        Student student = studentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + id));
        return toResponse(student);
    }

    public StudentResponse findByRollNumber(String rollNumber) {
        Student student = studentRepository.findByRollNumber(rollNumber)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with roll number: " + rollNumber));
        return toResponse(student);
    }

    public List<StudentResponse> findByProgramId(Long programId) {
        if (!programRepository.existsById(programId)) {
            throw new ResourceNotFoundException("Program not found with id: " + programId);
        }
        return studentRepository.findByProgramId(programId).stream()
            .map(this::toResponse)
            .toList();
    }

    public List<StudentResponse> findByStatus(StudentStatus status) {
        return studentRepository.findByStatus(status).stream()
            .map(this::toResponse)
            .toList();
    }

    public List<StudentResponse> findByLabBatch(String labBatch) {
        return studentRepository.findByLabBatch(labBatch).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public StudentResponse update(Long id, StudentRequest request) {
        Student student = studentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + id));

        Program program = programRepository.findById(request.programId())
            .orElseThrow(() -> new ResourceNotFoundException("Program not found with id: " + request.programId()));

        // Only update rollNumber if provided (non-null) to avoid accidentally clearing it
        if (request.rollNumber() != null) {
            student.setRollNumber(request.rollNumber());
        }
        student.setFirstName(request.firstName());
        student.setLastName(request.lastName());
        student.setEmail(request.email());
        student.setPhone(request.phone());
        student.setProgram(program);
        // University identification numbers
        student.setUniversityRegistrationNumber(request.universityRegistrationNumber());
        student.setUmisNumber(request.umisNumber());
        // Course and specialization speciality
        if (request.courseId() != null) {
            Course course = courseRepository.findById(request.courseId())
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + request.courseId()));
            student.setCourse(course);
        } else {
            student.setCourse(null);
        }
        if (request.specialityId() != null) {
            Speciality speciality = specialityRepository.findById(request.specialityId())
                .orElseThrow(() -> new ResourceNotFoundException("Speciality not found with id: " + request.specialityId()));
            student.setSpeciality(speciality);
        } else {
            student.setSpeciality(null);
        }

        // Admission Category (Enquiry) is locked once recorded on the student.
        if (student.getAdmissionCategory() != null) {
            if (request.admissionCategory() != null
                && request.admissionCategory() != student.getAdmissionCategory()) {
                throw new IllegalStateException(
                    "Admission Category (Enquiry) cannot be modified after student creation.");
            }
        } else if (request.admissionCategory() != null) {
            validateEnquiryAdmissionCategory(request.admissionCategory());
            student.setAdmissionCategory(request.admissionCategory());
        }

        // Admission Category (Final): strictly editable only for 1st-term / 1st-semester students,
        // and requires a mandatory reason + audit trail whenever changed.
        AdmissionCategory oldFinal = student.getFinalAdmissionCategory() != null
            ? student.getFinalAdmissionCategory()
            : student.getAdmissionCategory();
        AdmissionCategory newFinal = request.finalAdmissionCategory() != null
            ? request.finalAdmissionCategory()
            : oldFinal;
        StudentAdmissionCategoryHistory pendingCategoryHistory = null;

        if (oldFinal != newFinal) {
            if (oldFinal == null && newFinal == student.getAdmissionCategory()) {
                student.setFinalAdmissionCategory(newFinal);
            } else {
                if (!isFirstTermStudent(student)
                    || (request.yearOfStudy() != null && request.yearOfStudy() != 1)) {
                    throw new IllegalStateException(
                        "Admission Category (Final) can only be modified for 1st term / 1st semester students.");
                }
                if (request.admissionCategoryChangeReason() == null
                    || request.admissionCategoryChangeReason().isBlank()) {
                    throw new IllegalArgumentException(
                        "Reason is required when changing Admission Category (Final).");
                }
                String trimmedReason = request.admissionCategoryChangeReason().trim();
                AdmissionCategory recordedOld = oldFinal != null
                    ? oldFinal
                    : (student.getAdmissionCategory() != null ? student.getAdmissionCategory() : newFinal);
                student.setFinalAdmissionCategory(newFinal);
                pendingCategoryHistory = buildCategoryHistory(student, recordedOld, newFinal, trimmedReason);
            }
        } else if (student.getFinalAdmissionCategory() == null && oldFinal != null) {
            student.setFinalAdmissionCategory(oldFinal);
        }

        student.setSemester(request.yearOfStudy());
        student.setAdmissionDate(request.admissionDate());
        student.setLabBatch(request.labBatch());

        if (request.status() != null) {
            StudentStatus newStatus = request.status();
            if ((student.getStatus() == StudentStatus.GRADUATED
                        || student.getStatus() == StudentStatus.WITHDRAWN
                        || student.getStatus() == StudentStatus.EXPELLED)
                    && newStatus != student.getStatus()
                    && studentCertificateRepository != null
                    && studentCertificateRepository.existsByStudentIdAndStatus(id, CertificateStatus.ISSUED)) {
                throw new IllegalStateException(
                    "Cannot change student status from " + student.getStatus()
                    + " — student has an active issued Transfer or Course Completion Certificate. Cancel the certificate first.");
            }
            if (newStatus != StudentStatus.ACTIVE && newStatus != StudentStatus.ON_LEAVE) {
                long activeIssues = libraryIssueRepository.countByStudentIdAndStatusIn(id, ACTIVE_ISSUE_STATUSES);
                if (activeIssues > 0) {
                    throw new IllegalStateException(
                        "Cannot change student status to " + newStatus + " — they have " + activeIssues +
                        " library book(s) currently issued. Please return all books first.");
                }
            }
            student.setStatus(newStatus);
        }

        // Personal information
        student.setDateOfBirth(request.dateOfBirth());
        student.setGender(request.gender());
        student.setAadharNumber(request.aadharNumber());

        // Demographics
        student.setNationality(request.nationality());
        student.setReligion(request.religion());
        student.setCommunityCategory(request.communityCategory());
        student.setCaste(request.caste());
        student.setBloodGroup(request.bloodGroup());
        student.setPhysicalDisability(Boolean.TRUE.equals(request.physicalDisability()));

        // Family information
        student.setFatherName(request.fatherName());
        student.setFatherPhone(request.fatherPhone());
        student.setFatherEmail(request.fatherEmail());
        student.setMotherName(request.motherName());
        student.setMotherPhone(request.motherPhone());
        student.setMotherEmail(request.motherEmail());
        student.setParentMobile(request.parentMobile());
        student.setFirstGraduate(Boolean.TRUE.equals(request.isFirstGraduate()));
        student.setFatherEducation(request.fatherEducation());
        student.setMotherEducation(request.motherEducation());

        // Address
        if (request.address() != null) {
            student.setAddress(toAddress(request.address()));
        }

        // Bank details
        student.setBankAccountHolder(request.bankAccountHolder());
        student.setBankAccountNumber(request.bankAccountNumber());
        student.setBankIfscCode(request.bankIfscCode());
        student.setBankBranch(request.bankBranch());
        student.setBankName(request.bankName());
        student.setBankAccountType(request.bankAccountType());

        Student updated = studentRepository.save(student);
        if (pendingCategoryHistory != null) {
            pendingCategoryHistory.setStudent(updated);
            admissionCategoryHistoryRepository.save(pendingCategoryHistory);
            String actor = pendingCategoryHistory.getChangedBy() != null
                ? pendingCategoryHistory.getChangedBy()
                : "system";
            auditLogService.record(
                actor,
                "STUDENT_ADMISSION_CATEGORY_UPDATED",
                "Student",
                String.valueOf(updated.getId()),
                "Admission Category (Final) changed from " + pendingCategoryHistory.getOldCategory()
                    + " to " + pendingCategoryHistory.getNewCategory()
                    + " for " + updated.getFullName()
                    + ". Reason: " + pendingCategoryHistory.getReason()
                    + buildCounsellingStateAuditNote(updated, pendingCategoryHistory.getNewCategory())
            );
        }
        return toResponse(updated);
    }

    @Transactional
    public void delete(Long id) {
        if (!studentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Student not found with id: " + id);
        }
        long activeIssues = libraryIssueRepository.countByStudentIdAndStatusIn(id, ACTIVE_ISSUE_STATUSES);
        if (activeIssues > 0) {
            throw new IllegalStateException(
                "Cannot delete student — they have " + activeIssues + " library book(s) currently issued. Please return all books before deleting.");
        }
        studentRepository.deleteById(id);
    }

    @Transactional
    public StudentResponse assignRollNumber(Long studentId, String rollNumber) {
        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));
        if (student.getRollNumber() != null) {
            throw new IllegalStateException("Student already has a roll number: " + student.getRollNumber());
        }
        if (studentRepository.existsByRollNumber(rollNumber)) {
            throw new IllegalStateException("Roll number already in use: " + rollNumber);
        }
        student.setRollNumber(rollNumber);
        return toResponse(studentRepository.save(student));
    }

    @Transactional
    public List<StudentResponse> bulkAssignRollNumbers(List<BulkRollNumberItem> assignments) {
        List<StudentResponse> results = new ArrayList<>();
        for (BulkRollNumberItem item : assignments) {
            results.add(assignRollNumber(item.studentId(), item.rollNumber()));
        }
        return results;
    }

    public List<StudentResponse> findStudentsWithoutRollNumber(Long courseId, Long programId) {
        if (courseId != null) {
            return studentRepository.findByCourseIdAndRollNumberIsNull(courseId).stream()
                .map(this::toResponse)
                .toList();
        }
        if (programId != null) {
            return studentRepository.findByProgramIdAndRollNumberIsNull(programId).stream()
                .map(this::toResponse)
                .toList();
        }
        return studentRepository.findByRollNumberIsNull().stream()
            .map(this::toResponse)
            .toList();
    }

    private Address toAddress(AddressRequest request) {
        return new Address(
            request.countryId(),
            request.postalAddress(),
            request.street(),
            request.city(),
            request.district(),
            request.state(),
            request.pincode()
        );
    }

    private StudentResponse toResponse(Student student) {
        return toResponseWithExtras(student, null, null, null, isFirstTermStudent(student));
    }

    private StudentResponse toResponseWithExtras(Student student, String feeStatus,
                                                  Long fallbackAyId, String fallbackAyName,
                                                  boolean canEditFinalAdmissionCategory) {
        Address address = student.getAddress();
        Long ayId;
        String ayName;
        if (student.getCohort() != null && student.getCohort().getAdmissionAcademicYear() != null) {
            ayId   = student.getCohort().getAdmissionAcademicYear().getId();
            ayName = student.getCohort().getAdmissionAcademicYear().getName();
        } else {
            ayId   = fallbackAyId;
            ayName = fallbackAyName;
        }
        AdmissionCategory effectiveFinalCategory = student.getFinalAdmissionCategory() != null
            ? student.getFinalAdmissionCategory()
            : student.getAdmissionCategory();
        return new StudentResponse(
            student.getId(),
            student.getRollNumber(),
            student.getAdmissionNumber(),
            student.getUniversityRegistrationNumber(),
            student.getUmisNumber(),
            student.getFirstName(),
            student.getLastName(),
            student.getFullName(),
            student.getEmail(),
            student.getPhone(),
            student.getProgram().getId(),
            student.getProgram().getName(),
            student.getCourse() != null ? student.getCourse().getId() : null,
            student.getCourse() != null ? student.getCourse().getName() : null,
            student.getSpeciality() != null ? student.getSpeciality().getId() : null,
            student.getSpeciality() != null ? student.getSpeciality().getName() : null,
            student.getYearOfStudy(),
            student.getAdmissionDate(),
            student.getLabBatch(),
            student.getStatus(),
            student.getAdmissionCategory(),
            effectiveFinalCategory,
            canEditFinalAdmissionCategory,
            student.getStudentType(),
            student.getDateOfBirth(),
            student.getGender(),
            student.getNationality(),
            student.getReligion(),
            student.getCommunityCategory(),
            student.getCaste(),
            student.getBloodGroup(),
            student.isPhysicalDisability(),
            student.getFatherName(),
            student.getFatherPhone(),
            student.getFatherEmail(),
            student.getMotherName(),
            student.getMotherPhone(),
            student.getMotherEmail(),
            student.getParentMobile(),
            student.isFirstGraduate(),
            student.getFatherEducation(),
            student.getMotherEducation(),
            address != null ? address.getCountryId() : null,
            address != null ? address.getPostalAddress() : null,
            address != null ? address.getStreet() : null,
            address != null ? address.getCity() : null,
            address != null ? address.getDistrict() : null,
            address != null ? address.getState() : null,
            address != null ? address.getPincode() : null,
            student.getBankAccountHolder(),
            student.getBankAccountNumber(),
            student.getBankIfscCode(),
            student.getBankBranch(),
            student.getBankName(),
            student.getBankAccountType(),
            student.getBio(),
            student.getEmergencyContactName(),
            student.getEmergencyContactRelationship(),
            student.getEmergencyContactPhone(),
            ayId,
            ayName,
            feeStatus,
            student.getCreatedAt(),
            student.getUpdatedAt()
        );
    }

    public ProgramTransferAnalysis analyzeProgramTransfer(Long studentId, Long newProgramId) {
        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));
        Program newProgram = programRepository.findById(newProgramId)
            .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + newProgramId));

        Program oldProgram = student.getProgram();
        Set<DocumentType> oldRequired = oldProgram.getAllConfiguredDocumentTypes();
        Set<DocumentType> newRequired = newProgram.getAllConfiguredDocumentTypes();

        Long admissionId = admissionRepository.findByStudentId(studentId)
            .map(a -> a.getId()).orElse(null);
        Map<DocumentType, EnquiryDocument> uploadedByType = admissionId == null
            ? Map.of()
            : enquiryDocumentRepository.findByAdmission_Id(admissionId).stream()
                .filter(d -> d.getStatus() != DocumentVerificationStatus.RETURNED)
                .collect(Collectors.toMap(EnquiryDocument::getDocumentType, d -> d, (a, b) -> a));

        List<ProgramTransferDocumentInfo> retained = new ArrayList<>();
        List<ProgramTransferDocumentInfo> irrelevant = new ArrayList<>();
        List<ProgramTransferDocumentInfo> missing = new ArrayList<>();

        for (DocumentType type : oldRequired) {
            EnquiryDocument doc = uploadedByType.get(type);
            if (doc != null && newRequired.contains(type)) {
                retained.add(toDocInfo(doc));
            } else if (doc != null) {
                irrelevant.add(toDocInfo(doc));
            }
        }
        for (DocumentType type : newRequired) {
            if (!oldRequired.contains(type) || !uploadedByType.containsKey(type)) {
                EnquiryDocument doc = uploadedByType.get(type);
                if (doc == null || doc.getStatus() == DocumentVerificationStatus.NOT_UPLOADED) {
                    missing.add(new ProgramTransferDocumentInfo(
                        doc != null ? doc.getId() : null, type,
                        type.getDisplayName(), DocumentVerificationStatus.NOT_UPLOADED));
                }
            }
        }

        return new ProgramTransferAnalysis(
            studentId, student.getFullName(),
            oldProgram.getId(), oldProgram.getName(),
            newProgram.getId(), newProgram.getName(),
            retained, irrelevant, missing
        );
    }

    @Transactional
    public ProgramTransferRecord executeProgramTransfer(Long studentId, ProgramTransferRequest request) {
        if (!request.consentConfirmed()) {
            throw new IllegalArgumentException("Consent must be confirmed before executing program transfer");
        }

        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));
        Program newProgram = programRepository.findById(request.newProgramId())
            .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + request.newProgramId()));
        Program oldProgram = student.getProgram();

        if (oldProgram.getId().equals(newProgram.getId())) {
            throw new IllegalArgumentException("New program must differ from the current program");
        }

        if (request.documentIdsToReturn() != null) {
            for (Long docId : request.documentIdsToReturn()) {
                EnquiryDocument doc = enquiryDocumentRepository.findById(docId)
                    .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + docId));
                DocumentVerificationStatus prev = doc.getStatus();
                doc.setStatus(DocumentVerificationStatus.RETURNED);
                doc.setRemarks("Returned to student — program transfer to " + newProgram.getName());
                enquiryDocumentRepository.save(doc);

                EnquiryDocumentHistory hist = new EnquiryDocumentHistory();
                hist.setEnquiryDocument(doc);
                hist.setEnquiry(doc.getEnquiry());
                hist.setAdmission(doc.getAdmission());
                hist.setDocumentType(doc.getDocumentType());
                hist.setPreviousStatus(prev);
                hist.setNewStatus(DocumentVerificationStatus.RETURNED);
                hist.setFileName(doc.getFileName());
                hist.setFileSize(doc.getFileSize());
                hist.setContentType(doc.getContentType());
                hist.setRemarks(doc.getRemarks());
                hist.setChangedBy(currentUserResolver.resolve());
                documentHistoryRepository.save(hist);
            }
        }

        student.setProgram(newProgram);
        studentRepository.save(student);

        StudentProgramTransfer transfer = new StudentProgramTransfer();
        transfer.setStudent(student);
        transfer.setOldProgram(oldProgram);
        transfer.setNewProgram(newProgram);
        transfer.setTransferredAt(Instant.now());
        transfer.setTransferredBy(currentUserResolver.resolve());
        transfer.setConsentConfirmed(true);
        transfer.setNotes(request.notes());
        StudentProgramTransfer saved = transferRepository.save(transfer);

        return new ProgramTransferRecord(
            saved.getId(), studentId, student.getFullName(),
            oldProgram.getId(), oldProgram.getName(),
            newProgram.getId(), newProgram.getName(),
            saved.getTransferredAt(), saved.getTransferredBy(),
            saved.isConsentConfirmed(), saved.getNotes()
        );
    }

    public List<ProgramTransferRecord> getTransferHistory(Long studentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new ResourceNotFoundException("Student not found: " + studentId);
        }
        return transferRepository.findByStudentIdOrderByTransferredAtDesc(studentId).stream()
            .map(t -> new ProgramTransferRecord(
                t.getId(), studentId, t.getStudent().getFullName(),
                t.getOldProgram().getId(), t.getOldProgram().getName(),
                t.getNewProgram().getId(), t.getNewProgram().getName(),
                t.getTransferredAt(), t.getTransferredBy(),
                t.isConsentConfirmed(), t.getNotes()
            ))
            .toList();
    }

    public BoardingStatusSwitchAnalysis analyzeBoardingStatusSwitch(Long studentId, StudentType targetType) {
        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));

        if (student.getStudentType() == targetType) {
            throw new IllegalArgumentException("Student is already " + targetType);
        }

        Optional<StudentTermEnrollment> currentEnrollment = resolveCurrentEnrollment(studentId);

        String cutoffBlockReason = resolveFeeCollectionCutoffBlockReason(currentEnrollment);
        boolean blocked;
        String blockReason;
        if (cutoffBlockReason != null) {
            blocked = true;
            blockReason = cutoffBlockReason;
        } else {
            blocked = targetType == StudentType.DAY_SCHOLAR
                && roomAllocationRepository.existsByStudentIdAndStatus(studentId, RoomAllocationStatus.ACTIVE);
            blockReason = blocked
                ? "Student has an active hostel room allocation — vacate the room before switching to Day Scholar."
                : null;
        }

        FeeDemandService.StudentTypeSwitchImpact impact =
            feeDemandService.previewStudentTypeSwitchImpact(studentId, targetType);
        List<TermFeeRow> termFees = currentEnrollment.isPresent()
            ? feeDemandService.previewTermFeeSchedule(studentId, targetType)
            : List.of();

        return new BoardingStatusSwitchAnalysis(
            studentId, student.getFullName(),
            student.getStudentType(), targetType,
            blocked, blockReason,
            impact.demandsAffected(), impact.totalDelta(),
            termFees
        );
    }

    /**
     * Blocks a switch once the student's CURRENT term's own fee-collection due date
     * ({@link TermBillingSchedule#getDueDate()}) has passed — past terms are already
     * PAID/WAIVED and excluded from adjustment, so only the current term's window matters.
     * Returns null (no block) when the student has no active enrollment or no billing
     * schedule is configured for their current term, rather than hard-failing the switch.
     */
    private String resolveFeeCollectionCutoffBlockReason(Optional<StudentTermEnrollment> currentEnrollment) {
        if (currentEnrollment.isEmpty()) {
            return null;
        }

        var termInstance = currentEnrollment.get().getTermInstance();
        Optional<TermBillingSchedule> schedule = termBillingScheduleRepository
            .findByAcademicYearIdAndTermType(termInstance.getAcademicYear().getId(), termInstance.getTermType());
        if (schedule.isEmpty()) {
            return null;
        }

        LocalDate dueDate = schedule.get().getDueDate();
        if (LocalDate.now().isAfter(dueDate)) {
            return "Fee collection for the current term closed on " + dueDate
                + " — the boarding status can no longer be switched for this term.";
        }
        return null;
    }

    /**
     * A student can legitimately hold more than one ENROLLED {@link StudentTermEnrollment} at
     * once — an earlier term's enrollment is only marked COMPLETED when an actual promotion
     * decision runs, so it can still be ENROLLED after the student has already started a later
     * term. "Current term" is the ENROLLED row with the highest semesterNumber.
     */
    private Optional<StudentTermEnrollment> resolveCurrentEnrollment(Long studentId) {
        return studentTermEnrollmentRepository.findByStudentIdAndStatus(studentId, EnrollmentStatus.ENROLLED)
            .stream()
            .max(java.util.Comparator.comparing(StudentTermEnrollment::getSemesterNumber));
    }

    @Transactional
    public BoardingStatusSwitchRecord executeBoardingStatusSwitch(Long studentId, BoardingStatusSwitchRequest request) {
        Student student = studentRepository.findById(studentId)
            .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));

        StudentType oldType = student.getStudentType();
        StudentType newType = request.newStudentType();
        if (oldType == newType) {
            throw new IllegalArgumentException("Student is already " + newType);
        }

        if (newType == StudentType.DAY_SCHOLAR
            && roomAllocationRepository.existsByStudentIdAndStatus(studentId, RoomAllocationStatus.ACTIVE)) {
            throw new IllegalStateException(
                "Cannot switch to Day Scholar — student has an active hostel room allocation. Vacate the room first.");
        }

        String cutoffBlockReason = resolveFeeCollectionCutoffBlockReason(resolveCurrentEnrollment(studentId));
        if (cutoffBlockReason != null) {
            throw new IllegalStateException(cutoffBlockReason);
        }

        student.setStudentType(newType);
        studentRepository.save(student);

        FeeDemandService.StudentTypeSwitchImpact impact =
            feeDemandService.applyStudentTypeSwitchAdjustment(studentId, newType, request.termFeeOverrides());

        // Students finalized under the older StudentFeeAllocation/SemesterFee installment system
        // have no FeeDemand rows at all, so the recompute above never touches their fees — without
        // this, their Fee Explorer/installment screen kept showing the pre-switch amount forever.
        FeeFinalizationService.LegacyFeeSyncResult legacySync =
            feeFinalizationService.syncSemesterFeesForStudentTypeSwitch(studentId, newType);

        StudentBoardingStatusSwitch history = new StudentBoardingStatusSwitch();
        history.setStudent(student);
        history.setOldStudentType(oldType);
        history.setNewStudentType(newType);
        history.setSwitchedAt(Instant.now());
        history.setSwitchedBy(currentUserResolver.resolve());
        history.setRemarks(request.remarks());
        history.setDemandsAdjusted(impact.demandsAffected() + legacySync.installmentsAdjusted());
        history.setFeeDelta(impact.totalDelta().add(legacySync.totalDelta()));
        StudentBoardingStatusSwitch saved = boardingStatusSwitchRepository.save(history);

        return new BoardingStatusSwitchRecord(
            saved.getId(), studentId, student.getFullName(),
            oldType, newType,
            saved.getSwitchedAt(), saved.getSwitchedBy(), saved.getRemarks(),
            saved.getDemandsAdjusted(), saved.getFeeDelta()
        );
    }

    public List<BoardingStatusSwitchRecord> getBoardingStatusSwitchHistory(Long studentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new ResourceNotFoundException("Student not found: " + studentId);
        }
        return boardingStatusSwitchRepository.findByStudentIdOrderBySwitchedAtDesc(studentId).stream()
            .map(h -> new BoardingStatusSwitchRecord(
                h.getId(), studentId, h.getStudent().getFullName(),
                h.getOldStudentType(), h.getNewStudentType(),
                h.getSwitchedAt(), h.getSwitchedBy(), h.getRemarks(),
                h.getDemandsAdjusted(), h.getFeeDelta()
            ))
            .toList();
    }

    public List<AdmissionCategoryHistoryRecord> getAdmissionCategoryHistory(Long studentId) {
        if (!studentRepository.existsById(studentId)) {
            throw new ResourceNotFoundException("Student not found: " + studentId);
        }
        return admissionCategoryHistoryRepository.findByStudentIdOrderByChangedAtDesc(studentId).stream()
            .map(h -> new AdmissionCategoryHistoryRecord(
                h.getId(),
                studentId,
                h.getStudent().getFullName(),
                h.getOldCategory(),
                h.getNewCategory(),
                h.getReason(),
                h.getChangedBy(),
                h.getChangedAt()
            ))
            .toList();
    }

    private void validateEnquiryAdmissionCategory(AdmissionCategory category) {
        if (category != null
            && category != AdmissionCategory.MANAGEMENT
            && category != AdmissionCategory.COUNSELLING) {
            throw new IllegalArgumentException(
                "Admission Category (Enquiry) must be MANAGEMENT or COUNSELLING.");
        }
    }

    private boolean isFirstTermStudent(Student student) {
        if (student.getYearOfStudy() == null || student.getYearOfStudy() != 1) {
            return false;
        }
        if (student.getId() == null) {
            return true;
        }
        return !studentTermEnrollmentRepository
            .existsByStudentIdAndSemesterNumberGreaterThan(student.getId(), 1);
    }

    private StudentAdmissionCategoryHistory buildCategoryHistory(Student student,
                                                                 AdmissionCategory oldCategory,
                                                                 AdmissionCategory newCategory,
                                                                 String reason) {
        StudentAdmissionCategoryHistory history = new StudentAdmissionCategoryHistory();
        history.setStudent(student);
        history.setOldCategory(oldCategory);
        history.setNewCategory(newCategory);
        history.setReason(reason);
        history.setChangedBy(currentUserResolver.resolve());
        history.setChangedAt(Instant.now());
        return history;
    }

    private String buildCounsellingStateAuditNote(Student student, AdmissionCategory newCategory) {
        if (newCategory != AdmissionCategory.COUNSELLING
            && newCategory != AdmissionCategory.MANAGEMENT_TO_COUNSELLING) {
            return "";
        }
        String rawState = student.getAddress() != null ? student.getAddress().getState() : null;
        if (rawState != null) {
            String normalized = rawState.trim().replaceAll("\\s+", " ").toLowerCase();
            if ("tamil nadu".equals(normalized) || "tamilnadu".equals(normalized)) {
                return "";
            }
        }
        String label = (rawState != null && !rawState.isBlank()) ? rawState.trim() : "Not specified";
        return " [State Advisory: student state is '" + label + "' (non-Tamil Nadu)]";
    }

    private ProgramTransferDocumentInfo toDocInfo(EnquiryDocument doc) {
        return new ProgramTransferDocumentInfo(
            doc.getId(), doc.getDocumentType(),
            doc.getDocumentType().getDisplayName(), doc.getStatus()
        );
    }
}
