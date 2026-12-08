package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.PaymentInstrumentStatus;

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
@Table(name = "payment_instruments")
@EntityListeners(AuditingEntityListener.class)
public class PaymentInstrument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "acknowledgment_number", nullable = false, unique = true, length = 50)
    private String acknowledgmentNumber;

    @Column(name = "payer_type", nullable = false, length = 10)
    private String payerType = "STUDENT";

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "student_name", nullable = false, length = 255)
    private String studentName;

    @Column(name = "roll_number", length = 50)
    private String rollNumber;

    @Column(name = "admission_number", length = 20)
    private String admissionNumber;

    @Column(name = "program_name", length = 255)
    private String programName;

    @Column(name = "instrument_type", nullable = false, length = 30)
    private String instrumentType; // CHEQUE | DEMAND_DRAFT

    @Column(name = "instrument_number", nullable = false, length = 100)
    private String instrumentNumber;

    @Column(name = "bank_name", nullable = false, length = 120)
    private String bankName;

    @Column(name = "branch_name", length = 120)
    private String branchName;

    @Column(name = "instrument_date", nullable = false)
    private LocalDate instrumentDate;

    @Column(name = "drawer_name", nullable = false, length = 255)
    private String drawerName;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "collection_type", nullable = false, length = 20)
    private String collectionType = "STANDARD"; // STANDARD | ADVANCE

    @Column(name = "allow_excess", nullable = false)
    private boolean allowExcess = false;

    @Column(name = "submitted_date", nullable = false)
    private LocalDate submittedDate;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "fee_category", length = 30)
    private String feeCategory;

    @Column(name = "collected_by_user_id")
    private Long collectedByUserId;

    @Column(name = "collected_by_name", length = 255)
    private String collectedByName;

    @Column(name = "current_custodian_user_id")
    private Long currentCustodianUserId;

    @Column(name = "current_custodian_name", length = 255)
    private String currentCustodianName;

    @Column(name = "last_handover_id")
    private Long lastHandoverId;

    @Column(name = "settlement_batch_id")
    private Long settlementBatchId;

    @Column(name = "issued_under_override_id")
    private Long issuedUnderOverrideId;

    @Column(name = "bank_deposit_id")
    private Long bankDepositId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentInstrumentStatus status = PaymentInstrumentStatus.RECEIVED;

    @Column(name = "receipt_id")
    private Long receiptId;

    @Column(name = "receipt_number", length = 50)
    private String receiptNumber;

    @Column(name = "cleared_at")
    private Instant clearedAt;

    @Column(name = "cleared_by_user_id")
    private Long clearedByUserId;

    @Column(name = "cleared_by_name", length = 255)
    private String clearedByName;

    @Column(name = "bank_value_date")
    private LocalDate bankValueDate;

    @Column(name = "clearance_remarks", columnDefinition = "TEXT")
    private String clearanceRemarks;

    @Column(name = "bounced_at")
    private Instant bouncedAt;

    @Column(name = "bounced_by_user_id")
    private Long bouncedByUserId;

    @Column(name = "bounced_by_name", length = 255)
    private String bouncedByName;

    @Column(name = "bounce_reason_code", length = 50)
    private String bounceReasonCode;

    @Column(name = "bounce_remarks", columnDefinition = "TEXT")
    private String bounceRemarks;

    @Column(name = "bank_return_memo_ref", length = 100)
    private String bankReturnMemoRef;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by_name", length = 255)
    private String cancelledByName;

    @Column(name = "cancellation_reason", columnDefinition = "TEXT")
    private String cancellationReason;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public PaymentInstrument() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getAcknowledgmentNumber() { return acknowledgmentNumber; }
    public void setAcknowledgmentNumber(String acknowledgmentNumber) { this.acknowledgmentNumber = acknowledgmentNumber; }

    public String getPayerType() { return payerType; }
    public void setPayerType(String payerType) { this.payerType = payerType; }

    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }

    public String getRollNumber() { return rollNumber; }
    public void setRollNumber(String rollNumber) { this.rollNumber = rollNumber; }

    public String getAdmissionNumber() { return admissionNumber; }
    public void setAdmissionNumber(String admissionNumber) { this.admissionNumber = admissionNumber; }

    public String getProgramName() { return programName; }
    public void setProgramName(String programName) { this.programName = programName; }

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

    public String getCollectionType() { return collectionType; }
    public void setCollectionType(String collectionType) { this.collectionType = collectionType; }

    public boolean isAllowExcess() { return allowExcess; }
    public void setAllowExcess(boolean allowExcess) { this.allowExcess = allowExcess; }

    public LocalDate getSubmittedDate() { return submittedDate; }
    public void setSubmittedDate(LocalDate submittedDate) { this.submittedDate = submittedDate; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public String getFeeCategory() { return feeCategory; }
    public void setFeeCategory(String feeCategory) { this.feeCategory = feeCategory; }

    public Long getCollectedByUserId() { return collectedByUserId; }
    public void setCollectedByUserId(Long collectedByUserId) { this.collectedByUserId = collectedByUserId; }

    public String getCollectedByName() { return collectedByName; }
    public void setCollectedByName(String collectedByName) { this.collectedByName = collectedByName; }

    public Long getCurrentCustodianUserId() { return currentCustodianUserId; }
    public void setCurrentCustodianUserId(Long currentCustodianUserId) { this.currentCustodianUserId = currentCustodianUserId; }

    public String getCurrentCustodianName() { return currentCustodianName; }
    public void setCurrentCustodianName(String currentCustodianName) { this.currentCustodianName = currentCustodianName; }

    public Long getLastHandoverId() { return lastHandoverId; }
    public void setLastHandoverId(Long lastHandoverId) { this.lastHandoverId = lastHandoverId; }

    public Long getSettlementBatchId() { return settlementBatchId; }
    public void setSettlementBatchId(Long settlementBatchId) { this.settlementBatchId = settlementBatchId; }

    public Long getIssuedUnderOverrideId() { return issuedUnderOverrideId; }
    public void setIssuedUnderOverrideId(Long issuedUnderOverrideId) { this.issuedUnderOverrideId = issuedUnderOverrideId; }

    public Long getBankDepositId() { return bankDepositId; }
    public void setBankDepositId(Long bankDepositId) { this.bankDepositId = bankDepositId; }

    public PaymentInstrumentStatus getStatus() { return status; }
    public void setStatus(PaymentInstrumentStatus status) { this.status = status; }

    public Long getReceiptId() { return receiptId; }
    public void setReceiptId(Long receiptId) { this.receiptId = receiptId; }

    public String getReceiptNumber() { return receiptNumber; }
    public void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }

    public Instant getClearedAt() { return clearedAt; }
    public void setClearedAt(Instant clearedAt) { this.clearedAt = clearedAt; }

    public Long getClearedByUserId() { return clearedByUserId; }
    public void setClearedByUserId(Long clearedByUserId) { this.clearedByUserId = clearedByUserId; }

    public String getClearedByName() { return clearedByName; }
    public void setClearedByName(String clearedByName) { this.clearedByName = clearedByName; }

    public LocalDate getBankValueDate() { return bankValueDate; }
    public void setBankValueDate(LocalDate bankValueDate) { this.bankValueDate = bankValueDate; }

    public String getClearanceRemarks() { return clearanceRemarks; }
    public void setClearanceRemarks(String clearanceRemarks) { this.clearanceRemarks = clearanceRemarks; }

    public Instant getBouncedAt() { return bouncedAt; }
    public void setBouncedAt(Instant bouncedAt) { this.bouncedAt = bouncedAt; }

    public Long getBouncedByUserId() { return bouncedByUserId; }
    public void setBouncedByUserId(Long bouncedByUserId) { this.bouncedByUserId = bouncedByUserId; }

    public String getBouncedByName() { return bouncedByName; }
    public void setBouncedByName(String bouncedByName) { this.bouncedByName = bouncedByName; }

    public String getBounceReasonCode() { return bounceReasonCode; }
    public void setBounceReasonCode(String bounceReasonCode) { this.bounceReasonCode = bounceReasonCode; }

    public String getBounceRemarks() { return bounceRemarks; }
    public void setBounceRemarks(String bounceRemarks) { this.bounceRemarks = bounceRemarks; }

    public String getBankReturnMemoRef() { return bankReturnMemoRef; }
    public void setBankReturnMemoRef(String bankReturnMemoRef) { this.bankReturnMemoRef = bankReturnMemoRef; }

    public Instant getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(Instant cancelledAt) { this.cancelledAt = cancelledAt; }

    public String getCancelledByName() { return cancelledByName; }
    public void setCancelledByName(String cancelledByName) { this.cancelledByName = cancelledByName; }

    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
