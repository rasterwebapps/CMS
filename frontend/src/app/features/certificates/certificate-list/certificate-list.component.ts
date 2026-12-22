import {
  Component,
  computed,
  DestroyRef,
  ElementRef,
  HostListener,
  inject,
  OnDestroy,
  OnInit,
  PLATFORM_ID,
  signal,
  ViewChild,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, Observable, Subject, Subscription } from 'rxjs';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSortModule, Sort } from '@angular/material/sort';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTooltipModule } from '@angular/material/tooltip';
import { CertificateService } from '../certificate.service';
import {
  CONDUCT_OPTIONS,
  PROMOTION_OPTIONS,
  REASON_OPTIONS,
  CertificateApprovalRequestResponse,
  CertificateApprovalStatus,
  CertificateBulkIssueResponse,
  CertificateBulkPreviewRow,
  CertificateReissueRequest,
  CertificateResponse,
  CertificateStatus,
  CertificateSummaryStats,
  CertificateType,
  CohortOption,
} from '../certificate.model';
import { IssueCertificateDialogComponent } from '../issue-certificate-dialog/issue-certificate-dialog.component';
import { AuthService } from '../../../core/auth/auth.service';
import { PermissionService } from '../../../core/permissions/permission.service';
import { ToastService } from '../../../core/toast/toast.service';
import { CmsStatusBadgeComponent } from '../../../shared/status-badge/status-badge.component';
import { CmsFlyoutPanelComponent } from '../../../shared/flyout-panel/flyout-panel.component';
import { CmsDateInputComponent } from '../../../shared/date-input/date-input.component';
import { AcademicYearService } from '../../academic-year/academic-year.service';
import { AcademicYear } from '../../academic-year/academic-year.model';
import { ProgramService } from '../../program/program.service';
import { Program } from '../../program/program.model';
import { CourseService } from '../../course/course.service';
import { Course } from '../../course/course.model';

type ActiveTab = 'register' | 'approvals' | 'bulk';

