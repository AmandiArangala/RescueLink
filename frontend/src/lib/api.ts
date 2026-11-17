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
