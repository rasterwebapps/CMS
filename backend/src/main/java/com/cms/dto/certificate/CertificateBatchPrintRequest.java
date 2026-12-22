package com.cms.dto.certificate;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record CertificateBatchPrintRequest(
    @NotEmpty(message = "At least one certificate ID is required")
    @Size(max = 100, message = "Maximum 100 certificates can be merged in a single batch print")
    List<Long> certificateIds
) {}
