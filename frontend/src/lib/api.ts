import type {
  EmergencyReport,
  CreateReportRequest,
  FormOptionsResponse,
  ReportStatus,
  ReportTracking,
} from "@/types";
import { clearSession, readSession, SESSION_EXPIRED_EVENT } from "@/lib/session";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";

export async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  // Staff requests carry the login token; the backend derives role and
  // ambulance from it (client-sent X-Role headers are ignored).
  const session = readSession();
  const res = await fetch(`${API_URL}${path}`, {
    // Live dispatch data must never be served stale from the browser/Next.js
    // cache - otherwise polled fleet/report status only refreshes on a hard
    // reload. Callers can still override by passing their own `cache`.
    cache: "no-store",
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...(session ? { Authorization: `Bearer ${session.token}` } : {}),
      ...init?.headers,
    },
  });
  if (!res.ok) {
    let body: unknown;
    try {
      body = await res.json();
    } catch {
      body = await res.text();
    }
    if (res.status === 401 && session) {
      // Token expired or revoked: sign out; AccountNav sends the user to /login.
      clearSession();
      if (typeof window !== "undefined") {
        window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
      }
    }
    throw new ApiError(res.status, body);
  }
  return res.json() as Promise<T>;
}

/**
 * A fresh 60-second token for the SSE stream URL (EventSource cannot send
 * headers). The long-lived login token never goes in a URL. Null when signed out.
 */
export async function fetchStreamToken(): Promise<string | null> {
  if (!readSession()) return null;
  const { token } = await apiFetch<{ token: string; expiresAt: string }>("/auth/stream-token", {
    method: "POST",
  });
  return token;
}

export class ApiError extends Error {
  readonly status: number;
  readonly body: unknown;

  constructor(status: number, body: unknown) {
    const record = body && typeof body === "object" ? (body as Record<string, unknown>) : null;
    const code = typeof record?.error === "string" ? record.error : undefined;
    const message = typeof record?.message === "string" ? record.message : `Request failed (${status})`;
    super(code ? `${code}: ${message}` : message);
    this.status = status;
    this.body = body;
  }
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
 * Optionally falls back to local simulation only when allowMockFallback is true.
 * POST /api/reports
 */
export async function createEmergencyReport(
  payload: CreateReportRequest,
  allowMockFallback = false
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
 * Public report tracking for the anonymous reporter (no login).
 * GET /api/reports/track/{token}
 */
export async function trackReport(token: string): Promise<ReportTracking> {
  return apiFetch<ReportTracking>(`/reports/track/${encodeURIComponent(token)}`);
}

/**
 * Public "find my report" from another device: the report reference plus the
 * phone number it was reported with returns its tracking token.
 * POST /api/reports/track/lookup
 */
export async function lookupReport(
  reference: string,
  phone: string,
): Promise<{ reference: string; trackingToken: string }> {
  return apiFetch<{ reference: string; trackingToken: string }>("/reports/track/lookup", {
    method: "POST",
    body: JSON.stringify({ reference: reference.trim(), phone: phone.trim() }),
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
