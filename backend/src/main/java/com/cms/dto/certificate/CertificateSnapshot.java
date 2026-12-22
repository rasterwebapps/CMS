package com.cms.dto.certificate;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Immutable frozen snapshot persisted in {@code student_certificates.snapshot_json} at issuance time.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CertificateSnapshot(
    // Institution letterhead
    String collegeName,
    String shortCode,
    String trustName,
    String registrationNumber,
    String govtApproval,
    String affiliatingUniversity,
    String recognitionDetails,
    String address,
    String phone,
    String email,
    String website,
    String letterheadMode,
    int preprintedTopMarginMm,
    // Certificate identifiers
    String certificateType,
    String certificateNumber,
    int version,
    // Student identity
    String studentFullName,
    String fatherName,
    String motherName,
    String gender,
    LocalDate dateOfBirth,
    String dateOfBirthInWords,
    String nationality,
    String religion,
    String communityCategory,
    String admissionNumber,
    String rollNumber,
    String universityRegistrationNumber,
    // Course & duration
    String courseFullName,
    String courseShortName,
    String courseCode,
    int durationYears,
    String durationInWordsUpper,
    String durationInWordsLower,
    // Certificate dates & statements
    LocalDate courseStartDate,
    LocalDate dateOfLeaving,
    LocalDate issueDate,
    String promotionQualification,
    String reasonForLeaving,
    String conductAndCharacter
) {}
