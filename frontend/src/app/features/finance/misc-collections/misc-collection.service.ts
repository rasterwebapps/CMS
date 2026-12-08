import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  CreateCategoryRequest,
  MiscCollectionCategory,
  MiscCollectionDetail,
  MiscCollectionFilter,
  MiscCollectionKpiSummary,
  MiscCollectionSummaryItem,
  MiscPage,
  RosterMember,
  SaveMiscCollectionRequest,
  UpdateCategoryRequest,
} from './misc-collection.model';

@Injectable({ providedIn: 'root' })
export class MiscCashCollectionService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/finance/misc-collections`;

  list(filter: MiscCollectionFilter): Observable<MiscPage<MiscCollectionSummaryItem>> {
    return this.http.get<MiscPage<MiscCollectionSummaryItem>>(this.baseUrl, {
      params: this.buildParams(filter),
    });
  }

  getSummary(filter: MiscCollectionFilter): Observable<MiscCollectionKpiSummary> {
    return this.http.get<MiscCollectionKpiSummary>(`${this.baseUrl}/summary`, {
      params: this.buildParams(filter, false),
    });
  }

  getDetail(id: number): Observable<MiscCollectionDetail> {
    return this.http.get<MiscCollectionDetail>(`${this.baseUrl}/${id}`);
  }

  saveDraft(req: SaveMiscCollectionRequest): Observable<MiscCollectionDetail> {
    return this.http.post<MiscCollectionDetail>(this.baseUrl, req);
  }

  updateDraft(id: number, req: SaveMiscCollectionRequest): Observable<MiscCollectionDetail> {
    return this.http.put<MiscCollectionDetail>(`${this.baseUrl}/${id}`, req);
  }

  confirm(id: number): Observable<MiscCollectionDetail> {
    return this.http.post<MiscCollectionDetail>(`${this.baseUrl}/${id}/confirm`, {});
  }

  voidEntry(id: number, voidReason: string): Observable<MiscCollectionDetail> {
    return this.http.post<MiscCollectionDetail>(`${this.baseUrl}/${id}/void`, { voidReason });
  }

  exportCsv(filter: MiscCollectionFilter): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/export`, {
      params: this.buildParams(filter, false),
      responseType: 'blob',
    });
  }

  getStudentRoster(programId: number, semester?: number | null): Observable<RosterMember[]> {
    let params = new HttpParams().set('programId', String(programId));
    if (semester != null) {
      params = params.set('semester', String(semester));
    }
    return this.http.get<RosterMember[]>(`${this.baseUrl}/rosters/students`, { params });
  }

  getFacultyRoster(specialityId?: number | null): Observable<RosterMember[]> {
    let params = new HttpParams();
    if (specialityId != null) {
      params = params.set('specialityId', String(specialityId));
    }
    return this.http.get<RosterMember[]>(`${this.baseUrl}/rosters/faculty`, { params });
  }

  listCategories(activeOnly = false): Observable<MiscCollectionCategory[]> {
    return this.http.get<MiscCollectionCategory[]>(`${this.baseUrl}/categories`, {
      params: { activeOnly: String(activeOnly) },
    });
  }

  createCategory(req: CreateCategoryRequest): Observable<MiscCollectionCategory> {
    return this.http.post<MiscCollectionCategory>(`${this.baseUrl}/categories`, req);
  }

  updateCategory(id: number, req: UpdateCategoryRequest): Observable<MiscCollectionCategory> {
    return this.http.put<MiscCollectionCategory>(`${this.baseUrl}/categories/${id}`, req);
  }

  private buildParams(filter: MiscCollectionFilter, includePaging = true): HttpParams {
    let params = new HttpParams();
    if (filter.categoryId != null) params = params.set('categoryId', String(filter.categoryId));
    if (filter.sourceType) params = params.set('sourceType', filter.sourceType);
    if (filter.entryStatus) params = params.set('entryStatus', filter.entryStatus);
    if (filter.paymentMode) params = params.set('paymentMode', filter.paymentMode);
    if (filter.settlementStatus) params = params.set('settlementStatus', filter.settlementStatus);
    if (filter.fromDate) params = params.set('fromDate', filter.fromDate);
    if (filter.toDate) params = params.set('toDate', filter.toDate);
    if (filter.search?.trim()) params = params.set('search', filter.search.trim());
    if (includePaging) {
      params = params.set('page', String(filter.page ?? 0));
      params = params.set('size', String(filter.size ?? 20));
    }
    return params;
  }
}
