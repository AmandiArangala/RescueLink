// Member 2 - dispatcher API calls for secure dispatch (assignments + fleet).
// Kept separate from lib/api.ts so Member 2 does not edit a shared file.
import { apiFetch } from "@/lib/api";
import type { AmbulanceStatus, AssignmentStatus, EmergencyType, ReportStatus } from "@/types";

/** Every dispatcher call carries the demo role header (api-contract section 1). */
const DISPATCHER_HEADERS = { "X-Role": "DISPATCHER" } as const;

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
  return apiFetch<PendingReport[]>("/reports?status=PENDING", {
    headers: DISPATCHER_HEADERS,
  });
}

/** GET /ambulances (owned by Member 4; dispatcher reads it to pick a unit). */
export function getAmbulances(): Promise<Ambulance[]> {
  return apiFetch<Ambulance[]>("/ambulances", { headers: DISPATCHER_HEADERS });
}

/** GET /assignments[?active=true]. */
export function getAssignments(activeOnly = true): Promise<Assignment[]> {
  return apiFetch<Assignment[]>(`/assignments?active=${activeOnly}`, {
    headers: DISPATCHER_HEADERS,
  });
}

/** POST /assignments - reserve a reachable ambulance for a pending report. */
export function createAssignment(reportId: number, ambulanceId: string): Promise<Assignment> {
  return apiFetch<Assignment>("/assignments", {
    method: "POST",
    headers: DISPATCHER_HEADERS,
    body: JSON.stringify({ reportId, ambulanceId }),
  });
}

/** An ambulance can be dispatched only if idle at the hospital and reachable. */
export function isAssignable(ambulance: Ambulance): boolean {
  return ambulance.status === "AT_HOSPITAL" && ambulance.reachable;
}
