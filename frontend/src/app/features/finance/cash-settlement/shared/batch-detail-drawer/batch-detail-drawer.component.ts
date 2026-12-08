import { Component, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { MatIconModule } from '@angular/material/icon';

import { InrPipe } from '../../../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../../../shared/pipes/app-date.pipe';
import { PaymentModeLabelPipe } from '../../../../../shared/pipes/payment-mode-label.pipe';
import { CashDenominationComponent } from '../../../../../shared/cash-denomination/cash-denomination.component';
import { CmsFlyoutPanelComponent } from '../../../../../shared/flyout-panel/flyout-panel.component';
import { ToastService } from '../../../../../core/toast/toast.service';
import { CashSettlementService } from '../../cash-settlement.service';
import { SettlementBatchDetail } from '../../cash-settlement.model';

export type BatchDrawerMode = 'collector' | 'accounts' | 'readonly';

@Component({
  selector: 'app-batch-detail-drawer',
  standalone: true,
  imports: [
    FormsModule,
    MatIconModule,
    InrPipe,
    AppDatePipe,
    PaymentModeLabelPipe,
    CashDenominationComponent,
    CmsFlyoutPanelComponent,
  ],
  templateUrl: './batch-detail-drawer.component.html',
  styleUrl: './batch-detail-drawer.component.scss',
})
export class BatchDetailDrawerComponent {
  private readonly svc = inject(CashSettlementService);
  private readonly toast = inject(ToastService);

  readonly detail = input.required<SettlementBatchDetail>();
  readonly mode = input<BatchDrawerMode>('readonly');
  readonly canCreate = input(false);
  readonly canAcknowledge = input(false);

  readonly closed = output<void>();
  readonly updated = output<SettlementBatchDetail>();

  protected readonly busy = signal(false);

  // Collector: Two-Step Transit Runner Pickup
  protected pickupCourierName = '';
  protected pickupCourierRole = 'DRIVER';
  protected pickupCourierPhone = '';
  protected pickupSealNumber = '';
  protected pickupOtp = '';

  // Accounts: Verification & Rejection
  protected ackRemarks = '';
  protected rejectReason = '';
  protected readonly showRejectPanel = signal(false);
  protected readonly showAccountsRecount = signal(false);
  protected readonly ackDenomValid = signal(false);
  protected ackDenomCounts: Record<number, number> = {};

  protected readonly declaredDenominations = computed(() =>
    this.detail().denominations.filter(d => d.stage === 'COLLECTOR_DECLARED' && d.noteCount > 0)
  );

  protected readonly showCollectorPickup = computed(() =>
    this.mode() === 'collector' &&
    this.canCreate() &&
    this.detail().batch.status === 'PENDING_HANDOVER'
  );

  protected readonly showAccountsVerify = computed(() =>
    this.mode() === 'accounts' &&
    this.canAcknowledge() &&
    (this.detail().batch.status === 'PENDING_HANDOVER' || this.detail().batch.status === 'IN_TRANSIT')
  );

  protected get effectivePickupSeal(): string {
    return this.pickupSealNumber || this.detail().batch.pouchSealNumber || '';
  }

  protected set effectivePickupSeal(val: string) {
    this.pickupSealNumber = val;
  }

  protected confirmCourierPickup(): void {
    const batch = this.detail().batch;
    const seal = this.effectivePickupSeal.trim();
    if (!this.pickupCourierName.trim() || !seal) {
      this.toast.error('Please enter Runner Name and Pouch Seal Number to record transit pickup.');
      return;
    }
    this.busy.set(true);
    this.svc.recordCourierPickup(batch.id, {
      courierName: this.pickupCourierName.trim(),
      courierRole: this.pickupCourierRole,
      courierPhone: this.pickupCourierPhone.trim() || undefined,
      pouchSealNumber: seal,
      otp: this.pickupOtp.trim() || undefined,
    }).subscribe({
      next: res => {
        this.busy.set(false);
        this.toast.success(`Batch ${res.batch.settlementNumber} handed over to ${res.batch.courierName} (IN TRANSIT).`);
        this.updated.emit(res);
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to record runner pickup'));
      },
    });
  }

  protected confirmAcknowledge(): void {
    const batch = this.detail().batch;
    if (this.showAccountsRecount() && batch.totalCashAmount > 0 && !this.ackDenomValid()) {
      this.toast.error('Recounted cash denominations must match the batch cash total.');
      return;
    }
    this.busy.set(true);
    this.svc.acknowledgeBatch(batch.id, {
      verifiedDenominations: this.showAccountsRecount() && Object.keys(this.ackDenomCounts).length > 0
        ? this.ackDenomCounts
        : undefined,
      remarks: this.ackRemarks.trim() || undefined,
    }).subscribe({
      next: res => {
        this.busy.set(false);
        this.toast.success(`Batch ${res.batch.settlementNumber} acknowledged as SETTLED.`);
        this.updated.emit(res);
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to acknowledge batch'));
      },
    });
  }

  protected confirmReject(): void {
    const batch = this.detail().batch;
    if (this.rejectReason.trim().length < 5) {
      this.toast.error('Please enter a rejection reason (min. 5 characters).');
      return;
    }
    this.busy.set(true);
    this.svc.rejectBatch(batch.id, this.rejectReason.trim()).subscribe({
      next: res => {
        this.busy.set(false);
        this.showRejectPanel.set(false);
        this.toast.info(`Batch ${res.batch.settlementNumber} rejected. Receipts returned to collector's drawer.`);
        this.updated.emit(res);
      },
      error: err => {
        this.busy.set(false);
        this.toast.error(this.errMsg(err, 'Failed to reject batch'));
      },
    });
  }

  protected printSlip(): void {
    window.print();
  }

  private errMsg(err: unknown, fallback: string): string {
    const httpErr = err as HttpErrorResponse;
    return (httpErr?.error?.message as string) || fallback;
  }
}
