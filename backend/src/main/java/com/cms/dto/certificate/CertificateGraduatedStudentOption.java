package com.cms.dto.certificate;

import java.time.LocalDate;

public record CertificateGraduatedStudentOption(
    Long id,
    String firstName,
    String lastName,
    String fullName,
    String admissionNumber,
    String rollNumber,
    String universityRegistrationNumber,
    String programName,
    String courseName,
    String cohortName,
    String academicYearName,
    String status,
    LocalDate leavingDate
) {
    public CertificateGraduatedStudentOption(
            Long id,
            String firstName,
            String lastName,
            String fullName,
            String admissionNumber,
            String universityRegistrationNumber,
            String programName,
            String courseName,
            String cohortName,
            String academicYearName,
            String status,
            LocalDate leavingDate) {
        this(
            id,
            firstName,
            lastName,
            fullName,
            admissionNumber,
            null,
            universityRegistrationNumber,
            programName,
            courseName,
            cohortName,
            academicYearName,
            status,
            leavingDate
        );
    }

    public CertificateGraduatedStudentOption(
            Long id,
            String firstName,
            String lastName,
            String fullName,
            String admissionNumber,
            String universityRegistrationNumber,
            String programName,
            String courseName,
            String cohortName,
            String academicYearName,
            String status) {
        this(
            id,
            firstName,
            lastName,
            fullName,
            admissionNumber,
            null,
            universityRegistrationNumber,
            programName,
            courseName,
            cohortName,
            academicYearName,
            status,
            null
        );
    }
}
