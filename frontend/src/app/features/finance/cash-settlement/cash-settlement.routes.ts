import { inject } from '@angular/core';
import { CanActivateFn, Router, Routes } from '@angular/router';
import { PermissionService } from '../../../core/permissions/permission.service';
import { requiresPermission } from '../../../core/permissions/permission.guard';

/**
 * Smart landing redirect for legacy `/cash-settlements` links/bookmarks.
 * Routes each actor directly to their primary cash settlement screen so
 * Accounts Officers never land on an empty Collector Drawer.
 */
const cashSettlementLandingRedirect: CanActivateFn = () => {
  const perm = inject(PermissionService);
  const router = inject(Router);

  if (perm.has('CASH_SETTLEMENT_CREATE')) {
    return router.createUrlTree(['/cash-settlements/my-drawer']);
  }
  if (perm.has('CASH_SETTLEMENT_ACKNOWLEDGE')) {
    return router.createUrlTree(['/cash-settlements/verify']);
  }
  if (perm.has('CASH_SETTLEMENT_BANK_DEPOSIT')) {
    return router.createUrlTree(['/cash-settlements/bank-deposits']);
  }
  if (perm.has('CASH_SETTLEMENT_OVERRIDE')) {
    return router.createUrlTree(['/cash-settlements/overrides']);
  }
  if (perm.has('CASH_SETTLEMENT_VIEW')) {
    return router.createUrlTree(['/cash-settlements/verify']);
  }
  return router.createUrlTree(['/dashboard']);
};

export const CASH_SETTLEMENT_ROUTES: Routes = [
  {
    path: '',
    pathMatch: 'full',
    canActivate: [cashSettlementLandingRedirect],
    children: [],
  },
  {
    path: 'my-drawer',
    canActivate: [requiresPermission('CASH_SETTLEMENT_CREATE')],
    loadComponent: () =>
      import('./pages/my-cash-drawer/my-cash-drawer.component').then(
        (m) => m.MyCashDrawerComponent
      ),
  },
  {
    path: 'verify',
    canActivate: [requiresPermission('CASH_SETTLEMENT_ACKNOWLEDGE', 'CASH_SETTLEMENT_VIEW')],
    loadComponent: () =>
      import('./pages/verify-settlements/verify-settlements.component').then(
        (m) => m.VerifySettlementsComponent
      ),
  },
  {
    path: 'bank-deposits',
    canActivate: [requiresPermission('CASH_SETTLEMENT_BANK_DEPOSIT')],
    loadComponent: () =>
      import('./pages/bank-deposits-cheques/bank-deposits-cheques.component').then(
        (m) => m.BankDepositsChequesComponent
      ),
  },
  {
    path: 'overrides',
    canActivate: [requiresPermission('CASH_SETTLEMENT_OVERRIDE')],
    loadComponent: () =>
      import('./pages/settlement-overrides/settlement-overrides.component').then(
        (m) => m.SettlementOverridesComponent
      ),
  },
];
