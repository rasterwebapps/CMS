package com.cms.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.MiscCashCollection;
import com.cms.model.enums.MiscCollectionEntryStatus;

import jakarta.persistence.LockModeType;

public interface MiscCashCollectionRepository
        extends JpaRepository<MiscCashCollection, Long>, JpaSpecificationExecutor<MiscCashCollection> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category WHERE c.id = :id")
    Optional<MiscCashCollection> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category WHERE c.id = :id")
    Optional<MiscCashCollection> findByIdWithCategory(@Param("id") Long id);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.currentCustodianUserId = :custodianId " +
           "AND c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.CONFIRMED " +
           "AND c.paymentMode = com.cms.model.enums.MiscCollectionPaymentMode.CASH " +
           "AND c.settlementStatus = :status " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findByCustodianAndSettlementStatus(
        @Param("custodianId") Long custodianId,
        @Param("status") String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.currentCustodianUserId = :custodianId " +
           "AND c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.CONFIRMED " +
           "AND c.paymentMode = com.cms.model.enums.MiscCollectionPaymentMode.CASH " +
           "AND c.settlementStatus = :status " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findByCustodianAndSettlementStatusForUpdate(
        @Param("custodianId") Long custodianId,
        @Param("status") String status);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.currentCustodianUserId = :custodianId " +
           "AND c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.CONFIRMED " +
           "AND c.paymentMode = com.cms.model.enums.MiscCollectionPaymentMode.CASH " +
           "AND c.settlementStatus IN ('UNSETTLED', 'PENDING_PEER_HANDOVER', 'IN_SETTLEMENT') " +
           "AND c.createdAt < :todayStart " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findPriorDayUnsettledByCustodian(
        @Param("custodianId") Long custodianId,
        @Param("todayStart") Instant todayStart);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.currentCustodianUserId = :custodianId " +
           "AND c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.CONFIRMED " +
           "AND c.paymentMode = com.cms.model.enums.MiscCollectionPaymentMode.CASH " +
           "AND c.settlementStatus IN ('UNSETTLED', 'PENDING_PEER_HANDOVER', 'IN_SETTLEMENT') " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findAllUnsettledByCustodian(@Param("custodianId") Long custodianId);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.CONFIRMED " +
           "AND c.paymentMode = com.cms.model.enums.MiscCollectionPaymentMode.CASH " +
           "AND c.settlementStatus IN ('UNSETTLED', 'PENDING_PEER_HANDOVER', 'IN_SETTLEMENT') " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findAllUnsettledCashCollections();

    // Unconfirmed DRAFT queries (V3 Option B & V6: covers ALL payment modes)
    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.collectedByUserId = :collectorId " +
           "AND c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.DRAFT " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findDraftsByCollector(@Param("collectorId") Long collectorId);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.collectedByUserId = :collectorId " +
           "AND c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.DRAFT " +
           "AND c.createdAt < :todayStart " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findPriorDayDraftsByCollector(
        @Param("collectorId") Long collectorId,
        @Param("todayStart") Instant todayStart);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.entryStatus = com.cms.model.enums.MiscCollectionEntryStatus.DRAFT " +
           "AND c.createdAt < :todayStart " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findAllPriorDayDrafts(@Param("todayStart") Instant todayStart);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.settlementBatchId = :batchId " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findBySettlementBatchIdOrderByPaymentDateAscIdAsc(@Param("batchId") Long batchId);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.settlementBatchId IN :batchIds " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findBySettlementBatchIdIn(@Param("batchIds") Collection<Long> batchIds);

    @Query("SELECT c FROM MiscCashCollection c JOIN FETCH c.category " +
           "WHERE c.lastHandoverId = :handoverId " +
           "ORDER BY c.paymentDate ASC, c.id ASC")
    List<MiscCashCollection> findByLastHandoverIdOrderByPaymentDateAscIdAsc(@Param("handoverId") Long handoverId);

    long countByCategoryId(Long categoryId);

    long countByCollectedByUserIdAndEntryStatus(Long collectedByUserId, MiscCollectionEntryStatus entryStatus);
}
