package com.cms.dto.certificate;

import java.util.List;

public record CertificateBulkIssueResponse(
    int totalRequested,
    int issuedCount,
    int skippedOrFailedCount,
    List<Long> issuedCertificateIds,
    List<ItemResult> results
) {
    public record ItemResult(
        Long studentId,
        String studentName,
        boolean issued,
        Long certificateId,
        String certificateNumber,
        String error
    ) {}
}
