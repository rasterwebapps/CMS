import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { InrPipe } from '../../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../../shared/pipes/app-date.pipe';
import { CmsDateInputComponent } from '../../../../shared/date-input/date-input.component';
import { ToastService } from '../../../../core/toast/toast.service';
import { PermissionService } from '../../../../core/permissions/permission.service';
import {
  printChequeBounceMemo,
  printFeeReceipt,
  printInstrumentAckSlip,
} from '../../../../shared/utils/print-receipt.utils';
import { FinanceService } from '../../finance.service';
import { PaymentInstrumentService } from '../payment-instrument.service';
import {
  InstrumentKpiSummary,
  PaymentInstrumentSummary,
} from '../payment-instrument.model';

const BOUNCE_REASONS = [
  { code: 'INSUFFICIENT_FUNDS', label: 'Insufficient Funds' },
  { code: 'SIGNATURE_MISMATCH', label: 'Signature Mismatch' },
  { code: 'PAYMENT_STOPPED_BY_DRAWER', label: 'Payment Stopped by Drawer' },
  { code: 'ACCOUNT_CLOSED', label: 'Account Closed' },
  { code: 'POST_DATED_OR_STALE', label: 'Post-Dated / Stale Cheque' },
  { code: 'OTHER', label: 'Other Bank Return Reason' },
];

const STATUS_CHIPS = [
  { value: 'ACTIVE', label: 'All Active' },
  { value: 'RECEIVED', label: 'In Drawer' },
  { value: 'IN_TRANSIT', label: 'In Transit' },
  { value: 'ACKNOWLEDGED', label: 'Ready to Deposit' },
  { value: 'BANK_DEPOSITED', label: 'At Bank' },
  { value: 'CLEARED', label: 'Cleared' },
  { value: 'BOUNCED', label: 'Bounced' },
  { value: 'CANCELLED_RETURNED', label: 'Returned' },
  { value: 'ALL', label: 'All History' },
];

@Component({
  selector: 'app-instrument-register',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, MatCheckboxModule, InrPipe, AppDatePipe, CmsDateInputComponent],
  templateUrl: './instrument-register.component.html',
  styleUrl: './instrument-register.component.scss',
})
export class InstrumentRegisterComponent implements OnInit {
  private readonly instrumentService = inject(PaymentInstrumentService);
  private readonly financeService = inject(FinanceService);
  private readonly toast = inject(ToastService);
  private readonly permissions = inject(PermissionService);

  protected readonly statusChips = STATUS_CHIPS;
  protected readonly bounceReasons = BOUNCE_REASONS;

  protected readonly loading = signal(false);
  protected readonly saving = signal(false);
  protected readonly kpis = signal<InstrumentKpiSummary | null>(null);
  protected readonly items = signal<PaymentInstrumentSummary[]>([]);
  protected readonly totalElements = signal(0);
  protected readonly page = signal(0);
  protected readonly pageSize = 20;

  protected readonly selectedStatus = signal('ACTIVE');
  protected readonly selectedType = signal('ALL');
  protected readonly searchQuery = signal('');
  protected readonly mineOnly = signal(false);

  // Bulk selection for ACKNOWLEDGED instruments ready for bank deposit
  protected readonly selectedIds = signal<Set<number>>(new Set());

  protected readonly canBankDeposit = computed(() =>
    this.permissions.has('CASH_SETTLEMENT_BANK_DEPOSIT')
  );
  protected readonly canCancelAny = computed(() =>
    this.permissions.hasAny('FEE_COLLECT', 'CASH_SETTLEMENT_CREATE', 'CASH_SETTLEMENT_BANK_DEPOSIT', 'CASH_SETTLEMENT_OVERRIDE')
  );

