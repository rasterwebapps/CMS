import {
  Component,
  computed,
  DestroyRef,
  inject,
  input,
  OnDestroy,
  OnInit,
  output,
  signal,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, Subject, Subscription, switchMap, takeUntil, timer } from 'rxjs';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTooltipModule } from '@angular/material/tooltip';
import { CertificateService } from '../certificate.service';
import {
  CONDUCT_OPTIONS,
  PROMOTION_OPTIONS,
  REASON_OPTIONS,
  CertificateClearanceItem,
  CertificateEligibilityResponse,
  CertificateIssueRequest,
  CertificateType,
  GraduatedStudentOption,
} from '../certificate.model';
import { PermissionService } from '../../../core/permissions/permission.service';
import { ToastService } from '../../../core/toast/toast.service';
import { CmsStatusBadgeComponent } from '../../../shared/status-badge/status-badge.component';
import { CmsDateInputComponent } from '../../../shared/date-input/date-input.component';
import { AcademicYear } from '../../academic-year/academic-year.model';
import { Program } from '../../program/program.model';
import { Course } from '../../course/course.model';

@Component({
  selector: 'app-issue-certificate-dialog',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatPaginatorModule,
    MatIconModule,
    MatProgressSpinnerModule,
    MatTooltipModule,
    CmsStatusBadgeComponent,
    CmsDateInputComponent,
  ],
  templateUrl: './issue-certificate-dialog.component.html',
  styleUrl: './issue-certificate-dialog.component.scss',
})
export class IssueCertificateDialogComponent implements OnInit, OnDestroy {
  private readonly certService = inject(CertificateService);
  private readonly perm = inject(PermissionService);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly certificateType = input.required<CertificateType>();
  readonly academicYears = input<AcademicYear[]>([]);
  readonly programs = input<Program[]>([]);
  readonly allCourses = input<Course[]>([]);

  readonly closed = output<void>();
  readonly issued = output<{ asApprovalRequest: boolean }>();

  protected readonly CONDUCT_OPTIONS = CONDUCT_OPTIONS;
  protected readonly REASON_OPTIONS = REASON_OPTIONS;
  protected readonly PROMOTION_OPTIONS = PROMOTION_OPTIONS;

  protected readonly canOverrideDate = computed(() => this.perm.has('CERTIFICATE_DATE_OVERRIDE'));
  protected readonly canApproveClearance = computed(() => this.perm.has('CERTIFICATE_CLEARANCE_OVERRIDE'));

  protected readonly isTc = computed(() => this.certificateType() === 'TRANSFER_CERTIFICATE');
  protected readonly dialogTitle = computed(() =>
    this.isTc() ? 'Issue Transfer Certificate (TC)' : 'Issue Course Completion Certificate (CCC)'
  );
  protected readonly dialogSubtitle = computed(() =>
    this.isTc()
      ? 'Eligible for Graduated, Withdrawn, or Expelled students after common financial & library clearance'
      : 'Eligible for Graduated students with zero unresolved arrears after common financial & library clearance'
  );
  protected readonly recentToggleLabel = computed(() =>
    this.isTc() ? 'Recently Exited (6M)' : 'Recently Graduated (6M)'
  );
  protected readonly allToggleLabel = computed(() =>
    this.isTc() ? 'All Eligible' : 'All Graduated'
  );

  // Filters & Pagination
  protected studentSearchTerm = '';
  protected readonly recentOnly = signal(true);
  protected readonly studentStatusFilter = signal<string>('');
  protected readonly academicYearId = signal<number | null>(null);
  protected readonly programId = signal<number | null>(null);
  protected readonly courseId = signal<number | null>(null);
  protected readonly filteredCourses = computed(() => {
    const progId = this.programId();
    const list = this.allCourses();
    return progId == null ? list : list.filter(c => c.program?.id === progId);
  });

  protected readonly students = signal<GraduatedStudentOption[]>([]);
  protected readonly studentsTotal = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(15);
  protected readonly loadingStudents = signal(false);
  protected readonly studentSearchError = signal<string | null>(null);

