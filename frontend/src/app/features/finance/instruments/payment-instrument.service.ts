import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { Page } from '../finance.model';
import { BankDepositSummary } from '../cash-settlement/cash-settlement.model';
import {
  BounceInstrumentRequest,
  CancelInstrumentRequest,
  ClearInstrumentRequest,
  ClearInstrumentResponse,
  InstrumentKpiSummary,
  PaymentInstrumentSummary,
  RecordInstrumentDepositRequest,
} from './payment-instrument.model';

@Injectable({ providedIn: 'root' })
export class PaymentInstrumentService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/finance/instruments`;

  listInstruments(params: {
    search?: string;
    status?: string;
    instrumentType?: string;
    fromDate?: string;
    toDate?: string;
    mineOnly?: boolean;
    page?: number;
    size?: number;
  } = {}): Observable<Page<PaymentInstrumentSummary>> {
    let httpParams = new HttpParams()
      .set('page', String(params.page ?? 0))
      .set('size', String(params.size ?? 20));
    if (params.search?.trim()) httpParams = httpParams.set('search', params.search.trim());
    if (params.status && params.status !== 'ALL') httpParams = httpParams.set('status', params.status);
    if (params.instrumentType && params.instrumentType !== 'ALL') {
      httpParams = httpParams.set('instrumentType', params.instrumentType);
    }
    if (params.fromDate) httpParams = httpParams.set('fromDate', params.fromDate);
    if (params.toDate) httpParams = httpParams.set('toDate', params.toDate);
    if (params.mineOnly) httpParams = httpParams.set('mineOnly', 'true');
    return this.http.get<Page<PaymentInstrumentSummary>>(this.baseUrl, { params: httpParams });
  }

  getKpis(): Observable<InstrumentKpiSummary> {
    return this.http.get<InstrumentKpiSummary>(`${this.baseUrl}/kpis`);
  }

  getById(id: number): Observable<PaymentInstrumentSummary> {
    return this.http.get<PaymentInstrumentSummary>(`${this.baseUrl}/${id}`);
  }

  getStudentInstruments(studentId: number): Observable<PaymentInstrumentSummary[]> {
    return this.http.get<PaymentInstrumentSummary[]>(`${this.baseUrl}/student/${studentId}`);
  }

  recordDeposit(req: RecordInstrumentDepositRequest): Observable<BankDepositSummary> {
    return this.http.post<BankDepositSummary>(`${this.baseUrl}/bank-deposits`, req);
  }

  clearInstrument(id: number, req: ClearInstrumentRequest): Observable<ClearInstrumentResponse> {
    return this.http.post<ClearInstrumentResponse>(`${this.baseUrl}/${id}/clear`, req);
  }

  bounceInstrument(id: number, req: BounceInstrumentRequest): Observable<PaymentInstrumentSummary> {
    return this.http.post<PaymentInstrumentSummary>(`${this.baseUrl}/${id}/bounce`, req);
  }

  cancelInstrument(id: number, req: CancelInstrumentRequest): Observable<PaymentInstrumentSummary> {
    return this.http.post<PaymentInstrumentSummary>(`${this.baseUrl}/${id}/cancel`, req);
  }
}
