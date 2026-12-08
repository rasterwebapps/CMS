import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

import { InrPipe } from '../../../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../../../shared/pipes/app-date.pipe';
import { PaymentModeLabelPipe } from '../../../../../shared/pipes/payment-mode-label.pipe';
import { ToastService } from '../../../../../core/toast/toast.service';
import { PermissionService } from '../../../../../core/permissions/permission.service';
import { CashSettlementService } from '../../cash-settlement.service';
import {
  CollectorStatusResponse,
  DrawerHandover,
  EligibleReceiver,
  SettlementBatchDetail,
  SettlementBatchSummary,
  SettlementInstrument,
} from '../../cash-settlement.model';
import { BatchDetailDrawerComponent } from '../../shared/batch-detail-drawer/batch-detail-drawer.component';
import { EodBatchWizardModalComponent } from '../../shared/eod-batch-wizard-modal/eod-batch-wizard-modal.component';
import { DrawerHandoverModalComponent } from '../../shared/drawer-handover-modal/drawer-handover-modal.component';

type CollectorSubTab = 'drawer' | 'batches' | 'cheques';
type BatchFilter = 'ALL' | 'PENDING_HANDOVER' | 'IN_TRANSIT' | 'SETTLED' | 'BANK_DEPOSITED' | 'REJECTED';

@Component({
  selector: 'app-my-cash-drawer',
  standalone: true,
  imports: [
    FormsModule,
    RouterLink,
    MatIconModule,
    MatProgressSpinnerModule,
    InrPipe,
    AppDatePipe,
    PaymentModeLabelPipe,
    BatchDetailDrawerComponent,
    EodBatchWizardModalComponent,
    DrawerHandoverModalComponent,
  ],
  templateUrl: './my-cash-drawer.component.html',
  styleUrl: './my-cash-drawer.component.scss',
})
export class MyCashDrawerComponent implements OnInit {
  private readonly svc = inject(CashSettlementService);
  private readonly toast = inject(ToastService);
  private readonly perm = inject(PermissionService);

  protected readonly canCreate = computed(() => this.perm.has('CASH_SETTLEMENT_CREATE'));

  protected readonly activeTab = signal<CollectorSubTab>('drawer');
  protected readonly loading = signal(false);
  protected readonly busy = signal(false);

  protected readonly myStatus = signal<CollectorStatusResponse | null>(null);
  protected readonly myHandovers = signal<DrawerHandover[]>([]);
  protected readonly eligibleReceivers = signal<EligibleReceiver[]>([]);
  protected readonly myBatches = signal<SettlementBatchSummary[]>([]);
  protected readonly myInstruments = signal<SettlementInstrument[]>([]);
  protected myChequeSearch = '';
  protected myChequeStatusFilter = '';
  protected readonly batchFilter = signal<BatchFilter>('ALL');

  protected readonly showBatchWizard = signal(false);
  protected readonly showHandoverModal = signal(false);
  protected readonly rejectHandoverTarget = signal<DrawerHandover | null>(null);
  protected rejectHandoverRemarks = '';
  protected readonly selectedBatchDetail = signal<SettlementBatchDetail | null>(null);

  protected readonly incomingHandovers = computed(() =>
    this.myHandovers().filter(h => h.status === 'PENDING_ACCEPTANCE' && h.toUserId === this.myStatus()?.userId)
  );
  protected readonly outgoingHandovers = computed(() =>
    this.myHandovers().filter(h => h.status === 'PENDING_ACCEPTANCE' && h.fromUserId === this.myStatus()?.userId)
  );
  protected readonly completedHandovers = computed(() =>
    this.myHandovers().filter(h => h.status !== 'PENDING_ACCEPTANCE').slice(0, 10)
  );
  protected readonly pendingPickupCount = computed(() =>
    this.myBatches().filter(b => b.status === 'PENDING_HANDOVER').length
  );
  protected readonly inTransitCount = computed(() =>
    this.myBatches().filter(b => b.status === 'IN_TRANSIT').length
  );
  protected readonly settledCount = computed(() =>
    this.myBatches().filter(b => b.status === 'SETTLED').length
  );
  protected readonly bankDepositedCount = computed(() =>
    this.myBatches().filter(b => b.status === 'BANK_DEPOSITED').length
  );
  protected readonly rejectedCount = computed(() =>
    this.myBatches().filter(b => b.status === 'REJECTED').length
  );
  protected readonly filteredBatches = computed(() => {
    const f = this.batchFilter();
    const list = this.myBatches();
    return f === 'ALL' ? list : list.filter(b => b.status === f);
  });

  ngOnInit(): void {
    this.loadDrawer();
    this.loadBatches(false);
  }

