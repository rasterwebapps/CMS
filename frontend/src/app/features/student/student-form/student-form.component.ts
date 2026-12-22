import { Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../../environments';
import { StudentService } from '../student.service';
import {
  ENQUIRY_ADMISSION_CATEGORY_OPTIONS,
  FINAL_ADMISSION_CATEGORY_OPTIONS,
  formatAdmissionCategory,
  StudentRequest,
  STUDENT_BANK_ACCOUNT_TYPE_OPTIONS,
} from '../student.model';
import {
  AdmissionCategoryConfirmDialogComponent,
  AdmissionCategoryConfirmDialogData,
} from '../admission-category-confirm-dialog/admission-category-confirm-dialog.component';
import {
  CounsellingStateConfirmDialogComponent,
  CounsellingStateConfirmDialogData,
} from '../../../shared/counselling-state-confirm-dialog/counselling-state-confirm-dialog.component';
import {
  getCounsellingStateWarning,
  isCounsellingCategory,
} from '../../../shared/utils/counselling-state.util';
import { CommunityService } from '../../community/community.service';
import { BloodGroupService } from '../../blood-group/blood-group.service';
import { Community } from '../../community/community.model';
import { BloodGroup } from '../../blood-group/blood-group.model';
import { CmsTourButtonComponent } from '../../../shared/tour/tour-button.component';
import { TourService } from '../../../shared/tour/tour.service';
import { STUDENT_FORM_TOUR, STUDENT_FORM_FLOW_MAP } from '../../../shared/tour/tours/student.tours';
import { ToastService } from '../../../core/toast/toast.service';
import { CmsPreviewCardComponent } from '../../../shared/preview-card/preview-card.component';
import { CmsTipsCardComponent, CmsTip } from '../../../shared/tips-card/tips-card.component';
import { CmsCountryStateDistrictSelectorComponent } from '../../../shared/country-state-district-selector/country-state-district-selector.component';
import { CmsDateInputComponent } from '../../../shared/date-input/date-input.component';
import { scrollToFirstInvalid } from '../../../shared/utils/scroll-to-invalid';

interface Program {
  id: number;
  name: string;
}

@Component({
  selector: 'app-student-form',
  standalone: true,
  imports: [
    RouterLink,
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatIconModule,
    MatProgressSpinnerModule,
    CmsTourButtonComponent,
    CmsPreviewCardComponent,
    CmsTipsCardComponent,
    CmsCountryStateDistrictSelectorComponent,
    CmsDateInputComponent,
  ],
  templateUrl: './student-form.component.html',
  styleUrl: './student-form.component.scss',
})
export class StudentFormComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly studentService = inject(StudentService);
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly tourService = inject(TourService);
  private readonly communityService = inject(CommunityService);
  private readonly bloodGroupService = inject(BloodGroupService);
  private readonly dialog = inject(MatDialog);

  protected readonly bankAccountTypeOptions = STUDENT_BANK_ACCOUNT_TYPE_OPTIONS;

  /** Student Explorer list filters/page/sort carried forward via query params, restored on Back/Cancel/Save. */
  protected readonly backQueryParams = this.route.snapshot.queryParams;

  protected readonly loading = signal(false);
  protected readonly saving = signal(false);
  protected readonly isEditMode = signal(false);
  protected readonly pageTitle = signal('Add Student');
  protected readonly programs = signal<Program[]>([]);
  protected readonly communities = signal<Community[]>([]);
  protected readonly bloodGroups = signal<BloodGroup[]>([]);

  protected readonly statusOptions = ['ACTIVE', 'INACTIVE', 'ON_LEAVE', 'SUSPENDED', 'GRADUATED', 'WITHDRAWN', 'EXPELLED'];
  protected readonly genderOptions = ['MALE', 'FEMALE', 'OTHER'];
  protected readonly enquiryAdmissionCategoryOptions = ENQUIRY_ADMISSION_CATEGORY_OPTIONS;
  protected readonly finalAdmissionCategoryOptions = FINAL_ADMISSION_CATEGORY_OPTIONS;
  protected readonly canEditFinalAdmissionCategory = signal(true);
  protected readonly selectedState = signal('');
  protected readonly selectedFinalCategory = signal('');
  protected readonly counsellingStateWarning = computed(() => {
    const cat = this.selectedFinalCategory();
    if (!isCounsellingCategory(cat)) return null;
    return getCounsellingStateWarning(
      formatAdmissionCategory(cat),
      this.selectedState(),
      'student',
    );
  });
  private initialFinalAdmissionCategory = '';
  private initialState = '';

  // Preview signals
  protected readonly previewFirstName = signal('');
  protected readonly previewLastName = signal('');
  protected readonly previewRoll = signal('');
  protected readonly previewEmail = signal('');
  protected readonly previewPhone = signal('');
  protected readonly previewProgramId = signal<number | null>(null);
  protected readonly previewSemester = signal<number | null>(null);
  protected readonly previewLabBatch = signal('');
  protected readonly previewStatus = signal('ACTIVE');
  protected readonly previewBloodGroup = signal('');

  protected readonly previewFullName = computed(() => {
    const f = this.previewFirstName();
    const l = this.previewLastName();
    return `${f} ${l}`.trim();
  });
  protected readonly previewInitials = computed(() => {
    const f = this.previewFirstName();
    const l = this.previewLastName();
    return ((f[0] || '') + (l[0] || '')).toUpperCase() || '?';
  });
  protected readonly previewProgramName = computed(() => {
    const p = this.programs().find(x => x.id === this.previewProgramId());
    return p ? p.name : '';
  });

  protected readonly TIPS: CmsTip[] = [
    { icon: 'badge',          title: 'Roll Number',   subtitle: 'Use the program-prefixed roll (e.g. CS2024001) to keep batches sortable.' },
    { icon: 'school',         title: 'Program & Sem', subtitle: 'Both required — used for fee allocation and lab grouping.' },
    { icon: 'family_restroom',title: 'Family Details',subtitle: 'Parent mobile is essential for attendance and fee notifications.' },
  ];

  private studentId: number | null = null;

  protected readonly form: FormGroup = this.fb.group({
    rollNumber: ['', [Validators.required, Validators.maxLength(50)]],
    universityRegistrationNumber: ['', [Validators.maxLength(50)]],
    umisNumber: ['', [Validators.maxLength(50)]],
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    phone: [''],
    programId: [null, [Validators.required]],
    yearOfStudy: [1, [Validators.required, Validators.min(1), Validators.max(12)]],
    admissionDate: ['', [Validators.required]],
    labBatch: [''],
    status: ['ACTIVE', Validators.required],
    admissionCategory: ['', Validators.required],
    finalAdmissionCategory: ['', Validators.required],
    dateOfBirth: [''],
    gender: ['', Validators.required],
    nationality: [''],
    religion: [''],
    communityCategory: [''],
    caste: [''],
    bloodGroup: [''],
    physicalDisability: [false],
    fatherName: [''],
    fatherPhone: [''],
    fatherEmail: ['', Validators.email],
    motherName: [''],
    motherPhone: [''],
    motherEmail: ['', Validators.email],
    isFirstGraduate: [false],
    fatherEducation: [''],
    motherEducation: [''],
    country: [null as number | null],
    postalAddress: [''],
    street: [''],
    city: [''],
    district: [''],
    state: [''],
    pincode: [''],
    bankAccountHolder: [''],
    bankAccountNumber: [''],
    bankIfscCode: [''],
    bankBranch: [''],
    bankName: [''],
    bankAccountType: [null as string | null],
  });

  constructor() {
    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(v => {
        this.previewFirstName.set((v.firstName ?? '').trim());
        this.previewLastName.set((v.lastName ?? '').trim());
        this.previewRoll.set((v.rollNumber ?? '').trim());
        this.previewEmail.set((v.email ?? '').trim());
        this.previewPhone.set((v.phone ?? '').trim());
        this.previewProgramId.set(v.programId ?? null);
        this.previewSemester.set(v.yearOfStudy != null && v.yearOfStudy !== '' ? Number(v.yearOfStudy) : null);
        this.previewLabBatch.set((v.labBatch ?? '').trim());
        this.previewStatus.set(v.status || 'ACTIVE');
        this.previewBloodGroup.set(v.bloodGroup || '');
        this.syncStateAndCategorySignals();
      });

    this.form.get('admissionCategory')?.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((enquiryCat: string) => {
        if (!this.isEditMode()) {
          const finalCtrl = this.form.get('finalAdmissionCategory');
          if (finalCtrl && (!finalCtrl.dirty || !finalCtrl.value)) {
            finalCtrl.setValue(enquiryCat || '', { emitEvent: false });
          }
        }
        this.syncStateAndCategorySignals();
      });

    this.form.get('yearOfStudy')?.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((yr) => {
        if (this.isEditMode() && this.canEditFinalAdmissionCategory()) {
          const finalCtrl = this.form.get('finalAdmissionCategory');
          if (!finalCtrl) return;
          if (Number(yr) === 1) {
            finalCtrl.enable({ emitEvent: false });
          } else {
            finalCtrl.setValue(this.initialFinalAdmissionCategory, { emitEvent: false });
            finalCtrl.disable({ emitEvent: false });
          }
          this.syncStateAndCategorySignals();
        }
      });
  }

  ngOnInit(): void {
    this.tourService.register('student-form', STUDENT_FORM_TOUR);
    this.tourService.registerFlowMap('student-form', STUDENT_FORM_FLOW_MAP);
    this.loadPrograms();
    this.communityService.getActiveCommunities().subscribe({
      next: (data) => this.communities.set(data),
    });
    this.bloodGroupService.getActiveBloodGroups().subscribe({
      next: (data) => this.bloodGroups.set(data),
    });
    const idParam = this.route.snapshot.paramMap.get('id');
    if (idParam) {
      this.studentId = Number(idParam);
      this.isEditMode.set(true);
      this.pageTitle.set('Edit Student');
      this.form.get('admissionCategory')?.disable({ emitEvent: false });
      this.loadStudent();
    }
  }

  protected onSubmit(): void {
    if (this.form.invalid) {
      scrollToFirstInvalid(this.form);
      return;
    }

    const v = this.form.getRawValue();
    const request: StudentRequest = {
      rollNumber: v.rollNumber.trim(),
      universityRegistrationNumber: v.universityRegistrationNumber?.trim() || undefined,
      umisNumber: v.umisNumber?.trim() || undefined,
      firstName: v.firstName.trim(),
      lastName: v.lastName.trim(),
      email: v.email.trim(),
      phone: v.phone?.trim() || undefined,
      programId: v.programId,
      yearOfStudy: v.yearOfStudy,
      admissionDate: v.admissionDate,
      labBatch: v.labBatch?.trim() || undefined,
      status: v.status || undefined,
      admissionCategory: v.admissionCategory || undefined,
      finalAdmissionCategory: v.finalAdmissionCategory || v.admissionCategory || undefined,
      dateOfBirth: v.dateOfBirth || undefined,
      gender: v.gender || undefined,
      nationality: v.nationality?.trim() || undefined,
      religion: v.religion?.trim() || undefined,
      communityCategory: v.communityCategory || undefined,
      caste: v.caste?.trim() || undefined,
      bloodGroup: v.bloodGroup || undefined,
      physicalDisability: !!v.physicalDisability,
      fatherName: v.fatherName?.trim() || undefined,
      fatherPhone: v.fatherPhone?.trim() || undefined,
      fatherEmail: v.fatherEmail?.trim() || undefined,
      motherName: v.motherName?.trim() || undefined,
      motherPhone: v.motherPhone?.trim() || undefined,
      motherEmail: v.motherEmail?.trim() || undefined,
      isFirstGraduate: !!v.isFirstGraduate,
      fatherEducation: v.fatherEducation?.trim() || undefined,
      motherEducation: v.motherEducation?.trim() || undefined,
      address: {
        countryId: v.country || undefined,
        postalAddress: v.postalAddress?.trim() || undefined,
        street: v.street?.trim() || undefined,
        city: v.city?.trim() || undefined,
        district: v.district?.trim() || undefined,
        state: v.state?.trim() || undefined,
        pincode: v.pincode?.trim() || undefined,
      },
      bankAccountHolder: v.bankAccountHolder?.trim() || undefined,
      bankAccountNumber: v.bankAccountNumber?.trim() || undefined,
      bankIfscCode: v.bankIfscCode?.trim()?.toUpperCase() || undefined,
      bankBranch: v.bankBranch?.trim() || undefined,
      bankName: v.bankName?.trim() || undefined,
      bankAccountType: v.bankAccountType || undefined,
    };

    if (
      this.isEditMode()
      && v.finalAdmissionCategory
      && v.finalAdmissionCategory !== this.initialFinalAdmissionCategory
    ) {
      const dialogData: AdmissionCategoryConfirmDialogData = {
        studentName: `${v.firstName.trim()} ${v.lastName.trim()}`.trim(),
        enquiryCategory: v.admissionCategory || this.initialFinalAdmissionCategory,
        oldFinalCategory: this.initialFinalAdmissionCategory,
        newFinalCategory: v.finalAdmissionCategory,
        studentState: v.state?.trim() || null,
      };
      const ref = this.dialog.open(AdmissionCategoryConfirmDialogComponent, {
        data: dialogData,
        width: '520px',
        maxWidth: '95vw',
        disableClose: true,
      });
      ref.afterClosed().subscribe((reason: string | null | undefined) => {
        if (!reason) return;
        this.saveStudent({
          ...request,
          admissionCategoryChangeReason: reason,
        });
      });
      return;
    }

    const effectiveFinal = v.finalAdmissionCategory || v.admissionCategory || '';
    const trimmedState = (v.state ?? '').trim();
    const stateWarning = isCounsellingCategory(effectiveFinal)
      ? getCounsellingStateWarning(formatAdmissionCategory(effectiveFinal), trimmedState, 'student')
      : null;

    if (stateWarning && (!this.isEditMode() || trimmedState !== this.initialState)) {
      const dialogData: CounsellingStateConfirmDialogData = {
        title: 'Confirm Counselling Category for Non-Tamil Nadu State',
        personLabel: 'Student',
        personName: `${v.firstName.trim()} ${v.lastName.trim()}`.trim(),
        categoryFieldLabel: 'Admission Category (Final)',
        categoryValueLabel: formatAdmissionCategory(effectiveFinal),
        stateName: trimmedState || null,
        warningMessage: stateWarning,
        confirmText: this.isEditMode() ? 'Confirm & Update Student' : 'Confirm & Create Student',
      };
      const ref = this.dialog.open(CounsellingStateConfirmDialogComponent, {
        data: dialogData,
        width: '500px',
        maxWidth: '95vw',
        disableClose: true,
      });
      ref.afterClosed().subscribe((confirmed: boolean | undefined) => {
        if (!confirmed) return;
        this.saveStudent(request);
      });
      return;
    }

    this.saveStudent(request);
  }

  private saveStudent(request: StudentRequest): void {
    this.saving.set(true);

    const operation$ = this.isEditMode()
      ? this.studentService.update(this.studentId!, request)
      : this.studentService.create(request);

    operation$.subscribe({
      next: () => {
        const message = this.isEditMode()
          ? 'Student updated successfully'
          : 'Student created successfully';
        this.toast.success(message);
        void this.router.navigate(['/students'], { queryParams: this.backQueryParams });
      },
      error: (err) => {
        const message = err?.error?.message ?? (this.isEditMode()
          ? 'Failed to update student'
          : 'Failed to create student');
        this.toast.error(message);
        this.saving.set(false);
      },
    });
  }

  protected getErrorMessage(fieldName: string): string {
    const control = this.form.get(fieldName);
    if (!control?.errors) return '';
    if (control.errors['required']) return `${this.getFieldLabel(fieldName)} is required`;
    if (control.errors['email']) return 'Invalid email address';
    if (control.errors['min']) return `${this.getFieldLabel(fieldName)} is too small`;
    if (control.errors['max']) return `${this.getFieldLabel(fieldName)} is too large`;
    if (control.errors['maxlength']) {
      return `${this.getFieldLabel(fieldName)} must be at most ${control.errors['maxlength'].requiredLength} characters`;
    }
    return '';
  }

  private getFieldLabel(fieldName: string): string {
    const labels: Record<string, string> = {
      rollNumber: 'Roll Number',
      firstName: 'First Name',
      lastName: 'Last Name',
      email: 'Email',
      programId: 'Program',
      yearOfStudy: 'Year of Study',
      admissionDate: 'Admission Date',
      status: 'Status',
      admissionCategory: 'Admission Category (Enquiry)',
      finalAdmissionCategory: 'Admission Category (Final)',
      gender: 'Gender',
    };
    return labels[fieldName] || fieldName;
  }

  private loadPrograms(): void {
    this.http.get<Program[]>(`${environment.apiUrl}/programs`).subscribe({
      next: (programs) => this.programs.set(programs),
      error: () => this.toast.error('Failed to load programs'),
    });
  }

  private loadStudent(): void {
    if (!this.studentId) return;
    this.loading.set(true);
    this.studentService.getById(this.studentId).subscribe({
      next: (student) => {
        const enquiryCat = student.admissionCategory || '';
        const finalCat = student.finalAdmissionCategory || enquiryCat;
        this.initialFinalAdmissionCategory = finalCat;
        this.initialState = (student.state || '').trim();
        const canEditFinal = student.canEditFinalAdmissionCategory ?? (student.yearOfStudy === 1);
        this.canEditFinalAdmissionCategory.set(canEditFinal);

        this.form.patchValue({
          rollNumber: student.rollNumber,
          universityRegistrationNumber: student.universityRegistrationNumber || '',
          umisNumber: student.umisNumber || '',
          firstName: student.firstName,
          lastName: student.lastName,
          email: student.email,
          phone: student.phone || '',
          programId: student.programId,
          yearOfStudy: student.yearOfStudy,
          admissionDate: student.admissionDate,
          labBatch: student.labBatch || '',
          status: student.status,
          admissionCategory: enquiryCat,
          finalAdmissionCategory: finalCat,
          dateOfBirth: student.dateOfBirth || '',
          gender: student.gender || '',
          nationality: student.nationality || '',
          religion: student.religion || '',
          communityCategory: student.communityCategory || '',
          caste: student.caste || '',
          bloodGroup: student.bloodGroup || '',
          physicalDisability: !!student.physicalDisability,
          fatherName: student.fatherName || '',
          fatherPhone: student.fatherPhone || '',
          fatherEmail: student.fatherEmail || '',
          motherName: student.motherName || '',
          motherPhone: student.motherPhone || '',
          motherEmail: student.motherEmail || '',
          isFirstGraduate: !!student.isFirstGraduate,
          fatherEducation: student.fatherEducation || '',
          motherEducation: student.motherEducation || '',
          postalAddress: student.postalAddress || '',
          street: student.street || '',
          city: student.city || '',
          country: student.countryId ?? null,
          district: student.district || '',
          state: student.state || '',
          pincode: student.pincode || '',
          bankAccountHolder: student.bankAccountHolder || '',
          bankAccountNumber: student.bankAccountNumber || '',
          bankIfscCode: student.bankIfscCode || '',
          bankBranch: student.bankBranch || '',
          bankName: student.bankName || '',
          bankAccountType: student.bankAccountType || null,
        });
        this.form.get('admissionCategory')?.disable({ emitEvent: false });
        if (canEditFinal && student.yearOfStudy === 1) {
          this.form.get('finalAdmissionCategory')?.enable({ emitEvent: false });
        } else {
          this.form.get('finalAdmissionCategory')?.disable({ emitEvent: false });
        }
        this.syncStateAndCategorySignals();
        this.loading.set(false);
      },
      error: () => {
        this.toast.error('Failed to load student');
        void this.router.navigate(['/students'], { queryParams: this.backQueryParams });
      },
    });
  }

  private syncStateAndCategorySignals(): void {
    const raw = this.form.getRawValue();
    this.selectedState.set((raw.state ?? '').trim());
    this.selectedFinalCategory.set(raw.finalAdmissionCategory || raw.admissionCategory || '');
  }
}
