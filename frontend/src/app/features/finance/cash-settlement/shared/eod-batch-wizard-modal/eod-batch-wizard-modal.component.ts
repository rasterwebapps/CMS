import { Component, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { MatIconModule } from '@angular/material/icon';

import { InrPipe } from '../../../../../shared/pipes/inr.pipe';
import { CashDenominationComponent } from '../../../../../shared/cash-denomination/cash-denomination.component';
import { ToastService } from '../../../../../core/toast/toast.service';
import { CashSettlementService } from '../../cash-settlement.service';
import { CollectorStatusResponse, SettlementBatchDetail } from '../../cash-settlement.model';

type WizardStep = 1 | 2 | 3 | 4;

@Component({
  selector: 'app-eod-batch-wizard-modal',
  standalone: true,
  imports: [FormsModule, MatIconModule, InrPipe, CashDenominationComponent],
  templateUrl: './eod-batch-wizard-modal.component.html',
  styleUrl: './eod-batch-wizard-modal.component.scss',
})
export class EodBatchWizardModalComponent {
  private readonly svc = inject(CashSettlementService);
  private readonly toast = inject(ToastService);

  readonly status = input.required<CollectorStatusResponse>();
  readonly closed = output<void>();
  readonly completed = output<{ detail: SettlementBatchDetail; openDrawer: boolean }>();

  protected readonly step = signal<WizardStep>(1);
  protected readonly busy = signal(false);
  protected readonly createdBatch = signal<SettlementBatchDetail | null>(null);

  // Step 2: Cash Denominations
  protected readonly denomValid = signal(false);
  protected denomCounts: Record<number, number> = {};

  // Step 3: Handover Details
  protected handoverMode: 'DIRECT_ACCOUNTS' | 'COURIER_RUNNER' = 'COURIER_RUNNER';
  protected collectionLocation = 'FRONT_OFFICE';
  protected pouchSealNumber = '';
  protected courierName = '';
  protected courierRole = 'DRIVER';
  protected courierPhone = '';

  protected readonly hasCash = computed(() => this.status().unsettledCashAmount > 0);

  protected nextStep(): void {
    const cur = this.step();
    if (cur === 1) {
      this.step.set(this.hasCash() ? 2 : 3);
    } else if (cur === 2) {
      if (this.hasCash() && !this.denomValid()) {
        this.toast.error('Cash denomination breakdown must match exact unsettled cash amount.');
        return;
      }
      this.step.set(3);
    }
  }

  protected prevStep(): void {
    const cur = this.step();
    if (cur === 3) {
      this.step.set(this.hasCash() ? 2 : 1);
    } else if (cur === 2) {
      this.step.set(1);
    }
  }

  protected submitBatch(): void {
    const st = this.status();
    if (st.unsettledReceiptCount === 0) return;
    if (this.hasCash() && !this.denomValid()) {
      this.toast.error('Cash denomination breakdown must match exact unsettled cash amount.');
      this.step.set(2);
      return;
    }
    if (this.handoverMode === 'COURIER_RUNNER' && !this.pouchSealNumber.trim()) {
      this.toast.error('Pouch Seal Number is mandatory when sending via Transit Runner.');
      return;
    }

    this.busy.set(true);
    this.svc.createBatch({
      handoverMode: this.handoverMode,
      collectionLocation: this.collectionLocation,
      pouchSealNumber: this.pouchSealNumber.trim() || undefined,
      courierName: this.handoverMode === 'COURIER_RUNNER' ? this.courierName.trim() || undefined : undefined,
      courierRole: this.handoverMode === 'COURIER_RUNNER' ? this.courierRole : undefined,
      courierPhone: this.handoverMode === 'COURIER_RUNNER' ? this.courierPhone.trim() || undefined : undefined,
      denominations: this.hasCash() ? this.denomCounts : undefined,
    }).subscribe({
      next: detail => {
        this.busy.set(false);
        this.createdBatch.set(detail);
        this.step.set(4);
        this.toast.success(`Settlement Batch ${detail.batch.settlementNumber} created (${detail.batch.receiptCount} receipts).`);
      },
      error: err => {
        this.busy.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to create settlement batch');
      },
    });
  }

  protected finish(openDrawer: boolean): void {
    const detail = this.createdBatch();
    if (detail) {
      this.completed.emit({ detail, openDrawer });
    } else {
      this.closed.emit();
    }
  }

  protected printSlip(): void {
    window.print();
  }
}
