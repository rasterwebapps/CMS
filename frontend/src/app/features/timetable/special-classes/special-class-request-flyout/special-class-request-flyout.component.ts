import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { Observable } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { TitleCasePipe } from '@angular/common';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { CmsFlyoutPanelComponent } from '../../../../shared/flyout-panel/flyout-panel.component';
import { ToastService } from '../../../../core/toast/toast.service';
import { violationText } from '../../../../shared/util/violation-text';
import { AcademicYearService } from '../../../academic-year/academic-year.service';
import { AcademicYear, CohortSummary, CourseOffering, TermInstance } from '../../../academic-year/academic-year.model';
import { PeriodService } from '../../../period/period.service';
import { Period } from '../../../period/period.model';
import { ClassroomService } from '../../../classroom/classroom.service';
import { Classroom } from '../../../classroom/classroom.model';
import { LabService } from '../../../lab/lab.service';
import { Lab } from '../../../lab/lab.model';
import { ClinicalVenueService } from '../../../clinical-venue/clinical-venue.service';
import { ClinicalVenue } from '../../../clinical-venue/clinical-venue.model';
import { FacultyService } from '../../../faculty/faculty.service';
import { Faculty } from '../../../faculty/faculty.model';
import { SpecialClassService } from '../special-class.service';
import { SpecialClassOccurrence, SpecialClassSessionType, WeekDay } from '../special-class.model';
import { PermissionService } from '../../../../core/permissions/permission.service';
import { CmsDateInputComponent } from '../../../../shared/date-input/date-input.component';

type Mode = 'PICK_MODE' | 'SINGLE_SUBJECT' | 'DAY_REPEAT';

const WEEKDAYS: WeekDay[] = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];

/** BR-55: request-creation flyout for a faculty-initiated special class. Two modes share one
 *  academic-year/term/cohort cascade (mirrors TimetableBuilderComponent's own cascade) — a
 *  single-subject ad-hoc session, or a whole-day-repeat batch. Submits and lets the caller catch
 *  `TimetableConstraintViolationException` via the shared {@link violationText} util, matching
 *  Timetable Builder/Staffing's own toast-based conflict surfacing rather than a live dry-run
 *  preview endpoint. */
@Component({
  selector: 'app-special-class-request-flyout',
  standalone: true,
  imports: [FormsModule, TitleCasePipe, MatProgressSpinnerModule, CmsFlyoutPanelComponent, CmsDateInputComponent],
  templateUrl: './special-class-request-flyout.component.html',
  styleUrl: './special-class-request-flyout.component.scss',
})
export class SpecialClassRequestFlyoutComponent implements OnInit {
  private readonly academicYearService = inject(AcademicYearService);
  private readonly periodService = inject(PeriodService);
  private readonly classroomService = inject(ClassroomService);
  private readonly labService = inject(LabService);
  private readonly clinicalVenueService = inject(ClinicalVenueService);
  private readonly facultyService = inject(FacultyService);
  private readonly specialClassService = inject(SpecialClassService);
  private readonly permissionService = inject(PermissionService);
  private readonly toast = inject(ToastService);

  /** True when the person requesting this ALSO holds approval rights — drives the "Approve now"
   *  option below. Deliberately still a separate, explicit action (one extra checkbox + a second
   *  API call to the same approve endpoint the Approval Queue uses) rather than a silent
   *  auto-approve, so the audit trail keeps two distinct entries (SPECIAL_CLASS_REQUESTED, then
   *  SPECIAL_CLASS_APPROVED) even when it's the same person doing both in one sitting — the
   *  server-side @PreAuthorize on the approve endpoint stays the real enforcement either way. */
  protected readonly canApprove = computed(() => this.permissionService.has('TIMETABLE_SPECIAL_CLASS_APPROVE'));
  /** Defaults on for anyone who can actually use it -- if you hold approval rights, the common
   *  case is approving your own request right away, not leaving it sitting in the queue for
   *  yourself to come back to. Still a real, visible, uncheckable-if-you-want-to checkbox, not a
   *  hidden behavior. */
  protected approveImmediately = this.canApprove();

