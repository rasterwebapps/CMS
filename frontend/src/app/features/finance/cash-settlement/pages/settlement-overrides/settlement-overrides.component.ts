import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

import { InrPipe } from '../../../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../../../shared/pipes/app-date.pipe';
import { ToastService } from '../../../../../core/toast/toast.service';
import { PermissionService } from '../../../../../core/permissions/permission.service';
import { CashSettlementService } from '../../cash-settlement.service';
import { ActiveOverrideInfo, CollectorUnsettledSummary } from '../../cash-settlement.model';

@Component({
  selector: 'app-settlement-overrides',
  standalone: true,
  imports: [
    FormsModule,
    MatIconModule,
    MatProgressSpinnerModule,
    InrPipe,
    AppDatePipe,
  ],
  templateUrl: './settlement-overrides.component.html',
  styleUrl: './settlement-overrides.component.scss',
})
export class SettlementOverridesComponent implements OnInit {
  private readonly svc = inject(CashSettlementService);
  private readonly toast = inject(ToastService);
  private readonly perm = inject(PermissionService);

  protected readonly canOverride = computed(() => this.perm.has('CASH_SETTLEMENT_OVERRIDE'));

  protected readonly loading = signal(false);
  protected readonly busy = signal(false);

  protected readonly unsettledCollectors = signal<CollectorUnsettledSummary[]>([]);
  protected readonly overrides = signal<ActiveOverrideInfo[]>([]);
  protected readonly overrideMaxCap = signal<number | null>(null);

  protected readonly overrideTarget = signal<CollectorUnsettledSummary | null>(null);
  protected overrideReasonCode = 'ACCOUNTS_DESK_CLOSED';
  protected overrideRemarks = '';

  protected readonly revokeTarget = signal<ActiveOverrideInfo | null>(null);
  protected revokeReason = '';

  protected readonly blockedCount = computed(() =>
    this.unsettledCollectors().filter(c => c.blocked).length
  );

  protected readonly totalUnsettledExposure = computed(() =>
    this.unsettledCollectors().reduce((sum, c) => sum + (c.totalUnsettledAmount || 0), 0)
  );

  protected readonly activeOverridesCount = computed(() => {
    const now = Date.now();
    return this.overrides().filter(
      o => o.status === 'ACTIVE' && new Date(o.validUntil).getTime() > now
    ).length;
  });

  ngOnInit(): void {
    this.loadOverrides();
  }

  protected loadOverrides(): void {
    this.loading.set(true);
    this.svc.getOverrideConfig().subscribe({
      next: cfg => this.overrideMaxCap.set(cfg.maxExposureAmount),
    });
    this.svc.getUnsettledCollectors().subscribe({
      next: list => this.unsettledCollectors.set(list),
    });
    this.svc.listOverrides().subscribe({
      next: list => {
        this.overrides.set(list);
        this.loading.set(false);
      },
      error: err => {
        this.loading.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to load overrides');
      },
    });
  }

  protected openGrantModal(collector: CollectorUnsettledSummary): void {
    this.overrideTarget.set(collector);
    this.overrideReasonCode = 'ACCOUNTS_DESK_CLOSED';
    this.overrideRemarks = '';
  }

  protected submitOverride(): void {
    const target = this.overrideTarget();
    if (!target || this.overrideRemarks.trim().length < 25) {
      this.toast.error('Please enter detailed audit remarks (minimum 25 characters).');
      return;
    }
    this.busy.set(true);
    this.svc.grantOverride({
      collectorUserId: target.userId,
      reasonCode: this.overrideReasonCode,
      reasonRemarks: this.overrideRemarks.trim(),
    }).subscribe({
      next: res => {
        this.busy.set(false);
        this.overrideTarget.set(null);
        this.overrideRemarks = '';
        this.toast.success(`24-Hour Emergency Override granted to ${res.collectorName}.`);
        this.loadOverrides();
      },
      error: err => {
        this.busy.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to grant override');
      },
    });
  }

  protected openRevokeModal(ov: ActiveOverrideInfo): void {
    this.revokeTarget.set(ov);
    this.revokeReason = '';
  }

  protected submitRevoke(): void {
    const target = this.revokeTarget();
    if (!target || this.revokeReason.trim().length < 5) {
      this.toast.error('Please enter a revocation reason (minimum 5 characters).');
      return;
    }
    this.busy.set(true);
    this.svc.revokeOverride(target.id, this.revokeReason.trim()).subscribe({
      next: () => {
        this.busy.set(false);
        this.revokeTarget.set(null);
        this.revokeReason = '';
        this.toast.info(`Emergency override for ${target.collectorName} has been revoked.`);
        this.loadOverrides();
      },
      error: err => {
        this.busy.set(false);
        const httpErr = err as HttpErrorResponse;
        this.toast.error((httpErr?.error?.message as string) || 'Failed to revoke override');
      },
    });
  }
}
