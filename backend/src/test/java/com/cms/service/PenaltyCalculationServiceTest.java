package com.cms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cms.dto.CollectPenaltyRequest;
import com.cms.dto.CollectPenaltyResponse;
import com.cms.dto.PenaltyResponse;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.AcademicYear;
import com.cms.model.Enquiry;
import com.cms.model.Penalty;
import com.cms.model.Program;
import com.cms.model.SemesterFee;
import com.cms.model.Student;
import com.cms.model.StudentFeeAllocation;
import com.cms.model.TermBillingSchedule;
import com.cms.model.enums.FeeAllocationStatus;
import com.cms.model.enums.LateFeeType;
import com.cms.model.enums.PaymentMode;
import com.cms.model.enums.StudentStatus;
import com.cms.model.enums.TermType;
import com.cms.repository.AcademicYearRepository;
import com.cms.repository.EnquiryPaymentRepository;
import com.cms.repository.EnquiryRepository;
import com.cms.repository.FeeInstallmentRepository;
import com.cms.repository.PaymentInstrumentRepository;
import com.cms.repository.PenaltyRepository;
import com.cms.repository.SemesterFeeRepository;
import com.cms.repository.StudentFeeAllocationRepository;
import com.cms.repository.StudentRepository;
import com.cms.repository.TermBillingScheduleRepository;
import com.cms.util.CurrentUserResolver;

@ExtendWith(MockitoExtension.class)
class PenaltyCalculationServiceTest {

    @Mock private PenaltyRepository penaltyRepository;
    @Mock private SemesterFeeRepository semesterFeeRepository;
    @Mock private FeeInstallmentRepository installmentRepository;
    @Mock private StudentFeeAllocationRepository allocationRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private TermBillingScheduleRepository billingScheduleRepository;
    @Mock private AcademicYearRepository academicYearRepository;
    @Mock private UnifiedReceiptService unifiedReceiptService;
    @Mock private CashSettlementService cashSettlementService;
    @Mock private AuditLogService auditLogService;
    @Mock private CurrentUserResolver currentUserResolver;

    private PenaltyCalculationService service;

    private Student testStudent;
    private Program testProgram;
    private AcademicYear testAy;
    private StudentFeeAllocation testAllocation;
    private SemesterFee semesterFee1;

    @BeforeEach
    void setUp() {
        service = new PenaltyCalculationService(penaltyRepository, semesterFeeRepository,
            installmentRepository, allocationRepository, studentRepository);
        service.setBillingScheduleRepository(billingScheduleRepository);
        service.setAcademicYearRepository(academicYearRepository);
        service.setUnifiedReceiptService(unifiedReceiptService);
        service.setCashSettlementService(cashSettlementService);
        service.setAuditLogService(auditLogService);
        service.setCurrentUserResolver(currentUserResolver);

        testProgram = new Program();
        testProgram.setId(1L);
        testProgram.setName("B.Sc Nursing");

        testAy = new AcademicYear();
        testAy.setId(10L);
        testAy.setName(LocalDate.now().getYear() + "-" + (LocalDate.now().getYear() + 1));

        testStudent = new Student("CS2024001", "John", "Doe", "john@college.edu",
            testProgram, 1, LocalDate.of(2024, 6, 1), StudentStatus.ACTIVE);
        testStudent.setId(1L);

        testAllocation = new StudentFeeAllocation(
            testStudent, testProgram, new BigDecimal("200000"),
            BigDecimal.ZERO, null, BigDecimal.ZERO, new BigDecimal("200000"),
            FeeAllocationStatus.FINALIZED
        );
        testAllocation.setId(1L);

        semesterFee1 = new SemesterFee(testAllocation, 1, "Year 1 - First Semester", new BigDecimal("200000"),
            LocalDate.now().minusDays(30), 1);
        semesterFee1.setId(1L);
    }

    private void stubOddSchedule(LateFeeType type, String amount, int graceDays) {
        TermBillingSchedule schedule = new TermBillingSchedule(
            testAy, TermType.ODD, semesterFee1.getDueDate(), type, new BigDecimal(amount), graceDays);
        when(academicYearRepository.findByNameStartingWith(String.valueOf(LocalDate.now().getYear())))
            .thenReturn(Optional.of(testAy));
        when(billingScheduleRepository.findByAcademicYearIdAndTermType(10L, TermType.ODD))
            .thenReturn(Optional.of(schedule));
    }

