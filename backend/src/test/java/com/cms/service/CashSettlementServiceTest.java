package com.cms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import com.cms.config.PermSecurityBean;
import com.cms.dto.CashSettlementDtos.*;
import com.cms.model.AppUser;
import com.cms.model.CashDrawerHandover;
import com.cms.model.CashSettlementBatch;
import com.cms.model.CashSettlementInstrument;
import com.cms.model.FeeInstallment;
import com.cms.model.PaymentInstrument;
import com.cms.model.PaymentReceipt;
import com.cms.model.SettlementAdminOverride;
import com.cms.model.enums.ChequeBounceReasonCode;
import com.cms.model.enums.DrawerHandoverStatus;
import com.cms.model.enums.HandoverMode;
import com.cms.model.enums.OverrideReasonCode;
import com.cms.model.enums.PaymentInstrumentStatus;
import com.cms.model.enums.SettlementBatchStatus;
import com.cms.repository.AppUserRepository;
import com.cms.repository.CashBankDepositRepository;
import com.cms.repository.CashDrawerHandoverRepository;
import com.cms.repository.CashSettlementBatchRepository;
import com.cms.repository.CashSettlementDenominationRepository;
import com.cms.repository.CashSettlementInstrumentRepository;
import com.cms.repository.FeeInstallmentRepository;
import com.cms.repository.FeeRefundRepository;
import com.cms.repository.PaymentInstrumentRepository;
import com.cms.repository.PaymentReceiptRepository;
import com.cms.repository.SettlementAdminOverrideRepository;
import com.cms.util.CurrentUserResolver;
import com.fasterxml.jackson.databind.ObjectMapper;

class CashSettlementServiceTest {

    private PaymentReceiptRepository receiptRepository;
    private CashSettlementBatchRepository batchRepository;
    private CashSettlementDenominationRepository denominationRepository;
    private CashSettlementInstrumentRepository instrumentRepository;
    private CashBankDepositRepository bankDepositRepository;
    private CashDrawerHandoverRepository drawerHandoverRepository;
    private SettlementAdminOverrideRepository overrideRepository;
    private FeeInstallmentRepository installmentRepository;
    private FeeRefundRepository refundRepository;
    private AppUserRepository appUserRepository;
    private ApplicationNumberSequenceService numberSequenceService;
    private SystemConfigurationService systemConfigurationService;
    private AuditLogService auditLogService;
    private CurrentUserResolver currentUserResolver;
    private PermSecurityBean permSecurityBean;
    private PaymentInstrumentRepository paymentInstrumentRepository;

    private CashSettlementService service;
    private AppUser cc1;
    private AppUser cc2;
    private AppUser accountsUser;

    @BeforeEach
    void setUp() {
        receiptRepository = mock(PaymentReceiptRepository.class);
        batchRepository = mock(CashSettlementBatchRepository.class);
        denominationRepository = mock(CashSettlementDenominationRepository.class);
        instrumentRepository = mock(CashSettlementInstrumentRepository.class);
        bankDepositRepository = mock(CashBankDepositRepository.class);
        drawerHandoverRepository = mock(CashDrawerHandoverRepository.class);
        overrideRepository = mock(SettlementAdminOverrideRepository.class);
        installmentRepository = mock(FeeInstallmentRepository.class);
        refundRepository = mock(FeeRefundRepository.class);
        appUserRepository = mock(AppUserRepository.class);
        numberSequenceService = mock(ApplicationNumberSequenceService.class);
        systemConfigurationService = mock(SystemConfigurationService.class);
        auditLogService = mock(AuditLogService.class);
        currentUserResolver = mock(CurrentUserResolver.class);
        permSecurityBean = mock(PermSecurityBean.class);
        paymentInstrumentRepository = mock(PaymentInstrumentRepository.class);

        service = new CashSettlementService(
            receiptRepository, batchRepository, denominationRepository, instrumentRepository,
            bankDepositRepository, drawerHandoverRepository, overrideRepository, installmentRepository,
            refundRepository, appUserRepository, numberSequenceService, systemConfigurationService,
            auditLogService, currentUserResolver, permSecurityBean, new ObjectMapper().findAndRegisterModules());
        service.setPaymentInstrumentRepository(paymentInstrumentRepository);

        cc1 = new AppUser();
        cc1.setId(10L);
        cc1.setFullName("Cashier One");
        cc1.setKeycloakUsername("cc1");
        cc1.setActive(true);

        cc2 = new AppUser();
        cc2.setId(11L);
        cc2.setFullName("Cashier Two");
        cc2.setKeycloakUsername("cc2");
        cc2.setActive(true);

        accountsUser = new AppUser();
        accountsUser.setId(20L);
        accountsUser.setFullName("Accounts Officer");
        accountsUser.setKeycloakUsername("accounts1");
        accountsUser.setActive(true);
    }

