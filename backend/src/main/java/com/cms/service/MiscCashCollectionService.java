package com.cms.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.config.PermSecurityBean;
import com.cms.dto.MiscCashCollectionDtos.*;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AppUser;
import com.cms.model.CashSettlementBatch;
import com.cms.model.Faculty;
import com.cms.model.MiscCashCollection;
import com.cms.model.MiscCashCollectionMember;
import com.cms.model.MiscCollectionCategory;
import com.cms.model.Program;
import com.cms.model.Speciality;
import com.cms.model.Student;
import com.cms.model.enums.FacultyStatus;
import com.cms.model.enums.MiscCollectionEntryMode;
import com.cms.model.enums.MiscCollectionEntryStatus;
import com.cms.model.enums.MiscCollectionPaymentMode;
import com.cms.model.enums.MiscCollectionSourceType;
import com.cms.model.enums.StudentStatus;
import com.cms.repository.CashSettlementBatchRepository;
import com.cms.repository.FacultyRepository;
import com.cms.repository.MiscCashCollectionMemberRepository;
import com.cms.repository.MiscCashCollectionRepository;
import com.cms.repository.MiscCashCollectionSpecification;
import com.cms.repository.MiscCollectionCategoryRepository;
import com.cms.repository.ProgramRepository;
import com.cms.repository.SpecialityRepository;
import com.cms.repository.StudentRepository;
import com.cms.util.CurrentUserResolver;

@Service
@Transactional(readOnly = true)
public class MiscCashCollectionService {

    private static final Set<String> ALLOWED_CATEGORY_SOURCES = Set.of("ALL", "STUDENT", "FACULTY", "SALE");
    private static final Set<String> VOIDABLE_SETTLEMENT_STATUSES = Set.of("NOT_CONFIRMED", "UNSETTLED", "NOT_APPLICABLE");

    private final MiscCashCollectionRepository collectionRepository;
    private final MiscCashCollectionMemberRepository memberRepository;
    private final MiscCollectionCategoryRepository categoryRepository;
    private final StudentRepository studentRepository;
    private final FacultyRepository facultyRepository;
    private final ProgramRepository programRepository;
    private final SpecialityRepository specialityRepository;
    private final CashSettlementBatchRepository batchRepository;
    private final CashSettlementService cashSettlementService;
    private final ApplicationNumberSequenceService numberSequenceService;
    private final AuditLogService auditLogService;
    private final CurrentUserResolver currentUserResolver;
    private final PermSecurityBean permSecurityBean;

