import type {
  EmergencyReport,
  CreateReportRequest,
  FormOptionsResponse,
  ReportStatus,
} from "@/types";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

export async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${API_URL}${path}`, {
    ...init,
    headers: { "Content-Type": "application/json", ...init?.headers },
  });
  if (!res.ok) {
    const errorBody = await res.text();
    let errorMessage = `API ${res.status}`;
    try {
      const parsed = JSON.parse(errorBody);
      if (parsed.message) errorMessage = parsed.message;
      else if (parsed.error) errorMessage = parsed.error;
    } catch {
      if (errorBody) errorMessage = errorBody;
    }
    throw new Error(errorMessage);
  }
  return res.json() as Promise<T>;
}

export type HealthResponse = {
  status: string;
  application: string;
  database: string;
};

/** Setup check: calls GET /api/health. */
export async function checkBackend(): Promise<HealthResponse> {
  const response = await fetch(`${API_URL}/health`, { cache: "no-store" });
  if (!response.ok) {
    throw new Error("Backend connection failed");
  }
  return response.json();
}

/* ==========================================================================
   Member 1: Emergency Reporting APIs (Section 2 in docs/api-contract.md)
   ========================================================================== */

/**
 * Fetch emergency form options (types and predefined locations).
 * GET /api/reports/form-options
 */
export async function getFormOptions(): Promise<FormOptionsResponse> {
  return apiFetch<FormOptionsResponse>("/reports/form-options");
}

/**
 * Submit an emergency report by a public caller.
 * Returns HTTP 201 Created with status PENDING.
 * POST /api/reports
 */
export async function createEmergencyReport(
  payload: CreateReportRequest
): Promise<EmergencyReport> {
  return apiFetch<EmergencyReport>("/reports", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

/**
 * List emergency reports, optionally filtered by status (e.g. status=PENDING).
 * GET /api/reports[?status=PENDING]
 */
export async function getEmergencyReports(
  status?: ReportStatus
): Promise<EmergencyReport[]> {
  const query = status ? `?status=${encodeURIComponent(status)}` : "";
  return apiFetch<EmergencyReport[]>(`/reports${query}`);
}

/**
 * View details of a single report by ID.
 * GET /api/reports/{id}
 */
export async function getEmergencyReportById(
  id: number
): Promise<EmergencyReport> {
  return apiFetch<EmergencyReport>(`/reports/${id}`);
}

/**
 * Dispatcher resolves an IN_PROGRESS report after assignment is COMPLETED.
 * POST /api/reports/{id}/resolve
 */
export async function resolveEmergencyReport(
  id: number
): Promise<EmergencyReport> {
  return apiFetch<EmergencyReport>(`/reports/${id}/resolve`, {
    method: "POST",
  });
}

/**
 * Cancel a PENDING emergency report.
 * POST /api/reports/{id}/cancel
 */
export async function cancelEmergencyReport(
  id: number
): Promise<EmergencyReport> {
  return apiFetch<EmergencyReport>(`/reports/${id}/cancel`, {
    method: "POST",
  });
}
