package com.cms.controller;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cms.dto.certificate.CertificateApprovalDecisionRequest;
import com.cms.dto.certificate.CertificateApprovalRequestResponse;
import com.cms.dto.certificate.CertificateBatchPrintRequest;
import com.cms.dto.certificate.CertificateBulkIssueRequest;
import com.cms.dto.certificate.CertificateBulkIssueResponse;
import com.cms.dto.certificate.CertificateBulkPreviewRow;
import com.cms.dto.certificate.CertificateCancelRequest;
import com.cms.dto.certificate.CertificateEligibilityResponse;
import com.cms.dto.certificate.CertificateGraduatedStudentOption;
import com.cms.dto.certificate.CertificateIssueRequest;
import com.cms.dto.certificate.CertificateReissueRequest;
import com.cms.dto.certificate.CertificateResponse;
import com.cms.dto.certificate.CertificateSummaryStats;
import com.cms.model.enums.CertificateApprovalRequestType;
import com.cms.model.enums.CertificateApprovalStatus;
import com.cms.model.enums.CertificateStatus;
import com.cms.model.enums.CertificateType;
import com.cms.model.enums.StudentStatus;
import com.cms.service.CertificateExportService;
import com.cms.service.StudentCertificateService;
import com.cms.util.export.ExportMetadata;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/certificates")
public class StudentCertificateController {

    private final StudentCertificateService certificateService;
    private final CertificateExportService exportService;

    public StudentCertificateController(
            StudentCertificateService certificateService,
            CertificateExportService exportService) {
        this.certificateService = certificateService;
        this.exportService = exportService;
    }

    @GetMapping("/summary")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<CertificateSummaryStats> getSummary() {
        return ResponseEntity.ok(certificateService.getSummaryStats());
    }

