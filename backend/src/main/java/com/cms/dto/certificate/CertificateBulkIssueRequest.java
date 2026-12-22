package com.cms.dto.certificate;

import java.time.LocalDate;
import java.util.List;

import com.cms.model.enums.CertificateType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CertificateBulkIssueRequest(
    @NotNull(message = "Certificate type is required")
    CertificateType certificateType,

    @NotEmpty(message = "At least one student must be selected")
    List<Long> studentIds,

    @NotNull(message = "Date of leaving is required")
    LocalDate dateOfLeaving,

    @NotNull(message = "Date of issue is required")
    LocalDate issueDate,

    @NotBlank(message = "Conduct and character is required")
    @Size(max = 30)
    String conductAndCharacter,

    @Size(max = 150)
    String reasonForLeaving,

    @Size(max = 150)
    String promotionQualification
) {}
