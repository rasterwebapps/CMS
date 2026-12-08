package com.cms.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.cms.model.enums.ChequeBounceReasonCode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class PaymentInstrumentDtos {

    private PaymentInstrumentDtos() {}

    public record PaymentInstrumentSummaryDto(
        Long id,
        String acknowledgmentNumber,
        Long studentId,
        String studentName,
        String rollNumber,
        String admissionNumber,
        String programName,
        String instrumentType,
        String instrumentNumber,
        String bankName,
        String branchName,
        LocalDate instrumentDate,
        String drawerName,
        BigDecimal amount,
        String collectionType,
        boolean allowExcess,
        LocalDate submittedDate,
        String remarks,
        String feeCategory,
        Long collectedByUserId,
        String collectedByName,
        Long currentCustodianUserId,
        String currentCustodianName,
        Long settlementBatchId,
        String settlementNumber,
        Long bankDepositId,
        String bankDepositNumber,
        String depositBankName,
        String depositChallanNumber,
        LocalDate bankDepositDate,
        String status,
        Long receiptId,
        String receiptNumber,
        Instant clearedAt,
        String clearedByName,
        LocalDate bankValueDate,
        String clearanceRemarks,
        Instant bouncedAt,
        String bouncedByName,
        String bounceReasonCode,
        String bounceRemarks,
        String bankReturnMemoRef,
        Instant cancelledAt,
        String cancelledByName,
        String cancellationReason,
        Instant createdAt
    ) {}

    public record InstrumentKpiSummaryDto(
        long receivedCount,
        BigDecimal receivedAmount,
        long inTransitCount,
        BigDecimal inTransitAmount,
        long acknowledgedCount,
        BigDecimal acknowledgedAmount,
        long bankDepositedCount,
        BigDecimal bankDepositedAmount,
        long clearedCount,
        BigDecimal clearedAmount,
        long bouncedCount,
        BigDecimal bouncedAmount,
        long cancelledCount,
        BigDecimal cancelledAmount,
        long legacyPendingCount
    ) {}

    public record RecordInstrumentDepositRequest(
        @NotEmpty List<Long> instrumentIds,
        @NotBlank String bankName,
        @NotBlank String bankAccountNumber,
        @NotNull LocalDate depositDate,
        @NotBlank String depositMode,
        @NotBlank String challanNumber,
        String utrReference,
        String remarks
    ) {}

    public record ClearInstrumentRequest(
        @NotNull LocalDate bankValueDate,
        String remarks
    ) {}

    public record ClearInstrumentResponse(
        PaymentInstrumentSummaryDto instrument,
        CollectPaymentResponse realizedPayment
    ) {}

    public record BounceInstrumentRequest(
        @NotNull ChequeBounceReasonCode bounceReasonCode,
        @NotBlank String bankReturnMemoRef,
        @NotBlank @Size(min = 5) String bounceRemarks
    ) {}

    public record CancelInstrumentRequest(
        @NotBlank @Size(min = 5) String reason
    ) {}
}