  /** Deep-link entry point (e.g. from Global Auto-Schedule's "last remaining subject" alert) —
   *  when set, skips straight to the single-subject form with term/cohort/offering pre-selected
   *  instead of making the admin re-pick everything they just saw was short. All four (bar
   *  sessionType) are required together; a partial set is treated as no prefill at all. */
  readonly prefillAcademicYearId = input<number | null>(null);
  readonly prefillTermInstanceId = input<number | null>(null);
  readonly prefillCohortId = input<number | null>(null);
  readonly prefillCourseOfferingId = input<number | null>(null);
  readonly prefillSessionType = input<SpecialClassSessionType | null>(null);

  readonly closed = output<void>();
  readonly saved = output<void>();

  protected readonly mode = signal<Mode>('PICK_MODE');
  protected readonly weekDays = WEEKDAYS;

  protected readonly academicYears = signal<AcademicYear[]>([]);
  protected readonly termInstances = signal<TermInstance[]>([]);
  protected readonly cohorts = signal<CohortSummary[]>([]);
  protected readonly courseOfferings = signal<CourseOffering[]>([]);
  protected readonly periods = signal<Period[]>([]);
  protected readonly classrooms = signal<Classroom[]>([]);
  protected readonly labs = signal<Lab[]>([]);
  protected readonly clinicalVenues = signal<ClinicalVenue[]>([]);
  protected readonly faculty = signal<Faculty[]>([]);
  protected readonly loadingOfferings = signal(false);
  protected readonly saving = signal(false);

  protected selectedAcademicYearId: number | null = null;
  protected selectedTermInstanceId: number | null = null;
  protected selectedCohortId: number | null = null;

  // Single-subject fields
  protected selectedCourseOfferingId: number | null = null;
  protected occurrenceDate = '';
  /** Special classes can only fall on a day with no regular instruction (Sunday, a non-working
   *  Saturday, or a declared holiday) and today-or-later -- the backend is the real enforcement,
   *  this `min` just stops an admin from picking an obviously-invalid past date in the first
   *  place. */
  protected readonly minOccurrenceDate = new Date().toISOString().slice(0, 10);
  /** A consecutive block of periods, picked as a from/to range rather than a free multi-select --
   *  the backend requires a single unbroken block (see {@code
   *  SpecialClassRequestService#resolveConsecutivePeriods}), and a range picker can't express
   *  anything else in the first place. `toPeriodId` snaps back to `fromPeriodId` whenever it would
   *  otherwise sit before it in the list. */
  protected fromPeriodId: number | null = null;
  protected toPeriodId: number | null = null;
  protected sessionType: SpecialClassSessionType = 'THEORY';
  protected venueId: number | null = null;
  protected requestedFacultyId: number | null = null;
  protected cohortSectionId: number | null = null;
  protected reason = '';
  /** Turns the single-subject request into a weekly-recurring one -- same subject/venue/faculty
   *  request, repeated every week on `occurrenceDate`'s weekday through `endDate` inclusive. Any
   *  week whose date isn't itself a non-instruction day is skipped by the backend rather than
   *  requested (see RecurringSpecialClassResult.skippedCount), the common case being a
   *  Saturday-cadence recurrence where only some Saturdays in the term are actually non-working. */
  protected isRecurring = false;
  protected endDate = '';

  // Day-repeat fields
  protected sourceDayOfWeek: WeekDay = 'MONDAY';
  protected targetDate = '';
  protected repeatCohortSectionId: number | null = null;
  protected repeatReason = '';

  protected readonly selectedOffering = computed(() =>
    this.courseOfferings().find((o) => o.id === this.selectedCourseOfferingId) ?? null);

