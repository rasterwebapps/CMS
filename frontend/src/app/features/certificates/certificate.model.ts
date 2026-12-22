export type CertificateType = 'TRANSFER_CERTIFICATE' | 'COURSE_COMPLETION_CERTIFICATE';
export type CertificateStatus = 'ISSUED' | 'SUPERSEDED' | 'CANCELLED';
export type CertificateApprovalRequestType = 'CLEARANCE_OVERRIDE' | 'EDITED_REISSUE';
export type CertificateApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}

export interface CertificateSummaryStats {
  activeTransferCertificates: number;
  activeCourseCompletionCertificates: number;
  pendingApprovalRequests: number;
  supersededOrCancelledCount: number;
}

export type CertificateClearanceItemStatus = 'CLEARED' | 'PENDING' | 'NOT_APPLICABLE' | 'REMINDER';

export interface CertificateClearanceItem {
  categoryKey: string;
  categoryLabel: string;
  department: string;
  status: CertificateClearanceItemStatus;
  blocking: boolean;
  summary: string;
  details: string[];
}

export interface CertificateClearanceSummary {
  cleared: boolean;
  semesterFeeUnpaid: number;
  unpaidPenalty: number;
  feeDemandOutstanding: number;
  pendingInstrumentAmount: number;
  pendingInstrumentCount: number;
  activeLibraryIssueCount: number;
  pendingLibraryFine: number;
  activeHostelAllocation: boolean;
  unreturnedOriginalDocumentCount: number;
  blockers: string[];
  items?: CertificateClearanceItem[];
}

export interface CertificateEligibilityResponse {
  studentId: number;
  studentName: string;
  admissionNumber: string | null;
  universityRegistrationNumber: string | null;
  studentStatus: string;
  graduationVerification: 'SYSTEM_VERIFIED' | 'LEGACY_MANUAL';
  courseName: string | null;
  courseCode: string | null;
  cohortName: string | null;
  certificateType: CertificateType;
  eligibleToIssueDirectly: boolean;
  profileComplete: boolean;
  profileIssues: string[];
  clearance: CertificateClearanceSummary;
  defaultCourseStartDate: string | null;
  courseStartDateSource: string | null;
  defaultDateOfLeaving: string | null;
  dateOfLeavingSource: string | null;
  defaultIssueDate: string;
  previewCertificateNumber: string | null;
  activeCertificateId: number | null;
  activeCertificateNumber: string | null;
  hasPendingApprovalRequest: boolean;
  pendingApprovalRequestId: number | null;
  siblingSyncWarning: string | null;
}

export interface CertificateResponse {
  id: number;
  studentId: number;
  studentName: string;
  admissionNumber: string | null;
  universityRegistrationNumber: string | null;
  courseName: string | null;
  cohortName: string | null;
  certificateType: CertificateType;
  certificateNumber: string;
  version: number;
  status: CertificateStatus;
  previousCertificateId: number | null;
  courseStartDate: string;
  courseStartDateSource: string | null;
  dateOfLeaving: string;
  issueDate: string;
  conductAndCharacter: string;
  reasonForLeaving: string | null;
  promotionQualification: string | null;
  dateOverridden: boolean;
  dateOverrideReason: string | null;
  dateOverriddenBy: string | null;
  clearancePassed: boolean;
  clearanceOverrideReason: string | null;
  clearanceRequestedBy: string | null;
  clearanceApprovedBy: string | null;
  reissueReason: string | null;
  reissueRequestedBy: string | null;
  reissueApprovedBy: string | null;
  firstPrintedBy: string | null;
  firstPrintedAt: string | null;
  reprintCount: number;
  lastReprintedBy: string | null;
  lastReprintedAt: string | null;
  issuedBy: string;
  issuedAt: string;
  supersededBy: string | null;
  supersededAt: string | null;
  cancelledBy: string | null;
  cancelledAt: string | null;
  cancellationReason: string | null;
}

