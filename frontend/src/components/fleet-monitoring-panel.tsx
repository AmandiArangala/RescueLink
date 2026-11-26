"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { AlertTriangle, History, Radio, RefreshCw } from "lucide-react";
import { StatusBadge } from "@/components/status-badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardAction,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import {
  getAmbulanceHistory,
  getFleetAmbulances,
  markAmbulanceOutOfService,
  returnAmbulanceToService,
  type FleetAmbulance,
  type StatusHistoryEntry,
} from "@/lib/fleet";
import { cn } from "@/lib/utils";

const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080/api";
const FALLBACK_POLL_MS = 5000;

function formatTimestamp(iso?: string | null): string {
  if (!iso) return "Never";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "Unknown";
  return date.toLocaleString();
}

export function FleetMonitoringPanel({ className }: { className?: string }) {
  const [ambulances, setAmbulances] = useState<FleetAmbulance[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [sseConnected, setSseConnected] = useState(false);
  const [liveAlert, setLiveAlert] = useState<string | null>(null);

  const [busyId, setBusyId] = useState<string | null>(null);
  const [actionMessage, setActionMessage] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);

  const [selectedHistoryId, setSelectedHistoryId] = useState<string | null>(null);
  const [historyEntries, setHistoryEntries] = useState<StatusHistoryEntry[]>([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);

  const hadSseErrorRef = useRef(false);

  const loadFleet = useCallback(async () => {
    try {
      const data = await getFleetAmbulances();
      setAmbulances(data);
      setLoadError(null);
    } catch (error) {
      setLoadError(
        error instanceof Error
          ? error.message
          : "Unable to load ambulance fleet status.",
      );
    } finally {
      setLoading(false);
    }
  }, []);

  const loadHistory = useCallback(async (ambulanceId: string) => {
    setHistoryLoading(true);
    setHistoryError(null);
    try {
      const entries = await getAmbulanceHistory(ambulanceId, 50);
      setHistoryEntries(entries);
    } catch (error) {
      setHistoryError(
        error instanceof Error
          ? error.message
          : "Unable to load status history.",
      );
    } finally {
      setHistoryLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    getFleetAmbulances()
      .then((data) => {
        if (!active) return;
        setAmbulances(data);
        setLoadError(null);
      })
      .catch((error: unknown) => {
        if (!active) return;
        setLoadError(
          error instanceof Error
            ? error.message
            : "Unable to load ambulance fleet status.",
        );
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  // Live SSE subscription (Member 5); falls back to 5s REST polling when disconnected.
  useEffect(() => {
    const source = new EventSource(`${API_URL}/events?role=DISPATCHER`);

    const handleAmbulanceUpdated = () => {
      void loadFleet();
      if (selectedHistoryId) {
        void loadHistory(selectedHistoryId);
      }
    };

    const handleAlert = (event: MessageEvent) => {
      try {
        const parsed = JSON.parse(event.data) as { message?: string; code?: string };
        setLiveAlert(parsed.message ?? parsed.code ?? "Fleet alert received.");
      } catch {
        setLiveAlert("Fleet alert received.");
      }
      void loadFleet();
    };

    source.onopen = () => {
      setSseConnected(true);
      if (hadSseErrorRef.current) {
        hadSseErrorRef.current = false;
        void loadFleet();
        if (selectedHistoryId) {
          void loadHistory(selectedHistoryId);
        }
      }
    };

    source.onerror = () => {
      setSseConnected(false);
      hadSseErrorRef.current = true;
    };

    source.addEventListener("ambulance.updated", handleAmbulanceUpdated);
    source.addEventListener("alert", handleAlert);
    source.onmessage = handleAmbulanceUpdated;

    return () => {
      source.removeEventListener("ambulance.updated", handleAmbulanceUpdated);
      source.removeEventListener("alert", handleAlert);
      source.close();
    };
  }, [loadFleet, loadHistory, selectedHistoryId]);

  useEffect(() => {
    if (sseConnected) return;
    const interval = setInterval(() => {
      void loadFleet();
    }, FALLBACK_POLL_MS);
    return () => clearInterval(interval);
  }, [sseConnected, loadFleet]);

  async function handleStatusAction(
    ambulance: FleetAmbulance,
    action: "out-of-service" | "return-to-service",
  ) {
    setBusyId(ambulance.id);
    setActionMessage(null);
    setActionError(null);
    try {
      const updated =
        action === "out-of-service"
          ? await markAmbulanceOutOfService(ambulance.id)
          : await returnAmbulanceToService(ambulance.id);

      setActionMessage(
        `${updated.id} is now ${updated.status.replaceAll("_", " ").toLowerCase()}.`,
      );
      await loadFleet();
      if (selectedHistoryId === updated.id) {
        await loadHistory(updated.id);
      }
    } catch (error) {
      setActionError(
        error instanceof Error ? error.message : "Failed to update ambulance status.",
      );
    } finally {
      setBusyId(null);
    }
  }

  function handleSelectHistory(ambulanceId: string) {
    if (selectedHistoryId === ambulanceId) {
      setSelectedHistoryId(null);
      setHistoryEntries([]);
      setHistoryError(null);
      return;
    }
    setSelectedHistoryId(ambulanceId);
    void loadHistory(ambulanceId);
  }

  const unreachableAmbulances = ambulances.filter((a) => !a.reachable);

  return (
    <Card className={cn(className)}>
      <CardHeader>
        <CardTitle>Fleet monitoring</CardTitle>
        <CardDescription>
          UDP heartbeat health, availability controls, and status history.
        </CardDescription>
        <CardAction className="flex items-center gap-2">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-muted px-2.5 py-1 text-xs font-medium text-muted-foreground ring-1 ring-inset ring-border">
            <Radio
              className={cn(
                "size-3.5",
                sseConnected ? "text-status-available" : "text-status-pending",
              )}
            />
            {sseConnected ? "Live SSE" : "5s fallback"}
          </span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => void loadFleet()}
            disabled={loading}
          >
            <RefreshCw className={cn("size-3.5", loading && "animate-spin")} />
            Refresh
          </Button>
        </CardAction>
      </CardHeader>

      <CardContent className="space-y-4">
        {(unreachableAmbulances.length > 0 || liveAlert) && (
          <div className="flex items-start gap-2.5 rounded-lg bg-emergency-soft px-3.5 py-2.5 text-sm text-emergency-soft-foreground ring-1 ring-inset ring-emergency/15">
            <AlertTriangle className="mt-0.5 size-4 shrink-0" />
            <div className="space-y-0.5">
              {unreachableAmbulances.length > 0 && (
                <p className="font-medium">
                  Unreachable units:{" "}
                  {unreachableAmbulances.map((a) => a.id).join(", ")} (no UDP
                  heartbeat for &gt;15s)
                </p>
              )}
              {liveAlert && <p className="text-xs">{liveAlert}</p>}
            </div>
          </div>
        )}

        {actionMessage && (
          <p className="rounded-lg border bg-muted/50 px-3 py-2 text-sm text-foreground">
            {actionMessage}
          </p>
        )}
        {actionError && (
          <p className="rounded-lg bg-emergency-soft px-3 py-2 text-sm text-emergency-soft-foreground">
            {actionError}
          </p>
        )}

        {loading && (
          <p className="py-6 text-center text-sm text-muted-foreground">
            Loading fleet status…
          </p>
        )}

        {!loading && loadError && (
          <div className="rounded-lg border border-dashed bg-muted/30 px-4 py-6 text-center">
            <p className="text-sm text-emergency-soft-foreground">{loadError}</p>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="mt-3"
              onClick={() => void loadFleet()}
            >
              Try again
            </Button>
          </div>
        )}

        {!loading && !loadError && ambulances.length === 0 && (
          <p className="py-6 text-center text-sm text-muted-foreground">
            No ambulances registered in the fleet.
          </p>
        )}

        {!loading && !loadError && ambulances.length > 0 && (
          <div className="space-y-2.5">
            {ambulances.map((ambulance) => {
              const canOutOfService =
                ambulance.status === "AT_HOSPITAL" && busyId !== ambulance.id;
              const canReturnToService =
                ambulance.status === "OUT_OF_SERVICE" && busyId !== ambulance.id;
              const isSelected = selectedHistoryId === ambulance.id;

              return (
                <div
                  key={ambulance.id}
                  className={cn(
                    "flex flex-col gap-3 rounded-lg border p-3.5 sm:flex-row sm:items-center sm:justify-between",
                    !ambulance.reachable && "border-emergency/30 bg-emergency-soft/30",
                    isSelected && "ring-1 ring-foreground/20",
                  )}
                >
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-sm font-semibold">{ambulance.id}</span>
                      <span className="text-sm text-muted-foreground">
                        {ambulance.displayName}
                        {ambulance.vehicleNumber ? ` · ${ambulance.vehicleNumber}` : ""}
                      </span>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      <StatusBadge
                        status={ambulance.reachable ? "REACHABLE" : "UNREACHABLE"}
                      />
                      <StatusBadge status={ambulance.status} />
                      <span className="text-xs text-muted-foreground">
                        Last heartbeat: {formatTimestamp(ambulance.lastHeartbeatAt)}
                      </span>
                    </div>
                    {!ambulance.reachable && (
                      <p className="text-xs font-medium text-emergency-soft-foreground">
                        Connection lost — not eligible for dispatch until heartbeat resumes.
                      </p>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={!canOutOfService}
                      onClick={() => void handleStatusAction(ambulance, "out-of-service")}
                    >
                      Out of service
                    </Button>
                    <Button
                      type="button"
                      variant="secondary"
                      size="sm"
                      disabled={!canReturnToService}
                      onClick={() => void handleStatusAction(ambulance, "return-to-service")}
                    >
                      Return to service
                    </Button>
                    <Button
                      type="button"
                      variant={isSelected ? "default" : "ghost"}
                      size="sm"
                      onClick={() => handleSelectHistory(ambulance.id)}
                    >
                      <History className="size-3.5" />
                      History
                    </Button>
                  </div>
                </div>
              );
            })}
          </div>
        )}

        {selectedHistoryId && (
          <div className="rounded-lg border bg-muted/30 p-4">
            <div className="mb-3 flex items-center justify-between gap-2">
              <div>
                <h3 className="text-sm font-medium">
                  Status history · {selectedHistoryId}
                </h3>
                <p className="text-xs text-muted-foreground">
                  Most recent 50 transitions
                </p>
              </div>
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => setSelectedHistoryId(null)}
              >
                Close
              </Button>
            </div>

            {historyLoading && (
              <p className="py-4 text-center text-xs text-muted-foreground">
                Loading history…
              </p>
            )}

            {!historyLoading && historyError && (
              <p className="py-3 text-xs text-emergency-soft-foreground">
                {historyError}
              </p>
            )}

            {!historyLoading && !historyError && historyEntries.length === 0 && (
              <p className="py-4 text-center text-xs text-muted-foreground">
                No status transitions recorded for {selectedHistoryId} yet.
              </p>
            )}

            {!historyLoading && !historyError && historyEntries.length > 0 && (
              <div className="space-y-2">
                {historyEntries.map((entry) => (
                  <div
                    key={entry.id}
                    className="flex flex-col gap-1.5 rounded-md border bg-card px-3 py-2 text-xs sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div className="flex flex-wrap items-center gap-2">
                      <StatusBadge status={entry.oldStatus} />
                      <span className="text-muted-foreground">→</span>
                      <StatusBadge status={entry.newStatus} />
                      {entry.assignmentId !== null && (
                        <span className="text-muted-foreground">
                          (Assignment #{entry.assignmentId})
                        </span>
                      )}
                    </div>
                    <span className="text-muted-foreground">
                      {formatTimestamp(entry.changedAt)}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </CardContent>
    </Card>
  );
}

