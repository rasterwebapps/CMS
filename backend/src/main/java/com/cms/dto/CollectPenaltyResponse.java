package com.cms.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.cms.model.enums.PaymentMode;

public record CollectPenaltyResponse(
    String receiptNumber,
    Long penaltyId,
    Long studentId,
    String studentName,
    String rollNumber,
    String installmentLabel,
    BigDecimal amountPaid,
    LocalDate paymentDate,
    PaymentMode paymentMode,
    String transactionReference,
    String remarks,
    String feeCategory,
    String collectedBy,
    Instant createdAt,
    PenaltyResponse updatedPenalties
) {}
