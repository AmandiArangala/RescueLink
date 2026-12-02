// Member 2 - dispatcher API calls for secure dispatch (assignments + fleet).
// Kept separate from lib/api.ts so Member 2 does not edit a shared file.
import { apiFetch } from "@/lib/api";
import type { AmbulanceStatus, AssignmentStatus, EmergencyType, ReportStatus } from "@/types";

export type Ambulance = {
  id: string;
  vehicleNumber?: string | null;
  displayName: string;
  status: AmbulanceStatus;
  reachable: boolean;
  lastHeartbeatAt?: string | null;
  updatedAt?: string | null;
};

export type AssignmentReportSummary = {
  id: number;
  emergencyType: EmergencyType;
  locationText: string;
  status: ReportStatus;
};

export type AssignmentAmbulanceSummary = {
  id: string;
  displayName: string;
  status: AmbulanceStatus;
};

export type Assignment = {
  id: number;
  reportId: number;
  ambulanceId: string;
  status: AssignmentStatus;
  assignedAt: string;
  responseDeadline: string | null;
  respondedAt: string | null;
  /** Username of the dispatcher who made the assignment (null for older rows). */
  assignedBy?: string | null;
  report?: AssignmentReportSummary | null;
  ambulance?: AssignmentAmbulanceSummary | null;
};

export type PendingReport = {
  id: number;
  emergencyType: EmergencyType;
  locationText: string;
  description?: string | null;
  reporterPhone?: string | null;
  status: ReportStatus;
  reportedAt: string;
};

/** GET /reports?status=PENDING (Member 1's endpoint; dispatcher view). */
export function getPendingReports(): Promise<PendingReport[]> {
  return apiFetch<PendingReport[]>("/reports?status=PENDING");
}

/** GET /ambulances (owned by Member 4; dispatcher reads it to pick a unit). */
export function getAmbulances(): Promise<Ambulance[]> {
  return apiFetch<Ambulance[]>("/ambulances");
}

/** GET /assignments[?active=true]. */
export function getAssignments(activeOnly = true): Promise<Assignment[]> {
  return apiFetch<Assignment[]>(`/assignments?active=${activeOnly}`);
}

/** GET /reports/{id}/assignments - every dispatch attempt for one report, newest first. */
export function getReportAssignments(reportId: number): Promise<Assignment[]> {
  return apiFetch<Assignment[]>(`/reports/${reportId}/assignments`);
}

/** POST /assignments - reserve a reachable ambulance for a pending report. */
export function createAssignment(reportId: number, ambulanceId: string): Promise<Assignment> {
  return apiFetch<Assignment>("/assignments", {
    method: "POST",
    body: JSON.stringify({ reportId, ambulanceId }),
  });
}

/** GET /reports?status=IN_PROGRESS (Member 1's endpoint) - incidents the dispatcher can close. */
export function getInProgressReports(): Promise<PendingReport[]> {
  return apiFetch<PendingReport[]>("/reports?status=IN_PROGRESS");
}

/** POST /reports/{id}/resolve (Member 1's endpoint) - close a completed incident. */
export function resolveReport(id: number): Promise<PendingReport> {
  return apiFetch<PendingReport>(`/reports/${id}/resolve`, { method: "POST" });
}

/** POST /reports/{id}/cancel (Member 1's endpoint) - drop a still-pending report. */
export function cancelReport(id: number): Promise<PendingReport> {
  return apiFetch<PendingReport>(`/reports/${id}/cancel`, { method: "POST" });
}

/** An ambulance can be dispatched only if idle at the hospital and reachable. */
export function isAssignable(ambulance: Ambulance): boolean {
  return ambulance.status === "AT_HOSPITAL" && ambulance.reachable;
}
