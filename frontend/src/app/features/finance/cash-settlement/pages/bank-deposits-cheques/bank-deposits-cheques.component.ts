import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

import { InrPipe } from '../../../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../../../shared/pipes/app-date.pipe';
import { CmsDateInputComponent } from '../../../../../shared/date-input/date-input.component';
import { ToastService } from '../../../../../core/toast/toast.service';
import { PermissionService } from '../../../../../core/permissions/permission.service';
import { CashSettlementService } from '../../cash-settlement.service';
import {
  BankDepositSummary,
  SettlementBatchSummary,
  SettlementInstrument,
} from '../../cash-settlement.model';

type TreasurySubTab = 'deposits' | 'cheques';

@Component({
  selector: 'app-bank-deposits-cheques',
  standalone: true,
  imports: [
    FormsModule,
    RouterLink,
    MatCheckboxModule,
    MatIconModule,
    MatProgressSpinnerModule,
    InrPipe,
    AppDatePipe,
    CmsDateInputComponent,
  ],
  templateUrl: './bank-deposits-cheques.component.html',
  styleUrl: './bank-deposits-cheques.component.scss',
})
export class BankDepositsChequesComponent implements OnInit {
  private readonly svc = inject(CashSettlementService);
  private readonly toast = inject(ToastService);
  private readonly perm = inject(PermissionService);

  protected readonly canBankDeposit = computed(() => this.perm.has('CASH_SETTLEMENT_BANK_DEPOSIT'));

  protected readonly activeTab = signal<TreasurySubTab>('deposits');
  protected readonly loading = signal(false);
  protected readonly busy = signal(false);

  // Sub-tab A: Cash Bank Deposits (SETTLED batches with undeposited cash > 0)
  protected readonly settledBatches = signal<SettlementBatchSummary[]>([]);
  protected readonly selectedDepositBatchIds = signal<number[]>([]);
  protected readonly bankDeposits = signal<BankDepositSummary[]>([]);
  protected depositBankName = '';
  protected depositAccountNumber = '';
  protected depositDate = new Date().toISOString().split('T')[0];
  protected depositMode = 'BRANCH_COUNTER';
  protected depositChallanNumber = '';
  protected depositUtrReference = '';
  protected depositRemarks = '';

  protected readonly cashAwaitingBatches = computed(() =>
    this.settledBatches().filter(b => (b.totalCashAmount || 0) > 0 && !b.bankDepositId)
  );

  protected readonly selectedDepositTotal = computed(() => {
    const ids = this.selectedDepositBatchIds();
    return this.cashAwaitingBatches()
      .filter(b => ids.includes(b.id))
      .reduce((sum, b) => sum + (b.totalCashAmount || 0), 0);
  });

  protected readonly awaitingDepositTotal = computed(() =>
    this.cashAwaitingBatches().reduce((sum, b) => sum + (b.totalCashAmount || 0), 0)
  );

  protected readonly recordedDepositsTotal = computed(() =>
    this.bankDeposits().reduce((sum, d) => sum + (d.totalAmount || 0), 0)
  );

  protected readonly recordedBouncedTotal = computed(() =>
    this.bankDeposits().reduce((sum, d) => sum + (d.bouncedAmount || 0), 0)
  );

  protected readonly isAllDepositBatchesSelected = computed(() => {
    const total = this.cashAwaitingBatches().length;
    return total > 0 && this.selectedDepositBatchIds().length === total;
  });

  protected readonly isSomeDepositBatchesSelected = computed(() => {
    const count = this.selectedDepositBatchIds().length;
    return count > 0 && count < this.cashAwaitingBatches().length;
  });

  // Sub-tab B: Cheque & DD Bank Deposit + Clearance / Bounce
  protected readonly instruments = signal<SettlementInstrument[]>([]);
  protected readonly selectedInstrumentIds = signal<number[]>([]);
  protected instrumentSearch = '';
  protected instrumentStatusFilter = '';

  // Cheque/DD deposit form fields (separate from cash deposit form)
  protected instDepositBankName = '';
  protected instDepositAccountNumber = '';
  protected instDepositDate = new Date().toISOString().split('T')[0];
  protected instDepositMode = 'CHEQUE_DROP_BOX';
  protected instDepositChallanNumber = '';
  protected instDepositUtrReference = '';
  protected instDepositRemarks = '';

