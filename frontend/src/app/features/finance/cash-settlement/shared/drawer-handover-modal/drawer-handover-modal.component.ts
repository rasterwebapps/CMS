import { Component, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { MatIconModule } from '@angular/material/icon';

import { InrPipe } from '../../../../../shared/pipes/inr.pipe';
import { CashDenominationComponent } from '../../../../../shared/cash-denomination/cash-denomination.component';
import { ToastService } from '../../../../../core/toast/toast.service';
import { CashSettlementService } from '../../cash-settlement.service';
import { CollectorStatusResponse, DrawerHandover, EligibleReceiver } from '../../cash-settlement.model';

@Component({
  selector: 'app-drawer-handover-modal',
  standalone: true,
  imports: [FormsModule, MatIconModule, InrPipe, CashDenominationComponent],
  templateUrl: './drawer-handover-modal.component.html',
  styleUrl: './drawer-handover-modal.component.scss',
})
export class DrawerHandoverModalComponent {
  private readonly svc = inject(CashSettlementService);
  private readonly toast = inject(ToastService);

  readonly status = input.required<CollectorStatusResponse>();
  readonly eligibleReceivers = input.required<EligibleReceiver[]>();

  readonly closed = output<void>();
  readonly submitted = output<DrawerHandover>();

  protected readonly busy = signal(false);
  protected toUserId: number | null = null;
  protected handoverReason = '';
  protected readonly denomValid = signal(false);
  protected denomCounts: Record<number, number> = {};

  protected submit(): void {
    const st = this.status();
    if (!this.toUserId || this.handoverReason.trim().length < 5) {
      this.toast.error('Please select a receiving cashier/admin and enter a handover reason (min. 5 chars).');
      return;
    }
    if (st.unsettledCashAmount > 0 && !this.denomValid()) {
      this.toast.error('Cash denomination breakdown must match exact unsettled cash amount.');
      return;
    }
    this.busy.set(true);
    this.svc.initiateHandover({
      toUserId: this.toUserId,
      denominations: st.unsettledCashAmount > 0 ? this.denomCounts : undefined,
      handoverReason: this.handoverReason.trim(),
    }).subscribe({
      next: res => {
        this.busy.set(false);
        this.toast.success(`Drawer Handover ${res.handoverNumber} sent to ${res.toUserName} for acceptance.`);
        this.submitted.emit(res);
      },
      error: err => {
        this.busy.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to initiate drawer handover');
      },
    });
  }
}