    @Test
    void blocksNextDayCollectionWhenPriorDayUnsettledAndNoOverride() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(drawerHandoverRepository.existsByFromUserIdAndStatus(10L, DrawerHandoverStatus.PENDING_ACCEPTANCE))
            .thenReturn(false);

        PaymentReceipt yesterdayCash = new PaymentReceipt();
        yesterdayCash.setReceiptNumber("RCP-2026-00001");
        yesterdayCash.setAmountPaid(new BigDecimal("10000.00"));
        yesterdayCash.setPaymentDate(LocalDate.now().minusDays(1));
        yesterdayCash.setPaymentMode("CASH");

        when(receiptRepository.findPriorDayUnsettledByCustodian(any(), any()))
            .thenReturn(List.of(yesterdayCash));
        when(overrideRepository.findActiveOverrides(any(), any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.assertEligibleToCollectAndGetOverrideId())
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Collection blocked");
    }

    @Test
    void regularCashierCannotSelfAcknowledgeOwnBatch() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")).thenReturn(false);

        CashSettlementBatch batch = new CashSettlementBatch();
        batch.setId(1L);
        batch.setSettlementNumber("SET-2026-00001");
        batch.setCollectorUserId(10L);
        batch.setStatus(SettlementBatchStatus.PENDING_HANDOVER);
        batch.setTotalCashAmount(new BigDecimal("5000.00"));
        batch.setTotalBatchAmount(new BigDecimal("5000.00"));
        when(batchRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(batch));