export interface CertificateIssueRequest {
  studentId: number;
  certificateType: CertificateType;
  courseStartDate: string;
  dateOfLeaving: string;
  issueDate: string;
  conductAndCharacter: string;
  reasonForLeaving?: string | null;
  promotionQualification?: string | null;
  dateOverrideReason?: string | null;
  clearanceOverrideReason?: string | null;
}

export interface CertificateReissueRequest {
  courseStartDate: string;
  dateOfLeaving: string;
  issueDate: string;
  conductAndCharacter: string;
  reasonForLeaving?: string | null;
  promotionQualification?: string | null;
  dateOverrideReason?: string | null;
  reissueReason: string;
}

export interface FieldDiff {
  fieldLabel: string;
  previousValue: string;
  proposedValue: string;
}

export interface CertificateApprovalRequestResponse {
  id: number;
  requestType: CertificateApprovalRequestType;
  status: CertificateApprovalStatus;
  studentId: number;
  studentName: string;
  admissionNumber: string | null;
  universityRegistrationNumber: string | null;
  courseName: string | null;
  cohortName: string | null;
  certificateType: CertificateType;
  targetCertificateId: number | null;
  targetCertificateNumber: string | null;
  proposedPayloadJson: string;
  clearanceSnapshotJson: string | null;
  liveClearance: CertificateClearanceSummary | null;
  duesIncreasedSinceRequest: boolean;
  fieldDiffs: FieldDiff[];
  requestReason: string;
  requestedBy: string;
  requestedAt: string;
  reviewedBy: string | null;
  reviewedAt: string | null;
  reviewRemarks: string | null;
  resultingCertificateId: number | null;
  resultingCertificateNumber: string | null;
}

export interface CertificateBulkPreviewRow {
  studentId: number;
  studentName: string;
  admissionNumber: string | null;
  universityRegistrationNumber: string | null;
  graduationVerification: 'SYSTEM_VERIFIED' | 'LEGACY_MANUAL';
  selectable: boolean;
  alreadyIssued: boolean;
  activeCertificateNumber: string | null;
  profileComplete: boolean;
  clearancePassed: boolean;
  blockReasons: string[];
  defaultCourseStartDate: string | null;
  courseStartDateSource: string | null;
  defaultDateOfLeaving: string | null;
  previewCertificateNumber: string | null;
}

export interface CertificateBulkIssueRequest {
  certificateType: CertificateType;
  studentIds: number[];
  dateOfLeaving: string;
  issueDate: string;
  conductAndCharacter: string;
  reasonForLeaving?: string | null;
  promotionQualification?: string | null;
}

export interface CertificateBulkIssueResponse {
  totalRequested: number;
  issuedCount: number;
  skippedOrFailedCount: number;
  issuedCertificateIds: number[];
  results: {
    studentId: number;
    studentName: string;
    issued: boolean;
    certificateId: number | null;
    certificateNumber: string | null;
    error: string | null;
  }[];
}

export interface GraduatedStudentOption {
  id: number;
  firstName: string;
  lastName: string;
  fullName?: string;
  admissionNumber: string | null;
  rollNumber?: string | null;
  universityRegistrationNumber: string | null;
  programName?: string | null;
  courseName?: string | null;
  cohortName?: string | null;
  academicYearName?: string | null;
  status: string;
  leavingDate?: string | null;
}

export interface CohortOption {
  id: number;
  displayName: string;
  cohortCode?: string;
  status?: string;
}

export const CONDUCT_OPTIONS = ['EXCELLENT', 'VERY GOOD', 'GOOD', 'SATISFACTORY'] as const;
export const REASON_OPTIONS = ['COURSE COMPLETED', 'DISCONTINUED', 'OTHER'] as const;
export const PROMOTION_OPTIONS = [
  'REFER THE MARK STATEMENT',
  'YES — QUALIFIED FOR HIGHER STUDIES',
  'NOT QUALIFIED',
  'OTHER',
] as const;
