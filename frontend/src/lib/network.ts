import { apiFetch } from "@/lib/api";

// Member 5 - simulator endpoints resolved on the backend with InetAddress.

export type SimulatorEndpoint = {
  ambulanceId: string;
  ipAddress: string;
  hostName: string;
  port: number;
  ipVersion: "IPv4" | "IPv6" | string;
  scope: "LOOPBACK" | "LINK_LOCAL" | "PRIVATE" | "PUBLIC" | string;
  sameMachine: boolean;
  connected: boolean;
  resolvedAt: string;
};

export type NetworkOverview = {
  server: { hostName: string; addresses: string[]; tcpPort: number };
  simulators: SimulatorEndpoint[];
};

/** GET /simulators/endpoints (dispatcher only). */
export function getSimulatorNetwork(): Promise<NetworkOverview> {
  return apiFetch<NetworkOverview>("/simulators/endpoints", { cache: "no-store" });
}