    public MiscCashCollectionService(
            MiscCashCollectionRepository collectionRepository,
            MiscCashCollectionMemberRepository memberRepository,
            MiscCollectionCategoryRepository categoryRepository,
            StudentRepository studentRepository,
            FacultyRepository facultyRepository,
            ProgramRepository programRepository,
            SpecialityRepository specialityRepository,
            CashSettlementBatchRepository batchRepository,
            CashSettlementService cashSettlementService,
            ApplicationNumberSequenceService numberSequenceService,
            AuditLogService auditLogService,
            CurrentUserResolver currentUserResolver,
            PermSecurityBean permSecurityBean) {
        this.collectionRepository = collectionRepository;
        this.memberRepository = memberRepository;
        this.categoryRepository = categoryRepository;
        this.studentRepository = studentRepository;
        this.facultyRepository = facultyRepository;
        this.programRepository = programRepository;
        this.specialityRepository = specialityRepository;
        this.batchRepository = batchRepository;
        this.cashSettlementService = cashSettlementService;
        this.numberSequenceService = numberSequenceService;
        this.auditLogService = auditLogService;
        this.currentUserResolver = currentUserResolver;
        this.permSecurityBean = permSecurityBean;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. Category Management
    // ─────────────────────────────────────────────────────────────────────────

    public List<CategoryDto> listCategories(boolean activeOnly) {
        List<MiscCollectionCategory> cats = activeOnly
            ? categoryRepository.findByActiveTrueOrderByDisplayOrderAscNameAsc()
            : categoryRepository.findAllByOrderByDisplayOrderAscNameAsc();
        return cats.stream().map(this::toCategoryDto).toList();
    }

    @Transactional
    public CategoryDto createCategory(CreateCategoryRequest request) {
        AppUser actor = requireCurrentUser();
        String code = request.code().trim().toUpperCase().replaceAll("[^A-Z0-9_]", "_");
        if (code.isBlank()) {
            throw new IllegalArgumentException("Category code cannot be blank.");
        }
        if (categoryRepository.existsByCodeIgnoreCase(code)) {
            throw new IllegalStateException("Category code already exists: " + code);
        }
        String applicableSource = normalizeApplicableSource(request.applicableSource());

        MiscCollectionCategory cat = new MiscCollectionCategory();
        cat.setCode(code);
        cat.setName(request.name().trim());
        cat.setDescription(trimToNull(request.description()));
        cat.setApplicableSource(applicableSource);
        cat.setActive(true);
        cat.setDisplayOrder(request.displayOrder() != null ? request.displayOrder() : 100);
        MiscCollectionCategory saved = categoryRepository.save(cat);

        auditLogService.record(
            actor.getKeycloakUsername(),
            "MISC_CATEGORY_CREATED",
            "MiscCollectionCategory",
            String.valueOf(saved.getId()),
            "Created category " + saved.getCode() + " (" + saved.getName() + ", source=" + saved.getApplicableSource() + ")");
        return toCategoryDto(saved);
    }

    @Transactional
    public CategoryDto updateCategory(Long id, UpdateCategoryRequest request) {
        AppUser actor = requireCurrentUser();
        MiscCollectionCategory cat = categoryRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Misc collection category not found: " + id));
        cat.setName(request.name().trim());
        cat.setDescription(trimToNull(request.description()));
        cat.setApplicableSource(normalizeApplicableSource(request.applicableSource()));
        cat.setActive(request.active());
        if (request.displayOrder() != null) {
            cat.setDisplayOrder(request.displayOrder());
        }
        MiscCollectionCategory saved = categoryRepository.save(cat);

        auditLogService.record(
            actor.getKeycloakUsername(),
            "MISC_CATEGORY_UPDATED",
            "MiscCollectionCategory",
            String.valueOf(saved.getId()),
            "Updated category " + saved.getCode() + " (name=" + saved.getName() + ", active=" + saved.isActive() + ")");
        return toCategoryDto(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. Two-Stage Lifecycle: Save (DRAFT) -> Edit (Before Confirm) -> Confirm
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public MiscCollectionDetailDto saveDraft(SaveMiscCollectionRequest request) {
        AppUser actor = requireCurrentUser();

        // Enforce pre-collection cash settlement eligibility gate for CASH entries
        Long overrideId = null;
        if (request.paymentMode() == MiscCollectionPaymentMode.CASH) {
            overrideId = cashSettlementService.assertEligibleToCollectAndGetOverrideId();
        }

        MiscCollectionCategory category = requireActiveCategory(request.categoryId());
        validatePaymentDetails(request.paymentMode(), request.transactionReference());

        MiscCashCollection entity = new MiscCashCollection();
        entity.setReferenceNumber(numberSequenceService.nextMiscCollectionNumber(request.paymentDate().getYear()));
        entity.setCategory(category);
        entity.setEntryStatus(MiscCollectionEntryStatus.DRAFT);
        entity.setSettlementStatus("NOT_CONFIRMED");
        entity.setCollectedByUserId(actor.getId());
        entity.setCollectedByName(actor.getFullName());
        entity.setCurrentCustodianUserId(actor.getId());
        entity.setCurrentCustodianName(actor.getFullName());
        entity.setIssuedUnderOverrideId(overrideId);

        List<MiscCashCollectionMember> resolvedMembers = populateCollectionFromRequest(entity, request);
        entity.setOriginalAmount(entity.getTotalAmount());
        entity.setOriginalPaymentMode(entity.getPaymentMode());

        MiscCashCollection saved = collectionRepository.save(entity);
        List<MiscCashCollectionMember> savedMembers = saveMemberLines(saved.getId(), resolvedMembers);

        auditLogService.record(
            actor.getKeycloakUsername(),
            "MISC_COLLECTION_DRAFT_SAVED",
            "MiscCashCollection",
            String.valueOf(saved.getId()),
            "Saved DRAFT " + saved.getReferenceNumber() + " (" + category.getName()
                + ", " + saved.getSourceType() + ", " + saved.getPaymentMode()
                + ", ₹" + saved.getTotalAmount().toPlainString() + ", payer=" + saved.getPayerName() + ")");

        return toDetailDto(saved, savedMembers, null);
    }

    @Transactional
    public MiscCollectionDetailDto updateDraft(Long id, SaveMiscCollectionRequest request) {
        AppUser actor = requireCurrentUser();
        MiscCashCollection entity = collectionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ResourceNotFoundException("Misc cash collection not found: " + id));

        if (entity.getEntryStatus() != MiscCollectionEntryStatus.DRAFT) {
            throw new IllegalStateException(
                "Only DRAFT (unconfirmed) entries can be edited. Entry " + entity.getReferenceNumber()
                + " is already " + entity.getEntryStatus() + ".");
        }
        boolean isAdmin = permSecurityBean.has("MISC_COLLECTION_VOID");
        if (!isAdmin && !Objects.equals(entity.getCollectedByUserId(), actor.getId())) {
            throw new AccessDeniedException("You can only edit your own unconfirmed draft entries.");
        }

        MiscCollectionCategory category = requireActiveCategory(request.categoryId());
        validatePaymentDetails(request.paymentMode(), request.transactionReference());

        BigDecimal prevAmount = entity.getTotalAmount();
        MiscCollectionPaymentMode prevMode = entity.getPaymentMode();
        String prevPayer = entity.getPayerName();
        String prevCategory = entity.getCategory().getName();

        entity.setCategory(category);
        List<MiscCashCollectionMember> resolvedMembers = populateCollectionFromRequest(entity, request);

        // V1 Guardrail: track if amount or payment mode was changed from original saved values
        boolean amountChanged = entity.getTotalAmount().compareTo(entity.getOriginalAmount()) != 0;
        boolean modeChanged = entity.getPaymentMode() != entity.getOriginalPaymentMode();
        if (amountChanged || modeChanged) {
            entity.setAmountOrModeEdited(true);
        }

        entity.setEditCount(entity.getEditCount() + 1);
        entity.setLastEditedByUserId(actor.getId());
        entity.setLastEditedByName(actor.getFullName());
        entity.setLastEditedAt(Instant.now());

        MiscCashCollection saved = collectionRepository.save(entity);
        memberRepository.deleteByCollectionId(saved.getId());
        List<MiscCashCollectionMember> savedMembers = saveMemberLines(saved.getId(), resolvedMembers);

        auditLogService.record(
            actor.getKeycloakUsername(),
            "MISC_COLLECTION_DRAFT_EDITED",
            "MiscCashCollection",
            String.valueOf(saved.getId()),
            "Edited DRAFT " + saved.getReferenceNumber()
                + " [before: " + prevCategory + ", " + prevMode + ", ₹" + prevAmount.toPlainString() + ", " + prevPayer
                + " -> after: " + category.getName() + ", " + saved.getPaymentMode() + ", ₹" + saved.getTotalAmount().toPlainString()
                + ", " + saved.getPayerName() + "]");

        return toDetailDto(saved, savedMembers, null);
    }

    @Transactional
    public MiscCollectionDetailDto confirmCollection(Long id) {
        AppUser actor = requireCurrentUser();
        MiscCashCollection entity = collectionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ResourceNotFoundException("Misc cash collection not found: " + id));

        if (entity.getEntryStatus() != MiscCollectionEntryStatus.DRAFT) {
            throw new IllegalStateException(
                "Entry " + entity.getReferenceNumber() + " is already " + entity.getEntryStatus() + " and cannot be confirmed again.");
        }

        // V2 Fix: NEVER block confirmCollection on prior-day unsettled/draft checks (confirming resolves the block!)
        // V4 Fix: Keep currentCustodianUserId = collectedByUserId (physical collector's drawer), store actor in confirmedBy*
        validatePaymentDetails(entity.getPaymentMode(), entity.getTransactionReference());

        entity.setEntryStatus(MiscCollectionEntryStatus.CONFIRMED);
        entity.setConfirmedByUserId(actor.getId());
        entity.setConfirmedByName(actor.getFullName());
        entity.setConfirmedAt(Instant.now());
        if (entity.getPaymentMode() == MiscCollectionPaymentMode.CASH) {
            entity.setSettlementStatus("UNSETTLED");
        } else {
            entity.setSettlementStatus("NOT_APPLICABLE");
        }

        MiscCashCollection saved = collectionRepository.save(entity);
        List<MiscCashCollectionMember> members = memberRepository.findByCollectionIdOrderByIdAsc(saved.getId());

        auditLogService.record(
            actor.getKeycloakUsername(),
            "MISC_COLLECTION_CONFIRMED",
            "MiscCashCollection",
            String.valueOf(saved.getId()),
            "Confirmed " + saved.getReferenceNumber() + " (" + saved.getPaymentMode()
                + ", ₹" + saved.getTotalAmount().toPlainString()
                + ", settlementStatus=" + saved.getSettlementStatus()
                + ", custodian=" + saved.getCurrentCustodianName()
                + (saved.isAmountOrModeEdited() ? ", EDITED_BEFORE_CONFIRM" : "") + ")");

        return toDetailDto(saved, members, null);
    }

    @Transactional
    public MiscCollectionDetailDto voidCollection(Long id, VoidMiscCollectionRequest request) {
        AppUser actor = requireCurrentUser();
        MiscCashCollection entity = collectionRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ResourceNotFoundException("Misc cash collection not found: " + id));

        if (entity.getEntryStatus() == MiscCollectionEntryStatus.VOIDED) {
            throw new IllegalStateException("Entry " + entity.getReferenceNumber() + " is already VOIDED.");
        }
        if (!VOIDABLE_SETTLEMENT_STATUSES.contains(entity.getSettlementStatus())) {
            throw new IllegalStateException(
                "Cannot void entry " + entity.getReferenceNumber() + " because its settlement status is "
                + entity.getSettlementStatus() + ". Only pre-settlement entries (DRAFT, UNSETTLED, or digital NOT_APPLICABLE) can be voided.");
        }

        boolean isSelfVoid = Objects.equals(entity.getCollectedByUserId(), actor.getId());
        entity.setEntryStatus(MiscCollectionEntryStatus.VOIDED);
        entity.setSettlementStatus("VOIDED");
        entity.setVoidedByUserId(actor.getId());
        entity.setVoidedByName(actor.getFullName());
        entity.setVoidedAt(Instant.now());
        entity.setVoidReason(request.voidReason().trim());

        MiscCashCollection saved = collectionRepository.save(entity);
        List<MiscCashCollectionMember> members = memberRepository.findByCollectionIdOrderByIdAsc(saved.getId());

        auditLogService.record(
            actor.getKeycloakUsername(),
            "MISC_COLLECTION_VOIDED",
            "MiscCashCollection",
            String.valueOf(saved.getId()),
            "Voided " + saved.getReferenceNumber() + " (₹" + saved.getTotalAmount().toPlainString()
                + ", " + saved.getPaymentMode() + ") Reason: " + saved.getVoidReason()
                + (isSelfVoid ? " [SELF-VOID]" : ""));

        return toDetailDto(saved, members, null);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. Querying, KPIs, Rosters & CSV Export
    // ─────────────────────────────────────────────────────────────────────────

    public Page<MiscCollectionSummaryItemDto> searchCollections(
            Long categoryId,
            MiscCollectionSourceType sourceType,
            MiscCollectionEntryStatus entryStatus,
            MiscCollectionPaymentMode paymentMode,
            String settlementStatus,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            Pageable pageable) {
        Long scopedCollectorId = resolveScopedCollectorId();
        Specification<MiscCashCollection> spec = MiscCashCollectionSpecification.withFilters(
            categoryId, sourceType, entryStatus, paymentMode, settlementStatus,
            fromDate, toDate, scopedCollectorId, search);
        Page<MiscCashCollection> page = collectionRepository.findAll(spec, pageable);
        Map<Long, String> batchNumbers = resolveBatchNumbers(page.getContent());
        return page.map(c -> toSummaryDto(c, batchNumbers.get(c.getSettlementBatchId())));
    }

    public MiscCollectionKpiSummaryDto getSummary(
            Long categoryId,
            MiscCollectionSourceType sourceType,
            MiscCollectionPaymentMode paymentMode,
            LocalDate fromDate,
            LocalDate toDate,
            String search) {
        Long scopedCollectorId = resolveScopedCollectorId();
        Specification<MiscCashCollection> spec = MiscCashCollectionSpecification.withFilters(
            categoryId, sourceType, null, paymentMode, null,
            fromDate, toDate, scopedCollectorId, search);
        List<MiscCashCollection> all = collectionRepository.findAll(spec);

        long confirmedCount = 0;
        BigDecimal confirmedAmount = BigDecimal.ZERO;
        long draftCount = 0;
        BigDecimal draftAmount = BigDecimal.ZERO;
        long unsettledCashCount = 0;
        BigDecimal unsettledCashAmount = BigDecimal.ZERO;
        long settledCashCount = 0;
        BigDecimal settledCashAmount = BigDecimal.ZERO;
        long digitalCount = 0;
        BigDecimal digitalAmount = BigDecimal.ZERO;
        long voidedCount = 0;

        for (MiscCashCollection c : all) {
            if (c.getEntryStatus() == MiscCollectionEntryStatus.VOIDED) {
                voidedCount++;
                continue;
            }
            if (c.getEntryStatus() == MiscCollectionEntryStatus.DRAFT) {
                draftCount++;
                draftAmount = draftAmount.add(c.getTotalAmount());
                continue;
            }
            confirmedCount++;
            confirmedAmount = confirmedAmount.add(c.getTotalAmount());
            if (c.getPaymentMode() == MiscCollectionPaymentMode.CASH) {
                if ("SETTLED".equals(c.getSettlementStatus()) || "BANK_DEPOSITED".equals(c.getSettlementStatus())) {
                    settledCashCount++;
                    settledCashAmount = settledCashAmount.add(c.getTotalAmount());
                } else {
                    unsettledCashCount++;
                    unsettledCashAmount = unsettledCashAmount.add(c.getTotalAmount());
                }
            } else {
                digitalCount++;
                digitalAmount = digitalAmount.add(c.getTotalAmount());
            }
        }

        return new MiscCollectionKpiSummaryDto(
            confirmedCount, confirmedAmount,
            draftCount, draftAmount,
            unsettledCashCount, unsettledCashAmount,
            settledCashCount, settledCashAmount,
            digitalCount, digitalAmount,
            voidedCount);
    }

    public MiscCollectionDetailDto getCollectionDetail(Long id) {
        MiscCashCollection entity = collectionRepository.findByIdWithCategory(id)
            .orElseThrow(() -> new ResourceNotFoundException("Misc cash collection not found: " + id));
        Long scopedCollectorId = resolveScopedCollectorId();
        if (scopedCollectorId != null && !Objects.equals(entity.getCollectedByUserId(), scopedCollectorId)) {
            throw new AccessDeniedException("You do not have permission to view another collector's misc cash entry.");
        }
        List<MiscCashCollectionMember> members = memberRepository.findByCollectionIdOrderByIdAsc(id);
        String settlementNumber = entity.getSettlementBatchId() != null
            ? batchRepository.findById(entity.getSettlementBatchId()).map(CashSettlementBatch::getSettlementNumber).orElse(null)
            : null;
        return toDetailDto(entity, members, settlementNumber);
    }

    public List<RosterMemberDto> getClassStudentRoster(Long programId, Integer semester, Long cohortId) {
        List<Student> students = semester != null
            ? studentRepository.findByProgramIdAndSemester(programId, semester)
            : studentRepository.findByProgramIdAndStatus(programId, StudentStatus.ACTIVE);
        return students.stream()
            .filter(s -> s.getStatus() == StudentStatus.ACTIVE)
            .filter(s -> cohortId == null || (s.getCohort() != null && Objects.equals(s.getCohort().getId(), cohortId)))
            .map(s -> new RosterMemberDto(
                s.getId(),
                (s.getFirstName() + " " + s.getLastName()).trim(),
                s.getRollNumber() != null ? s.getRollNumber() : s.getAdmissionNumber(),
                s.getProgram() != null ? s.getProgram().getName() + " · Sem/Yr " + s.getSemester() : null))
            .toList();
    }

    public List<RosterMemberDto> getFacultyRoster(Long specialityId) {
        List<Faculty> faculties = specialityId != null
            ? facultyRepository.findBySpecialityIdAndStatus(specialityId, FacultyStatus.ACTIVE)
            : facultyRepository.findByStatus(FacultyStatus.ACTIVE);
        return faculties.stream()
            .map(f -> new RosterMemberDto(
                f.getId(),
                (f.getFirstName() + " " + f.getLastName()).trim(),
                f.getEmployeeCode(),
                f.getSpeciality() != null ? f.getSpeciality().getName() : null))
            .toList();
    }

    public byte[] exportCsv(
            Long categoryId,
            MiscCollectionSourceType sourceType,
            MiscCollectionEntryStatus entryStatus,
            MiscCollectionPaymentMode paymentMode,
            String settlementStatus,
            LocalDate fromDate,
            LocalDate toDate,
            String search) {
        Long scopedCollectorId = resolveScopedCollectorId();
        Specification<MiscCashCollection> spec = MiscCashCollectionSpecification.withFilters(
            categoryId, sourceType, entryStatus, paymentMode, settlementStatus,
            fromDate, toDate, scopedCollectorId, search);
        List<MiscCashCollection> rows = collectionRepository.findAll(spec);
        Map<Long, String> batchNumbers = resolveBatchNumbers(rows);

        StringBuilder sb = new StringBuilder();
        sb.append("Reference #,Date,Entry Status,Category,Source Type,Entry Mode,Payer / Scope,Identifier,Members,Amount (INR),Payment Mode,UTR / Ref,Settlement Status,Settlement Batch,Collector,Custodian,Confirmed By,Edited Before Confirm,Remarks,Void Reason\n");
        for (MiscCashCollection c : rows) {
            sb.append(csv(c.getReferenceNumber())).append(',')
              .append(csv(c.getPaymentDate() != null ? c.getPaymentDate().toString() : "")).append(',')
              .append(csv(c.getEntryStatus().name())).append(',')
              .append(csv(c.getCategory().getName())).append(',')
              .append(csv(c.getSourceType().name())).append(',')
              .append(csv(c.getEntryMode().name())).append(',')
              .append(csv(c.getPayerName())).append(',')
              .append(csv(c.getPayerIdentifier())).append(',')
              .append(c.getMemberCount()).append(',')
              .append(c.getTotalAmount().toPlainString()).append(',')
              .append(csv(c.getPaymentMode().name())).append(',')
              .append(csv(c.getTransactionReference())).append(',')
              .append(csv(c.getSettlementStatus())).append(',')
              .append(csv(batchNumbers.get(c.getSettlementBatchId()))).append(',')
              .append(csv(c.getCollectedByName())).append(',')
              .append(csv(c.getCurrentCustodianName())).append(',')
              .append(csv(c.getConfirmedByName())).append(',')
              .append(c.isAmountOrModeEdited() ? "Yes" : "No").append(',')
              .append(csv(c.getRemarks())).append(',')
              .append(csv(c.getVoidReason())).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Internal Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private List<MiscCashCollectionMember> populateCollectionFromRequest(
            MiscCashCollection entity, SaveMiscCollectionRequest req) {
        // Clear source-specific fields first so edits switching source type stay clean
        entity.setStudentId(null);
        entity.setProgramId(null);
        entity.setProgramName(null);
        entity.setSemester(null);
        entity.setCohortId(null);
        entity.setFacultyId(null);
        entity.setSpecialityId(null);
        entity.setSpecialityName(null);
        entity.setItemDescription(null);
        entity.setItemQuantity(null);
        entity.setItemUnit(null);
        entity.setBuyerName(null);
        entity.setBuyerPhone(null);

        entity.setSourceType(req.sourceType());
        entity.setPaymentDate(req.paymentDate());
        entity.setPaymentMode(req.paymentMode());
        entity.setTransactionReference(trimToNull(req.transactionReference()));
        entity.setRemarks(trimToNull(req.remarks()));

        List<MiscCashCollectionMember> members = new ArrayList<>();

        switch (req.sourceType()) {
            case INDIVIDUAL_STUDENT -> {
                if (req.studentId() == null) {
                    throw new IllegalArgumentException("Student selection is required.");
                }
                Student s = studentRepository.findById(req.studentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + req.studentId()));
                requirePositiveAmount(req.totalAmount());
                entity.setEntryMode(MiscCollectionEntryMode.SINGLE);
                entity.setStudentId(s.getId());
                if (s.getProgram() != null) {
                    entity.setProgramId(s.getProgram().getId());
                    entity.setProgramName(s.getProgram().getName());
                }
                entity.setSemester(s.getSemester());
                entity.setPayerName((s.getFirstName() + " " + s.getLastName()).trim());
                entity.setPayerIdentifier(s.getRollNumber() != null ? s.getRollNumber() : s.getAdmissionNumber());
                entity.setMemberCount(1);
                entity.setTotalAmount(req.totalAmount());
            }
            case STUDENT_CLASS -> {
                if (req.programId() == null) {
                    throw new IllegalArgumentException("Program is required for Whole Class collection.");
                }
                Program p = programRepository.findById(req.programId())
                    .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + req.programId()));
                MiscCollectionEntryMode mode = req.entryMode() == MiscCollectionEntryMode.BULK_MEMBER_LIST
                    ? MiscCollectionEntryMode.BULK_MEMBER_LIST : MiscCollectionEntryMode.LUMP_SUM;
                entity.setEntryMode(mode);
                entity.setProgramId(p.getId());
                entity.setProgramName(p.getName());
                entity.setSemester(req.semester());
                entity.setCohortId(req.cohortId());
                String classLabel = p.getName() + (req.semester() != null ? " (Year/Sem " + req.semester() + ")" : "");
                entity.setPayerName(classLabel);
                entity.setPayerIdentifier("CLASS");

                if (mode == MiscCollectionEntryMode.BULK_MEMBER_LIST) {
                    if (req.members() == null || req.members().isEmpty()) {
                        throw new IllegalArgumentException("Select at least one student in the class checklist.");
                    }
                    BigDecimal sum = BigDecimal.ZERO;
                    for (MemberLineInput line : req.members()) {
                        Student s = studentRepository.findById(line.memberId())
                            .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + line.memberId()));
                        requirePositiveAmount(line.amount());
                        sum = sum.add(line.amount());
                        members.add(new MiscCashCollectionMember(
                            null, "STUDENT", s.getId(),
                            (s.getFirstName() + " " + s.getLastName()).trim(),
                            s.getRollNumber() != null ? s.getRollNumber() : s.getAdmissionNumber(),
                            line.amount(), trimToNull(line.remarks())));
                    }
                    entity.setMemberCount(members.size());
                    entity.setTotalAmount(sum);
                } else {
                    requirePositiveAmount(req.totalAmount());
                    entity.setMemberCount(req.memberCount() != null && req.memberCount() >= 1 ? req.memberCount() : 1);
                    entity.setTotalAmount(req.totalAmount());
                }
            }
            case INDIVIDUAL_FACULTY -> {
                if (req.facultyId() == null) {
                    throw new IllegalArgumentException("Faculty selection is required.");
                }
                Faculty f = facultyRepository.findById(req.facultyId())
                    .orElseThrow(() -> new ResourceNotFoundException("Faculty not found: " + req.facultyId()));
                requirePositiveAmount(req.totalAmount());
                entity.setEntryMode(MiscCollectionEntryMode.SINGLE);
                entity.setFacultyId(f.getId());
                if (f.getSpeciality() != null) {
                    entity.setSpecialityId(f.getSpeciality().getId());
                    entity.setSpecialityName(f.getSpeciality().getName());
                }
                entity.setPayerName((f.getFirstName() + " " + f.getLastName()).trim());
                entity.setPayerIdentifier(f.getEmployeeCode());
                entity.setMemberCount(1);
                entity.setTotalAmount(req.totalAmount());
            }
            case FACULTY_GROUP -> {
                String groupLabel = "Faculty Group";
                if (req.specialityId() != null) {
                    Speciality sp = specialityRepository.findById(req.specialityId())
                        .orElseThrow(() -> new ResourceNotFoundException("Speciality/Department not found: " + req.specialityId()));
                    entity.setSpecialityId(sp.getId());
                    entity.setSpecialityName(sp.getName());
                    groupLabel = sp.getName() + " Faculty";
                }
                MiscCollectionEntryMode mode = req.entryMode() == MiscCollectionEntryMode.BULK_MEMBER_LIST
                    ? MiscCollectionEntryMode.BULK_MEMBER_LIST : MiscCollectionEntryMode.LUMP_SUM;
                entity.setEntryMode(mode);
                entity.setPayerName(groupLabel);
                entity.setPayerIdentifier("FACULTY_GROUP");

                if (mode == MiscCollectionEntryMode.BULK_MEMBER_LIST) {
                    if (req.members() == null || req.members().isEmpty()) {
                        throw new IllegalArgumentException("Select at least one faculty member in the checklist.");
                    }
                    BigDecimal sum = BigDecimal.ZERO;
                    for (MemberLineInput line : req.members()) {
                        Faculty f = facultyRepository.findById(line.memberId())
                            .orElseThrow(() -> new ResourceNotFoundException("Faculty not found: " + line.memberId()));
                        requirePositiveAmount(line.amount());
                        sum = sum.add(line.amount());
                        members.add(new MiscCashCollectionMember(
                            null, "FACULTY", f.getId(),
                            (f.getFirstName() + " " + f.getLastName()).trim(),
                            f.getEmployeeCode(),
                            line.amount(), trimToNull(line.remarks())));
                    }
                    entity.setMemberCount(members.size());
                    entity.setTotalAmount(sum);
                } else {
                    requirePositiveAmount(req.totalAmount());
                    entity.setMemberCount(req.memberCount() != null && req.memberCount() >= 1 ? req.memberCount() : 1);
                    entity.setTotalAmount(req.totalAmount());
                }
            }
            case WASTE_OR_ITEM_SALE -> {
                if (req.itemDescription() == null || req.itemDescription().isBlank()) {
                    throw new IllegalArgumentException("Item / waste description is required.");
                }
                if (req.buyerName() == null || req.buyerName().isBlank()) {
                    throw new IllegalArgumentException("Buyer / vendor name is required.");
                }
                requirePositiveAmount(req.totalAmount());
                entity.setEntryMode(MiscCollectionEntryMode.SINGLE);
                entity.setItemDescription(req.itemDescription().trim());
                entity.setItemQuantity(req.itemQuantity());
                entity.setItemUnit(trimToNull(req.itemUnit()));
                entity.setBuyerName(req.buyerName().trim());
                entity.setBuyerPhone(trimToNull(req.buyerPhone()));
                entity.setPayerName(req.buyerName().trim() + " — " + req.itemDescription().trim());
                entity.setPayerIdentifier(trimToNull(req.buyerPhone()));
                entity.setMemberCount(1);
                entity.setTotalAmount(req.totalAmount());
            }
        }
        return members;
    }

    private List<MiscCashCollectionMember> saveMemberLines(Long collectionId, List<MiscCashCollectionMember> lines) {
        if (lines.isEmpty()) return List.of();
        for (MiscCashCollectionMember m : lines) {
            m.setCollectionId(collectionId);
        }
        return memberRepository.saveAll(lines);
    }

    private MiscCollectionCategory requireActiveCategory(Long categoryId) {
        MiscCollectionCategory cat = categoryRepository.findById(categoryId)
            .orElseThrow(() -> new ResourceNotFoundException("Misc collection category not found: " + categoryId));
        if (!cat.isActive()) {
            throw new IllegalStateException("Category '" + cat.getName() + "' is inactive and cannot be used.");
        }
        return cat;
    }

    private void validatePaymentDetails(MiscCollectionPaymentMode mode, String txRef) {
        if ((mode == MiscCollectionPaymentMode.UPI || mode == MiscCollectionPaymentMode.BANK_TRANSFER)
                && (txRef == null || txRef.isBlank())) {
            throw new IllegalArgumentException("Transaction Reference / UTR number is mandatory for " + mode + " payments.");
        }
    }

    private void requirePositiveAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero.");
        }
    }

    private String normalizeApplicableSource(String source) {
        String normalized = source != null ? source.trim().toUpperCase() : "ALL";
        if (!ALLOWED_CATEGORY_SOURCES.contains(normalized)) {
            throw new IllegalArgumentException("Invalid applicable source: " + source + ". Allowed: ALL, STUDENT, FACULTY, SALE.");
        }
        return normalized;
    }

    /**
     * V7 Scoping: Accounts/Admins and pure View-Only auditors see all collectors' entries;
     * Cashier-only roles (MISC_COLLECTION_CREATE without Accounts/Admin permissions) see their own entries only.
     */
    private Long resolveScopedCollectorId() {
        boolean isAccountsOrAdmin = permSecurityBean.hasAny(
            "MISC_COLLECTION_VOID",
            "CASH_SETTLEMENT_ACKNOWLEDGE",
            "CASH_SETTLEMENT_VIEW",
            "CASH_SETTLEMENT_OVERRIDE");
        boolean isPureViewOnlyAuditor = permSecurityBean.has("MISC_COLLECTION_VIEW")
            && !permSecurityBean.has("MISC_COLLECTION_CREATE");
        if (isAccountsOrAdmin || isPureViewOnlyAuditor) {
            return null;
        }
        return requireCurrentUser().getId();
    }

    private AppUser requireCurrentUser() {
        return currentUserResolver.resolveCurrentUser()
            .orElseThrow(() -> new AccessDeniedException("Unable to resolve current authenticated user account."));
    }

    private Map<Long, String> resolveBatchNumbers(List<MiscCashCollection> items) {
        List<Long> batchIds = items.stream()
            .map(MiscCashCollection::getSettlementBatchId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (batchIds.isEmpty()) return Collections.emptyMap();
        Map<Long, String> map = new HashMap<>();
        batchRepository.findAllById(batchIds).forEach(b -> map.put(b.getId(), b.getSettlementNumber()));
        return map;
    }

    private CategoryDto toCategoryDto(MiscCollectionCategory c) {
        return new CategoryDto(
            c.getId(), c.getCode(), c.getName(), c.getDescription(),
            c.getApplicableSource(), c.isActive(), c.getDisplayOrder());
    }

    private MiscCollectionSummaryItemDto toSummaryDto(MiscCashCollection c, String settlementNumber) {
        return new MiscCollectionSummaryItemDto(
            c.getId(),
            c.getReferenceNumber(),
            c.getCategory().getId(),
            c.getCategory().getCode(),
            c.getCategory().getName(),
            c.getSourceType().name(),
            c.getEntryMode().name(),
            c.getEntryStatus().name(),
            c.getPayerName(),
            c.getPayerIdentifier(),
            c.getProgramName(),
            c.getSemester(),
            c.getSpecialityName(),
            c.getItemDescription(),
            c.getBuyerName(),
            c.getMemberCount(),
            c.getTotalAmount(),
            c.getOriginalAmount(),
            c.getPaymentDate(),
            c.getPaymentMode().name(),
            c.getOriginalPaymentMode().name(),
            c.getTransactionReference(),
            c.getRemarks(),
            c.getCollectedByUserId(),
            c.getCollectedByName(),
            c.getCurrentCustodianUserId(),
            c.getCurrentCustodianName(),
            c.getSettlementStatus(),
            c.getSettlementBatchId(),
            settlementNumber,
            c.getEditCount(),
            c.isAmountOrModeEdited(),
            c.getConfirmedByName(),
            c.getConfirmedAt(),
            c.getVoidedByName(),
            c.getVoidedAt(),
            c.getVoidReason(),
            c.getCreatedAt()
        );
    }

    private MiscCollectionDetailDto toDetailDto(
            MiscCashCollection c, List<MiscCashCollectionMember> members, String settlementNumber) {
        List<MemberLineDto> memberDtos = members.stream()
            .map(m -> new MemberLineDto(
                m.getId(), m.getMemberType(), m.getMemberId(),
                m.getMemberName(), m.getMemberIdentifier(), m.getAmount(), m.getRemarks()))
            .collect(Collectors.toList());
        return new MiscCollectionDetailDto(
            toSummaryDto(c, settlementNumber),
            c.getItemQuantity(),
            c.getItemUnit(),
            c.getBuyerPhone(),
            c.getStudentId(),
            c.getProgramId(),
            c.getCohortId(),
            c.getFacultyId(),
            c.getSpecialityId(),
            c.getLastEditedByName(),
            c.getLastEditedAt(),
            memberDtos
        );
    }

    private String trimToNull(String val) {
        if (val == null || val.isBlank()) return null;
        return val.trim();
    }

    private String csv(String val) {
        if (val == null) return "";
        String escaped = val.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }
}