        assertThatThrownBy(() -> service.acknowledgeBatch(1L, new AcknowledgeSettlementRequest(null, "self")))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("Self-acknowledgment is not permitted");
    }

    @Test
    void collegeAdminCanDirectAcknowledgeOwnBatchWhenCashiersUnavailable() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")).thenReturn(true);

        CashSettlementBatch batch = new CashSettlementBatch();
        batch.setId(2L);
        batch.setSettlementNumber("SET-2026-00002");
        batch.setCollectorUserId(10L);
        batch.setCollectorName("College Admin");
        batch.setStatus(SettlementBatchStatus.PENDING_HANDOVER);
        batch.setHandoverMode(HandoverMode.DIRECT_ACCOUNTS);
        batch.setTotalCashAmount(new BigDecimal("5000.00"));
        batch.setTotalBatchAmount(new BigDecimal("5000.00"));

        when(batchRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(batch));
        when(batchRepository.findById(2L)).thenReturn(Optional.of(batch));
        when(batchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(2L)).thenReturn(List.of());
        when(receiptRepository.findPriorDayUnsettledByCustodian(any(), any())).thenReturn(List.of());
        when(instrumentRepository.findBySettlementBatchIdOrderByIdAsc(2L)).thenReturn(List.of());
        when(denominationRepository.findBySettlementBatchIdOrderByDenominationValueDesc(2L)).thenReturn(List.of());
        when(overrideRepository.findActiveOverrides(any(), any())).thenReturn(List.of());

        SettlementBatchDetailDto result = service.acknowledgeBatch(2L, new AcknowledgeSettlementRequest(Map.of(500, 10), "Admin fallback"));
        assertThat(result.batch().status()).isEqualTo("SETTLED");
        assertThat(result.batch().adminDirectSettlement()).isTrue();
    }

    @Test
    void rejectsBackToBackOverrideWithoutIntermediateSettlement() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsUser));
        when(appUserRepository.findById(10L)).thenReturn(Optional.of(cc1));

        SettlementAdminOverride prev = new SettlementAdminOverride();
        prev.setStatus("EXPIRED");
        prev.setValidUntil(Instant.now().minusSeconds(3600));
        when(overrideRepository.findTopByCollectorUserIdOrderByCreatedAtDescIdDesc(10L))
            .thenReturn(Optional.of(prev));

        GrantOverrideRequest req = new GrantOverrideRequest(
            10L, OverrideReasonCode.COURIER_UNAVAILABLE, "Courier vehicle broke down on highway — need 24h override");
        assertThatThrownBy(() -> service.grantOverride(req))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Back-to-back emergency overrides are strictly prohibited");
    }

    @Test
    void bounceStudentChequeReversesFeeInstallmentAndRestoresBalance() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsUser));

        CashSettlementInstrument inst = new CashSettlementInstrument();
        inst.setId(99L);
        inst.setSettlementBatchId(5L);
        inst.setReceiptId(500L);
        inst.setReceiptNumber("RCP-2026-00500");
        inst.setStudentName("Arun Kumar");
        inst.setInstrumentType("CHEQUE");
        inst.setInstrumentNumber("482910");
        inst.setAmount(new BigDecimal("45000.00"));
        inst.setClearanceStatus("BANK_DEPOSITED");

        PaymentReceipt receipt = new PaymentReceipt();
        receipt.setId(500L);
        receipt.setReceiptNumber("RCP-2026-00500");
        receipt.setInstrumentStatus("PENDING_CLEARANCE");

        FeeInstallment fi = new FeeInstallment();
        fi.setId(700L);
        fi.setReceiptNumber("RCP-2026-00500");
        fi.setAmountPaid(new BigDecimal("45000.00"));

        when(instrumentRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(inst));
        when(receiptRepository.findById(500L)).thenReturn(Optional.of(receipt));
        when(installmentRepository.findByReceiptNumber("RCP-2026-00500")).thenReturn(List.of(fi));
        when(refundRepository.findByStatusIn(any())).thenReturn(List.of());
        when(batchRepository.findById(5L)).thenReturn(Optional.empty());

        InstrumentDto res = service.markInstrumentBounced(99L, new BounceInstrumentRequest(
            ChequeBounceReasonCode.INSUFFICIENT_FUNDS, "MEMO-991", "Returned unpaid by HDFC Bank"));

        assertThat(res.clearanceStatus()).isEqualTo("BOUNCED");
        assertThat(receipt.getInstrumentStatus()).isEqualTo("BOUNCED");
        assertThat(fi.getRefundedAt()).isNotNull();
        assertThat(fi.getRefundNumber()).isEqualTo("BOUNCED-RCP-2026-00500");
        verify(installmentRepository).saveAll(List.of(fi));
    }

    @Test
    void acceptMidShiftDrawerHandoverTransfersCustodianOnly() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc2));

        CashDrawerHandover handover = new CashDrawerHandover();
        handover.setId(50L);
        handover.setHandoverNumber("HND-2026-00001");
        handover.setFromUserId(10L);
        handover.setFromUserName("Cashier One");
        handover.setToUserId(11L);
        handover.setToUserName("Cashier Two");
        handover.setTotalAmount(new BigDecimal("12000.00"));
        handover.setStatus(DrawerHandoverStatus.PENDING_ACCEPTANCE);

        PaymentReceipt r = new PaymentReceipt();
        r.setId(101L);
        r.setReceiptNumber("RCP-2026-00101");
        r.setCollectedByUserId(10L);
        r.setCollectedBy("Cashier One");
        r.setCurrentCustodianUserId(10L);
        r.setCurrentCustodianName("Cashier One");
        r.setSettlementStatus("PENDING_PEER_HANDOVER");

        when(drawerHandoverRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(handover));
        when(receiptRepository.findByLastHandoverIdOrderByPaymentDateAscIdAsc(50L)).thenReturn(List.of(r));

        DrawerHandoverDto dto = service.acceptDrawerHandover(50L, new RespondDrawerHandoverRequest("Counted OK"));

        assertThat(dto.status()).isEqualTo("ACCEPTED");
        // Original collector preserved, physical custodian transferred to CC2!
        assertThat(r.getCollectedByUserId()).isEqualTo(10L);
        assertThat(r.getCurrentCustodianUserId()).isEqualTo(11L);
        assertThat(r.getCurrentCustodianName()).isEqualTo("Cashier Two");
        assertThat(r.getSettlementStatus()).isEqualTo("UNSETTLED");
    }

    @Test
    void rejectsDrawerHandoverToUnauthorizedUser() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(appUserRepository.findById(20L)).thenReturn(Optional.of(accountsUser));
        when(appUserRepository.userHasAnyPermission(20L, CashSettlementService.HANDOVER_RECEIVER_PERMISSIONS))
            .thenReturn(false);

        CreateDrawerHandoverRequest req = new CreateDrawerHandoverRequest(
            20L, Map.of(500, 10), "Leaving early for official work");

        assertThatThrownBy(() -> service.initiateDrawerHandover(req))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("not authorized to accept a cash drawer handover");
    }

    @Test
    void returnsLiveConfiguredOverrideCapWithNoUpperCeiling() {
        when(systemConfigurationService.findByKey("finance.settlement_override_max_amount"))
            .thenReturn(Optional.empty());
        assertThat(service.getOverrideConfig().maxExposureAmount()).isEqualByComparingTo("50000");

        com.cms.dto.SystemConfigurationResponse customCfg = new com.cms.dto.SystemConfigurationResponse(
            1L, "finance.settlement_override_max_amount", "250000",
            "Custom cap", com.cms.model.enums.ConfigDataType.DECIMAL, "FINANCE", true, Instant.now(), Instant.now());
        when(systemConfigurationService.findByKey("finance.settlement_override_max_amount"))
            .thenReturn(Optional.of(customCfg));
        assertThat(service.getOverrideConfig().maxExposureAmount()).isEqualByComparingTo("250000");
    }

    @Test
    void handoverReceiversRequireCreatePermissionOnly() {
        assertThat(CashSettlementService.HANDOVER_RECEIVER_PERMISSIONS)
            .containsExactly("CASH_SETTLEMENT_CREATE");
    }

    @Test
    void blocksClearingChequeBeforeBankDeposit() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsUser));
        CashSettlementInstrument inst = new CashSettlementInstrument();
        inst.setId(10L);
        inst.setClearanceStatus("ACKNOWLEDGED");
        when(instrumentRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(inst));

        assertThatThrownBy(() -> service.markInstrumentCleared(10L, new ClearInstrumentRequest(LocalDate.now(), null)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("must be BANK_DEPOSITED");
    }

    @Test
    void blocksBouncingChequeBeforeBankDeposit() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsUser));
        CashSettlementInstrument inst = new CashSettlementInstrument();
        inst.setId(11L);
        inst.setClearanceStatus("ACKNOWLEDGED");
        when(instrumentRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(inst));

        assertThatThrownBy(() -> service.markInstrumentBounced(11L, new BounceInstrumentRequest(
            ChequeBounceReasonCode.INSUFFICIENT_FUNDS, "MEMO-1", "Not yet deposited")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("must be BANK_DEPOSITED");
    }

    @Test
    void blocksSelfClearanceByCollectorWithoutOverride() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(permSecurityBean.has("CASH_SETTLEMENT_OVERRIDE")).thenReturn(false);

        CashSettlementInstrument inst = new CashSettlementInstrument();
        inst.setId(12L);
        inst.setSettlementBatchId(5L);
        inst.setClearanceStatus("BANK_DEPOSITED");
        CashSettlementBatch batch = new CashSettlementBatch();
        batch.setId(5L);
        batch.setCollectorUserId(10L);

        when(instrumentRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(inst));
        when(batchRepository.findById(5L)).thenReturn(Optional.of(batch));

        assertThatThrownBy(() -> service.markInstrumentCleared(12L, new ClearInstrumentRequest(LocalDate.now(), null)))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("Self-clearance is not permitted");
    }

    @Test
    void blocksPeerHandoverOfPriorDayUnsettledCash() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(appUserRepository.findById(11L)).thenReturn(Optional.of(cc2));
        when(appUserRepository.userHasAnyPermission(11L, CashSettlementService.HANDOVER_RECEIVER_PERMISSIONS)).thenReturn(true);
        when(appUserRepository.userHasAnyPermission(11L, List.of("CASH_SETTLEMENT_OVERRIDE"))).thenReturn(false);
        when(drawerHandoverRepository.existsByFromUserIdAndStatus(10L, DrawerHandoverStatus.PENDING_ACCEPTANCE)).thenReturn(false);
        when(drawerHandoverRepository.existsByFromUserIdAndStatus(11L, DrawerHandoverStatus.PENDING_ACCEPTANCE)).thenReturn(false);

        PaymentReceipt prior = new PaymentReceipt();
        prior.setId(1L);
        when(receiptRepository.findPriorDayUnsettledByCustodian(any(), any())).thenReturn(List.of(prior));

        assertThatThrownBy(() -> service.initiateDrawerHandover(
            new CreateDrawerHandoverRequest(11L, Map.of(500, 10), "Passing prior-day drawer")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("prior-day unsettled receipt");
    }

    @Test
    void revokesActiveOverride() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsUser));
        SettlementAdminOverride ov = new SettlementAdminOverride();
        ov.setId(7L);
        ov.setCollectorName("Cashier One");
        ov.setApprovedByName("College Admin");
        ov.setReasonCode(OverrideReasonCode.ACCOUNTS_DESK_CLOSED);
        ov.setReasonRemarks("Emergency holiday override granted");
        ov.setStatus("ACTIVE");
        ov.setValidUntil(Instant.now().plusSeconds(3600));

        when(overrideRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(ov));
        when(overrideRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ActiveOverrideInfo res = service.revokeOverride(7L, new RevokeOverrideRequest("Collector returned cash early"));
        assertThat(res.status()).isEqualTo("REVOKED");
        assertThat(res.revokedByName()).isEqualTo("Accounts Officer");
        assertThat(res.revokeReason()).isEqualTo("Collector returned cash early");
    }

    @Test
    void createSettlementBatchWithUndepositedPaymentInstrumentSucceeds() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(drawerHandoverRepository.existsByFromUserIdAndStatus(10L, DrawerHandoverStatus.PENDING_ACCEPTANCE))
            .thenReturn(false);
        when(receiptRepository.findByCustodianAndSettlementStatusForUpdate(10L, "UNSETTLED"))
            .thenReturn(List.of());

        PaymentInstrument pi = new PaymentInstrument();
        pi.setId(42L);
        pi.setAcknowledgmentNumber("ACK-2026-00001");
        pi.setPayerType("STUDENT");
        pi.setStudentId(100L);
        pi.setStudentName("Anitha S");
        pi.setRollNumber("2026NUR001");
        pi.setInstrumentType("CHEQUE");
        pi.setInstrumentNumber("123456");
        pi.setBankName("SBI");
        pi.setInstrumentDate(LocalDate.now());
        pi.setDrawerName("Anitha S");
        pi.setAmount(new BigDecimal("20000.00"));
        pi.setSubmittedDate(LocalDate.now());
        pi.setCurrentCustodianUserId(10L);
        pi.setCurrentCustodianName("Cashier One");
        pi.setStatus(PaymentInstrumentStatus.RECEIVED);
        pi.setBankDepositId(null); // Undeposited — triggers the former Map.of().get(null) NPE

        when(paymentInstrumentRepository.findByCustodianAndStatusForUpdate(10L, PaymentInstrumentStatus.RECEIVED))
            .thenReturn(List.of(pi));
        when(numberSequenceService.nextCashSettlementNumber(any(Integer.class))).thenReturn("SET-2026-00001");
        when(batchRepository.save(any())).thenAnswer(inv -> {
            CashSettlementBatch saved = inv.getArgument(0);
            saved.setId(501L);
            return saved;
        });
        when(batchRepository.findById(501L)).thenAnswer(inv -> {
            CashSettlementBatch b = new CashSettlementBatch();
            b.setId(501L);
            b.setSettlementNumber("SET-2026-00001");
            b.setCollectorUserId(10L);
            b.setCollectorName("Cashier One");
            b.setCollectionLocation("FRONT_OFFICE");
            b.setReceiptCount(1);
            b.setTotalCashAmount(BigDecimal.ZERO);
            b.setTotalChequeAmount(new BigDecimal("20000.00"));
            b.setTotalDdAmount(BigDecimal.ZERO);
            b.setTotalBatchAmount(new BigDecimal("20000.00"));
            b.setHandoverMode(HandoverMode.COURIER_RUNNER);
            b.setPouchSealNumber("SEAL7890");
            b.setCourierName("Kuamr");
            b.setCourierRole("DRIVER");
            b.setCourierPhone("8877665544");
            b.setStatus(SettlementBatchStatus.IN_TRANSIT);
            return Optional.of(b);
        });
        when(receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(501L)).thenReturn(List.of());
        when(denominationRepository.findBySettlementBatchIdOrderByDenominationValueDesc(501L)).thenReturn(List.of());
        when(instrumentRepository.findBySettlementBatchIdOrderByIdAsc(501L)).thenReturn(List.of());
        when(paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(501L)).thenReturn(List.of(pi));

        CreateSettlementBatchRequest req = new CreateSettlementBatchRequest(
            HandoverMode.COURIER_RUNNER,
            "FRONT_OFFICE",
            "SEAL7890",
            "Kuamr",
            "DRIVER",
            "8877665544",
            null,
            null);

        SettlementBatchDetailDto detail = service.createSettlementBatch(req);

        assertThat(detail.batch().settlementNumber()).isEqualTo("SET-2026-00001");
        assertThat(detail.batch().status()).isEqualTo("IN_TRANSIT");
        assertThat(detail.batch().totalBatchAmount()).isEqualByComparingTo("20000.00");
        assertThat(detail.instruments()).hasSize(1);
        assertThat(detail.instruments().getFirst().receiptNumber()).isEqualTo("ACK-2026-00001");
        assertThat(detail.instruments().getFirst().bankDepositId()).isNull();
        assertThat(pi.getStatus()).isEqualTo(PaymentInstrumentStatus.IN_TRANSIT);
        assertThat(pi.getSettlementBatchId()).isEqualTo(501L);
    }

    @Test
    void createSettlementBatchWithUndepositedLegacyChequeReceiptSucceeds() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cc1));
        when(drawerHandoverRepository.existsByFromUserIdAndStatus(10L, DrawerHandoverStatus.PENDING_ACCEPTANCE))
            .thenReturn(false);

        PaymentReceipt chequeReceipt = new PaymentReceipt();
        chequeReceipt.setId(701L);
        chequeReceipt.setReceiptNumber("RCP-2026-00701");
        chequeReceipt.setPayerType("STUDENT");
        chequeReceipt.setPayerId(100L);
        chequeReceipt.setPayerName("Anitha S");
        chequeReceipt.setPaymentMode("CHEQUE");
        chequeReceipt.setAmountPaid(new BigDecimal("15000.00"));
        chequeReceipt.setPaymentDate(LocalDate.now());
        chequeReceipt.setTransactionReference("654321");
        chequeReceipt.setInstrumentBankName("HDFC");
        chequeReceipt.setSettlementStatus("UNSETTLED");

        CashSettlementInstrument legacyInst = new CashSettlementInstrument();
        legacyInst.setId(801L);
        legacyInst.setSettlementBatchId(502L);
        legacyInst.setReceiptId(701L);
        legacyInst.setReceiptNumber("RCP-2026-00701");
        legacyInst.setInstrumentType("CHEQUE");
        legacyInst.setInstrumentNumber("654321");
        legacyInst.setAmount(new BigDecimal("15000.00"));
        legacyInst.setClearanceStatus("IN_SETTLEMENT");
        legacyInst.setBankDepositId(null);

        when(receiptRepository.findByCustodianAndSettlementStatusForUpdate(10L, "UNSETTLED"))
            .thenReturn(List.of(chequeReceipt));
        when(paymentInstrumentRepository.findByCustodianAndStatusForUpdate(10L, PaymentInstrumentStatus.RECEIVED))
            .thenReturn(List.of());
        when(numberSequenceService.nextCashSettlementNumber(any(Integer.class))).thenReturn("SET-2026-00002");
        when(batchRepository.save(any())).thenAnswer(inv -> {
            CashSettlementBatch saved = inv.getArgument(0);
            saved.setId(502L);
            return saved;
        });
        when(batchRepository.findById(502L)).thenAnswer(inv -> {
            CashSettlementBatch b = new CashSettlementBatch();
            b.setId(502L);
            b.setSettlementNumber("SET-2026-00002");
            b.setCollectorUserId(10L);
            b.setCollectorName("Cashier One");
            b.setCollectionLocation("FRONT_OFFICE");
            b.setReceiptCount(1);
            b.setTotalCashAmount(BigDecimal.ZERO);
            b.setTotalChequeAmount(new BigDecimal("15000.00"));
            b.setTotalDdAmount(BigDecimal.ZERO);
            b.setTotalBatchAmount(new BigDecimal("15000.00"));
            b.setHandoverMode(HandoverMode.DIRECT_ACCOUNTS);
            b.setStatus(SettlementBatchStatus.PENDING_HANDOVER);
            return Optional.of(b);
        });
        when(receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(502L))
            .thenReturn(List.of(chequeReceipt));
        when(denominationRepository.findBySettlementBatchIdOrderByDenominationValueDesc(502L)).thenReturn(List.of());
        when(instrumentRepository.findBySettlementBatchIdOrderByIdAsc(502L)).thenReturn(List.of(legacyInst));
        when(paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(502L)).thenReturn(List.of());

        CreateSettlementBatchRequest req = new CreateSettlementBatchRequest(
            HandoverMode.DIRECT_ACCOUNTS, "FRONT_OFFICE", null, null, null, null, null, null);

        SettlementBatchDetailDto detail = service.createSettlementBatch(req);

        assertThat(detail.batch().settlementNumber()).isEqualTo("SET-2026-00002");
        assertThat(detail.instruments()).hasSize(1);
        assertThat(detail.instruments().getFirst().bankDepositId()).isNull();
    }

    @Test
    void rejectBatchWithPaymentInstrumentPreservesSnapshotAndReturnsToReceived() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(accountsUser));
        when(permSecurityBean.hasAny(any(String[].class))).thenReturn(true);

        CashSettlementBatch batch = new CashSettlementBatch();
        batch.setId(503L);
        batch.setSettlementNumber("SET-2026-00003");
        batch.setCollectorUserId(10L);
        batch.setCollectorName("Cashier One");
        batch.setStatus(SettlementBatchStatus.IN_TRANSIT);
        batch.setHandoverMode(HandoverMode.COURIER_RUNNER);
        batch.setTotalChequeAmount(new BigDecimal("20000.00"));
        batch.setTotalBatchAmount(new BigDecimal("20000.00"));

        PaymentInstrument pi = new PaymentInstrument();
        pi.setId(43L);
        pi.setAcknowledgmentNumber("ACK-2026-00002");
        pi.setPayerType("STUDENT");
        pi.setStudentName("Anitha S");
        pi.setInstrumentType("CHEQUE");
        pi.setInstrumentNumber("123456");
        pi.setAmount(new BigDecimal("20000.00"));
        pi.setSubmittedDate(LocalDate.now());
        pi.setStatus(PaymentInstrumentStatus.IN_TRANSIT);
        pi.setSettlementBatchId(503L);

        when(batchRepository.findByIdForUpdate(503L)).thenReturn(Optional.of(batch));
        when(batchRepository.findById(503L)).thenReturn(Optional.of(batch));
        when(batchRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(receiptRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(503L)).thenReturn(List.of());
        when(denominationRepository.findBySettlementBatchIdOrderByDenominationValueDesc(503L)).thenReturn(List.of());
        when(instrumentRepository.findBySettlementBatchIdOrderByIdAsc(503L)).thenReturn(List.of());
        when(paymentInstrumentRepository.findBySettlementBatchIdOrderByIdAsc(503L))
            .thenReturn(List.of(pi))
            .thenReturn(List.of());

        SettlementBatchDetailDto detail = service.rejectBatch(503L, new RejectSettlementRequest("Pouch seal broken during transit"));

        assertThat(detail.batch().status()).isEqualTo("REJECTED");
        assertThat(pi.getStatus()).isEqualTo(PaymentInstrumentStatus.RECEIVED);
        assertThat(pi.getSettlementBatchId()).isNull();
        assertThat(batch.getRejectedReceiptsJson()).contains("ACK-2026-00002");
        assertThat(detail.receipts()).hasSize(1);
        assertThat(detail.receipts().getFirst().receiptNumber()).isEqualTo("ACK-2026-00002");
    }
}
