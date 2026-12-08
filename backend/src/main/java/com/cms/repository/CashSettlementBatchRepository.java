package com.cms.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.CashSettlementBatch;
import com.cms.model.enums.SettlementBatchStatus;

import jakarta.persistence.LockModeType;

public interface CashSettlementBatchRepository extends JpaRepository<CashSettlementBatch, Long> {
    Optional<CashSettlementBatch> findBySettlementNumber(String settlementNumber);
    List<CashSettlementBatch> findAllByOrderByCreatedAtDescIdDesc();
    List<CashSettlementBatch> findByCollectorUserIdOrderByCreatedAtDescIdDesc(Long collectorUserId);
    List<CashSettlementBatch> findByStatusInOrderByCreatedAtDescIdDesc(Collection<SettlementBatchStatus> statuses);
    List<CashSettlementBatch> findByBankDepositId(Long bankDepositId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM CashSettlementBatch b WHERE b.id = :id")
    Optional<CashSettlementBatch> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM CashSettlementBatch b WHERE b.id IN :ids")
    List<CashSettlementBatch> findAllByIdInForUpdate(@Param("ids") Collection<Long> ids);
}
