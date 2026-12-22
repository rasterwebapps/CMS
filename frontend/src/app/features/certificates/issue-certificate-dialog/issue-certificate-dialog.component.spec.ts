import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, Subject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { IssueCertificateDialogComponent } from './issue-certificate-dialog.component';
import { CertificateService } from '../certificate.service';
import { PermissionService } from '../../../core/permissions/permission.service';
import { ToastService } from '../../../core/toast/toast.service';
import { GraduatedStudentOption, PageResponse } from '../certificate.model';

describe('IssueCertificateDialogComponent', () => {
  let fixture: ComponentFixture<IssueCertificateDialogComponent>;
  let certService: {
    searchGraduatedStudents: ReturnType<typeof vi.fn>;
    checkEligibility: ReturnType<typeof vi.fn>;
    issue: ReturnType<typeof vi.fn>;
    requestClearanceOverride: ReturnType<typeof vi.fn>;
  };

  const samplePage: PageResponse<GraduatedStudentOption> = {
    content: [
      {
        id: 1,
        firstName: 'Abarna',
        lastName: 'E',
        admissionNumber: 'ADM001',
        rollNumber: '959662021002',
        universityRegistrationNumber: 'REG001',
        programName: 'Bachelor',
        courseName: 'B.Sc Nursing',
        cohortName: '2022 Batch',
        academicYearName: '2025-2026',
        status: 'GRADUATED',
        leavingDate: '2026-05-30',
      },
    ],
    totalElements: 42,
    totalPages: 3,
    size: 15,
    number: 0,
  };

  beforeEach(async () => {
    vi.useFakeTimers();
    certService = {
      searchGraduatedStudents: vi.fn(() => of(samplePage)),
      checkEligibility: vi.fn(),
      issue: vi.fn(),
      requestClearanceOverride: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [IssueCertificateDialogComponent],
      providers: [
        { provide: CertificateService, useValue: certService },
        { provide: PermissionService, useValue: { has: vi.fn(() => true) } },
        { provide: ToastService, useValue: { success: vi.fn(), error: vi.fn() } },
      ],
    }).compileComponents();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  function createDialog(type: 'TRANSFER_CERTIFICATE' | 'COURSE_COMPLETION_CERTIFICATE'): IssueCertificateDialogComponent {
    fixture = TestBed.createComponent(IssueCertificateDialogComponent);
    fixture.componentRef.setInput('certificateType', type);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('loads recently exited students (recentOnly=true, page=0, size=15) onInit for Issue TC', () => {
    createDialog('TRANSFER_CERTIFICATE');

    expect(certService.searchGraduatedStudents).toHaveBeenCalledTimes(1);
    expect(certService.searchGraduatedStudents).toHaveBeenCalledWith(
      expect.objectContaining({
        certificateType: 'TRANSFER_CERTIFICATE',
        recentOnly: true,
        recentDays: 180,
        excludeAlreadyIssued: true,
        page: 0,
        size: 15,
      })
    );
  });

  it('loads recently graduated students (recentOnly=true, page=0, size=15) onInit for Issue CCC', () => {
    createDialog('COURSE_COMPLETION_CERTIFICATE');

    expect(certService.searchGraduatedStudents).toHaveBeenCalledWith(
      expect.objectContaining({
        certificateType: 'COURSE_COMPLETION_CERTIFICATE',
        recentOnly: true,
        excludeAlreadyIssued: true,
        page: 0,
        size: 15,
      })
    );
  });

  it('auto-widens to All Eligible and resets page when a specific Academic Year is chosen', () => {
    const comp = createDialog('TRANSFER_CERTIFICATE');
    (comp as unknown as { onAcademicYearChange: (v: number | null) => void }).onAcademicYearChange(2021);

    expect(certService.searchGraduatedStudents).toHaveBeenLastCalledWith(
      expect.objectContaining({
        academicYearId: 2021,
        recentOnly: false,
        page: 0,
      })
    );
  });

  it('requests the requested page and pageSize on pagination change', () => {
    const comp = createDialog('COURSE_COMPLETION_CERTIFICATE');
    (comp as unknown as { onPageChange: (e: { pageIndex: number; pageSize: number; length: number }) => void })
      .onPageChange({ pageIndex: 2, pageSize: 25, length: 42 });

    expect(certService.searchGraduatedStudents).toHaveBeenLastCalledWith(
      expect.objectContaining({
        page: 2,
        size: 25,
      })
    );
  });

  it('cancels pending search debounce on close so no post-close HTTP request fires', () => {
    const comp = createDialog('TRANSFER_CERTIFICATE');
    certService.searchGraduatedStudents.mockClear();

    (comp as unknown as { studentSearchTerm: string; onSearchInput: () => void }).studentSearchTerm = 'Abarna';
    (comp as unknown as { onSearchInput: () => void }).onSearchInput();
    (comp as unknown as { close: () => void }).close();

    vi.advanceTimersByTime(500);
    expect(certService.searchGraduatedStudents).not.toHaveBeenCalled();
  });

  it('unsubscribes in-flight student search on destroy (no memory leak)', () => {
    const pending$ = new Subject<PageResponse<GraduatedStudentOption>>();
    certService.searchGraduatedStudents.mockReturnValue(pending$.asObservable());

    createDialog('TRANSFER_CERTIFICATE');
    expect(pending$.observed).toBe(true);

    fixture.destroy();
    expect(pending$.observed).toBe(false);
  });

  it('does not close when clicking outside on the backdrop or pressing Escape', () => {
    const comp = createDialog('TRANSFER_CERTIFICATE');
    const closedSpy = vi.fn();
    comp.closed.subscribe(closedSpy);

    const backdrop = fixture.nativeElement.querySelector('.icd-backdrop') as HTMLElement;
    backdrop.click();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));

    expect(closedSpy).not.toHaveBeenCalled();
  });

  it('closes via the header Close (X) button and renders no redundant Cancel button', () => {
    const comp = createDialog('TRANSFER_CERTIFICATE');
    const closedSpy = vi.fn();
    comp.closed.subscribe(closedSpy);

    const closeBtn = fixture.nativeElement.querySelector('button[aria-label="Close"]') as HTMLButtonElement;
    expect(closeBtn).toBeTruthy();
    expect(closeBtn.getAttribute('title')).toBe('Close');
    closeBtn.click();
    expect(closedSpy).toHaveBeenCalledTimes(1);

    const allButtons = Array.from(
      fixture.nativeElement.querySelectorAll('button')
    ) as HTMLButtonElement[];
    const cancelBtn = allButtons.find(btn => btn.textContent?.trim() === 'Cancel');
    expect(cancelBtn).toBeUndefined();
    expect(fixture.nativeElement.querySelector('.icd-footer')).toBeNull();
  });

  it('renders two-line student details including Roll No, Admn, Reg, AY, Program, Course, Cohort, and Left date', () => {
    createDialog('TRANSFER_CERTIFICATE');

    const searchInput = fixture.nativeElement.querySelector('#icd-search') as HTMLInputElement;
    expect(searchInput.placeholder).toContain('Roll No');

    const line1 = fixture.nativeElement.querySelector('.icd-student-line-1') as HTMLElement;
    const line2 = fixture.nativeElement.querySelector('.icd-student-line-2') as HTMLElement;
    expect(line1).toBeTruthy();
    expect(line2).toBeTruthy();

    expect(line1.textContent).toContain('Abarna E');
    expect(line1.textContent).toContain('959662021002');
    expect(line1.textContent).toContain('ADM001');
    expect(line1.textContent).toContain('REG001');

    expect(line2.textContent).toContain('2025-2026');
    expect(line2.textContent).toContain('Bachelor');
    expect(line2.textContent).toContain('B.Sc Nursing');
    expect(line2.textContent).toContain('2022 Batch');
    expect(line2.textContent).toContain('30/05/2026');
  });

  it('hides certificate details form when student already has an active certificate', () => {
    certService.checkEligibility.mockReturnValue(
      of({
        studentId: 1,
        studentName: 'VIKNESH P',
        admissionNumber: 'ADM001',
        universityRegistrationNumber: '650022607056',
        studentStatus: 'GRADUATED',
        graduationVerification: 'SYSTEM_VERIFIED',
        courseName: 'B.Sc Nursing',
        courseCode: 'B.Sc.(N)',
        cohortName: '2022 Batch',
        certificateType: 'TRANSFER_CERTIFICATE',
        eligibleToIssueDirectly: false,
        profileComplete: true,
        profileIssues: [],
        clearance: {
          cleared: true,
          semesterFeeUnpaid: 0,
          unpaidPenalty: 0,
          feeDemandOutstanding: 0,
          pendingInstrumentAmount: 0,
          pendingInstrumentCount: 0,
          activeLibraryIssueCount: 0,
          pendingLibraryFine: 0,
          activeHostelAllocation: false,
          unreturnedOriginalDocumentCount: 0,
          blockers: [],
          items: [],
        },
        defaultCourseStartDate: '2022-03-21',
        courseStartDateSource: 'TERM_1_START',
        defaultDateOfLeaving: '2026-03-31',
        dateOfLeavingSource: 'STUDENT_LEAVING_DATE',
        defaultIssueDate: '2026-03-31',
        previewCertificateNumber: 'SKSCON/B.Sc.(N)/TC-2026/650022607056',
        activeCertificateId: 99,
        activeCertificateNumber: 'SKSCON/B.Sc.(N)/TC-2026/650022607056',
        hasPendingApprovalRequest: false,
        pendingApprovalRequestId: null,
        siblingSyncWarning: null,
      })
    );

    const comp = createDialog('TRANSFER_CERTIFICATE');
    (comp as unknown as { selectStudent: (s: GraduatedStudentOption) => void }).selectStudent(samplePage.content[0]);
    fixture.detectChanges();

    const alertText = fixture.nativeElement.textContent as string;
    expect(alertText).toContain('SKSCON/B.Sc.(N)/TC-2026/650022607056');
    expect(fixture.nativeElement.querySelector('#icd-start')).toBeNull();
    expect(fixture.nativeElement.querySelector('#icd-leaving')).toBeNull();
  });

  it('renders calendar trigger buttons for all 3 date fields in Issue Certificate Dialog', () => {
    certService.checkEligibility.mockReturnValue(
      of({
        studentId: 1,
        studentName: 'Abarna E',
        admissionNumber: 'ADM001',
        universityRegistrationNumber: 'REG001',
        studentStatus: 'GRADUATED',
        graduationVerification: 'SYSTEM_VERIFIED',
        courseName: 'B.Sc Nursing',
        courseCode: 'B.Sc.(N)',
        cohortName: '2022 Batch',
        certificateType: 'TRANSFER_CERTIFICATE',
        eligibleToIssueDirectly: true,
        profileComplete: true,
        profileIssues: [],
        clearance: {
          cleared: true,
          semesterFeeUnpaid: 0,
          unpaidPenalty: 0,
          feeDemandOutstanding: 0,
          pendingInstrumentAmount: 0,
          pendingInstrumentCount: 0,
          activeLibraryIssueCount: 0,
          pendingLibraryFine: 0,
          activeHostelAllocation: false,
          unreturnedOriginalDocumentCount: 0,
          blockers: [],
          items: [],
        },
        defaultCourseStartDate: '2022-03-21',
        courseStartDateSource: 'TERM_1_START',
        defaultDateOfLeaving: '2026-03-31',
        dateOfLeavingSource: 'STUDENT_LEAVING_DATE',
        defaultIssueDate: '2026-03-31',
        previewCertificateNumber: 'SKSCON/B.Sc.(N)/TC-2026/REG001',
        activeCertificateId: null,
        activeCertificateNumber: null,
        hasPendingApprovalRequest: false,
        pendingApprovalRequestId: null,
        siblingSyncWarning: null,
      })
    );

    const comp = createDialog('TRANSFER_CERTIFICATE');
    (comp as unknown as { selectStudent: (s: GraduatedStudentOption) => void }).selectStudent(samplePage.content[0]);
    fixture.detectChanges();

    const triggers = fixture.nativeElement.querySelectorAll('cms-date-input button[type="button"][aria-label="Open calendar"]');
    expect(triggers.length).toBe(3);
    expect(fixture.nativeElement.querySelector('#icd-start')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('#icd-leaving')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('#icd-issue-date')).not.toBeNull();
  });
});
