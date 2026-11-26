"use client";

import { useCallback, useEffect, useState, type ReactNode } from "react";
import { Laptop, Network, RefreshCw } from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardAction,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { getSimulatorNetwork, type NetworkOverview } from "@/lib/network";
import { cn } from "@/lib/utils";

// Member 5 - where each ambulance simulator is connecting from (InetAddress).

const REFRESH_MS = 10_000;

const SCOPE_LABEL: Record<string, string> = {
  LOOPBACK: "Loopback",
  LINK_LOCAL: "Link-local",
  PRIVATE: "Private LAN",
  PUBLIC: "Public",
};

export function SimulatorNetworkPanel({ className }: { className?: string }) {
  const [overview, setOverview] = useState<NetworkOverview | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setOverview(await getSimulatorNetwork());
      setError(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not load simulator network.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    // First load after the effect commits; then refresh every 10 s.
    let cancelled = false;
    queueMicrotask(() => {
      if (!cancelled) void load();
    });
    const interval = setInterval(() => void load(), REFRESH_MS);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, [load]);

  const server = overview?.server;
  const connectTo = server?.addresses[0] ?? "localhost";

  return (
    <Card className={cn(className)}>
      <CardHeader>
        <CardTitle>Simulator network</CardTitle>
        <CardDescription>Simulator addresses resolved with InetAddress.</CardDescription>
        <CardAction>
          <Button type="button" variant="outline" size="sm" onClick={() => void load()} disabled={loading}>
            <RefreshCw className={cn("size-3.5", loading && "animate-spin")} />
            Refresh
          </Button>
        </CardAction>
      </CardHeader>
      <CardContent className="space-y-4">
        {error && (
          <p className="rounded-lg border border-dashed px-4 py-3 text-sm text-muted-foreground">{error}</p>
        )}

        {server && (
          <div className="flex items-start gap-3 rounded-lg bg-secondary/60 px-4 py-3 text-sm">
            <Network className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
            <p>
              Simulators connect to{" "}
              <span className="font-mono font-semibold">
                {connectTo}:{server.tcpPort}
              </span>{" "}
              <span className="text-muted-foreground">
                (server {server.hostName}
                {server.addresses.length > 1 ? `; also ${server.addresses.slice(1).join(", ")}` : ""})
              </span>
            </p>
          </div>
        )}

        {overview && overview.simulators.length === 0 && (
          <p className="py-4 text-center text-sm text-muted-foreground">
            No simulator has connected since the backend started.
          </p>
        )}

        <ul className="space-y-2">
          {overview?.simulators.map((endpoint) => (
            <li
              key={endpoint.ambulanceId}
              className="flex flex-col gap-2 rounded-lg border px-3 py-2.5 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="flex items-center gap-3">
                <span className="flex size-9 items-center justify-center rounded-md bg-secondary text-primary">
                  <Laptop className="size-4" aria-hidden />
                </span>
                <div className="min-w-0">
                  <p className="text-sm font-medium">{endpoint.ambulanceId}</p>
                  <p className="truncate font-mono text-xs text-muted-foreground">
                    {endpoint.hostName !== endpoint.ipAddress ? `${endpoint.hostName} · ` : ""}
                    {endpoint.ipAddress}:{endpoint.port}
                  </p>
                </div>
              </div>
              <div className="flex flex-wrap items-center gap-1.5 text-xs">
                <Pill>{endpoint.ipVersion}</Pill>
                <Pill>{SCOPE_LABEL[endpoint.scope] ?? endpoint.scope}</Pill>
                {endpoint.sameMachine && <Pill>This machine</Pill>}
                <span
                  className={cn(
                    "inline-flex items-center gap-1.5 rounded-full px-2 py-0.5 font-medium ring-1 ring-inset ring-border",
                    endpoint.connected ? "text-foreground" : "text-muted-foreground",
                  )}
                >
                  <span
                    className={cn(
                      "size-1.5 rounded-full",
                      endpoint.connected ? "bg-status-available" : "bg-status-offline",
                    )}
                    aria-hidden
                  />
                  {endpoint.connected ? "Connected" : "Disconnected"}
                </span>
              </div>
            </li>
          ))}
        </ul>
      </CardContent>
    </Card>
  );
}

function Pill({ children }: { children: ReactNode }) {
  return (
    <span className="rounded-full bg-muted px-2 py-0.5 font-medium text-muted-foreground">{children}</span>
  );
}
