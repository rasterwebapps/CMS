package com.cms.dto.certificate;

import java.time.Instant;
import java.util.List;

import com.cms.model.enums.CertificateApprovalRequestType;
import com.cms.model.enums.CertificateApprovalStatus;
import com.cms.model.enums.CertificateType;

public record CertificateApprovalRequestResponse(
    Long id,
    CertificateApprovalRequestType requestType,
    CertificateApprovalStatus status,
    Long studentId,
    String studentName,
    String admissionNumber,
    String universityRegistrationNumber,
    String courseName,
    String cohortName,
    CertificateType certificateType,
    Long targetCertificateId,
    String targetCertificateNumber,
    String proposedPayloadJson,
    String clearanceSnapshotJson,
    CertificateClearanceSummary liveClearance,
    boolean duesIncreasedSinceRequest,
    List<FieldDiff> fieldDiffs,
    String requestReason,
    String requestedBy,
    Instant requestedAt,
    String reviewedBy,
    Instant reviewedAt,
    String reviewRemarks,
    Long resultingCertificateId,
    String resultingCertificateNumber
) {
    public record FieldDiff(String fieldLabel, String previousValue, String proposedValue) {}
}
