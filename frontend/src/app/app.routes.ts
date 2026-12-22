import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { homeRedirectGuard } from './core/guards/home-redirect.guard';
import { HomeRedirectComponent } from './core/guards/home-redirect.component';
import { requiresPermission } from './core/permissions/permission.guard';
import { requiresEnabledModule } from './core/modules/module.guard';

// requiresEnabledModule() is applied here once, rather than on each of the ~250 individual route
// entries below — it resolves its own module(s) per-URL from nav-config.ts (see
// core/modules/module-route-index.ts), so every route gets module gating "for free".
const withAuth = [authGuard, requiresEnabledModule()];
const withPermission = (...codes: string[]) => [authGuard, requiresEnabledModule(), requiresPermission(...codes)];

export const routes: Routes = [
  {
    path: 'profile',
    canActivate: withAuth,
    // Apple Health redesign backed up in profile-health.component.* — swap import below to activate it
    loadComponent: () =>
      import('./features/profile/profile.component').then((m) => m.ProfileComponent),
  },
  {
    path: 'dashboard',
    canActivate: withAuth,
    loadComponent: () =>
      import('./features/dashboard/dashboard').then((m) => m.DashboardComponent),
  },
  {
    path: 'dashboard/configure',
    canActivate: withPermission('DASHBOARD_CUSTOMIZE'),
    loadComponent: () =>
      import('./features/dashboard/configure/dashboard-configure.component').then(
        (m) => m.DashboardConfigureComponent
      ),
  },
  {
    path: 'designations',
    canActivate: withPermission('DESIGNATION_VIEW', 'DESIGNATION_MANAGE'),
    loadComponent: () =>
      import('./features/designation/designation-list/designation-list.component').then(
        (m) => m.DesignationListComponent
      ),
  },
  {
    path: 'hostel-room-types',
    canActivate: withPermission('HOSTEL_ROOM_TYPE_VIEW', 'HOSTEL_ROOM_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/hostel-room-type/hostel-room-type-list/hostel-room-type-list.component').then(
        (m) => m.HostelRoomTypeListComponent
      ),
  },
  {
    path: 'hostel-room-types/new',
    canActivate: withPermission('HOSTEL_ROOM_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/hostel-room-type/hostel-room-type-form/hostel-room-type-form.component').then(
        (m) => m.HostelRoomTypeFormComponent
      ),
  },
  {
    path: 'hostel-room-types/:id/edit',
    canActivate: withPermission('HOSTEL_ROOM_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/hostel-room-type/hostel-room-type-form/hostel-room-type-form.component').then(
        (m) => m.HostelRoomTypeFormComponent
      ),
  },
  {
    path: 'room-purpose-categories',
    canActivate: withPermission('ROOM_PURPOSE_CATEGORY_VIEW', 'ROOM_PURPOSE_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-purpose-category/room-purpose-category-list/room-purpose-category-list.component').then(
        (m) => m.RoomPurposeCategoryListComponent
      ),
  },
  {
    path: 'room-purpose-categories/new',
    canActivate: withPermission('ROOM_PURPOSE_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-purpose-category/room-purpose-category-form/room-purpose-category-form.component').then(
        (m) => m.RoomPurposeCategoryFormComponent
      ),
  },
  {
    path: 'room-purpose-categories/:id/edit',
    canActivate: withPermission('ROOM_PURPOSE_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-purpose-category/room-purpose-category-form/room-purpose-category-form.component').then(
        (m) => m.RoomPurposeCategoryFormComponent
      ),
  },
  {
    path: 'room-sub-types',
    canActivate: withPermission('ROOM_SUB_TYPE_VIEW', 'ROOM_SUB_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-sub-type/room-sub-type-list/room-sub-type-list.component').then(
        (m) => m.RoomSubTypeListComponent
      ),
  },
  {
    path: 'room-sub-types/new',
    canActivate: withPermission('ROOM_SUB_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-sub-type/room-sub-type-form/room-sub-type-form.component').then(
        (m) => m.RoomSubTypeFormComponent
      ),
  },
  {
    path: 'room-sub-types/:id/edit',
    canActivate: withPermission('ROOM_SUB_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-sub-type/room-sub-type-form/room-sub-type-form.component').then(
        (m) => m.RoomSubTypeFormComponent
      ),
  },
  {
    path: 'inventory/categories',
    canActivate: withPermission('INVENTORY_CATEGORY_VIEW', 'INVENTORY_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/category/category-list/category-list.component').then(
        (m) => m.CategoryListComponent
      ),
  },
  {
    path: 'inventory/categories/new',
    canActivate: withPermission('INVENTORY_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/category/category-form/category-form.component').then(
        (m) => m.CategoryFormComponent
      ),
  },
  {
    path: 'inventory/categories/:id/edit',
    canActivate: withPermission('INVENTORY_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/category/category-form/category-form.component').then(
        (m) => m.CategoryFormComponent
      ),
  },
  {
    path: 'inventory/brands',
    canActivate: withPermission('INVENTORY_BRAND_VIEW', 'INVENTORY_BRAND_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/brand/brand-list/brand-list.component').then(
        (m) => m.BrandListComponent
      ),
  },
  {
    path: 'inventory/brands/new',
    canActivate: withPermission('INVENTORY_BRAND_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/brand/brand-form/brand-form.component').then(
        (m) => m.BrandFormComponent
      ),
  },
  {
    path: 'inventory/brands/:id/edit',
    canActivate: withPermission('INVENTORY_BRAND_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/brand/brand-form/brand-form.component').then(
        (m) => m.BrandFormComponent
      ),
  },
  {
    path: 'inventory/uoms',
    canActivate: withPermission('INVENTORY_UOM_VIEW', 'INVENTORY_UOM_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/uom/uom-list/uom-list.component').then(
        (m) => m.UomListComponent
      ),
  },
  {
    path: 'inventory/uoms/new',
    canActivate: withPermission('INVENTORY_UOM_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/uom/uom-form/uom-form.component').then(
        (m) => m.UomFormComponent
      ),
  },
  {
    path: 'inventory/uoms/:id/edit',
    canActivate: withPermission('INVENTORY_UOM_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/uom/uom-form/uom-form.component').then(
        (m) => m.UomFormComponent
      ),
  },
  {
    path: 'inventory/uom-conversion-templates',
    canActivate: withPermission('INVENTORY_UOM_TEMPLATE_VIEW', 'INVENTORY_UOM_TEMPLATE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/uom-conversion-template/uom-conversion-template-list/uom-conversion-template-list.component').then(
        (m) => m.UomConversionTemplateListComponent
      ),
  },
  {
    path: 'inventory/uom-conversion-templates/new',
    canActivate: withPermission('INVENTORY_UOM_TEMPLATE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/uom-conversion-template/uom-conversion-template-form/uom-conversion-template-form.component').then(
        (m) => m.UomConversionTemplateFormComponent
      ),
  },
  {
    path: 'inventory/uom-conversion-templates/:id/edit',
    canActivate: withPermission('INVENTORY_UOM_TEMPLATE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/uom-conversion-template/uom-conversion-template-form/uom-conversion-template-form.component').then(
        (m) => m.UomConversionTemplateFormComponent
      ),
  },
  {
    path: 'inventory/products',
    canActivate: withPermission('INVENTORY_PRODUCT_VIEW', 'INVENTORY_PRODUCT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/product/product-list/product-list.component').then(
        (m) => m.ProductListComponent
      ),
  },
  {
    path: 'inventory/products/new',
    canActivate: withPermission('INVENTORY_PRODUCT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/product/product-form/product-form.component').then(
        (m) => m.ProductFormComponent
      ),
  },
  {
    path: 'inventory/products/:id/edit',
    canActivate: withPermission('INVENTORY_PRODUCT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/product/product-form/product-form.component').then(
        (m) => m.ProductFormComponent
      ),
  },
  {
    path: 'inventory/products/:productId/variants/new',
    canActivate: withPermission('INVENTORY_PRODUCT_VARIANT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/product/product-variant/product-variant-form/product-variant-form.component').then(
        (m) => m.ProductVariantFormComponent
      ),
  },
  {
    path: 'inventory/products/:productId/variants/:id/edit',
    canActivate: withPermission('INVENTORY_PRODUCT_VARIANT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/product/product-variant/product-variant-form/product-variant-form.component').then(
        (m) => m.ProductVariantFormComponent
      ),
  },
  {
    path: 'inventory/locations',
    canActivate: withPermission('INVENTORY_LOCATION_VIEW', 'INVENTORY_LOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/location/location-list/location-list.component').then(
        (m) => m.LocationListComponent
      ),
  },
  {
    path: 'inventory/locations/new',
    canActivate: withPermission('INVENTORY_LOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/location/location-form/location-form.component').then(
        (m) => m.LocationFormComponent
      ),
  },
  {
    path: 'inventory/locations/:id/edit',
    canActivate: withPermission('INVENTORY_LOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/location/location-form/location-form.component').then(
        (m) => m.LocationFormComponent
      ),
  },
  // OC-229: Inventory Rack -> Bin sub-locations within an InventoryLocation. Structurally
  // mirrors Library's /library/racks + /library/racks/:rackId/shelves pattern.
  {
    path: 'inventory/racks',
    canActivate: withPermission('INVENTORY_RACK_VIEW', 'INVENTORY_RACK_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/rack/rack-list/rack-list.component').then(
        (m) => m.RackListComponent
      ),
  },
  {
    path: 'inventory/racks/new',
    canActivate: withPermission('INVENTORY_RACK_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/rack/rack-form/rack-form.component').then(
        (m) => m.RackFormComponent
      ),
  },
  {
    path: 'inventory/racks/:id/edit',
    canActivate: withPermission('INVENTORY_RACK_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/rack/rack-form/rack-form.component').then(
        (m) => m.RackFormComponent
      ),
  },
  {
    path: 'inventory/racks/:rackId/bins',
    canActivate: withPermission('INVENTORY_BIN_VIEW', 'INVENTORY_BIN_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/rack/bin-list/bin-list.component').then(
        (m) => m.BinListComponent
      ),
  },
  {
    path: 'inventory/racks/:rackId/bins/new',
    canActivate: withPermission('INVENTORY_BIN_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/rack/bin-form/bin-form.component').then(
        (m) => m.BinFormComponent
      ),
  },
  {
    path: 'inventory/racks/:rackId/bins/:id/edit',
    canActivate: withPermission('INVENTORY_BIN_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/rack/bin-form/bin-form.component').then(
        (m) => m.BinFormComponent
      ),
  },
  // Phase 8 "Reporting & Dashboards" — Inventory Dashboard (first slice).
  {
    path: 'inventory/dashboard',
    canActivate: withPermission('INVENTORY_DASHBOARD_VIEW'),
    loadComponent: () =>
      import('./features/inventory/reporting/dashboard/dashboard.component').then(
        (m) => m.InventoryDashboardComponent
      ),
  },
  // Phase 8 "Reporting & Dashboards" — Stock Valuation Report (second slice).
  {
    path: 'inventory/reporting/stock-valuation',
    canActivate: withPermission('INVENTORY_STOCK_VIEW', 'INVENTORY_STOCK_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reporting/stock-valuation/stock-valuation.component').then(
        (m) => m.StockValuationReportComponent
      ),
  },
  // Phase 8 "Reporting & Dashboards" — Purchase Order Aging Report (third slice).
  {
    path: 'inventory/reporting/purchase-order-aging',
    canActivate: withPermission('INVENTORY_PURCHASE_ORDER_VIEW', 'INVENTORY_PURCHASE_ORDER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reporting/po-aging/po-aging.component').then(
        (m) => m.PurchaseOrderAgingReportComponent
      ),
  },
  // Phase 8 "Reporting & Dashboards" — Asset Depreciation Summary Report (fourth slice).
  {
    path: 'inventory/reporting/asset-depreciation-summary',
    canActivate: withPermission('INVENTORY_ASSET_VIEW', 'INVENTORY_ASSET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reporting/asset-depreciation-summary/asset-depreciation-summary.component').then(
        (m) => m.AssetDepreciationSummaryReportComponent
      ),
  },
  // Phase 8 "Reporting & Dashboards" — Price Comparison Report (fifth slice, no new backend).
  {
    path: 'inventory/reporting/price-comparison',
    canActivate: withPermission('INVENTORY_VENDOR_PRODUCT_MAPPING_VIEW', 'INVENTORY_VENDOR_PRODUCT_MAPPING_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reporting/price-comparison/price-comparison.component').then(
        (m) => m.PriceComparisonReportComponent
      ),
  },
  // Phase 8 "Reporting & Dashboards" — Budget vs. Actual Report (sixth and final slice).
  {
    path: 'inventory/reporting/budget-vs-actual',
    canActivate: withPermission('INVENTORY_BUDGET_VIEW', 'INVENTORY_BUDGET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reporting/budget-vs-actual/budget-vs-actual.component').then(
        (m) => m.BudgetVsActualReportComponent
      ),
  },
  // Phase 8 "Reporting & Dashboards" — PO Cycle-Time Report (follow-on to PO Aging/OC-222).
  {
    path: 'inventory/reporting/purchase-order-cycle-time',
    canActivate: withPermission('INVENTORY_PURCHASE_ORDER_VIEW', 'INVENTORY_PURCHASE_ORDER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reporting/po-cycle-time/po-cycle-time.component').then(
        (m) => m.PurchaseOrderCycleTimeReportComponent
      ),
  },
  {
    path: 'inventory/stock/balances',
    canActivate: withPermission('INVENTORY_STOCK_VIEW', 'INVENTORY_STOCK_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/stock/stock-balance-list/stock-balance-list.component').then(
        (m) => m.StockBalanceListComponent
      ),
  },
  {
    path: 'inventory/stock/movements/new',
    canActivate: withPermission('INVENTORY_STOCK_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/stock/stock-movement-form/stock-movement-form.component').then(
        (m) => m.StockMovementFormComponent
      ),
  },
  {
    path: 'inventory/stock/cycle-counts',
    canActivate: withPermission('INVENTORY_CYCLE_COUNT_VIEW', 'INVENTORY_CYCLE_COUNT_MANAGE', 'INVENTORY_CYCLE_COUNT_APPROVE'),
    loadComponent: () =>
      import('./features/inventory/cycle-count/cycle-count-list/cycle-count-list.component').then(
        (m) => m.CycleCountListComponent
      ),
  },
  {
    path: 'inventory/stock/cycle-counts/new',
    canActivate: withPermission('INVENTORY_CYCLE_COUNT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/cycle-count/cycle-count-new/cycle-count-new.component').then(
        (m) => m.CycleCountNewComponent
      ),
  },
  {
    path: 'inventory/stock/cycle-counts/:id',
    canActivate: withPermission('INVENTORY_CYCLE_COUNT_VIEW', 'INVENTORY_CYCLE_COUNT_MANAGE', 'INVENTORY_CYCLE_COUNT_APPROVE'),
    loadComponent: () =>
      import('./features/inventory/cycle-count/cycle-count-detail/cycle-count-detail.component').then(
        (m) => m.CycleCountDetailComponent
      ),
  },
  // Phase 2 "Purchasing & Suppliers" — Tax Rule, Supplier, Rate Contract (first slice).
  {
    path: 'inventory/procurement/tax-rules',
    canActivate: withPermission('INVENTORY_TAX_RULE_VIEW', 'INVENTORY_TAX_RULE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/tax-rule/tax-rule-list/tax-rule-list.component').then(
        (m) => m.TaxRuleListComponent
      ),
  },
  {
    path: 'inventory/procurement/tax-rules/new',
    canActivate: withPermission('INVENTORY_TAX_RULE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/tax-rule/tax-rule-form/tax-rule-form.component').then(
        (m) => m.TaxRuleFormComponent
      ),
  },
  {
    path: 'inventory/procurement/tax-rules/:id/edit',
    canActivate: withPermission('INVENTORY_TAX_RULE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/tax-rule/tax-rule-form/tax-rule-form.component').then(
        (m) => m.TaxRuleFormComponent
      ),
  },
  // Phase 3 "Multi-currency FX" — configurable base currency, manually-maintained exchange rates.
  {
    path: 'inventory/procurement/currency-settings',
    canActivate: withPermission('INVENTORY_CURRENCY_SETTINGS_VIEW', 'INVENTORY_CURRENCY_SETTINGS_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/currency-settings/currency-settings.component').then(
        (m) => m.CurrencySettingsComponent
      ),
  },
  {
    path: 'inventory/procurement/currency-exchange-rates',
    canActivate: withPermission('INVENTORY_CURRENCY_EXCHANGE_RATE_VIEW', 'INVENTORY_CURRENCY_EXCHANGE_RATE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/currency-exchange-rate/currency-exchange-rate-list/currency-exchange-rate-list.component').then(
        (m) => m.CurrencyExchangeRateListComponent
      ),
  },
  {
    path: 'inventory/procurement/currency-exchange-rates/new',
    canActivate: withPermission('INVENTORY_CURRENCY_EXCHANGE_RATE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/currency-exchange-rate/currency-exchange-rate-form/currency-exchange-rate-form.component').then(
        (m) => m.CurrencyExchangeRateFormComponent
      ),
  },
  {
    path: 'inventory/procurement/currency-exchange-rates/:id/edit',
    canActivate: withPermission('INVENTORY_CURRENCY_EXCHANGE_RATE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/currency-exchange-rate/currency-exchange-rate-form/currency-exchange-rate-form.component').then(
        (m) => m.CurrencyExchangeRateFormComponent
      ),
  },
  {
    path: 'inventory/procurement/suppliers',
    canActivate: withPermission('INVENTORY_SUPPLIER_VIEW', 'INVENTORY_SUPPLIER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/supplier/supplier-list/supplier-list.component').then(
        (m) => m.SupplierListComponent
      ),
  },
  {
    path: 'inventory/procurement/suppliers/new',
    canActivate: withPermission('INVENTORY_SUPPLIER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/supplier/supplier-form/supplier-form.component').then(
        (m) => m.SupplierFormComponent
      ),
  },
  {
    path: 'inventory/procurement/suppliers/:id/edit',
    canActivate: withPermission('INVENTORY_SUPPLIER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/supplier/supplier-form/supplier-form.component').then(
        (m) => m.SupplierFormComponent
      ),
  },
  {
    path: 'inventory/procurement/rate-contracts',
    canActivate: withPermission('INVENTORY_RATE_CONTRACT_VIEW', 'INVENTORY_RATE_CONTRACT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/rate-contract/rate-contract-list/rate-contract-list.component').then(
        (m) => m.RateContractListComponent
      ),
  },
  {
    path: 'inventory/procurement/rate-contracts/new',
    canActivate: withPermission('INVENTORY_RATE_CONTRACT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/rate-contract/rate-contract-form/rate-contract-form.component').then(
        (m) => m.RateContractFormComponent
      ),
  },
  {
    path: 'inventory/procurement/rate-contracts/:id/edit',
    canActivate: withPermission('INVENTORY_RATE_CONTRACT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/rate-contract/rate-contract-form/rate-contract-form.component').then(
        (m) => m.RateContractFormComponent
      ),
  },
  // Phase 2 "Purchasing & Suppliers" — VendorProductMapping (second slice).
  {
    path: 'inventory/procurement/vendor-product-mappings',
    canActivate: withPermission('INVENTORY_VENDOR_PRODUCT_MAPPING_VIEW', 'INVENTORY_VENDOR_PRODUCT_MAPPING_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/vendor-product-mapping/vendor-product-mapping-list/vendor-product-mapping-list.component').then(
        (m) => m.VendorProductMappingListComponent
      ),
  },
  {
    path: 'inventory/procurement/vendor-product-mappings/new',
    canActivate: withPermission('INVENTORY_VENDOR_PRODUCT_MAPPING_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/vendor-product-mapping/vendor-product-mapping-form/vendor-product-mapping-form.component').then(
        (m) => m.VendorProductMappingFormComponent
      ),
  },
  {
    path: 'inventory/procurement/vendor-product-mappings/:id/edit',
    canActivate: withPermission('INVENTORY_VENDOR_PRODUCT_MAPPING_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/vendor-product-mapping/vendor-product-mapping-form/vendor-product-mapping-form.component').then(
        (m) => m.VendorProductMappingFormComponent
      ),
  },
  // Phase 2 "Purchasing & Suppliers" — Purchase Requisition (third slice).
  {
    path: 'inventory/procurement/purchase-requisitions',
    canActivate: withPermission('INVENTORY_PURCHASE_REQUISITION_VIEW', 'INVENTORY_PURCHASE_REQUISITION_MANAGE', 'INVENTORY_PURCHASE_REQUISITION_APPROVE'),
    loadComponent: () =>
      import('./features/inventory/procurement/purchase-requisition/purchase-requisition-list/purchase-requisition-list.component').then(
        (m) => m.PurchaseRequisitionListComponent
      ),
  },
  {
    path: 'inventory/procurement/purchase-requisitions/new',
    canActivate: withPermission('INVENTORY_PURCHASE_REQUISITION_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/purchase-requisition/purchase-requisition-new/purchase-requisition-new.component').then(
        (m) => m.PurchaseRequisitionNewComponent
      ),
  },
  {
    path: 'inventory/procurement/purchase-requisitions/:id',
    canActivate: withPermission('INVENTORY_PURCHASE_REQUISITION_VIEW', 'INVENTORY_PURCHASE_REQUISITION_MANAGE', 'INVENTORY_PURCHASE_REQUISITION_APPROVE'),
    loadComponent: () =>
      import('./features/inventory/procurement/purchase-requisition/purchase-requisition-detail/purchase-requisition-detail.component').then(
        (m) => m.PurchaseRequisitionDetailComponent
      ),
  },
  // Phase 2 "Purchasing & Suppliers" — Quotation Request (stretch slice, optional pre-PO RFQ step).
  {
    path: 'inventory/procurement/quotation-requests',
    canActivate: withPermission('INVENTORY_QUOTATION_VIEW', 'INVENTORY_QUOTATION_MANAGE', 'INVENTORY_QUOTATION_AWARD'),
    loadComponent: () =>
      import('./features/inventory/procurement/quotation-request/quotation-request-list/quotation-request-list.component').then(
        (m) => m.QuotationRequestListComponent
      ),
  },
  {
    path: 'inventory/procurement/quotation-requests/new',
    canActivate: withPermission('INVENTORY_QUOTATION_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/quotation-request/quotation-request-new/quotation-request-new.component').then(
        (m) => m.QuotationRequestNewComponent
      ),
  },
  {
    path: 'inventory/procurement/quotation-requests/:id',
    canActivate: withPermission('INVENTORY_QUOTATION_VIEW', 'INVENTORY_QUOTATION_MANAGE', 'INVENTORY_QUOTATION_AWARD'),
    loadComponent: () =>
      import('./features/inventory/procurement/quotation-request/quotation-request-detail/quotation-request-detail.component').then(
        (m) => m.QuotationRequestDetailComponent
      ),
  },
  // Phase 2 "Purchasing & Suppliers" — Wanted List (fourth slice, MRP-style reorder shortages).
  {
    path: 'inventory/procurement/wanted-list',
    canActivate: withPermission('INVENTORY_WANTED_LIST_VIEW', 'INVENTORY_WANTED_LIST_MANAGE', 'INVENTORY_WANTED_LIST_CONVERT', 'INVENTORY_WANTED_LIST_RUN'),
    loadComponent: () =>
      import('./features/inventory/procurement/wanted-list/wanted-list-list/wanted-list-list.component').then(
        (m) => m.WantedListListComponent
      ),
  },
  // Phase 2 "Purchasing & Suppliers" — Purchase Order (sixth and final slice, closes Phase 2).
  {
    path: 'inventory/procurement/purchase-orders',
    canActivate: withPermission('INVENTORY_PURCHASE_ORDER_VIEW', 'INVENTORY_PURCHASE_ORDER_MANAGE', 'INVENTORY_PURCHASE_ORDER_FORCE_CLOSE'),
    loadComponent: () =>
      import('./features/inventory/procurement/purchase-order/purchase-order-list/purchase-order-list.component').then(
        (m) => m.PurchaseOrderListComponent
      ),
  },
  {
    path: 'inventory/procurement/purchase-orders/new',
    canActivate: withPermission('INVENTORY_PURCHASE_ORDER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/procurement/purchase-order/purchase-order-new/purchase-order-new.component').then(
        (m) => m.PurchaseOrderNewComponent
      ),
  },
  {
    path: 'inventory/procurement/purchase-orders/:id',
    canActivate: withPermission('INVENTORY_PURCHASE_ORDER_VIEW', 'INVENTORY_PURCHASE_ORDER_MANAGE', 'INVENTORY_PURCHASE_ORDER_FORCE_CLOSE'),
    loadComponent: () =>
      import('./features/inventory/procurement/purchase-order/purchase-order-detail/purchase-order-detail.component').then(
        (m) => m.PurchaseOrderDetailComponent
      ),
  },
  // Phase 3 "Receiving & Stock Movement" — Goods Receipt (first slice).
  {
    path: 'inventory/receiving/goods-receipts',
    canActivate: withPermission('INVENTORY_GRN_VIEW', 'INVENTORY_GRN_MANAGE', 'INVENTORY_GRN_CONFIRM'),
    loadComponent: () =>
      import('./features/inventory/receiving/goods-receipt/goods-receipt-list/goods-receipt-list.component').then(
        (m) => m.GoodsReceiptListComponent
      ),
  },
  {
    path: 'inventory/receiving/goods-receipts/new',
    canActivate: withPermission('INVENTORY_GRN_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/receiving/goods-receipt/goods-receipt-new/goods-receipt-new.component').then(
        (m) => m.GoodsReceiptNewComponent
      ),
  },
  {
    path: 'inventory/receiving/goods-receipts/:id',
    canActivate: withPermission('INVENTORY_GRN_VIEW', 'INVENTORY_GRN_MANAGE', 'INVENTORY_GRN_CONFIRM'),
    loadComponent: () =>
      import('./features/inventory/receiving/goods-receipt/goods-receipt-detail/goods-receipt-detail.component').then(
        (m) => m.GoodsReceiptDetailComponent
      ),
  },
  // Phase 3 "Receiving & Stock Movement" — Stock Transfer (second slice).
  {
    path: 'inventory/stock/transfers',
    canActivate: withPermission('INVENTORY_STOCK_TRANSFER_VIEW', 'INVENTORY_STOCK_TRANSFER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/stock/stock-transfer/stock-transfer-list/stock-transfer-list.component').then(
        (m) => m.StockTransferListComponent
      ),
  },
  {
    path: 'inventory/stock/transfers/new',
    canActivate: withPermission('INVENTORY_STOCK_TRANSFER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/stock/stock-transfer/stock-transfer-new/stock-transfer-new.component').then(
        (m) => m.StockTransferNewComponent
      ),
  },
  {
    path: 'inventory/stock/transfers/:id',
    canActivate: withPermission('INVENTORY_STOCK_TRANSFER_VIEW', 'INVENTORY_STOCK_TRANSFER_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/stock/stock-transfer/stock-transfer-detail/stock-transfer-detail.component').then(
        (m) => m.StockTransferDetailComponent
      ),
  },
  // Phase B of the Stock Indent auto-indent feature — per-(product, location) Reorder Configuration
  // (see docs/inventory-management/DECISION_LOG.md's 2026-09-21 "OC-206 reopened" entry).
  {
    path: 'inventory/stock/reorder-configs',
    canActivate: withPermission('INVENTORY_REORDER_CONFIG_VIEW', 'INVENTORY_REORDER_CONFIG_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reorder-config/reorder-config-list/reorder-config-list.component').then(
        (m) => m.ReorderConfigListComponent
      ),
  },
  {
    path: 'inventory/stock/reorder-configs/new',
    canActivate: withPermission('INVENTORY_REORDER_CONFIG_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reorder-config/reorder-config-form/reorder-config-form.component').then(
        (m) => m.ReorderConfigFormComponent
      ),
  },
  {
    path: 'inventory/stock/reorder-configs/:id/edit',
    canActivate: withPermission('INVENTORY_REORDER_CONFIG_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/reorder-config/reorder-config-form/reorder-config-form.component').then(
        (m) => m.ReorderConfigFormComponent
      ),
  },
  // Phase 3 "Receiving & Stock Movement" — Return to Supplier (third and final slice, closes Phase 3).
  {
    path: 'inventory/receiving/supplier-returns',
    canActivate: withPermission('INVENTORY_SUPPLIER_RETURN_VIEW', 'INVENTORY_SUPPLIER_RETURN_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/receiving/supplier-return/supplier-return-list/supplier-return-list.component').then(
        (m) => m.SupplierReturnListComponent
      ),
  },
  {
    path: 'inventory/receiving/supplier-returns/new',
    canActivate: withPermission('INVENTORY_SUPPLIER_RETURN_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/receiving/supplier-return/supplier-return-new/supplier-return-new.component').then(
        (m) => m.SupplierReturnNewComponent
      ),
  },
  {
    path: 'inventory/receiving/supplier-returns/:id',
    canActivate: withPermission('INVENTORY_SUPPLIER_RETURN_VIEW', 'INVENTORY_SUPPLIER_RETURN_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/receiving/supplier-return/supplier-return-detail/supplier-return-detail.component').then(
        (m) => m.SupplierReturnDetailComponent
      ),
  },
  // Phase 4 "Requests, Issues & Returns" — Stock Indent (first slice; renamed from Stock Issue Request).
  {
    path: 'inventory/indent/stock-indents',
    canActivate: withPermission('INVENTORY_STOCK_INDENT_VIEW', 'INVENTORY_STOCK_INDENT_MANAGE', 'INVENTORY_STOCK_INDENT_APPROVE'),
    loadComponent: () =>
      import('./features/inventory/indent/stock-indent/stock-indent-list/stock-indent-list.component').then(
        (m) => m.StockIndentListComponent
      ),
  },
  {
    path: 'inventory/indent/stock-indents/new',
    canActivate: withPermission('INVENTORY_STOCK_INDENT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/indent/stock-indent/stock-indent-new/stock-indent-new.component').then(
        (m) => m.StockIndentNewComponent
      ),
  },
  {
    path: 'inventory/indent/stock-indents/:id',
    canActivate: withPermission('INVENTORY_STOCK_INDENT_VIEW', 'INVENTORY_STOCK_INDENT_MANAGE', 'INVENTORY_STOCK_INDENT_APPROVE'),
    loadComponent: () =>
      import('./features/inventory/indent/stock-indent/stock-indent-detail/stock-indent-detail.component').then(
        (m) => m.StockIndentDetailComponent
      ),
  },
  // Phase 4 "Requests, Issues & Returns" — Loanable Item Issue (fourth and final slice, closes Phase 4).
  {
    path: 'inventory/issue/loanable-item-issues',
    canActivate: withPermission('INVENTORY_LOAN_ISSUE_VIEW', 'INVENTORY_LOAN_ISSUE_MANAGE', 'INVENTORY_LOAN_ISSUE_RETURN'),
    loadComponent: () =>
      import('./features/inventory/issue/loanable-item-issue/loanable-item-issue-list/loanable-item-issue-list.component').then(
        (m) => m.LoanableItemIssueListComponent
      ),
  },
  {
    path: 'inventory/issue/loanable-item-issues/new',
    canActivate: withPermission('INVENTORY_LOAN_ISSUE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/issue/loanable-item-issue/loanable-item-issue-new/loanable-item-issue-new.component').then(
        (m) => m.LoanableItemIssueNewComponent
      ),
  },
  {
    path: 'inventory/issue/loanable-item-issues/:id',
    canActivate: withPermission('INVENTORY_LOAN_ISSUE_VIEW', 'INVENTORY_LOAN_ISSUE_MANAGE', 'INVENTORY_LOAN_ISSUE_RETURN'),
    loadComponent: () =>
      import('./features/inventory/issue/loanable-item-issue/loanable-item-issue-detail/loanable-item-issue-detail.component').then(
        (m) => m.LoanableItemIssueDetailComponent
      ),
  },
  // Phase 5 "Equipment & Asset Management" — Asset register (first slice).
  {
    path: 'inventory/asset/assets',
    canActivate: withPermission('INVENTORY_ASSET_VIEW', 'INVENTORY_ASSET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/asset-list/asset-list.component').then(
        (m) => m.AssetListComponent
      ),
  },
  {
    path: 'inventory/asset/assets/new',
    canActivate: withPermission('INVENTORY_ASSET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/asset-form/asset-form.component').then(
        (m) => m.AssetFormComponent
      ),
  },
  {
    path: 'inventory/asset/assets/:id/edit',
    canActivate: withPermission('INVENTORY_ASSET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/asset-form/asset-form.component').then(
        (m) => m.AssetFormComponent
      ),
  },
  // Phase 5 "Equipment & Asset Management" — Maintenance Schedules + Service Contracts (second slice).
  {
    path: 'inventory/asset/maintenance-schedules',
    canActivate: withPermission('INVENTORY_ASSET_MAINTENANCE_VIEW', 'INVENTORY_ASSET_MAINTENANCE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/maintenance-schedule/maintenance-schedule-list/maintenance-schedule-list.component').then(
        (m) => m.MaintenanceScheduleListComponent
      ),
  },
  {
    path: 'inventory/asset/maintenance-schedules/new',
    canActivate: withPermission('INVENTORY_ASSET_MAINTENANCE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/maintenance-schedule/maintenance-schedule-form/maintenance-schedule-form.component').then(
        (m) => m.MaintenanceScheduleFormComponent
      ),
  },
  {
    path: 'inventory/asset/maintenance-schedules/:id/edit',
    canActivate: withPermission('INVENTORY_ASSET_MAINTENANCE_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/maintenance-schedule/maintenance-schedule-form/maintenance-schedule-form.component').then(
        (m) => m.MaintenanceScheduleFormComponent
      ),
  },
  {
    path: 'inventory/asset/service-contracts',
    canActivate: withPermission('INVENTORY_ASSET_SERVICE_CONTRACT_VIEW', 'INVENTORY_ASSET_SERVICE_CONTRACT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/service-contract/service-contract-list/service-contract-list.component').then(
        (m) => m.ServiceContractListComponent
      ),
  },
  {
    path: 'inventory/asset/service-contracts/new',
    canActivate: withPermission('INVENTORY_ASSET_SERVICE_CONTRACT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/service-contract/service-contract-form/service-contract-form.component').then(
        (m) => m.ServiceContractFormComponent
      ),
  },
  {
    path: 'inventory/asset/service-contracts/:id/edit',
    canActivate: withPermission('INVENTORY_ASSET_SERVICE_CONTRACT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/asset/service-contract/service-contract-form/service-contract-form.component').then(
        (m) => m.ServiceContractFormComponent
      ),
  },
  // Phase 6 "Budgets & Approvals" — Budget allocation (first slice).
  {
    path: 'inventory/budget/budgets',
    canActivate: withPermission('INVENTORY_BUDGET_VIEW', 'INVENTORY_BUDGET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/budget/budget-list/budget-list.component').then(
        (m) => m.BudgetListComponent
      ),
  },
  {
    path: 'inventory/budget/budgets/new',
    canActivate: withPermission('INVENTORY_BUDGET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/budget/budget-form/budget-form.component').then(
        (m) => m.BudgetFormComponent
      ),
  },
  {
    path: 'inventory/budget/budgets/:id/edit',
    canActivate: withPermission('INVENTORY_BUDGET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/budget/budget-form/budget-form.component').then(
        (m) => m.BudgetFormComponent
      ),
  },
  // Phase 6 "Budgets & Approvals" — Multi-level approval routing (second slice).
  {
    path: 'inventory/approval/workflows',
    canActivate: withPermission('INVENTORY_APPROVAL_WORKFLOW_VIEW', 'INVENTORY_APPROVAL_WORKFLOW_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/approval/approval-workflow/approval-workflow-list/approval-workflow-list.component').then(
        (m) => m.ApprovalWorkflowListComponent
      ),
  },
  {
    path: 'inventory/approval/workflows/new',
    canActivate: withPermission('INVENTORY_APPROVAL_WORKFLOW_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/approval/approval-workflow/approval-workflow-form/approval-workflow-form.component').then(
        (m) => m.ApprovalWorkflowFormComponent
      ),
  },
  {
    path: 'inventory/approval/workflows/:id/edit',
    canActivate: withPermission('INVENTORY_APPROVAL_WORKFLOW_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/approval/approval-workflow/approval-workflow-form/approval-workflow-form.component').then(
        (m) => m.ApprovalWorkflowFormComponent
      ),
  },
  {
    path: 'inventory/approval/instances',
    canActivate: withPermission('INVENTORY_APPROVAL_VIEW', 'INVENTORY_APPROVAL_ACT'),
    loadComponent: () =>
      import('./features/inventory/approval/approval-instance/approval-instance-list/approval-instance-list.component').then(
        (m) => m.ApprovalInstanceListComponent
      ),
  },
  {
    path: 'inventory/approval/instances/:id',
    canActivate: withPermission('INVENTORY_APPROVAL_VIEW', 'INVENTORY_APPROVAL_ACT'),
    loadComponent: () =>
      import('./features/inventory/approval/approval-instance/approval-instance-detail/approval-instance-detail.component').then(
        (m) => m.ApprovalInstanceDetailComponent
      ),
  },
  // Phase 7 "Gate Pass, Vendor-Owned Stock & Service Requests" — Gate Pass (first slice).
  {
    path: 'inventory/gate-pass/gate-passes',
    canActivate: withPermission('INVENTORY_GATE_PASS_VIEW', 'INVENTORY_GATE_PASS_MANAGE', 'INVENTORY_GATE_PASS_APPROVE', 'INVENTORY_GATE_PASS_VERIFY', 'INVENTORY_GATE_PASS_RETURN'),
    loadComponent: () =>
      import('./features/inventory/gate-pass/gate-pass-list/gate-pass-list.component').then(
        (m) => m.GatePassListComponent
      ),
  },
  {
    path: 'inventory/gate-pass/gate-passes/new',
    canActivate: withPermission('INVENTORY_GATE_PASS_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/gate-pass/gate-pass-new/gate-pass-new.component').then(
        (m) => m.GatePassNewComponent
      ),
  },
  {
    path: 'inventory/gate-pass/gate-passes/:id',
    canActivate: withPermission('INVENTORY_GATE_PASS_VIEW', 'INVENTORY_GATE_PASS_MANAGE', 'INVENTORY_GATE_PASS_APPROVE', 'INVENTORY_GATE_PASS_VERIFY', 'INVENTORY_GATE_PASS_RETURN'),
    loadComponent: () =>
      import('./features/inventory/gate-pass/gate-pass-detail/gate-pass-detail.component').then(
        (m) => m.GatePassDetailComponent
      ),
  },
  // Phase 7 "Gate Pass, Vendor-Owned Stock & Service Requests" — Consignment stock (second slice).
  {
    path: 'inventory/consignment/agreements',
    canActivate: withPermission('INVENTORY_CONSIGNMENT_VIEW', 'INVENTORY_CONSIGNMENT_MANAGE', 'INVENTORY_CONSIGNMENT_CONVERT'),
    loadComponent: () =>
      import('./features/inventory/consignment/agreement/agreement-list/agreement-list.component').then(
        (m) => m.ConsignmentAgreementListComponent
      ),
  },
  {
    path: 'inventory/consignment/agreements/new',
    canActivate: withPermission('INVENTORY_CONSIGNMENT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/consignment/agreement/agreement-form/agreement-form.component').then(
        (m) => m.ConsignmentAgreementFormComponent
      ),
  },
  {
    path: 'inventory/consignment/agreements/:id/edit',
    canActivate: withPermission('INVENTORY_CONSIGNMENT_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/consignment/agreement/agreement-form/agreement-form.component').then(
        (m) => m.ConsignmentAgreementFormComponent
      ),
  },
  {
    path: 'inventory/consignment/stock-lines',
    canActivate: withPermission('INVENTORY_CONSIGNMENT_VIEW', 'INVENTORY_CONSIGNMENT_MANAGE', 'INVENTORY_CONSIGNMENT_CONVERT'),
    loadComponent: () =>
      import('./features/inventory/consignment/stock-line/stock-line-list/stock-line-list.component').then(
        (m) => m.ConsignmentStockLineListComponent
      ),
  },
  // Phase 7 "Gate Pass, Vendor-Owned Stock & Service Requests" — Service Ticket (third and
  // final slice, closes Phase 7).
  {
    path: 'inventory/ticket/categories',
    canActivate: withPermission('INVENTORY_SERVICE_TICKET_CATEGORY_VIEW', 'INVENTORY_SERVICE_TICKET_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/service-ticket/category/category-list/category-list.component').then(
        (m) => m.ServiceTicketCategoryListComponent
      ),
  },
  {
    path: 'inventory/ticket/categories/new',
    canActivate: withPermission('INVENTORY_SERVICE_TICKET_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/service-ticket/category/category-form/category-form.component').then(
        (m) => m.ServiceTicketCategoryFormComponent
      ),
  },
  {
    path: 'inventory/ticket/categories/:id/edit',
    canActivate: withPermission('INVENTORY_SERVICE_TICKET_CATEGORY_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/service-ticket/category/category-form/category-form.component').then(
        (m) => m.ServiceTicketCategoryFormComponent
      ),
  },
  {
    path: 'inventory/ticket/tickets',
    canActivate: withPermission('INVENTORY_SERVICE_TICKET_VIEW', 'INVENTORY_SERVICE_TICKET_MANAGE', 'INVENTORY_SERVICE_TICKET_ASSIGN', 'INVENTORY_SERVICE_TICKET_RESOLVE', 'INVENTORY_SERVICE_TICKET_CLOSE'),
    loadComponent: () =>
      import('./features/inventory/service-ticket/ticket/ticket-list/ticket-list.component').then(
        (m) => m.ServiceTicketListComponent
      ),
  },
  {
    path: 'inventory/ticket/tickets/new',
    canActivate: withPermission('INVENTORY_SERVICE_TICKET_MANAGE'),
    loadComponent: () =>
      import('./features/inventory/service-ticket/ticket/ticket-new/ticket-new.component').then(
        (m) => m.ServiceTicketNewComponent
      ),
  },
  {
    path: 'inventory/ticket/tickets/:id',
    canActivate: withPermission('INVENTORY_SERVICE_TICKET_VIEW', 'INVENTORY_SERVICE_TICKET_MANAGE', 'INVENTORY_SERVICE_TICKET_ASSIGN', 'INVENTORY_SERVICE_TICKET_RESOLVE', 'INVENTORY_SERVICE_TICKET_CLOSE'),
    loadComponent: () =>
      import('./features/inventory/service-ticket/ticket/ticket-detail/ticket-detail.component').then(
        (m) => m.ServiceTicketDetailComponent
      ),
  },
  {
    path: 'floor-plans',
    canActivate: withPermission('SPATIAL_FLOOR_PLAN_VIEW', 'SPATIAL_FLOOR_PLAN_MANAGE'),
    data: { level: 'FLOOR' },
    loadComponent: () =>
      import('./features/spatial/floor-plan-list/floor-plan-list.component').then(
        (m) => m.FloorPlanListComponent
      ),
  },
  {
    path: 'floor-plans/:id/locations',
    canActivate: withPermission('SPATIAL_VIRTUAL_LOCATION_VIEW', 'SPATIAL_VIRTUAL_LOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/spatial/virtual-location-canvas/virtual-location-canvas.component').then(
        (m) => m.VirtualLocationCanvasComponent
      ),
  },
  {
    path: 'branch-diagrams',
    canActivate: withPermission('SPATIAL_FLOOR_PLAN_VIEW', 'SPATIAL_FLOOR_PLAN_MANAGE'),
    data: { level: 'BRANCH' },
    loadComponent: () =>
      import('./features/spatial/floor-plan-list/floor-plan-list.component').then(
        (m) => m.FloorPlanListComponent
      ),
  },
  {
    path: 'branch-diagrams/:id/locations',
    canActivate: withPermission('SPATIAL_VIRTUAL_LOCATION_VIEW', 'SPATIAL_VIRTUAL_LOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/spatial/virtual-location-canvas/virtual-location-canvas.component').then(
        (m) => m.VirtualLocationCanvasComponent
      ),
  },
  {
    path: 'zone-diagrams',
    canActivate: withPermission('SPATIAL_FLOOR_PLAN_VIEW', 'SPATIAL_FLOOR_PLAN_MANAGE'),
    data: { level: 'ZONE' },
    loadComponent: () =>
      import('./features/spatial/floor-plan-list/floor-plan-list.component').then(
        (m) => m.FloorPlanListComponent
      ),
  },
  {
    path: 'zone-diagrams/:id/locations',
    canActivate: withPermission('SPATIAL_VIRTUAL_LOCATION_VIEW', 'SPATIAL_VIRTUAL_LOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/spatial/virtual-location-canvas/virtual-location-canvas.component').then(
        (m) => m.VirtualLocationCanvasComponent
      ),
  },
  {
    path: 'room-diagrams',
    canActivate: withPermission('SPATIAL_FLOOR_PLAN_VIEW', 'SPATIAL_FLOOR_PLAN_MANAGE'),
    data: { level: 'ROOM' },
    loadComponent: () =>
      import('./features/spatial/floor-plan-list/floor-plan-list.component').then(
        (m) => m.FloorPlanListComponent
      ),
  },
  {
    path: 'room-diagrams/:id/locations',
    canActivate: withPermission('SPATIAL_VIRTUAL_LOCATION_VIEW', 'SPATIAL_VIRTUAL_LOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/spatial/virtual-location-canvas/virtual-location-canvas.component').then(
        (m) => m.VirtualLocationCanvasComponent
      ),
  },
  {
    path: 'room-preferences',
    canActivate: withPermission('HOSTEL_ROOM_PREFERENCE_VIEW', 'HOSTEL_ROOM_PREFERENCE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-preference/room-preference-list/room-preference-list.component').then(
        (m) => m.RoomPreferenceListComponent
      ),
  },
  {
    path: 'room-allocations',
    canActivate: withPermission('HOSTEL_ROOM_ALLOCATION_VIEW', 'HOSTEL_ROOM_ALLOCATION_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/room-allocation/room-allocation-dashboard/room-allocation-dashboard.component').then(
        (m) => m.RoomAllocationDashboardComponent
      ),
  },
  {
    path: 'campus-infrastructure',
    canActivate: withPermission('CAMPUS_INFRASTRUCTURE_VIEW', 'CAMPUS_INFRASTRUCTURE_MANAGE'),
    loadComponent: () =>
      import('./features/hostel/campus-infrastructure/campus-setup/campus-setup.component').then(
        (m) => m.CampusSetupComponent
      ),
  },
  {
    path: 'classrooms',
    canActivate: withPermission('CLASSROOM_VIEW', 'CLASSROOM_MANAGE'),
    loadComponent: () =>
      import('./features/classroom/classroom-list/classroom-list.component').then(
        (m) => m.ClassroomListComponent
      ),
  },
  {
    path: 'classrooms/new',
    canActivate: withPermission('CLASSROOM_MANAGE'),
    loadComponent: () =>
      import('./features/classroom/classroom-form/classroom-form.component').then(
        (m) => m.ClassroomFormComponent
      ),
  },
  {
    path: 'classrooms/:id/edit',
    canActivate: withPermission('CLASSROOM_MANAGE'),
    loadComponent: () =>
      import('./features/classroom/classroom-form/classroom-form.component').then(
        (m) => m.ClassroomFormComponent
      ),
  },
  {
    path: 'clinical-venues',
    canActivate: withPermission('CLINICAL_VENUE_VIEW', 'CLINICAL_VENUE_MANAGE'),
    loadComponent: () =>
      import('./features/clinical-venue/clinical-venue-list/clinical-venue-list.component').then(
        (m) => m.ClinicalVenueListComponent
      ),
  },
  {
    path: 'clinical-venues/new',
    canActivate: withPermission('CLINICAL_VENUE_MANAGE'),
    loadComponent: () =>
      import('./features/clinical-venue/clinical-venue-form/clinical-venue-form.component').then(
        (m) => m.ClinicalVenueFormComponent
      ),
  },
  {
    path: 'clinical-venues/:id/edit',
    canActivate: withPermission('CLINICAL_VENUE_MANAGE'),
    loadComponent: () =>
      import('./features/clinical-venue/clinical-venue-form/clinical-venue-form.component').then(
        (m) => m.ClinicalVenueFormComponent
      ),
  },
  {
    path: 'periods',
    canActivate: withPermission('PERIOD_VIEW', 'PERIOD_MANAGE'),
    loadComponent: () =>
      import('./features/period/period-list/period-list.component').then(
        (m) => m.PeriodListComponent
      ),
  },
  {
    path: 'periods/new',
    canActivate: withPermission('PERIOD_MANAGE'),
    loadComponent: () =>
      import('./features/period/period-form/period-form.component').then(
        (m) => m.PeriodFormComponent
      ),
  },
  {
    path: 'periods/:id/edit',
    canActivate: withPermission('PERIOD_MANAGE'),
    loadComponent: () =>
      import('./features/period/period-form/period-form.component').then(
        (m) => m.PeriodFormComponent
      ),
  },
  {
    path: 'designations/new',
    canActivate: withPermission('DESIGNATION_MANAGE'),
    loadComponent: () =>
      import('./features/designation/designation-form/designation-form.component').then(
        (m) => m.DesignationFormComponent
      ),
  },
  {
    path: 'designations/:id/edit',
    canActivate: withPermission('DESIGNATION_MANAGE'),
    loadComponent: () =>
      import('./features/designation/designation-form/designation-form.component').then(
        (m) => m.DesignationFormComponent
      ),
  },
  {
    path: 'specialities',
    canActivate: withPermission('DEPT_VIEW', 'DEPT_MANAGE'),
    loadComponent: () =>
      import('./features/speciality/speciality-list/speciality-list.component').then(
        (m) => m.SpecialityListComponent
      ),
  },
  {
    path: 'specialities/new',
    canActivate: withPermission('DEPT_MANAGE'),
    loadComponent: () =>
      import('./features/speciality/speciality-form/speciality-form.component').then(
        (m) => m.SpecialityFormComponent
      ),
  },
  {
    path: 'specialities/:id/edit',
    canActivate: withPermission('DEPT_MANAGE'),
    loadComponent: () =>
      import('./features/speciality/speciality-form/speciality-form.component').then(
        (m) => m.SpecialityFormComponent
      ),
  },
  {
    path: 'programs',
    canActivate: withPermission('PROGRAM_VIEW', 'PROGRAM_MANAGE'),
    loadComponent: () =>
      import('./features/program/program-list/program-list.component').then(
        (m) => m.ProgramListComponent
      ),
  },
  {
    path: 'programs/new',
    canActivate: withPermission('PROGRAM_MANAGE'),
    loadComponent: () =>
      import('./features/program/program-form/program-form.component').then(
        (m) => m.ProgramFormComponent
      ),
  },
  {
    path: 'programs/:id/edit',
    canActivate: withPermission('PROGRAM_MANAGE'),
    loadComponent: () =>
      import('./features/program/program-form/program-form.component').then(
        (m) => m.ProgramFormComponent
      ),
  },
  {
    path: 'courses',
    canActivate: withPermission('COURSE_VIEW', 'COURSE_MANAGE'),
    loadComponent: () =>
      import('./features/course/course-list/course-list.component').then(
        (m) => m.CourseListComponent
      ),
  },
  {
    path: 'courses/new',
    canActivate: withPermission('COURSE_MANAGE'),
    loadComponent: () =>
      import('./features/course/course-form/course-form.component').then(
        (m) => m.CourseFormComponent
      ),
  },
  {
    path: 'courses/:id/edit',
    canActivate: withPermission('COURSE_MANAGE'),
    loadComponent: () =>
      import('./features/course/course-form/course-form.component').then(
        (m) => m.CourseFormComponent
      ),
  },
  {
    path: 'subjects',
    canActivate: withPermission('SUBJECT_VIEW', 'SUBJECT_MANAGE'),
    loadComponent: () =>
      import('./features/subject/subject-list/subject-list.component').then(
        (m) => m.SubjectListComponent
      ),
  },
  {
    path: 'subjects/new',
    canActivate: withPermission('SUBJECT_MANAGE'),
    loadComponent: () =>
      import('./features/subject/subject-form/subject-form.component').then(
        (m) => m.SubjectFormComponent
      ),
  },
  {
    path: 'subjects/:id/edit',
    canActivate: withPermission('SUBJECT_MANAGE'),
    loadComponent: () =>
      import('./features/subject/subject-form/subject-form.component').then(
        (m) => m.SubjectFormComponent
      ),
  },
  {
    path: 'academic-years',
    canActivate: withPermission('ACADEMIC_YEAR_VIEW', 'ACADEMIC_YEAR_MANAGE'),
    loadComponent: () =>
      import('./features/academic-year/academic-year-list/academic-year-list.component').then(
        (m) => m.AcademicYearListComponent
      ),
  },
  {
    path: 'academic-years/new',
    canActivate: withPermission('ACADEMIC_YEAR_MANAGE'),
    loadComponent: () =>
      import('./features/academic-year/academic-year-form/academic-year-form.component').then(
        (m) => m.AcademicYearFormComponent
      ),
  },
  {
    path: 'academic-years/:id/edit',
    canActivate: withPermission('ACADEMIC_YEAR_MANAGE'),
    loadComponent: () =>
      import('./features/academic-year/academic-year-form/academic-year-form.component').then(
        (m) => m.AcademicYearFormComponent
      ),
  },
  {
    path: 'academic-years/:id/detail',
    canActivate: withPermission('ACADEMIC_YEAR_VIEW', 'ACADEMIC_YEAR_MANAGE'),
    loadComponent: () =>
      import('./features/academic-year/academic-year-form/academic-year-form.component').then(
        (m) => m.AcademicYearFormComponent
      ),
  },
  {
    path: 'academic-calendar',
    canActivate: withPermission('ACADEMIC_CALENDAR_VIEW', 'ACADEMIC_CALENDAR_MANAGE'),
    loadComponent: () =>
      import('./features/academic-year/academic-calendar/academic-calendar.component').then(
        (m) => m.AcademicCalendarComponent
      ),
  },
  {
    path: 'number-sequences',
    canActivate: withPermission('NUMBER_SERIES_VIEW', 'NUMBER_SEQUENCE_VIEW'),
    loadComponent: () =>
      import('./features/settings/number-sequences/number-sequences-list.component').then(
        (m) => m.NumberSequencesListComponent
      ),
  },
  {
    path: 'number-sequences/new',
    canActivate: withPermission('NUMBER_SERIES_MANAGE'),
    loadComponent: () =>
      import('./features/settings/number-sequences/number-series-form.component').then(
        (m) => m.NumberSeriesFormComponent
      ),
  },
  {
    path: 'number-sequences/:id/edit',
    canActivate: withPermission('NUMBER_SERIES_MANAGE'),
    loadComponent: () =>
      import('./features/settings/number-sequences/number-series-form.component').then(
        (m) => m.NumberSeriesFormComponent
      ),
  },
  {
    path: 'labs',
    canActivate: withPermission('LAB_VIEW', 'LAB_MANAGE'),
    loadComponent: () =>
      import('./features/lab/lab-list/lab-list.component').then((m) => m.LabListComponent),
  },
  {
    path: 'labs/new',
    canActivate: withPermission('LAB_MANAGE'),
    loadComponent: () =>
      import('./features/lab/lab-form/lab-form.component').then((m) => m.LabFormComponent),
  },
  {
    path: 'labs/:id',
    canActivate: withPermission('LAB_VIEW', 'LAB_MANAGE'),
    loadComponent: () =>
      import('./features/lab/lab-detail/lab-detail.component').then((m) => m.LabDetailComponent),
  },
  {
    path: 'labs/:id/edit',
    canActivate: withPermission('LAB_MANAGE'),
    loadComponent: () =>
      import('./features/lab/lab-form/lab-form.component').then((m) => m.LabFormComponent),
  },
  {
    path: 'faculty',
    canActivate: withPermission('FACULTY_VIEW', 'FACULTY_MANAGE'),
    loadComponent: () =>
      import('./features/faculty/faculty-list/faculty-list.component').then(
        (m) => m.FacultyListComponent
      ),
  },
  {
    path: 'faculty/document-config',
    canActivate: withPermission('FACULTY_MANAGE'),
    loadComponent: () =>
      import('./features/faculty/faculty-doc-config/faculty-doc-config.component').then(
        (m) => m.FacultyDocConfigComponent
      ),
  },
  {
    path: 'faculty/new',
    canActivate: withPermission('FACULTY_MANAGE'),
    loadComponent: () =>
      import('./features/faculty/faculty-form/faculty-form.component').then(
        (m) => m.FacultyFormComponent
      ),
  },
  {
    path: 'faculty/:id',
    canActivate: withPermission('FACULTY_VIEW', 'FACULTY_MANAGE'),
    loadComponent: () =>
      import('./features/faculty/faculty-detail/faculty-detail.component').then(
        (m) => m.FacultyDetailComponent
      ),
  },
  {
    path: 'faculty/:id/edit',
    canActivate: withPermission('FACULTY_MANAGE'),
    loadComponent: () =>
      import('./features/faculty/faculty-form/faculty-form.component').then(
        (m) => m.FacultyFormComponent
      ),
  },
  {
    path: 'students',
    canActivate: withPermission('STUDENT_VIEW', 'STUDENT_CREATE', 'STUDENT_EDIT'),
    loadComponent: () =>
      import('./features/student/student-list/student-list.component').then(
        (m) => m.StudentListComponent
      ),
  },
  {
    path: 'students/new',
    canActivate: withPermission('STUDENT_CREATE'),
    loadComponent: () =>
      import('./features/student/student-form/student-form.component').then(
        (m) => m.StudentFormComponent
      ),
  },
  {
    path: 'students/roll-numbers',
    canActivate: withPermission('ROLL_NUMBER_ASSIGN'),
    loadComponent: () =>
      import('./features/student/roll-number-assignment/roll-number-assignment.component').then(
        (m) => m.RollNumberAssignmentComponent
      ),
  },
  {
    path: 'students/retro-admit',
    canActivate: withPermission('RETRO_ADMIT'),
    loadComponent: () =>
      import('./features/student/retro-admit/retro-admit.component').then(
        (m) => m.RetroAdmitComponent
      ),
  },
  {
    // Must stay ahead of 'students/:id' below -- a static path segment needs to win the route
    // match before the ':id' wildcard would otherwise swallow it as an id value.
    path: 'students/ai-search',
    canActivate: withPermission('STUDENT_AI_SEARCH_VIEW'),
    loadComponent: () =>
      import('./features/student/ai-search/ai-search.component').then(
        (m) => m.AiSearchComponent
      ),
  },
  {
    path: 'students/:id',
    canActivate: withPermission('STUDENT_VIEW', 'STUDENT_EDIT'),
    loadComponent: () =>
      import('./features/student/student-detail/student-detail.component').then(
        (m) => m.StudentDetailComponent
      ),
  },
  {
    path: 'students/:id/edit',
    canActivate: withPermission('STUDENT_EDIT'),
    loadComponent: () =>
      import('./features/student/student-form/student-form.component').then(
        (m) => m.StudentFormComponent
      ),
  },
  {
    path: 'scholarships',
    canActivate: [authGuard, requiresPermission('SCHOLARSHIP_MANAGE')],
    loadComponent: () =>
      import('./features/scholarship/scholarship-type-list/scholarship-type-list.component').then(
        (m) => m.ScholarshipTypeListComponent
      ),
  },
  {
    path: 'scholarships/new',
    canActivate: [authGuard, requiresPermission('SCHOLARSHIP_MANAGE')],
    loadComponent: () =>
      import('./features/scholarship/scholarship-type-form/scholarship-type-form.component').then(
        (m) => m.ScholarshipTypeFormComponent
      ),
  },
  {
    path: 'scholarships/:id/edit',
    canActivate: [authGuard, requiresPermission('SCHOLARSHIP_MANAGE')],
    loadComponent: () =>
      import('./features/scholarship/scholarship-type-form/scholarship-type-form.component').then(
        (m) => m.ScholarshipTypeFormComponent
      ),
  },
  {
    path: 'scholarship-applications',
    canActivate: [authGuard, requiresPermission('SCHOLARSHIP_APPROVE')],
    loadComponent: () =>
      import('./features/scholarship/scholarship-applications-list/scholarship-applications-list.component').then(
        (m) => m.ScholarshipApplicationsListComponent
      ),
  },
  {
    path: 'certificates',
    canActivate: withPermission('CERTIFICATE_VIEW'),
    loadComponent: () =>
      import('./features/certificates/certificate-list/certificate-list.component').then(
        (m) => m.CertificateListComponent
      ),
  },
  {
    path: 'attendance',
    canActivate: withPermission('ATTENDANCE_VIEW', 'ATTENDANCE_MANAGE'),
    loadComponent: () =>
      import('./features/attendance/attendance-list/attendance-list.component').then(
        (m) => m.AttendanceListComponent
      ),
  },
  {
    path: 'attendance/mark',
    canActivate: withPermission('ATTENDANCE_MANAGE'),
    loadComponent: () =>
      import('./features/attendance/attendance-mark/attendance-mark.component').then(
        (m) => m.AttendanceMarkComponent
      ),
  },
  {
    path: 'fee-structures',
    canActivate: withPermission('FEE_STRUCTURE_VIEW', 'FEE_STRUCTURE_MANAGE'),
    loadComponent: () =>
      import('./features/finance/fee-structure-list/fee-structure-list.component').then(
        (m) => m.FeeStructureListComponent
      ),
  },
  {
    path: 'fee-structures/new',
    canActivate: withPermission('FEE_STRUCTURE_MANAGE'),
    loadComponent: () =>
      import('./features/finance/fee-structure-form/fee-structure-form.component').then(
        (m) => m.FeeStructureFormComponent
      ),
  },
  {
    path: 'fee-structures/edit',
    canActivate: withPermission('FEE_STRUCTURE_MANAGE'),
    loadComponent: () =>
      import('./features/finance/fee-structure-form/fee-structure-form.component').then(
        (m) => m.FeeStructureFormComponent
      ),
  },
  {
    path: 'fee-structures/:id/edit',
    canActivate: withPermission('FEE_STRUCTURE_MANAGE'),
    loadComponent: () =>
      import('./features/finance/fee-structure-form/fee-structure-form.component').then(
        (m) => m.FeeStructureFormComponent
      ),
  },
  {
    path: 'fee-collection',
    canActivate: withPermission('FEE_COLLECT'),
    loadComponent: () =>
      import('./features/finance/fee-collection/fee-collection.component').then(
        (m) => m.FeeCollectionComponent
      ),
  },
  {
    path: 'receipts',
    canActivate: withPermission('RECEIPT_VIEW'),
    loadComponent: () =>
      import('./features/finance/receipts-list/receipts-list.component').then(
        (m) => m.ReceiptsListComponent
      ),
  },
  {
    path: 'commission-explorer',
    canActivate: withPermission('COMMISSION_VIEW', 'COMMISSION_MANAGE', 'COMMISSION_SETTLE'),
    loadComponent: () =>
      import('./features/commission-explorer/commission-explorer-list/commission-explorer-list.component').then(
        (m) => m.CommissionExplorerListComponent
      ),
  },
  {
    path: 'refund-approvals',
    canActivate: withPermission('FEE_REFUND_APPROVE'),
    loadComponent: () =>
      import('./features/finance/fee-refund-list/fee-refund-list.component').then(
        (m) => m.FeeRefundListComponent
      ),
  },
  {
    path: 'finance/instruments',
    canActivate: withPermission(
      'CASH_SETTLEMENT_VIEW',
      'CASH_SETTLEMENT_CREATE',
      'CASH_SETTLEMENT_ACKNOWLEDGE',
      'CASH_SETTLEMENT_BANK_DEPOSIT',
      'CASH_SETTLEMENT_OVERRIDE'
    ),
    loadComponent: () =>
      import('./features/finance/instruments/instrument-register/instrument-register.component').then(
        (m) => m.InstrumentRegisterComponent
      ),
  },
  {
    path: 'misc-collections',
    canActivate: withPermission(
      'MISC_COLLECTION_VIEW',
      'MISC_COLLECTION_CREATE',
      'MISC_COLLECTION_VOID'
    ),
    loadComponent: () =>
      import('./features/finance/misc-collections/misc-collection-list/misc-collection-list.component').then(
        (m) => m.MiscCollectionListComponent
      ),
  },
  {
    path: 'cash-settlements',
    canActivate: withPermission(
      'CASH_SETTLEMENT_VIEW',
      'CASH_SETTLEMENT_CREATE',
      'CASH_SETTLEMENT_ACKNOWLEDGE',
      'CASH_SETTLEMENT_BANK_DEPOSIT',
      'CASH_SETTLEMENT_OVERRIDE'
    ),
    loadChildren: () =>
      import('./features/finance/cash-settlement/cash-settlement.routes').then(
        (m) => m.CASH_SETTLEMENT_ROUTES
      ),
  },
  {
    path: 'equipment',
    canActivate: withPermission('EQUIPMENT_VIEW', 'EQUIPMENT_MANAGE'),
    loadComponent: () =>
      import('./features/equipment/equipment-list/equipment-list.component').then(
        (m) => m.EquipmentListComponent
      ),
  },
  {
    path: 'equipment/new',
    canActivate: withPermission('EQUIPMENT_MANAGE'),
    loadComponent: () =>
      import('./features/equipment/equipment-form/equipment-form.component').then(
        (m) => m.EquipmentFormComponent
      ),
  },
  {
    path: 'equipment/:id/edit',
    canActivate: withPermission('EQUIPMENT_MANAGE'),
    loadComponent: () =>
      import('./features/equipment/equipment-form/equipment-form.component').then(
        (m) => m.EquipmentFormComponent
      ),
  },
  {
    path: 'maintenance',
    canActivate: withPermission('MAINTENANCE_VIEW', 'MAINTENANCE_MANAGE'),
    loadComponent: () =>
      import('./features/maintenance/maintenance-list/maintenance-list.component').then(
        (m) => m.MaintenanceListComponent
      ),
  },
  {
    path: 'maintenance/new',
    canActivate: withPermission('MAINTENANCE_MANAGE'),
    loadComponent: () =>
      import('./features/maintenance/maintenance-form/maintenance-form.component').then(
        (m) => m.MaintenanceFormComponent
      ),
  },
  {
    path: 'maintenance/:id/edit',
    canActivate: withPermission('MAINTENANCE_MANAGE'),
    loadComponent: () =>
      import('./features/maintenance/maintenance-form/maintenance-form.component').then(
        (m) => m.MaintenanceFormComponent
      ),
  },
  {
    path: 'examinations',
    canActivate: withPermission('EXAMINATION_VIEW', 'EXAMINATION_MANAGE'),
    loadComponent: () =>
      import('./features/examination/examination-list/examination-list.component').then(
        (m) => m.ExaminationListComponent
      ),
  },
  {
    path: 'examinations/new',
    canActivate: withPermission('EXAMINATION_MANAGE'),
    loadComponent: () =>
      import('./features/examination/examination-form/examination-form.component').then(
        (m) => m.ExaminationFormComponent
      ),
  },
  {
    path: 'examinations/:id/edit',
    canActivate: withPermission('EXAMINATION_MANAGE'),
    loadComponent: () =>
      import('./features/examination/examination-form/examination-form.component').then(
        (m) => m.ExaminationFormComponent
      ),
  },
  {
    path: 'exam-results',
    canActivate: withPermission('EXAM_RESULT_VIEW', 'EXAM_RESULT_MANAGE'),
    loadComponent: () =>
      import('./features/examination/exam-result-list/exam-result-list.component').then(
        (m) => m.ExamResultListComponent
      ),
  },
  {
    path: 'student-promotions',
    canActivate: withPermission('STUDENT_PROMOTION_VIEW', 'STUDENT_PROMOTION_MANAGE'),
    loadComponent: () =>
      import('./features/student-promotion/student-promotion.component').then(
        (m) => m.StudentPromotionComponent
      ),
  },
  {
    path: 'syllabi',
    canActivate: withPermission('SYLLABUS_VIEW', 'SYLLABUS_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/syllabus-list/syllabus-list.component').then(
        (m) => m.SyllabusListComponent
      ),
  },
  {
    path: 'syllabi/new',
    canActivate: withPermission('SYLLABUS_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/syllabus-form/syllabus-form.component').then(
        (m) => m.SyllabusFormComponent
      ),
  },
  {
    path: 'experiments',
    canActivate: withPermission('EXPERIMENT_VIEW', 'EXPERIMENT_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/experiment-list/experiment-list.component').then(
        (m) => m.ExperimentListComponent
      ),
  },
  {
    path: 'experiments/new',
    canActivate: withPermission('EXPERIMENT_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/experiment-form/experiment-form.component').then(
        (m) => m.ExperimentFormComponent
      ),
  },
  {
    path: 'experiments/:id/edit',
    canActivate: withPermission('EXPERIMENT_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/experiment-form/experiment-form.component').then(
        (m) => m.ExperimentFormComponent
      ),
  },
  {
    path: 'curriculum-mappings',
    canActivate: withPermission('COPO_VIEW', 'COPO_MANAGE', 'CURRICULUM_VIEW'),
    loadComponent: () =>
      import('./features/curriculum/co-po-mapping/co-po-mapping.component').then(
        (m) => m.CoPoMappingComponent
      ),
  },
  {
    path: 'curriculum-mappings/new',
    canActivate: withPermission('COPO_MANAGE', 'CURRICULUM_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/co-po-mapping-form/co-po-mapping-form.component').then(
        (m) => m.CoPoMappingFormComponent
      ),
  },
  {
    path: 'curriculum-mappings/:id/edit',
    canActivate: withPermission('COPO_MANAGE', 'CURRICULUM_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/co-po-mapping-form/co-po-mapping-form.component').then(
        (m) => m.CoPoMappingFormComponent
      ),
  },
  {
    path: 'curriculum-versions',
    canActivate: withPermission('CURRICULUM_VIEW', 'CURRICULUM_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/curriculum-version-list/curriculum-version-list.component').then(
        (m) => m.CurriculumVersionListComponent
      ),
  },
  {
    path: 'curriculum-versions/new',
    canActivate: withPermission('CURRICULUM_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/curriculum-version-form/curriculum-version-form.component').then(
        (m) => m.CurriculumVersionFormComponent
      ),
  },
  {
    path: 'curriculum-versions/:id/edit',
    canActivate: withPermission('CURRICULUM_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/curriculum-version-form/curriculum-version-form.component').then(
        (m) => m.CurriculumVersionFormComponent
      ),
  },
  {
    path: 'curriculum-map/:id',
    canActivate: withPermission('CURRICULUM_VIEW', 'CURRICULUM_MANAGE'),
    loadComponent: () =>
      import('./features/curriculum/curriculum-map/curriculum-map.component').then(
        (m) => m.CurriculumMapComponent
      ),
  },
  {
    path: 'course-offerings',
    canActivate: withPermission('COURSE_VIEW', 'COURSE_MANAGE'),
    loadComponent: () =>
      import('./features/course-offering/course-offering-list/course-offering-list.component').then(
        (m) => m.CourseOfferingListComponent
      ),
  },
  {
    path: 'assign-faculty',
    canActivate: withPermission('COURSE_VIEW', 'COURSE_MANAGE'),
    loadComponent: () =>
      import('./features/assign-faculty/assign-faculty-list.component').then(
        (m) => m.AssignFacultyListComponent
      ),
  },
  {
    path: 'my-timetable/student',
    canActivate: withPermission('MY_TIMETABLE_VIEW_STUDENT', 'TIMETABLE_VIEW'),
    data: { audience: 'STUDENT' },
    loadComponent: () =>
      import('./features/timetable/my-timetable/my-timetable.component').then(
        (m) => m.MyTimetableComponent
      ),
  },
  {
    path: 'my-timetable/staff',
    canActivate: withPermission('MY_TIMETABLE_VIEW_STAFF', 'TIMETABLE_VIEW'),
    data: { audience: 'STAFF' },
    loadComponent: () =>
      import('./features/timetable/my-timetable/my-timetable.component').then(
        (m) => m.MyTimetableComponent
      ),
  },
  {
    path: 'student/my-dashboard',
    canActivate: withPermission('MY_ATTENDANCE_VIEW', 'MY_EXAM_RESULT_VIEW'),
    loadComponent: () =>
      import('./features/student-portal/student-dashboard/student-dashboard.component').then(
        (m) => m.StudentDashboardComponent
      ),
  },
  {
    path: 'student/my-fees',
    canActivate: withPermission('MY_FEE_VIEW'),
    loadComponent: () =>
      import('./features/student-portal/my-fees/my-fees.component').then(
        (m) => m.MyFeesComponent
      ),
  },
  {
    path: 'parent/my-wards',
    canActivate: withPermission('MY_WARD_ATTENDANCE_VIEW', 'MY_WARD_EXAM_RESULT_VIEW'),
    loadComponent: () =>
      import('./features/parent-portal/parent-dashboard/parent-dashboard.component').then(
        (m) => m.ParentDashboardComponent
      ),
  },
  {
    path: 'parent/my-wards/fees',
    canActivate: withPermission('MY_WARD_FEE_VIEW'),
    loadComponent: () =>
      import('./features/parent-portal/ward-fees/ward-fees.component').then(
        (m) => m.WardFeesComponent
      ),
  },
  {
    path: 'timetable/timetable-builder',
    canActivate: withPermission('TIMETABLE_VIEW'),
    loadComponent: () =>
      import('./features/timetable/timetable-builder/timetable-builder.component').then(
        (m) => m.TimetableBuilderComponent
      ),
  },
  {
    path: 'timetable/capacity-planner',
    canActivate: withPermission('TIMETABLE_CAPACITY_PLANNER_VIEW'),
    loadComponent: () =>
      import('./features/timetable/capacity-planner/capacity-planner.component').then(
        (m) => m.CapacityPlannerComponent
      ),
  },
  {
    path: 'timetable/capacity-auto-plan',
    canActivate: withPermission('TIMETABLE_CAPACITY_PLANNER_VIEW'),
    loadComponent: () =>
      import('./features/timetable/capacity-auto-plan/capacity-auto-plan.component').then(
        (m) => m.CapacityAutoPlanComponent
      ),
  },
  {
    path: 'timetable/workload-rules',
    canActivate: withPermission('TIMETABLE_WORKLOAD_RULES_VIEW', 'TIMETABLE_WORKLOAD_RULES_MANAGE'),
    loadComponent: () =>
      import('./features/timetable/faculty-workload-rules/faculty-workload-rules.component').then(
        (m) => m.FacultyWorkloadRulesComponent
      ),
  },
  {
    path: 'timetable',
    canActivate: withPermission('TIMETABLE_VIEW'),
    loadComponent: () =>
      import('./features/timetable/timetable-view/timetable-view.component').then(
        (m) => m.TimetableViewComponent
      ),
  },
  {
    path: 'progress-report',
    canActivate: withPermission('PROGRESS_REPORT_VIEW'),
    loadComponent: () =>
      import('./features/timetable/progress-report/progress-report.component').then(
        (m) => m.ProgressReportComponent
      ),
  },
  {
    path: 'timetable/resource-grid',
    canActivate: withPermission('TIMETABLE_FACULTY_GRID_VIEW', 'TIMETABLE_CLASSROOM_GRID_VIEW'),
    loadComponent: () =>
      import('./features/timetable/resource-timetable-grid/resource-timetable-grid.component').then(
        (m) => m.ResourceTimetableGridComponent
      ),
  },
  {
    path: 'faculty-absence',
    canActivate: withPermission('FACULTY_ABSENCE_VIEW'),
    loadComponent: () =>
      import('./features/timetable/faculty-absence-list/faculty-absence-list.component').then(
        (m) => m.FacultyAbsenceListComponent
      ),
  },
  {
    path: 'timetable/special-classes/my-requests',
    canActivate: withPermission('TIMETABLE_SPECIAL_CLASS_VIEW'),
    loadComponent: () =>
      import('./features/timetable/special-classes/my-requests/my-requests-list.component').then(
        (m) => m.MyRequestsListComponent
      ),
  },
  {
    path: 'timetable/special-classes/approval-queue',
    canActivate: withPermission('TIMETABLE_SPECIAL_CLASS_HISTORY_VIEW'),
    loadComponent: () =>
      import('./features/timetable/special-classes/approval-queue/approval-queue-list.component').then(
        (m) => m.ApprovalQueueListComponent
      ),
  },
  {
    path: 'timetable/escort-rotation/my-duties',
    canActivate: withPermission('TIMETABLE_ESCORT_ROTATION_VIEW'),
    loadComponent: () =>
      import('./features/escort-rotation/my-escort-duties/my-escort-duties.component').then(
        (m) => m.MyEscortDutiesComponent
      ),
  },
  {
    path: 'faculty-availability',
    canActivate: withPermission('FACULTY_AVAILABILITY_VIEW', 'FACULTY_AVAILABILITY_MANAGE'),
    loadComponent: () =>
      import('./features/faculty-availability/faculty-availability.component').then(
        (m) => m.FacultyAvailabilityComponent
      ),
  },
  {
    path: 'elective-assignment',
    canActivate: withPermission('COURSE_REGISTRATION_ELECTIVE_ASSIGN'),
    loadComponent: () =>
      import('./features/elective-assignment/elective-assignment.component').then(
        (m) => m.ElectiveAssignmentComponent
      ),
  },
  {
    path: 'lab-schedules',
    canActivate: withPermission('TIMETABLE_VIEW'),
    loadComponent: () =>
      import('./features/lab-schedule/lab-schedule-list/lab-schedule-list.component').then(
        (m) => m.LabScheduleListComponent
      ),
  },
  {
    path: 'lab-schedules/:id/edit',
    canActivate: withPermission('LAB_SCHEDULE_MANAGE'),
    loadComponent: () =>
      import('./features/lab-schedule/lab-schedule-form/lab-schedule-form.component').then(
        (m) => m.LabScheduleFormComponent
      ),
  },
  {
    path: 'fee-reports',
    canActivate: withPermission('FEE_REPORT_VIEW'),
    loadComponent: () =>
      import('./features/fee-reports/fee-reports-dashboard/fee-reports-dashboard.component').then(
        (m) => m.FeeReportsDashboardComponent
      ),
  },
  {
    path: 'reports',
    canActivate: withPermission('REPORT_VIEW'),
    loadComponent: () =>
      import('./features/reports/reports-dashboard/reports-dashboard.component').then(
        (m) => m.ReportsDashboardComponent
      ),
  },
  {
    path: 'import',
    canActivate: withPermission('IMPORT_DATA'),
    loadComponent: () =>
      import('./features/import/import.component').then((m) => m.ImportComponent),
  },
  {
    path: 'user-management',
    canActivate: withPermission('USER_VIEW'),
    loadComponent: () =>
      import('./features/user-management/user-management.component').then(
        (m) => m.UserManagementComponent
      ),
  },
  {
    path: 'role-management',
    canActivate: withPermission('ROLE_VIEW'),
    loadComponent: () =>
      import('./features/role-management/role-management.component').then(
        (m) => m.RoleManagementComponent
      ),
  },
  {
    path: 'permission-tiers',
    canActivate: withPermission('PERMISSION_TIER_MANAGE'),
    loadComponent: () =>
      import('./features/permission-tier/permission-tier.component').then(
        (m) => m.PermissionTierComponent
      ),
  },
  {
    path: 'settings',
    canActivate: withPermission('SETTINGS_VIEW', 'SETTINGS_MANAGE'),
    loadComponent: () =>
      import('./features/settings/settings-shell.component').then(
        (m) => m.SettingsShellComponent
      ),
  },
  { path: 'settings/branding',      redirectTo: '/settings', pathMatch: 'full' },
  { path: 'settings/integrations',  redirectTo: '/settings', pathMatch: 'full' },
  {
    path: 'settings/new',
    canActivate: withPermission('SETTINGS_MANAGE'),
    loadComponent: () =>
      import('./features/settings/system-configuration-form/system-configuration-form.component').then(
        (m) => m.SystemConfigurationFormComponent
      ),
  },
  {
    path: 'settings/:id/edit',
    canActivate: withPermission('SETTINGS_MANAGE'),
    loadComponent: () =>
      import('./features/settings/system-configuration-form/system-configuration-form.component').then(
        (m) => m.SystemConfigurationFormComponent
      ),
  },
  {
    path: 'staff-referrers',
    canActivate: withPermission('STAFF_REFERRER_VIEW', 'STAFF_REFERRER_MANAGE'),
    loadComponent: () =>
      import('./features/staff-referrer/staff-referrer-list/staff-referrer-list.component').then(
        (m) => m.StaffReferrerListComponent
      ),
  },
  {
    path: 'staff-referrers/new',
    canActivate: withPermission('STAFF_REFERRER_MANAGE'),
    loadComponent: () =>
      import('./features/staff-referrer/staff-referrer-form/staff-referrer-form.component').then(
        (m) => m.StaffReferrerFormComponent
      ),
  },
  {
    path: 'staff-referrers/:id/edit',
    canActivate: withPermission('STAFF_REFERRER_MANAGE'),
    loadComponent: () =>
      import('./features/staff-referrer/staff-referrer-form/staff-referrer-form.component').then(
        (m) => m.StaffReferrerFormComponent
      ),
  },
  {
    path: 'agents',
    canActivate: withPermission('AGENT_VIEW', 'AGENT_MANAGE'),
    loadComponent: () =>
      import('./features/agent/agent-list/agent-list.component').then(
        (m) => m.AgentListComponent
      ),
  },
  {
    path: 'agents/new',
    canActivate: withPermission('AGENT_MANAGE'),
    loadComponent: () =>
      import('./features/agent/agent-form/agent-form.component').then(
        (m) => m.AgentFormComponent
      ),
  },
  {
    path: 'agents/:id/edit',
    canActivate: withPermission('AGENT_MANAGE'),
    loadComponent: () =>
      import('./features/agent/agent-form/agent-form.component').then(
        (m) => m.AgentFormComponent
      ),
  },
  {
    path: 'enquiries',
    canActivate: withPermission('ENQUIRY_VIEW', 'ENQUIRY_CREATE', 'ENQUIRY_EDIT'),
    loadComponent: () =>
      import('./features/enquiry/enquiry-list/enquiry-list.component').then(
        (m) => m.EnquiryListComponent
      ),
  },
  {
    path: 'enquiries/document-submission',
    canActivate: withPermission('DOCUMENT_SUBMISSION_VIEW', 'DOCUMENT_SUBMISSION_MANAGE'),
    loadComponent: () =>
      import('./features/enquiry/document-submission/document-submission-list.component').then(
        (m) => m.DocumentSubmissionListComponent
      ),
  },
  {
    path: 'enquiries/document-submission/:id',
    canActivate: withPermission('DOCUMENT_SUBMISSION_VIEW', 'DOCUMENT_SUBMISSION_MANAGE'),
    loadComponent: () =>
      import('./features/enquiry/document-collection/document-collection.component').then(
        (m) => m.DocumentCollectionComponent
      ),
  },
  {
    path: 'enquiries/document-verification',
    canActivate: withPermission('DOCUMENT_VERIFICATION_MANAGE'),
    loadComponent: () =>
      import('./features/enquiry/document-verification/document-verification-list.component').then(
        (m) => m.DocumentVerificationListComponent
      ),
  },
  {
    path: 'enquiries/document-verification/:id',
    canActivate: withPermission('DOCUMENT_VERIFICATION_MANAGE'),
    loadComponent: () =>
      import('./features/enquiry/document-verification/document-verification-detail.component').then(
        (m) => m.DocumentVerificationDetailComponent
      ),
  },
  {
    path: 'enquiries/admission-completion',
    canActivate: withPermission('ADMISSION_CREATE', 'ADMISSION_EDIT'),
    loadComponent: () =>
      import('./features/enquiry/admission-completion/admission-completion-list.component').then(
        (m) => m.AdmissionCompletionListComponent
      ),
  },
  {
    path: 'enquiries/new',
    canActivate: withPermission('ENQUIRY_CREATE'),
    loadComponent: () =>
      import('./features/enquiry/enquiry-form/enquiry-form.component').then(
        (m) => m.EnquiryFormComponent
      ),
  },
  {
    path: 'enquiries/:id/edit',
    canActivate: withPermission('ENQUIRY_EDIT'),
    loadComponent: () =>
      import('./features/enquiry/enquiry-form/enquiry-form.component').then(
        (m) => m.EnquiryFormComponent
      ),
  },
  {
    path: 'enquiries/:id/convert',
    canActivate: withPermission('ADMISSION_CREATE', 'ADMISSION_EDIT'),
    loadComponent: () =>
      import('./features/enquiry/enquiry-convert/enquiry-convert.component').then(
        (m) => m.EnquiryConvertComponent
      ),
  },
  {
    path: 'enquiries/:id',
    canActivate: withPermission('ENQUIRY_VIEW', 'ENQUIRY_EDIT'),
    loadComponent: () =>
      import('./features/enquiry/enquiry-detail/enquiry-detail.component').then(
        (m) => m.EnquiryDetailComponent
      ),
  },
  {
    path: 'admissions',
    canActivate: withPermission('ADMISSION_VIEW', 'ADMISSION_CREATE', 'ADMISSION_EDIT'),
    loadComponent: () =>
      import('./features/admission/admission-list/admission-list.component').then(
        (m) => m.AdmissionListComponent
      ),
  },
  {
    // Must stay ahead of 'admissions/:id' below -- a static path segment needs to win the route
    // match before the ':id' wildcard would otherwise swallow it as an id value.
    path: 'admissions/ai-search',
    canActivate: withPermission('ADMISSION_DOCUMENT_AI_SEARCH_VIEW'),
    loadComponent: () =>
      import('./features/admission/ai-search/ai-search.component').then(
        (m) => m.AdmissionDocumentAiSearchComponent
      ),
  },
  {
    path: 'admissions/:id/edit',
    canActivate: withPermission('ADMISSION_EDIT'),
    loadComponent: () =>
      import('./features/admission/admission-form/admission-form.component').then(
        (m) => m.AdmissionFormComponent
      ),
  },
  {
    path: 'admissions/:id',
    canActivate: withPermission('ADMISSION_VIEW', 'ADMISSION_EDIT'),
    loadComponent: () =>
      import('./features/admission/admission-detail/admission-detail.component').then(
        (m) => m.AdmissionDetailComponent
      ),
  },
  {
    path: 'student-fees',
    canActivate: withPermission('STUDENT_FEE_VIEW', 'STUDENT_FEE_MANAGE'),
    loadComponent: () =>
      import('./features/finance/fee-explorer/fee-explorer.component').then(
        (m) => m.FeeExplorerComponent
      ),
  },
  {
    path: 'student-fees/finalize',
    canActivate: withPermission('FEE_FINALIZE'),
    loadComponent: () =>
      import('./features/finance/fee-finalization/fee-finalization.component').then(
        (m) => m.FeeFinalizationComponent
      ),
  },
  {
    path: 'student-fees/collect-payment',
    canActivate: withPermission('FEE_COLLECT'),
    loadComponent: () =>
      import('./features/finance/fee-collection/fee-collection.component').then(
        (m) => m.FeeCollectionComponent
      ),
  },
  {
    path: 'student-fees/:studentId',
    canActivate: withPermission('STUDENT_FEE_VIEW', 'STUDENT_FEE_MANAGE'),
    loadComponent: () =>
      import('./features/finance/student-fee-detail/student-fee-detail.component').then(
        (m) => m.StudentFeeDetailComponent
      ),
  },
  {
    path: 'referral-types',
    canActivate: withPermission('REFERRAL_TYPE_VIEW', 'REFERRAL_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/referral-type/referral-type-list/referral-type-list.component').then(
        (m) => m.ReferralTypeListComponent
      ),
  },
  {
    path: 'referral-types/new',
    canActivate: withPermission('REFERRAL_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/referral-type/referral-type-form/referral-type-form.component').then(
        (m) => m.ReferralTypeFormComponent
      ),
  },
  {
    path: 'referral-types/:id/edit',
    canActivate: withPermission('REFERRAL_TYPE_MANAGE'),
    loadComponent: () =>
      import('./features/referral-type/referral-type-form/referral-type-form.component').then(
        (m) => m.ReferralTypeFormComponent
      ),
  },
  // ── Masters: Community ───────────────────────────────────────────────────
  {
    path: 'communities',
    canActivate: [authGuard, requiresPermission('COMMUNITY_VIEW', 'COMMUNITY_MANAGE')],
    loadComponent: () =>
      import('./features/community/community-list/community-list.component').then(
        (m) => m.CommunityListComponent
      ),
  },
  {
    path: 'communities/new',
    canActivate: [authGuard, requiresPermission('COMMUNITY_MANAGE')],
    loadComponent: () =>
      import('./features/community/community-form/community-form.component').then(
        (m) => m.CommunityFormComponent
      ),
  },
  {
    path: 'communities/:id/edit',
    canActivate: [authGuard, requiresPermission('COMMUNITY_MANAGE')],
    loadComponent: () =>
      import('./features/community/community-form/community-form.component').then(
        (m) => m.CommunityFormComponent
      ),
  },
  // ── Masters: Blood Group ─────────────────────────────────────────────────
  {
    path: 'blood-groups',
    canActivate: [authGuard, requiresPermission('BLOOD_GROUP_VIEW', 'BLOOD_GROUP_MANAGE')],
    loadComponent: () =>
      import('./features/blood-group/blood-group-list/blood-group-list.component').then(
        (m) => m.BloodGroupListComponent
      ),
  },
  {
    path: 'blood-groups/new',
    canActivate: [authGuard, requiresPermission('BLOOD_GROUP_MANAGE')],
    loadComponent: () =>
      import('./features/blood-group/blood-group-form/blood-group-form.component').then(
        (m) => m.BloodGroupFormComponent
      ),
  },
  {
    path: 'blood-groups/:id/edit',
    canActivate: [authGuard, requiresPermission('BLOOD_GROUP_MANAGE')],
    loadComponent: () =>
      import('./features/blood-group/blood-group-form/blood-group-form.component').then(
        (m) => m.BloodGroupFormComponent
      ),
  },
  // ── Masters: Holiday Template ────────────────────────────────────────────
  {
    path: 'holiday-templates',
    canActivate: [authGuard, requiresPermission('HOLIDAY_TEMPLATE_VIEW', 'HOLIDAY_TEMPLATE_MANAGE')],
    loadComponent: () =>
      import('./features/holiday-template/holiday-template-list/holiday-template-list.component').then(
        (m) => m.HolidayTemplateListComponent
      ),
  },
  {
    path: 'holiday-templates/new',
    canActivate: [authGuard, requiresPermission('HOLIDAY_TEMPLATE_MANAGE')],
    loadComponent: () =>
      import('./features/holiday-template/holiday-template-form/holiday-template-form.component').then(
        (m) => m.HolidayTemplateFormComponent
      ),
  },
  {
    path: 'holiday-templates/:id/edit',
    canActivate: [authGuard, requiresPermission('HOLIDAY_TEMPLATE_MANAGE')],
    loadComponent: () =>
      import('./features/holiday-template/holiday-template-form/holiday-template-form.component').then(
        (m) => m.HolidayTemplateFormComponent
      ),
  },
  // ── Masters: Institution ─────────────────────────────────────────────────
  {
    path: 'institutions',
    canActivate: [authGuard, requiresPermission('INSTITUTION_VIEW', 'INSTITUTION_MANAGE')],
    loadComponent: () =>
      import('./features/institution/institution-list/institution-list.component').then(
        (m) => m.InstitutionListComponent
      ),
  },
  {
    path: 'institutions/new',
    canActivate: [authGuard, requiresPermission('INSTITUTION_MANAGE')],
    loadComponent: () =>
      import('./features/institution/institution-form/institution-form.component').then(
        (m) => m.InstitutionFormComponent
      ),
  },
  {
    path: 'institutions/:id/edit',
    canActivate: [authGuard, requiresPermission('INSTITUTION_MANAGE')],
    loadComponent: () =>
      import('./features/institution/institution-form/institution-form.component').then(
        (m) => m.InstitutionFormComponent
      ),
  },
  // ── India Locations / Location Master (Countries, States & Districts) ────────────────────
  {
    path: 'india-locations',
    canActivate: [authGuard, requiresPermission('INDIA_LOCATION_VIEW', 'INDIA_LOCATION_MANAGE')],
    loadComponent: () =>
      import('./features/india-location/india-location-list/india-location-list.component').then(
        (m) => m.IndiaLocationListComponent
      ),
  },
  {
    path: 'india-locations/countries/new',
    canActivate: [authGuard, requiresPermission('INDIA_LOCATION_MANAGE')],
    loadComponent: () =>
      import('./features/india-location/country-form/country-form.component').then(
        (m) => m.CountryFormComponent
      ),
  },
  {
    path: 'india-locations/countries/:id/edit',
    canActivate: [authGuard, requiresPermission('INDIA_LOCATION_MANAGE')],
    loadComponent: () =>
      import('./features/india-location/country-form/country-form.component').then(
        (m) => m.CountryFormComponent
      ),
  },
  {
    path: 'india-locations/states/new',
    canActivate: [authGuard, requiresPermission('INDIA_LOCATION_MANAGE')],
    loadComponent: () =>
      import('./features/india-location/india-state-form/india-state-form.component').then(
        (m) => m.IndiaStateFormComponent
      ),
  },
  {
    path: 'india-locations/states/:id/edit',
    canActivate: [authGuard, requiresPermission('INDIA_LOCATION_MANAGE')],
    loadComponent: () =>
      import('./features/india-location/india-state-form/india-state-form.component').then(
        (m) => m.IndiaStateFormComponent
      ),
  },
  {
    path: 'india-locations/states/:stateId/districts/new',
    canActivate: [authGuard, requiresPermission('INDIA_LOCATION_MANAGE')],
    loadComponent: () =>
      import('./features/india-location/india-district-form/india-district-form.component').then(
        (m) => m.IndiaDistrictFormComponent
      ),
  },
  {
    path: 'india-locations/districts/:id/edit',
    canActivate: [authGuard, requiresPermission('INDIA_LOCATION_MANAGE')],
    loadComponent: () =>
      import('./features/india-location/india-district-form/india-district-form.component').then(
        (m) => m.IndiaDistrictFormComponent
      ),
  },
  // ── Library ──────────────────────────────────────────────────────────────
  {
    path: 'library/books',
    canActivate: withPermission(
      'LIBRARY_CATALOGUE_VIEW',
      'LIBRARY_CATALOGUE_CREATE',
      'LIBRARY_CATALOGUE_EDIT',
      'LIBRARY_CATALOGUE_EXPORT',
      'LIBRARY_CATALOGUE_MANAGE'
    ),
    loadComponent: () =>
      import('./features/library/library-book-list/library-book-list.component').then(
        (m) => m.LibraryBookListComponent
      ),
  },
  {
    path: 'library/books/new',
    canActivate: withPermission('LIBRARY_CATALOGUE_CREATE', 'LIBRARY_CATALOGUE_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-book-form/library-book-form.component').then(
        (m) => m.LibraryBookFormComponent
      ),
  },
  {
    path: 'library/import',
    canActivate: withPermission('LIBRARY_IMPORT', 'LIBRARY_PERIODICAL_IMPORT'),
    loadComponent: () =>
      import('./features/library/library-import/library-import.component').then(
        (m) => m.LibraryImportComponent
      ),
  },
  {
    path: 'library/books/:id/edit',
    canActivate: withPermission('LIBRARY_CATALOGUE_EDIT', 'LIBRARY_CATALOGUE_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-book-form/library-book-form.component').then(
        (m) => m.LibraryBookFormComponent
      ),
  },
  {
    path: 'library/issues',
    canActivate: withPermission(
      'LIBRARY_ISSUE_VIEW',
      'LIBRARY_ISSUE_CREATE',
      'LIBRARY_ISSUE_EDIT',
      'LIBRARY_ISSUE_EXPORT',
      'LIBRARY_ISSUE_MANAGE'
    ),
    loadComponent: () =>
      import('./features/library/library-issue-list/library-issue-list.component').then(
        (m) => m.LibraryIssueListComponent
      ),
  },
  {
    path: 'library/issues/new',
    canActivate: withPermission('LIBRARY_QUICK_ISSUE', 'LIBRARY_ISSUE_CREATE', 'LIBRARY_ISSUE_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-issue-form/library-issue-form.component').then(
        (m) => m.LibraryIssueFormComponent
      ),
  },
  {
    path: 'library/periodicals',
    canActivate: withPermission('LIBRARY_PERIODICAL_VIEW', 'LIBRARY_PERIODICAL_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-periodical-list/library-periodical-list.component').then(
        (m) => m.LibraryPeriodicalListComponent
      ),
  },
  {
    path: 'library/periodicals/new',
    canActivate: withPermission('LIBRARY_PERIODICAL_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-periodical-form/library-periodical-form.component').then(
        (m) => m.LibraryPeriodicalFormComponent
      ),
  },
  {
    path: 'library/periodicals/:id/edit',
    canActivate: withPermission('LIBRARY_PERIODICAL_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-periodical-form/library-periodical-form.component').then(
        (m) => m.LibraryPeriodicalFormComponent
      ),
  },
  {
    path: 'library/settings',
    canActivate: withPermission('LIBRARY_SETTINGS_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-settings/library-settings.component').then(
        (m) => m.LibrarySettingsComponent
      ),
  },
  {
    path: 'library/reports',
    canActivate: withPermission('LIBRARY_REPORT_VIEW'),
    loadComponent: () =>
      import('./features/library/library-reports/library-reports.component').then(
        (m) => m.LibraryReportsComponent
      ),
  },
  {
    path: 'library/my-issues',
    canActivate: withPermission('LIBRARY_ISSUE_VIEW', 'LIBRARY_ISSUE_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-my-issues/library-my-issues.component').then(
        (m) => m.LibraryMyIssuesComponent
      ),
  },
  {
    path: 'library/fines',
    canActivate: withPermission('LIBRARY_FINE_VIEW', 'LIBRARY_FINE_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-fines/library-fines.component').then(
        (m) => m.LibraryFinesComponent
      ),
  },
  {
    path: 'library/racks',
    canActivate: withPermission('LIBRARY_SHELF_VIEW', 'LIBRARY_SHELF_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-rack-list/library-rack-list.component').then(
        (m) => m.LibraryRackListComponent
      ),
  },
  {
    path: 'library/racks/new',
    canActivate: withPermission('LIBRARY_SHELF_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-rack-form/library-rack-form.component').then(
        (m) => m.LibraryRackFormComponent
      ),
  },
  {
    path: 'library/racks/:id/edit',
    canActivate: withPermission('LIBRARY_SHELF_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-rack-form/library-rack-form.component').then(
        (m) => m.LibraryRackFormComponent
      ),
  },
  {
    path: 'library/racks/:rackId/shelves',
    canActivate: withPermission('LIBRARY_SHELF_VIEW', 'LIBRARY_SHELF_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-shelf-list/library-shelf-list.component').then(
        (m) => m.LibraryShelfListComponent
      ),
  },
  {
    path: 'library/racks/:rackId/shelves/new',
    canActivate: withPermission('LIBRARY_SHELF_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-shelf-form/library-shelf-form.component').then(
        (m) => m.LibraryShelfFormComponent
      ),
  },
  {
    path: 'library/racks/:rackId/shelves/:id/edit',
    canActivate: withPermission('LIBRARY_SHELF_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-shelf-form/library-shelf-form.component').then(
        (m) => m.LibraryShelfFormComponent
      ),
  },
  {
    path: 'library/subject-categories',
    canActivate: withPermission('LIBRARY_SUBJECT_CATEGORY_VIEW', 'LIBRARY_SUBJECT_CATEGORY_MANAGE', 'LIBRARY_CATALOGUE_MANAGE'),
    loadComponent: () =>
      import('./features/library/library-subject-category-list/library-subject-category-list.component').then(
        (m) => m.LibrarySubjectCategoryListComponent
      ),
  },
  // ── Administration: User & Role Management ───────────────────────────────
  {
    path: 'user-management',
    canActivate: withPermission('USER_VIEW'),
    loadComponent: () =>
      import('./features/user-management/user-management.component').then(
        (m) => m.UserManagementComponent
      ),
  },
  {
    path: 'role-management',
    canActivate: withPermission('ROLE_VIEW'),
    loadComponent: () =>
      import('./features/role-management/role-management.component').then(
        (m) => m.RoleManagementComponent
      ),
  },
  {
    path: 'permission-tiers',
    canActivate: withPermission('PERMISSION_TIER_MANAGE'),
    loadComponent: () =>
      import('./features/permission-tier/permission-tier.component').then(
        (m) => m.PermissionTierComponent
      ),
  },
  {
    path: '',
    canActivate: [authGuard, homeRedirectGuard],
    component: HomeRedirectComponent,
    pathMatch: 'full',
  },
  {
    path: '**',
    canActivate: [authGuard, homeRedirectGuard],
    component: HomeRedirectComponent,
  },
];