  constructor() {
    this.periodService.getAll(true).subscribe({ next: (data) => this.periods.set(data) });
    this.classroomService.getAll(true).subscribe({ next: (data) => this.classrooms.set(data) });
    this.labService.getAll().subscribe({ next: (data) => this.labs.set(data) });
    this.clinicalVenueService.getAll(true).subscribe({ next: (data) => this.clinicalVenues.set(data) });
    this.facultyService.getAll().subscribe({ next: (data) => this.faculty.set(data) });
    // Both callbacks below fire asynchronously (well after ngOnInit), so reading the prefill
    // inputs here is safe (unlike a synchronous constructor-body read, which would throw NG0950)
    // — this only guards against the deep-link's own selections being clobbered once these lists
    // resolve; the lists themselves always load normally either way.
    this.academicYearService.getAllAcademicYears().subscribe({
      next: (years) => {
        this.academicYears.set(years);
        if (this.hasPrefill()) return;
        const initialYearId = years.find((y) => y.isCurrent)?.id ?? years[0]?.id ?? null;
        if (initialYearId) {
          this.selectedAcademicYearId = initialYearId;
          this.loadTermInstances(initialYearId);
        }
      },
    });
    this.academicYearService.getAllCohorts().subscribe({
      next: (cohorts) => {
        this.cohorts.set(cohorts);
        if (!this.hasPrefill()) this.selectedCohortId = cohorts[0]?.id ?? null;
      },
    });
  }

  protected hasPrefill(): boolean {
    return this.prefillTermInstanceId() != null && this.prefillCohortId() != null && this.prefillCourseOfferingId() != null;
  }

  /** Required signal inputs aren't guaranteed bound until ngOnInit — reading them any earlier
   *  (e.g. the constructor body) throws NG0950. */
  ngOnInit(): void {
    if (!this.hasPrefill()) return;
    this.selectedAcademicYearId = this.prefillAcademicYearId();
    this.selectedTermInstanceId = this.prefillTermInstanceId();
    this.selectedCohortId = this.prefillCohortId();
    if (this.prefillSessionType()) {
      this.sessionType = this.prefillSessionType()!;
    }
    if (this.selectedAcademicYearId != null) {
      this.academicYearService.getTermInstancesByAcademicYear(this.selectedAcademicYearId).subscribe({
        next: (terms) => this.termInstances.set(terms),
        error: () => this.toast.error('Failed to load term instances'),
      });
    }
    this.mode.set('SINGLE_SUBJECT');
    this.loadingOfferings.set(true);
    const termInstanceId = this.prefillTermInstanceId()!;
    const cohortId = this.prefillCohortId()!;
    this.academicYearService.getCourseOfferingsByTermInstance(termInstanceId, undefined, cohortId)
      .subscribe({
        next: (offerings) => {
          this.courseOfferings.set(offerings);
          this.loadingOfferings.set(false);
          this.selectedCourseOfferingId = this.prefillCourseOfferingId();
          this.onCourseOfferingChange();
        },
        error: () => { this.toast.error('Failed to load course offerings'); this.loadingOfferings.set(false); },
      });
  }

  protected pickMode(next: 'SINGLE_SUBJECT' | 'DAY_REPEAT'): void {
    this.mode.set(next);
    this.loadCourseOfferings();
  }

  protected backToModePicker(): void {
    this.mode.set('PICK_MODE');
  }

  protected onAcademicYearChange(): void {
    this.selectedTermInstanceId = null;
    if (this.selectedAcademicYearId) this.loadTermInstances(this.selectedAcademicYearId);
  }

  protected onTermOrCohortChange(): void {
    this.loadCourseOfferings();
  }

  private loadTermInstances(academicYearId: number): void {
    this.academicYearService.getTermInstancesByAcademicYear(academicYearId).subscribe({
      next: (terms) => {
        this.termInstances.set(terms);
        this.selectedTermInstanceId = terms[0]?.id ?? null;
        this.loadCourseOfferings();
      },
      error: () => this.toast.error('Failed to load term instances'),
    });
  }

  private loadCourseOfferings(): void {
    if (!this.selectedTermInstanceId || !this.selectedCohortId || this.mode() !== 'SINGLE_SUBJECT') return;
    this.loadingOfferings.set(true);
    this.academicYearService.getCourseOfferingsByTermInstance(this.selectedTermInstanceId, undefined, this.selectedCohortId)
      .subscribe({
        next: (offerings) => {
          this.courseOfferings.set(offerings);
          this.loadingOfferings.set(false);
        },
        error: () => { this.toast.error('Failed to load course offerings'); this.loadingOfferings.set(false); },
      });
  }

