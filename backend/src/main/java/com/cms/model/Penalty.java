package com.cms.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.cms.model.enums.LateFeeType;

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

@Entity
@Table(name = "penalties")
@EntityListeners(AuditingEntityListener.class)
public class Penalty {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "semester_fee_id", nullable = false)
    private SemesterFee semesterFee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "daily_rate", nullable = false, precision = 10, scale = 2)
    private BigDecimal dailyRate;

    @Column(name = "penalty_start_date", nullable = false)
    private LocalDate penaltyStartDate;

    @Column(name = "penalty_end_date")
    private LocalDate penaltyEndDate;

    @Column(name = "total_penalty", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPenalty;

    @Column(name = "is_paid", nullable = false)
    private Boolean isPaid;

    @Column(name = "is_waived", nullable = false)
    private Boolean isWaived = false;

    @Column(name = "waived_amount", precision = 12, scale = 2)
    private BigDecimal waivedAmount;

    @Column(name = "waived_by", length = 255)
    private String waivedBy;

    @Column(name = "waived_at")
    private Instant waivedAt;

    @Column(name = "waive_reason", columnDefinition = "TEXT")
    private String waiveReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "late_fee_type", nullable = false, length = 10)
    private LateFeeType lateFeeType = LateFeeType.PER_DAY;

    @Column(name = "grace_days", nullable = false)
    private Integer graceDays = 0;

    @Column(name = "effective_due_date")
    private LocalDate effectiveDueDate;

    @Column(name = "paid_amount", precision = 12, scale = 2)
    private BigDecimal paidAmount;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "payment_date")
    private LocalDate paymentDate;

    @Column(name = "payment_mode", length = 30)
    private String paymentMode;

    @Column(name = "transaction_reference", length = 255)
    private String transactionReference;

    @Column(name = "receipt_number", length = 50)
    private String receiptNumber;

    @Column(name = "collected_by", length = 255)
    private String collectedBy;

    @Column(name = "payment_remarks", columnDefinition = "TEXT")
    private String paymentRemarks;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Penalty() {
    }

    public Penalty(SemesterFee semesterFee, Student student, BigDecimal dailyRate,
                   LocalDate penaltyStartDate, BigDecimal totalPenalty) {
        this.semesterFee = semesterFee;
        this.student = student;
        this.dailyRate = dailyRate;
        this.penaltyStartDate = penaltyStartDate;
        this.totalPenalty = totalPenalty;
        this.isPaid = false;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public SemesterFee getSemesterFee() {
        return semesterFee;
    }

    public void setSemesterFee(SemesterFee semesterFee) {
        this.semesterFee = semesterFee;
    }

    public Student getStudent() {
        return student;
    }

    public void setStudent(Student student) {
        this.student = student;
    }

    public BigDecimal getDailyRate() {
        return dailyRate;
    }

    public void setDailyRate(BigDecimal dailyRate) {
        this.dailyRate = dailyRate;
    }

    public LocalDate getPenaltyStartDate() {
        return penaltyStartDate;
    }

    public void setPenaltyStartDate(LocalDate penaltyStartDate) {
        this.penaltyStartDate = penaltyStartDate;
    }

    public LocalDate getPenaltyEndDate() {
        return penaltyEndDate;
    }

    public void setPenaltyEndDate(LocalDate penaltyEndDate) {
        this.penaltyEndDate = penaltyEndDate;
    }

    public BigDecimal getTotalPenalty() {
        return totalPenalty;
    }

    public void setTotalPenalty(BigDecimal totalPenalty) {
        this.totalPenalty = totalPenalty;
    }

    public Boolean getIsPaid() {
        return isPaid;
    }

    public void setIsPaid(Boolean isPaid) {
        this.isPaid = isPaid;
    }

    public Boolean getIsWaived() {
        return isWaived != null ? isWaived : false;
    }

    public void setIsWaived(Boolean isWaived) {
        this.isWaived = isWaived != null ? isWaived : false;
    }

    public BigDecimal getWaivedAmount() {
        return waivedAmount;
    }

    public void setWaivedAmount(BigDecimal waivedAmount) {
        this.waivedAmount = waivedAmount;
    }

    public String getWaivedBy() {
        return waivedBy;
    }

    public void setWaivedBy(String waivedBy) {
        this.waivedBy = waivedBy;
    }

    public Instant getWaivedAt() {
        return waivedAt;
    }

    public void setWaivedAt(Instant waivedAt) {
        this.waivedAt = waivedAt;
    }

    public String getWaiveReason() {
        return waiveReason;
    }

    public void setWaiveReason(String waiveReason) {
        this.waiveReason = waiveReason;
    }

    public LateFeeType getLateFeeType() {
        return lateFeeType != null ? lateFeeType : LateFeeType.PER_DAY;
    }

    public void setLateFeeType(LateFeeType lateFeeType) {
        this.lateFeeType = lateFeeType != null ? lateFeeType : LateFeeType.PER_DAY;
    }

    public Integer getGraceDays() {
        return graceDays != null ? graceDays : 0;
    }

    public void setGraceDays(Integer graceDays) {
        this.graceDays = graceDays != null ? graceDays : 0;
    }

    public LocalDate getEffectiveDueDate() {
        return effectiveDueDate != null ? effectiveDueDate : penaltyStartDate;
    }

    public void setEffectiveDueDate(LocalDate effectiveDueDate) {
        this.effectiveDueDate = effectiveDueDate;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(BigDecimal paidAmount) {
        this.paidAmount = paidAmount;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(Instant paidAt) {
        this.paidAt = paidAt;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public void setPaymentDate(LocalDate paymentDate) {
        this.paymentDate = paymentDate;
    }

    public String getPaymentMode() {
        return paymentMode;
    }

    public void setPaymentMode(String paymentMode) {
        this.paymentMode = paymentMode;
    }

    public String getTransactionReference() {
        return transactionReference;
    }

    public void setTransactionReference(String transactionReference) {
        this.transactionReference = transactionReference;
    }

    public String getReceiptNumber() {
        return receiptNumber;
    }

    public void setReceiptNumber(String receiptNumber) {
        this.receiptNumber = receiptNumber;
    }

    public String getCollectedBy() {
        return collectedBy;
    }

    public void setCollectedBy(String collectedBy) {
        this.collectedBy = collectedBy;
    }

    public String getPaymentRemarks() {
        return paymentRemarks;
    }

    public void setPaymentRemarks(String paymentRemarks) {
        this.paymentRemarks = paymentRemarks;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