  protected readonly depositableItems = computed(() =>
    this.items().filter(i => i.status === 'ACKNOWLEDGED' && !i.bankDepositId)
  );
  protected readonly allDepositableSelected = computed(() => {
    const dep = this.depositableItems();
    const sel = this.selectedIds();
    return dep.length > 0 && dep.every(i => sel.has(i.id));
  });
  protected readonly someDepositableSelected = computed(() => {
    const dep = this.depositableItems();
    const sel = this.selectedIds();
    const count = dep.filter(i => sel.has(i.id)).length;
    return count > 0 && count < dep.length;
  });
  protected readonly selectedTotalAmount = computed(() => {
    const sel = this.selectedIds();
    return this.items()
      .filter(i => sel.has(i.id))
      .reduce((sum, i) => sum + Number(i.amount), 0);
  });

  // Modals
  protected readonly depositModalOpen = signal(false);
  protected depositBankName = '';
  protected depositAccountNumber = '';
  protected depositDate = this.todayIso();
  protected depositMode = 'CHEQUE_DROP_BOX';
  protected depositChallanNumber = '';
  protected depositUtr = '';
  protected depositRemarks = '';

  protected readonly clearTarget = signal<PaymentInstrumentSummary | null>(null);
  protected clearValueDate = this.todayIso();
  protected clearRemarks = '';

  protected readonly bounceTarget = signal<PaymentInstrumentSummary | null>(null);
  protected bounceReasonCode = 'INSUFFICIENT_FUNDS';
  protected bounceReturnMemoRef = '';
  protected bounceRemarks = '';

  protected readonly cancelTarget = signal<PaymentInstrumentSummary | null>(null);
  protected cancelReason = '';

  ngOnInit(): void {
    this.reload();
  }

  protected reload(): void {
    this.loadKpis();
    this.loadList();
  }

  protected loadKpis(): void {
    this.instrumentService.getKpis().subscribe({
      next: (data) => this.kpis.set(data),
    });
  }

  protected loadList(): void {
    this.loading.set(true);
    this.instrumentService.listInstruments({
      search: this.searchQuery(),
      status: this.selectedStatus(),
      instrumentType: this.selectedType(),
      mineOnly: this.mineOnly(),
      page: this.page(),
      size: this.pageSize,
    }).subscribe({
      next: (res) => {
        this.items.set(res.content);
        this.totalElements.set(res.totalElements);
        this.selectedIds.set(new Set());
        this.loading.set(false);
      },
      error: () => {
        this.toast.error('Failed to load cheques and demand drafts.');
        this.loading.set(false);
      },
    });
  }

  protected selectStatusChip(status: string): void {
    this.selectedStatus.set(status);
    this.page.set(0);
    this.loadList();
  }

  protected onFilterChange(): void {
    this.page.set(0);
    this.loadList();
  }

  protected toggleSelectAll(checked: boolean): void {
    if (checked) {
      this.selectedIds.set(new Set(this.depositableItems().map(i => i.id)));
    } else {
      this.selectedIds.set(new Set());
    }
  }

  protected toggleRow(id: number, checked: boolean): void {
    const next = new Set(this.selectedIds());
    if (checked) next.add(id);
    else next.delete(id);
    this.selectedIds.set(next);
  }

  protected isSelected(id: number): boolean {
    return this.selectedIds().has(id);
  }

  // ── Deposit Modal ───────────────────────────────────────────────────────────
  protected openDepositModal(): void {
    if (this.selectedIds().size === 0) return;
    this.depositDate = this.todayIso();
    this.depositModalOpen.set(true);
  }

