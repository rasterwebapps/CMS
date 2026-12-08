package com.cms.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cms.model.CashSettlementDenomination;

public interface CashSettlementDenominationRepository extends JpaRepository<CashSettlementDenomination, Long> {
    List<CashSettlementDenomination> findBySettlementBatchIdOrderByDenominationValueDesc(Long settlementBatchId);
    List<CashSettlementDenomination> findBySettlementBatchIdAndStageOrderByDenominationValueDesc(Long settlementBatchId, String stage);
}
