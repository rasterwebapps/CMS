import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { MatIconModule } from '@angular/material/icon';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

import { InrPipe } from '../../../../shared/pipes/inr.pipe';
import { AppDatePipe } from '../../../../shared/pipes/app-date.pipe';
import { CmsFlyoutPanelComponent } from '../../../../shared/flyout-panel/flyout-panel.component';
import { CmsDateInputComponent } from '../../../../shared/date-input/date-input.component';
import { ToastService } from '../../../../core/toast/toast.service';
import { PermissionService } from '../../../../core/permissions/permission.service';
import { ProgramService } from '../../../program/program.service';
import { Program } from '../../../program/program.model';
import { SpecialityService } from '../../../speciality/speciality.service';
import { Speciality } from '../../../speciality/speciality.model';
import { CashSettlementService } from '../../cash-settlement/cash-settlement.service';
import { CollectorStatusResponse } from '../../cash-settlement/cash-settlement.model';
import { MiscCashCollectionService } from '../misc-collection.service';
import {
  CreateCategoryRequest,
  MemberLineInput,
  MiscCollectionCategory,
  MiscCollectionDetail,
  MiscCollectionEntryMode,
  MiscCollectionEntryStatus,
  MiscCollectionFilter,
  MiscCollectionKpiSummary,
  MiscCollectionPaymentMode,
  MiscCollectionSourceType,
  MiscCollectionSummaryItem,
  RosterMember,
  SaveMiscCollectionRequest,
} from '../misc-collection.model';

type FormTab = 'STUDENT' | 'FACULTY' | 'SALE';

interface ChecklistRow {
  member: RosterMember;
  selected: boolean;
  amount: number | null;
  remarks: string;
}

@Component({
  selector: 'app-misc-collection-list',
  standalone: true,
  imports: [
    FormsModule,
    RouterLink,
    MatIconModule,
    MatCheckboxModule,
    MatProgressSpinnerModule,
    InrPipe,
    AppDatePipe,
    CmsFlyoutPanelComponent,
    CmsDateInputComponent,
  ],
  templateUrl: './misc-collection-list.component.html',
  styleUrl: './misc-collection-list.component.scss',
})
export class MiscCollectionListComponent implements OnInit {
  private readonly svc = inject(MiscCashCollectionService);
  private readonly settlementSvc = inject(CashSettlementService);
  private readonly programSvc = inject(ProgramService);
  private readonly specialitySvc = inject(SpecialityService);
  private readonly route = inject(ActivatedRoute);
  private readonly toast = inject(ToastService);
  private readonly perm = inject(PermissionService);

  // Permission Tier flags (strictly mapped to V581)
  protected readonly canCreate = computed(() => this.perm.has('MISC_COLLECTION_CREATE'));
  protected readonly canEdit = computed(() => this.perm.has('MISC_COLLECTION_EDIT'));
  protected readonly canConfirm = computed(() => this.perm.has('MISC_COLLECTION_CONFIRM'));
  protected readonly canVoid = computed(() => this.perm.has('MISC_COLLECTION_VOID'));
  protected readonly canExport = computed(() => this.perm.has('MISC_COLLECTION_EXPORT'));
  protected readonly canManageCategories = computed(() => this.perm.has('MISC_COLLECTION_CATEGORY_MANAGE'));

  // Register state
  protected readonly loading = signal(false);
  protected readonly busy = signal(false);
  protected readonly items = signal<MiscCollectionSummaryItem[]>([]);
  protected readonly totalElements = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly kpi = signal<MiscCollectionKpiSummary | null>(null);
  protected readonly collectorStatus = signal<CollectorStatusResponse | null>(null);
  protected readonly categories = signal<MiscCollectionCategory[]>([]);
  protected readonly programs = signal<Program[]>([]);
  protected readonly specialities = signal<Speciality[]>([]);

  // Filters
  protected search = '';
  protected filterCategoryId: number | null = null;
  protected filterSourceType: MiscCollectionSourceType | '' = '';
  protected filterEntryStatus: MiscCollectionEntryStatus | '' = '';
  protected filterPaymentMode: MiscCollectionPaymentMode | '' = '';
  protected filterSettlementStatus = '';
  protected filterFromDate = '';
  protected filterToDate = '';
  protected page = 0;
  protected readonly pageSize = 20;

