export type PaymentInstrumentStatus =
  | 'RECEIVED'
  | 'PENDING_PEER_HANDOVER'
  | 'IN_SETTLEMENT'
  | 'IN_TRANSIT'
  | 'ACKNOWLEDGED'
  | 'BANK_DEPOSITED'
  | 'CLEARED'
  | 'BOUNCED'
  | 'CANCELLED_RETURNED';

export interface PaymentInstrumentSummary {
  id: number;
  acknowledgmentNumber: string;
  studentId: number;
  studentName: string;
  rollNumber: string | null;
  admissionNumber: string | null;
  programName: string | null;
  instrumentType: 'CHEQUE' | 'DEMAND_DRAFT';
  instrumentNumber: string;
  bankName: string;
  branchName: string | null;
  instrumentDate: string;
  drawerName: string;
  amount: number;
  collectionType: 'STANDARD' | 'ADVANCE';
  allowExcess: boolean;
  submittedDate: string;
  remarks: string | null;
  feeCategory: string | null;
  collectedByUserId: number | null;
  collectedByName: string | null;
  currentCustodianUserId: number | null;
  currentCustodianName: string | null;
  settlementBatchId: number | null;
  settlementNumber: string | null;
  bankDepositId: number | null;
  bankDepositNumber: string | null;
  depositBankName: string | null;
  depositChallanNumber: string | null;
  bankDepositDate: string | null;
  status: PaymentInstrumentStatus;
  receiptId: number | null;
  receiptNumber: string | null;
  clearedAt: string | null;
  clearedByName: string | null;
  bankValueDate: string | null;
  clearanceRemarks: string | null;
  bouncedAt: string | null;
  bouncedByName: string | null;
  bounceReasonCode: string | null;
  bounceRemarks: string | null;
  bankReturnMemoRef: string | null;
  cancelledAt: string | null;
  cancelledByName: string | null;
  cancellationReason: string | null;
  createdAt: string;
}

export interface InstrumentKpiSummary {
  receivedCount: number;
  receivedAmount: number;
  inTransitCount: number;
  inTransitAmount: number;
  acknowledgedCount: number;
  acknowledgedAmount: number;
  bankDepositedCount: number;
  bankDepositedAmount: number;
  clearedCount: number;
  clearedAmount: number;
  bouncedCount: number;
  bouncedAmount: number;
  cancelledCount: number;
  cancelledAmount: number;
  legacyPendingCount: number;
}

export interface RecordInstrumentDepositRequest {
  instrumentIds: number[];
  bankName: string;
  bankAccountNumber: string;
  depositDate: string;
  depositMode: string;
  challanNumber: string;
  utrReference?: string;
  remarks?: string;
}

export interface ClearInstrumentRequest {
  bankValueDate: string;
  remarks?: string;
}

export interface ClearInstrumentResponse {
  instrument: PaymentInstrumentSummary;
  realizedPayment: import('../finance.model').CollectPaymentResponse;
}

export interface BounceInstrumentRequest {
  bounceReasonCode: string;
  bankReturnMemoRef: string;
  bounceRemarks: string;
}

export interface CancelInstrumentRequest {
  reason: string;
}
