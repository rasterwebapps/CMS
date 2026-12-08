package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.MiscCollectionEntryMode;
import com.cms.model.enums.MiscCollectionEntryStatus;
import com.cms.model.enums.MiscCollectionPaymentMode;
import com.cms.model.enums.MiscCollectionSourceType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "misc_cash_collections")
@EntityListeners(AuditingEntityListener.class)
public class MiscCashCollection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference_number", nullable = false, unique = true, length = 50)
    private String referenceNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private MiscCollectionCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private MiscCollectionSourceType sourceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_mode", nullable = false, length = 30)
    private MiscCollectionEntryMode entryMode = MiscCollectionEntryMode.SINGLE;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_status", nullable = false, length = 20)
    private MiscCollectionEntryStatus entryStatus = MiscCollectionEntryStatus.DRAFT;

    @Column(name = "confirmed_by_user_id")
    private Long confirmedByUserId;

    @Column(name = "confirmed_by_name", length = 255)
    private String confirmedByName;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "student_id")
    private Long studentId;

    @Column(name = "program_id")
    private Long programId;

    @Column(name = "program_name", length = 255)
    private String programName;

    @Column(name = "semester")
    private Integer semester;

    @Column(name = "cohort_id")
    private Long cohortId;

    @Column(name = "faculty_id")
    private Long facultyId;

    @Column(name = "speciality_id")
    private Long specialityId;

    @Column(name = "speciality_name", length = 255)
    private String specialityName;

    @Column(name = "payer_name", nullable = false, length = 255)
    private String payerName;

    @Column(name = "payer_identifier", length = 80)
    private String payerIdentifier;

    @Column(name = "item_description", length = 500)
    private String itemDescription;

    @Column(name = "item_quantity", precision = 12, scale = 2)
    private BigDecimal itemQuantity;

    @Column(name = "item_unit", length = 30)
    private String itemUnit;

    @Column(name = "buyer_name", length = 255)
    private String buyerName;

    @Column(name = "buyer_phone", length = 30)
    private String buyerPhone;

    @Column(name = "member_count", nullable = false)
    private int memberCount = 1;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "original_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal originalAmount;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 30)
    private MiscCollectionPaymentMode paymentMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "original_payment_mode", nullable = false, length = 30)
    private MiscCollectionPaymentMode originalPaymentMode;

    @Column(name = "transaction_reference", length = 255)
    private String transactionReference;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "collected_by_user_id", nullable = false)
    private Long collectedByUserId;

    @Column(name = "collected_by_name", nullable = false, length = 255)
    private String collectedByName;

    @Column(name = "current_custodian_user_id", nullable = false)
    private Long currentCustodianUserId;

    @Column(name = "current_custodian_name", nullable = false, length = 255)
    private String currentCustodianName;

    @Column(name = "last_handover_id")
    private Long lastHandoverId;

    @Column(name = "settlement_status", nullable = false, length = 30)
    private String settlementStatus = "NOT_CONFIRMED";

    @Column(name = "settlement_batch_id")
    private Long settlementBatchId;

    @Column(name = "issued_under_override_id")
    private Long issuedUnderOverrideId;

    @Column(name = "edit_count", nullable = false)
    private int editCount = 0;

    @Column(name = "amount_or_mode_edited", nullable = false)
    private boolean amountOrModeEdited = false;

    @Column(name = "last_edited_by_user_id")
    private Long lastEditedByUserId;

    @Column(name = "last_edited_by_name", length = 255)
    private String lastEditedByName;

    @Column(name = "last_edited_at")
    private Instant lastEditedAt;

    @Column(name = "voided_by_user_id")
    private Long voidedByUserId;

    @Column(name = "voided_by_name", length = 255)
    private String voidedByName;

    @Column(name = "voided_at")
    private Instant voidedAt;

    @Column(name = "void_reason", columnDefinition = "TEXT")
    private String voidReason;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public MiscCashCollection() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getReferenceNumber() { return referenceNumber; }
    public void setReferenceNumber(String referenceNumber) { this.referenceNumber = referenceNumber; }

    public MiscCollectionCategory getCategory() { return category; }
    public void setCategory(MiscCollectionCategory category) { this.category = category; }

    public MiscCollectionSourceType getSourceType() { return sourceType; }
    public void setSourceType(MiscCollectionSourceType sourceType) { this.sourceType = sourceType; }

    public MiscCollectionEntryMode getEntryMode() { return entryMode; }
    public void setEntryMode(MiscCollectionEntryMode entryMode) { this.entryMode = entryMode; }

    public MiscCollectionEntryStatus getEntryStatus() { return entryStatus; }
    public void setEntryStatus(MiscCollectionEntryStatus entryStatus) { this.entryStatus = entryStatus; }

    public Long getConfirmedByUserId() { return confirmedByUserId; }
    public void setConfirmedByUserId(Long confirmedByUserId) { this.confirmedByUserId = confirmedByUserId; }

    public String getConfirmedByName() { return confirmedByName; }
    public void setConfirmedByName(String confirmedByName) { this.confirmedByName = confirmedByName; }

    public Instant getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(Instant confirmedAt) { this.confirmedAt = confirmedAt; }

    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }

    public Long getProgramId() { return programId; }
    public void setProgramId(Long programId) { this.programId = programId; }

    public String getProgramName() { return programName; }
    public void setProgramName(String programName) { this.programName = programName; }

    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }

    public Long getCohortId() { return cohortId; }
    public void setCohortId(Long cohortId) { this.cohortId = cohortId; }

    public Long getFacultyId() { return facultyId; }
    public void setFacultyId(Long facultyId) { this.facultyId = facultyId; }

    public Long getSpecialityId() { return specialityId; }
    public void setSpecialityId(Long specialityId) { this.specialityId = specialityId; }

    public String getSpecialityName() { return specialityName; }
    public void setSpecialityName(String specialityName) { this.specialityName = specialityName; }

    public String getPayerName() { return payerName; }
    public void setPayerName(String payerName) { this.payerName = payerName; }

    public String getPayerIdentifier() { return payerIdentifier; }
    public void setPayerIdentifier(String payerIdentifier) { this.payerIdentifier = payerIdentifier; }

    public String getItemDescription() { return itemDescription; }
    public void setItemDescription(String itemDescription) { this.itemDescription = itemDescription; }

    public BigDecimal getItemQuantity() { return itemQuantity; }
    public void setItemQuantity(BigDecimal itemQuantity) { this.itemQuantity = itemQuantity; }

    public String getItemUnit() { return itemUnit; }
    public void setItemUnit(String itemUnit) { this.itemUnit = itemUnit; }

    public String getBuyerName() { return buyerName; }
    public void setBuyerName(String buyerName) { this.buyerName = buyerName; }

    public String getBuyerPhone() { return buyerPhone; }
    public void setBuyerPhone(String buyerPhone) { this.buyerPhone = buyerPhone; }

    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public BigDecimal getOriginalAmount() { return originalAmount; }
    public void setOriginalAmount(BigDecimal originalAmount) { this.originalAmount = originalAmount; }

    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate paymentDate) { this.paymentDate = paymentDate; }

    public MiscCollectionPaymentMode getPaymentMode() { return paymentMode; }
    public void setPaymentMode(MiscCollectionPaymentMode paymentMode) { this.paymentMode = paymentMode; }

    public MiscCollectionPaymentMode getOriginalPaymentMode() { return originalPaymentMode; }
    public void setOriginalPaymentMode(MiscCollectionPaymentMode originalPaymentMode) { this.originalPaymentMode = originalPaymentMode; }

    public String getTransactionReference() { return transactionReference; }
    public void setTransactionReference(String transactionReference) { this.transactionReference = transactionReference; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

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

    public String getSettlementStatus() { return settlementStatus; }
    public void setSettlementStatus(String settlementStatus) { this.settlementStatus = settlementStatus; }

    public Long getSettlementBatchId() { return settlementBatchId; }
    public void setSettlementBatchId(Long settlementBatchId) { this.settlementBatchId = settlementBatchId; }

    public Long getIssuedUnderOverrideId() { return issuedUnderOverrideId; }
    public void setIssuedUnderOverrideId(Long issuedUnderOverrideId) { this.issuedUnderOverrideId = issuedUnderOverrideId; }

    public int getEditCount() { return editCount; }
    public void setEditCount(int editCount) { this.editCount = editCount; }

    public boolean isAmountOrModeEdited() { return amountOrModeEdited; }
    public void setAmountOrModeEdited(boolean amountOrModeEdited) { this.amountOrModeEdited = amountOrModeEdited; }

    public Long getLastEditedByUserId() { return lastEditedByUserId; }
    public void setLastEditedByUserId(Long lastEditedByUserId) { this.lastEditedByUserId = lastEditedByUserId; }

    public String getLastEditedByName() { return lastEditedByName; }
    public void setLastEditedByName(String lastEditedByName) { this.lastEditedByName = lastEditedByName; }

    public Instant getLastEditedAt() { return lastEditedAt; }
    public void setLastEditedAt(Instant lastEditedAt) { this.lastEditedAt = lastEditedAt; }

    public Long getVoidedByUserId() { return voidedByUserId; }
    public void setVoidedByUserId(Long voidedByUserId) { this.voidedByUserId = voidedByUserId; }

    public String getVoidedByName() { return voidedByName; }
    public void setVoidedByName(String voidedByName) { this.voidedByName = voidedByName; }

    public Instant getVoidedAt() { return voidedAt; }
    public void setVoidedAt(Instant voidedAt) { this.voidedAt = voidedAt; }

    public String getVoidReason() { return voidReason; }
    public void setVoidReason(String voidReason) { this.voidReason = voidReason; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
