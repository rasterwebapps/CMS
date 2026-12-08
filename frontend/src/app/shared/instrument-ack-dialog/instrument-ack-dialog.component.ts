import { Component, input, output } from '@angular/core';
import { InrPipe } from '../pipes/inr.pipe';
import { AppDatePipe } from '../pipes/app-date.pipe';
import {
  InstrumentAckSlipData,
  downloadInstrumentAckSlip,
  printInstrumentAckSlip,
} from '../utils/print-receipt.utils';

@Component({
  selector: 'cms-instrument-ack-dialog',
  standalone: true,
  imports: [InrPipe, AppDatePipe],
  templateUrl: './instrument-ack-dialog.component.html',
  styleUrl: './instrument-ack-dialog.component.scss',
})
export class InstrumentAckDialogComponent {
  readonly slip = input<InstrumentAckSlipData | null>(null);
  readonly closed = output<void>();

  protected close(): void {
    this.closed.emit();
  }

  protected async print(): Promise<void> {
    const s = this.slip();
    if (!s) return;
    await printInstrumentAckSlip(s);
  }

  protected async download(): Promise<void> {
    const s = this.slip();
    if (!s) return;
    await downloadInstrumentAckSlip(s);
  }

  protected get modeLabel(): string {
    return this.slip()?.instrumentType === 'DEMAND_DRAFT' ? 'Demand Draft (DD)' : 'Cheque';
  }
}