@Component({
  selector: 'app-certificate-list',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatTableModule,
    MatPaginatorModule,
    MatSortModule,
    MatCheckboxModule,
    MatIconModule,
    MatButtonModule,
    MatProgressSpinnerModule,
    MatTooltipModule,
    CmsStatusBadgeComponent,
    CmsFlyoutPanelComponent,
    CmsDateInputComponent,
    IssueCertificateDialogComponent,
  ],
  templateUrl: './certificate-list.component.html',
  styleUrl: './certificate-list.component.scss',
})
export class CertificateListComponent implements OnInit, OnDestroy {
  private readonly certService = inject(CertificateService);
  private readonly academicYearService = inject(AcademicYearService);
  private readonly programService = inject(ProgramService);
  private readonly courseService = inject(CourseService);
  private readonly auth = inject(AuthService);
  private readonly perm = inject(PermissionService);
  private readonly toast = inject(ToastService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly hostRef = inject(ElementRef<HTMLElement>);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('printPreviewFrame') private printPreviewFrame?: ElementRef<HTMLIFrameElement>;

  private readonly registerSearchTrigger$ = new Subject<void>();
  private registerSub: Subscription | null = null;
  private approvalsSub: Subscription | null = null;
  private bulkPreviewSub: Subscription | null = null;
  private historySub: Subscription | null = null;
  private previewSub: Subscription | null = null;
  private printActionSub: Subscription | null = null;
  private exportSub: Subscription | null = null;

  private contentAreaEl: HTMLElement | null = null;
  private sidenavContentEl: HTMLElement | null = null;
  private contentResizeObserver: ResizeObserver | null = null;
  private transitionSyncRaf: number | null = null;
  private transitionSyncDeadline = 0;
  private readonly onSidenavTransitionStart = (e: TransitionEvent): void => {
    if (e.propertyName === 'margin-left') {
      this.startTransitionSyncLoop();
    }
  };
  private readonly onSidenavTransitionEnd = (e: TransitionEvent): void => {
    if (e.propertyName === 'margin-left') {
      this.stopTransitionSyncLoop();
      this.syncContentAreaBounds();
    }
  };

  protected readonly CONDUCT_OPTIONS = CONDUCT_OPTIONS;
  protected readonly REASON_OPTIONS = REASON_OPTIONS;
  protected readonly PROMOTION_OPTIONS = PROMOTION_OPTIONS;

  // Permissions
  protected readonly canIssue = computed(() => this.perm.has('CERTIFICATE_ISSUE'));
  protected readonly canReprint = computed(() => this.perm.has('CERTIFICATE_REPRINT'));
  protected readonly canExport = computed(() => this.perm.has('CERTIFICATE_EXPORT'));
  protected readonly canOverrideDate = computed(() => this.perm.has('CERTIFICATE_DATE_OVERRIDE'));
  protected readonly canApproveClearance = computed(() => this.perm.has('CERTIFICATE_CLEARANCE_OVERRIDE'));
  protected readonly canApproveReissue = computed(() => this.perm.has('CERTIFICATE_REISSUE_APPROVE'));
  protected readonly canCancel = computed(() => this.perm.has('CERTIFICATE_CANCEL'));

  // Tabs & KPIs
  protected readonly activeTab = signal<ActiveTab>('register');
  protected readonly summary = signal<CertificateSummaryStats>({
    activeTransferCertificates: 0,
    activeCourseCompletionCertificates: 0,
    pendingApprovalRequests: 0,
    supersededOrCancelledCount: 0,
  });

  // ── Tab 1: Register ────────────────────────────────────────────────────────
  protected readonly displayedColumns = [
    'select',
    'certificateNumber',
    'certificateType',
    'studentName',
    'dateOfLeaving',
    'issueDate',
    'status',
    'reprintCount',
    'issuedBy',
    'actions',
  ];
  protected readonly rows = signal<CertificateResponse[]>([]);
  protected readonly totalElements = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(20);
  protected readonly sortActive = signal('issuedAt');
  protected readonly sortDirection = signal<'asc' | 'desc'>('desc');
  protected readonly loadingRegister = signal(false);
  protected readonly exporting = signal(false);

  protected searchQuery = '';
  protected filterType: CertificateType | '' = '';
  protected filterStatus: CertificateStatus | '' = 'ISSUED';

  protected readonly selectedIds = signal<Set<number>>(new Set());
  protected readonly activeSelectableRows = computed(() =>
    this.rows().filter(r => r.status === 'ISSUED')
  );
  protected readonly allSelected = computed(() => {
    const selectable = this.activeSelectableRows();
    return selectable.length > 0 && selectable.every(r => this.selectedIds().has(r.id));
  });
  protected readonly someSelected = computed(() => {
    const selectable = this.activeSelectableRows();
    const count = selectable.filter(r => this.selectedIds().has(r.id)).length;
    return count > 0 && count < selectable.length;
  });

  // ── Tab 2: Pending Approvals ───────────────────────────────────────────────
  protected readonly approvals = signal<CertificateApprovalRequestResponse[]>([]);
  protected readonly approvalsTotal = signal(0);
  protected readonly approvalsPage = signal(0);
  protected readonly approvalsPageSize = signal(20);
  protected readonly loadingApprovals = signal(false);
  protected approvalStatusFilter: CertificateApprovalStatus | '' = 'PENDING';
  protected readonly acknowledgeMap = signal<Record<number, boolean>>({});
  protected readonly processingApprovalId = signal<number | null>(null);

  // ── Tab 3: Bulk Issue ──────────────────────────────────────────────────────
  protected readonly cohorts = signal<CohortOption[]>([]);
  protected bulkType: CertificateType = 'TRANSFER_CERTIFICATE';
  protected bulkCohortId: number | null = null;
  protected bulkLeavingDate = this.todayIso();
  protected bulkIssueDate = this.todayIso();
  protected bulkConduct = 'GOOD';
  protected bulkReasonChoice = 'COURSE COMPLETED';
  protected bulkCustomReason = '';
  protected bulkPromotionChoice = 'REFER THE MARK STATEMENT';
  protected bulkCustomPromotion = '';
  protected readonly bulkRows = signal<CertificateBulkPreviewRow[]>([]);
  protected readonly bulkSelectedIds = signal<Set<number>>(new Set());
  protected readonly loadingBulk = signal(false);
  protected readonly issuingBulk = signal(false);
  protected readonly bulkResult = signal<CertificateBulkIssueResponse | null>(null);

  protected readonly bulkSelectableRows = computed(() => this.bulkRows().filter(r => r.selectable));
  protected readonly bulkAllSelected = computed(() => {
    const sel = this.bulkSelectableRows();
    return sel.length > 0 && sel.every(r => this.bulkSelectedIds().has(r.studentId));
  });
  protected readonly bulkSomeSelected = computed(() => {
    const sel = this.bulkSelectableRows();
    const count = sel.filter(r => this.bulkSelectedIds().has(r.studentId)).length;
    return count > 0 && count < sel.length;
  });

  // ── Version History Flyout ─────────────────────────────────────────────────
  protected readonly historyOpen = signal(false);
  protected readonly historyLoading = signal(false);
  protected readonly historyTitle = signal('');
  protected readonly historyRows = signal<CertificateResponse[]>([]);

  // ── Independent Issue TC / Issue CCC Dialog ────────────────────────────────
  protected readonly activeIssueDialogType = signal<CertificateType | null>(null);
  protected readonly academicYears = signal<AcademicYear[]>([]);
  protected readonly programs = signal<Program[]>([]);
  protected readonly allCourses = signal<Course[]>([]);
  private academicYearsLoaded = false;
  private academicYearsLoading = false;
  private programsLoaded = false;
  private programsLoading = false;
  private coursesLoaded = false;
  private coursesLoading = false;

  // ── Re-issue Modal ─────────────────────────────────────────────────────────
  protected readonly reissueTarget = signal<CertificateResponse | null>(null);
  protected reissueStartDate = '';
  protected reissueLeavingDate = '';
  protected reissueIssueDate = this.todayIso();
  protected reissueConduct = 'GOOD';
  protected reissueReasonChoice = 'COURSE COMPLETED';
  protected reissueCustomReason = '';
  protected reissuePromotionChoice = 'REFER THE MARK STATEMENT';
  protected reissueCustomPromotion = '';
  protected reissueDateOverrideReason = '';
  protected reissueReason = '';
  protected readonly submittingReissue = signal(false);

  // ── Cancel / Reject Reason Modal ───────────────────────────────────────────
  protected readonly reasonDialogMode = signal<'cancel' | 'reject' | null>(null);
  protected readonly reasonDialogTargetId = signal<number | null>(null);
  protected readonly reasonDialogLabel = signal('');
  protected reasonDialogText = '';
  protected readonly submittingReason = signal(false);

  // ── Print Preview Modal (Preserved TC & CCC MinIO Preview) ─────────────────
  protected readonly printPreviewOpen = signal(false);
  protected readonly printPreviewLoading = signal(false);
  protected readonly printPreviewError = signal<string | null>(null);
  protected readonly printPreviewTitle = signal('');
  protected readonly printPreviewSubtitle = signal('');
  protected readonly printPreviewSafeUrl = signal<SafeResourceUrl | null>(null);
  protected readonly printPreviewMode = signal<'single' | 'batch'>('single');
  protected readonly printPreviewRow = signal<CertificateResponse | null>(null);
  protected readonly printPreviewBatchIds = signal<number[]>([]);
  protected readonly printPreviewFileName = signal('certificate.pdf');
  protected readonly printingPreview = signal(false);
  protected readonly canPrintOrDownloadPreview = computed(() => {
    const mode = this.printPreviewMode();
    if (mode === 'single') {
      const row = this.printPreviewRow();
      if (!row) return false;
      if (row.status !== 'ISSUED') return true;
      return row.firstPrintedAt ? this.canReprint() : (this.canIssue() || this.canReprint());
    }
    const ids = new Set(this.printPreviewBatchIds());
    if (ids.size === 0) return false;
    const selectedRows = this.rows().filter(r => ids.has(r.id));
    const hasAlreadyPrinted = selectedRows.some(r => !!r.firstPrintedAt);
    return hasAlreadyPrinted ? this.canReprint() : (this.canIssue() || this.canReprint());
  });
  protected readonly printPreviewActionTooltip = computed(() => {
    if (this.canPrintOrDownloadPreview()) return '';
    const mode = this.printPreviewMode();
    if (mode === 'single' && this.printPreviewRow()?.firstPrintedAt) {
      return 'Permission CERTIFICATE_REPRINT is required to reprint an already-printed certificate';
    }
    return 'Permission CERTIFICATE_ISSUE or CERTIFICATE_REPRINT is required to print or download active certificates';
  });
  private printPreviewBlobUrl: string | null = null;

  ngOnInit(): void {
    this.setupContentAreaObserver();

    this.registerSearchTrigger$
      .pipe(debounceTime(250), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.pageIndex.set(0);
        this.loadRegister();
      });

    this.loadSummary();
    this.loadRegister();
    if (this.canIssue()) {
      this.loadCohorts();
    }
  }

