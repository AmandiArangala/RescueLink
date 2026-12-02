"use client";

import type { ReactNode } from "react";
import { Laptop, Network, Server } from "lucide-react";
import { useDispatcherData } from "@/components/dispatcher/dispatcher-data";
import { Dot } from "@/components/live-indicator";
import { EmptyState, Notice, Panel, Skeleton, UpdatedLabel } from "@/components/staff/console-ui";
import { formatDateTime } from "@/lib/format";
import { useNow } from "@/lib/hooks";

// Member 5 - where each ambulance simulator connects from (resolved with InetAddress).

const SCOPE_LABEL: Record<string, string> = {
  LOOPBACK: "Loopback",
  LINK_LOCAL: "Link-local",
  PRIVATE: "Private LAN",
  PUBLIC: "Public",
};

export default function NetworkPage() {
  const { network, loaded, errors, updatedAt } = useDispatcherData();
  const now = useNow(1000);
  const server = network?.server;

  return (
    <div className="mx-auto max-w-7xl space-y-6 px-4 py-6 sm:px-6 sm:py-8">
      <div className="flex flex-col gap-1 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Network</h1>
          <p className="text-sm text-muted-foreground">
            The dispatch server and every ambulance simulator connected to it.
          </p>
        </div>
        <UpdatedLabel updatedAt={updatedAt} now={now} />
      </div>

      {errors.network && <Notice tone="error">{errors.network}</Notice>}

      <Panel title="Dispatch server" description="Addresses simulators can use to reach this backend.">
        {!loaded.network ? (
          <Skeleton className="h-16" />
        ) : server ? (
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center">
            <span className="flex size-11 items-center justify-center rounded-xl bg-secondary">
              <Server className="size-5" aria-hidden />
            </span>
            <div className="min-w-0 flex-1">
              <p className="font-semibold">{server.hostName}</p>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Simulators connect to{" "}
                <span className="font-mono font-medium text-foreground">
                  {server.addresses[0] ?? "localhost"}:{server.tcpPort}
                </span>
              </p>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {server.addresses.map((address) => (
                <Pill key={address} mono>
                  {address}
                </Pill>
              ))}
            </div>
          </div>
        ) : null}
      </Panel>

      <Panel title="Simulators" description="Connection and address details for each ambulance." bodyClassName="p-0">
        {!loaded.network ? (
          <div className="space-y-2 p-5">
            {[0, 1, 2].map((i) => (
              <Skeleton key={i} className="h-14" />
            ))}
          </div>
        ) : !network || network.simulators.length === 0 ? (
          <EmptyState icon={Network} title="No simulator has connected yet">
            Start one with <span className="font-mono">java -jar target/rescuelink-simulator.jar ALL</span>.
          </EmptyState>
        ) : (
          <ul className="divide-y">
            {network.simulators.map((endpoint) => (
              <li
                key={endpoint.ambulanceId}
                className="flex flex-col gap-3 px-5 py-4 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="flex items-center gap-3">
                  <span className="flex size-10 items-center justify-center rounded-xl bg-secondary">
                    <Laptop className="size-4.5" aria-hidden />
                  </span>
                  <div className="min-w-0">
                    <p className="text-sm font-semibold">{endpoint.ambulanceId}</p>
                    <p className="truncate font-mono text-xs text-muted-foreground">
                      {endpoint.hostName !== endpoint.ipAddress ? `${endpoint.hostName} · ` : ""}
                      {endpoint.ipAddress}:{endpoint.port}
                    </p>
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-1.5">
                  <Pill>{endpoint.ipVersion}</Pill>
                  <Pill>{SCOPE_LABEL[endpoint.scope] ?? endpoint.scope}</Pill>
                  {endpoint.sameMachine && <Pill>This machine</Pill>}
                  <span
                    className="inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-medium"
                    title={`Resolved ${formatDateTime(endpoint.resolvedAt)}`}
                  >
                    <Dot
                      className={endpoint.connected ? "bg-status-available" : "bg-status-offline"}
                      ping={endpoint.connected}
                    />
                    {endpoint.connected ? "Connected" : "Disconnected"}
                  </span>
                </div>
              </li>
            ))}
          </ul>
        )}
      </Panel>
    </div>
  );
}

function Pill({ children, mono = false }: { children: ReactNode; mono?: boolean }) {
  return (
    <span
      className={
        "rounded-full bg-secondary px-2.5 py-0.5 text-xs font-medium text-muted-foreground" +
        (mono ? " font-mono" : "")
      }
    >
      {children}
    </span>
  );
}
