package com.cms.dto.certificate;

public record CertificateSummaryStats(
    long activeTransferCertificates,
    long activeCourseCompletionCertificates,
    long pendingApprovalRequests,
    long supersededOrCancelledCount
) {}
