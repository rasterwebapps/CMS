package com.cms.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.cms.model.enums.PaymentMode;

public record CollectPaymentResponse(
    String receiptNumber,
    Long studentId,
    String studentName,
    String rollNumber,
    BigDecimal amountPaid,
    LocalDate paymentDate,
    PaymentMode paymentMode,
    String transactionReference,
    String remarks,
    String allocationSummary,
    List<SemesterPaymentDetail> installmentBreakdown,
    /** TUITION_ONLY | TUITION_AND_HOSTEL */
    String feeCategory,
    Instant createdAt,
    /** Amount paid that exceeded all pending installments — zero when fully allocated */
    BigDecimal surplusAmount,
    /** Full name of the staff member who collected this payment. */
    String collectedBy,
    /** RECEIPT (immediate realization) | INSTRUMENT_ACK (deferred cheque/DD acknowledgment) */
    String submissionType,
    /** Provisional acknowledgment number (ACK-YYYY-NNNNN) for deferred Cheque/DD submissions */
    String acknowledgmentNumber,
    /** PaymentInstrument ID for deferred Cheque/DD submissions */
    Long instrumentId,
    /** RECEIVED | CLEARED | etc. */
    String instrumentStatus
) {
    /** Backward-compatible 15-arg constructor for immediate realized receipts. */
    public CollectPaymentResponse(
        String receiptNumber,
        Long studentId,
        String studentName,
        String rollNumber,
        BigDecimal amountPaid,
        LocalDate paymentDate,
        PaymentMode paymentMode,
        String transactionReference,
        String remarks,
        String allocationSummary,
        List<SemesterPaymentDetail> installmentBreakdown,
        String feeCategory,
        Instant createdAt,
        BigDecimal surplusAmount,
        String collectedBy
    ) {
        this(receiptNumber, studentId, studentName, rollNumber, amountPaid, paymentDate,
            paymentMode, transactionReference, remarks, allocationSummary, installmentBreakdown,
            feeCategory, createdAt, surplusAmount, collectedBy,
            "RECEIPT", null, null, null);
    }
}
