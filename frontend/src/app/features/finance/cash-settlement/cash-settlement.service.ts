import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  ActiveOverrideInfo,
  BankDepositSummary,
  CollectorStatusResponse,
  CollectorUnsettledSummary,
  DrawerHandover,
  EligibleReceiver,
  OverrideConfig,
  SettlementBatchDetail,
  SettlementBatchSummary,
  SettlementInstrument,
} from './cash-settlement.model';

@Injectable({ providedIn: 'root' })
export class CashSettlementService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/finance/cash-settlements`;

  getMyStatus(): Observable<CollectorStatusResponse> {
    return this.http.get<CollectorStatusResponse>(`${this.baseUrl}/my-status`);
  }

  getUnsettledCollectors(): Observable<CollectorUnsettledSummary[]> {
    return this.http.get<CollectorUnsettledSummary[]>(`${this.baseUrl}/collectors/unsettled`);
  }

  listBatches(opts?: { mineOnly?: boolean; status?: string }): Observable<SettlementBatchSummary[]> {
    let params = new HttpParams();
    if (opts?.mineOnly) params = params.set('mineOnly', 'true');
    if (opts?.status) params = params.set('status', opts.status);
    return this.http.get<SettlementBatchSummary[]>(`${this.baseUrl}/batches`, { params });
  }

  getBatchDetail(id: number): Observable<SettlementBatchDetail> {
    return this.http.get<SettlementBatchDetail>(`${this.baseUrl}/batches/${id}`);
  }

  createBatch(payload: {
    handoverMode: 'DIRECT_ACCOUNTS' | 'COURIER_RUNNER';
    collectionLocation?: string;
    pouchSealNumber?: string;
    courierName?: string;
    courierRole?: string;
    courierPhone?: string;
    denominations?: Record<number, number>;
  }): Observable<SettlementBatchDetail> {
    return this.http.post<SettlementBatchDetail>(`${this.baseUrl}/batches`, payload);
  }

  recordCourierPickup(batchId: number, payload: {
    courierName: string;
    courierRole: string;
    courierPhone?: string;
    pouchSealNumber?: string;
    otp?: string;
  }): Observable<SettlementBatchDetail> {
    return this.http.post<SettlementBatchDetail>(`${this.baseUrl}/batches/${batchId}/courier-pickup`, payload);
  }

  acknowledgeBatch(batchId: number, payload: {
    verifiedDenominations?: Record<number, number>;
    remarks?: string;
  }): Observable<SettlementBatchDetail> {
    return this.http.post<SettlementBatchDetail>(`${this.baseUrl}/batches/${batchId}/acknowledge`, payload);
  }

  rejectBatch(batchId: number, rejectionReason: string): Observable<SettlementBatchDetail> {
    return this.http.post<SettlementBatchDetail>(`${this.baseUrl}/batches/${batchId}/reject`, { rejectionReason });
  }

  listBankDeposits(): Observable<BankDepositSummary[]> {
    return this.http.get<BankDepositSummary[]>(`${this.baseUrl}/bank-deposits`);
  }

  recordBankDeposit(payload: {
    settlementBatchIds: number[];
    bankName: string;
    bankAccountNumber: string;
    depositDate: string;
    depositMode: string;
    challanNumber: string;
    utrReference?: string;
    counterfoilUrl?: string;
    remarks?: string;
  }): Observable<BankDepositSummary> {
    return this.http.post<BankDepositSummary>(`${this.baseUrl}/bank-deposits`, payload);
  }

  recordInstrumentBankDeposit(payload: {
    instrumentIds: number[];
    bankName: string;
    bankAccountNumber: string;
    depositDate: string;
    depositMode: string;
    challanNumber: string;
    utrReference?: string;
    counterfoilUrl?: string;
    remarks?: string;
  }): Observable<BankDepositSummary> {
    return this.http.post<BankDepositSummary>(`${this.baseUrl}/bank-deposits/instruments`, payload);
  }

  searchInstruments(search?: string, status?: string, mineOnly?: boolean): Observable<SettlementInstrument[]> {
    let params = new HttpParams();
    if (search) params = params.set('search', search);
    if (status) params = params.set('status', status);
    if (mineOnly) params = params.set('mineOnly', 'true');
    return this.http.get<SettlementInstrument[]>(`${this.baseUrl}/instruments`, { params });
  }

  markInstrumentCleared(id: number, bankValueDate: string, remarks?: string): Observable<SettlementInstrument> {
    return this.http.post<SettlementInstrument>(`${this.baseUrl}/instruments/${id}/clear`, { bankValueDate, remarks });
  }

  markInstrumentBounced(id: number, payload: {
    bounceReasonCode: string;
    bankReturnMemoRef: string;
    bounceRemarks: string;
  }): Observable<SettlementInstrument> {
    return this.http.post<SettlementInstrument>(`${this.baseUrl}/instruments/${id}/bounce`, payload);
  }

  getEligibleReceivers(): Observable<EligibleReceiver[]> {
    return this.http.get<EligibleReceiver[]>(`${this.baseUrl}/handovers/eligible-receivers`);
  }

  getMyHandovers(): Observable<DrawerHandover[]> {
    return this.http.get<DrawerHandover[]>(`${this.baseUrl}/handovers/mine`);
  }

  initiateHandover(payload: {
    toUserId: number;
    denominations?: Record<number, number>;
    handoverReason: string;
  }): Observable<DrawerHandover> {
    return this.http.post<DrawerHandover>(`${this.baseUrl}/handovers`, payload);
  }

  acceptHandover(id: number, remarks?: string): Observable<DrawerHandover> {
    return this.http.post<DrawerHandover>(`${this.baseUrl}/handovers/${id}/accept`, { remarks });
  }

  rejectHandover(id: number, remarks?: string): Observable<DrawerHandover> {
    return this.http.post<DrawerHandover>(`${this.baseUrl}/handovers/${id}/reject`, { remarks });
  }

  cancelHandover(id: number, remarks?: string): Observable<DrawerHandover> {
    return this.http.post<DrawerHandover>(`${this.baseUrl}/handovers/${id}/cancel`, { remarks });
  }

  getOverrideConfig(): Observable<OverrideConfig> {
    return this.http.get<OverrideConfig>(`${this.baseUrl}/override-config`);
  }

  listOverrides(): Observable<ActiveOverrideInfo[]> {
    return this.http.get<ActiveOverrideInfo[]>(`${this.baseUrl}/overrides`);
  }

  grantOverride(payload: {
    collectorUserId: number;
    reasonCode: string;
    reasonRemarks: string;
  }): Observable<ActiveOverrideInfo> {
    return this.http.post<ActiveOverrideInfo>(`${this.baseUrl}/overrides`, payload);
  }

  revokeOverride(id: number, reason: string): Observable<ActiveOverrideInfo> {
    return this.http.post<ActiveOverrideInfo>(`${this.baseUrl}/overrides/${id}/revoke`, { reason });
  }
}