  // Detail flyout
  protected readonly selectedDetail = signal<MiscCollectionDetail | null>(null);

  // Create / Edit Draft flyout
  protected readonly showFormFlyout = signal(false);
  protected readonly editingId = signal<number | null>(null);
  protected readonly editingRef = signal<string | null>(null);
  protected formTab: FormTab = 'STUDENT';
  protected studentScope: 'INDIVIDUAL' | 'CLASS' = 'INDIVIDUAL';
  protected facultyScope: 'INDIVIDUAL' | 'GROUP' = 'INDIVIDUAL';
  protected groupEntryMode: 'BULK_MEMBER_LIST' | 'LUMP_SUM' = 'LUMP_SUM';

  protected formCategoryId: number | null = null;
  protected formProgramId: number | null = null;
  protected formSemester: number | null = null;
  protected formStudentId: number | null = null;
  protected formSpecialityId: number | null = null;
  protected formFacultyId: number | null = null;
  protected formItemDescription = '';
  protected formItemQuantity: number | null = null;
  protected formItemUnit = '';
  protected formBuyerName = '';
  protected formBuyerPhone = '';
  protected formMemberCount = 1;
  protected formTotalAmount: number | null = null;
  protected formPaymentDate = this.todayIso();
  protected formPaymentMode: MiscCollectionPaymentMode = 'CASH';
  protected formTransactionRef = '';
  protected formRemarks = '';

  // Rosters & checklists
  protected readonly loadingRoster = signal(false);
  protected readonly studentOptions = signal<RosterMember[]>([]);
  protected readonly facultyOptions = signal<RosterMember[]>([]);
  protected readonly checklist = signal<ChecklistRow[]>([]);
  protected uniformAmount: number | null = null;

  // Confirm & Void modals
  protected readonly confirmTarget = signal<MiscCollectionDetail | null>(null);
  protected readonly voidTarget = signal<MiscCollectionSummaryItem | null>(null);
  protected voidReason = '';

  // Category manager flyout
  protected readonly showCategoryFlyout = signal(false);
  protected newCatCode = '';
  protected newCatName = '';
  protected newCatDesc = '';
  protected newCatSource: 'ALL' | 'STUDENT' | 'FACULTY' | 'SALE' = 'ALL';
  protected newCatOrder = 100;

  protected readonly filteredFormCategories = computed(() => {
    const tab = this.formTab;
    return this.categories().filter(
      (c) => c.active && (c.applicableSource === 'ALL' || c.applicableSource === tab)
    );
  });

  protected readonly selectedChecklistCount = computed(
    () => this.checklist().filter((r) => r.selected).length
  );

  protected readonly allChecklistSelected = computed(() => {
    const rows = this.checklist();
    return rows.length > 0 && rows.every((r) => r.selected);
  });

  protected readonly someChecklistSelected = computed(() => {
    const rows = this.checklist();
    const count = rows.filter((r) => r.selected).length;
    return count > 0 && count < rows.length;
  });

  protected readonly checklistTotalAmount = computed(() =>
    this.checklist()
      .filter((r) => r.selected && (r.amount ?? 0) > 0)
      .reduce((acc, r) => acc + Number(r.amount ?? 0), 0)
  );

  ngOnInit(): void {
    const qpStatus = this.route.snapshot.queryParamMap.get('entryStatus');
    if (qpStatus === 'DRAFT' || qpStatus === 'CONFIRMED' || qpStatus === 'VOIDED') {
      this.filterEntryStatus = qpStatus;
    }
    this.loadCategories();
    this.loadCollectorStatus();
    this.loadData();
    if (this.canCreate() || this.canEdit()) {
      this.programSvc.getAll().subscribe({ next: (list) => this.programs.set(list), error: () => {} });
      this.specialitySvc.getAll(true).subscribe({ next: (list) => this.specialities.set(list), error: () => {} });
    }
  }