  /** Prefills the (still freely editable) Faculty dropdown from the offering's whole-cohort
   *  assignment, if one exists — cohortSectionId isn't entered yet at this point in the form, so a
   *  split cohort with independently-assigned sections has no single answer to prefill and is left
   *  blank for the admin to pick themselves. */
  protected onCourseOfferingChange(): void {
    const offering = this.selectedOffering();
    this.requestedFacultyId = null;
    if (!offering || this.selectedCohortId == null) return;
    this.academicYearService.getSectionFaculty(offering.id).subscribe({
      next: (res) => {
        const row = res.sections.find((r) => r.cohortId === this.selectedCohortId && r.cohortSectionId === null);
        this.requestedFacultyId = row?.facultyId ?? null;
      },
    });
  }

  protected venueOptionsFor(type: SpecialClassSessionType): { id: number; name: string }[] {
    if (type === 'THEORY') return this.classrooms().map((c) => ({ id: c.id, name: c.name }));
    if (type === 'LAB') return this.labs().map((l) => ({ id: l.id, name: l.name }));
    return this.clinicalVenues().map((v) => ({ id: v.id, name: v.name }));
  }

  protected onSessionTypeChange(): void {
    this.venueId = null;
  }

  /** Snaps `toPeriodId` up to `fromPeriodId` whenever the newly-picked start would otherwise sit
   *  after the current end, so the range never silently points backwards. */
  protected onFromPeriodChange(): void {
    if (this.fromPeriodId == null) return;
    if (this.toPeriodId == null || this.periodIndex(this.toPeriodId) < this.periodIndex(this.fromPeriodId)) {
      this.toPeriodId = this.fromPeriodId;
    }
  }

  private periodIndex(periodId: number): number {
    return this.periods().findIndex((p) => p.id === periodId);
  }

  /** The consecutive block of period ids from `fromPeriodId` to `toPeriodId`, inclusive -- both
   *  ends are picked from the same ordered {@link periods} list, so the range between their
   *  positions is exactly the "single consecutive block" the backend requires. Empty if either end
   *  isn't picked yet. */
  protected periodIdsForSubmit(): number[] {
    if (this.fromPeriodId == null || this.toPeriodId == null) return [];
    const all = this.periods();
    const fromIdx = this.periodIndex(this.fromPeriodId);
    const toIdx = this.periodIndex(this.toPeriodId);
    if (fromIdx < 0 || toIdx < 0 || toIdx < fromIdx) return [];
    return all.slice(fromIdx, toIdx + 1).map((p) => p.id);
  }

  protected canSubmitSingle(): boolean {
    const offering = this.selectedOffering();
    if (!offering || !this.occurrenceDate || !this.venueId || !this.requestedFacultyId
        || this.periodIdsForSubmit().length === 0) {
      return false;
    }
    return !this.isRecurring || (!!this.endDate && this.endDate >= this.occurrenceDate);
  }

  protected submitSingle(): void {
    const offering = this.selectedOffering();
    if (!this.canSubmitSingle() || !offering) return;
    this.saving.set(true);
    if (this.isRecurring) {
      this.submitRecurring(offering);
      return;
    }
    this.specialClassService.requestSingleSubject({
      occurrenceDate: this.occurrenceDate,
      periodIds: this.periodIdsForSubmit(),
      subjectId: offering.subjectId,
      courseOfferingId: offering.id,
      cohortSectionId: this.cohortSectionId,
      sessionType: this.sessionType,
      classroomId: this.sessionType === 'THEORY' ? this.venueId : null,
      labId: this.sessionType === 'LAB' ? this.venueId : null,
      clinicalVenueId: this.sessionType === 'CLINICAL' ? this.venueId : null,
      requestedFacultyId: this.requestedFacultyId!,
      reason: this.reason || null,
    }).subscribe({
      next: (created) => {
        const periodNote = created.length > 1 ? ` across ${created.length} periods` : '';
        if (this.approveImmediately && this.canApprove()) {
          this.approveJustCreated(created, periodNote);
        } else {
          this.toast.success(`Special class requested${periodNote} — awaiting admin approval`);
          this.saving.set(false);
          this.saved.emit();
        }
      },
      error: (err) => {
        this.toast.error(violationText(err) ?? 'Failed to request special class');
        this.saving.set(false);
      },
    });
  }

