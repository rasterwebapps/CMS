import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, Subject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { CertificateListComponent } from './certificate-list.component';
import { CertificateService } from '../certificate.service';
import { AcademicYearService } from '../../academic-year/academic-year.service';
import { ProgramService } from '../../program/program.service';
import { CourseService } from '../../course/course.service';
import { AuthService } from '../../../core/auth/auth.service';
import { PermissionService } from '../../../core/permissions/permission.service';
import { ToastService } from '../../../core/toast/toast.service';
import { CertificateResponse, PageResponse } from '../certificate.model';

describe('CertificateListComponent', () => {
  let fixture: ComponentFixture<CertificateListComponent>;
  let certService: {
    getSummary: ReturnType<typeof vi.fn>;
    getPage: ReturnType<typeof vi.fn>;
    getCohorts: ReturnType<typeof vi.fn>;
    getApprovalsPage: ReturnType<typeof vi.fn>;
    searchGraduatedStudents: ReturnType<typeof vi.fn>;
    previewPdf: ReturnType<typeof vi.fn>;
  };

  let permHas: ReturnType<typeof vi.fn>;
  let currentUsername: string;

  const emptyPage: PageResponse<CertificateResponse> = {
    content: [],
    totalElements: 0,
    totalPages: 0,
    size: 20,
    number: 0,
  };

  beforeEach(async () => {
    vi.useFakeTimers();
    certService = {
      getSummary: vi.fn(() =>
        of({
          activeTransferCertificates: 2,
          activeCourseCompletionCertificates: 1,
          pendingApprovalRequests: 0,
          supersededOrCancelledCount: 0,
        })
      ),
      getPage: vi.fn(() => of(emptyPage)),
      getCohorts: vi.fn(() => of([])),
      getApprovalsPage: vi.fn(() => of({ content: [], totalElements: 35, totalPages: 2, size: 20, number: 0 })),
      searchGraduatedStudents: vi.fn(() => of({ content: [], totalElements: 0, totalPages: 0, size: 15, number: 0 })),
      previewPdf: vi.fn(() => of(new Blob(['%PDF'], { type: 'application/pdf' }))),
    };

    permHas = vi.fn(() => true);
    currentUsername = 'registrar';

    await TestBed.configureTestingModule({
      imports: [CertificateListComponent],
      providers: [
        { provide: CertificateService, useValue: certService },
        { provide: AcademicYearService, useValue: { getAllAcademicYears: vi.fn(() => of([])) } },
        { provide: ProgramService, useValue: { getAll: vi.fn(() => of([])) } },
        { provide: CourseService, useValue: { getAll: vi.fn(() => of([])) } },
        { provide: AuthService, useValue: { username: () => currentUsername } },
        { provide: PermissionService, useValue: { has: permHas } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(CertificateListComponent);
    fixture.detectChanges();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('opens independent Issue TC and Issue CCC dialogs with their respective certificate types', () => {
    const comp = fixture.componentInstance as unknown as {
      openIssueDialog: (t: 'TRANSFER_CERTIFICATE' | 'COURSE_COMPLETION_CERTIFICATE') => void;
      activeIssueDialogType: () => string | null;
      closeIssueDialog: () => void;
    };

    comp.openIssueDialog('TRANSFER_CERTIFICATE');
    expect(comp.activeIssueDialogType()).toBe('TRANSFER_CERTIFICATE');

    comp.closeIssueDialog();
    expect(comp.activeIssueDialogType()).toBeNull();

    comp.openIssueDialog('COURSE_COMPLETION_CERTIFICATE');
    expect(comp.activeIssueDialogType()).toBe('COURSE_COMPLETION_CERTIFICATE');
  });

  it('paginates Pending Approvals and resets page index to 0 on status filter change', () => {
    const comp = fixture.componentInstance as unknown as {
      onApprovalsPageChange: (e: { pageIndex: number; pageSize: number; length: number }) => void;
      onApprovalsFilterChange: () => void;
    };

    comp.onApprovalsPageChange({ pageIndex: 1, pageSize: 10, length: 35 });
    expect(certService.getApprovalsPage).toHaveBeenLastCalledWith(
      expect.objectContaining({ page: 1, size: 10 })
    );

    comp.onApprovalsFilterChange();
    expect(certService.getApprovalsPage).toHaveBeenLastCalledWith(
      expect.objectContaining({ page: 0, size: 10 })
    );
  });

  it('debounces Register search input and unsubscribes active register call on destroy', () => {
    certService.getPage.mockClear();
    const pending$ = new Subject<PageResponse<CertificateResponse>>();
    certService.getPage.mockReturnValue(pending$.asObservable());

    const comp = fixture.componentInstance as unknown as {
      searchQuery: string;
      onRegisterSearchInput: () => void;
    };
    comp.searchQuery = 'SKS';
    comp.onRegisterSearchInput();

    // Not fired before 250ms debounce
    expect(certService.getPage).not.toHaveBeenCalled();

    vi.advanceTimersByTime(250);
    expect(certService.getPage).toHaveBeenCalledTimes(1);
    expect(pending$.observed).toBe(true);

    fixture.destroy();
    expect(pending$.observed).toBe(false);
  });

  it('requires dateOverrideReason in re-issue modal when dates are modified', () => {
    const comp = fixture.componentInstance as unknown as {
      openReissueModal: (c: CertificateResponse) => void;
      reissueLeavingDate: string;
      reissueReason: string;
      reissueDateOverrideReason: string;
      canSubmitReissue: () => boolean;
    };

    comp.openReissueModal({
      id: 1,
      studentId: 10,
      studentName: 'VIKNESH P',
      admissionNumber: 'ADM1',
      universityRegistrationNumber: '650022607056',
      courseName: 'B.Sc Nursing',
      cohortName: '2022',
      certificateType: 'TRANSFER_CERTIFICATE',
      certificateNumber: 'SKSCON/B.Sc.(N)/TC-2026/650022607056',
      version: 1,
      status: 'ISSUED',
      previousCertificateId: null,
      courseStartDate: '2022-03-21',
      courseStartDateSource: 'TERM_1_START',
      dateOfLeaving: '2026-03-31',
      issueDate: '2026-03-31',
      conductAndCharacter: 'GOOD',
      reasonForLeaving: 'COURSE COMPLETED',
      promotionQualification: 'REFER THE MARK STATEMENT',
      dateOverridden: false,
      dateOverrideReason: null,
      dateOverriddenBy: null,
      clearancePassed: true,
      clearanceOverrideReason: null,
      clearanceRequestedBy: null,
      clearanceApprovedBy: null,
      reissueReason: null,
      reissueRequestedBy: null,
      reissueApprovedBy: null,
      firstPrintedBy: null,
      firstPrintedAt: null,
      reprintCount: 0,
      lastReprintedBy: null,
      lastReprintedAt: null,
      issuedBy: 'registrar',
      issuedAt: '2026-03-31T10:00:00Z',
      supersededBy: null,
      supersededAt: null,
      cancelledBy: null,
      cancelledAt: null,
      cancellationReason: null,
    });

    comp.reissueReason = 'Correction';
    expect(comp.canSubmitReissue()).toBe(true);

    // Changing leaving date without dateOverrideReason must block submit
    comp.reissueLeavingDate = '2026-04-15';
    expect(comp.canSubmitReissue()).toBe(false);

    comp.reissueDateOverrideReason = 'Approved corrected leaving date';
    expect(comp.canSubmitReissue()).toBe(true);
  });

  it('restricts Withdraw button to requester or admin approvers', () => {
    permHas.mockImplementation((code: string) => code === 'CERTIFICATE_VIEW' || code === 'CERTIFICATE_ISSUE');
    currentUsername = 'clerk_a';
    const comp = fixture.componentInstance as unknown as {
      canWithdrawItem: (req: { status: string; requestedBy: string }) => boolean;
    };

    expect(comp.canWithdrawItem({ status: 'PENDING', requestedBy: 'clerk_a' })).toBe(true);
    expect(comp.canWithdrawItem({ status: 'PENDING', requestedBy: 'clerk_b' })).toBe(false);
  });

  it('renders calendar trigger buttons for Bulk Issue datepickers', () => {
    const comp = fixture.componentInstance as unknown as {
      switchTab: (tab: 'register' | 'approvals' | 'bulk') => void;
    };
    comp.switchTab('bulk');
    fixture.detectChanges();

    const triggers = fixture.nativeElement.querySelectorAll('cms-date-input button[type="button"][aria-label="Open calendar"]');
    expect(triggers.length).toBe(2);
    expect(fixture.nativeElement.querySelector('#bulk-leaving')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('#bulk-issue-date')).not.toBeNull();
  });
});