  protected submitDeposit(): void {
    if (!this.depositBankName.trim() || !this.depositAccountNumber.trim() || !this.depositChallanNumber.trim()) {
      this.toast.error('Please enter Bank Name, Account Number, and Challan Number.');
      return;
    }
    this.saving.set(true);
    this.instrumentService.recordDeposit({
      instrumentIds: Array.from(this.selectedIds()),
      bankName: this.depositBankName.trim(),
      bankAccountNumber: this.depositAccountNumber.trim(),
      depositDate: this.depositDate,
      depositMode: this.depositMode,
      challanNumber: this.depositChallanNumber.trim(),
      utrReference: this.depositUtr.trim() || undefined,
      remarks: this.depositRemarks.trim() || undefined,
    }).subscribe({
      next: (dep) => {
        this.saving.set(false);
        this.depositModalOpen.set(false);
        this.toast.success(`Recorded bank deposit ${dep.depositNumber} for ${this.selectedIds().size} instrument(s).`);
        this.reload();
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.toast.error((err?.error?.message as string) || 'Failed to record instrument bank deposit.');
      },
    });
  }

  // ── Mark Cleared Modal ──────────────────────────────────────────────────────
  protected openClearModal(item: PaymentInstrumentSummary): void {
    this.clearTarget.set(item);
    this.clearValueDate = this.todayIso();
    this.clearRemarks = '';
  }

  protected submitClear(): void {
    const target = this.clearTarget();
    if (!target || !this.clearValueDate) return;
    this.saving.set(true);
    this.instrumentService.clearInstrument(target.id, {
      bankValueDate: this.clearValueDate,
      remarks: this.clearRemarks.trim() || undefined,
    }).subscribe({
      next: (res) => {
        this.saving.set(false);
        this.clearTarget.set(null);
        this.toast.success(
          `Cleared ${target.acknowledgmentNumber}! Official Receipt ${res.instrument.receiptNumber} generated & student fee marked Paid.`
        );
        this.reload();
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.toast.error((err?.error?.message as string) || 'Failed to mark instrument cleared.');
      },
    });
  }

  // ── Mark Bounced Modal ──────────────────────────────────────────────────────
  protected openBounceModal(item: PaymentInstrumentSummary): void {
    this.bounceTarget.set(item);
    this.bounceReasonCode = 'INSUFFICIENT_FUNDS';
    this.bounceReturnMemoRef = '';
    this.bounceRemarks = '';
  }

  protected submitBounce(): void {
    const target = this.bounceTarget();
    if (!target) return;
    if (!this.bounceReturnMemoRef.trim() || this.bounceRemarks.trim().length < 5) {
      this.toast.error('Please enter Bank Return Memo # and Bounce Remarks (min 5 characters).');
      return;
    }
    this.saving.set(true);
    this.instrumentService.bounceInstrument(target.id, {
      bounceReasonCode: this.bounceReasonCode,
      bankReturnMemoRef: this.bounceReturnMemoRef.trim(),
      bounceRemarks: this.bounceRemarks.trim(),
    }).subscribe({
      next: () => {
        this.saving.set(false);
        this.bounceTarget.set(null);
        this.toast.success(`Marked ${target.acknowledgmentNumber} as Bounced. Student balance remains untouched.`);
        this.reload();
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.toast.error((err?.error?.message as string) || 'Failed to mark instrument bounced.');
      },
    });
  }

  // ── Cancel / Return Modal ───────────────────────────────────────────────────
  protected openCancelModal(item: PaymentInstrumentSummary): void {
    this.cancelTarget.set(item);
    this.cancelReason = '';
  }

  protected submitCancel(): void {
    const target = this.cancelTarget();
    if (!target || this.cancelReason.trim().length < 5) {
      this.toast.error('Please enter a cancellation/return reason (min 5 characters).');
      return;
    }
    this.saving.set(true);
    this.instrumentService.cancelInstrument(target.id, { reason: this.cancelReason.trim() }).subscribe({
      next: () => {
        this.saving.set(false);
        this.cancelTarget.set(null);
        this.toast.success(`Cancelled & returned ${target.acknowledgmentNumber}.`);
        this.reload();
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.toast.error((err?.error?.message as string) || 'Failed to cancel/return instrument.');
      },
    });
  }