  ngOnDestroy(): void {
    this.teardownContentAreaObserver();
    this.registerSearchTrigger$.complete();
    this.registerSub?.unsubscribe();
    this.approvalsSub?.unsubscribe();
    this.bulkPreviewSub?.unsubscribe();
    this.historySub?.unsubscribe();
    this.previewSub?.unsubscribe();
    this.printActionSub?.unsubscribe();
    this.exportSub?.unsubscribe();
    this.printPreviewSafeUrl.set(null);
    this.revokePreviewBlobUrl();
  }

  @HostListener('window:resize')
  protected onWindowResize(): void {
    this.syncContentAreaBounds();
  }

  private setupContentAreaObserver(): void {
    if (!isPlatformBrowser(this.platformId)) return;
    const hostEl = this.hostRef.nativeElement;
    this.contentAreaEl = hostEl.closest('main.app-content') as HTMLElement | null;
    this.sidenavContentEl = hostEl.closest('.mat-sidenav-content, .mat-drawer-content') as HTMLElement | null;

    this.syncContentAreaBounds();

    if (typeof ResizeObserver !== 'undefined' && this.contentAreaEl) {
      this.contentResizeObserver = new ResizeObserver(() => this.syncContentAreaBounds());
      this.contentResizeObserver.observe(this.contentAreaEl);
    }

    if (this.sidenavContentEl) {
      this.sidenavContentEl.addEventListener('transitionstart', this.onSidenavTransitionStart);
      this.sidenavContentEl.addEventListener('transitionend', this.onSidenavTransitionEnd);
      this.sidenavContentEl.addEventListener('transitioncancel', this.onSidenavTransitionEnd);
    }
  }

  private teardownContentAreaObserver(): void {
    this.stopTransitionSyncLoop();
    this.contentResizeObserver?.disconnect();
    this.contentResizeObserver = null;
    if (this.sidenavContentEl) {
      this.sidenavContentEl.removeEventListener('transitionstart', this.onSidenavTransitionStart);
      this.sidenavContentEl.removeEventListener('transitionend', this.onSidenavTransitionEnd);
      this.sidenavContentEl.removeEventListener('transitioncancel', this.onSidenavTransitionEnd);
      this.sidenavContentEl = null;
    }
    this.contentAreaEl = null;
  }

  private startTransitionSyncLoop(): void {
    if (!isPlatformBrowser(this.platformId)) return;
    this.stopTransitionSyncLoop();
    this.transitionSyncDeadline = performance.now() + 400;
    const step = (): void => {
      this.syncContentAreaBounds();
      if (performance.now() < this.transitionSyncDeadline) {
        this.transitionSyncRaf = requestAnimationFrame(step);
      } else {
        this.transitionSyncRaf = null;
      }
    };
    this.transitionSyncRaf = requestAnimationFrame(step);
  }

