package com.cms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.CashDrawerHandover;
import com.cms.model.enums.DrawerHandoverStatus;

import jakarta.persistence.LockModeType;

public interface CashDrawerHandoverRepository extends JpaRepository<CashDrawerHandover, Long> {
    List<CashDrawerHandover> findByFromUserIdAndStatusOrderByCreatedAtDesc(Long fromUserId, DrawerHandoverStatus status);
    List<CashDrawerHandover> findByToUserIdAndStatusOrderByCreatedAtDesc(Long toUserId, DrawerHandoverStatus status);
    List<CashDrawerHandover> findByFromUserIdOrToUserIdOrderByCreatedAtDesc(Long fromUserId, Long toUserId);
    boolean existsByFromUserIdAndStatus(Long fromUserId, DrawerHandoverStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM CashDrawerHandover h WHERE h.id = :id")
    Optional<CashDrawerHandover> findByIdForUpdate(@Param("id") Long id);
}
