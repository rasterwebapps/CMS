package com.cms.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.PaymentInstrument;
import com.cms.model.enums.PaymentInstrumentStatus;

import jakarta.persistence.LockModeType;

public interface PaymentInstrumentRepository
        extends JpaRepository<PaymentInstrument, Long>, JpaSpecificationExecutor<PaymentInstrument> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pi FROM PaymentInstrument pi WHERE pi.id = :id")
    Optional<PaymentInstrument> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pi FROM PaymentInstrument pi WHERE pi.id IN :ids ORDER BY pi.id ASC")
    List<PaymentInstrument> findAllByIdInForUpdate(@Param("ids") Collection<Long> ids);

    Optional<PaymentInstrument> findByAcknowledgmentNumber(String acknowledgmentNumber);

    List<PaymentInstrument> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    List<PaymentInstrument> findByStudentIdAndStatusInOrderBySubmittedDateAsc(
        Long studentId, Collection<PaymentInstrumentStatus> statuses);

    @Query("SELECT COALESCE(SUM(pi.amount), 0) FROM PaymentInstrument pi " +
           "WHERE pi.studentId = :studentId AND pi.status IN :statuses")
    BigDecimal sumAmountByStudentIdAndStatusIn(
        @Param("studentId") Long studentId,
        @Param("statuses") Collection<PaymentInstrumentStatus> statuses);

    @Query("SELECT COALESCE(SUM(pi.amount), 0) FROM PaymentInstrument pi " +
           "WHERE pi.studentId = :studentId AND pi.status IN :statuses AND pi.submittedDate <= :asOfDate")
    BigDecimal sumTimelyAmountByStudentIdAndStatusIn(
        @Param("studentId") Long studentId,
        @Param("statuses") Collection<PaymentInstrumentStatus> statuses,
        @Param("asOfDate") LocalDate asOfDate);

    @Query("SELECT pi.studentId, COALESCE(SUM(pi.amount), 0), COUNT(pi) " +
           "FROM PaymentInstrument pi " +
           "WHERE pi.studentId IN :studentIds AND pi.status IN :statuses " +
           "GROUP BY pi.studentId")
    List<Object[]> sumActiveGroupedByStudentIds(
        @Param("studentIds") Collection<Long> studentIds,
        @Param("statuses") Collection<PaymentInstrumentStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pi FROM PaymentInstrument pi " +
           "WHERE pi.currentCustodianUserId = :custodianId AND pi.status = :status " +
           "ORDER BY pi.submittedDate ASC, pi.id ASC")
    List<PaymentInstrument> findByCustodianAndStatusForUpdate(
        @Param("custodianId") Long custodianId,
        @Param("status") PaymentInstrumentStatus status);

    @Query("SELECT pi FROM PaymentInstrument pi " +
           "WHERE pi.currentCustodianUserId = :custodianId AND pi.status = :status " +
           "ORDER BY pi.submittedDate ASC, pi.id ASC")
    List<PaymentInstrument> findByCustodianAndStatus(
        @Param("custodianId") Long custodianId,
        @Param("status") PaymentInstrumentStatus status);

    @Query("SELECT pi FROM PaymentInstrument pi " +
           "WHERE pi.currentCustodianUserId = :custodianId " +
           "AND pi.status = com.cms.model.enums.PaymentInstrumentStatus.RECEIVED " +
           "AND pi.submittedDate < :today " +
           "ORDER BY pi.submittedDate ASC, pi.id ASC")
    List<PaymentInstrument> findPriorDayUnsettledByCustodian(
        @Param("custodianId") Long custodianId,
        @Param("today") LocalDate today);

    List<PaymentInstrument> findByStatus(PaymentInstrumentStatus status);

    List<PaymentInstrument> findByLastHandoverIdAndStatus(Long lastHandoverId, PaymentInstrumentStatus status);

    List<PaymentInstrument> findBySettlementBatchIdOrderByIdAsc(Long settlementBatchId);

    List<PaymentInstrument> findByBankDepositIdOrderByIdAsc(Long bankDepositId);

    List<PaymentInstrument> findByBankDepositIdIn(Collection<Long> bankDepositIds);

    @Query("SELECT CASE WHEN COUNT(pi) > 0 THEN true ELSE false END FROM PaymentInstrument pi " +
           "WHERE LOWER(TRIM(pi.instrumentNumber)) = LOWER(TRIM(:instrumentNumber)) " +
           "AND LOWER(TRIM(pi.bankName)) = LOWER(TRIM(:bankName)) " +
           "AND pi.amount = :amount " +
           "AND pi.status NOT IN (com.cms.model.enums.PaymentInstrumentStatus.BOUNCED, " +
           "com.cms.model.enums.PaymentInstrumentStatus.CANCELLED_RETURNED)")
    boolean existsActiveDuplicateInstrument(
        @Param("instrumentNumber") String instrumentNumber,
        @Param("bankName") String bankName,
        @Param("amount") BigDecimal amount);

    @Query("SELECT pi.status, COUNT(pi), COALESCE(SUM(pi.amount), 0) " +
           "FROM PaymentInstrument pi GROUP BY pi.status")
    List<Object[]> countAndSumGroupedByStatus();
}