  private stopTransitionSyncLoop(): void {
    if (this.transitionSyncRaf !== null) {
      cancelAnimationFrame(this.transitionSyncRaf);
      this.transitionSyncRaf = null;
    }
  }

  private syncContentAreaBounds(): void {
    if (!isPlatformBrowser(this.platformId)) return;
    const target = this.contentAreaEl
      ?? (this.hostRef.nativeElement.closest('main.app-content') as HTMLElement | null);
    if (!target) return;
    const rect = target.getBoundingClientRect();
    const hostStyle = this.hostRef.nativeElement.style;
    hostStyle.setProperty('--cert-content-top', `${Math.round(rect.top)}px`);
    hostStyle.setProperty('--cert-content-left', `${Math.round(rect.left)}px`);
    hostStyle.setProperty('--cert-content-width', `${Math.round(rect.width)}px`);
    hostStyle.setProperty('--cert-content-height', `${Math.round(rect.height)}px`);
  }

  @HostListener('document:keydown.escape')
  protected onEscapeKey(): void {
    if (this.printPreviewOpen()) {
      this.closePrintPreview();
    } else if (this.reasonDialogMode()) {
      this.closeReasonDialog();
    } else if (this.reissueTarget()) {
      this.closeReissueModal();
    }
  }

  protected switchTab(tab: ActiveTab): void {
    this.activeTab.set(tab);
    if (tab === 'register') {
      this.loadRegister();
    } else if (tab === 'approvals') {
      this.loadApprovals();
    }
  }