  // ── Print helpers ───────────────────────────────────────────────────────────
  protected printAck(item: PaymentInstrumentSummary): void {
    void printInstrumentAckSlip({
      acknowledgmentNumber: item.acknowledgmentNumber,
      studentName: item.studentName,
      rollNumber: item.rollNumber,
      programName: item.programName,
      instrumentType: item.instrumentType,
      instrumentNumber: item.instrumentNumber,
      bankName: item.bankName,
      branchName: item.branchName,
      instrumentDate: item.instrumentDate,
      drawerName: item.drawerName,
      amount: item.amount,
      submittedDate: item.submittedDate,
      collectedBy: item.collectedByName,
      remarks: item.remarks,
    });
  }

  protected printClearedReceipt(item: PaymentInstrumentSummary): void {
    if (!item.receiptNumber) return;
    this.financeService.getReceiptByNumber(item.receiptNumber).subscribe({
      next: (r) => {
        void printFeeReceipt({
          receiptNumber: r.receiptNumber,
          payerName: r.payerName,
          payerIdentifier: r.payerIdentifier,
          admissionNumber: r.admissionNumber,
          programName: r.programName,
          amountPaid: r.amountPaid,
          paymentDate: r.paymentDate,
          paymentMode: r.paymentMode ?? item.instrumentType,
          transactionReference: r.transactionReference,
          feeCategory: r.feeCategory,
          installmentBreakdown: r.installmentsCovered
            ? [{ installmentLabel: r.installmentsCovered, amountApplied: r.amountPaid }]
            : [],
          signedByName: r.collectedBy,
          signedByRole: null,
          createdAt: r.createdAt,
          instrumentStatus: r.instrumentStatus ?? 'CLEARED',
          instrumentBankName: r.instrumentBankName ?? item.bankName,
          acknowledgmentNumber: r.acknowledgmentNumber ?? item.acknowledgmentNumber,
          submittedDate: r.submittedDate ?? item.submittedDate,
        });
      },
      error: () => this.toast.error(`Failed to load receipt ${item.receiptNumber}.`),
    });
  }

  protected printBounceMemo(item: PaymentInstrumentSummary): void {
    void printChequeBounceMemo({
      bounceNumber: `BOUNCED-${item.acknowledgmentNumber}`,
      originalReceiptNumber: item.acknowledgmentNumber,
      payerName: item.studentName,
      payerIdentifier: item.rollNumber,
      admissionNumber: item.admissionNumber,
      programName: item.programName,
      bouncedAmount: item.amount,
      bounceDate: item.bouncedAt ? item.bouncedAt.slice(0, 10) : item.submittedDate,
      paymentMode: item.instrumentType,
      chequeNumber: item.instrumentNumber,
      instrumentBankName: item.bankName,
      bounceReason: item.bounceRemarks || item.bounceReasonCode || 'Dishonoured by bank',
      bankReturnMemoRef: item.bankReturnMemoRef,
    });
  }

  protected formatStatus(status: string): string {
    switch (status) {
      case 'RECEIVED': return 'In Drawer';
      case 'PENDING_PEER_HANDOVER': return 'Handover Pending';
      case 'IN_SETTLEMENT': return 'In EOD Batch';
      case 'IN_TRANSIT': return 'In Transit';
      case 'ACKNOWLEDGED': return 'Ready to Deposit';
      case 'BANK_DEPOSITED': return 'At Bank';
      case 'CLEARED': return 'Cleared';
      case 'BOUNCED': return 'Bounced';
      case 'CANCELLED_RETURNED': return 'Returned';
      default: return status;
    }
  }

  protected prevPage(): void {
    if (this.page() > 0) {
      this.page.update(p => p - 1);
      this.loadList();
    }
  }

  protected nextPage(): void {
    if ((this.page() + 1) * this.pageSize < this.totalElements()) {
      this.page.update(p => p + 1);
      this.loadList();
    }
  }

  private todayIso(): string {
    return new Date().toISOString().slice(0, 10);
  }
}
