import { apiFetch } from "@/lib/api";
import type { AmbulanceStatus } from "@/types";

const DISPATCHER_HEADERS = { "X-Role": "DISPATCHER" } as const;

export type FleetAmbulance = {
  id: string;
  vehicleNumber?: string | null;
  displayName: string;
  status: AmbulanceStatus;
  reachable: boolean;
  lastHeartbeatAt?: string | null;
  updatedAt?: string | null;
};

export type StatusHistoryEntry = {
  id: number;
  ambulanceId: string;
  assignmentId: number | null;
  oldStatus: AmbulanceStatus;
  newStatus: AmbulanceStatus;
  changedAt: string;
};

export function getFleetAmbulances(): Promise<FleetAmbulance[]> {
  return apiFetch<FleetAmbulance[]>("/ambulances", {
    headers: DISPATCHER_HEADERS,
  });
}

export function getAmbulanceHistory(
  ambulanceId: string,
  limit = 50,
): Promise<StatusHistoryEntry[]> {
  return apiFetch<StatusHistoryEntry[]>(
    `/ambulances/${encodeURIComponent(ambulanceId)}/history?limit=${limit}`,
    { headers: DISPATCHER_HEADERS },
  );
}

export function markAmbulanceOutOfService(
  ambulanceId: string,
): Promise<FleetAmbulance> {
  return apiFetch<FleetAmbulance>(
    `/ambulances/${encodeURIComponent(ambulanceId)}/out-of-service`,
    {
      method: "POST",
      headers: DISPATCHER_HEADERS,
    },
  );
}

export function returnAmbulanceToService(
  ambulanceId: string,
): Promise<FleetAmbulance> {
  return apiFetch<FleetAmbulance>(
    `/ambulances/${encodeURIComponent(ambulanceId)}/return-to-service`,
    {
      method: "POST",
      headers: DISPATCHER_HEADERS,
    },
  );
}