  protected readonly clearTarget = signal<SettlementInstrument | null>(null);
  protected clearValueDate = new Date().toISOString().split('T')[0];
  protected readonly bounceTarget = signal<SettlementInstrument | null>(null);
  protected bounceReasonCode = 'INSUFFICIENT_FUNDS';
  protected bounceReturnMemoRef = '';
  protected bounceRemarks = '';

  protected readonly depositableInstruments = computed(() =>
    this.instruments().filter(i => i.clearanceStatus === 'ACKNOWLEDGED' && !i.bankDepositId)
  );

  protected readonly selectedInstrumentTotal = computed(() => {
    const ids = this.selectedInstrumentIds();
    return this.depositableInstruments()
      .filter(i => ids.includes(i.id))
      .reduce((sum, i) => sum + (i.amount || 0), 0);
  });

  protected readonly isAllInstrumentsSelected = computed(() => {
    const total = this.depositableInstruments().length;
    return total > 0 && this.selectedInstrumentIds().length === total;
  });

  protected readonly isSomeInstrumentsSelected = computed(() => {
    const count = this.selectedInstrumentIds().length;
    return count > 0 && count < this.depositableInstruments().length;
  });

  /** Strictly counts BANK_DEPOSITED instruments awaiting bank clearing outcome. */
  protected readonly awaitingClearanceCount = computed(() =>
    this.instruments().filter(i => i.clearanceStatus === 'BANK_DEPOSITED').length
  );

  protected readonly awaitingChequeDepositCount = computed(() =>
    this.depositableInstruments().length
  );

  ngOnInit(): void {
    this.loadAll();
  }

  protected loadAll(): void {
    this.loading.set(true);
    this.svc.listBatches({ status: 'SETTLED' }).subscribe({
      next: list => this.settledBatches.set(list),
    });
    this.svc.listBankDeposits().subscribe({
      next: list => this.bankDeposits.set(list),
    });
    this.svc.searchInstruments(
      this.instrumentSearch.trim() || undefined,
      this.instrumentStatusFilter || undefined
    ).subscribe({
      next: list => {
        this.instruments.set(list);
        this.selectedInstrumentIds.set([]);
        this.loading.set(false);
      },
      error: err => {
        this.loading.set(false);
        this.toast.error(this.errMsg(err, 'Failed to load bank deposits and instruments'));
      },
    });
  }

  protected searchCheques(): void {
    this.loading.set(true);
    this.svc.searchInstruments(
      this.instrumentSearch.trim() || undefined,
      this.instrumentStatusFilter || undefined
    ).subscribe({
      next: list => {
        this.instruments.set(list);
        this.selectedInstrumentIds.set([]);
        this.loading.set(false);
      },
      error: err => {
        this.loading.set(false);
        this.toast.error(this.errMsg(err, 'Failed to search cheques'));
      },
    });
  }

  protected toggleDepositBatch(batchId: number): void {
    const cur = this.selectedDepositBatchIds();
    this.selectedDepositBatchIds.set(
      cur.includes(batchId) ? cur.filter(id => id !== batchId) : [...cur, batchId]
    );
  }

  protected toggleAllDepositBatches(): void {
    if (this.isAllDepositBatchesSelected()) {
      this.selectedDepositBatchIds.set([]);
    } else {
      this.selectedDepositBatchIds.set(this.cashAwaitingBatches().map(b => b.id));
    }
  }

  protected toggleInstrument(instId: number): void {
    const cur = this.selectedInstrumentIds();
    this.selectedInstrumentIds.set(
      cur.includes(instId) ? cur.filter(id => id !== instId) : [...cur, instId]
    );
  }

  protected toggleAllInstruments(): void {
    if (this.isAllInstrumentsSelected()) {
      this.selectedInstrumentIds.set([]);
    } else {
      this.selectedInstrumentIds.set(this.depositableInstruments().map(i => i.id));
    }
  }

