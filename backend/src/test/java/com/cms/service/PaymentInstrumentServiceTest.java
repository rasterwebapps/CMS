package com.cms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cms.dto.CollectPaymentRequest;
import com.cms.dto.CollectPaymentResponse;
import com.cms.dto.PaymentInstrumentDtos.BounceInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.CancelInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.ClearInstrumentRequest;
import com.cms.dto.PaymentInstrumentDtos.ClearInstrumentResponse;
import com.cms.dto.PaymentInstrumentDtos.PaymentInstrumentSummaryDto;
import com.cms.model.AppUser;
import com.cms.model.CashBankDeposit;
import com.cms.model.PaymentInstrument;
import com.cms.model.PaymentReceipt;
import com.cms.model.Student;
import com.cms.model.StudentFeeAllocation;
import com.cms.model.enums.ChequeBounceReasonCode;
import com.cms.model.enums.PaymentInstrumentStatus;
import com.cms.model.enums.PaymentMode;
import com.cms.repository.CashBankDepositRepository;
import com.cms.repository.CashSettlementBatchRepository;
import com.cms.repository.CashSettlementInstrumentRepository;
import com.cms.repository.PaymentInstrumentRepository;
import com.cms.repository.PaymentReceiptRepository;
import com.cms.config.PermSecurityBean;
import com.cms.util.CurrentUserResolver;

@ExtendWith(MockitoExtension.class)
class PaymentInstrumentServiceTest {

    @Mock private PaymentInstrumentRepository instrumentRepository;
    @Mock private PaymentReceiptRepository receiptRepository;
    @Mock private CashSettlementBatchRepository batchRepository;
    @Mock private CashBankDepositRepository depositRepository;
    @Mock private CashSettlementInstrumentRepository legacyInstrumentRepository;
    @Mock private ApplicationNumberSequenceService numberSequenceService;
    @Mock private CurrentUserResolver currentUserResolver;
    @Mock private PermSecurityBean permSecurityBean;
    @Mock private AuditLogService auditLogService;
    @Mock private PaymentCollectionService paymentCollectionService;

    private PaymentInstrumentService service;

    private AppUser cashier;
    private AppUser accountsOfficer;
    private Student student;
    private StudentFeeAllocation allocation;

    @BeforeEach
    void setUp() {
        service = new PaymentInstrumentService(
            instrumentRepository, receiptRepository, batchRepository, depositRepository,
            legacyInstrumentRepository, numberSequenceService, currentUserResolver,
            permSecurityBean, auditLogService, paymentCollectionService);

        cashier = new AppUser();
        cashier.setId(10L);
        cashier.setFullName("Cashier One");
        cashier.setKeycloakUsername("cc1");

        accountsOfficer = new AppUser();
        accountsOfficer.setId(20L);
        accountsOfficer.setFullName("Accounts Officer");
        accountsOfficer.setKeycloakUsername("acc1");

        student = new Student();
        student.setId(101L);
        student.setFirstName("Aarav");
        student.setLastName("Sharma");
        student.setRollNumber("2026CS001");

        allocation = new StudentFeeAllocation();
        allocation.setId(501L);
        allocation.setStudent(student);
        allocation.setHasHostelFee(false);

        lenient().when(batchRepository.findAllById(anyCollection())).thenReturn(List.of());
        lenient().when(depositRepository.findAllById(anyCollection())).thenReturn(List.of());
    }

