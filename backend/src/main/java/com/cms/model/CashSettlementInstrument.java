package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "cash_settlement_instruments")
@EntityListeners(AuditingEntityListener.class)
public class CashSettlementInstrument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "settlement_batch_id", nullable = false)
    private Long settlementBatchId;

    @Column(name = "receipt_id", nullable = false)
    private Long receiptId;

    @Column(name = "receipt_number", nullable = false, length = 50)
    private String receiptNumber;

    @Column(name = "student_id")
    private Long studentId;

    @Column(name = "student_name", length = 255)
    private String studentName;

    @Column(name = "roll_number", length = 50)
    private String rollNumber;

    @Column(name = "instrument_type", nullable = false, length = 30)
    private String instrumentType; // CHEQUE | DEMAND_DRAFT

    @Column(name = "instrument_number", nullable = false, length = 100)
    private String instrumentNumber;

    @Column(name = "bank_name", length = 120)
    private String bankName;

    @Column(name = "branch_name", length = 120)
    private String branchName;

    @Column(name = "instrument_date")
    private LocalDate instrumentDate;

    @Column(name = "drawer_name", length = 255)
    private String drawerName;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    /** IN_SETTLEMENT | IN_TRANSIT | ACKNOWLEDGED | BANK_DEPOSITED | CLEARED | BOUNCED | BATCH_REJECTED */
    @Column(name = "clearance_status", nullable = false, length = 30)
    private String clearanceStatus = "IN_SETTLEMENT";

    @Column(name = "bank_deposit_id")
    private Long bankDepositId;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Column(name = "cleared_at")
    private Instant clearedAt;

    @Column(name = "cleared_by_name", length = 255)
    private String clearedByName;

    @Column(name = "bank_value_date")
    private LocalDate bankValueDate;

    @Column(name = "bounced_at")
    private Instant bouncedAt;

    @Column(name = "bounced_by_name", length = 255)
    private String bouncedByName;

    @Column(name = "bounce_reason_code", length = 50)
    private String bounceReasonCode;

    @Column(name = "bounce_remarks", columnDefinition = "TEXT")
    private String bounceRemarks;

    @Column(name = "bank_return_memo_ref", length = 100)
    private String bankReturnMemoRef;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CashSettlementInstrument() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getSettlementBatchId() { return settlementBatchId; }
    public void setSettlementBatchId(Long settlementBatchId) { this.settlementBatchId = settlementBatchId; }

    public Long getReceiptId() { return receiptId; }
    public void setReceiptId(Long receiptId) { this.receiptId = receiptId; }

    public String getReceiptNumber() { return receiptNumber; }
    public void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }

    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }

    public String getRollNumber() { return rollNumber; }
    public void setRollNumber(String rollNumber) { this.rollNumber = rollNumber; }

    public String getInstrumentType() { return instrumentType; }
    public void setInstrumentType(String instrumentType) { this.instrumentType = instrumentType; }

    public String getInstrumentNumber() { return instrumentNumber; }
    public void setInstrumentNumber(String instrumentNumber) { this.instrumentNumber = instrumentNumber; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }

    public LocalDate getInstrumentDate() { return instrumentDate; }
    public void setInstrumentDate(LocalDate instrumentDate) { this.instrumentDate = instrumentDate; }

    public String getDrawerName() { return drawerName; }
    public void setDrawerName(String drawerName) { this.drawerName = drawerName; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getClearanceStatus() { return clearanceStatus; }
    public void setClearanceStatus(String clearanceStatus) { this.clearanceStatus = clearanceStatus; }

    public Long getBankDepositId() { return bankDepositId; }
    public void setBankDepositId(Long bankDepositId) { this.bankDepositId = bankDepositId; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Instant getClearedAt() { return clearedAt; }
    public void setClearedAt(Instant clearedAt) { this.clearedAt = clearedAt; }

    public String getClearedByName() { return clearedByName; }
    public void setClearedByName(String clearedByName) { this.clearedByName = clearedByName; }

    public LocalDate getBankValueDate() { return bankValueDate; }
    public void setBankValueDate(LocalDate bankValueDate) { this.bankValueDate = bankValueDate; }

    public Instant getBouncedAt() { return bouncedAt; }
    public void setBouncedAt(Instant bouncedAt) { this.bouncedAt = bouncedAt; }

    public String getBouncedByName() { return bouncedByName; }
    public void setBouncedByName(String bouncedByName) { this.bouncedByName = bouncedByName; }

    public String getBounceReasonCode() { return bounceReasonCode; }
    public void setBounceReasonCode(String bounceReasonCode) { this.bounceReasonCode = bounceReasonCode; }

    public String getBounceRemarks() { return bounceRemarks; }
    public void setBounceRemarks(String bounceRemarks) { this.bounceRemarks = bounceRemarks; }

    public String getBankReturnMemoRef() { return bankReturnMemoRef; }
    public void setBankReturnMemoRef(String bankReturnMemoRef) { this.bankReturnMemoRef = bankReturnMemoRef; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
