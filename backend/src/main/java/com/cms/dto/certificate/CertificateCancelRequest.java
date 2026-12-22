package com.cms.dto.certificate;

import jakarta.validation.constraints.NotBlank;

public record CertificateCancelRequest(
    @NotBlank(message = "Cancellation reason is required")
    String reason
) {}