    @Test
    void recordSubmission_issuesAckOnly_andDoesNotPostReceiptOrInstallment() {
        LocalDate today = LocalDate.now();
        CollectPaymentRequest req = new CollectPaymentRequest(
            new BigDecimal("25000.00"), today, PaymentMode.CHEQUE,
            "452910", "Semester 1 cheque", null, false,
            "State Bank of India", "Main Branch", today.minusDays(2), "Ramesh Sharma");

        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cashier));
        when(instrumentRepository.sumAmountByStudentIdAndStatusIn(eq(101L), anyCollection())).thenReturn(BigDecimal.ZERO);
        when(instrumentRepository.existsActiveDuplicateInstrument("452910", "State Bank of India", new BigDecimal("25000.00"))).thenReturn(false);
        when(receiptRepository.existsActiveDuplicateInstrument("452910", "State Bank of India", new BigDecimal("25000.00"))).thenReturn(false);
        when(numberSequenceService.nextInstrumentAckNumber(today)).thenReturn("ACK-2026-00001");
        when(instrumentRepository.save(any(PaymentInstrument.class))).thenAnswer(inv -> {
            PaymentInstrument pi = inv.getArgument(0);
            pi.setId(1L);
            return pi;
        });

        CollectPaymentResponse resp = service.recordSubmission(
            student, allocation, req, false, null, new BigDecimal("50000.00"), new BigDecimal("100000.00"));

        assertThat(resp.submissionType()).isEqualTo("INSTRUMENT_ACK");
        assertThat(resp.acknowledgmentNumber()).isEqualTo("ACK-2026-00001");
        assertThat(resp.receiptNumber()).isNull();
        assertThat(resp.instrumentStatus()).isEqualTo("RECEIVED");
        assertThat(resp.installmentBreakdown()).isEmpty();
        verify(paymentCollectionService, never()).realizeClearedInstrument(any(), any());
    }

    @Test
    void recordSubmission_blocksStaleChequeOlderThan90Days() {
        LocalDate today = LocalDate.now();
        CollectPaymentRequest staleReq = new CollectPaymentRequest(
            new BigDecimal("25000.00"), today, PaymentMode.CHEQUE,
            "123456", null, null, false,
            "HDFC Bank", "City", today.minusDays(95), "Ramesh Sharma");

        assertThatThrownBy(() -> service.recordSubmission(
            student, allocation, staleReq, false, null, new BigDecimal("50000.00"), new BigDecimal("50000.00")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("RBI 90-day");
    }

    @Test
    void clearInstrument_realizesFeeAndGeneratesOfficialReceiptOnBankValueDate() {
        LocalDate today = LocalDate.now();
        PaymentInstrument pi = buildDepositedInstrument(today.minusDays(3), today.minusDays(2), 77L);

        CashBankDeposit deposit = new CashBankDeposit();
        deposit.setId(77L);
        deposit.setDepositDate(today.minusDays(1));
        deposit.setDepositNumber("DEP-2026-00005");

        PaymentReceipt generatedReceipt = new PaymentReceipt();
        generatedReceipt.setId(900L);
        generatedReceipt.setReceiptNumber("RCP-2026-00412");

        CollectPaymentResponse realizedResp = new CollectPaymentResponse(
            "RCP-2026-00412", 101L, "Aarav Sharma", "2026CS001",
            new BigDecimal("25000.00"), today, PaymentMode.CHEQUE, "452910",
            null, "Semester 1: ₹25000.00", List.of(), "TUITION_ONLY",
            java.time.Instant.now(), BigDecimal.ZERO, "Cashier One",
            "RECEIPT", "ACK-2026-00001", 1L, "CLEARED");

        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsOfficer));
        when(instrumentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(pi));
        when(depositRepository.findById(77L)).thenReturn(Optional.of(deposit));
        when(paymentCollectionService.realizeClearedInstrument(pi, today))
            .thenReturn(new PaymentCollectionService.RealizedInstrumentResult(generatedReceipt, realizedResp));
        when(instrumentRepository.save(any(PaymentInstrument.class))).thenAnswer(inv -> inv.getArgument(0));

        ClearInstrumentResponse result = service.clearInstrument(1L, new ClearInstrumentRequest(today, "Credited in SBI"));

        assertThat(result.instrument().status()).isEqualTo("CLEARED");
        assertThat(result.instrument().receiptNumber()).isEqualTo("RCP-2026-00412");
        assertThat(result.instrument().bankValueDate()).isEqualTo(today);
        assertThat(result.realizedPayment().receiptNumber()).isEqualTo("RCP-2026-00412");
        verify(paymentCollectionService).realizeClearedInstrument(pi, today);
    }

    @Test
    void bounceInstrument_updatesStatusWithZeroFeeReversal() {
        LocalDate today = LocalDate.now();
        PaymentInstrument pi = buildDepositedInstrument(today.minusDays(3), today.minusDays(2), 77L);

        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsOfficer));
        when(instrumentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(pi));
        when(instrumentRepository.save(any(PaymentInstrument.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentInstrumentSummaryDto bounced = service.bounceInstrument(1L,
            new BounceInstrumentRequest(ChequeBounceReasonCode.INSUFFICIENT_FUNDS, "MEMO-998", "Returned unpaid by SBI"));

        assertThat(bounced.status()).isEqualTo("BOUNCED");
        assertThat(bounced.receiptNumber()).isNull();
        assertThat(bounced.bounceReasonCode()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(bounced.bankReturnMemoRef()).isEqualTo("MEMO-998");
        verify(paymentCollectionService, never()).realizeClearedInstrument(any(), any());
    }

    @Test
    void cancelOrReturnInstrument_allowedBeforeDeposit_blockedAfterDeposit() {
        LocalDate today = LocalDate.now();
        PaymentInstrument received = buildDepositedInstrument(today, today, null);
        received.setStatus(PaymentInstrumentStatus.RECEIVED);

        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cashier));
        when(instrumentRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(received));
        when(instrumentRepository.save(any(PaymentInstrument.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentInstrumentSummaryDto cancelled = service.cancelOrReturnInstrument(
            1L, new CancelInstrumentRequest("Wrong amount written on cheque leaf"));

        assertThat(cancelled.status()).isEqualTo("CANCELLED_RETURNED");
        assertThat(cancelled.cancellationReason()).contains("Wrong amount");

        PaymentInstrument deposited = buildDepositedInstrument(today, today, 77L);
        when(instrumentRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(deposited));

        assertThatThrownBy(() -> service.cancelOrReturnInstrument(
            2L, new CancelInstrumentRequest("Try cancel after deposit")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("RECEIVED or ACKNOWLEDGED");
    }

    private PaymentInstrument buildDepositedInstrument(LocalDate instrumentDate, LocalDate submittedDate, Long depositId) {
        PaymentInstrument pi = new PaymentInstrument();
        pi.setId(1L);
        pi.setAcknowledgmentNumber("ACK-2026-00001");
        pi.setStudentId(101L);
        pi.setStudentName("Aarav Sharma");
        pi.setRollNumber("2026CS001");
        pi.setInstrumentType("CHEQUE");
        pi.setInstrumentNumber("452910");
        pi.setBankName("State Bank of India");
        pi.setInstrumentDate(instrumentDate);
        pi.setDrawerName("Ramesh Sharma");
        pi.setAmount(new BigDecimal("25000.00"));
        pi.setSubmittedDate(submittedDate);
        pi.setCollectedByUserId(cashier.getId());
        pi.setCollectedByName(cashier.getFullName());
        pi.setCurrentCustodianUserId(cashier.getId());
        pi.setCurrentCustodianName(cashier.getFullName());
        pi.setBankDepositId(depositId);
        pi.setStatus(PaymentInstrumentStatus.BANK_DEPOSITED);
        return pi;
    }
}
