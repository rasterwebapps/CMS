import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpClient } from '@angular/common/http';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { EquipmentService } from '../equipment.service';
import { EquipmentRequest } from '../equipment.model';
import { environment } from '../../../../environments/environment';
import { ToastService } from '../../../core/toast/toast.service';
import { CmsTourButtonComponent } from '../../../shared/tour/tour-button.component';
import { TourService } from '../../../shared/tour/tour.service';
import { EQUIPMENT_FORM_TOUR, EQUIPMENT_FORM_FLOW_MAP } from '../../../shared/tour/tours/equipment.tours';
import { CmsPreviewCardComponent } from '../../../shared/preview-card/preview-card.component';
import { CmsTipsCardComponent, CmsTip } from '../../../shared/tips-card/tips-card.component';
import { CmsDateInputComponent } from '../../../shared/date-input/date-input.component';
import { scrollToFirstInvalid } from '../../../shared/utils/scroll-to-invalid';
import { noConsecutiveSpaces, noInternalSpaces, trimmedMinLength, cmsFieldError, stripSpaces } from '../../../shared/validators/cms-validators';

@Component({
  selector: 'app-equipment-form',
  standalone: true,
  imports: [
    RouterLink, ReactiveFormsModule,
    MatButtonModule, MatIconModule, MatProgressSpinnerModule,
    CmsTourButtonComponent, CmsPreviewCardComponent, CmsTipsCardComponent, CmsDateInputComponent,
  ],
  templateUrl: './equipment-form.component.html',
  styleUrl: './equipment-form.component.scss',
})
export class EquipmentFormComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly equipmentService = inject(EquipmentService);
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly tourService = inject(TourService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly loading = signal(false);
  protected readonly saving = signal(false);
  protected readonly isEditMode = signal(false);
  protected readonly pageTitle = signal('Add Equipment');
  protected readonly labs = signal<{ id: number; name: string }[]>([]);
  protected readonly categories = ['COMPUTER', 'NETWORKING', 'ELECTRONICS', 'MECHANICAL', 'GENERAL'];
  protected readonly statuses = ['AVAILABLE', 'IN_USE', 'UNDER_REPAIR', 'DAMAGED', 'DISPOSED'];

  // Preview signals
  protected readonly previewName     = signal('');
  protected readonly previewModel    = signal('');
  protected readonly previewSerial   = signal('');
  protected readonly previewLabId    = signal<number | null>(null);
  protected readonly previewCategory = signal<string>('');
  protected readonly previewStatus   = signal<string>('AVAILABLE');
  protected readonly previewCost     = signal<number | null>(null);
  protected readonly previewLabName  = computed(() => {
    const id = this.previewLabId();
    if (!id) return '';
    return this.labs().find(l => l.id === id)?.name ?? '';
  });

  protected readonly TIPS: CmsTip[] = [
    { icon: 'qr_code',     title: 'Serial Number', subtitle: 'Critical for warranty claims and asset tracking — match the manufacturer label.' },
    { icon: 'category',    title: 'Category',      subtitle: 'Group items so technicians can filter and report by class.' },
    { icon: 'event_busy',  title: 'Warranty',      subtitle: 'Setting an expiry date enables alerts in the inventory dashboard before it lapses.' },
  ];

  private itemId: number | null = null;

  protected readonly form: FormGroup = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(255), trimmedMinLength(2), noConsecutiveSpaces()]],
    model: ['', [Validators.maxLength(255)]],
    serialNumber: ['', [Validators.maxLength(100)]],
    labId: [null, Validators.required],
    category: ['', Validators.required],
    status: ['AVAILABLE'],
    purchaseDate: [''],
    purchaseCost: [null, [Validators.min(0)]],
    warrantyExpiry: [''],
  });

  constructor() {
    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(v => {
        this.previewName.set((v.name ?? '').trim());
        this.previewModel.set((v.model ?? '').trim());
        this.previewSerial.set((v.serialNumber ?? '').trim());
        this.previewLabId.set(v.labId ?? null);
        this.previewCategory.set(v.category ?? '');
        this.previewStatus.set(v.status ?? 'AVAILABLE');
        this.previewCost.set(v.purchaseCost != null && v.purchaseCost !== '' ? Number(v.purchaseCost) : null);
      });
  }

  ngOnInit(): void {
    this.tourService.register('equipment-form', EQUIPMENT_FORM_TOUR);
    this.tourService.registerFlowMap('equipment-form', EQUIPMENT_FORM_FLOW_MAP);
    this.http.get<{ id: number; name: string }[]>(`${environment.apiUrl}/labs`).subscribe({
      next: (data) => this.labs.set(data),
      error: () => { this.toast.error('Failed to load labs'); },
    });
    const id = this.route.snapshot.paramMap.get('id');
    if (id) {
      this.itemId = Number(id);
      this.isEditMode.set(true);
      this.pageTitle.set('Edit Equipment');
      this.loading.set(true);
      this.equipmentService.getById(this.itemId).subscribe({
        next: (item) => {
          this.form.patchValue({ name: item.name, model: item.model || '', serialNumber: item.serialNumber || '', labId: item.labId, category: item.category, status: item.status, purchaseDate: item.purchaseDate || '', purchaseCost: item.purchaseCost, warrantyExpiry: item.warrantyExpiry || '' });
          this.loading.set(false);
        },
        error: () => { this.toast.error('Failed to load'); void this.router.navigate(['/equipment']); },
      });
    }
  }

  protected onSubmit(): void {
    if (this.form.invalid) { scrollToFirstInvalid(this.form); return; }
    const v = this.form.value;
    const request: EquipmentRequest = { name: v.name.trim(), model: v.model?.trim() || undefined, serialNumber: v.serialNumber?.trim() || undefined, labId: v.labId, category: v.category, status: v.status || undefined, purchaseDate: v.purchaseDate || undefined, purchaseCost: v.purchaseCost ?? undefined, warrantyExpiry: v.warrantyExpiry || undefined };
    this.saving.set(true);
    const op$ = this.isEditMode() ? this.equipmentService.update(this.itemId!, request) : this.equipmentService.create(request);
    op$.subscribe({
      next: () => { this.toast.success(this.isEditMode() ? 'Updated' : 'Created'); void this.router.navigate(['/equipment']); },
      error: (err) => { this.toast.error(err?.error?.message ?? 'Failed to save'); this.saving.set(false); },
    });
  }

  protected getFieldError(field: string): string {
    const labels: Record<string, string> = {
      name: 'Equipment Name',
      model: 'Model',
      serialNumber: 'Serial Number',
      labId: 'Lab',
      category: 'Category',
      purchaseCost: 'Purchase Cost',
    };
    return cmsFieldError(this.form.get(field), labels[field] ?? field);
  }
}
