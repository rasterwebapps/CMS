package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "payment_receipts")
@EntityListeners(AuditingEntityListener.class)
public class PaymentReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "receipt_number", nullable = false, unique = true, length = 50)
    private String receiptNumber;

    @Column(name = "payer_type", nullable = false, length = 10)
    private String payerType; // STUDENT | ENQUIRY

    @Column(name = "payer_id", nullable = false)
    private Long payerId;

    @Column(name = "payer_name", nullable = false, length = 255)
    private String payerName;

    @Column(name = "payer_identifier", length = 50)
    private String payerIdentifier; // roll number for students, null for enquiries

    @Column(name = "admission_number", length = 20)
    private String admissionNumber;

    @Column(name = "program_name", length = 255)
    private String programName;

    @Column(name = "amount_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountPaid;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "payment_mode", nullable = false, length = 30)
    private String paymentMode;

    @Column(name = "transaction_reference", length = 255)
    private String transactionReference;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "installments_covered", columnDefinition = "TEXT")
    private String installmentsCovered;

    @Column(name = "collected_by", length = 100)
    private String collectedBy;

    /** TUITION_ONLY | TUITION_AND_HOSTEL — null for pre-enrollment payments */
    @Column(name = "fee_category", length = 30)
    private String feeCategory;

    @Column(name = "collected_by_user_id")
    private Long collectedByUserId;

    @Column(name = "current_custodian_user_id")
    private Long currentCustodianUserId;

    @Column(name = "current_custodian_name", length = 100)
    private String currentCustodianName;

    @Column(name = "last_handover_id")
    private Long lastHandoverId;

    @Column(name = "settlement_status", nullable = false, length = 30)
    private String settlementStatus = "NOT_APPLICABLE";

    @Column(name = "settlement_batch_id")
    private Long settlementBatchId;

    @Column(name = "issued_under_override_id")
    private Long issuedUnderOverrideId;

    @Column(name = "instrument_bank_name", length = 120)
    private String instrumentBankName;

    @Column(name = "instrument_branch", length = 120)
    private String instrumentBranch;

    @Column(name = "instrument_date")
    private LocalDate instrumentDate;

    @Column(name = "drawer_name", length = 255)
    private String drawerName;

    @Column(name = "instrument_status", nullable = false, length = 30)
    private String instrumentStatus = "NOT_APPLICABLE";

    @Column(name = "cleared_at")
    private Instant clearedAt;

    @Column(name = "bounced_at")
    private Instant bouncedAt;

    @Column(name = "bounce_reason", length = 500)
    private String bounceReason;

    @Column(name = "bank_return_memo_ref", length = 100)
    private String bankReturnMemoRef;

    @Column(name = "payment_instrument_id")
    private Long paymentInstrumentId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public PaymentReceipt() {}

    public PaymentReceipt(String receiptNumber, String payerType, Long payerId,
                           String payerName, String payerIdentifier, String programName,
                           BigDecimal amountPaid, LocalDate paymentDate, String paymentMode,
                           String transactionReference, String remarks,
                           String installmentsCovered, String collectedBy) {
        this.receiptNumber = receiptNumber;
        this.payerType = payerType;
        this.payerId = payerId;
        this.payerName = payerName;
        this.payerIdentifier = payerIdentifier;
        this.programName = programName;
        this.amountPaid = amountPaid;
        this.paymentDate = paymentDate;
        this.paymentMode = paymentMode;
        this.transactionReference = transactionReference;
        this.remarks = remarks;
        this.installmentsCovered = installmentsCovered;
        this.collectedBy = collectedBy;
    }

    public PaymentReceipt(String receiptNumber, String payerType, Long payerId,
                           String payerName, String payerIdentifier, String admissionNumber, String programName,
                           BigDecimal amountPaid, LocalDate paymentDate, String paymentMode,
                           String transactionReference, String remarks,
                           String installmentsCovered, String collectedBy) {
        this(receiptNumber, payerType, payerId, payerName, payerIdentifier, programName,
            amountPaid, paymentDate, paymentMode, transactionReference, remarks, installmentsCovered, collectedBy);
        this.admissionNumber = admissionNumber;
    }

    // Getters and setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getReceiptNumber() { return receiptNumber; }
    public void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }

    public String getPayerType() { return payerType; }
    public void setPayerType(String payerType) { this.payerType = payerType; }

    public Long getPayerId() { return payerId; }
    public void setPayerId(Long payerId) { this.payerId = payerId; }

    public String getPayerName() { return payerName; }
    public void setPayerName(String payerName) { this.payerName = payerName; }

    public String getPayerIdentifier() { return payerIdentifier; }
    public void setPayerIdentifier(String payerIdentifier) { this.payerIdentifier = payerIdentifier; }

    public String getAdmissionNumber() { return admissionNumber; }
    public void setAdmissionNumber(String admissionNumber) { this.admissionNumber = admissionNumber; }

    public String getProgramName() { return programName; }
    public void setProgramName(String programName) { this.programName = programName; }

    public BigDecimal getAmountPaid() { return amountPaid; }
    public void setAmountPaid(BigDecimal amountPaid) { this.amountPaid = amountPaid; }

    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate paymentDate) { this.paymentDate = paymentDate; }

    public String getPaymentMode() { return paymentMode; }
    public void setPaymentMode(String paymentMode) { this.paymentMode = paymentMode; }

    public String getTransactionReference() { return transactionReference; }
    public void setTransactionReference(String transactionReference) { this.transactionReference = transactionReference; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public String getInstallmentsCovered() { return installmentsCovered; }
    public void setInstallmentsCovered(String installmentsCovered) { this.installmentsCovered = installmentsCovered; }

    public String getCollectedBy() { return collectedBy; }
    public void setCollectedBy(String collectedBy) { this.collectedBy = collectedBy; }

    public String getFeeCategory() { return feeCategory; }
    public void setFeeCategory(String feeCategory) { this.feeCategory = feeCategory; }

    public Long getCollectedByUserId() { return collectedByUserId; }
    public void setCollectedByUserId(Long collectedByUserId) { this.collectedByUserId = collectedByUserId; }

    public Long getCurrentCustodianUserId() { return currentCustodianUserId; }
    public void setCurrentCustodianUserId(Long currentCustodianUserId) { this.currentCustodianUserId = currentCustodianUserId; }

    public String getCurrentCustodianName() { return currentCustodianName; }
    public void setCurrentCustodianName(String currentCustodianName) { this.currentCustodianName = currentCustodianName; }

    public Long getLastHandoverId() { return lastHandoverId; }
    public void setLastHandoverId(Long lastHandoverId) { this.lastHandoverId = lastHandoverId; }

    public String getSettlementStatus() { return settlementStatus; }
    public void setSettlementStatus(String settlementStatus) { this.settlementStatus = settlementStatus; }

    public Long getSettlementBatchId() { return settlementBatchId; }
    public void setSettlementBatchId(Long settlementBatchId) { this.settlementBatchId = settlementBatchId; }

    public Long getIssuedUnderOverrideId() { return issuedUnderOverrideId; }
    public void setIssuedUnderOverrideId(Long issuedUnderOverrideId) { this.issuedUnderOverrideId = issuedUnderOverrideId; }

    public String getInstrumentBankName() { return instrumentBankName; }
    public void setInstrumentBankName(String instrumentBankName) { this.instrumentBankName = instrumentBankName; }

    public String getInstrumentBranch() { return instrumentBranch; }
    public void setInstrumentBranch(String instrumentBranch) { this.instrumentBranch = instrumentBranch; }

    public LocalDate getInstrumentDate() { return instrumentDate; }
    public void setInstrumentDate(LocalDate instrumentDate) { this.instrumentDate = instrumentDate; }

    public String getDrawerName() { return drawerName; }
    public void setDrawerName(String drawerName) { this.drawerName = drawerName; }

    public String getInstrumentStatus() { return instrumentStatus; }
    public void setInstrumentStatus(String instrumentStatus) { this.instrumentStatus = instrumentStatus; }

    public Instant getClearedAt() { return clearedAt; }
    public void setClearedAt(Instant clearedAt) { this.clearedAt = clearedAt; }

    public Instant getBouncedAt() { return bouncedAt; }
    public void setBouncedAt(Instant bouncedAt) { this.bouncedAt = bouncedAt; }

    public String getBounceReason() { return bounceReason; }
    public void setBounceReason(String bounceReason) { this.bounceReason = bounceReason; }

    public String getBankReturnMemoRef() { return bankReturnMemoRef; }
    public void setBankReturnMemoRef(String bankReturnMemoRef) { this.bankReturnMemoRef = bankReturnMemoRef; }

    public Long getPaymentInstrumentId() { return paymentInstrumentId; }
    public void setPaymentInstrumentId(Long paymentInstrumentId) { this.paymentInstrumentId = paymentInstrumentId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}

