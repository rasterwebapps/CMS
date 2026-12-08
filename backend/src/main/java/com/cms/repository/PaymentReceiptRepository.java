package com.cms.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cms.model.PaymentReceipt;

import jakarta.persistence.LockModeType;

public interface PaymentReceiptRepository extends JpaRepository<PaymentReceipt, Long>, JpaSpecificationExecutor<PaymentReceipt> {

    List<PaymentReceipt> findAllByOrderByCreatedAtDescIdDesc();

    Optional<PaymentReceipt> findByReceiptNumber(String receiptNumber);

    List<PaymentReceipt> findByReceiptNumberIn(Collection<String> receiptNumbers);

    List<PaymentReceipt> findByPayerTypeAndPayerIdOrderByCreatedAtDesc(String payerType, Long payerId);

    List<PaymentReceipt> findByPaymentDateBetween(LocalDate start, LocalDate end);

    List<PaymentReceipt> findBySettlementBatchIdOrderByPaymentDateAscIdAsc(Long settlementBatchId);

    List<PaymentReceipt> findByLastHandoverIdOrderByPaymentDateAscIdAsc(Long handoverId);

    @Query("SELECT r FROM PaymentReceipt r WHERE r.currentCustodianUserId = :userId " +
           "AND r.settlementStatus = :status ORDER BY r.paymentDate ASC, r.id ASC")
    List<PaymentReceipt> findByCustodianAndSettlementStatus(@Param("userId") Long userId, @Param("status") String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM PaymentReceipt r WHERE r.currentCustodianUserId = :userId " +
           "AND r.settlementStatus = :status ORDER BY r.paymentDate ASC, r.id ASC")
    List<PaymentReceipt> findByCustodianAndSettlementStatusForUpdate(@Param("userId") Long userId, @Param("status") String status);

    /**
     * Prior-day unsettled physical receipts based on receipt creation timestamp (start of today in IST),
     * preventing future-dated paymentDate bypasses while allowing backdated entries recorded today.
     */
    @Query("SELECT r FROM PaymentReceipt r WHERE r.currentCustodianUserId = :userId " +
           "AND r.settlementStatus IN ('UNSETTLED', 'PENDING_PEER_HANDOVER', 'IN_SETTLEMENT') " +
           "AND r.createdAt < :startOfToday ORDER BY r.createdAt ASC, r.id ASC")
    List<PaymentReceipt> findPriorDayUnsettledByCustodian(@Param("userId") Long userId, @Param("startOfToday") Instant startOfToday);

    @Query("SELECT r FROM PaymentReceipt r WHERE r.currentCustodianUserId = :userId " +
           "AND r.settlementStatus IN ('UNSETTLED', 'PENDING_PEER_HANDOVER', 'IN_SETTLEMENT') " +
           "ORDER BY r.createdAt ASC, r.id ASC")
    List<PaymentReceipt> findAllUnsettledByCustodian(@Param("userId") Long userId);

    @Query("SELECT r FROM PaymentReceipt r WHERE r.settlementStatus IN ('UNSETTLED', 'PENDING_PEER_HANDOVER', 'IN_SETTLEMENT') " +
           "AND r.currentCustodianUserId IS NOT NULL ORDER BY r.createdAt ASC, r.id ASC")
    List<PaymentReceipt> findAllUnsettledPhysicalReceipts();

    @Query("SELECT COUNT(r) > 0 FROM PaymentReceipt r WHERE r.paymentMode IN ('CHEQUE', 'DEMAND_DRAFT') " +
           "AND r.instrumentStatus IN ('PENDING_CLEARANCE', 'CLEARED') " +
           "AND LOWER(TRIM(r.transactionReference)) = LOWER(TRIM(:instrumentNumber)) " +
           "AND LOWER(TRIM(COALESCE(r.instrumentBankName, ''))) = LOWER(TRIM(:bankName)) " +
           "AND r.amountPaid = :amount")
    boolean existsActiveDuplicateInstrument(
        @Param("instrumentNumber") String instrumentNumber,
        @Param("bankName") String bankName,
        @Param("amount") BigDecimal amount);

    long countByInstrumentStatus(String instrumentStatus);

    @Query(value = "SELECT COUNT(*) FROM payment_receipts pr " +
                   "WHERE COALESCE(pr.instrument_status, 'NOT_APPLICABLE') NOT IN ('BOUNCED', 'PENDING_CLEARANCE') " +
                   "AND NOT EXISTS (SELECT 1 FROM fee_refunds fr WHERE fr.original_receipt_number = pr.receipt_number AND fr.status = 'APPROVED')",
           nativeQuery = true)
    long countRealizedReceipts();

    @Query(value = "SELECT EXTRACT(YEAR FROM pr.payment_date)::int, EXTRACT(MONTH FROM pr.payment_date)::int, COALESCE(SUM(pr.amount_paid), 0) " +
                   "FROM payment_receipts pr WHERE pr.payment_date BETWEEN :from AND :to " +
                   "AND COALESCE(pr.instrument_status, 'NOT_APPLICABLE') NOT IN ('BOUNCED', 'PENDING_CLEARANCE') " +
                   "AND NOT EXISTS (SELECT 1 FROM fee_refunds fr WHERE fr.original_receipt_number = pr.receipt_number AND fr.status = 'APPROVED') " +
                   "GROUP BY 1, 2", nativeQuery = true)
    List<Object[]> sumAmountByYearMonth(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