    @Test
    void shouldCalculatePerDayPenaltyWithGraceDaysFromBillingSchedule() {
        stubOddSchedule(LateFeeType.PER_DAY, "50.00", 5);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentId(1L)).thenReturn(Optional.of(testAllocation));
        when(semesterFeeRepository.findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(1L))
            .thenReturn(List.of(semesterFee1));
        when(installmentRepository.sumAmountPaidBySemesterFeeId(1L)).thenReturn(BigDecimal.ZERO);
        when(penaltyRepository.findBySemesterFeeId(1L)).thenReturn(List.of());

        ArgumentCaptor<Penalty> savedCaptor = ArgumentCaptor.forClass(Penalty.class);
        when(penaltyRepository.save(savedCaptor.capture())).thenAnswer(inv -> {
            Penalty p = inv.getArgument(0);
            p.setId(1L);
            return p;
        });
        when(penaltyRepository.findByStudentId(1L)).thenAnswer(inv -> List.of(savedCaptor.getValue()));

        PenaltyResponse response = service.calculatePenalties(1L);

        // 30 days overdue - 5 grace days = 25 chargeable days * 50 = 1250
        Penalty saved = savedCaptor.getValue();
        assertThat(saved.getLateFeeType()).isEqualTo(LateFeeType.PER_DAY);
        assertThat(saved.getGraceDays()).isEqualTo(5);
        assertThat(saved.getTotalPenalty()).isEqualByComparingTo("1250.00");
        assertThat(response.totalPenalty()).isEqualByComparingTo("1250.00");
        assertThat(response.penalties().getFirst().overdueDays()).isEqualTo(25L);
    }

    @Test
    void shouldCalculateFlatPenaltyWithoutMultiplyingByDays() {
        stubOddSchedule(LateFeeType.FLAT, "500.00", 3);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentId(1L)).thenReturn(Optional.of(testAllocation));
        when(semesterFeeRepository.findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(1L))
            .thenReturn(List.of(semesterFee1));
        when(installmentRepository.sumAmountPaidBySemesterFeeId(1L)).thenReturn(BigDecimal.ZERO);
        when(penaltyRepository.findBySemesterFeeId(1L)).thenReturn(List.of());

        ArgumentCaptor<Penalty> savedCaptor = ArgumentCaptor.forClass(Penalty.class);
        when(penaltyRepository.save(savedCaptor.capture())).thenAnswer(inv -> {
            Penalty p = inv.getArgument(0);
            p.setId(2L);
            return p;
        });
        when(penaltyRepository.findByStudentId(1L)).thenAnswer(inv -> List.of(savedCaptor.getValue()));

        PenaltyResponse response = service.calculatePenalties(1L);

        assertThat(savedCaptor.getValue().getLateFeeType()).isEqualTo(LateFeeType.FLAT);
        assertThat(savedCaptor.getValue().getTotalPenalty()).isEqualByComparingTo("500.00");
        assertThat(response.totalPenalty()).isEqualByComparingTo("500.00");
    }

    @Test
    void shouldDeleteStaleUnpaidPenaltyWhenScheduleDisabledWithZeroAmount() {
        stubOddSchedule(LateFeeType.PER_DAY, "0.00", 0);
        Penalty stale = new Penalty(semesterFee1, testStudent, new BigDecimal("100"),
            semesterFee1.getDueDate(), new BigDecimal("3000"));
        stale.setId(1L);

        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentId(1L)).thenReturn(Optional.of(testAllocation));
        when(semesterFeeRepository.findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(1L))
            .thenReturn(List.of(semesterFee1));
        when(installmentRepository.sumAmountPaidBySemesterFeeId(1L)).thenReturn(BigDecimal.ZERO);
        when(penaltyRepository.findBySemesterFeeId(1L)).thenReturn(List.of(stale));
        when(penaltyRepository.findByStudentId(1L)).thenReturn(List.of());

        PenaltyResponse response = service.calculatePenalties(1L);

        verify(penaltyRepository).delete(stale);
        assertThat(response.totalPenalty()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void shouldFreezePenaltyAtFinalPaymentDateWhenPrincipalPaidLate() {
        stubOddSchedule(LateFeeType.PER_DAY, "100.00", 0);
        LocalDate paidDate = semesterFee1.getDueDate().plusDays(10); // Paid 10 days after due date (20 days ago)

        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentId(1L)).thenReturn(Optional.of(testAllocation));
        when(semesterFeeRepository.findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(1L))
            .thenReturn(List.of(semesterFee1));
        when(installmentRepository.sumAmountPaidBySemesterFeeId(1L)).thenReturn(new BigDecimal("200000"));
        when(installmentRepository.findMaxPaymentDateBySemesterFeeId(1L)).thenReturn(paidDate);
        when(penaltyRepository.findBySemesterFeeId(1L)).thenReturn(List.of());

        ArgumentCaptor<Penalty> savedCaptor = ArgumentCaptor.forClass(Penalty.class);
        when(penaltyRepository.save(savedCaptor.capture())).thenAnswer(inv -> {
            Penalty p = inv.getArgument(0);
            p.setId(3L);
            return p;
        });
        when(penaltyRepository.findByStudentId(1L)).thenAnswer(inv -> List.of(savedCaptor.getValue()));

        PenaltyResponse response = service.calculatePenalties(1L);

        assertThat(savedCaptor.getValue().getPenaltyEndDate()).isEqualTo(paidDate);
        assertThat(savedCaptor.getValue().getTotalPenalty()).isEqualByComparingTo("1000.00");
        assertThat(response.penalties().getFirst().isFrozen()).isTrue();
    }

    @Test
    void shouldNotCreatePenaltyWhenCoveredByEnquiryCredit() {
        EnquiryRepository enquiryRepo = mock(EnquiryRepository.class);
        EnquiryPaymentRepository enquiryPayRepo = mock(EnquiryPaymentRepository.class);
        service.setEnquiryRepository(enquiryRepo);
        service.setEnquiryPaymentRepository(enquiryPayRepo);

        Enquiry enq = new Enquiry();
        enq.setId(77L);
        stubOddSchedule(LateFeeType.PER_DAY, "100.00", 0);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentId(1L)).thenReturn(Optional.of(testAllocation));
        when(semesterFeeRepository.findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(1L))
            .thenReturn(List.of(semesterFee1));
        when(installmentRepository.sumAmountPaidBySemesterFeeId(1L)).thenReturn(BigDecimal.ZERO);
        when(enquiryRepo.findByConvertedStudentId(1L)).thenReturn(Optional.of(enq));
        when(enquiryPayRepo.sumAmountPaidByEnquiryId(77L)).thenReturn(new BigDecimal("200000"));
        when(installmentRepository.findMaxPaymentDateBySemesterFeeId(1L)).thenReturn(null);
        when(penaltyRepository.findBySemesterFeeId(1L)).thenReturn(List.of());
        when(penaltyRepository.findByStudentId(1L)).thenReturn(List.of());

        PenaltyResponse response = service.calculatePenalties(1L);

        assertThat(response.totalPenalty()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void shouldNotUpdatePaidOrWaivedPenalty() {
        Penalty paidPenalty = new Penalty(semesterFee1, testStudent, new BigDecimal("100"),
            semesterFee1.getDueDate(), new BigDecimal("1000"));
        paidPenalty.setId(1L);
        paidPenalty.setIsPaid(true);
        paidPenalty.setPenaltyEndDate(LocalDate.now().minusDays(10));

        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentId(1L)).thenReturn(Optional.of(testAllocation));
        when(semesterFeeRepository.findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(1L))
            .thenReturn(List.of(semesterFee1));
        when(installmentRepository.sumAmountPaidBySemesterFeeId(1L)).thenReturn(BigDecimal.ZERO);
        when(penaltyRepository.findBySemesterFeeId(1L)).thenReturn(List.of(paidPenalty));
        when(penaltyRepository.findByStudentId(1L)).thenReturn(List.of(paidPenalty));

        PenaltyResponse response = service.calculatePenalties(1L);

        assertThat(response.totalPenalty()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void shouldFreezePenaltyWhenTimelyChequeIsInClearance() {
        PaymentInstrumentRepository instRepo = mock(PaymentInstrumentRepository.class);
        service.setPaymentInstrumentRepository(instRepo);
        stubOddSchedule(LateFeeType.PER_DAY, "100.00", 0);

        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(allocationRepository.findByStudentId(1L)).thenReturn(Optional.of(testAllocation));
        when(semesterFeeRepository.findByAllocationIdOrderByYearNumberAscSemesterSequenceAsc(1L))
            .thenReturn(List.of(semesterFee1));
        when(installmentRepository.sumAmountPaidBySemesterFeeId(semesterFee1.getId())).thenReturn(BigDecimal.ZERO);
        when(instRepo.sumTimelyAmountByStudentIdAndStatusIn(eq(1L), anyCollection(), eq(semesterFee1.getDueDate())))
            .thenReturn(semesterFee1.getAmount());
        when(penaltyRepository.findBySemesterFeeId(1L)).thenReturn(List.of());
        when(penaltyRepository.findByStudentId(1L)).thenReturn(List.of());

        PenaltyResponse response = service.calculatePenalties(1L);

        assertThat(response.totalPenalty()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(penaltyRepository, never()).save(any());
    }

    @Test
    void shouldCollectPenaltyViaCashAndIssueLateFeeReceipt() {
        Penalty penalty = new Penalty(semesterFee1, testStudent, new BigDecimal("100"),
            LocalDate.now().minusDays(4), new BigDecimal("400.00"));
        penalty.setId(42L);
        penalty.setEffectiveDueDate(LocalDate.now().minusDays(4));
        penalty.setPenaltyEndDate(LocalDate.now());

        when(penaltyRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(penalty));
        when(cashSettlementService.assertEligibleToCollectAndGetOverrideId()).thenReturn(null);
        when(currentUserResolver.resolveFullName()).thenReturn("Accounts Admin");
        when(currentUserResolver.resolveCurrentUserId()).thenReturn(9L);
        when(unifiedReceiptService.generateReceiptNumber(anyInt())).thenReturn("RCP-2026-00099");
        when(penaltyRepository.save(any(Penalty.class))).thenAnswer(inv -> inv.getArgument(0));
        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(penaltyRepository.findByStudentId(1L)).thenReturn(List.of(penalty));

        CollectPenaltyRequest req = new CollectPenaltyRequest(LocalDate.now(), PaymentMode.CASH, null, "Paid in cash");
        CollectPenaltyResponse res = service.collectPenalty(42L, req);

        assertThat(res.receiptNumber()).isEqualTo("RCP-2026-00099");
        assertThat(res.feeCategory()).isEqualTo("LATE_FEE");
        assertThat(res.amountPaid()).isEqualByComparingTo("400.00");
        assertThat(penalty.getIsPaid()).isTrue();
        assertThat(penalty.getReceiptNumber()).isEqualTo("RCP-2026-00099");
        assertThat(res.updatedPenalties().totalPenalty()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(unifiedReceiptService).saveStudentReceipt(
            eq("RCP-2026-00099"), eq(1L), eq("John Doe"), eq("CS2024001"), any(),
            eq("B.Sc Nursing"), eq(new BigDecimal("400.00")), any(), eq("CASH"),
            any(), eq("Paid in cash"), eq("Late Fee Penalty — Year 1 - First Semester"),
            eq("Accounts Admin"), eq("LATE_FEE"), eq(9L), any(), any(), any(), any(), any());
        verify(auditLogService).record(eq("Accounts Admin"), eq("FEE_PENALTY_COLLECTED"), eq("Penalty"), eq("42"), any());
    }

    @Test
    void shouldRejectChequeOrDemandDraftForPenaltyCollection() {
        CollectPenaltyRequest req = new CollectPenaltyRequest(LocalDate.now(), PaymentMode.CHEQUE, "123456", null);

        assertThatThrownBy(() -> service.collectPenalty(42L, req))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Cash, UPI, Card, or Bank Transfer");
    }

    @Test
    void shouldRejectUpiWithoutTransactionReference() {
        CollectPenaltyRequest req = new CollectPenaltyRequest(LocalDate.now(), PaymentMode.UPI, "  ", null);

        assertThatThrownBy(() -> service.collectPenalty(42L, req))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Transaction reference is required");
    }

    @Test
    void shouldWaiveUnpaidPenaltyAndExcludeFromTotal() {
        Penalty penalty = new Penalty(semesterFee1, testStudent, new BigDecimal("100"),
            LocalDate.now().minusDays(10), new BigDecimal("1000"));
        penalty.setId(55L);
        penalty.setPenaltyEndDate(LocalDate.now());

        when(penaltyRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(penalty));
        when(currentUserResolver.resolveFullName()).thenReturn("College Admin");
        when(penaltyRepository.save(any(Penalty.class))).thenAnswer(inv -> inv.getArgument(0));
        when(studentRepository.findById(1L)).thenReturn(Optional.of(testStudent));
        when(penaltyRepository.findByStudentId(1L)).thenReturn(List.of(penalty));

        PenaltyResponse response = service.waivePenalty(55L, "Bank clearing delay — approved by Accounts");

        assertThat(penalty.getIsWaived()).isTrue();
        assertThat(penalty.getWaiveReason()).contains("Bank clearing delay");
        assertThat(response.totalPenalty()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.penalties().getFirst().isWaived()).isTrue();
    }

    @Test
    void shouldThrowWhenStudentNotFound() {
        when(studentRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.calculatePenalties(999L))
            .isInstanceOf(ResourceNotFoundException.class);
    }
}