  private submitRecurring(offering: CourseOffering): void {
    this.specialClassService.requestRecurring({
      startDate: this.occurrenceDate,
      endDate: this.endDate,
      periodIds: this.periodIdsForSubmit(),
      subjectId: offering.subjectId,
      courseOfferingId: offering.id,
      cohortSectionId: this.cohortSectionId,
      sessionType: this.sessionType,
      classroomId: this.sessionType === 'THEORY' ? this.venueId : null,
      labId: this.sessionType === 'LAB' ? this.venueId : null,
      clinicalVenueId: this.sessionType === 'CLINICAL' ? this.venueId : null,
      requestedFacultyId: this.requestedFacultyId!,
      reason: this.reason || null,
    }).subscribe({
      next: (result) => {
        const skipped = result.skippedCount > 0
          ? ` (${result.skippedCount} week(s) skipped — not a non-instruction day)` : '';
        if (this.approveImmediately && this.canApprove() && result.created.length > 0) {
          this.approveJustCreated(result.created, ` (${result.created.length} occurrence(s))${skipped}`);
        } else {
          this.toast.success(`${result.created.length} occurrence(s) requested — awaiting admin approval${skipped}`);
          this.saving.set(false);
          this.saved.emit();
        }
      },
      error: (err) => {
        this.toast.error(violationText(err) ?? 'Failed to request recurring special class');
        this.saving.set(false);
      },
    });
  }

  /** Fires right after creation, as a genuinely separate API call to the same approve endpoint the
   *  Approval Queue itself uses (server-side @PreAuthorize is the real gate, not this button being
   *  shown) -- so the audit log still records two distinct actions/timestamps even though the admin
   *  only clicked once. A batch (more than one period) approves via the shared batch endpoint, same
   *  as the Approval Queue does for a multi-row request. If the approve call itself fails (e.g. the
   *  slot was taken by something else in the meantime), the request still stands as PENDING --
   *  never rolled back -- so it just needs approving normally from the queue instead. */
  private approveJustCreated(created: SpecialClassOccurrence[], periodNote: string): void {
    const batchId = created[0].requestBatchId;
    const approve$: Observable<unknown> = batchId
      ? this.specialClassService.approveBatch(batchId)
      : this.specialClassService.approve(created[0].id);
    approve$.subscribe({
      next: () => {
        this.toast.success(`Special class requested${periodNote} and approved`);
        this.saving.set(false);
        this.saved.emit();
      },
      error: () => {
        this.toast.warning(`Requested${periodNote}, but approving it right away failed — approve it from the Approval Queue instead`);
        this.saving.set(false);
        this.saved.emit();
      },
    });
  }

  protected canSubmitRepeat(): boolean {
    return !!(this.selectedTermInstanceId && this.targetDate && this.repeatCohortSectionId);
  }

  protected submitRepeat(): void {
    if (!this.canSubmitRepeat()) return;
    this.saving.set(true);
    this.specialClassService.requestDayRepeat({
      termInstanceId: this.selectedTermInstanceId!,
      sourceDayOfWeek: this.sourceDayOfWeek,
      targetDate: this.targetDate,
      cohortSectionId: this.repeatCohortSectionId!,
      reason: this.repeatReason || null,
    }).subscribe({
      next: (result) => {
        const skipped = result.skippedCount > 0 ? ` (${result.skippedCount} session(s) skipped — cohort unresolved)` : '';
        if (this.approveImmediately && this.canApprove() && result.created.length > 0) {
          this.approveJustCreated(result.created, ` (${result.created.length} session(s))${skipped}`);
        } else {
          this.toast.success(`${result.created.length} session(s) requested — awaiting admin approval${skipped}`);
          this.saving.set(false);
          this.saved.emit();
        }
      },
      error: (err) => {
        this.toast.error(violationText(err) ?? 'Failed to request day repeat');
        this.saving.set(false);
      },
    });
  }

  protected onClose(): void {
    this.closed.emit();
  }
}