  protected submitBankDeposit(): void {
    const ids = this.selectedDepositBatchIds();
    if (!ids.length || !this.depositBankName.trim() || !this.depositAccountNumber.trim() || !this.depositChallanNumber.trim()) {
      this.toast.error('Select at least one SETTLED cash batch and enter Bank Name, Account No., and Challan No.');
      return;
    }
    this.busy.set(true);
    this.svc.recordBankDeposit({
      settlementBatchIds: ids,
      bankName: this.depositBankName.trim(),
      bankAccountNumber: this.depositAccountNumber.trim(),
      depositDate: this.depositDate,
      depositMode: this.depositMode,
      challanNumber: this.depositChallanNumber.trim(),
      utrReference: this.depositUtrReference.trim() || undefined,
      remarks: this.depositRemarks.trim() || undefined,
    }).subscribe({
      next: res => {
        this.busy.set(false);
        this.selectedDepositBatchIds.set([]);
        this.depositChallanNumber = '';
        this.depositUtrReference = '';
        this.depositRemarks = '';
        this.toast.success(`Cash Bank Deposit ${res.depositNumber} recorded for ₹${res.totalAmount.toLocaleString('en-IN')}.`);
        this.loadAll();
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to record cash bank deposit'));
      },
    });
  }

  protected submitInstrumentBankDeposit(): void {
    const ids = this.selectedInstrumentIds();
    if (!ids.length || !this.instDepositBankName.trim() || !this.instDepositAccountNumber.trim() || !this.instDepositChallanNumber.trim()) {
      this.toast.error('Select at least one ACKNOWLEDGED Cheque/DD and enter Bank Name, Account No., and Pay-in-Slip / Challan No.');
      return;
    }
    this.busy.set(true);
    this.svc.recordInstrumentBankDeposit({
      instrumentIds: ids,
      bankName: this.instDepositBankName.trim(),
      bankAccountNumber: this.instDepositAccountNumber.trim(),
      depositDate: this.instDepositDate,
      depositMode: this.instDepositMode,
      challanNumber: this.instDepositChallanNumber.trim(),
      utrReference: this.instDepositUtrReference.trim() || undefined,
      remarks: this.instDepositRemarks.trim() || undefined,
    }).subscribe({
      next: res => {
        this.busy.set(false);
        this.selectedInstrumentIds.set([]);
        this.instDepositChallanNumber = '';
        this.instDepositUtrReference = '';
        this.instDepositRemarks = '';
        this.toast.success(`Cheque/DD Bank Deposit ${res.depositNumber} recorded for ₹${res.totalAmount.toLocaleString('en-IN')}.`);
        this.loadAll();
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to record cheque bank deposit'));
      },
    });
  }

  protected confirmClearInstrument(): void {
    const inst = this.clearTarget();
    if (!inst) return;
    this.busy.set(true);
    this.svc.markInstrumentCleared(inst.id, this.clearValueDate).subscribe({
      next: () => {
        this.busy.set(false);
        this.clearTarget.set(null);
        this.toast.success(`Cheque/DD #${inst.instrumentNumber} marked CLEARED.`);
        this.loadAll();
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to mark instrument cleared'));
      },
    });
  }

  protected confirmBounceInstrument(): void {
    const inst = this.bounceTarget();
    if (!inst || !this.bounceReturnMemoRef.trim() || this.bounceRemarks.trim().length < 5) {
      this.toast.error('Please enter Bank Return Memo Ref # and Bounce Remarks (min. 5 chars).');
      return;
    }
    this.busy.set(true);
    this.svc.markInstrumentBounced(inst.id, {
      bounceReasonCode: this.bounceReasonCode,
      bankReturnMemoRef: this.bounceReturnMemoRef.trim(),
      bounceRemarks: this.bounceRemarks.trim(),
    }).subscribe({
      next: () => {
        this.busy.set(false);
        this.bounceTarget.set(null);
        this.bounceReturnMemoRef = '';
        this.bounceRemarks = '';
        this.toast.success(`Cheque #${inst.instrumentNumber} marked BOUNCED and Student's unpaid fee balance restored.`);
        this.loadAll();
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to mark instrument bounced'));
      },
    });
  }

  private errMsg(err: unknown, fallback: string): string {
    const httpErr = err as HttpErrorResponse;
    return (httpErr?.error?.message as string) || fallback;
  }
}
