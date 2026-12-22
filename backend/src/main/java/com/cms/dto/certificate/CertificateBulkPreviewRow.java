package com.cms.dto.certificate;

import java.time.LocalDate;
import java.util.List;

public record CertificateBulkPreviewRow(
    Long studentId,
    String studentName,
    String admissionNumber,
    String universityRegistrationNumber,
    String graduationVerification,
    boolean selectable,
    boolean alreadyIssued,
    String activeCertificateNumber,
    boolean profileComplete,
    boolean clearancePassed,
    List<String> blockReasons,
    LocalDate defaultCourseStartDate,
    String courseStartDateSource,
    LocalDate defaultDateOfLeaving,
    String previewCertificateNumber
) {}