  protected loadCategories(): void {
    this.svc.listCategories(false).subscribe({
      next: (list) => this.categories.set(list),
      error: () => {},
    });
  }

  protected loadCollectorStatus(): void {
    if (!this.canCreate() && !this.canConfirm()) return;
    this.settlementSvc.getMyStatus().subscribe({
      next: (st) => this.collectorStatus.set(st),
      error: () => {},
    });
  }

  protected loadData(): void {
    this.loading.set(true);
    const filter = this.currentFilter();
    this.svc.list(filter).subscribe({
      next: (res) => {
        this.items.set(res.content);
        this.totalElements.set(res.totalElements);
        this.totalPages.set(res.totalPages);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Failed to load miscellaneous collections.');
        this.loading.set(false);
      },
    });
    this.svc.getSummary(filter).subscribe({
      next: (sum) => this.kpi.set(sum),
      error: () => {},
    });
  }

  protected applyFilters(): void {
    this.page = 0;
    this.loadData();
  }

  protected resetFilters(): void {
    this.search = '';
    this.filterCategoryId = null;
    this.filterSourceType = '';
    this.filterEntryStatus = '';
    this.filterPaymentMode = '';
    this.filterSettlementStatus = '';
    this.filterFromDate = '';
    this.filterToDate = '';
    this.page = 0;
    this.loadData();
  }

  protected filterPendingDrafts(): void {
    this.filterEntryStatus = 'DRAFT';
    this.page = 0;
    this.loadData();
  }

