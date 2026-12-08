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

@Entity
@Table(name = "cash_bank_deposits")
@EntityListeners(AuditingEntityListener.class)
public class CashBankDeposit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "deposit_number", nullable = false, unique = true, length = 50)
    private String depositNumber;

    @Column(name = "bank_name", nullable = false, length = 120)
    private String bankName;

    @Column(name = "bank_account_number", nullable = false, length = 100)
    private String bankAccountNumber;

    @Column(name = "deposit_date", nullable = false)
    private LocalDate depositDate;

    @Column(name = "deposit_mode", nullable = false, length = 40)
    private String depositMode = "BRANCH_COUNTER";

    /** CASH | INSTRUMENT | MIXED */
    @Column(name = "deposit_type", nullable = false, length = 20)
    private String depositType = "MIXED";

    @Column(name = "challan_number", nullable = false, length = 100)
    private String challanNumber;

    @Column(name = "utr_reference", length = 120)
    private String utrReference;

    @Column(name = "total_cash_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalCashAmount = BigDecimal.ZERO;

    @Column(name = "total_cheque_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalChequeAmount = BigDecimal.ZERO;

    @Column(name = "total_dd_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalDdAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "counterfoil_url", length = 500)
    private String counterfoilUrl;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "deposited_by_user_id", nullable = false)
    private Long depositedByUserId;

    @Column(name = "deposited_by_name", nullable = false, length = 255)
    private String depositedByName;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public CashBankDeposit() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDepositNumber() { return depositNumber; }
    public void setDepositNumber(String depositNumber) { this.depositNumber = depositNumber; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getBankAccountNumber() { return bankAccountNumber; }
    public void setBankAccountNumber(String bankAccountNumber) { this.bankAccountNumber = bankAccountNumber; }

    public LocalDate getDepositDate() { return depositDate; }
    public void setDepositDate(LocalDate depositDate) { this.depositDate = depositDate; }

    public String getDepositMode() { return depositMode; }
    public void setDepositMode(String depositMode) { this.depositMode = depositMode; }

    public String getDepositType() { return depositType; }
    public void setDepositType(String depositType) { this.depositType = depositType; }

    public String getChallanNumber() { return challanNumber; }
    public void setChallanNumber(String challanNumber) { this.challanNumber = challanNumber; }

    public String getUtrReference() { return utrReference; }
    public void setUtrReference(String utrReference) { this.utrReference = utrReference; }

    public BigDecimal getTotalCashAmount() { return totalCashAmount; }
    public void setTotalCashAmount(BigDecimal totalCashAmount) { this.totalCashAmount = totalCashAmount; }

    public BigDecimal getTotalChequeAmount() { return totalChequeAmount; }
    public void setTotalChequeAmount(BigDecimal totalChequeAmount) { this.totalChequeAmount = totalChequeAmount; }

    public BigDecimal getTotalDdAmount() { return totalDdAmount; }
    public void setTotalDdAmount(BigDecimal totalDdAmount) { this.totalDdAmount = totalDdAmount; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public String getCounterfoilUrl() { return counterfoilUrl; }
    public void setCounterfoilUrl(String counterfoilUrl) { this.counterfoilUrl = counterfoilUrl; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public Long getDepositedByUserId() { return depositedByUserId; }
    public void setDepositedByUserId(Long depositedByUserId) { this.depositedByUserId = depositedByUserId; }

    public String getDepositedByName() { return depositedByName; }
    public void setDepositedByName(String depositedByName) { this.depositedByName = depositedByName; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
