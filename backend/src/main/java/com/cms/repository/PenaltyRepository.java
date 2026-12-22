package com.cms.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.Penalty;

import jakarta.persistence.LockModeType;

public interface PenaltyRepository extends JpaRepository<Penalty, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Penalty p WHERE p.id = :id")
    Optional<Penalty> findByIdForUpdate(@Param("id") Long id);

    List<Penalty> findBySemesterFeeId(Long semesterFeeId);

    List<Penalty> findByStudentId(Long studentId);

    List<Penalty> findByStudentIdAndIsPaidFalse(Long studentId);

    List<Penalty> findByStudentIdInAndIsPaidFalse(Collection<Long> studentIds);

    List<Penalty> findByStudentIdAndIsPaidTrueOrderByPaymentDateDescIdDesc(Long studentId);

    Optional<Penalty> findByReceiptNumber(String receiptNumber);

    @Query("SELECT p.semesterFee.id, COALESCE(SUM(p.totalPenalty), 0) FROM Penalty p " +
           "WHERE p.semesterFee.id IN :semesterFeeIds AND p.isPaid = false AND COALESCE(p.isWaived, false) = false " +
           "GROUP BY p.semesterFee.id")
    List<Object[]> sumUnpaidPenaltyGroupedBySemesterFeeIds(@Param("semesterFeeIds") Collection<Long> semesterFeeIds);
}