  protected goToPage(p: number): void {
    if (p < 0 || p >= this.totalPages()) return;
    this.page = p;
    this.loadData();
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Detail Flyout
  // ─────────────────────────────────────────────────────────────────────────

  protected openDetail(item: MiscCollectionSummaryItem): void {
    this.busy.set(true);
    this.svc.getDetail(item.id).subscribe({
      next: (detail) => {
        this.selectedDetail.set(detail);
        this.busy.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Unable to load entry details.');
        this.busy.set(false);
      },
    });
  }

  protected closeDetail(): void {
    this.selectedDetail.set(null);
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Create / Edit Draft Form
  // ─────────────────────────────────────────────────────────────────────────

  protected openCreateForm(): void {
    this.editingId.set(null);
    this.editingRef.set(null);
    this.formTab = 'STUDENT';
    this.studentScope = 'INDIVIDUAL';
    this.facultyScope = 'INDIVIDUAL';
    this.groupEntryMode = 'LUMP_SUM';
    this.formCategoryId = this.pickDefaultCategory('STUDENT');
    this.formProgramId = null;
    this.formSemester = null;
    this.formStudentId = null;
    this.formSpecialityId = null;
    this.formFacultyId = null;
    this.formItemDescription = '';
    this.formItemQuantity = null;
    this.formItemUnit = '';
    this.formBuyerName = '';
    this.formBuyerPhone = '';
    this.formMemberCount = 1;
    this.formTotalAmount = null;
    this.formPaymentDate = this.todayIso();
    this.formPaymentMode = this.collectorStatus()?.eligibleToCollect === false ? 'UPI' : 'CASH';
    this.formTransactionRef = '';
    this.formRemarks = '';
    this.studentOptions.set([]);
    this.facultyOptions.set([]);
    this.checklist.set([]);
    this.uniformAmount = null;
    this.showFormFlyout.set(true);
  }

  protected openEditDraft(item: MiscCollectionSummaryItem): void {
    this.busy.set(true);
    this.svc.getDetail(item.id).subscribe({
      next: (detail) => {
        const c = detail.collection;
        this.editingId.set(c.id);
        this.editingRef.set(c.referenceNumber);
        this.formCategoryId = c.categoryId;
        this.formProgramId = detail.programId;
        this.formSemester = c.semester;
        this.formStudentId = detail.studentId;
        this.formSpecialityId = detail.specialityId;
        this.formFacultyId = detail.facultyId;
        this.formItemDescription = c.itemDescription ?? '';
        this.formItemQuantity = detail.itemQuantity;
        this.formItemUnit = detail.itemUnit ?? '';
        this.formBuyerName = c.buyerName ?? '';
        this.formBuyerPhone = detail.buyerPhone ?? '';
        this.formMemberCount = c.memberCount;
        this.formTotalAmount = c.totalAmount;
        this.formPaymentDate = c.paymentDate;
        this.formPaymentMode = c.paymentMode;
        this.formTransactionRef = c.transactionReference ?? '';
        this.formRemarks = c.remarks ?? '';
        this.checklist.set([]);

        if (c.sourceType === 'INDIVIDUAL_STUDENT') {
          this.formTab = 'STUDENT';
          this.studentScope = 'INDIVIDUAL';
          if (detail.programId) this.loadStudentRosterForForm();
        } else if (c.sourceType === 'STUDENT_CLASS') {
          this.formTab = 'STUDENT';
          this.studentScope = 'CLASS';
          this.groupEntryMode = c.entryMode === 'BULK_MEMBER_LIST' ? 'BULK_MEMBER_LIST' : 'LUMP_SUM';
          if (detail.programId) this.loadStudentRosterForForm(detail.members);
        } else if (c.sourceType === 'INDIVIDUAL_FACULTY') {
          this.formTab = 'FACULTY';
          this.facultyScope = 'INDIVIDUAL';
          this.loadFacultyRosterForForm();
        } else if (c.sourceType === 'FACULTY_GROUP') {
          this.formTab = 'FACULTY';
          this.facultyScope = 'GROUP';
          this.groupEntryMode = c.entryMode === 'BULK_MEMBER_LIST' ? 'BULK_MEMBER_LIST' : 'LUMP_SUM';
          this.loadFacultyRosterForForm(detail.members);
        } else {
          this.formTab = 'SALE';
        }

        this.selectedDetail.set(null);
        this.showFormFlyout.set(true);
        this.busy.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Unable to load draft for editing.');
        this.busy.set(false);
      },
    });
  }

  protected closeFormFlyout(): void {
    this.showFormFlyout.set(false);
  }

  protected switchFormTab(tab: FormTab): void {
    this.formTab = tab;
    this.formCategoryId = this.pickDefaultCategory(tab);
    this.checklist.set([]);
    if (tab === 'FACULTY' && this.facultyOptions().length === 0) {
      this.loadFacultyRosterForForm();
    }
  }

  protected loadStudentRosterForForm(existingMembers?: { memberId: number; amount: number; remarks: string | null }[]): void {
    if (!this.formProgramId) {
      this.studentOptions.set([]);
      this.checklist.set([]);
      return;
    }
    this.loadingRoster.set(true);
    this.svc.getStudentRoster(this.formProgramId, this.formSemester).subscribe({
      next: (list) => {
        this.studentOptions.set(list);
        const existingMap = new Map((existingMembers ?? []).map((m) => [m.memberId, m]));
        this.checklist.set(
          list.map((m) => {
            const prev = existingMap.get(m.id);
            return {
              member: m,
              selected: !!prev,
              amount: prev ? prev.amount : this.uniformAmount,
              remarks: prev?.remarks ?? '',
            };
          })
        );
        this.loadingRoster.set(false);
      },
      error: () => {
        this.loadingRoster.set(false);
      },
    });
  }

  protected loadFacultyRosterForForm(existingMembers?: { memberId: number; amount: number; remarks: string | null }[]): void {
    this.loadingRoster.set(true);
    this.svc.getFacultyRoster(this.formSpecialityId).subscribe({
      next: (list) => {
        this.facultyOptions.set(list);
        const existingMap = new Map((existingMembers ?? []).map((m) => [m.memberId, m]));
        this.checklist.set(
          list.map((m) => {
            const prev = existingMap.get(m.id);
            return {
              member: m,
              selected: !!prev,
              amount: prev ? prev.amount : this.uniformAmount,
              remarks: prev?.remarks ?? '',
            };
          })
        );
        this.loadingRoster.set(false);
      },
      error: () => {
        this.loadingRoster.set(false);
      },
    });
  }

  protected toggleAllChecklist(checked: boolean): void {
    this.checklist.update((rows) =>
      rows.map((r) => ({
        ...r,
        selected: checked,
        amount: checked && !r.amount && this.uniformAmount ? this.uniformAmount : r.amount,
      }))
    );
  }

  protected toggleChecklistRow(idx: number, checked: boolean): void {
    this.checklist.update((rows) =>
      rows.map((r, i) =>
        i === idx
          ? {
              ...r,
              selected: checked,
              amount: checked && !r.amount && this.uniformAmount ? this.uniformAmount : r.amount,
            }
          : r
      )
    );
  }

  protected applyUniformAmount(): void {
    if (!this.uniformAmount || this.uniformAmount <= 0) return;
    const amt = this.uniformAmount;
    this.checklist.update((rows) =>
      rows.map((r) => (r.selected ? { ...r, amount: amt } : r))
    );
  }

  protected saveDraft(openConfirmAfter = false): void {
    const req = this.buildSaveRequest();
    if (!req) return;

    this.busy.set(true);
    const id = this.editingId();
    const obs$ = id != null ? this.svc.updateDraft(id, req) : this.svc.saveDraft(req);

    obs$.subscribe({
      next: (saved) => {
        this.toast.success(
          id != null
            ? `Draft ${saved.collection.referenceNumber} updated.`
            : `Draft ${saved.collection.referenceNumber} saved. Review and confirm when ready.`
        );
        this.showFormFlyout.set(false);
        this.busy.set(false);
        this.loadData();
        this.loadCollectorStatus();
        if (openConfirmAfter && this.canConfirm()) {
          this.confirmTarget.set(saved);
        }
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Failed to save draft.');
        this.busy.set(false);
      },
    });
  }

  private buildSaveRequest(): SaveMiscCollectionRequest | null {
    if (!this.formCategoryId) {
      this.toast.error('Please select a collection category.');
      return null;
    }
    if (!this.formPaymentDate) {
      this.toast.error('Please select a payment date.');
      return null;
    }
    if ((this.formPaymentMode === 'UPI' || this.formPaymentMode === 'BANK_TRANSFER') && !this.formTransactionRef.trim()) {
      this.toast.error('Transaction Reference / UTR is mandatory for UPI and Bank Transfer.');
      return null;
    }

    let sourceType: MiscCollectionSourceType;
    let entryMode: MiscCollectionEntryMode = 'SINGLE';
    let members: MemberLineInput[] | undefined;

    if (this.formTab === 'STUDENT') {
      if (this.studentScope === 'INDIVIDUAL') {
        if (!this.formStudentId) {
          this.toast.error('Please select a student.');
          return null;
        }
        sourceType = 'INDIVIDUAL_STUDENT';
      } else {
        if (!this.formProgramId) {
          this.toast.error('Please select a program for Whole Class collection.');
          return null;
        }
        sourceType = 'STUDENT_CLASS';
        entryMode = this.groupEntryMode;
      }
    } else if (this.formTab === 'FACULTY') {
      if (this.facultyScope === 'INDIVIDUAL') {
        if (!this.formFacultyId) {
          this.toast.error('Please select a faculty member.');
          return null;
        }
        sourceType = 'INDIVIDUAL_FACULTY';
      } else {
        sourceType = 'FACULTY_GROUP';
        entryMode = this.groupEntryMode;
      }
    } else {
      if (!this.formItemDescription.trim() || !this.formBuyerName.trim()) {
        this.toast.error('Please enter both item/waste description and buyer name.');
        return null;
      }
      sourceType = 'WASTE_OR_ITEM_SALE';
    }

    if (entryMode === 'BULK_MEMBER_LIST') {
      const selected = this.checklist().filter((r) => r.selected);
      if (selected.length === 0) {
        this.toast.error('Please check at least one member in the checklist.');
        return null;
      }
      const invalid = selected.find((r) => !r.amount || r.amount <= 0);
      if (invalid) {
        this.toast.error(`Please enter a valid amount for ${invalid.member.fullName}.`);
        return null;
      }
      members = selected.map((r) => ({
        memberId: r.member.id,
        amount: Number(r.amount),
        remarks: r.remarks?.trim() || null,
      }));
    } else {
      if (!this.formTotalAmount || this.formTotalAmount <= 0) {
        this.toast.error('Please enter a valid amount greater than zero.');
        return null;
      }
    }

    return {
      categoryId: this.formCategoryId,
      sourceType,
      entryMode,
      studentId: sourceType === 'INDIVIDUAL_STUDENT' ? this.formStudentId : null,
      programId: this.formTab === 'STUDENT' ? this.formProgramId : null,
      semester: this.formTab === 'STUDENT' ? this.formSemester : null,
      facultyId: sourceType === 'INDIVIDUAL_FACULTY' ? this.formFacultyId : null,
      specialityId: this.formTab === 'FACULTY' ? this.formSpecialityId : null,
      itemDescription: sourceType === 'WASTE_OR_ITEM_SALE' ? this.formItemDescription.trim() : null,
      itemQuantity: sourceType === 'WASTE_OR_ITEM_SALE' ? this.formItemQuantity : null,
      itemUnit: sourceType === 'WASTE_OR_ITEM_SALE' ? this.formItemUnit.trim() || null : null,
      buyerName: sourceType === 'WASTE_OR_ITEM_SALE' ? this.formBuyerName.trim() : null,
      buyerPhone: sourceType === 'WASTE_OR_ITEM_SALE' ? this.formBuyerPhone.trim() || null : null,
      memberCount: entryMode === 'LUMP_SUM' ? Math.max(1, Number(this.formMemberCount || 1)) : 1,
      totalAmount: entryMode === 'BULK_MEMBER_LIST' ? this.checklistTotalAmount() : Number(this.formTotalAmount),
      paymentDate: this.formPaymentDate,
      paymentMode: this.formPaymentMode,
      transactionReference: this.formTransactionRef.trim() || null,
      remarks: this.formRemarks.trim() || null,
      members,
    };
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Confirm & Admin Void Modals
  // ─────────────────────────────────────────────────────────────────────────

  protected openConfirmModal(item: MiscCollectionSummaryItem): void {
    this.busy.set(true);
    this.svc.getDetail(item.id).subscribe({
      next: (detail) => {
        this.confirmTarget.set(detail);
        this.busy.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Unable to load draft for confirmation.');
        this.busy.set(false);
      },
    });
  }

  protected executeConfirm(): void {
    const target = this.confirmTarget();
    if (!target) return;
    this.busy.set(true);
    this.svc.confirm(target.collection.id).subscribe({
      next: (confirmed) => {
        const msg =
          confirmed.collection.paymentMode === 'CASH'
            ? `${confirmed.collection.referenceNumber} confirmed and added to My Cash Drawer.`
            : `${confirmed.collection.referenceNumber} confirmed (${confirmed.collection.paymentMode}).`;
        this.toast.success(msg);
        this.confirmTarget.set(null);
        this.selectedDetail.set(null);
        this.busy.set(false);
        this.loadData();
        this.loadCollectorStatus();
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Failed to confirm entry.');
        this.busy.set(false);
      },
    });
  }

  protected openVoidModal(item: MiscCollectionSummaryItem): void {
    this.voidTarget.set(item);
    this.voidReason = '';
  }

  protected executeVoid(): void {
    const target = this.voidTarget();
    if (!target) return;
    if (this.voidReason.trim().length < 10) {
      this.toast.error('Please enter a void reason of at least 10 characters.');
      return;
    }
    this.busy.set(true);
    this.svc.voidEntry(target.id, this.voidReason.trim()).subscribe({
      next: (voided) => {
        this.toast.success(`${voided.collection.referenceNumber} has been voided and audit-logged.`);
        this.voidTarget.set(null);
        this.selectedDetail.set(null);
        this.busy.set(false);
        this.loadData();
        this.loadCollectorStatus();
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Failed to void entry.');
        this.busy.set(false);
      },
    });
  }

  protected isVoidable(item: MiscCollectionSummaryItem): boolean {
    return (
      this.canVoid() &&
      item.entryStatus !== 'VOIDED' &&
      (item.settlementStatus === 'NOT_CONFIRMED' ||
        item.settlementStatus === 'UNSETTLED' ||
        item.settlementStatus === 'NOT_APPLICABLE')
    );
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Category Manager & Export
  // ─────────────────────────────────────────────────────────────────────────

  protected openCategoryManager(): void {
    this.newCatCode = '';
    this.newCatName = '';
    this.newCatDesc = '';
    this.newCatSource = 'ALL';
    this.newCatOrder = 100;
    this.showCategoryFlyout.set(true);
  }

  protected createCategory(): void {
    if (!this.newCatCode.trim() || !this.newCatName.trim()) {
      this.toast.error('Category code and name are required.');
      return;
    }
    const req: CreateCategoryRequest = {
      code: this.newCatCode.trim(),
      name: this.newCatName.trim(),
      description: this.newCatDesc.trim() || null,
      applicableSource: this.newCatSource,
      displayOrder: this.newCatOrder,
    };
    this.busy.set(true);
    this.svc.createCategory(req).subscribe({
      next: () => {
        this.toast.success('Category created.');
        this.newCatCode = '';
        this.newCatName = '';
        this.newCatDesc = '';
        this.busy.set(false);
        this.loadCategories();
      },
      error: (err: HttpErrorResponse) => {
        this.toast.error(err.error?.message || 'Failed to create category.');
        this.busy.set(false);
      },
    });
  }

  protected toggleCategoryActive(cat: MiscCollectionCategory): void {
    this.svc
      .updateCategory(cat.id, {
        name: cat.name,
        description: cat.description,
        applicableSource: cat.applicableSource,
        active: !cat.active,
        displayOrder: cat.displayOrder,
      })
      .subscribe({
        next: () => {
          this.toast.success(`${cat.name} ${cat.active ? 'deactivated' : 'activated'}.`);
          this.loadCategories();
        },
        error: (err: HttpErrorResponse) => {
          this.toast.error(err.error?.message || 'Failed to update category.');
        },
      });
  }

  protected exportCsv(): void {
    this.svc.exportCsv(this.currentFilter()).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `misc-cash-collections-${this.todayIso()}.csv`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.toast.error('Failed to export CSV.'),
    });
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Helpers
  // ─────────────────────────────────────────────────────────────────────────

  protected sourceLabel(src: MiscCollectionSourceType): string {
    switch (src) {
      case 'INDIVIDUAL_STUDENT': return 'Student (Individual)';
      case 'STUDENT_CLASS': return 'Student (Whole Class)';
      case 'INDIVIDUAL_FACULTY': return 'Faculty (Individual)';
      case 'FACULTY_GROUP': return 'Faculty (Group)';
      case 'WASTE_OR_ITEM_SALE': return 'Waste / Item Sale';
    }
  }

  protected settlementLabel(status: string): string {
    switch (status) {
      case 'NOT_CONFIRMED': return 'Awaiting Confirm';
      case 'UNSETTLED': return 'In Drawer (Unsettled)';
      case 'PENDING_PEER_HANDOVER': return 'Handover Pending';
      case 'IN_SETTLEMENT': return 'In Settlement';
      case 'SETTLED': return 'Settled (Accounts)';
      case 'BANK_DEPOSITED': return 'Bank Deposited';
      case 'NOT_APPLICABLE': return 'Digital (Realized)';
      case 'VOIDED': return 'Voided';
      default: return status;
    }
  }

  private pickDefaultCategory(tab: FormTab): number | null {
    const match = this.categories().find(
      (c) => c.active && (c.applicableSource === tab || c.applicableSource === 'ALL')
    );
    return match ? match.id : null;
  }

  private currentFilter(): MiscCollectionFilter {
    return {
      categoryId: this.filterCategoryId,
      sourceType: this.filterSourceType || null,
      entryStatus: this.filterEntryStatus || null,
      paymentMode: this.filterPaymentMode || null,
      settlementStatus: this.filterSettlementStatus || null,
      fromDate: this.filterFromDate || null,
      toDate: this.filterToDate || null,
      search: this.search,
      page: this.page,
      size: this.pageSize,
    };
  }

  private todayIso(): string {
    const d = new Date();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    return `${d.getFullYear()}-${mm}-${dd}`;
  }
}
