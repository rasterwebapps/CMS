import { Component, inject, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { StockService } from '../stock.service';
import { StockMovementRequest, StockTxnType } from '../stock.model';
import { ProductService } from '../../product/product.service';
import { Product } from '../../product/product.model';
import { ProductVariantService } from '../../product/product-variant/product-variant.service';
import { ProductVariant } from '../../product/product-variant/product-variant.model';
import { InventoryLocationService } from '../../location/inventory-location.service';
import { InventoryLocation } from '../../location/inventory-location.model';
import { InventoryRackService } from '../../rack/inventory-rack.service';
import { InventoryBin } from '../../rack/inventory-rack.model';
import { ToastService } from '../../../../core/toast/toast.service';
import { scrollToFirstInvalid } from '../../../../shared/utils/scroll-to-invalid';
import { cmsFieldError } from '../../../../shared/validators/cms-validators';
import { CmsDateInputComponent } from '../../../../shared/date-input/date-input.component';

@Component({
  selector: 'app-stock-movement-form',
  standalone: true,
  imports: [
    RouterLink,
    ReactiveFormsModule,
    MatButtonModule,
    MatProgressSpinnerModule,
    CmsDateInputComponent,
  ],
  templateUrl: './stock-movement-form.component.html',
  styleUrl: './stock-movement-form.component.scss',
})
export class StockMovementFormComponent implements OnInit {
  private readonly fb              = inject(FormBuilder);
  private readonly router          = inject(Router);
  private readonly stockService    = inject(StockService);
  private readonly productService  = inject(ProductService);
  private readonly variantService  = inject(ProductVariantService);
  private readonly locationService = inject(InventoryLocationService);
  private readonly rackService     = inject(InventoryRackService);
  private readonly toast           = inject(ToastService);

  protected readonly saving    = signal(false);
  protected readonly products  = signal<Product[]>([]);
  protected readonly locations = signal<InventoryLocation[]>([]);
  protected readonly variants  = signal<ProductVariant[]>([]);
  protected readonly bins      = signal<InventoryBin[]>([]);

  protected readonly txnTypes: { value: StockTxnType; label: string; hint: string }[] = [
    { value: 'RECEIPT', label: 'Receipt', hint: 'New stock coming in (e.g. an opening balance, until Procurement/GRN exist)' },
    { value: 'ADJUSTMENT', label: 'Adjustment', hint: 'Correcting a count — found extra or found missing' },
    { value: 'DISPOSAL', label: 'Disposal', hint: 'Stock written off (expired, damaged, scrapped)' },
  ];

  protected readonly form: FormGroup = this.fb.group({
    productId:       [null as number | null, [Validators.required]],
    variantId:       [null as number | null],
    locationId:      [null as number | null, [Validators.required]],
    binId:           [null as number | null],
    txnType:         ['RECEIPT' as StockTxnType, [Validators.required]],
    direction:       ['INCREASE' as 'INCREASE' | 'DECREASE'],
    quantity:        [null as number | null, [Validators.required, Validators.min(0.001)]],
    unitCost:        [null as number | null, [Validators.min(0)]],
    batchOrSerialNo: [''],
    expiryDate:      [''],
    notes:           ['', [Validators.maxLength(500)]],
  });

  ngOnInit(): void {
    this.productService.getPage({ page: 0, size: 500 }).subscribe({ next: (p) => this.products.set(p.content) });
    this.locationService.getAll(true).subscribe({ next: (l) => this.locations.set(l) });

    this.form.get('productId')?.valueChanges.subscribe((productId: number | null) => {
      this.form.get('variantId')?.setValue(null);
      this.variants.set([]);
      if (!productId) return;
      this.variantService.findByProduct(productId).subscribe({
        next: (variants) => {
          const active = variants.filter(v => v.isActive);
          this.variants.set(active);
          const variantControl = this.form.get('variantId');
          variantControl?.setValidators(active.length > 0 ? [Validators.required] : []);
          variantControl?.updateValueAndValidity();
        },
      });
    });

    this.form.get('locationId')?.valueChanges.subscribe((locationId: number | null) => {
      this.form.get('binId')?.setValue(null);
      this.bins.set([]);
      if (!locationId) return;
      this.rackService.getBins(undefined, locationId, true).subscribe({ next: (bins) => this.bins.set(bins) });
    });
  }

  protected getErrorMessage(fieldName: string): string {
    const labels: Record<string, string> = { productId: 'Product', variantId: 'Variant', locationId: 'Location', quantity: 'Quantity' };
    return cmsFieldError(this.form.get(fieldName), labels[fieldName] ?? fieldName);
  }

  protected onSubmit(): void {
    if (this.form.invalid) {
      scrollToFirstInvalid(this.form);
      return;
    }

    const v = this.form.value;
    const request: StockMovementRequest = {
      productId: v.productId,
      variantId: v.variantId ?? undefined,
      locationId: v.locationId,
      binId: v.binId ?? undefined,
      txnType: v.txnType,
      direction: v.txnType === 'ADJUSTMENT' ? v.direction : undefined,
      quantity: v.quantity,
      unitCost: v.unitCost ?? undefined,
      batchOrSerialNo: v.batchOrSerialNo?.trim() || undefined,
      expiryDate: v.batchOrSerialNo?.trim() && v.expiryDate ? v.expiryDate : undefined,
      notes: v.notes?.trim() || undefined,
    };

    this.saving.set(true);
    this.stockService.recordMovement(request).subscribe({
      next: () => {
        this.toast.success('Stock movement recorded successfully');
        this.saving.set(false);
        void this.router.navigate(['/inventory/stock/balances']);
      },
      error: (err) => {
        this.toast.error(err?.error?.message ?? 'Failed to record stock movement');
        this.saving.set(false);
      },
    });
  }
}
