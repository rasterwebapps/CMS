package com.cms.dto.certificate;

import java.time.LocalDate;
import java.util.List;

import com.cms.model.enums.CertificateType;

public record CertificateEligibilityResponse(
    Long studentId,
    String studentName,
    String admissionNumber,
    String universityRegistrationNumber,
    String studentStatus,
    String graduationVerification, // SYSTEM_VERIFIED or LEGACY_MANUAL
    String courseName,
    String courseCode,
    String cohortName,
    CertificateType certificateType,
    boolean eligibleToIssueDirectly,
    boolean profileComplete,
    List<String> profileIssues,
    CertificateClearanceSummary clearance,
    LocalDate defaultCourseStartDate,
    String courseStartDateSource,
    LocalDate defaultDateOfLeaving,
    String dateOfLeavingSource,
    LocalDate defaultIssueDate,
    String previewCertificateNumber,
    Long activeCertificateId,
    String activeCertificateNumber,
    boolean hasPendingApprovalRequest,
    Long pendingApprovalRequestId,
    String siblingSyncWarning
) {}
