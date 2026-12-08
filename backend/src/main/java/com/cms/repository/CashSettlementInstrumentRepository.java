package com.cms.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.CashSettlementInstrument;

import jakarta.persistence.LockModeType;

public interface CashSettlementInstrumentRepository extends JpaRepository<CashSettlementInstrument, Long> {
    List<CashSettlementInstrument> findBySettlementBatchIdOrderByIdAsc(Long settlementBatchId);
    List<CashSettlementInstrument> findBySettlementBatchIdIn(Collection<Long> batchIds);
    List<CashSettlementInstrument> findByBankDepositId(Long bankDepositId);
    Optional<CashSettlementInstrument> findTopByReceiptNumberOrderByIdDesc(String receiptNumber);
    List<CashSettlementInstrument> findAllByOrderByCreatedAtDescIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM CashSettlementInstrument i WHERE i.id = :id")
    Optional<CashSettlementInstrument> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM CashSettlementInstrument i WHERE i.id IN :ids")
    List<CashSettlementInstrument> findAllByIdInForUpdate(@Param("ids") Collection<Long> ids);

    @Query("SELECT i FROM CashSettlementInstrument i WHERE " +
           "((:status IS NULL OR :status = '') AND i.clearanceStatus <> 'BATCH_REJECTED' OR i.clearanceStatus = :status) AND " +
           "(:q IS NULL OR :q = '' OR " +
           " LOWER(i.instrumentNumber) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.bankName, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.drawerName, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.studentName, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.rollNumber, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(i.receiptNumber) LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY i.createdAt DESC, i.id DESC")
    List<CashSettlementInstrument> searchInstruments(@Param("q") String q, @Param("status") String status);

    @Query("SELECT i FROM CashSettlementInstrument i JOIN CashSettlementBatch b ON b.id = i.settlementBatchId " +
           "WHERE b.collectorUserId = :collectorUserId AND " +
           "((:status IS NULL OR :status = '') AND i.clearanceStatus <> 'BATCH_REJECTED' OR i.clearanceStatus = :status) AND " +
           "(:q IS NULL OR :q = '' OR " +
           " LOWER(i.instrumentNumber) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.bankName, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.drawerName, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.studentName, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(COALESCE(i.rollNumber, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR " +
           " LOWER(i.receiptNumber) LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY i.createdAt DESC, i.id DESC")
    List<CashSettlementInstrument> searchInstrumentsByCollector(
        @Param("collectorUserId") Long collectorUserId,
        @Param("q") String q,
        @Param("status") String status);
}
