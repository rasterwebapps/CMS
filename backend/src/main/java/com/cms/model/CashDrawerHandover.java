package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.DrawerHandoverStatus;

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
@Table(name = "cash_drawer_handovers")
@EntityListeners(AuditingEntityListener.class)
public class CashDrawerHandover {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "handover_number", nullable = false, unique = true, length = 50)
    private String handoverNumber;

    @Column(name = "from_user_id", nullable = false)
    private Long fromUserId;

    @Column(name = "from_user_name", nullable = false, length = 255)
    private String fromUserName;

    @Column(name = "to_user_id", nullable = false)
    private Long toUserId;

    @Column(name = "to_user_name", nullable = false, length = 255)
    private String toUserName;

    @Column(name = "receipt_count", nullable = false)
    private int receiptCount;

    @Column(name = "instrument_count", nullable = false)
    private int instrumentCount;

    @Column(name = "total_cash_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalCashAmount = BigDecimal.ZERO;

    @Column(name = "total_cheque_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalChequeAmount = BigDecimal.ZERO;

    @Column(name = "total_dd_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalDdAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "denomination_json", columnDefinition = "TEXT")
    private String denominationJson;

    @Column(name = "handover_reason", columnDefinition = "TEXT")
    private String handoverReason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DrawerHandoverStatus status = DrawerHandoverStatus.PENDING_ACCEPTANCE;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "response_remarks", columnDefinition = "TEXT")
    private String responseRemarks;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CashDrawerHandover() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getHandoverNumber() { return handoverNumber; }
    public void setHandoverNumber(String handoverNumber) { this.handoverNumber = handoverNumber; }

    public Long getFromUserId() { return fromUserId; }
    public void setFromUserId(Long fromUserId) { this.fromUserId = fromUserId; }

    public String getFromUserName() { return fromUserName; }
    public void setFromUserName(String fromUserName) { this.fromUserName = fromUserName; }

    public Long getToUserId() { return toUserId; }
    public void setToUserId(Long toUserId) { this.toUserId = toUserId; }

    public String getToUserName() { return toUserName; }
    public void setToUserName(String toUserName) { this.toUserName = toUserName; }

    public int getReceiptCount() { return receiptCount; }
    public void setReceiptCount(int receiptCount) { this.receiptCount = receiptCount; }

    public int getInstrumentCount() { return instrumentCount; }
    public void setInstrumentCount(int instrumentCount) { this.instrumentCount = instrumentCount; }

    public BigDecimal getTotalCashAmount() { return totalCashAmount; }
    public void setTotalCashAmount(BigDecimal totalCashAmount) { this.totalCashAmount = totalCashAmount; }

    public BigDecimal getTotalChequeAmount() { return totalChequeAmount; }
    public void setTotalChequeAmount(BigDecimal totalChequeAmount) { this.totalChequeAmount = totalChequeAmount; }

    public BigDecimal getTotalDdAmount() { return totalDdAmount; }
    public void setTotalDdAmount(BigDecimal totalDdAmount) { this.totalDdAmount = totalDdAmount; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public String getDenominationJson() { return denominationJson; }
    public void setDenominationJson(String denominationJson) { this.denominationJson = denominationJson; }

    public String getHandoverReason() { return handoverReason; }
    public void setHandoverReason(String handoverReason) { this.handoverReason = handoverReason; }

    public DrawerHandoverStatus getStatus() { return status; }
    public void setStatus(DrawerHandoverStatus status) { this.status = status; }

    public Instant getRespondedAt() { return respondedAt; }
    public void setRespondedAt(Instant respondedAt) { this.respondedAt = respondedAt; }

    public String getResponseRemarks() { return responseRemarks; }
    public void setResponseRemarks(String responseRemarks) { this.responseRemarks = responseRemarks; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
