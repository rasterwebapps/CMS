package com.cms.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cms.dto.MiscCashCollectionDtos.*;
import com.cms.model.enums.MiscCollectionEntryStatus;
import com.cms.model.enums.MiscCollectionPaymentMode;
import com.cms.model.enums.MiscCollectionSourceType;
import com.cms.service.MiscCashCollectionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/finance/misc-collections")
public class MiscCashCollectionController {

    private final MiscCashCollectionService service;

    public MiscCashCollectionController(MiscCashCollectionService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@perm.hasAny('MISC_COLLECTION_VIEW','MISC_COLLECTION_CREATE','MISC_COLLECTION_VOID')")
    public ResponseEntity<Page<MiscCollectionSummaryItemDto>> list(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) MiscCollectionSourceType sourceType,
            @RequestParam(required = false) MiscCollectionEntryStatus entryStatus,
            @RequestParam(required = false) MiscCollectionPaymentMode paymentMode,
            @RequestParam(required = false) String settlementStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, Math.min(size, 200),
            Sort.by(Sort.Direction.DESC, "paymentDate").and(Sort.by(Sort.Direction.DESC, "id")));
        return ResponseEntity.ok(service.searchCollections(
            categoryId, sourceType, entryStatus, paymentMode, settlementStatus,
            fromDate, toDate, search, pageable));
    }

    @GetMapping("/summary")
    @PreAuthorize("@perm.hasAny('MISC_COLLECTION_VIEW','MISC_COLLECTION_CREATE','MISC_COLLECTION_VOID')")
    public ResponseEntity<MiscCollectionKpiSummaryDto> summary(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) MiscCollectionSourceType sourceType,
            @RequestParam(required = false) MiscCollectionPaymentMode paymentMode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(service.getSummary(
            categoryId, sourceType, paymentMode, fromDate, toDate, search));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@perm.hasAny('MISC_COLLECTION_VIEW','MISC_COLLECTION_CREATE','MISC_COLLECTION_VOID')")
    public ResponseEntity<MiscCollectionDetailDto> getDetail(@PathVariable Long id) {
        return ResponseEntity.ok(service.getCollectionDetail(id));
    }

    @PostMapping
    @PreAuthorize("@perm.has('MISC_COLLECTION_CREATE')")
    public ResponseEntity<MiscCollectionDetailDto> saveDraft(@Valid @RequestBody SaveMiscCollectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.saveDraft(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@perm.hasAny('MISC_COLLECTION_EDIT','MISC_COLLECTION_VOID')")
    public ResponseEntity<MiscCollectionDetailDto> updateDraft(
            @PathVariable Long id,
            @Valid @RequestBody SaveMiscCollectionRequest request) {
        return ResponseEntity.ok(service.updateDraft(id, request));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("@perm.has('MISC_COLLECTION_CONFIRM')")
    public ResponseEntity<MiscCollectionDetailDto> confirm(@PathVariable Long id) {
        return ResponseEntity.ok(service.confirmCollection(id));
    }

    @PostMapping("/{id}/void")
    @PreAuthorize("@perm.has('MISC_COLLECTION_VOID')")
    public ResponseEntity<MiscCollectionDetailDto> voidEntry(
            @PathVariable Long id,
            @Valid @RequestBody VoidMiscCollectionRequest request) {
        return ResponseEntity.ok(service.voidCollection(id, request));
    }

    @GetMapping("/export")
    @PreAuthorize("@perm.has('MISC_COLLECTION_EXPORT')")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) MiscCollectionSourceType sourceType,
            @RequestParam(required = false) MiscCollectionEntryStatus entryStatus,
            @RequestParam(required = false) MiscCollectionPaymentMode paymentMode,
            @RequestParam(required = false) String settlementStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search) {
        byte[] csvBytes = service.exportCsv(
            categoryId, sourceType, entryStatus, paymentMode, settlementStatus, fromDate, toDate, search);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"misc-cash-collections.csv\"")
            .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
            .body(csvBytes);
    }

    @GetMapping("/rosters/students")
    @PreAuthorize("@perm.hasAny('MISC_COLLECTION_CREATE','MISC_COLLECTION_EDIT')")
    public ResponseEntity<List<RosterMemberDto>> getStudentRoster(
            @RequestParam Long programId,
            @RequestParam(required = false) Integer semester,
            @RequestParam(required = false) Long cohortId) {
        return ResponseEntity.ok(service.getClassStudentRoster(programId, semester, cohortId));
    }

    @GetMapping("/rosters/faculty")
    @PreAuthorize("@perm.hasAny('MISC_COLLECTION_CREATE','MISC_COLLECTION_EDIT')")
    public ResponseEntity<List<RosterMemberDto>> getFacultyRoster(
            @RequestParam(required = false) Long specialityId) {
        return ResponseEntity.ok(service.getFacultyRoster(specialityId));
    }

    @GetMapping("/categories")
    @PreAuthorize("@perm.hasAny('MISC_COLLECTION_VIEW','MISC_COLLECTION_CREATE','MISC_COLLECTION_EDIT','MISC_COLLECTION_CATEGORY_MANAGE')")
    public ResponseEntity<List<CategoryDto>> listCategories(
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(service.listCategories(activeOnly));
    }

    @PostMapping("/categories")
    @PreAuthorize("@perm.has('MISC_COLLECTION_CATEGORY_MANAGE')")
    public ResponseEntity<CategoryDto> createCategory(@Valid @RequestBody CreateCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCategory(request));
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("@perm.has('MISC_COLLECTION_CATEGORY_MANAGE')")
    public ResponseEntity<CategoryDto> updateCategory(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCategoryRequest request) {
        return ResponseEntity.ok(service.updateCategory(id, request));
    }
}
