package com.cms.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cash_settlement_denominations")
public class CashSettlementDenomination {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "settlement_batch_id", nullable = false)
    private Long settlementBatchId;

    @Column(nullable = false, length = 30)
    private String stage = "COLLECTOR_DECLARED"; // COLLECTOR_DECLARED | ACCOUNTS_VERIFIED

    @Column(name = "denomination_value", nullable = false)
    private int denominationValue;

    @Column(name = "note_count", nullable = false)
    private int noteCount;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal lineTotal = BigDecimal.ZERO;

    public CashSettlementDenomination() {}

    public CashSettlementDenomination(Long settlementBatchId, String stage, int denominationValue, int noteCount) {
        this.settlementBatchId = settlementBatchId;
        this.stage = stage;
        this.denominationValue = denominationValue;
        this.noteCount = noteCount;
        this.lineTotal = BigDecimal.valueOf((long) denominationValue * noteCount);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getSettlementBatchId() { return settlementBatchId; }
    public void setSettlementBatchId(Long settlementBatchId) { this.settlementBatchId = settlementBatchId; }

    public String getStage() { return stage; }
    public void setStage(String stage) { this.stage = stage; }

    public int getDenominationValue() { return denominationValue; }
    public void setDenominationValue(int denominationValue) { this.denominationValue = denominationValue; }

    public int getNoteCount() { return noteCount; }
    public void setNoteCount(int noteCount) { this.noteCount = noteCount; }

    public BigDecimal getLineTotal() { return lineTotal; }
    public void setLineTotal(BigDecimal lineTotal) { this.lineTotal = lineTotal; }
}
