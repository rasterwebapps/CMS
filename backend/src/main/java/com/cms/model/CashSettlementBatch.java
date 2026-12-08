package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.HandoverMode;
import com.cms.model.enums.SettlementBatchStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "cash_settlement_batches")
@EntityListeners(AuditingEntityListener.class)
public class CashSettlementBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "settlement_number", nullable = false, unique = true, length = 50)
    private String settlementNumber;

    @Column(name = "collector_user_id", nullable = false)
    private Long collectorUserId;

    @Column(name = "collector_name", nullable = false, length = 255)
    private String collectorName;

    @Column(name = "collection_location", nullable = false, length = 100)
    private String collectionLocation = "FRONT_OFFICE";

    @Column(name = "from_date")
    private LocalDate fromDate;

    @Column(name = "to_date")
    private LocalDate toDate;

    @Column(name = "receipt_count", nullable = false)
    private int receiptCount;

    @Column(name = "total_cash_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalCashAmount = BigDecimal.ZERO;

    @Column(name = "total_cheque_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalChequeAmount = BigDecimal.ZERO;

    @Column(name = "total_dd_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalDdAmount = BigDecimal.ZERO;

    @Column(name = "total_batch_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalBatchAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SettlementBatchStatus status = SettlementBatchStatus.PENDING_HANDOVER;

    @Enumerated(EnumType.STRING)
    @Column(name = "handover_mode", nullable = false, length = 30)
    private HandoverMode handoverMode = HandoverMode.DIRECT_ACCOUNTS;

    @Column(name = "pouch_seal_number", length = 100)
    private String pouchSealNumber;

    @Column(name = "handover_otp", length = 12)
    private String handoverOtp;

    @Column(name = "courier_user_id")
    private Long courierUserId;

    @Column(name = "courier_name", length = 255)
    private String courierName;

    @Column(name = "courier_role", length = 40)
    private String courierRole;

    @Column(name = "courier_phone", length = 30)
    private String courierPhone;

    @Column(name = "courier_picked_up_at")
    private Instant courierPickedUpAt;

    @Column(name = "verified_by_user_id")
    private Long verifiedByUserId;

    @Column(name = "verified_by_name", length = 255)
    private String verifiedByName;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "is_admin_direct_settlement", nullable = false)
    private boolean adminDirectSettlement = false;

    @Column(name = "verification_remarks", columnDefinition = "TEXT")
    private String verificationRemarks;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "bank_deposit_id")
    private Long bankDepositId;

    @Column(name = "rejected_receipts_json", columnDefinition = "TEXT")
    private String rejectedReceiptsJson;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CashSettlementBatch() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSettlementNumber() { return settlementNumber; }
    public void setSettlementNumber(String settlementNumber) { this.settlementNumber = settlementNumber; }

    public Long getCollectorUserId() { return collectorUserId; }
    public void setCollectorUserId(Long collectorUserId) { this.collectorUserId = collectorUserId; }

    public String getCollectorName() { return collectorName; }
    public void setCollectorName(String collectorName) { this.collectorName = collectorName; }

    public String getCollectionLocation() { return collectionLocation; }
    public void setCollectionLocation(String collectionLocation) { this.collectionLocation = collectionLocation; }

    public LocalDate getFromDate() { return fromDate; }
    public void setFromDate(LocalDate fromDate) { this.fromDate = fromDate; }

    public LocalDate getToDate() { return toDate; }
    public void setToDate(LocalDate toDate) { this.toDate = toDate; }

    public int getReceiptCount() { return receiptCount; }
    public void setReceiptCount(int receiptCount) { this.receiptCount = receiptCount; }

    public BigDecimal getTotalCashAmount() { return totalCashAmount; }
    public void setTotalCashAmount(BigDecimal totalCashAmount) { this.totalCashAmount = totalCashAmount; }

    public BigDecimal getTotalChequeAmount() { return totalChequeAmount; }
    public void setTotalChequeAmount(BigDecimal totalChequeAmount) { this.totalChequeAmount = totalChequeAmount; }

    public BigDecimal getTotalDdAmount() { return totalDdAmount; }
    public void setTotalDdAmount(BigDecimal totalDdAmount) { this.totalDdAmount = totalDdAmount; }

    public BigDecimal getTotalBatchAmount() { return totalBatchAmount; }
    public void setTotalBatchAmount(BigDecimal totalBatchAmount) { this.totalBatchAmount = totalBatchAmount; }

    public SettlementBatchStatus getStatus() { return status; }
    public void setStatus(SettlementBatchStatus status) { this.status = status; }

    public HandoverMode getHandoverMode() { return handoverMode; }
    public void setHandoverMode(HandoverMode handoverMode) { this.handoverMode = handoverMode; }

    public String getPouchSealNumber() { return pouchSealNumber; }
    public void setPouchSealNumber(String pouchSealNumber) { this.pouchSealNumber = pouchSealNumber; }

    public String getHandoverOtp() { return handoverOtp; }
    public void setHandoverOtp(String handoverOtp) { this.handoverOtp = handoverOtp; }

    public Long getCourierUserId() { return courierUserId; }
    public void setCourierUserId(Long courierUserId) { this.courierUserId = courierUserId; }

    public String getCourierName() { return courierName; }
    public void setCourierName(String courierName) { this.courierName = courierName; }

    public String getCourierRole() { return courierRole; }
    public void setCourierRole(String courierRole) { this.courierRole = courierRole; }

    public String getCourierPhone() { return courierPhone; }
    public void setCourierPhone(String courierPhone) { this.courierPhone = courierPhone; }

    public Instant getCourierPickedUpAt() { return courierPickedUpAt; }
    public void setCourierPickedUpAt(Instant courierPickedUpAt) { this.courierPickedUpAt = courierPickedUpAt; }

    public Long getVerifiedByUserId() { return verifiedByUserId; }
    public void setVerifiedByUserId(Long verifiedByUserId) { this.verifiedByUserId = verifiedByUserId; }

    public String getVerifiedByName() { return verifiedByName; }
    public void setVerifiedByName(String verifiedByName) { this.verifiedByName = verifiedByName; }

    public Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }

    public boolean isAdminDirectSettlement() { return adminDirectSettlement; }
    public void setAdminDirectSettlement(boolean adminDirectSettlement) { this.adminDirectSettlement = adminDirectSettlement; }

    public String getVerificationRemarks() { return verificationRemarks; }
    public void setVerificationRemarks(String verificationRemarks) { this.verificationRemarks = verificationRemarks; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public Long getBankDepositId() { return bankDepositId; }
    public void setBankDepositId(Long bankDepositId) { this.bankDepositId = bankDepositId; }

    public String getRejectedReceiptsJson() { return rejectedReceiptsJson; }
    public void setRejectedReceiptsJson(String rejectedReceiptsJson) { this.rejectedReceiptsJson = rejectedReceiptsJson; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
