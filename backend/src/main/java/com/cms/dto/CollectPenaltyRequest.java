package com.cms.dto;

import java.time.LocalDate;

import com.cms.model.enums.PaymentMode;

import jakarta.validation.constraints.NotNull;

public record CollectPenaltyRequest(
    @NotNull(message = "Payment date is required")
    LocalDate paymentDate,

    @NotNull(message = "Payment mode is required")
    PaymentMode paymentMode,

    String transactionReference,

    String remarks
) {}
