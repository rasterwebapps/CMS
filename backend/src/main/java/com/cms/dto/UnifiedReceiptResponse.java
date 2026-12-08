package com.cms.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record UnifiedReceiptResponse(
    Long id,
    String receiptNumber,
    String payerType,           // STUDENT | ENQUIRY
    Long payerId,
    String payerName,
    String payerIdentifier,     // roll number for students, null for enquiries
    String admissionNumber,
    String programName,
    Long academicYearId,
    String academicYearName,
    BigDecimal amountPaid,
    LocalDate paymentDate,
    String paymentMode,
    String transactionReference,
    String remarks,
    String installmentsCovered,
    String collectedBy,
    /** TUITION_ONLY | TUITION_AND_HOSTEL — null for pre-enrollment receipts */
    String feeCategory,
    Instant createdAt,
    /** PAYMENT | REFUND — distinguishes original receipts from reversal records */
    String receiptType,
    /** True when the original payment receipt has already been refunded (APPROVED). */
    boolean refunded,
    /** PENDING | APPROVED for payment receipts with active refund workflow; otherwise null. */
    String refundStatus,
    /** Settlement & Cheque/DD metadata */
    String settlementStatus,
    String instrumentBankName,
    String instrumentBranch,
    LocalDate instrumentDate,
    String drawerName,
    String instrumentStatus,
    String bounceReason,
    String bankReturnMemoRef,
    /** Dual-date traceability for cleared Cheque/DD receipts */
    String acknowledgmentNumber,
    LocalDate submittedDate
) {
    public UnifiedReceiptResponse(
            Long id, String receiptNumber, String payerType, Long payerId, String payerName,
            String payerIdentifier, String admissionNumber, String programName,
            Long academicYearId, String academicYearName, BigDecimal amountPaid,
            LocalDate paymentDate, String paymentMode, String transactionReference,
            String remarks, String installmentsCovered, String collectedBy,
            String feeCategory, Instant createdAt, String receiptType,
            boolean refunded, String refundStatus,
            String settlementStatus, String instrumentBankName, String instrumentBranch,
            LocalDate instrumentDate, String drawerName, String instrumentStatus,
            String bounceReason, String bankReturnMemoRef) {
        this(id, receiptNumber, payerType, payerId, payerName, payerIdentifier, admissionNumber,
            programName, academicYearId, academicYearName, amountPaid, paymentDate, paymentMode,
            transactionReference, remarks, installmentsCovered, collectedBy, feeCategory, createdAt,
            receiptType, refunded, refundStatus, settlementStatus, instrumentBankName, instrumentBranch,
            instrumentDate, drawerName, instrumentStatus, bounceReason, bankReturnMemoRef, null, null);
    }

    public UnifiedReceiptResponse(
            Long id, String receiptNumber, String payerType, Long payerId, String payerName,
            String payerIdentifier, String admissionNumber, String programName,
            Long academicYearId, String academicYearName, BigDecimal amountPaid,
            LocalDate paymentDate, String paymentMode, String transactionReference,
            String remarks, String installmentsCovered, String collectedBy,
            String feeCategory, Instant createdAt, String receiptType,
            boolean refunded, String refundStatus) {
        this(id, receiptNumber, payerType, payerId, payerName, payerIdentifier, admissionNumber,
            programName, academicYearId, academicYearName, amountPaid, paymentDate, paymentMode,
            transactionReference, remarks, installmentsCovered, collectedBy, feeCategory, createdAt,
            receiptType, refunded, refundStatus, null, null, null, null, null, null, null, null, null, null);
    }
}
