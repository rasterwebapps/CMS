package com.cms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CourseRequest(
    @NotBlank(message = "Name is required")
    @Size(max = 255, message = "Name must not exceed 255 characters")
    String name,

    @NotBlank(message = "Code is required")
    @Size(max = 50, message = "Code must not exceed 50 characters")
    String code,

    @Size(max = 255, message = "Specialization must not exceed 255 characters")
    String specialization,

    @NotBlank(message = "Roll number code is required")
    @Size(min = 2, max = 2, message = "Roll number code must be exactly 2 characters")
    String rollNumberCode,

    @NotNull(message = "Program ID is required")
    Long programId,

    Boolean isActive,

    @Size(max = 200, message = "Certificate full name must not exceed 200 characters")
    String certificateFullName,

    @Size(max = 100, message = "Certificate short name must not exceed 100 characters")
    String certificateShortName,

    @Size(max = 30, message = "Certificate code must not exceed 30 characters")
    String certificateCode,

    Integer certificateDurationYears
) {
    public CourseRequest(String name, String code, String specialization, String rollNumberCode,
                         Long programId, Boolean isActive) {
        this(name, code, specialization, rollNumberCode, programId, isActive, null, null, null, null);
    }

    public CourseRequest(String name, String code, String specialization, String rollNumberCode, Long programId) {
        this(name, code, specialization, rollNumberCode, programId, null, null, null, null, null);
    }
}
