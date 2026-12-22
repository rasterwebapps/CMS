import { Component, computed, effect, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AbstractControl, FormBuilder, FormGroup, FormsModule, ReactiveFormsModule, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { DatePipe, DecimalPipe } from '@angular/common';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { InrPipe } from '../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../shared/pipes/app-date.pipe';
import { PaymentModeLabelPipe } from '../../../shared/pipes/payment-mode-label.pipe';
import { FinanceService } from '../finance.service';
import { StudentFeeAllocation, InstallmentFeeDetail, Receipt, EnquiryCreditApplication, ReceiptDisplayData, CollectPaymentRequest, CollectPenaltyRequest, PenaltyDetail } from '../finance.model';
import { formatAdmissionCategory } from '../../student/student.model';
import { CmsStatusBadgeComponent } from '../../../shared/status-badge/status-badge.component';
import { CmsTypeBadgeComponent } from '../../../shared/type-badge/type-badge.component';
import { CmsRowActionButtonComponent } from '../../../shared/row-action-button/row-action-button.component';
import { CashDenominationComponent } from '../../../shared/cash-denomination/cash-denomination.component';
import { FeeReceiptDialogComponent } from '../../../shared/fee-receipt-dialog/fee-receipt-dialog.component';
import { InstrumentAckDialogComponent } from '../../../shared/instrument-ack-dialog/instrument-ack-dialog.component';
import { ToastService } from '../../../core/toast/toast.service';
import { printFeeReceipt, downloadFeeReceipt, printChequeBounceMemo, downloadChequeBounceMemo, InstrumentAckSlipData, printInstrumentAckSlip } from '../../../shared/utils/print-receipt.utils';
import { PaymentInstrumentService } from '../instruments/payment-instrument.service';
import { PaymentInstrumentSummary } from '../instruments/payment-instrument.model';
import { CmsTourButtonComponent } from '../../../shared/tour/tour-button.component';
import { CmsDateInputComponent } from '../../../shared/date-input/date-input.component';
import { TourService } from '../../../shared/tour/tour.service';
import { STUDENT_FEE_DETAIL_TOUR, STUDENT_FEE_DETAIL_FLOW_MAP } from '../../../shared/tour/tours/finance.tours';
import { getPaymentModeLabel, PAYMENT_MODES, PENALTY_PAYMENT_MODES } from '../../../shared/utils/payment-mode.utils';
import { PermissionService } from '../../../core/permissions/permission.service';
import { transactionReferenceRequiredValidator } from '../../../shared/validators/transaction-reference-validator';
import { scrollToFirstInvalid } from '../../../shared/utils/scroll-to-invalid';
import { HttpErrorResponse } from '@angular/common/http';

export interface ReceiptGroup {
  receiptNumber: string;
  paymentDate: string;
  paymentMode: string | null;
  transactionReference: string | null;
  totalAmount: number;
  receiptType: 'PAYMENT' | 'ENQUIRY_PAYMENT' | 'REFUND' | 'CHEQUE_BOUNCE' | 'LATE_FEE';
  originalReceiptNumber: string | null;
  instrumentStatus: string | null;
  instrumentBankName: string | null;
  bouncedAt: string | null;
  bounceReason: string | null;
  bankReturnMemoRef: string | null;
  lines: Receipt[];
}


@Component({
  selector: 'app-student-fee-detail',
  standalone: true,
  imports: [
    AppDatePipe, PaymentModeLabelPipe, InrPipe, RouterLink, DatePipe, DecimalPipe,
    FormsModule, ReactiveFormsModule, MatTooltipModule, MatProgressSpinnerModule, MatCheckboxModule,
    CmsStatusBadgeComponent, CmsTypeBadgeComponent, CmsRowActionButtonComponent, CashDenominationComponent, FeeReceiptDialogComponent, InstrumentAckDialogComponent,
    CmsTourButtonComponent,
    CmsDateInputComponent,
  ],
  templateUrl: './student-fee-detail.component.html',
  styleUrl: './student-fee-detail.component.scss',
})
export class StudentFeeDetailComponent implements OnInit {
  private readonly route             = inject(ActivatedRoute);
  private readonly finance           = inject(FinanceService);
  private readonly instrumentService = inject(PaymentInstrumentService);
  private readonly toast             = inject(ToastService);
  private readonly fb                = inject(FormBuilder);
  private readonly tourService       = inject(TourService);
  private readonly permissionService = inject(PermissionService);

  // ── Data signals ──────────────────────────────────────────────────────────────
  protected readonly loading            = signal(true);
  protected readonly initializing       = signal(false);
  protected readonly initError          = signal(false);
  protected readonly allocation         = signal<StudentFeeAllocation | null>(null);
  protected readonly receiptGroups      = signal<ReceiptGroup[]>([]);
  protected readonly creditApplications = signal<EnquiryCreditApplication[]>([]);
  protected readonly studentInstruments = signal<PaymentInstrumentSummary[]>([]);
  protected readonly penalties          = signal<PenaltyDetail[]>([]);
  protected readonly totalUnpaidPenalty = computed(() =>
    this.penalties()
      .filter(p => !p.isPaid && !p.isWaived)
      .reduce((sum, p) => sum + Number(p.totalPenalty ?? 0), 0)
  );
  protected readonly waiveTarget        = signal<PenaltyDetail | null>(null);
  protected waiveReason                 = '';
  protected readonly waiving            = signal(false);
  protected readonly canCollectFee      = computed(() => this.permissionService.has('FEE_COLLECT'));
  protected readonly canWaivePenalty    = computed(() => this.permissionService.has('FEE_PENALTY_WAIVE'));

  // ── Standalone Collect Penalty modal state ───────────────────────────────────
  protected readonly collectPenaltyTarget = signal<PenaltyDetail | null>(null);
  protected readonly collectingPenalty    = signal(false);
  protected readonly penaltyDenomValid    = signal(false);
  protected readonly penaltyPaymentModes  = PENALTY_PAYMENT_MODES;
  protected readonly penaltyForm: FormGroup = this.fb.group({
    paymentDate:          ['', Validators.required],
    paymentMode:          ['', Validators.required],
    transactionReference: ['', [transactionReferenceRequiredValidator('paymentMode')]],
    remarks:              [''],
  });

  protected readonly ackSlip            = signal<InstrumentAckSlipData | null>(null);
  protected readonly pendingClearanceAmount = computed(() => Number(this.allocation()?.pendingClearanceAmount ?? 0));

  // ── Payment form signals ──────────────────────────────────────────────────────
  protected readonly showConfirmModal  = signal(false);
  protected readonly historyOpen   = signal(false);
  protected readonly saving            = signal(false);
  protected readonly denominationValid = signal(false);
  protected readonly receipt           = signal<ReceiptDisplayData | null>(null);
  protected readonly advanceMode       = signal(false);

  protected readonly paymentModes = PAYMENT_MODES;
  protected readonly getPaymentModeLabel = getPaymentModeLabel;
  protected readonly formatAdmissionCategory = formatAdmissionCategory;

  protected readonly form: FormGroup = this.fb.group({
    amount:               [null, [Validators.required, Validators.min(1)]],
    paymentDate:          ['',   Validators.required],
    paymentMode:          ['',   Validators.required],
    transactionReference: ['',   [transactionReferenceRequiredValidator('paymentMode')]],
    instrumentBankName:   [''],
    instrumentBranch:     [''],
    instrumentDate:       [''],
    drawerName:           [''],
    remarks:              [''],
    allowExcess:          [false],
  });

  protected readonly canAllowExcess = computed(() => this.permissionService.has('FEE_COLLECT_EXCESS'));

  // ── Computed: installment rows (flat, for the grid table) ─────────────────────
  protected readonly pendingClearanceLabels = computed<Set<string>>(() => {
    const labels = new Set<string>();
    for (const g of this.receiptGroups()) {
      if (g.receiptType === 'PAYMENT' && g.instrumentStatus === 'PENDING_CLEARANCE') {
        for (const l of g.lines) {
          if (l.installmentLabel) labels.add(l.installmentLabel);
        }
      }
    }
    return labels;
  });

  protected readonly semesterRows = computed(() => {
    const sems = this.allocation()?.installmentFees ?? [];
    const nextIndex = sems.findIndex(s => s.pendingAmount > 0);
    const pendingLabels = this.pendingClearanceLabels();
    return sems.map((s, i) => ({
      label:             s.installmentLabel,
      fee:               s.amount,
      paid:              s.amountPaid,
      outstanding:       s.pendingAmount,
      dueDate:           s.dueDate,
      isPaid:            s.pendingAmount === 0,
      isNext:            i === nextIndex,
      hasPendingCheque:  pendingLabels.has(s.installmentLabel),
    }));
  });

  // ── Computed: totals ──────────────────────────────────────────────────────────
  protected readonly totalFee = computed(() =>
    this.semesterRows().reduce((s, r) => s + r.fee, 0)
  );
  protected readonly totalPaid = computed(() =>
    this.semesterRows().reduce((s, r) => s + r.paid, 0)
  );
  protected readonly totalOutstanding = computed(() =>
    this.semesterRows().reduce((s, r) => s + r.outstanding, 0)
  );
  protected readonly collectibleNowOutstanding = computed(() =>
    (this.allocation()?.installmentFees ?? [])
      .filter(s => s.collectibleNow)
      .reduce((sum, s) => sum + s.pendingAmount, 0)
  );
  protected readonly hasAdvanceScope = computed(() =>
    this.totalOutstanding() > 0 && this.totalOutstanding() > this.collectibleNowOutstanding()
  );
  protected readonly amountMax = computed<number | null>(() => {
    if (this.semesterRows().length === 0) return null;
    return this.advanceMode() ? this.totalOutstanding() : this.collectibleNowOutstanding();
  });
  protected readonly nextDueSemester = computed(() =>
    this.allocation()?.installmentFees.find(sf => sf.pendingAmount > 0) ?? null
  );

  protected readonly paymentGroups = computed<ReceiptGroup[]>(() =>
    this.receiptGroups().filter(g => g.receiptType === 'PAYMENT' || g.receiptType === 'ENQUIRY_PAYMENT')
      .sort((a, b) => new Date(b.paymentDate).getTime() - new Date(a.paymentDate).getTime())
  );

  protected readonly refundGroups = computed<ReceiptGroup[]>(() =>
    this.receiptGroups().filter(g => g.receiptType === 'REFUND')
      .sort((a, b) => new Date(b.paymentDate).getTime() - new Date(a.paymentDate).getTime())
  );

  protected readonly bounceGroups = computed<ReceiptGroup[]>(() =>
    this.receiptGroups().filter(g => g.receiptType === 'CHEQUE_BOUNCE')
      .sort((a, b) => new Date(b.paymentDate).getTime() - new Date(a.paymentDate).getTime())
  );

  protected readonly grossPaid = computed<number>(() =>
    this.paymentGroups().reduce((s, g) => s + g.totalAmount, 0)
  );

  protected readonly refundTotal = computed<number>(() =>
    this.refundGroups().reduce((s, g) => s + Math.abs(g.totalAmount), 0)
  );

  protected readonly bouncedTotal = computed<number>(() =>
    this.bounceGroups().reduce((s, g) => s + Math.abs(g.totalAmount), 0)
  );

  protected readonly lateFeeTotal = computed<number>(() =>
    this.receiptGroups()
      .filter(g => g.receiptType === 'LATE_FEE')
      .reduce((s, g) => s + Math.abs(g.totalAmount), 0)
  );

  protected readonly netRealizedTotal = computed<number>(() =>
    this.grossPaid() - this.refundTotal() - this.bouncedTotal()
  );

  protected readonly allReceiptGroupsSorted = computed<ReceiptGroup[]>(() =>
    [...this.receiptGroups()].sort((a, b) => {
      const dateDiff = new Date(b.paymentDate).getTime() - new Date(a.paymentDate).getTime();
      if (dateDiff !== 0) return dateDiff;
      // Show CHEQUE_BOUNCE / REFUND reversal rows directly above the original payment on the same date
      const rank = (t: ReceiptGroup['receiptType']) => (t === 'CHEQUE_BOUNCE' || t === 'REFUND') ? 0 : 1;
      return rank(a.receiptType) - rank(b.receiptType);
    })
  );

  protected readonly totalsTooltip = computed<string>(() => {
    if (!this.refundGroups().length && !this.bounceGroups().length && this.lateFeeTotal() <= 0) return '';
    const fmt = (n: number) => '₹' + n.toLocaleString('en-IN');
    const parts = [`Principal Paid: +${fmt(this.grossPaid())}`];
    if (this.bounceGroups().length) parts.push(`Bounced: −${fmt(this.bouncedTotal())}`);
    if (this.refundGroups().length) parts.push(`Refund: −${fmt(this.refundTotal())}`);
    if (this.lateFeeTotal() > 0) parts.push(`Late Fees Collected: ${fmt(this.lateFeeTotal())} (separate)`);
    return parts.join('  ·  ');
  });

  protected absAmount(g: ReceiptGroup): number {
    return Math.abs(g.totalAmount);
  }

  protected stageLabelFor(g: ReceiptGroup): string {
    return g.receiptType === 'ENQUIRY_PAYMENT' ? 'Pre-Admission' : 'Post-Admission';
  }

  protected installmentSummaryFor(g: ReceiptGroup): string {
    if (g.receiptType === 'ENQUIRY_PAYMENT') return 'Pre-Admission Payment';
    const labels = g.lines.map(l => l.installmentLabel).filter(Boolean);
    return labels.length > 0 ? labels.join(', ') : '—';
  }

  // Where the "Back" link returns to — set from the entry point (Collect Payment vs Fee
  // Explorer) so cancelling or finishing a payment doesn't strand the user on the wrong screen.
  protected readonly backRoute       = signal('/student-fees');
  protected readonly backQueryParams = signal<Record<string, string>>({});

  private studentId!: number;

  constructor() {
    effect(() => {
      this.semesterRows();
      this.updateAmountValidators();
    });

    this.form.get('paymentMode')?.valueChanges.subscribe(() => {
      this.form.get('transactionReference')?.updateValueAndValidity();
      if (!this.isExcessEligibleMode() && this.form.get('allowExcess')?.value) {
        this.form.get('allowExcess')?.setValue(false, { emitEvent: false });
      }
      this.updateAmountValidators();
    });

    this.form.get('allowExcess')?.valueChanges.subscribe(() => {
      this.updateAmountValidators();
    });

    this.penaltyForm.get('paymentMode')?.valueChanges.subscribe(() => {
      this.penaltyForm.get('transactionReference')?.updateValueAndValidity();
      this.penaltyDenomValid.set(false);
    });
  }

  ngOnInit(): void {
    this.studentId = Number(this.route.snapshot.paramMap.get('studentId'));
    this.tourService.register('student-fee-detail', STUDENT_FEE_DETAIL_TOUR);
    this.tourService.registerFlowMap('student-fee-detail', STUDENT_FEE_DETAIL_FLOW_MAP);
    this.resolveBackTarget();
    this.loadAll();
  }

  private resolveBackTarget(): void {
    const qp = this.route.snapshot.queryParamMap;
    if (qp.get('returnTo') === 'student-detail') {
      // Back to Student Explorer > View on the Finance tab, restoring the list's own filters.
      this.backRoute.set(`/students/${this.studentId}`);
      const restored: Record<string, string> = { tab: 'finance' };
      for (const key of qp.keys) {
        const value = qp.get(key);
        if (key !== 'returnTo' && value) restored[key] = value;
      }
      this.backQueryParams.set(restored);
      return;
    }
    if (qp.get('returnTo') !== 'fee-collection') return;

    this.backRoute.set('/fee-collection');
    const restored: Record<string, string> = {};
    for (const key of ['search', 'type', 'status']) {
      const value = qp.get(key);
      if (value) restored[key] = value;
    }
    this.backQueryParams.set(restored);
  }

  /** Local calendar date YYYY-MM-DD (avoids UTC shift between 00:00 and 05:30 IST). */
  private localTodayIso(): string {
    const d = new Date();
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  }

  protected isOverdue(dueDate: string | null): boolean {
    if (!dueDate) return false;
    return dueDate.slice(0, 10) < this.localTodayIso();
  }

  // ── Payment form ──────────────────────────────────────────────────────────────
  protected toggleAdvanceMode(): void {
    const next = !this.advanceMode();
    this.advanceMode.set(next);
    if (!next) this.form.get('allowExcess')?.setValue(false, { emitEvent: false });
    this.updateAmountValidators();
    const prefillAmt = next ? this.totalOutstanding() : this.collectibleNowOutstanding();
    if (prefillAmt > 0) this.form.patchValue({ amount: prefillAmt });
  }

  /** FEE_COLLECT_EXCESS is restricted to bank-rail modes (bank loan disbursements, DD/NEFT/RTGS/IMPS). */
  protected isExcessEligibleMode(): boolean {
    const mode = this.form.get('paymentMode')?.value;
    return mode === 'DEMAND_DRAFT' || mode === 'BANK_TRANSFER';
  }

  protected showExcessOption(): boolean {
    return this.advanceMode() && this.canAllowExcess() && this.isExcessEligibleMode();
  }

  /** Rupees above total outstanding that will become a non-cancellable auto-refund. */
  protected excessPreviewAmount(): number {
    if (!this.form.get('allowExcess')?.value) return 0;
    const max = this.amountMax();
    const raw = this.form.get('amount')?.value;
    if (max === null || raw === null || raw === '') return 0;
    const n = Number(raw);
    return !Number.isNaN(n) && n > max ? n - max : 0;
  }

  protected cancelForm(): void {
    this.form.reset();
    this.advanceMode.set(false);
    this.denominationValid.set(false);
    this.prefillForm();
  }

  protected isCashMode(): boolean {
    return this.form.get('paymentMode')?.value === 'CASH';
  }

  protected isInstrumentMode(): boolean {
    const mode = this.form.get('paymentMode')?.value;
    return mode === 'CHEQUE' || mode === 'DEMAND_DRAFT';
  }

  protected isTransactionRefRequired(): boolean {
    const mode = this.form.get('paymentMode')?.value;
    return ['UPI', 'BANK_TRANSFER', 'CHEQUE', 'DEMAND_DRAFT'].includes(mode);
  }

  protected getAmountMaxError(): string | null {
    const maxError = this.form.get('amount')?.errors?.['amountExceedsOutstanding'];
    if (!maxError) return null;
    return `Amount cannot exceed total outstanding of ₹${Number(maxError.max).toLocaleString('en-IN')}`;
  }

  protected onSubmit(): void {
    if (this.isInstrumentMode()) {
      const v = this.form.value;
      if (!v.instrumentBankName?.trim() || !v.instrumentDate || !v.drawerName?.trim()) {
        this.toast.error('Please enter Issuing Bank Name, Instrument Date, and Drawer Name for Cheque / DD payments.');
        return;
      }
      if (v.paymentMode === 'CHEQUE' && !/^\d{6}$/.test((v.transactionReference ?? '').trim())) {
        this.toast.error('Cheque number must be a valid 6-digit number.');
        return;
      }
    }
    if (this.form.invalid) { scrollToFirstInvalid(this.form); return; }
    if (this.isCashMode() && !this.denominationValid()) return;
    this.showConfirmModal.set(true);
  }

  protected confirmAndCollect(): void {
    const v = this.form.value;
    const req: CollectPaymentRequest = {
      amount:               v.amount,
      paymentDate:          v.paymentDate,
      paymentMode:          v.paymentMode,
      transactionReference: v.transactionReference?.trim() || undefined,
      remarks:              v.remarks?.trim() || undefined,
      allowExcess:          this.showExcessOption() && !!v.allowExcess || undefined,
      instrumentBankName:   this.isInstrumentMode() ? v.instrumentBankName?.trim() || undefined : undefined,
      instrumentBranch:     this.isInstrumentMode() ? v.instrumentBranch?.trim() || undefined : undefined,
      instrumentDate:       this.isInstrumentMode() ? v.instrumentDate || undefined : undefined,
      drawerName:           this.isInstrumentMode() ? v.drawerName?.trim() || undefined : undefined,
    };

    this.saving.set(true);
    this.showConfirmModal.set(false);

    const collect$ = this.advanceMode()
      ? this.finance.collectAdvancePayment(this.studentId, req)
      : this.finance.collectPayment(this.studentId, req);

    collect$.subscribe({
      next: (res) => {
        this.saving.set(false);
        const alloc = this.allocation();
        if (res.submissionType === 'INSTRUMENT_ACK' || (!res.receiptNumber && res.acknowledgmentNumber)) {
          this.ackSlip.set({
            acknowledgmentNumber: res.acknowledgmentNumber ?? '',
            studentName:          res.studentName,
            rollNumber:           res.rollNumber,
            programName:          alloc?.programName ?? null,
            instrumentType:       String(res.paymentMode),
            instrumentNumber:     res.transactionReference,
            bankName:             req.instrumentBankName ?? '',
            branchName:           req.instrumentBranch ?? null,
            instrumentDate:       req.instrumentDate ?? String(res.paymentDate),
            drawerName:           req.drawerName ?? res.studentName,
            amount:               Number(res.amountPaid),
            submittedDate:        String(res.paymentDate),
            collectedBy:          res.collectedBy,
            remarks:              res.remarks,
          });
          this.toast.success(`Instrument recorded (${res.acknowledgmentNumber}). Fee will be marked Paid upon bank clearance.`);
          return;
        }
        this.receipt.set({
          receiptNumber:        res.receiptNumber,
          payerType:            'STUDENT',
          payerName:            res.studentName,
          payerIdentifier:      res.rollNumber,
          programName:          alloc?.programName ?? null,
          amountPaid:           Number(res.amountPaid),
          paymentDate:          String(res.paymentDate),
          paymentMode:          String(res.paymentMode),
          transactionReference: res.transactionReference,
          remarks:              res.remarks,
          feeCategory:          res.feeCategory,
          installmentsCovered:  res.installmentBreakdown.map(i => i.installmentLabel).join(', '),
          installmentBreakdown: res.installmentBreakdown.map(i => ({
            label:  i.installmentLabel,
            amount: Number(i.amountApplied),
          })),
          collectedBy:          res.collectedBy,
          createdAt:            res.createdAt,
          instrumentStatus:     res.instrumentStatus ?? null,
          instrumentBankName:   req.instrumentBankName ?? null,
        });
      },
      error: (err: unknown) => {
        const httpError = err as HttpErrorResponse;
        this.toast.error((httpError?.error?.message as string) || 'Failed to collect payment');
        this.saving.set(false);
      },
    });
  }

  protected doneWithReceipt(): void {
    this.receipt.set(null);
    this.form.reset();
    this.advanceMode.set(false);
    this.denominationValid.set(false);
    this.loadAll();
  }

  protected doneWithAckSlip(): void {
    this.ackSlip.set(null);
    this.form.reset();
    this.advanceMode.set(false);
    this.denominationValid.set(false);
    this.loadAll();
  }

  protected printAckSlipForInstrument(inst: PaymentInstrumentSummary): void {
    void printInstrumentAckSlip({
      acknowledgmentNumber: inst.acknowledgmentNumber,
      studentName:          inst.studentName,
      rollNumber:           inst.rollNumber,
      programName:          inst.programName,
      instrumentType:       inst.instrumentType,
      instrumentNumber:     inst.instrumentNumber,
      bankName:             inst.bankName,
      branchName:           inst.branchName,
      instrumentDate:       inst.instrumentDate,
      drawerName:           inst.drawerName,
      amount:               inst.amount,
      submittedDate:        inst.submittedDate,
      collectedBy:          inst.collectedByName,
      remarks:              inst.remarks,
    });
  }

  protected printBounceMemoForInstrument(inst: PaymentInstrumentSummary): void {
    void printChequeBounceMemo({
      bounceNumber:          `BOUNCED-${inst.acknowledgmentNumber}`,
      originalReceiptNumber: inst.acknowledgmentNumber,
      payerName:             inst.studentName,
      payerIdentifier:       inst.rollNumber,
      admissionNumber:       inst.admissionNumber,
      programName:           inst.programName,
      bouncedAmount:         inst.amount,
      bounceDate:            inst.bouncedAt ? inst.bouncedAt.slice(0, 10) : inst.submittedDate,
      paymentMode:           inst.instrumentType,
      chequeNumber:          inst.instrumentNumber,
      instrumentBankName:    inst.bankName,
      bounceReason:          inst.bounceRemarks || inst.bounceReasonCode || 'Dishonoured by bank',
      bankReturnMemoRef:     inst.bankReturnMemoRef,
    });
  }

  protected formatInstrumentStatus(status: string): string {
    switch (status) {
      case 'RECEIVED': return 'Received (Cashier Drawer)';
      case 'PENDING_PEER_HANDOVER': return 'Handover Pending';
      case 'IN_SETTLEMENT': return 'In EOD Batch';
      case 'IN_TRANSIT': return 'In Transit to Accounts';
      case 'ACKNOWLEDGED': return 'With Accounts';
      case 'BANK_DEPOSITED': return 'Deposited at Bank';
      case 'CLEARED': return 'Cleared';
      case 'BOUNCED': return 'Bounced';
      case 'CANCELLED_RETURNED': return 'Cancelled / Returned';
      default: return status;
    }
  }

  protected retryInit(): void {
    this.initError.set(false);
    this.autoInitializeAllocation();
  }

  // ── Receipt actions ───────────────────────────────────────────────────────────
  protected viewReceipt(group: ReceiptGroup): void {
    if (group.receiptType === 'CHEQUE_BOUNCE') {
      void printChequeBounceMemo(this.toBounceMemoData(group));
      return;
    }
    void printFeeReceipt(this.toReceiptPrintData(group));
  }

  protected downloadReceipt(group: ReceiptGroup): void {
    if (group.receiptType === 'CHEQUE_BOUNCE') {
      void downloadChequeBounceMemo(this.toBounceMemoData(group));
      return;
    }
    void downloadFeeReceipt(this.toReceiptPrintData(group));
  }

  // ── Data loading ──────────────────────────────────────────────────────────────
  private prefillForm(): void {
    const collectible = this.allocation()?.installmentFees.find(s => s.collectibleNow && s.pendingAmount > 0);
    const prefill = collectible ? collectible.pendingAmount : this.collectibleNowOutstanding();
    this.form.patchValue({
      paymentDate: this.localTodayIso(),
      amount: prefill > 0 ? prefill : null,
    });
  }

  private loadAll(): void {
    this.loading.set(true);
    this.initError.set(false);

    this.finance.getFeeAllocationStatus(this.studentId).subscribe({
      next: (data) => {
        this.allocation.set(data);
        this.loading.set(false);
        this.prefillForm();
      },
      error: (err) => {
        this.loading.set(false);
        if (err.status === 404) {
          this.autoInitializeAllocation();
        } else {
          this.toast.error('Failed to load fee details');
        }
      },
    });

    this.finance.getReceipts(this.studentId).subscribe({
      next: (data) => this.receiptGroups.set(this.groupReceipts(data)),
    });

    this.finance.getCreditApplications(this.studentId).subscribe({
      next: (data) => this.creditApplications.set(data),
    });

    this.instrumentService.getStudentInstruments(this.studentId).subscribe({
      next: (data) => this.studentInstruments.set(data),
      error: () => this.studentInstruments.set([]),
    });

    this.finance.getPenalties(this.studentId).subscribe({
      next: (res) => this.penalties.set(res.penalties ?? []),
      error: () => this.penalties.set([]),
    });
  }

  protected openCollectPenaltyModal(p: PenaltyDetail): void {
    this.collectPenaltyTarget.set(p);
    this.penaltyDenomValid.set(false);
    this.penaltyForm.reset({
      paymentDate: this.localTodayIso(),
      paymentMode: '',
      transactionReference: '',
      remarks: '',
    });
  }

  protected isPenaltyCashMode(): boolean {
    return this.penaltyForm.get('paymentMode')?.value === 'CASH';
  }

  protected isPenaltyRefRequired(): boolean {
    const mode = this.penaltyForm.get('paymentMode')?.value;
    return mode === 'UPI' || mode === 'BANK_TRANSFER';
  }

  protected submitCollectPenalty(): void {
    const target = this.collectPenaltyTarget();
    if (!target) return;
    if (this.penaltyForm.invalid) {
      this.penaltyForm.markAllAsTouched();
      return;
    }
    if (this.isPenaltyCashMode() && !this.penaltyDenomValid()) return;

    const v = this.penaltyForm.value;
    const req: CollectPenaltyRequest = {
      paymentDate:          v.paymentDate,
      paymentMode:          v.paymentMode,
      transactionReference: v.transactionReference?.trim() || undefined,
      remarks:              v.remarks?.trim() || undefined,
    };

    this.collectingPenalty.set(true);
    this.finance.collectPenalty(target.id, req).subscribe({
      next: (res) => {
        this.collectingPenalty.set(false);
        this.collectPenaltyTarget.set(null);
        this.penalties.set(res.updatedPenalties?.penalties ?? []);
        const alloc = this.allocation();
        this.receipt.set({
          receiptNumber:        res.receiptNumber,
          payerType:            'STUDENT',
          payerName:            res.studentName,
          payerIdentifier:      res.rollNumber,
          programName:          alloc?.programName ?? null,
          amountPaid:           Number(res.amountPaid),
          paymentDate:          String(res.paymentDate),
          paymentMode:          String(res.paymentMode),
          transactionReference: res.transactionReference,
          remarks:              res.remarks,
          feeCategory:          'LATE_FEE',
          installmentsCovered:  `Late Fee Penalty — ${res.installmentLabel}`,
          installmentBreakdown: [{ label: `Late Fee Penalty — ${res.installmentLabel}`, amount: Number(res.amountPaid) }],
          collectedBy:          res.collectedBy,
          createdAt:            res.createdAt,
        });
        this.toast.success(`Collected late-fee penalty (${res.receiptNumber}).`);
      },
      error: (err: unknown) => {
        this.collectingPenalty.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to collect late-fee penalty.');
      },
    });
  }

  protected printPenaltyReceiptByNumber(receiptNumber: string | null | undefined): void {
    if (!receiptNumber) return;
    const group = this.receiptGroups().find(g => g.receiptNumber === receiptNumber);
    if (group) {
      this.viewReceipt(group);
    } else {
      this.historyOpen.set(true);
    }
  }

  protected openWaivePenaltyModal(p: PenaltyDetail): void {
    this.waiveTarget.set(p);
    this.waiveReason = '';
  }

  protected submitWaivePenalty(): void {
    const target = this.waiveTarget();
    if (!target || this.waiveReason.trim().length < 5) {
      this.toast.error('Please enter a waiver reason (minimum 5 characters).');
      return;
    }
    this.waiving.set(true);
    this.finance.waivePenalty(target.id, this.waiveReason.trim()).subscribe({
      next: (res) => {
        this.waiving.set(false);
        this.waiveTarget.set(null);
        this.penalties.set(res.penalties ?? []);
        this.toast.success(`Waived late-fee penalty for ${target.installmentLabel}.`);
        this.loadAll();
      },
      error: (err: unknown) => {
        this.waiving.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to waive penalty.');
      },
    });
  }

  private autoInitializeAllocation(): void {
    this.initializing.set(true);

    this.finance.getEnquiryYearFees(this.studentId).subscribe({
      next: (fees) => {
        if (!fees.length) {
          this.initializing.set(false);
          this.initError.set(true);
          return;
        }
        const yearFees = fees.map(f => ({ yearNumber: f.yearNumber, amount: f.amount }));
        const totalFee = yearFees.reduce((s, f) => s + f.amount, 0);

        this.finance.createStudentFeeAllocation({ studentId: this.studentId, totalFee, yearFees }).subscribe({
          next: (data) => {
            this.allocation.set(data);
            this.initializing.set(false);
            this.prefillForm();
            this.toast.success('Term-wise installments created from finalized fee');
          },
          error: () => {
            this.initializing.set(false);
            this.initError.set(true);
          },
        });
      },
      error: () => {
        this.initializing.set(false);
        this.initError.set(true);
      },
    });
  }

  private toReceiptPrintData(group: ReceiptGroup) {
    const alloc = this.allocation();
    return {
      receiptNumber:        group.receiptNumber,
      payerName:            alloc?.studentName ?? group.lines[0]?.studentName ?? '',
      payerIdentifier:      alloc?.rollNumber  ?? group.lines[0]?.rollNumber  ?? '',
      admissionNumber:      alloc?.admissionNumber ?? '',
      programName:          alloc?.programName ?? '',
      amountPaid:           Math.abs(group.totalAmount),
      paymentDate:          group.paymentDate,
      paymentMode:          group.paymentMode ?? '',
      transactionReference: group.transactionReference || null,
      feeCategory:          group.lines[0]?.feeCategory ?? null,
      installmentBreakdown: group.lines.map(l => ({
        installmentLabel: l.installmentLabel ?? '',
        amountApplied:    Math.abs(l.amountPaid),
      })),
      signedByName:         group.lines[0]?.collectedBy ?? null,
      signedByRole:         null,
      createdAt:            group.lines[0]?.createdAt ?? null,
      instrumentStatus:     group.instrumentStatus ?? null,
      instrumentBankName:   group.instrumentBankName ?? null,
      bounceReason:         group.bounceReason ?? null,
      bankReturnMemoRef:    group.bankReturnMemoRef ?? null,
    };
  }

  private toBounceMemoData(group: ReceiptGroup) {
    const alloc = this.allocation();
    return {
      bounceNumber:          group.receiptNumber,
      originalReceiptNumber: group.originalReceiptNumber ?? group.receiptNumber.replace(/^BOUNCED-/, ''),
      payerName:             alloc?.studentName ?? group.lines[0]?.studentName ?? '',
      payerIdentifier:       alloc?.rollNumber  ?? group.lines[0]?.rollNumber  ?? '',
      admissionNumber:       alloc?.admissionNumber ?? '',
      programName:           alloc?.programName ?? '',
      bouncedAmount:         Math.abs(group.totalAmount),
      bounceDate:            group.paymentDate,
      paymentMode:           group.paymentMode ?? 'CHEQUE',
      chequeNumber:          group.transactionReference || null,
      instrumentBankName:    group.instrumentBankName ?? null,
      bankReturnMemoRef:     group.bankReturnMemoRef ?? null,
      bounceReason:          group.bounceReason ?? group.lines[0]?.remarks ?? null,
      installmentsCovered:   this.installmentSummaryFor(group),
      signedByName:          group.lines[0]?.collectedBy ?? null,
      signedByRole:          null,
      createdAt:             group.bouncedAt ?? group.lines[0]?.createdAt ?? null,
    };
  }

  private groupReceipts(receipts: Receipt[]): ReceiptGroup[] {
    const map = new Map<string, ReceiptGroup>();
    for (const r of receipts) {
      const existing = map.get(r.receiptNumber);
      if (existing) {
        existing.lines.push(r);
        existing.totalAmount += r.amountPaid;
      } else {
        map.set(r.receiptNumber, {
          receiptNumber:         r.receiptNumber,
          paymentDate:           r.paymentDate,
          paymentMode:           r.paymentMode,
          transactionReference:  r.transactionReference,
          totalAmount:           r.amountPaid,
          receiptType:           r.receiptType,
          originalReceiptNumber: r.originalReceiptNumber,
          instrumentStatus:      r.instrumentStatus ?? null,
          instrumentBankName:    r.instrumentBankName ?? null,
          bouncedAt:             r.bouncedAt ?? null,
          bounceReason:          r.bounceReason ?? null,
          bankReturnMemoRef:     r.bankReturnMemoRef ?? null,
          lines: [r],
        });
      }
    }
    return Array.from(map.values());
  }

  private updateAmountValidators(): void {
    const amountControl = this.form.get('amount');
    if (!amountControl) return;

    const validators = [Validators.required, Validators.min(1)];
    const max = this.amountMax();
    const excessAllowed = this.showExcessOption() && !!this.form.get('allowExcess')?.value;
    if (max !== null && !excessAllowed) validators.push(this.maxOutstandingValidator(max));

    amountControl.setValidators(validators);
    amountControl.updateValueAndValidity({ emitEvent: false });
  }

  private maxOutstandingValidator(max: number): ValidatorFn {
    return (control: AbstractControl): ValidationErrors | null => {
      const raw = control.value;
      if (raw === null || raw === '' || raw === undefined) return null;
      const n = Number(raw);
      if (Number.isNaN(n) || n <= max) return null;
      return { amountExceedsOutstanding: { max, actual: n } };
    };
  }
}
