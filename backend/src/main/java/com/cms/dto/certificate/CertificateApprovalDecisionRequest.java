package com.cms.dto.certificate;

public record CertificateApprovalDecisionRequest(
    String remarks,
    boolean acknowledgeDuesIncrease
) {}
