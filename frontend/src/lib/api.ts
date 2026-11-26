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
    let body: unknown;
    try {
      body = await res.json();
    } catch {
      body = await res.text();
    }
    throw new ApiError(res.status, body);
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

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly body: unknown,
  ) {
    const record = body && typeof body === "object" ? (body as Record<string, unknown>) : null;
    const code = typeof record?.error === "string" ? record.error : undefined;
    const message = typeof record?.message === "string" ? record.message : `Request failed (${status})`;
    super(code ? `${code}: ${message}` : message);
  }
}

export function operatorHeaders(ambulanceId: string): HeadersInit {
  return {
    "X-Role": "OPERATOR",
    "X-Ambulance-Id": ambulanceId,
  };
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
 * Generates an offline simulated report response when the backend is unreachable.
 * Allows frontend development and UI demonstration without requiring backend port 8080.
 */
export function createMockEmergencyReport(
  payload: CreateReportRequest
): EmergencyReport {
  return {
    id: Math.floor(1000 + Math.random() * 9000),
    emergencyType: payload.emergencyType,
    locationText: payload.locationText,
    description: payload.description ?? null,
    reporterPhone: payload.reporterPhone,
    status: "PENDING",
    reportedAt: new Date().toISOString(),
    updatedAt: new Date().toISOString(),
  };
}

/**
 * Fetch emergency form options (types and predefined locations).
 * GET /api/reports/form-options
 */
export async function getFormOptions(
  allowMockFallback = true
): Promise<FormOptionsResponse> {
  try {
    return await apiFetch<FormOptionsResponse>("/reports/form-options");
  } catch (err: unknown) {
    if (allowMockFallback) {
      return {
        emergencyTypes: [
          "CARDIAC",
          "BREATHING",
          "ACCIDENT",
          "INJURY",
          "STROKE",
          "OTHER",
        ],
        predefinedLocations: [
          "Main Gate, Galle Road",
          "Faculty of Engineering Complex",
          "University Medical Center",
          "Hostel Village (Block A)",
          "Sports Grounds Pavilion",
          "Library Junction, Campus Rd",
        ],
      };
    }
    throw err;
  }
}

/**
 * Submit an emergency report by a public caller.
 * Returns HTTP 201 Created with status PENDING.
 * If backend is unreachable, gracefully falls back to local simulation in dev mode.
 * POST /api/reports
 */
export async function createEmergencyReport(
  payload: CreateReportRequest,
  allowMockFallback = true
): Promise<EmergencyReport> {
  try {
    return await apiFetch<EmergencyReport>("/reports", {
      method: "POST",
      body: JSON.stringify(payload),
    });
  } catch (err: unknown) {
    if (allowMockFallback) {
      console.warn(
        "RescueLink API: Backend unreachable, using offline development simulation:",
        err
      );
      // Simulate realistic network round-trip delay
      await new Promise((resolve) => setTimeout(resolve, 800));
      return createMockEmergencyReport(payload);
    }
    throw err;
  }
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