  protected loadSummary(): void {
    this.certService
      .getSummary()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: s => this.summary.set(s),
        error: () => {},
      });
  }

  protected loadRegister(): void {
    this.registerSub?.unsubscribe();
    this.loadingRegister.set(true);
    this.registerSub = this.certService
      .getPage({
        search: this.searchQuery,
        certificateType: this.filterType,
        status: this.filterStatus,
        page: this.pageIndex(),
        size: this.pageSize(),
        sort: `${this.sortActive()},${this.sortDirection()}`,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: res => {
          this.rows.set(res?.content ?? []);
          this.totalElements.set(res?.totalElements ?? 0);
          this.selectedIds.set(new Set());
          this.loadingRegister.set(false);
        },
        error: err => {
          this.toast.error(err?.error?.message ?? 'Failed to load certificates register');
          this.loadingRegister.set(false);
        },
      });
  }

  protected onRegisterSearchInput(): void {
    this.registerSearchTrigger$.next();
  }

  protected onSearchChange(): void {
    this.pageIndex.set(0);
    this.loadRegister();
  }

  protected onPageChange(e: PageEvent): void {
    this.pageIndex.set(e.pageIndex);
    this.pageSize.set(e.pageSize);
    this.loadRegister();
  }

  protected onSortChange(sort: Sort): void {
    this.sortActive.set(sort.active || 'issuedAt');
    this.sortDirection.set((sort.direction as 'asc' | 'desc') || 'desc');
    this.pageIndex.set(0);
    this.loadRegister();
  }

  protected toggleSelectAll(checked: boolean): void {
    if (checked) {
      this.selectedIds.set(new Set(this.activeSelectableRows().map(r => r.id)));
    } else {
      this.selectedIds.set(new Set());
    }
  }

  protected toggleSelectRow(id: number, checked: boolean): void {
    const next = new Set(this.selectedIds());
    if (checked) next.add(id);
    else next.delete(id);
    this.selectedIds.set(next);
  }

  // ── Independent Issue TC / Issue CCC Dialog ────────────────────────────────

  protected openIssueDialog(type: CertificateType): void {
    this.syncContentAreaBounds();
    this.loadIssueFilterOptions();
    this.activeIssueDialogType.set(type);
  }

  protected closeIssueDialog(): void {
    this.activeIssueDialogType.set(null);
  }

  protected onCertificateIssued(event: { asApprovalRequest: boolean }): void {
    this.activeIssueDialogType.set(null);
    this.loadSummary();
    this.loadRegister();
    if (event.asApprovalRequest) {
      this.loadApprovals();
    }
  }

  private loadIssueFilterOptions(): void {
    if (!this.academicYearsLoaded && !this.academicYearsLoading) {
      this.academicYearsLoading = true;
      this.academicYearService
        .getAllAcademicYears()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: list => {
            const sorted = [...(list ?? [])].sort((a, b) => (b.startDate || b.name).localeCompare(a.startDate || a.name));
            this.academicYears.set(sorted);
            this.academicYearsLoaded = true;
            this.academicYearsLoading = false;
          },
          error: () => {
            this.academicYearsLoading = false;
          },
        });
    }

    if (!this.programsLoaded && !this.programsLoading) {
      this.programsLoading = true;
      this.programService
        .getAll()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: list => {
            const sorted = [...(list ?? [])].sort((a, b) => a.name.localeCompare(b.name));
            this.programs.set(sorted);
            this.programsLoaded = true;
            this.programsLoading = false;
          },
          error: () => {
            this.programsLoading = false;
          },
        });
    }

    if (!this.coursesLoaded && !this.coursesLoading) {
      this.coursesLoading = true;
      this.courseService
        .getAll()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: list => {
            const sorted = [...(list ?? [])].sort((a, b) => a.name.localeCompare(b.name));
            this.allCourses.set(sorted);
            this.coursesLoaded = true;
            this.coursesLoading = false;
          },
          error: () => {
            this.coursesLoading = false;
          },
        });
    }
  }

  // ── Print Preview & Audited Print / Download (Strict MinIO-Only) ───────────

  protected downloadCertificate(row: CertificateResponse): void {
    const safe = row.certificateNumber.replace(/[^A-Za-z0-9._-]/g, '_');
    this.previewSub?.unsubscribe();
    this.printActionSub?.unsubscribe();
    this.printPreviewSafeUrl.set(null);
    this.revokePreviewBlobUrl();
    this.printPreviewMode.set('single');
    this.printPreviewRow.set(row);
    this.printPreviewBatchIds.set([]);
    this.printPreviewFileName.set(`${safe}_v${row.version}.pdf`);
    this.printPreviewTitle.set(`${this.typeShortLabel(row.certificateType)} — Print Preview`);
    this.printPreviewSubtitle.set(`${row.studentName} · ${row.certificateNumber} (v${row.version})`);
    this.printPreviewError.set(null);
    this.printPreviewOpen.set(true);
    this.printPreviewLoading.set(true);

    this.previewSub = this.certService
      .previewPdf(row.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: blob => {
          const pdfBlob = blob.type === 'application/pdf' ? blob : new Blob([blob], { type: 'application/pdf' });
          this.printPreviewBlobUrl = URL.createObjectURL(pdfBlob);
          this.printPreviewSafeUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.printPreviewBlobUrl));
          this.printPreviewLoading.set(false);
        },
        error: err => {
          this.printPreviewError.set(err?.error?.message ?? 'Failed to load certificate PDF preview');
          this.printPreviewLoading.set(false);
        },
      });
  }

  protected batchPrintSelected(): void {
    const ids = Array.from(this.selectedIds());
    if (ids.length === 0) return;
    this.openBatchPrintPreview(ids, `Certificates_Print_Pack_${this.todayIso()}.pdf`);
  }

  protected openBatchPrintPreview(ids: number[], fileName: string): void {
    this.previewSub?.unsubscribe();
    this.printActionSub?.unsubscribe();
    this.printPreviewSafeUrl.set(null);
    this.revokePreviewBlobUrl();
    this.printPreviewMode.set('batch');
    this.printPreviewRow.set(null);
    this.printPreviewBatchIds.set(ids);
    this.printPreviewFileName.set(fileName);
    this.printPreviewTitle.set('Merged Print Pack — Print Preview');
    this.printPreviewSubtitle.set(`${ids.length} certificate${ids.length === 1 ? '' : 's'} selected`);
    this.printPreviewError.set(null);
    this.printPreviewOpen.set(true);
    this.printPreviewLoading.set(true);

    this.previewSub = this.certService
      .batchPreview(ids)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: blob => {
          const pdfBlob = blob.type === 'application/pdf' ? blob : new Blob([blob], { type: 'application/pdf' });
          this.printPreviewBlobUrl = URL.createObjectURL(pdfBlob);
          this.printPreviewSafeUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(this.printPreviewBlobUrl));
          this.printPreviewLoading.set(false);
        },
        error: err => {
          this.printPreviewError.set(err?.error?.message ?? 'Failed to load merged print pack preview');
          this.printPreviewLoading.set(false);
        },
      });
  }

  protected confirmPrintFromPreview(): void {
    if (this.printingPreview() || this.printPreviewLoading() || !this.canPrintOrDownloadPreview()) return;
    this.printingPreview.set(true);

    const mode = this.printPreviewMode();
    const row = this.printPreviewRow();
    const ids = this.printPreviewBatchIds();

    const auditCall$: Observable<Blob> = mode === 'single' && row
      ? this.certService.downloadPdf(row.id)
      : this.certService.batchPrint(ids);

    this.printActionSub?.unsubscribe();
    this.printActionSub = auditCall$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.printingPreview.set(false);
        this.triggerIframePrint();
        this.toast.success(
          mode === 'single' && row
            ? row.status === 'ISSUED'
              ? row.firstPrintedAt
                ? 'Reprinted archived PDF from MinIO'
                : 'Printed official PDF from MinIO'
              : `Opened archived ${row.status} copy for printing`
            : `Opened Merged Print Pack (${ids.length} certificates) for printing`
        );
        if (mode === 'single' && row && row.status === 'ISSUED') {
          this.markPreviewRowPrinted(row);
        }
        this.loadRegister();
      },
      error: err => {
        this.printingPreview.set(false);
        this.toast.error(err?.error?.message ?? 'Failed to record print action');
      },
    });
  }

  protected confirmDownloadFromPreview(): void {
    if (this.printingPreview() || this.printPreviewLoading() || !this.canPrintOrDownloadPreview()) return;
    this.printingPreview.set(true);

    const mode = this.printPreviewMode();
    const row = this.printPreviewRow();
    const ids = this.printPreviewBatchIds();
    const fileName = this.printPreviewFileName();

    const auditCall$: Observable<Blob> = mode === 'single' && row
      ? this.certService.downloadPdf(row.id)
      : this.certService.batchPrint(ids);

    this.printActionSub?.unsubscribe();
    this.printActionSub = auditCall$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: blob => {
        this.printingPreview.set(false);
        this.certService.triggerBlobDownload(blob, fileName);
        this.toast.success(
          mode === 'single' && row
            ? row.status === 'ISSUED'
              ? row.firstPrintedAt
                ? 'Reprinted archived PDF from MinIO'
                : 'Downloaded official PDF from MinIO'
              : `Downloaded archived ${row.status} copy`
            : `Merged Print Pack downloaded (${ids.length} certificates)`
        );
        if (mode === 'single' && row && row.status === 'ISSUED') {
          this.markPreviewRowPrinted(row);
        }
        this.loadRegister();
      },
      error: err => {
        this.printingPreview.set(false);
        this.toast.error(err?.error?.message ?? 'Failed to download certificate PDF');
      },
    });
  }

  private markPreviewRowPrinted(row: CertificateResponse): void {
    const nowIso = new Date().toISOString();
    if (!row.firstPrintedAt) {
      this.printPreviewRow.set({ ...row, firstPrintedAt: nowIso });
    } else {
      this.printPreviewRow.set({
        ...row,
        reprintCount: (row.reprintCount ?? 0) + 1,
        lastReprintedAt: nowIso,
      });
    }
  }

  protected closePrintPreview(): void {
    this.previewSub?.unsubscribe();
    this.printActionSub?.unsubscribe();
    this.printingPreview.set(false);
    this.printPreviewOpen.set(false);
    this.printPreviewLoading.set(false);
    this.printPreviewError.set(null);
    this.printPreviewSafeUrl.set(null);
    this.printPreviewRow.set(null);
    this.printPreviewBatchIds.set([]);
    this.revokePreviewBlobUrl();
  }

  private triggerIframePrint(): void {
    const win = this.printPreviewFrame?.nativeElement?.contentWindow;
    if (win) {
      try {
        win.focus();
        win.print();
        return;
      } catch {
        // Fallback below if browser PDF viewer restricts programmatic iframe print
      }
    }
    if (this.printPreviewBlobUrl) {
      window.open(this.printPreviewBlobUrl, '_blank', 'noopener');
    }
  }

  private revokePreviewBlobUrl(): void {
    if (this.printPreviewBlobUrl) {
      URL.revokeObjectURL(this.printPreviewBlobUrl);
      this.printPreviewBlobUrl = null;
    }
  }

  protected exportRegister(format: 'excel' | 'pdf'): void {
    if (this.exporting()) return;
    this.exporting.set(true);
    this.exportSub?.unsubscribe();
    this.exportSub = this.certService
      .exportRegister({
        format,
        search: this.searchQuery,
        certificateType: this.filterType,
        status: this.filterStatus,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: blob => {
          this.exporting.set(false);
          const ext = format === 'pdf' ? 'pdf' : 'xlsx';
          this.certService.triggerBlobDownload(blob, `certificates-register.${ext}`);
          this.toast.success(`Exported register as ${ext.toUpperCase()}`);
        },
        error: err => {
          this.exporting.set(false);
          this.toast.error(err?.error?.message ?? 'Export failed');
        },
      });
  }

  // ── Version History Flyout ─────────────────────────────────────────────────

  protected openVersionHistory(row: CertificateResponse): void {
    this.historySub?.unsubscribe();
    this.historyTitle.set(`${row.studentName} — ${this.typeShortLabel(row.certificateType)}`);
    this.historyOpen.set(true);
    this.historyLoading.set(true);
    this.historySub = this.certService
      .getVersionHistory(row.studentId, row.certificateType)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => {
          this.historyRows.set(list);
          this.historyLoading.set(false);
        },
        error: () => {
          this.toast.error('Failed to load version history');
          this.historyLoading.set(false);
        },
      });
  }

  protected closeVersionHistory(): void {
    this.historySub?.unsubscribe();
    this.historyOpen.set(false);
    this.historyLoading.set(false);
  }

  // ── Re-issue Modal ─────────────────────────────────────────────────────────

  protected openReissueModal(cert: CertificateResponse): void {
    this.reissueTarget.set(cert);
    this.reissueStartDate = cert.courseStartDate;
    this.reissueLeavingDate = cert.dateOfLeaving;
    this.reissueIssueDate = this.todayIso();
    this.reissueConduct = cert.conductAndCharacter || 'GOOD';
    this.reissueReasonChoice = REASON_OPTIONS.includes(cert.reasonForLeaving as never)
      ? (cert.reasonForLeaving as string)
      : 'OTHER';
    this.reissueCustomReason = this.reissueReasonChoice === 'OTHER' ? (cert.reasonForLeaving ?? '') : '';
    this.reissuePromotionChoice = PROMOTION_OPTIONS.includes(cert.promotionQualification as never)
      ? (cert.promotionQualification as string)
      : 'OTHER';
    this.reissueCustomPromotion = this.reissuePromotionChoice === 'OTHER' ? (cert.promotionQualification ?? '') : '';
    this.reissueDateOverrideReason = '';
    this.reissueReason = '';
  }

  protected closeReissueModal(): void {
    this.reissueTarget.set(null);
  }

  protected isReissueLeavingBeforeStart(): boolean {
    return !!this.reissueStartDate && !!this.reissueLeavingDate && this.reissueLeavingDate < this.reissueStartDate;
  }

  protected isReissueDateEdited(): boolean {
    const target = this.reissueTarget();
    if (!target) return false;
    return this.reissueStartDate !== target.courseStartDate || this.reissueLeavingDate !== target.dateOfLeaving;
  }

  protected canSubmitReissue(): boolean {
    const target = this.reissueTarget();
    if (!target || this.submittingReissue()) return false;
    if (!this.reissueStartDate || !this.reissueLeavingDate || !this.reissueIssueDate) return false;
    if (this.isReissueLeavingBeforeStart()) return false;
    if (this.isReissueDateEdited() && (!this.canOverrideDate() || !this.reissueDateOverrideReason.trim())) {
      return false;
    }
    if (target.certificateType === 'TRANSFER_CERTIFICATE') {
      if (this.reissueReasonChoice === 'OTHER' && !this.reissueCustomReason.trim()) return false;
      if (this.reissuePromotionChoice === 'OTHER' && !this.reissueCustomPromotion.trim()) return false;
    }
    return this.reissueReason.trim().length > 0;
  }

  protected submitReissue(directAdmin: boolean): void {
    const target = this.reissueTarget();
    if (!target || !this.canSubmitReissue()) return;
    const req: CertificateReissueRequest = {
      courseStartDate: this.reissueStartDate,
      dateOfLeaving: this.reissueLeavingDate,
      issueDate: this.reissueIssueDate,
      conductAndCharacter: this.reissueConduct,
      reasonForLeaving: this.resolveCustom(this.reissueReasonChoice, this.reissueCustomReason),
      promotionQualification: this.resolveCustom(this.reissuePromotionChoice, this.reissueCustomPromotion),
      dateOverrideReason: this.reissueDateOverrideReason.trim() || null,
      reissueReason: this.reissueReason.trim(),
    };

    this.submittingReissue.set(true);
    const call$: Observable<unknown> = directAdmin
      ? this.certService.reissueDirect(target.id, req)
      : this.certService.requestEditedReissue(target.id, req);

    call$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.submittingReissue.set(false);
        this.reissueTarget.set(null);
        this.toast.success(
          directAdmin
            ? 'Old version superseded (preserved in MinIO) & new version issued'
            : 'Edited re-issue request submitted for College Admin approval'
        );
        this.loadSummary();
        this.loadRegister();
        if (!directAdmin) this.loadApprovals();
      },
      error: err => {
        this.submittingReissue.set(false);
        this.toast.error(err?.error?.message ?? 'Re-issue failed');
      },
    });
  }

  // ── Pending Approvals (Maker-Checker) ──────────────────────────────────────

  protected onApprovalsFilterChange(): void {
    this.approvalsPage.set(0);
    this.loadApprovals();
  }

  protected onApprovalsPageChange(e: PageEvent): void {
    this.approvalsPage.set(e.pageIndex);
    this.approvalsPageSize.set(e.pageSize);
    this.loadApprovals();
  }

  protected loadApprovals(): void {
    this.approvalsSub?.unsubscribe();
    this.loadingApprovals.set(true);
    this.approvalsSub = this.certService
      .getApprovalsPage({
        status: this.approvalStatusFilter,
        page: this.approvalsPage(),
        size: this.approvalsPageSize(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: res => {
          this.approvals.set(res?.content ?? []);
          this.approvalsTotal.set(res?.totalElements ?? 0);
          this.loadingApprovals.set(false);
        },
        error: () => {
          this.toast.error('Failed to load approval requests');
          this.loadingApprovals.set(false);
        },
      });
  }

  protected toggleAcknowledge(id: number, checked: boolean): void {
    this.acknowledgeMap.set({ ...this.acknowledgeMap(), [id]: checked });
  }

  protected canApproveItem(req: CertificateApprovalRequestResponse): boolean {
    if (req.status !== 'PENDING') return false;
    return req.requestType === 'CLEARANCE_OVERRIDE'
      ? this.canApproveClearance()
      : this.canApproveReissue();
  }

  protected canWithdrawItem(req: CertificateApprovalRequestResponse): boolean {
    if (req.status !== 'PENDING') return false;
    if (this.canApproveClearance() || this.canApproveReissue()) return true;
    const currentUser = this.auth.username().trim().toLowerCase();
    return !!currentUser && currentUser === (req.requestedBy ?? '').trim().toLowerCase();
  }

  protected approveItem(req: CertificateApprovalRequestResponse): void {
    const ack = !!this.acknowledgeMap()[req.id];
    this.processingApprovalId.set(req.id);
    this.certService
      .approveRequest(req.id, null, ack)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: res => {
          this.processingApprovalId.set(null);
          this.toast.success(`Approved — issued ${res.resultingCertificateNumber ?? 'certificate'}`);
          this.loadSummary();
          this.loadApprovals();
        },
        error: err => {
          this.processingApprovalId.set(null);
          this.toast.error(err?.error?.message ?? 'Approval failed');
        },
      });
  }

  protected withdrawItem(req: CertificateApprovalRequestResponse): void {
    this.processingApprovalId.set(req.id);
    this.certService
      .withdrawRequest(req.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.processingApprovalId.set(null);
          this.toast.success('Pending approval request withdrawn');
          this.loadSummary();
          this.loadApprovals();
        },
        error: err => {
          this.processingApprovalId.set(null);
          this.toast.error(err?.error?.message ?? 'Withdrawal failed');
        },
      });
  }

  // ── Cancel / Reject Reason Modal ───────────────────────────────────────────

  protected openCancelDialog(row: CertificateResponse): void {
    this.reasonDialogMode.set('cancel');
    this.reasonDialogTargetId.set(row.id);
    this.reasonDialogLabel.set(`Cancel ${row.certificateNumber} (v${row.version})`);
    this.reasonDialogText = '';
  }

  protected openRejectDialog(req: CertificateApprovalRequestResponse): void {
    this.reasonDialogMode.set('reject');
    this.reasonDialogTargetId.set(req.id);
    this.reasonDialogLabel.set(`Reject Approval Request #${req.id} (${req.studentName})`);
    this.reasonDialogText = '';
  }

  protected closeReasonDialog(): void {
    this.reasonDialogMode.set(null);
    this.reasonDialogTargetId.set(null);
  }

  protected confirmReasonDialog(): void {
    const id = this.reasonDialogTargetId();
    const mode = this.reasonDialogMode();
    if (!id || !mode || !this.reasonDialogText.trim() || this.submittingReason()) return;

    this.submittingReason.set(true);
    const call$: Observable<unknown> = mode === 'cancel'
      ? this.certService.cancel(id, this.reasonDialogText.trim())
      : this.certService.rejectRequest(id, this.reasonDialogText.trim());

    call$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.submittingReason.set(false);
        this.closeReasonDialog();
        this.toast.success(mode === 'cancel' ? 'Certificate cancelled (PDF kept in archive)' : 'Approval request rejected');
        this.loadSummary();
        if (mode === 'cancel') this.loadRegister();
        else this.loadApprovals();
      },
      error: err => {
        this.submittingReason.set(false);
        this.toast.error(err?.error?.message ?? 'Action failed');
      },
    });
  }

  // ── Bulk Issue ─────────────────────────────────────────────────────────────

  protected loadCohorts(): void {
    this.certService
      .getCohorts()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: list => this.cohorts.set(list),
        error: () => {},
      });
  }

  protected loadBulkPreview(preserveResult = false): void {
    this.bulkPreviewSub?.unsubscribe();
    if (!this.bulkCohortId) {
      this.bulkRows.set([]);
      this.bulkSelectedIds.set(new Set());
      this.loadingBulk.set(false);
      return;
    }
    this.loadingBulk.set(true);
    if (!preserveResult) {
      this.bulkResult.set(null);
    }
    this.bulkPreviewSub = this.certService
      .getBulkPreview(this.bulkCohortId, this.bulkType, this.bulkLeavingDate)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: rows => {
          this.bulkRows.set(rows);
          this.bulkSelectedIds.set(new Set(rows.filter(r => r.selectable).map(r => r.studentId)));
          this.loadingBulk.set(false);
        },
        error: err => {
          this.toast.error(err?.error?.message ?? 'Failed to load cohort preview');
          this.loadingBulk.set(false);
        },
      });
  }

  protected toggleBulkSelectAll(checked: boolean): void {
    if (checked) {
      this.bulkSelectedIds.set(new Set(this.bulkSelectableRows().map(r => r.studentId)));
    } else {
      this.bulkSelectedIds.set(new Set());
    }
  }

  protected toggleBulkSelectRow(studentId: number, checked: boolean): void {
    const next = new Set(this.bulkSelectedIds());
    if (checked) next.add(studentId);
    else next.delete(studentId);
    this.bulkSelectedIds.set(next);
  }

  protected canExecuteBulkIssue(): boolean {
    if (this.bulkSelectedIds().size === 0 || this.issuingBulk()) return false;
    if (!this.bulkLeavingDate || !this.bulkIssueDate) return false;
    if (this.bulkType === 'TRANSFER_CERTIFICATE') {
      if (this.bulkReasonChoice === 'OTHER' && !this.bulkCustomReason.trim()) return false;
      if (this.bulkPromotionChoice === 'OTHER' && !this.bulkCustomPromotion.trim()) return false;
    }
    return true;
  }

  protected executeBulkIssue(): void {
    const ids = Array.from(this.bulkSelectedIds());
    if (ids.length === 0 || !this.canExecuteBulkIssue()) return;

    this.issuingBulk.set(true);
    this.certService
      .bulkIssue({
        certificateType: this.bulkType,
        studentIds: ids,
        dateOfLeaving: this.bulkLeavingDate,
        issueDate: this.bulkIssueDate,
        conductAndCharacter: this.bulkConduct,
        reasonForLeaving: this.resolveCustom(this.bulkReasonChoice, this.bulkCustomReason),
        promotionQualification: this.resolveCustom(this.bulkPromotionChoice, this.bulkCustomPromotion),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: res => {
          this.issuingBulk.set(false);
          this.bulkResult.set(res);
          this.toast.success(`Issued ${res.issuedCount} of ${res.totalRequested} certificates`);
          this.loadSummary();
          this.loadBulkPreview(true);
        },
        error: err => {
          this.issuingBulk.set(false);
          this.toast.error(err?.error?.message ?? 'Bulk issuance failed');
        },
      });
  }

  protected downloadBulkPrintPack(): void {
    const ids = this.bulkResult()?.issuedCertificateIds ?? [];
    if (ids.length === 0) return;
    this.openBatchPrintPreview(ids, `Bulk_${this.bulkType}_Print_Pack_${this.todayIso()}.pdf`);
  }

  // ── Helpers ────────────────────────────────────────────────────────────────

  protected typeShortLabel(type: CertificateType): string {
    return type === 'TRANSFER_CERTIFICATE' ? 'Transfer Certificate (TC)' : 'Course Completion (CCC)';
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