    @GetMapping
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<Page<CertificateResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) CertificateType certificateType,
            @RequestParam(required = false) CertificateStatus status,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long cohortId,
            @PageableDefault(size = 20, sort = "issuedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(certificateService.findPage(search, certificateType, status, courseId, cohortId, pageable));
    }

    @GetMapping({"/graduated-students", "/eligible-students"})
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<Page<CertificateGraduatedStudentOption>> searchGraduatedStudents(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long academicYearId,
            @RequestParam(required = false) Long programId,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) CertificateType certificateType,
            @RequestParam(required = false) StudentStatus studentStatus,
            @RequestParam(defaultValue = "false") boolean recentOnly,
            @RequestParam(defaultValue = "180") int recentDays,
            @RequestParam(defaultValue = "true") boolean excludeAlreadyIssued,
            @PageableDefault(size = 15) Pageable pageable) {
        int clampedSize = Math.min(Math.max(pageable.getPageSize(), 1), 100);
        int clampedDays = Math.min(Math.max(recentDays, 1), 3650);
        Sort sort = pageable.getSort().isSorted()
            ? Sort.by(pageable.getSort().stream()
                .map(o -> new Sort.Order(o.getDirection(), o.getProperty()))
                .toList())
            : Sort.unsorted();
        Pageable bounded = PageRequest.of(Math.max(pageable.getPageNumber(), 0), clampedSize, sort);
        return ResponseEntity.ok(
            certificateService.searchGraduatedStudents(
                search, academicYearId, programId, courseId,
                certificateType, studentStatus, recentOnly, clampedDays, excludeAlreadyIssued, bounded));
    }

    @GetMapping("/eligibility")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<CertificateEligibilityResponse> checkEligibility(
            @RequestParam Long studentId,
            @RequestParam CertificateType certificateType) {
        return ResponseEntity.ok(certificateService.checkEligibility(studentId, certificateType));
    }

    @GetMapping("/history")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<List<CertificateResponse>> history(
            @RequestParam Long studentId,
            @RequestParam CertificateType certificateType) {
        return ResponseEntity.ok(certificateService.getVersionHistory(studentId, certificateType));
    }

    @PostMapping("/issue")
    @PreAuthorize("@perm.has('CERTIFICATE_ISSUE')")
    public ResponseEntity<CertificateResponse> issue(@Valid @RequestBody CertificateIssueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(certificateService.issueCertificate(request));
    }

    @PostMapping("/{id}/reissue")
    @PreAuthorize("@perm.has('CERTIFICATE_REISSUE_APPROVE')")
    public ResponseEntity<CertificateResponse> reissueDirect(
            @PathVariable Long id,
            @Valid @RequestBody CertificateReissueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(certificateService.reissueCertificateDirect(id, request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("@perm.has('CERTIFICATE_CANCEL')")
    public ResponseEntity<CertificateResponse> cancel(
            @PathVariable Long id,
            @Valid @RequestBody CertificateCancelRequest request) {
        return ResponseEntity.ok(certificateService.cancelCertificate(id, request.reason()));
    }

    @GetMapping("/{id}/preview")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<byte[]> preview(@PathVariable Long id) {
        StudentCertificateService.DownloadedPdf pdf = certificateService.previewPdf(id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + pdf.fileName() + "\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf.bytes());
    }

    @PostMapping("/batch-preview")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<byte[]> batchPreview(@Valid @RequestBody CertificateBatchPrintRequest request) {
        StudentCertificateService.DownloadedPdf pdf = certificateService.previewBatchMergedPdf(request.certificateIds());
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + pdf.fileName() + "\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf.bytes());
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        StudentCertificateService.DownloadedPdf pdf = certificateService.downloadPdf(id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.fileName() + "\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf.bytes());
    }

    @PostMapping("/batch-print")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<byte[]> batchPrint(@Valid @RequestBody CertificateBatchPrintRequest request) {
        StudentCertificateService.DownloadedPdf pdf = certificateService.downloadBatchMergedPdf(request.certificateIds());
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.fileName() + "\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf.bytes());
    }

    @GetMapping("/bulk-preview")
    @PreAuthorize("@perm.has('CERTIFICATE_ISSUE')")
    public ResponseEntity<List<CertificateBulkPreviewRow>> bulkPreview(
            @RequestParam Long cohortId,
            @RequestParam CertificateType certificateType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateOfLeaving) {
        return ResponseEntity.ok(certificateService.getBulkPreview(cohortId, certificateType, dateOfLeaving));
    }

    @PostMapping("/bulk-issue")
    @PreAuthorize("@perm.has('CERTIFICATE_ISSUE')")
    public ResponseEntity<CertificateBulkIssueResponse> bulkIssue(
            @Valid @RequestBody CertificateBulkIssueRequest request) {
        return ResponseEntity.ok(certificateService.bulkIssue(request));
    }

    // ── Maker-Checker Approval Requests ──────────────────────────────────────

    @GetMapping("/approvals")
    @PreAuthorize("@perm.has('CERTIFICATE_VIEW')")
    public ResponseEntity<Page<CertificateApprovalRequestResponse>> listApprovals(
            @RequestParam(required = false) CertificateApprovalStatus status,
            @RequestParam(required = false) CertificateApprovalRequestType requestType,
            @PageableDefault(size = 20, sort = "requestedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(certificateService.findApprovalRequestsPage(status, requestType, pageable));
    }

    @PostMapping("/approvals/clearance-override")
    @PreAuthorize("@perm.has('CERTIFICATE_ISSUE')")
    public ResponseEntity<CertificateApprovalRequestResponse> requestClearanceOverride(
            @Valid @RequestBody CertificateIssueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(certificateService.submitClearanceOverrideRequest(request));
    }

    @PostMapping("/approvals/reissue/{targetCertId}")
    @PreAuthorize("@perm.has('CERTIFICATE_ISSUE')")
    public ResponseEntity<CertificateApprovalRequestResponse> requestEditedReissue(
            @PathVariable Long targetCertId,
            @Valid @RequestBody CertificateReissueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(certificateService.submitEditedReissueRequest(targetCertId, request));
    }

    @PostMapping("/approvals/{id}/approve")
    @PreAuthorize("@perm.has('CERTIFICATE_CLEARANCE_OVERRIDE') or @perm.has('CERTIFICATE_REISSUE_APPROVE')")
    public ResponseEntity<CertificateApprovalRequestResponse> approve(
            @PathVariable Long id,
            @RequestBody(required = false) CertificateApprovalDecisionRequest decision) {
        return ResponseEntity.ok(certificateService.approveRequest(id, decision));
    }

    @PostMapping("/approvals/{id}/reject")
    @PreAuthorize("@perm.has('CERTIFICATE_CLEARANCE_OVERRIDE') or @perm.has('CERTIFICATE_REISSUE_APPROVE')")
    public ResponseEntity<CertificateApprovalRequestResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody CertificateCancelRequest request) {
        return ResponseEntity.ok(certificateService.rejectRequest(id, request.reason()));
    }

    @PostMapping("/approvals/{id}/withdraw")
    @PreAuthorize("@perm.has('CERTIFICATE_ISSUE') or @perm.has('CERTIFICATE_CLEARANCE_OVERRIDE') or @perm.has('CERTIFICATE_REISSUE_APPROVE')")
    public ResponseEntity<CertificateApprovalRequestResponse> withdraw(@PathVariable Long id) {
        return ResponseEntity.ok(certificateService.withdrawRequest(id));
    }

    // ── Register Export (Excel + PDF) ────────────────────────────────────────

    @GetMapping("/export")
    @PreAuthorize("@perm.has('CERTIFICATE_EXPORT')")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "excel") String format,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) CertificateType certificateType,
            @RequestParam(required = false) CertificateStatus status,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long cohortId) throws IOException {
        Pageable all = PageRequest.of(0, 5000, Sort.by(Sort.Direction.DESC, "issuedAt"));
        List<CertificateResponse> rows = certificateService.findAllForExport(
            search, certificateType, status, courseId, cohortId, all);

        if ("pdf".equalsIgnoreCase(format)) {
            ExportMetadata meta = ExportMetadata.of("Certificates Register")
                .filter("Type", certificateType != null ? certificateType.getDisplayName() : null)
                .filter("Status", status != null ? status.name() : null)
                .filter("Search", search != null ? search.trim() : null)
                .sort("Issued At", Sort.Direction.DESC);
            byte[] pdf = exportService.exportPdf(rows, meta);
            return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"certificates-register.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
        }

        byte[] xlsx = exportService.exportExcel(rows);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"certificates-register.xlsx\"")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .body(xlsx);
    }
}
