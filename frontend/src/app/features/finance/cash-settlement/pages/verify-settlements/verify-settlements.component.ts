import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

import { InrPipe } from '../../../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../../../shared/pipes/app-date.pipe';
import { ToastService } from '../../../../../core/toast/toast.service';
import { PermissionService } from '../../../../../core/permissions/permission.service';
import { CashSettlementService } from '../../cash-settlement.service';
import { SettlementBatchDetail, SettlementBatchSummary } from '../../cash-settlement.model';
import { BatchDetailDrawerComponent } from '../../shared/batch-detail-drawer/batch-detail-drawer.component';

type VerifyFilter = 'PENDING' | 'SETTLED' | 'BANK_DEPOSITED' | 'REJECTED' | 'ALL';

@Component({
  selector: 'app-verify-settlements',
  standalone: true,
  imports: [
    MatIconModule,
    MatProgressSpinnerModule,
    InrPipe,
    AppDatePipe,
    BatchDetailDrawerComponent,
  ],
  templateUrl: './verify-settlements.component.html',
  styleUrl: './verify-settlements.component.scss',
})
export class VerifySettlementsComponent implements OnInit {
  private readonly svc = inject(CashSettlementService);
  private readonly toast = inject(ToastService);
  private readonly perm = inject(PermissionService);

  protected readonly canAcknowledge = computed(() => this.perm.has('CASH_SETTLEMENT_ACKNOWLEDGE'));

  protected readonly loading = signal(false);
  protected readonly batches = signal<SettlementBatchSummary[]>([]);
  protected readonly filter = signal<VerifyFilter>('PENDING');
  protected readonly searchQuery = signal('');
  protected readonly selectedBatchDetail = signal<SettlementBatchDetail | null>(null);

  protected readonly pendingBatches = computed(() =>
    this.batches().filter(b => b.status === 'PENDING_HANDOVER' || b.status === 'IN_TRANSIT')
  );
  protected readonly settledCount = computed(() =>
    this.batches().filter(b => b.status === 'SETTLED').length
  );
  protected readonly bankDepositedCount = computed(() =>
    this.batches().filter(b => b.status === 'BANK_DEPOSITED').length
  );
  protected readonly rejectedCount = computed(() =>
    this.batches().filter(b => b.status === 'REJECTED').length
  );
  protected readonly pendingCashTotal = computed(() =>
    this.pendingBatches().reduce((sum, b) => sum + (b.totalCashAmount || 0), 0)
  );
  protected readonly pendingInstrumentTotal = computed(() =>
    this.pendingBatches().reduce((sum, b) => sum + (b.totalChequeAmount || 0) + (b.totalDdAmount || 0), 0)
  );
  protected readonly pendingGrandTotal = computed(() =>
    this.pendingBatches().reduce((sum, b) => sum + (b.totalBatchAmount || 0), 0)
  );

  protected readonly filteredBatches = computed(() => {
    const f = this.filter();
    const list = this.batches();
    const byStatus = f === 'PENDING'
      ? this.pendingBatches()
      : f === 'ALL'
        ? list
        : list.filter(b => b.status === f);

    const q = this.searchQuery().trim().toLowerCase();
    if (!q) return byStatus;
    return byStatus.filter(b =>
      b.settlementNumber.toLowerCase().includes(q) ||
      (b.collectorName || '').toLowerCase().includes(q) ||
      (b.pouchSealNumber || '').toLowerCase().includes(q) ||
      (b.courierName || '').toLowerCase().includes(q)
    );
  });

  ngOnInit(): void {
    this.loadQueue();
  }

  protected loadQueue(): void {
    this.loading.set(true);
    this.svc.listBatches({ status: 'PENDING_HANDOVER,IN_TRANSIT,SETTLED,BANK_DEPOSITED,REJECTED' }).subscribe({
      next: list => {
        this.batches.set(list);
        this.loading.set(false);
      },
      error: err => {
        this.loading.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to load Accounts verification queue');
      },
    });
  }

  protected onSearchInput(event: Event): void {
    this.searchQuery.set((event.target as HTMLInputElement).value);
  }

  protected openBatchDetail(batchId: number): void {
    this.svc.getBatchDetail(batchId).subscribe({
      next: detail => this.selectedBatchDetail.set(detail),
      error: err => {
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to load batch details');
      },
    });
  }

  protected onBatchUpdated(updated: SettlementBatchDetail): void {
    this.selectedBatchDetail.set(updated);
    this.loadQueue();
  }
}
