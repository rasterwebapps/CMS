package com.cms.dto;

import java.math.BigDecimal;
import java.util.List;

public record FeeExplorerResponse(
    List<StudentFeeSummary> students
) {
    public record StudentFeeSummary(
        Long studentId,
        String studentName,
        String rollNumber,
        String programName,
        Integer durationYears,
        BigDecimal totalFee,
        BigDecimal totalPaid,
        BigDecimal totalPending,
        BigDecimal totalPenalty,
        String allocationStatus,
        Integer yearOfStudy,
        String academicYearName,
        BigDecimal collectibleOutstanding,
        BigDecimal currentInstallmentDue,
        String admissionCategory,
        Integer currentTermNumber,
        String studentStatus,
        BigDecimal pendingClearanceAmount
    ) {
        public StudentFeeSummary(
            Long studentId, String studentName, String rollNumber, String programName,
            Integer durationYears, BigDecimal totalFee, BigDecimal totalPaid,
            BigDecimal totalPending, BigDecimal totalPenalty, String allocationStatus,
            Integer yearOfStudy, String academicYearName,
            BigDecimal collectibleOutstanding, BigDecimal currentInstallmentDue,
            String admissionCategory, Integer currentTermNumber, String studentStatus
        ) {
            this(studentId, studentName, rollNumber, programName, durationYears,
                totalFee, totalPaid, totalPending, totalPenalty, allocationStatus,
                yearOfStudy, academicYearName, collectibleOutstanding, currentInstallmentDue,
                admissionCategory, currentTermNumber, studentStatus, BigDecimal.ZERO);
        }
        public StudentFeeSummary(
            Long studentId, String studentName, String rollNumber, String programName,
            Integer durationYears, BigDecimal totalFee, BigDecimal totalPaid,
            BigDecimal totalPending, BigDecimal totalPenalty, String allocationStatus,
            Integer yearOfStudy, String academicYearName,
            BigDecimal collectibleOutstanding, BigDecimal currentInstallmentDue,
            String admissionCategory, Integer currentTermNumber
        ) {
            this(studentId, studentName, rollNumber, programName, durationYears,
                totalFee, totalPaid, totalPending, totalPenalty, allocationStatus,
                yearOfStudy, academicYearName, collectibleOutstanding, currentInstallmentDue,
                admissionCategory, currentTermNumber, null);
        }

        public StudentFeeSummary(
            Long studentId, String studentName, String rollNumber, String programName,
            Integer durationYears, BigDecimal totalFee, BigDecimal totalPaid,
            BigDecimal totalPending, BigDecimal totalPenalty, String allocationStatus,
            Integer yearOfStudy, String academicYearName,
            BigDecimal collectibleOutstanding, BigDecimal currentInstallmentDue
        ) {
            this(studentId, studentName, rollNumber, programName, durationYears,
                totalFee, totalPaid, totalPending, totalPenalty, allocationStatus,
                yearOfStudy, academicYearName, collectibleOutstanding, currentInstallmentDue,
                null, null, null);
        }
    }
}
