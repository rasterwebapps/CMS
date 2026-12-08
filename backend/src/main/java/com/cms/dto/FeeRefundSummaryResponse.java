package com.cms.dto;

import java.math.BigDecimal;

public record FeeRefundSummaryResponse(
    Long id,
    String originalReceiptNumber,
    String entityType,            // STUDENT | ENQUIRY
    String studentName,           // payee display name (student full name or enquiry person name)
    String rollNumber,
    String admissionNumber,
    String programName,
    Long academicYearId,
    String academicYearName,
    BigDecimal refundAmount,
    String reason,
    String requestedBy,
    String requestedAt,           // ISO-8601 instant string
    String status,                // PENDING | APPROVED | REJECTED
    String source,                 // MANUAL | AUTO_EXCESS — AUTO_EXCESS cannot be rejected
    // Set on APPROVED
    String refundNumber,
    String paymentMode,
    String paymentDate,           // ISO date string yyyy-MM-dd
    String transactionReference,
    String approvedBy,
    String approvedAt,            // ISO-8601 instant string
    // Set on REJECTED
    String rejectionReason,
    // Settlement & instrument clearance guardrails for the Refunds UI
    String originalReceiptSettlementStatus,
    String originalInstrumentStatus
) {
    public FeeRefundSummaryResponse(
            Long id, String originalReceiptNumber, String entityType, String studentName,
            String rollNumber, String admissionNumber, String programName,
            Long academicYearId, String academicYearName, BigDecimal refundAmount,
            String reason, String requestedBy, String requestedAt, String status, String source,
            String refundNumber, String paymentMode, String paymentDate, String transactionReference,
            String approvedBy, String approvedAt, String rejectionReason) {
        this(id, originalReceiptNumber, entityType, studentName, rollNumber, admissionNumber, programName,
            academicYearId, academicYearName, refundAmount, reason, requestedBy, requestedAt, status, source,
            refundNumber, paymentMode, paymentDate, transactionReference, approvedBy, approvedAt, rejectionReason,
            null, null);
    }
}
