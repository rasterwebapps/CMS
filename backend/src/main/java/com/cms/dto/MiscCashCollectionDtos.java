package com.cms.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.cms.model.enums.MiscCollectionEntryMode;
import com.cms.model.enums.MiscCollectionPaymentMode;
import com.cms.model.enums.MiscCollectionSourceType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class MiscCashCollectionDtos {

    private MiscCashCollectionDtos() {}

    public record CategoryDto(
        Long id,
        String code,
        String name,
        String description,
        String applicableSource,
        boolean active,
        int displayOrder
    ) {}

    public record CreateCategoryRequest(
        @NotBlank @Size(max = 60) String code,
        @NotBlank @Size(max = 150) String name,
        @Size(max = 500) String description,
        @NotBlank String applicableSource,
        Integer displayOrder
    ) {}

    public record UpdateCategoryRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 500) String description,
        @NotBlank String applicableSource,
        boolean active,
        Integer displayOrder
    ) {}

    public record MemberLineInput(
        @NotNull Long memberId,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
        @Size(max = 255) String remarks
    ) {}

    public record MemberLineDto(
        Long id,
        String memberType,
        Long memberId,
        String memberName,
        String memberIdentifier,
        BigDecimal amount,
        String remarks
    ) {}

    public record SaveMiscCollectionRequest(
        @NotNull Long categoryId,
        @NotNull MiscCollectionSourceType sourceType,
        MiscCollectionEntryMode entryMode,

        Long studentId,
        Long programId,
        Integer semester,
        Long cohortId,

        Long facultyId,
        Long specialityId,

        @Size(max = 500) String itemDescription,
        BigDecimal itemQuantity,
        @Size(max = 30) String itemUnit,
        @Size(max = 255) String buyerName,
        @Size(max = 30) String buyerPhone,

        @Min(1) Integer memberCount,
        BigDecimal totalAmount,
        @NotNull LocalDate paymentDate,
        @NotNull MiscCollectionPaymentMode paymentMode,
        @Size(max = 255) String transactionReference,
        String remarks,

        @Valid List<MemberLineInput> members
    ) {}

    public record VoidMiscCollectionRequest(
        @NotBlank @Size(min = 10, max = 1000, message = "Void reason must be at least 10 characters") String voidReason
    ) {}

    public record MiscCollectionSummaryItemDto(
        Long id,
        String referenceNumber,
        Long categoryId,
        String categoryCode,
        String categoryName,
        String sourceType,
        String entryMode,
        String entryStatus,
        String payerName,
        String payerIdentifier,
        String programName,
        Integer semester,
        String specialityName,
        String itemDescription,
        String buyerName,
        int memberCount,
        BigDecimal totalAmount,
        BigDecimal originalAmount,
        LocalDate paymentDate,
        String paymentMode,
        String originalPaymentMode,
        String transactionReference,
        String remarks,
        Long collectedByUserId,
        String collectedByName,
        Long currentCustodianUserId,
        String currentCustodianName,
        String settlementStatus,
        Long settlementBatchId,
        String settlementNumber,
        int editCount,
        boolean amountOrModeEdited,
        String confirmedByName,
        Instant confirmedAt,
        String voidedByName,
        Instant voidedAt,
        String voidReason,
        Instant createdAt
    ) {}

    public record MiscCollectionDetailDto(
        MiscCollectionSummaryItemDto collection,
        BigDecimal itemQuantity,
        String itemUnit,
        String buyerPhone,
        Long studentId,
        Long programId,
        Long cohortId,
        Long facultyId,
        Long specialityId,
        String lastEditedByName,
        Instant lastEditedAt,
        List<MemberLineDto> members
    ) {}

    public record MiscCollectionKpiSummaryDto(
        long totalConfirmedCount,
        BigDecimal totalConfirmedAmount,
        long draftCount,
        BigDecimal draftAmount,
        long unsettledCashCount,
        BigDecimal unsettledCashAmount,
        long settledCashCount,
        BigDecimal settledCashAmount,
        long digitalCount,
        BigDecimal digitalAmount,
        long voidedCount
    ) {}

    public record RosterMemberDto(
        Long id,
        String fullName,
        String identifier,
        String secondaryInfo
    ) {}
}
