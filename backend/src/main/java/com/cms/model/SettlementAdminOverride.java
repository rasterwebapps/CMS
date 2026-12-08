package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.OverrideReasonCode;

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
@Table(name = "settlement_admin_overrides")
@EntityListeners(AuditingEntityListener.class)
public class SettlementAdminOverride {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "collector_user_id", nullable = false)
    private Long collectorUserId;

    @Column(name = "collector_name", nullable = false, length = 255)
    private String collectorName;

    @Column(name = "approved_by_user_id", nullable = false)
    private Long approvedByUserId;

    @Column(name = "approved_by_name", nullable = false, length = 255)
    private String approvedByName;

    @Column(name = "unsettled_amount_at_grant", nullable = false, precision = 14, scale = 2)
    private BigDecimal unsettledAmountAtGrant = BigDecimal.ZERO;

    @Column(name = "unsettled_receipt_count", nullable = false)
    private int unsettledReceiptCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 50)
    private OverrideReasonCode reasonCode;

    @Column(name = "reason_remarks", nullable = false, columnDefinition = "TEXT")
    private String reasonRemarks;

    @Column(name = "valid_from", nullable = false)
    private Instant validFrom;

    @Column(name = "valid_until", nullable = false)
    private Instant validUntil;

    /** ACTIVE | CONSUMED_BY_SETTLEMENT | EXPIRED | REVOKED */
    @Column(nullable = false, length = 30)
    private String status = "ACTIVE";

    @Column(name = "revoked_by_name", length = 255)
    private String revokedByName;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoke_reason", columnDefinition = "TEXT")
    private String revokeReason;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public SettlementAdminOverride() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCollectorUserId() { return collectorUserId; }
    public void setCollectorUserId(Long collectorUserId) { this.collectorUserId = collectorUserId; }

    public String getCollectorName() { return collectorName; }
    public void setCollectorName(String collectorName) { this.collectorName = collectorName; }

    public Long getApprovedByUserId() { return approvedByUserId; }
    public void setApprovedByUserId(Long approvedByUserId) { this.approvedByUserId = approvedByUserId; }

    public String getApprovedByName() { return approvedByName; }
    public void setApprovedByName(String approvedByName) { this.approvedByName = approvedByName; }

    public BigDecimal getUnsettledAmountAtGrant() { return unsettledAmountAtGrant; }
    public void setUnsettledAmountAtGrant(BigDecimal unsettledAmountAtGrant) { this.unsettledAmountAtGrant = unsettledAmountAtGrant; }

    public int getUnsettledReceiptCount() { return unsettledReceiptCount; }
    public void setUnsettledReceiptCount(int unsettledReceiptCount) { this.unsettledReceiptCount = unsettledReceiptCount; }

    public OverrideReasonCode getReasonCode() { return reasonCode; }
    public void setReasonCode(OverrideReasonCode reasonCode) { this.reasonCode = reasonCode; }

    public String getReasonRemarks() { return reasonRemarks; }
    public void setReasonRemarks(String reasonRemarks) { this.reasonRemarks = reasonRemarks; }

    public Instant getValidFrom() { return validFrom; }
    public void setValidFrom(Instant validFrom) { this.validFrom = validFrom; }

    public Instant getValidUntil() { return validUntil; }
    public void setValidUntil(Instant validUntil) { this.validUntil = validUntil; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRevokedByName() { return revokedByName; }
    public void setRevokedByName(String revokedByName) { this.revokedByName = revokedByName; }

    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }

    public String getRevokeReason() { return revokeReason; }
    public void setRevokeReason(String revokeReason) { this.revokeReason = revokeReason; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
