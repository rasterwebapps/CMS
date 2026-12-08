package com.cms.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cms.config.PermSecurityBean;
import com.cms.dto.CashSettlementDtos.CreateSettlementBatchRequest;
import com.cms.dto.CashSettlementDtos.RejectSettlementRequest;
import com.cms.dto.CashSettlementDtos.SettlementBatchDetailDto;
import com.cms.dto.MiscCashCollectionDtos.*;
import com.cms.model.AppUser;
import com.cms.model.CashSettlementBatch;
import com.cms.model.MiscCashCollection;
import com.cms.model.MiscCashCollectionMember;
import com.cms.model.MiscCollectionCategory;
import com.cms.model.PaymentReceipt;
import com.cms.model.Program;
import com.cms.model.Student;
import com.cms.model.enums.HandoverMode;
import com.cms.model.enums.MiscCollectionEntryMode;
import com.cms.model.enums.MiscCollectionEntryStatus;
import com.cms.model.enums.MiscCollectionPaymentMode;
import com.cms.model.enums.MiscCollectionSourceType;
import com.cms.model.enums.SettlementBatchStatus;
import com.cms.repository.*;
import com.cms.util.CurrentUserResolver;
import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class MiscCashCollectionServiceTest {

    @Mock private MiscCashCollectionRepository collectionRepository;
    @Mock private MiscCashCollectionMemberRepository memberRepository;
    @Mock private MiscCollectionCategoryRepository categoryRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private FacultyRepository facultyRepository;
    @Mock private ProgramRepository programRepository;
    @Mock private SpecialityRepository specialityRepository;
    @Mock private CashSettlementBatchRepository batchRepository;
    @Mock private CashSettlementService cashSettlementService;
    @Mock private ApplicationNumberSequenceService numberSequenceService;
    @Mock private AuditLogService auditLogService;
    @Mock private CurrentUserResolver currentUserResolver;
    @Mock private PermSecurityBean permSecurityBean;

    private MiscCashCollectionService service;
    private AppUser cashier;
    private AppUser supervisor;
    private MiscCollectionCategory wasteCategory;
    private MiscCollectionCategory studentCategory;

    @BeforeEach
    void setUp() {
        service = new MiscCashCollectionService(
            collectionRepository, memberRepository, categoryRepository,
            studentRepository, facultyRepository, programRepository, specialityRepository,
            batchRepository, cashSettlementService, numberSequenceService,
            auditLogService, currentUserResolver, permSecurityBean
        );

        cashier = new AppUser();
        cashier.setId(10L);
        cashier.setKeycloakUsername("cashier1");
        cashier.setFullName("Cashier One");
        cashier.setActive(true);

        supervisor = new AppUser();
        supervisor.setId(20L);
        supervisor.setKeycloakUsername("collegeadmin");
        supervisor.setFullName("College Admin");
        supervisor.setActive(true);

        wasteCategory = new MiscCollectionCategory();
        wasteCategory.setId(1L);
        wasteCategory.setCode("EWASTE_SALE");
        wasteCategory.setName("E-Waste Selling");
        wasteCategory.setApplicableSource("SALE");
        wasteCategory.setActive(true);

        studentCategory = new MiscCollectionCategory();
        studentCategory.setId(2L);
        studentCategory.setCode("STUDENT_EVENT");
        studentCategory.setName("Student Event / Excursion");
        studentCategory.setApplicableSource("STUDENT");
        studentCategory.setActive(true);
    }

    @Test
    void saveDraft_editDraft_confirmCash_lifecycleWorksAndLocksPostConfirm() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cashier));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(wasteCategory));
        when(numberSequenceService.nextMiscCollectionNumber(2026)).thenReturn("MSC-2026-00001");
        when(collectionRepository.save(any(MiscCashCollection.class))).thenAnswer(inv -> {
            MiscCashCollection c = inv.getArgument(0);
            if (c.getId() == null) c.setId(100L);
            return c;
        });

        // 1. Save Draft (CASH)
        SaveMiscCollectionRequest createReq = new SaveMiscCollectionRequest(
            1L, MiscCollectionSourceType.WASTE_OR_ITEM_SALE, MiscCollectionEntryMode.SINGLE,
            null, null, null, null, null, null,
            "Old CRT monitors", new BigDecimal("10"), "units", "Green Scrap Traders", "9876543210",
            1, new BigDecimal("5000"), LocalDate.of(2026, 12, 7),
            MiscCollectionPaymentMode.CASH, null, "E-waste lot #1", null
        );
        MiscCollectionDetailDto draft = service.saveDraft(createReq);

        assertEquals("MSC-2026-00001", draft.collection().referenceNumber());
        assertEquals("DRAFT", draft.collection().entryStatus());
        assertEquals("NOT_CONFIRMED", draft.collection().settlementStatus());
        assertEquals(new BigDecimal("5000"), draft.collection().totalAmount());
        verify(cashSettlementService).assertEligibleToCollectAndGetOverrideId();

        // 2. Edit Draft before Confirm (change amount 5000 -> 4500 -> V1 flag set)
        MiscCashCollection stored = new MiscCashCollection();
        stored.setId(100L);
        stored.setReferenceNumber("MSC-2026-00001");
        stored.setCategory(wasteCategory);
        stored.setSourceType(MiscCollectionSourceType.WASTE_OR_ITEM_SALE);
        stored.setEntryMode(MiscCollectionEntryMode.SINGLE);
        stored.setEntryStatus(MiscCollectionEntryStatus.DRAFT);
        stored.setSettlementStatus("NOT_CONFIRMED");
        stored.setTotalAmount(new BigDecimal("5000"));
        stored.setOriginalAmount(new BigDecimal("5000"));
        stored.setPaymentMode(MiscCollectionPaymentMode.CASH);
        stored.setOriginalPaymentMode(MiscCollectionPaymentMode.CASH);
        stored.setPaymentDate(LocalDate.of(2026, 12, 7));
        stored.setPayerName("Green Scrap Traders — Old CRT monitors");
        stored.setCollectedByUserId(10L);
        stored.setCollectedByName("Cashier One");
        stored.setCurrentCustodianUserId(10L);
        stored.setCurrentCustodianName("Cashier One");

        when(collectionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(stored));
        when(permSecurityBean.has("MISC_COLLECTION_VOID")).thenReturn(false);

        SaveMiscCollectionRequest editReq = new SaveMiscCollectionRequest(
            1L, MiscCollectionSourceType.WASTE_OR_ITEM_SALE, MiscCollectionEntryMode.SINGLE,
            null, null, null, null, null, null,
            "Old CRT monitors", new BigDecimal("9"), "units", "Green Scrap Traders", "9876543210",
            1, new BigDecimal("4500"), LocalDate.of(2026, 12, 7),
            MiscCollectionPaymentMode.CASH, null, "Adjusted count to 9 units", null
        );
        MiscCollectionDetailDto edited = service.updateDraft(100L, editReq);
        assertEquals(new BigDecimal("4500"), edited.collection().totalAmount());
        assertEquals(new BigDecimal("5000"), edited.collection().originalAmount());
        assertTrue(edited.collection().amountOrModeEdited());
        assertEquals(1, edited.collection().editCount());

        // 3. Confirm by Supervisor (V2: no eligibility block; V4: custodian stays Cashier One!)
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(supervisor));
        when(memberRepository.findByCollectionIdOrderByIdAsc(100L)).thenReturn(List.of());

        MiscCollectionDetailDto confirmed = service.confirmCollection(100L);
        assertEquals("CONFIRMED", confirmed.collection().entryStatus());
        assertEquals("UNSETTLED", confirmed.collection().settlementStatus());
        assertEquals(10L, confirmed.collection().currentCustodianUserId());
        assertEquals("College Admin", confirmed.collection().confirmedByName());
        // Still only called once (during saveDraft), NOT during confirmCollection (V2)
        verify(cashSettlementService, times(1)).assertEligibleToCollectAndGetOverrideId();

        // 4. Editing after Confirm is strictly blocked
        assertThrows(IllegalStateException.class, () -> service.updateDraft(100L, editReq));
    }

    @Test
    void upiRequiresTransactionRef_andSetsNotApplicableOnConfirm() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cashier));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(wasteCategory));

        SaveMiscCollectionRequest missingUtr = new SaveMiscCollectionRequest(
            1L, MiscCollectionSourceType.WASTE_OR_ITEM_SALE, MiscCollectionEntryMode.SINGLE,
            null, null, null, null, null, null,
            "Library newspapers", null, null, "Paper Buyer", null,
            1, new BigDecimal("1200"), LocalDate.of(2026, 12, 7),
            MiscCollectionPaymentMode.UPI, "  ", null, null
        );
        assertThrows(IllegalArgumentException.class, () -> service.saveDraft(missingUtr));

        when(numberSequenceService.nextMiscCollectionNumber(2026)).thenReturn("MSC-2026-00002");
        when(collectionRepository.save(any(MiscCashCollection.class))).thenAnswer(inv -> {
            MiscCashCollection c = inv.getArgument(0);
            if (c.getId() == null) c.setId(101L);
            return c;
        });

        SaveMiscCollectionRequest validUpi = new SaveMiscCollectionRequest(
            1L, MiscCollectionSourceType.WASTE_OR_ITEM_SALE, MiscCollectionEntryMode.SINGLE,
            null, null, null, null, null, null,
            "Library newspapers", null, null, "Paper Buyer", null,
            1, new BigDecimal("1200"), LocalDate.of(2026, 12, 7),
            MiscCollectionPaymentMode.UPI, "UPI123456789", null, null
        );
        MiscCollectionDetailDto draft = service.saveDraft(validUpi);
        assertEquals("NOT_CONFIRMED", draft.collection().settlementStatus());
        verify(cashSettlementService, never()).assertEligibleToCollectAndGetOverrideId();
    }

    @Test
    void wholeClassBulkChecklist_computesTotalFromMembers() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cashier));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(studentCategory));
        when(numberSequenceService.nextMiscCollectionNumber(2026)).thenReturn("MSC-2026-00003");

        Program prog = new Program();
        prog.setId(5L);
        prog.setName("B.Sc Nursing");
        when(programRepository.findById(5L)).thenReturn(Optional.of(prog));

        Student s1 = new Student();
        s1.setId(51L); s1.setFirstName("Asha"); s1.setLastName("Rao"); s1.setRollNumber("RN01");
        Student s2 = new Student();
        s2.setId(52L); s2.setFirstName("Bala"); s2.setLastName("K"); s2.setRollNumber("RN02");
        when(studentRepository.findById(51L)).thenReturn(Optional.of(s1));
        when(studentRepository.findById(52L)).thenReturn(Optional.of(s2));

        when(collectionRepository.save(any(MiscCashCollection.class))).thenAnswer(inv -> {
            MiscCashCollection c = inv.getArgument(0);
            c.setId(102L);
            return c;
        });
        when(memberRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        SaveMiscCollectionRequest req = new SaveMiscCollectionRequest(
            2L, MiscCollectionSourceType.STUDENT_CLASS, MiscCollectionEntryMode.BULK_MEMBER_LIST,
            null, 5L, 2, null, null, null,
            null, null, null, null, null,
            null, null, LocalDate.of(2026, 12, 7),
            MiscCollectionPaymentMode.CASH, null, "Excursion",
            List.of(
                new MemberLineInput(51L, new BigDecimal("500"), null),
                new MemberLineInput(52L, new BigDecimal("500"), null)
            )
        );
        MiscCollectionDetailDto saved = service.saveDraft(req);
        assertEquals(new BigDecimal("1000"), saved.collection().totalAmount());
        assertEquals(2, saved.collection().memberCount());
        assertEquals(2, saved.members().size());
    }

    @Test
    void adminVoid_succeedsPreSettlement_andBlocksInSettlementOrSettled() {
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(supervisor));

        MiscCashCollection unsettled = new MiscCashCollection();
        unsettled.setId(200L);
        unsettled.setReferenceNumber("MSC-2026-00010");
        unsettled.setCategory(wasteCategory);
        unsettled.setSourceType(MiscCollectionSourceType.WASTE_OR_ITEM_SALE);
        unsettled.setEntryMode(MiscCollectionEntryMode.SINGLE);
        unsettled.setEntryStatus(MiscCollectionEntryStatus.CONFIRMED);
        unsettled.setSettlementStatus("UNSETTLED");
        unsettled.setTotalAmount(new BigDecimal("2000"));
        unsettled.setOriginalAmount(new BigDecimal("2000"));
        unsettled.setPaymentMode(MiscCollectionPaymentMode.CASH);
        unsettled.setOriginalPaymentMode(MiscCollectionPaymentMode.CASH);
        unsettled.setPaymentDate(LocalDate.of(2026, 12, 7));
        unsettled.setPayerName("Buyer X");
        unsettled.setCollectedByUserId(10L);
        unsettled.setCollectedByName("Cashier One");
        unsettled.setCurrentCustodianUserId(10L);
        unsettled.setCurrentCustodianName("Cashier One");

        when(collectionRepository.findByIdForUpdate(200L)).thenReturn(Optional.of(unsettled));
        when(collectionRepository.save(any(MiscCashCollection.class))).thenAnswer(inv -> inv.getArgument(0));
        when(memberRepository.findByCollectionIdOrderByIdAsc(200L)).thenReturn(List.of());

        MiscCollectionDetailDto voided = service.voidCollection(200L, new VoidMiscCollectionRequest("Duplicate entry by mistake"));
        assertEquals("VOIDED", voided.collection().entryStatus());
        assertEquals("VOIDED", voided.collection().settlementStatus());

        // Now verify IN_SETTLEMENT cannot be voided
        MiscCashCollection inBatch = new MiscCashCollection();
        inBatch.setId(201L);
        inBatch.setReferenceNumber("MSC-2026-00011");
        inBatch.setCategory(wasteCategory);
        inBatch.setEntryStatus(MiscCollectionEntryStatus.CONFIRMED);
        inBatch.setSettlementStatus("IN_SETTLEMENT");
        when(collectionRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(inBatch));

        assertThrows(IllegalStateException.class,
            () -> service.voidCollection(201L, new VoidMiscCollectionRequest("Trying to void batched entry")));
    }

    @Test
    void cashSettlementService_blocksBatchWithUnconfirmedDrafts_andSplitsFeeVsMiscCash() {
        PaymentReceiptRepository receiptRepo = mock(PaymentReceiptRepository.class);
        CashSettlementBatchRepository settlementBatchRepo = mock(CashSettlementBatchRepository.class);
        CashSettlementDenominationRepository denomRepo = mock(CashSettlementDenominationRepository.class);
        CashSettlementInstrumentRepository instRepo = mock(CashSettlementInstrumentRepository.class);
        CashBankDepositRepository bankDepositRepo = mock(CashBankDepositRepository.class);
        CashDrawerHandoverRepository handoverRepo = mock(CashDrawerHandoverRepository.class);
        SettlementAdminOverrideRepository overrideRepo = mock(SettlementAdminOverrideRepository.class);
        FeeInstallmentRepository installmentRepo = mock(FeeInstallmentRepository.class);
        FeeRefundRepository refundRepo = mock(FeeRefundRepository.class);
        AppUserRepository appUserRepo = mock(AppUserRepository.class);
        SystemConfigurationService sysCfg = mock(SystemConfigurationService.class);

        CashSettlementService settlementSvc = new CashSettlementService(
            receiptRepo, settlementBatchRepo, denomRepo, instRepo, bankDepositRepo,
            handoverRepo, overrideRepo, installmentRepo, refundRepo, appUserRepo,
            numberSequenceService, sysCfg, auditLogService, currentUserResolver,
            permSecurityBean, new ObjectMapper().findAndRegisterModules()
        );
        settlementSvc.setMiscCashCollectionRepository(collectionRepository);

        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(cashier));
        when(handoverRepo.existsByFromUserIdAndStatus(eq(10L), any())).thenReturn(false);

        // 1. Unconfirmed Draft Guard blocks EOD batch creation
        MiscCashCollection draft = new MiscCashCollection();
        draft.setId(300L);
        draft.setTotalAmount(new BigDecimal("500"));
        when(collectionRepository.findDraftsByCollector(10L)).thenReturn(List.of(draft));

        CreateSettlementBatchRequest batchReq = new CreateSettlementBatchRequest(
            HandoverMode.DIRECT_ACCOUNTS, "FRONT_OFFICE", null, null, null, null, null, Map.of(500, 1));
        assertThrows(IllegalStateException.class, () -> settlementSvc.createSettlementBatch(batchReq));

        // 2. Once confirmed, unified batch combines Fee Cash (2000) + Misc Cash (1000) = 3000 with G1 split
        when(collectionRepository.findDraftsByCollector(10L)).thenReturn(List.of());

        PaymentReceipt feeRcp = new PaymentReceipt();
        feeRcp.setId(1L);
        feeRcp.setReceiptNumber("RCP-2026-00001");
        feeRcp.setPayerType("STUDENT");
        feeRcp.setPayerName("Student A");
        feeRcp.setAmountPaid(new BigDecimal("2000"));
        feeRcp.setPaymentDate(LocalDate.of(2026, 12, 7));
        feeRcp.setPaymentMode("CASH");
        feeRcp.setSettlementStatus("UNSETTLED");
        feeRcp.setCurrentCustodianUserId(10L);

        MiscCashCollection confirmedMisc = new MiscCashCollection();
        confirmedMisc.setId(301L);
        confirmedMisc.setReferenceNumber("MSC-2026-00020");
        confirmedMisc.setCategory(wasteCategory);
        confirmedMisc.setSourceType(MiscCollectionSourceType.WASTE_OR_ITEM_SALE);
        confirmedMisc.setEntryStatus(MiscCollectionEntryStatus.CONFIRMED);
        confirmedMisc.setPaymentMode(MiscCollectionPaymentMode.CASH);
        confirmedMisc.setTotalAmount(new BigDecimal("1000"));
        confirmedMisc.setPaymentDate(LocalDate.of(2026, 12, 7));
        confirmedMisc.setPayerName("Buyer Y");
        confirmedMisc.setCollectedByName("Cashier One");
        confirmedMisc.setCurrentCustodianUserId(10L);
        confirmedMisc.setCurrentCustodianName("Cashier One");
        confirmedMisc.setSettlementStatus("UNSETTLED");

        when(receiptRepo.findByCustodianAndSettlementStatusForUpdate(10L, "UNSETTLED")).thenReturn(List.of(feeRcp));
        when(collectionRepository.findByCustodianAndSettlementStatusForUpdate(10L, "UNSETTLED")).thenReturn(List.of(confirmedMisc));
        when(numberSequenceService.nextCashSettlementNumber(anyInt())).thenReturn("SET-2026-00099");

        CashSettlementBatch savedBatchHolder[] = new CashSettlementBatch[1];
        when(settlementBatchRepo.save(any(CashSettlementBatch.class))).thenAnswer(inv -> {
            CashSettlementBatch b = inv.getArgument(0);
            b.setId(99L);
            savedBatchHolder[0] = b;
            return b;
        });
        when(settlementBatchRepo.findById(99L)).thenAnswer(inv -> Optional.of(savedBatchHolder[0]));
        when(receiptRepo.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(99L)).thenReturn(List.of(feeRcp));
        when(collectionRepository.findBySettlementBatchIdOrderByPaymentDateAscIdAsc(99L)).thenReturn(List.of(confirmedMisc));
        when(denomRepo.findBySettlementBatchIdOrderByDenominationValueDesc(99L)).thenReturn(List.of());
        when(instRepo.findBySettlementBatchIdOrderByIdAsc(99L)).thenReturn(List.of());

        CreateSettlementBatchRequest unifiedReq = new CreateSettlementBatchRequest(
            HandoverMode.DIRECT_ACCOUNTS, "FRONT_OFFICE", null, null, null, null, null, Map.of(500, 6));
        SettlementBatchDetailDto detail = settlementSvc.createSettlementBatch(unifiedReq);

        assertEquals(new BigDecimal("3000"), detail.batch().totalCashAmount());
        assertEquals(new BigDecimal("2000"), detail.batch().feeCashAmount());
        assertEquals(new BigDecimal("1000"), detail.batch().miscCashAmount());
        assertEquals(2, detail.receipts().size());
        assertEquals("IN_SETTLEMENT", confirmedMisc.getSettlementStatus());
        assertEquals(99L, confirmedMisc.getSettlementBatchId());

        // 3. Reject batch releases Misc Cash back to UNSETTLED and preserves snapshot
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(supervisor));
        when(settlementBatchRepo.findByIdForUpdate(99L)).thenReturn(Optional.of(savedBatchHolder[0]));
        when(permSecurityBean.hasAny(any(String[].class))).thenReturn(true);

        SettlementBatchDetailDto rejected = settlementSvc.rejectBatch(99L, new RejectSettlementRequest("Cash count mismatch"));
        assertEquals("REJECTED", rejected.batch().status());
        assertEquals("UNSETTLED", confirmedMisc.getSettlementStatus());
        assertNull(confirmedMisc.getSettlementBatchId());
        assertNotNull(savedBatchHolder[0].getRejectedReceiptsJson());
        assertTrue(savedBatchHolder[0].getRejectedReceiptsJson().contains("MSC-2026-00020"));
    }
}
