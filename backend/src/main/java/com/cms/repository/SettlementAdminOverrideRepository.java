package com.cms.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.SettlementAdminOverride;

import jakarta.persistence.LockModeType;

public interface SettlementAdminOverrideRepository extends JpaRepository<SettlementAdminOverride, Long> {

    @Query("SELECT o FROM SettlementAdminOverride o " +
           "WHERE o.collectorUserId = :collectorUserId " +
           "AND o.status = 'ACTIVE' " +
           "AND o.validUntil > :now " +
           "ORDER BY o.validUntil DESC")
    List<SettlementAdminOverride> findActiveOverrides(@Param("collectorUserId") Long collectorUserId, @Param("now") Instant now);

    Optional<SettlementAdminOverride> findTopByCollectorUserIdOrderByCreatedAtDescIdDesc(Long collectorUserId);

    List<SettlementAdminOverride> findAllByOrderByCreatedAtDescIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM SettlementAdminOverride o WHERE o.id = :id")
    Optional<SettlementAdminOverride> findByIdForUpdate(@Param("id") Long id);
}
