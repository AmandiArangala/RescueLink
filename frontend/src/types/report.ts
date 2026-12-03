import type { EmergencyType, ReportStatus } from "./index";

/**
 * Emergency report record returned by the backend API.
 * Matches docs/api-contract.md (Section 2 & 10).
 */
export interface EmergencyReport {
  id: number;
  emergencyType: EmergencyType;
  locationText: string;
  description?: string | null;
  reporterPhone: string;
  status: ReportStatus;
  reportedAt: string;
  updatedAt?: string | null;
  /** Public key the anonymous reporter uses to track this report. */
  trackingToken?: string | null;
}

/**
 * Public-safe tracking view returned by GET /api/reports/track/{token}.
 */
/**
 * What the reporter sees. Follows the status, plus MISSION_COMPLETE: the crew
 * has finished but a dispatcher has not closed the report yet.
 */
export type TrackingStage =
  | "RECEIVED"
  | "AMBULANCE_ASSIGNED"
  | "CREW_RESPONDING"
  | "MISSION_COMPLETE"
  | "RESOLVED"
  | "CANCELLED";

export interface ReportTracking {
  reference: string;
  status: ReportStatus;
  /** Sent by newer backends; derive it from `status` when missing. */
  stage?: TrackingStage;
  emergencyType: EmergencyType;
  locationText: string;
  reportedAt: string;
  updatedAt?: string | null;
}

/**
 * Payload sent by public reporter in POST /api/reports.
 */
export interface CreateReportRequest {
  emergencyType: EmergencyType;
  locationText: string;
  description?: string;
  reporterPhone: string;
}

/**
 * Predefined options returned by GET /api/reports/form-options.
 */
export interface FormOptionsResponse {
  emergencyTypes: EmergencyType[];
  predefinedLocations: string[];
}

/**
 * State representing user inputs in the report form.
 */
export interface ReportFormData {
  emergencyType: EmergencyType | "";
  locationText: string;
  description: string;
  reporterPhone: string;
}

/**
 * Validation errors associated with the report form fields.
 */
export interface ReportFormErrors {
  emergencyType?: string;
  locationText?: string;
  reporterPhone?: string;
  description?: string;
}