  // Selected Student & Eligibility
  protected readonly selectedStudent = signal<GraduatedStudentOption | null>(null);
  protected readonly eligibility = signal<CertificateEligibilityResponse | null>(null);
  protected readonly loadingEligibility = signal(false);
  protected readonly submitting = signal(false);

  // Form fields
  protected courseStartDate = '';
  protected leavingDate = '';
  protected issueDate = this.todayIso();
  protected conduct = 'GOOD';
  protected reasonChoice = 'COURSE COMPLETED';
  protected customReason = '';
  protected promotionChoice = 'REFER THE MARK STATEMENT';
  protected customPromotion = '';
  protected dateOverrideReason = '';
  protected clearanceOverrideReason = '';

  private readonly searchInput$ = new Subject<void>();
  private readonly cancelSearchDebounce$ = new Subject<void>();
  private studentSearchSub: Subscription | null = null;
  private eligibilitySub: Subscription | null = null;
  private submitSub: Subscription | null = null;

  ngOnInit(): void {
    this.searchInput$
      .pipe(
        switchMap(() => timer(250).pipe(takeUntil(this.cancelSearchDebounce$))),
        switchMap(() => this.fetchStudentsObservable()),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe();

    this.searchStudents();
  }

  ngOnDestroy(): void {
    this.cancelSearchDebounce$.next();
    this.searchInput$.complete();
    this.cancelSearchDebounce$.complete();
    this.studentSearchSub?.unsubscribe();
    this.eligibilitySub?.unsubscribe();
    this.submitSub?.unsubscribe();
  }

  protected close(): void {
    this.cancelSearchDebounce$.next();
    this.studentSearchSub?.unsubscribe();
    this.eligibilitySub?.unsubscribe();
    this.submitSub?.unsubscribe();
    this.closed.emit();
  }

  protected hasActiveFilters(): boolean {
    return (
      this.academicYearId() != null ||
      this.programId() != null ||
      this.courseId() != null ||
      this.studentStatusFilter().length > 0 ||
      this.studentSearchTerm.trim().length > 0 ||
      !this.recentOnly()
    );
  }

  protected setRecentOnly(recent: boolean): void {
    if (this.recentOnly() === recent) return;
    this.recentOnly.set(recent);
    this.pageIndex.set(0);
    this.clearSelectedStudent();
    this.searchStudents();
  }

  protected onAcademicYearChange(value: number | null): void {
    this.academicYearId.set(value);
    if (value != null && this.recentOnly()) {
      this.recentOnly.set(false);
    }
    this.pageIndex.set(0);
    this.clearSelectedStudent();
    this.searchStudents();
  }

  protected onProgramChange(value: number | null): void {
    this.programId.set(value);
    const currentCourseId = this.courseId();
    if (value != null && currentCourseId != null) {
      const stillValid = this.allCourses().some(c => c.id === currentCourseId && c.program?.id === value);
      if (!stillValid) {
        this.courseId.set(null);
      }
    }
    this.pageIndex.set(0);
    this.clearSelectedStudent();
    this.searchStudents();
  }

  protected onCourseChange(value: number | null): void {
    this.courseId.set(value);
    this.pageIndex.set(0);
    this.clearSelectedStudent();
    this.searchStudents();
  }

  protected onStudentStatusFilterChange(value: string): void {
    this.studentStatusFilter.set(value || '');
    this.pageIndex.set(0);
    this.clearSelectedStudent();
    this.searchStudents();
  }

  protected onSearchInput(): void {
    if (this.studentSearchTerm.trim().length > 0 && this.recentOnly()) {
      this.recentOnly.set(false);
    }
    this.pageIndex.set(0);
    this.clearSelectedStudent();
    this.searchInput$.next();
  }

  protected onPageChange(e: PageEvent): void {
    this.pageIndex.set(e.pageIndex);
    this.pageSize.set(e.pageSize);
    this.searchStudents();
  }

  protected clearFilters(): void {
    this.academicYearId.set(null);
    this.programId.set(null);
    this.courseId.set(null);
    this.studentStatusFilter.set('');
    this.studentSearchTerm = '';
    this.recentOnly.set(true);
    this.pageIndex.set(0);
    this.clearSelectedStudent();
    this.searchStudents();
  }

  protected searchStudents(): void {
    this.cancelSearchDebounce$.next();
    this.studentSearchSub?.unsubscribe();
    this.studentSearchSub = this.fetchStudentsObservable()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe();
  }

  private fetchStudentsObservable(): Observable<unknown> {
    this.loadingStudents.set(true);
    this.studentSearchError.set(null);
    return new Observable(observer => {
      const sub = this.certService
        .searchGraduatedStudents({
          search: this.studentSearchTerm,
          academicYearId: this.academicYearId(),
          programId: this.programId(),
          courseId: this.courseId(),
          certificateType: this.certificateType(),
          studentStatus: this.isTc() && this.studentStatusFilter() ? this.studentStatusFilter() : null,
          recentOnly: this.recentOnly(),
          recentDays: 180,
          excludeAlreadyIssued: true,
          page: this.pageIndex(),
          size: this.pageSize(),
        })
        .subscribe({
          next: res => {
            const list = Array.isArray(res) ? res : (res?.content ?? []);
            this.students.set(list);
            this.studentsTotal.set(Array.isArray(res) ? list.length : (res?.totalElements ?? list.length));
            this.loadingStudents.set(false);
            observer.next(res);
            observer.complete();
          },
          error: err => {
            this.students.set([]);
            this.studentsTotal.set(0);
            this.studentSearchError.set(err?.error?.message ?? 'Failed to load eligible students.');
            this.loadingStudents.set(false);
            observer.complete();
          },
        });
      return () => sub.unsubscribe();
    });
  }

  protected selectStudent(stu: GraduatedStudentOption): void {
    this.selectedStudent.set(stu);
    this.reasonChoice = stu.status === 'GRADUATED' ? 'COURSE COMPLETED' : 'DISCONTINUED';
    this.customReason = '';
    this.promotionChoice = 'REFER THE MARK STATEMENT';
    this.customPromotion = '';
    this.refreshEligibility();
  }

  protected clearSelectedStudent(): void {
    this.eligibilitySub?.unsubscribe();
    this.selectedStudent.set(null);
    this.eligibility.set(null);
    this.loadingEligibility.set(false);
  }

  protected refreshEligibility(): void {
    const stu = this.selectedStudent();
    if (!stu) return;
    this.eligibilitySub?.unsubscribe();
    this.eligibility.set(null);
    this.loadingEligibility.set(true);
    this.eligibilitySub = this.certService
      .checkEligibility(stu.id, this.certificateType())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: el => {
          this.eligibility.set(el);
          this.courseStartDate = el.defaultCourseStartDate ?? '';
          this.leavingDate = el.defaultDateOfLeaving ?? this.todayIso();
          this.issueDate = el.defaultIssueDate ?? this.todayIso();
          this.dateOverrideReason = '';
          this.clearanceOverrideReason = '';
          this.loadingEligibility.set(false);
        },
        error: err => {
          this.toast.error(err?.error?.message ?? 'Failed to check eligibility and clearance');
          this.loadingEligibility.set(false);
        },
      });
  }

  protected clearanceItems(): CertificateClearanceItem[] {
    return this.eligibility()?.clearance?.items ?? [];
  }

  protected clearanceStatusLabel(status: CertificateClearanceItem['status']): string {
    switch (status) {
      case 'CLEARED': return 'Cleared';
      case 'PENDING': return 'Pending / Blocked';
      case 'NOT_APPLICABLE': return 'Not Applicable';
      case 'REMINDER': return 'Reminder';
      default: return status;
    }
  }

  protected isLeavingBeforeStart(): boolean {
    return !!this.courseStartDate && !!this.leavingDate && this.leavingDate < this.courseStartDate;
  }

  protected isDateEdited(): boolean {
    const el = this.eligibility();
    if (!el) return false;
    const startEdited = !!el.defaultCourseStartDate && this.courseStartDate !== el.defaultCourseStartDate;
    const leaveEdited = !!el.defaultDateOfLeaving && this.leavingDate !== el.defaultDateOfLeaving;
    return startEdited || leaveEdited;
  }

  protected canSubmit(): boolean {
    if (this.submitting()) return false;
    if (!this.courseStartDate || !this.leavingDate || !this.issueDate) return false;
    if (this.isLeavingBeforeStart()) return false;
    if (this.isDateEdited() && !this.dateOverrideReason.trim()) return false;
    if (this.isTc()) {
      if (this.reasonChoice === 'OTHER' && !this.customReason.trim()) return false;
      if (this.promotionChoice === 'OTHER' && !this.customPromotion.trim()) return false;
    }
    return true;
  }

  protected livePreviewCertNumber(): string {
    const el = this.eligibility();
    if (!el || !el.previewCertificateNumber || !/^\d{4}-/.test(this.leavingDate)) {
      return el?.previewCertificateNumber ?? '—';
    }
    const year = this.leavingDate.slice(0, 4);
    return el.previewCertificateNumber
      .replace(/-(TC|CC)-\d{4}\//, `-$1-${year}/`)
      .replace(/\/(TC|CC)-\d{4}\//, `/${this.isTc() ? 'TC' : 'CC'}-${year}/`);
  }

  protected submit(asApprovalRequest: boolean): void {
    const stu = this.selectedStudent();
    if (!stu || this.submitting()) return;

    const req: CertificateIssueRequest = {
      studentId: stu.id,
      certificateType: this.certificateType(),
      courseStartDate: this.courseStartDate,
      dateOfLeaving: this.leavingDate,
      issueDate: this.issueDate,
      conductAndCharacter: this.conduct,
      reasonForLeaving: this.resolveCustom(this.reasonChoice, this.customReason),
      promotionQualification: this.resolveCustom(this.promotionChoice, this.customPromotion),
      dateOverrideReason: this.dateOverrideReason.trim() || null,
      clearanceOverrideReason: this.clearanceOverrideReason.trim() || null,
    };

    this.submitting.set(true);
    const call$: Observable<unknown> = asApprovalRequest
      ? this.certService.requestClearanceOverride(req)
      : this.certService.issue(req);

    this.submitSub?.unsubscribe();
    this.submitSub = call$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.submitting.set(false);
        this.toast.success(
          asApprovalRequest
            ? 'Clearance override request submitted to College Admin'
            : `${this.isTc() ? 'Transfer Certificate (TC)' : 'Course Completion Certificate (CCC)'} issued and archived in MinIO`
        );
        this.issued.emit({ asApprovalRequest });
      },
      error: err => {
        this.submitting.set(false);
        this.toast.error(err?.error?.message ?? 'Operation failed');
      },
    });
  }

  protected sourceBadgeLabel(source: string | null): string {
    switch (source) {
      case 'TERM_1_START': return 'Auto: Term 1 Start';
      case 'EARLIEST_TERM_START': return 'Auto: Earliest Term Start';
      case 'COHORT_START': return 'Auto: Cohort Year Start';
      case 'ADMISSION_DATE_FALLBACK': return 'Fallback: Admission Date';
      case 'STUDENT_LEAVING_DATE': return 'Auto: Student Leaving Date';
      case 'FINAL_TERM_END': return 'Auto: Final Term End';
      case 'GRADUATION_DECISION_DATE': return 'Auto: Graduation Date';
      default: return 'Manual Entry';
    }
  }

  private resolveCustom(choice: string, custom: string): string {
    return choice === 'OTHER' ? custom.trim() : choice;
  }

  private todayIso(): string {
    const now = new Date();
    const y = now.getFullYear();
    const m = String(now.getMonth() + 1).padStart(2, '0');
    const d = String(now.getDate()).padStart(2, '0');
    return `${y}-${m}-${d}`;
  }
}
