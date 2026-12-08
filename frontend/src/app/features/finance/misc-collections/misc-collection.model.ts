export type MiscCollectionSourceType =
  | 'INDIVIDUAL_STUDENT'
  | 'STUDENT_CLASS'
  | 'INDIVIDUAL_FACULTY'
  | 'FACULTY_GROUP'
  | 'WASTE_OR_ITEM_SALE';

export type MiscCollectionEntryMode = 'SINGLE' | 'BULK_MEMBER_LIST' | 'LUMP_SUM';
export type MiscCollectionEntryStatus = 'DRAFT' | 'CONFIRMED' | 'VOIDED';
export type MiscCollectionPaymentMode = 'CASH' | 'UPI' | 'BANK_TRANSFER';

export interface MiscCollectionCategory {
  id: number;
  code: string;
  name: string;
  description: string | null;
  applicableSource: 'ALL' | 'STUDENT' | 'FACULTY' | 'SALE';
  active: boolean;
  displayOrder: number;
}

export interface CreateCategoryRequest {
  code: string;
  name: string;
  description?: string | null;
  applicableSource: 'ALL' | 'STUDENT' | 'FACULTY' | 'SALE';
  displayOrder?: number | null;
}

export interface UpdateCategoryRequest {
  name: string;
  description?: string | null;
  applicableSource: 'ALL' | 'STUDENT' | 'FACULTY' | 'SALE';
  active: boolean;
  displayOrder?: number | null;
}

export interface MemberLineInput {
  memberId: number;
  amount: number;
  remarks?: string | null;
}

export interface MemberLineDto {
  id: number;
  memberType: 'STUDENT' | 'FACULTY';
  memberId: number;
  memberName: string;
  memberIdentifier: string | null;
  amount: number;
  remarks: string | null;
}

export interface SaveMiscCollectionRequest {
  categoryId: number;
  sourceType: MiscCollectionSourceType;
  entryMode?: MiscCollectionEntryMode;
  studentId?: number | null;
  programId?: number | null;
  semester?: number | null;
  cohortId?: number | null;
  facultyId?: number | null;
  specialityId?: number | null;
  itemDescription?: string | null;
  itemQuantity?: number | null;
  itemUnit?: string | null;
  buyerName?: string | null;
  buyerPhone?: string | null;
  memberCount?: number | null;
  totalAmount?: number | null;
  paymentDate: string;
  paymentMode: MiscCollectionPaymentMode;
  transactionReference?: string | null;
  remarks?: string | null;
  members?: MemberLineInput[];
}

export interface MiscCollectionSummaryItem {
  id: number;
  referenceNumber: string;
  categoryId: number;
  categoryCode: string;
  categoryName: string;
  sourceType: MiscCollectionSourceType;
  entryMode: MiscCollectionEntryMode;
  entryStatus: MiscCollectionEntryStatus;
  payerName: string;
  payerIdentifier: string | null;
  programName: string | null;
  semester: number | null;
  specialityName: string | null;
  itemDescription: string | null;
  buyerName: string | null;
  memberCount: number;
  totalAmount: number;
  originalAmount: number;
  paymentDate: string;
  paymentMode: MiscCollectionPaymentMode;
  originalPaymentMode: MiscCollectionPaymentMode;
  transactionReference: string | null;
  remarks: string | null;
  collectedByUserId: number;
  collectedByName: string;
  currentCustodianUserId: number;
  currentCustodianName: string;
  settlementStatus: string;
  settlementBatchId: number | null;
  settlementNumber: string | null;
  editCount: number;
  amountOrModeEdited: boolean;
  confirmedByName: string | null;
  confirmedAt: string | null;
  voidedByName: string | null;
  voidedAt: string | null;
  voidReason: string | null;
  createdAt: string;
}

export interface MiscCollectionDetail {
  collection: MiscCollectionSummaryItem;
  itemQuantity: number | null;
  itemUnit: string | null;
  buyerPhone: string | null;
  studentId: number | null;
  programId: number | null;
  cohortId: number | null;
  facultyId: number | null;
  specialityId: number | null;
  lastEditedByName: string | null;
  lastEditedAt: string | null;
  members: MemberLineDto[];
}

export interface MiscCollectionKpiSummary {
  totalConfirmedCount: number;
  totalConfirmedAmount: number;
  draftCount: number;
  draftAmount: number;
  unsettledCashCount: number;
  unsettledCashAmount: number;
  settledCashCount: number;
  settledCashAmount: number;
  digitalCount: number;
  digitalAmount: number;
  voidedCount: number;
}

export interface RosterMember {
  id: number;
  fullName: string;
  identifier: string | null;
  secondaryInfo: string | null;
}

export interface MiscPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface MiscCollectionFilter {
  categoryId?: number | null;
  sourceType?: MiscCollectionSourceType | '' | null;
  entryStatus?: MiscCollectionEntryStatus | '' | null;
  paymentMode?: MiscCollectionPaymentMode | '' | null;
  settlementStatus?: string | null;
  fromDate?: string | null;
  toDate?: string | null;
  search?: string | null;
  page?: number;
  size?: number;
}
