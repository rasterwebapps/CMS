import { Program } from '../program/program.model';

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
  first: boolean;
  last: boolean;
}

export interface Course {
  id: number;
  name: string;
  code: string;
  specialization: string | null;
  rollNumberCode: string | null;
  isActive: boolean;
  program: Program;
  createdAt: string;
  updatedAt: string;
  certificateFullName?: string | null;
  certificateShortName?: string | null;
  certificateCode?: string | null;
  certificateDurationYears?: number | null;
}

export interface CourseRequest {
  name: string;
  code: string;
  specialization: string | null;
  rollNumberCode: string;
  programId: number;
  isActive?: boolean;
  certificateFullName?: string | null;
  certificateShortName?: string | null;
  certificateCode?: string | null;
  certificateDurationYears?: number | null;
}

export interface CourseStatusUpdateRequest {
  isActive: boolean;
  reason?: string;
}

export interface CourseStatusUpdateResponse {
  id: number;
  isActive: boolean;
  updatedAt: string;
}
