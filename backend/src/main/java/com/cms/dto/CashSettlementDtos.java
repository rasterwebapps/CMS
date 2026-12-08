package com.cms.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.cms.model.enums.ChequeBounceReasonCode;
import com.cms.model.enums.HandoverMode;
import com.cms.model.enums.OverrideReasonCode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class CashSettlementDtos {

    private CashSettlementDtos() {}

    public record CollectorReceiptItem(
        Long id,
        String receiptNumber,
        String payerType,
        String payerName,
        String payerIdentifier,
        String admissionNumber,
        BigDecimal amountPaid,
        LocalDate paymentDate,
        String paymentMode,
        String transactionReference,
        String instrumentBankName,
        String instrumentBranch,
        LocalDate instrumentDate,
        String drawerName,
        String collectedBy,
        String currentCustodianName,
        String settlementStatus,
        String instrumentStatus,
        String collectionSource,
        String categoryName,
        boolean editedBeforeConfirm
    ) {
        public CollectorReceiptItem(
                Long id, String receiptNumber, String payerType, String payerName,
                String payerIdentifier, String admissionNumber, BigDecimal amountPaid,
                LocalDate paymentDate, String paymentMode, String transactionReference,
                String instrumentBankName, String instrumentBranch, LocalDate instrumentDate,
                String drawerName, String collectedBy, String currentCustodianName,
                String settlementStatus, String instrumentStatus) {
            this(id, receiptNumber, payerType, payerName, payerIdentifier, admissionNumber,
                amountPaid, paymentDate, paymentMode, transactionReference, instrumentBankName,
                instrumentBranch, instrumentDate, drawerName, collectedBy, currentCustodianName,
                settlementStatus, instrumentStatus, "FEE", null, false);
        }
    }

    public record ActiveOverrideInfo(
        Long id,
        String collectorName,
        String approvedByName,
        BigDecimal unsettledAmountAtGrant,
        String reasonCode,
        String reasonRemarks,
        Instant validFrom,
        Instant validUntil,
        String status,
        String revokedByName,
        Instant revokedAt,
        String revokeReason
    ) {}

    public record CollectorStatusResponse(
        Long userId,
        String userName,
        boolean eligibleToCollect,
        String blockReason,
        int unsettledReceiptCount,
        BigDecimal unsettledCashAmount,
        BigDecimal unsettledChequeAmount,
        BigDecimal unsettledDdAmount,
        BigDecimal totalUnsettledAmount,
        int priorDayUnsettledCount,
        LocalDate oldestUnsettledDate,
        boolean hasPendingOutgoingHandover,
        int incomingHandoverCount,
        ActiveOverrideInfo activeOverride,
        List<CollectorReceiptItem> unsettledReceipts,
        int unconfirmedMiscCount,
        BigDecimal unconfirmedMiscAmount
    ) {
        public CollectorStatusResponse(
                Long userId, String userName, boolean eligibleToCollect, String blockReason,
                int unsettledReceiptCount, BigDecimal unsettledCashAmount, BigDecimal unsettledChequeAmount,
                BigDecimal unsettledDdAmount, BigDecimal totalUnsettledAmount, int priorDayUnsettledCount,
                LocalDate oldestUnsettledDate, boolean hasPendingOutgoingHandover, int incomingHandoverCount,
                ActiveOverrideInfo activeOverride, List<CollectorReceiptItem> unsettledReceipts) {
            this(userId, userName, eligibleToCollect, blockReason, unsettledReceiptCount,
                unsettledCashAmount, unsettledChequeAmount, unsettledDdAmount, totalUnsettledAmount,
                priorDayUnsettledCount, oldestUnsettledDate, hasPendingOutgoingHandover, incomingHandoverCount,
                activeOverride, unsettledReceipts, 0, BigDecimal.ZERO);
        }
    }

    public record EligibleReceiverDto(
        Long userId,
        String fullName,
        String username,
        String roleName
    ) {}

    public record CollectorUnsettledSummaryDto(
        Long userId,
        String fullName,
        int unsettledCount,
        int priorDayCount,
        BigDecimal totalUnsettledAmount,
        LocalDate oldestUnsettledDate,
        boolean blocked,
        ActiveOverrideInfo activeOverride,
        int unconfirmedDraftCount
    ) {
        public CollectorUnsettledSummaryDto(
                Long userId, String fullName, int unsettledCount, int priorDayCount,
                BigDecimal totalUnsettledAmount, LocalDate oldestUnsettledDate,
                boolean blocked, ActiveOverrideInfo activeOverride) {
            this(userId, fullName, unsettledCount, priorDayCount, totalUnsettledAmount,
                oldestUnsettledDate, blocked, activeOverride, 0);
        }
    }

    public record CreateSettlementBatchRequest(
        @NotNull HandoverMode handoverMode,
        String collectionLocation,
        String pouchSealNumber,
        String courierName,
        String courierRole,
        String courierPhone,
        Long courierUserId,
        Map<Integer, Integer> denominations
    ) {}

    public record CourierPickupRequest(
        @NotBlank String courierName,
        @NotBlank String courierRole,
        String courierPhone,
        Long courierUserId,
        String pouchSealNumber,
        String otp
    ) {}

    public record AcknowledgeSettlementRequest(
        Map<Integer, Integer> verifiedDenominations,
        String remarks
    ) {}

    public record RejectSettlementRequest(
        @NotBlank @Size(min = 5) String rejectionReason
    ) {}

    public record DenominationLineDto(
        String stage,
        int denominationValue,
        int noteCount,
        BigDecimal lineTotal
    ) {}

    public record InstrumentDto(
        Long id,
        Long settlementBatchId,
        String settlementNumber,
        Long receiptId,
        String receiptNumber,
        Long studentId,
        String studentName,
        String rollNumber,
        String instrumentType,
        String instrumentNumber,
        String bankName,
        String branchName,
        LocalDate instrumentDate,
        String drawerName,
        BigDecimal amount,
        String clearanceStatus,
        Instant clearedAt,
        String clearedByName,
        LocalDate bankValueDate,
        Instant bouncedAt,
        String bouncedByName,
        String bounceReasonCode,
        String bounceRemarks,
        String bankReturnMemoRef,
        Long bankDepositId,
        String bankDepositNumber,
        String depositBankName,
        String depositChallanNumber,
        LocalDate bankDepositDate
    ) {}

    public record BankDepositSummaryDto(
        Long id,
        String depositNumber,
        String depositType,
        String bankName,
        String bankAccountNumber,
        LocalDate depositDate,
        String depositMode,
        String challanNumber,
        String utrReference,
        BigDecimal totalCashAmount,
        BigDecimal totalChequeAmount,
        BigDecimal totalDdAmount,
        BigDecimal totalAmount,
        BigDecimal bouncedAmount,
        String counterfoilUrl,
        String remarks,
        String depositedByName,
        Instant createdAt,
        int batchCount,
        int receiptCount,
        List<String> settlementNumbers,
        BigDecimal feeCashAmount,
        BigDecimal miscCashAmount
    ) {
        public BankDepositSummaryDto(
                Long id, String depositNumber, String depositType, String bankName,
                String bankAccountNumber, LocalDate depositDate, String depositMode,
                String challanNumber, String utrReference, BigDecimal totalCashAmount,
                BigDecimal totalChequeAmount, BigDecimal totalDdAmount, BigDecimal totalAmount,
                BigDecimal bouncedAmount, String counterfoilUrl, String remarks,
                String depositedByName, Instant createdAt, int batchCount, int receiptCount,
                List<String> settlementNumbers) {
            this(id, depositNumber, depositType, bankName, bankAccountNumber, depositDate,
                depositMode, challanNumber, utrReference, totalCashAmount, totalChequeAmount,
                totalDdAmount, totalAmount, bouncedAmount, counterfoilUrl, remarks,
                depositedByName, createdAt, batchCount, receiptCount, settlementNumbers,
                totalCashAmount, BigDecimal.ZERO);
        }
    }

    public record SettlementBatchSummaryDto(
        Long id,
        String settlementNumber,
        Long collectorUserId,
        String collectorName,
        String collectionLocation,
        LocalDate fromDate,
        LocalDate toDate,
        int receiptCount,
        BigDecimal totalCashAmount,
        BigDecimal totalChequeAmount,
        BigDecimal totalDdAmount,
        BigDecimal totalBatchAmount,
        String status,
        String handoverMode,
        String pouchSealNumber,
        String handoverOtp,
        String courierName,
        String courierRole,
        String courierPhone,
        Instant courierPickedUpAt,
        String verifiedByName,
        Instant verifiedAt,
        boolean adminDirectSettlement,
        String verificationRemarks,
        String rejectionReason,
        Long bankDepositId,
        String bankDepositNumber,
        String bankName,
        String bankChallanNumber,
        String bankUtrReference,
        LocalDate bankDepositDate,
        Instant createdAt,
        BigDecimal feeCashAmount,
        BigDecimal miscCashAmount
    ) {
        public SettlementBatchSummaryDto(
                Long id, String settlementNumber, Long collectorUserId, String collectorName,
                String collectionLocation, LocalDate fromDate, LocalDate toDate, int receiptCount,
                BigDecimal totalCashAmount, BigDecimal totalChequeAmount, BigDecimal totalDdAmount,
                BigDecimal totalBatchAmount, String status, String handoverMode, String pouchSealNumber,
                String handoverOtp, String courierName, String courierRole, String courierPhone,
                Instant courierPickedUpAt, String verifiedByName, Instant verifiedAt,
                boolean adminDirectSettlement, String verificationRemarks, String rejectionReason,
                Long bankDepositId, String bankDepositNumber, String bankName, String bankChallanNumber,
                String bankUtrReference, LocalDate bankDepositDate, Instant createdAt) {
            this(id, settlementNumber, collectorUserId, collectorName, collectionLocation,
                fromDate, toDate, receiptCount, totalCashAmount, totalChequeAmount, totalDdAmount,
                totalBatchAmount, status, handoverMode, pouchSealNumber, handoverOtp, courierName,
                courierRole, courierPhone, courierPickedUpAt, verifiedByName, verifiedAt,
                adminDirectSettlement, verificationRemarks, rejectionReason, bankDepositId,
                bankDepositNumber, bankName, bankChallanNumber, bankUtrReference, bankDepositDate,
                createdAt, totalCashAmount, BigDecimal.ZERO);
        }
    }

    public record SettlementBatchDetailDto(
        SettlementBatchSummaryDto batch,
        List<CollectorReceiptItem> receipts,
        List<DenominationLineDto> denominations,
        List<InstrumentDto> instruments,
        BankDepositSummaryDto bankDeposit
    ) {}

    public record CreateBankDepositRequest(
        @NotEmpty List<Long> settlementBatchIds,
        @NotBlank String bankName,
        @NotBlank String bankAccountNumber,
        @NotNull LocalDate depositDate,
        @NotBlank String depositMode,
        @NotBlank String challanNumber,
        String utrReference,
        String counterfoilUrl,
        String remarks
    ) {}

    public record CreateInstrumentBankDepositRequest(
        @NotEmpty List<Long> instrumentIds,
        @NotBlank String bankName,
        @NotBlank String bankAccountNumber,
        @NotNull LocalDate depositDate,
        @NotBlank String depositMode,
        @NotBlank String challanNumber,
        String utrReference,
        String counterfoilUrl,
        String remarks
    ) {}

    public record RevokeOverrideRequest(
        @NotBlank @Size(min = 5, message = "Revoke reason must be at least 5 characters") String reason
    ) {}

    public record ClearInstrumentRequest(
        @NotNull LocalDate bankValueDate,
        String remarks
    ) {}

    public record BounceInstrumentRequest(
        @NotNull ChequeBounceReasonCode bounceReasonCode,
        @NotBlank String bankReturnMemoRef,
        @NotBlank @Size(min = 5) String bounceRemarks
    ) {}

    public record CreateDrawerHandoverRequest(
        @NotNull Long toUserId,
        Map<Integer, Integer> denominations,
        @NotBlank @Size(min = 5) String handoverReason
    ) {}

    public record RespondDrawerHandoverRequest(
        String remarks
    ) {}

    public record DrawerHandoverDto(
        Long id,
        String handoverNumber,
        Long fromUserId,
        String fromUserName,
        Long toUserId,
        String toUserName,
        int receiptCount,
        BigDecimal totalCashAmount,
        BigDecimal totalChequeAmount,
        BigDecimal totalDdAmount,
        BigDecimal totalAmount,
        String denominationJson,
        String handoverReason,
        String status,
        Instant respondedAt,
        String responseRemarks,
        Instant createdAt,
        List<CollectorReceiptItem> receipts
    ) {}

    public record GrantOverrideRequest(
        @NotNull Long collectorUserId,
        @NotNull OverrideReasonCode reasonCode,
        @NotBlank @Size(min = 25, message = "Reason remarks must be at least 25 characters") String reasonRemarks
    ) {}

    public record OverrideConfigDto(
        BigDecimal maxExposureAmount,
        String configKey
    ) {}
}
