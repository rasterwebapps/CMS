import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments';
import {
  CertificateApprovalRequestResponse,
  CertificateApprovalRequestType,
  CertificateApprovalStatus,
  CertificateBulkIssueRequest,
  CertificateBulkIssueResponse,
  CertificateBulkPreviewRow,
  CertificateEligibilityResponse,
  CertificateIssueRequest,
  CertificateReissueRequest,
  CertificateResponse,
  CertificateStatus,
  CertificateSummaryStats,
  CertificateType,
  CohortOption,
  GraduatedStudentOption,
  PageResponse,
} from './certificate.model';

@Injectable({ providedIn: 'root' })
export class CertificateService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/certificates`;

  getSummary(): Observable<CertificateSummaryStats> {
    return this.http.get<CertificateSummaryStats>(`${this.base}/summary`);
  }

  getPage(opts: {
    search?: string;
    certificateType?: CertificateType | '';
    status?: CertificateStatus | '';
    courseId?: number | null;
    cohortId?: number | null;
    page?: number;
    size?: number;
    sort?: string;
  }): Observable<PageResponse<CertificateResponse>> {
    let params = new HttpParams()
      .set('page', String(opts.page ?? 0))
      .set('size', String(opts.size ?? 20))
      .set('sort', opts.sort ?? 'issuedAt,desc');
    if (opts.search?.trim()) params = params.set('search', opts.search.trim());
    if (opts.certificateType) params = params.set('certificateType', opts.certificateType);
    if (opts.status) params = params.set('status', opts.status);
    if (opts.courseId) params = params.set('courseId', String(opts.courseId));
    if (opts.cohortId) params = params.set('cohortId', String(opts.cohortId));
    return this.http.get<PageResponse<CertificateResponse>>(this.base, { params });
  }

  checkEligibility(studentId: number, certificateType: CertificateType): Observable<CertificateEligibilityResponse> {
    const params = new HttpParams()
      .set('studentId', String(studentId))
      .set('certificateType', certificateType);
    return this.http.get<CertificateEligibilityResponse>(`${this.base}/eligibility`, { params });
  }

  getVersionHistory(studentId: number, certificateType: CertificateType): Observable<CertificateResponse[]> {
    const params = new HttpParams()
      .set('studentId', String(studentId))
      .set('certificateType', certificateType);
    return this.http.get<CertificateResponse[]>(`${this.base}/history`, { params });
  }

  issue(request: CertificateIssueRequest): Observable<CertificateResponse> {
    return this.http.post<CertificateResponse>(`${this.base}/issue`, request);
  }

  reissueDirect(targetCertId: number, request: CertificateReissueRequest): Observable<CertificateResponse> {
    return this.http.post<CertificateResponse>(`${this.base}/${targetCertId}/reissue`, request);
  }

  cancel(id: number, reason: string): Observable<CertificateResponse> {
    return this.http.post<CertificateResponse>(`${this.base}/${id}/cancel`, { reason });
  }

  previewPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.base}/${id}/preview`, { responseType: 'blob' });
  }

  batchPreview(certificateIds: number[]): Observable<Blob> {
    return this.http.post(`${this.base}/batch-preview`, { certificateIds }, { responseType: 'blob' });
  }

  downloadPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.base}/${id}/download`, { responseType: 'blob' });
  }

  batchPrint(certificateIds: number[]): Observable<Blob> {
    return this.http.post(`${this.base}/batch-print`, { certificateIds }, { responseType: 'blob' });
  }

  getBulkPreview(
    cohortId: number,
    certificateType: CertificateType,
    dateOfLeaving?: string
  ): Observable<CertificateBulkPreviewRow[]> {
    let params = new HttpParams()
      .set('cohortId', String(cohortId))
      .set('certificateType', certificateType);
    if (dateOfLeaving) params = params.set('dateOfLeaving', dateOfLeaving);
    return this.http.get<CertificateBulkPreviewRow[]>(`${this.base}/bulk-preview`, { params });
  }

  bulkIssue(request: CertificateBulkIssueRequest): Observable<CertificateBulkIssueResponse> {
    return this.http.post<CertificateBulkIssueResponse>(`${this.base}/bulk-issue`, request);
  }

  // ── Approvals (Maker-Checker) ─────────────────────────────────────────────

  getApprovalsPage(opts: {
    status?: CertificateApprovalStatus | '';
    requestType?: CertificateApprovalRequestType | '';
    page?: number;
    size?: number;
  }): Observable<PageResponse<CertificateApprovalRequestResponse>> {
    let params = new HttpParams()
      .set('page', String(opts.page ?? 0))
      .set('size', String(opts.size ?? 20))
      .set('sort', 'requestedAt,desc');
    if (opts.status) params = params.set('status', opts.status);
    if (opts.requestType) params = params.set('requestType', opts.requestType);
    return this.http.get<PageResponse<CertificateApprovalRequestResponse>>(`${this.base}/approvals`, { params });
  }

  requestClearanceOverride(request: CertificateIssueRequest): Observable<CertificateApprovalRequestResponse> {
    return this.http.post<CertificateApprovalRequestResponse>(`${this.base}/approvals/clearance-override`, request);
  }

  requestEditedReissue(targetCertId: number, request: CertificateReissueRequest): Observable<CertificateApprovalRequestResponse> {
    return this.http.post<CertificateApprovalRequestResponse>(`${this.base}/approvals/reissue/${targetCertId}`, request);
  }

  approveRequest(
    requestId: number,
    remarks: string | null,
    acknowledgeDuesIncrease: boolean
  ): Observable<CertificateApprovalRequestResponse> {
    return this.http.post<CertificateApprovalRequestResponse>(`${this.base}/approvals/${requestId}/approve`, {
      remarks,
      acknowledgeDuesIncrease,
    });
  }

  rejectRequest(requestId: number, reason: string): Observable<CertificateApprovalRequestResponse> {
    return this.http.post<CertificateApprovalRequestResponse>(`${this.base}/approvals/${requestId}/reject`, { reason });
  }

  withdrawRequest(requestId: number): Observable<CertificateApprovalRequestResponse> {
    return this.http.post<CertificateApprovalRequestResponse>(`${this.base}/approvals/${requestId}/withdraw`, {});
  }

  // ── Export ────────────────────────────────────────────────────────────────

  exportRegister(opts: {
    format: 'excel' | 'pdf';
    search?: string;
    certificateType?: CertificateType | '';
    status?: CertificateStatus | '';
    courseId?: number | null;
    cohortId?: number | null;
  }): Observable<Blob> {
    let params = new HttpParams().set('format', opts.format);
    if (opts.search?.trim()) params = params.set('search', opts.search.trim());
    if (opts.certificateType) params = params.set('certificateType', opts.certificateType);
    if (opts.status) params = params.set('status', opts.status);
    if (opts.courseId) params = params.set('courseId', String(opts.courseId));
    if (opts.cohortId) params = params.set('cohortId', String(opts.cohortId));
    return this.http.get(`${this.base}/export`, { params, responseType: 'blob' });
  }

  // ── Lookups for Issue & Bulk Issue ────────────────────────────────────────

  searchGraduatedStudents(opts: {
    search?: string;
    academicYearId?: number | null;
    programId?: number | null;
    courseId?: number | null;
    certificateType?: CertificateType;
    studentStatus?: string | null;
    recentOnly?: boolean;
    recentDays?: number;
    excludeAlreadyIssued?: boolean;
    page?: number;
    size?: number;
    sort?: string;
  }): Observable<PageResponse<GraduatedStudentOption>> {
    let params = new HttpParams()
      .set('page', String(opts.page ?? 0))
      .set('size', String(opts.size ?? 15));
    if (opts.sort) params = params.set('sort', opts.sort);
    if (opts.search?.trim()) params = params.set('search', opts.search.trim());
    if (opts.academicYearId != null) params = params.set('academicYearId', String(opts.academicYearId));
    if (opts.programId != null) params = params.set('programId', String(opts.programId));
    if (opts.courseId != null) params = params.set('courseId', String(opts.courseId));
    if (opts.certificateType) params = params.set('certificateType', opts.certificateType);
    if (opts.studentStatus) params = params.set('studentStatus', opts.studentStatus);
    if (opts.recentOnly !== undefined) params = params.set('recentOnly', String(opts.recentOnly));
    if (opts.recentDays != null) params = params.set('recentDays', String(opts.recentDays));
    if (opts.excludeAlreadyIssued !== undefined) {
      params = params.set('excludeAlreadyIssued', String(opts.excludeAlreadyIssued));
    }
    return this.http.get<PageResponse<GraduatedStudentOption>>(`${this.base}/eligible-students`, { params });
  }

  getCohorts(): Observable<CohortOption[]> {
    return this.http.get<CohortOption[]>(`${environment.apiUrl}/cohorts`);
  }

  triggerBlobDownload(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 5000);
  }
}