  protected refreshActiveTab(): void {
    if (this.activeTab() === 'drawer') {
      this.loadDrawer();
      this.loadBatches(false);
    } else if (this.activeTab() === 'batches') {
      this.loadBatches(true);
    } else {
      this.loadMyCheques(true);
    }
  }

  protected switchTab(tab: CollectorSubTab): void {
    this.activeTab.set(tab);
    if (tab === 'drawer') this.loadDrawer();
    else if (tab === 'batches') this.loadBatches(true);
    else this.loadMyCheques(true);
  }

  protected loadMyCheques(showSpinner = true): void {
    if (showSpinner) this.loading.set(true);
    this.svc.searchInstruments(
      this.myChequeSearch.trim() || undefined,
      this.myChequeStatusFilter || undefined,
      true
    ).subscribe({
      next: list => {
        this.myInstruments.set(list);
        if (showSpinner) this.loading.set(false);
      },
      error: err => {
        this.toast.error(this.errMsg(err, 'Failed to load your cheques'));
        if (showSpinner) this.loading.set(false);
      },
    });
  }

  protected loadDrawer(): void {
    this.loading.set(true);
    this.svc.getMyStatus().subscribe({
      next: res => {
        this.myStatus.set(res);
        this.loading.set(false);
      },
      error: err => {
        this.toast.error(this.errMsg(err, 'Failed to load collector status'));
        this.loading.set(false);
      },
    });
    this.svc.getMyHandovers().subscribe({
      next: list => this.myHandovers.set(list),
    });
    if (this.canCreate()) {
      this.svc.getEligibleReceivers().subscribe({
        next: list => this.eligibleReceivers.set(list),
      });
    }
  }

  protected loadBatches(showSpinner = true): void {
    if (showSpinner) this.loading.set(true);
    this.svc.listBatches({ mineOnly: true }).subscribe({
      next: list => {
        this.myBatches.set(list);
        if (showSpinner) this.loading.set(false);
      },
      error: err => {
        this.toast.error(this.errMsg(err, 'Failed to load settlement history'));
        if (showSpinner) this.loading.set(false);
      },
    });
  }

  protected onBatchWizardCompleted(evt: { detail: SettlementBatchDetail; openDrawer: boolean }): void {
    this.showBatchWizard.set(false);
    this.loadDrawer();
    this.loadBatches(false);
    this.activeTab.set('batches');
    if (evt.openDrawer) {
      this.selectedBatchDetail.set(evt.detail);
    }
  }

  protected onHandoverSubmitted(): void {
    this.showHandoverModal.set(false);
    this.loadDrawer();
  }

  protected acceptHandover(h: DrawerHandover): void {
    this.busy.set(true);
    this.svc.acceptHandover(h.id, 'Cash and cheques verified and accepted').subscribe({
      next: () => {
        this.busy.set(false);
        this.toast.success(`Accepted handover ${h.handoverNumber}. Custody transferred to your drawer.`);
        this.loadDrawer();
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to accept handover'));
      },
    });
  }

  protected openRejectHandover(h: DrawerHandover): void {
    this.rejectHandoverTarget.set(h);
    this.rejectHandoverRemarks = '';
  }

  protected confirmRejectHandover(): void {
    const h = this.rejectHandoverTarget();
    if (!h || this.rejectHandoverRemarks.trim().length < 5) {
      this.toast.error('Please enter a rejection reason (minimum 5 characters).');
      return;
    }
    this.busy.set(true);
    this.svc.rejectHandover(h.id, this.rejectHandoverRemarks.trim()).subscribe({
      next: () => {
        this.busy.set(false);
        this.rejectHandoverTarget.set(null);
        this.rejectHandoverRemarks = '';
        this.toast.info(`Rejected handover ${h.handoverNumber}. Receipts returned to ${h.fromUserName}.`);
        this.loadDrawer();
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to reject handover'));
      },
    });
  }

  protected cancelHandover(h: DrawerHandover): void {
    this.busy.set(true);
    this.svc.cancelHandover(h.id, 'Cancelled by cashier').subscribe({
      next: () => {
        this.busy.set(false);
        this.toast.info(`Cancelled handover ${h.handoverNumber}.`);
        this.loadDrawer();
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to cancel handover'));
      },
    });
  }

  protected openBatchDetail(batchId: number): void {
    this.svc.getBatchDetail(batchId).subscribe({
      next: detail => this.selectedBatchDetail.set(detail),
      error: err => this.toast.error(this.errMsg(err, 'Failed to load batch details')),
    });
  }

  protected onBatchUpdated(updated: SettlementBatchDetail): void {
    this.selectedBatchDetail.set(updated);
    this.loadBatches(false);
  }

  private errMsg(err: unknown, fallback: string): string {
    const httpErr = err as HttpErrorResponse;
    return (httpErr?.error?.message as string) || fallback;
  }
}
