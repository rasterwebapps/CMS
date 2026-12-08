export interface CollectorReceiptItem {
  id: number;
  receiptNumber: string;
  payerType: 'STUDENT' | 'ENQUIRY';
  payerName: string;
  payerIdentifier: string | null;
  admissionNumber: string | null;
  amountPaid: number;
  paymentDate: string;
  paymentMode: string;
  transactionReference: string | null;
  instrumentBankName: string | null;
  instrumentBranch: string | null;
  instrumentDate: string | null;
  drawerName: string | null;
  collectedBy: string | null;
  currentCustodianName: string | null;
  settlementStatus: string;
  instrumentStatus: string;
  collectionSource?: 'FEE' | 'MISC';
  categoryName?: string | null;
  editedBeforeConfirm?: boolean;
}

export interface ActiveOverrideInfo {
  id: number;
  collectorName: string;
  approvedByName: string;
  unsettledAmountAtGrant: number;
  reasonCode: string;
  reasonRemarks: string;
  validFrom: string;
  validUntil: string;
  status: string;
  revokedByName: string | null;
  revokedAt: string | null;
  revokeReason: string | null;
}

export interface CollectorStatusResponse {
  userId: number;
  userName: string;
  eligibleToCollect: boolean;
  blockReason: string | null;
  unsettledReceiptCount: number;
  unsettledCashAmount: number;
  unsettledChequeAmount: number;
  unsettledDdAmount: number;
  totalUnsettledAmount: number;
  priorDayUnsettledCount: number;
  oldestUnsettledDate: string | null;
  hasPendingOutgoingHandover: boolean;
  incomingHandoverCount: number;
  activeOverride: ActiveOverrideInfo | null;
  unsettledReceipts: CollectorReceiptItem[];
  unconfirmedMiscCount?: number;
  unconfirmedMiscAmount?: number;
}

export interface EligibleReceiver {
  userId: number;
  fullName: string;
  username: string;
  roleName: string;
}

export interface CollectorUnsettledSummary {
  userId: number;
  fullName: string;
  unsettledCount: number;
  priorDayCount: number;
  totalUnsettledAmount: number;
  oldestUnsettledDate: string | null;
  blocked: boolean;
  activeOverride: ActiveOverrideInfo | null;
  unconfirmedDraftCount?: number;
}

export interface DenominationLine {
  stage: string;
  denominationValue: number;
  noteCount: number;
  lineTotal: number;
}

export interface SettlementInstrument {
  id: number;
  settlementBatchId: number;
  settlementNumber: string | null;
  receiptId: number;
  receiptNumber: string;
  studentId: number | null;
  studentName: string | null;
  rollNumber: string | null;
  instrumentType: 'CHEQUE' | 'DEMAND_DRAFT';
  instrumentNumber: string;
  bankName: string | null;
  branchName: string | null;
  instrumentDate: string | null;
  drawerName: string | null;
  amount: number;
  clearanceStatus: string;
  clearedAt: string | null;
  clearedByName: string | null;
  bankValueDate: string | null;
  bouncedAt: string | null;
  bouncedByName: string | null;
  bounceReasonCode: string | null;
  bounceRemarks: string | null;
  bankReturnMemoRef: string | null;
  bankDepositId: number | null;
  bankDepositNumber: string | null;
  depositBankName: string | null;
  depositChallanNumber: string | null;
  bankDepositDate: string | null;
}

export interface BankDepositSummary {
  id: number;
  depositNumber: string;
  depositType: 'CASH' | 'INSTRUMENT' | 'MIXED';
  bankName: string;
  bankAccountNumber: string;
  depositDate: string;
  depositMode: string;
  challanNumber: string;
  utrReference: string | null;
  totalCashAmount: number;
  totalChequeAmount: number;
  totalDdAmount: number;
  totalAmount: number;
  bouncedAmount: number;
  counterfoilUrl: string | null;
  remarks: string | null;
  depositedByName: string;
  createdAt: string;
  batchCount: number;
  receiptCount: number;
  settlementNumbers: string[];
  feeCashAmount?: number;
  miscCashAmount?: number;
}

export interface SettlementBatchSummary {
  id: number;
  settlementNumber: string;
  collectorUserId: number;
  collectorName: string;
  collectionLocation: string;
  fromDate: string | null;
  toDate: string | null;
  receiptCount: number;
  totalCashAmount: number;
  totalChequeAmount: number;
  totalDdAmount: number;
  totalBatchAmount: number;
  status: 'PENDING_HANDOVER' | 'IN_TRANSIT' | 'SETTLED' | 'REJECTED' | 'BANK_DEPOSITED';
  handoverMode: 'DIRECT_ACCOUNTS' | 'COURIER_RUNNER';
  pouchSealNumber: string | null;
  handoverOtp: string | null;
  courierName: string | null;
  courierRole: string | null;
  courierPhone: string | null;
  courierPickedUpAt: string | null;
  verifiedByName: string | null;
  verifiedAt: string | null;
  adminDirectSettlement: boolean;
  verificationRemarks: string | null;
  rejectionReason: string | null;
  bankDepositId: number | null;
  bankDepositNumber: string | null;
  bankName: string | null;
  bankChallanNumber: string | null;
  bankUtrReference: string | null;
  bankDepositDate: string | null;
  createdAt: string;
  feeCashAmount?: number;
  miscCashAmount?: number;
}

export interface SettlementBatchDetail {
  batch: SettlementBatchSummary;
  receipts: CollectorReceiptItem[];
  denominations: DenominationLine[];
  instruments: SettlementInstrument[];
  bankDeposit: BankDepositSummary | null;
}

export interface DrawerHandover {
  id: number;
  handoverNumber: string;
  fromUserId: number;
  fromUserName: string;
  toUserId: number;
  toUserName: string;
  receiptCount: number;
  totalCashAmount: number;
  totalChequeAmount: number;
  totalDdAmount: number;
  totalAmount: number;
  denominationJson: string | null;
  handoverReason: string | null;
  status: 'PENDING_ACCEPTANCE' | 'ACCEPTED' | 'REJECTED' | 'CANCELLED';
  respondedAt: string | null;
  responseRemarks: string | null;
  createdAt: string;
  receipts: CollectorReceiptItem[];
}

export interface OverrideConfig {
  maxExposureAmount: number;
  configKey: string;
}
