"use client";

import { Suspense, useCallback, useEffect, useMemo, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import {
  Ambulance,
  Check,
  Clock3,
  MapPin,
  Phone,
  Radio,
  RefreshCw,
  X,
} from "lucide-react";
import { PageHeader } from "@/components/page-header";
import { StatusBadge } from "@/components/status-badge";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { ApiError, apiFetch, operatorHeaders } from "@/lib/api";
import { subscribe } from "@/lib/events";
import type {
  ActionResponse,
  AmbulanceStatus,
  OperatorCurrentResponse,
} from "@/types";

const AMBULANCES = ["AMB-01", "AMB-02", "AMB-03"] as const;

export default function OperatorPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-6xl px-4 py-10">Loading operator console...</div>}>
      <OperatorDashboard />
    </Suspense>
  );
}

function OperatorDashboard() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const selectedFromUrl = searchParams.get("ambulance");
  const ambulanceId =
    selectedFromUrl && AMBULANCES.includes(selectedFromUrl as (typeof AMBULANCES)[number])
      ? selectedFromUrl
      : "AMB-01";
  const [current, setCurrent] = useState<OperatorCurrentResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [waiting, setWaiting] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [secondsLeft, setSecondsLeft] = useState<number | null>(null);

  const assignment = current?.assignment ?? current?.currentAssignment ?? null;
  const report = current?.report ?? current?.currentReport ?? null;
  const ambulance = current?.ambulance;

  const loadCurrent = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const data = await apiFetch<OperatorCurrentResponse>(
        `/operator/${encodeURIComponent(ambulanceId)}/current`,
        { headers: operatorHeaders(ambulanceId), cache: "no-store" },
      );
      setCurrent(data);
    } catch (caught) {
      setError(
        caught instanceof ApiError
          ? caught.body && typeof caught.body === "object" &&
            typeof (caught.body as Record<string, unknown>).message === "string"
            ? (caught.body as Record<string, string>).message
            : caught.message
          : "Could not reach the RescueLink backend.",
      );
      setCurrent(null);
    } finally {
      setLoading(false);
    }
  }, [ambulanceId]);

  useEffect(() => {
    const frame = window.requestAnimationFrame(() => void loadCurrent());
    return () => window.cancelAnimationFrame(frame);
  }, [loadCurrent]);

  useEffect(() => {
    return subscribe(
      `/events?role=OPERATOR&ambulanceId=${encodeURIComponent(ambulanceId)}`,
      () => {
        setWaiting("");
        void loadCurrent();
      },
      () => void loadCurrent(),
    );
  }, [ambulanceId, loadCurrent]);

  useEffect(() => {
    if (!assignment?.responseDeadline) {
      return;
    }
    const update = () => {
      const remaining = Math.max(
        0,
        Math.ceil((new Date(assignment.responseDeadline!).getTime() - Date.now()) / 1000),
      );
      setSecondsLeft(remaining);
    };
    const initial = window.requestAnimationFrame(update);
    const timer = window.setInterval(update, 1000);
    return () => {
      window.cancelAnimationFrame(initial);
      window.clearInterval(timer);
    };
  }, [assignment?.responseDeadline]);

  const selectAmbulance = (id: string) => {
    const url = new URL(window.location.href);
    url.searchParams.set("ambulance", id);
    router.replace(`${url.pathname}${url.search}`);
  };

  async function sendDecision(decision: "ACCEPT" | "DECLINE") {
    if (!assignment) return;
    setSubmitting(true);
    setError("");
    setWaiting("Waiting for simulator...");
    try {
      await apiFetch<ActionResponse>(`/operator/${encodeURIComponent(ambulanceId)}/decision`, {
        method: "POST",
        headers: operatorHeaders(ambulanceId),
        body: JSON.stringify({ assignmentId: assignment.id, decision }),
      });
      window.setTimeout(() => {
        setWaiting((value) => value === "Waiting for simulator..." ? "" : value);
      }, 5_500);
    } catch (caught) {
      setWaiting("");
      setError(caught instanceof ApiError ? caught.message : "Decision could not be submitted.");
    } finally {
      setSubmitting(false);
    }
  }

  async function sendStatus(action: "MISSION_COMPLETED" | "AT_HOSPITAL" | "OUT_OF_SERVICE") {
    setSubmitting(true);
    setError("");
    setWaiting("Waiting for simulator...");
    try {
      await apiFetch<ActionResponse>(`/operator/${encodeURIComponent(ambulanceId)}/status`, {
        method: "POST",
        headers: operatorHeaders(ambulanceId),
        body: JSON.stringify({ action }),
      });
    } catch (caught) {
      setWaiting("");
      setError(caught instanceof ApiError ? caught.message : "Status action could not be submitted.");
    } finally {
      setSubmitting(false);
    }
  }

  const statusActions = useMemo(() => {
    const status = ambulance?.status as AmbulanceStatus | undefined;
    return [
      {
        action: "MISSION_COMPLETED" as const,
        label: "Mission complete",
        enabled: status === "ON_EMERGENCY",
      },
      {
        action: "AT_HOSPITAL" as const,
        label: "At hospital",
        enabled: status === "RETURNING" || status === "OUT_OF_SERVICE",
      },
      {
        action: "OUT_OF_SERVICE" as const,
        label: "Out of service",
        enabled: status === "AT_HOSPITAL",
      },
    ];
  }, [ambulance?.status]);

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      <PageHeader
        title="Operator console"
        description="Assignment and vehicle controls"
        actions={
          <Button variant="outline" size="icon" onClick={() => void loadCurrent()} aria-label="Refresh">
            <RefreshCw className={loading ? "animate-spin" : ""} />
          </Button>
        }
      />

      <div className="mt-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2 rounded-lg border bg-card p-1.5">
          {AMBULANCES.map((id) => (
            <button
              key={id}
              type="button"
              onClick={() => selectAmbulance(id)}
              className={`rounded-md px-3 py-2 text-xs font-semibold transition-colors ${
                ambulanceId === id
                  ? "bg-primary text-primary-foreground"
                  : "text-muted-foreground hover:bg-muted hover:text-foreground"
              }`}
            >
              {id}
            </button>
          ))}
        </div>
        {ambulance && (
          <div className="flex items-center gap-2">
            <StatusBadge status={ambulance.status} />
            <StatusBadge status={ambulance.reachable ? "REACHABLE" : "UNREACHABLE"} />
          </div>
        )}
      </div>

      {error && (
        <div role="alert" className="mt-6 border-l-4 border-status-critical bg-emergency-soft px-4 py-3 text-sm text-emergency-soft-foreground">
          {error}
        </div>
      )}

      {waiting && (
        <div role="status" className="mt-6 flex items-center gap-2 border-y border-border py-3 text-sm font-medium">
          <Radio className="size-4 animate-pulse" aria-hidden />
          {waiting}
        </div>
      )}

      <div className="mt-6 grid gap-6 lg:grid-cols-[1fr_340px]">
        <Card className="relative overflow-hidden border-0 ring-1 ring-foreground/10">
          {assignment?.status === "AWAITING_RESPONSE" && (
            <div className="absolute inset-y-0 left-0 w-1 bg-emergency" aria-hidden />
          )}
          <CardHeader className="border-b">
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-xs font-semibold uppercase tracking-[0.18em] text-muted-foreground">
                  {assignment ? "Incoming mission" : "No active assignment"}
                </p>
                <CardTitle className="mt-2 text-xl">
                  {assignment && report ? report.emergencyType : "Unit standing by"}
                </CardTitle>
              </div>
              {assignment && <StatusBadge status={assignment.status} />}
            </div>
          </CardHeader>
          <CardContent className="py-6">
            {loading ? (
              <div className="h-44 animate-pulse rounded-lg bg-muted" />
            ) : !assignment || !report ? (
              <div className="flex min-h-44 flex-col items-center justify-center text-center">
                <Ambulance className="size-8 text-muted-foreground" aria-hidden />
                <p className="mt-3 font-medium">No emergency assigned</p>
                <p className="mt-1 max-w-sm text-sm text-muted-foreground">
                  Assignment details will appear here and update automatically.
                </p>
              </div>
            ) : (
              <>
                <div className="grid gap-5 sm:grid-cols-2">
                  <Detail label="Location" value={report.locationText} icon={MapPin} />
                  <Detail label="Reporter" value={report.reporterPhone || "Not provided"} icon={Phone} />
                </div>
                {report.description && (
                  <div className="mt-5 border-t pt-5">
                    <p className="text-xs font-semibold uppercase tracking-[0.16em] text-muted-foreground">
                      Situation
                    </p>
                    <p className="mt-2 text-sm leading-relaxed">{report.description}</p>
                  </div>
                )}

                {assignment.status === "AWAITING_RESPONSE" && (
                  <div className="mt-6 border-t pt-5">
                    <div className="flex items-end justify-between gap-4">
                      <div className="flex items-center gap-2 text-sm text-muted-foreground">
                        <Clock3 className="size-4" aria-hidden />
                        Response window
                      </div>
                      <span className="font-mono text-3xl font-semibold tabular-nums">
                        {secondsLeft === null
                          ? "--"
                          : `${Math.floor(secondsLeft / 60)}:${String(secondsLeft % 60).padStart(2, "0")}`}
                      </span>
                    </div>
                    <div className="mt-4 grid grid-cols-2 gap-3">
                      <Button
                        variant="emergency"
                        size="xl"
                        disabled={submitting || secondsLeft === 0}
                        onClick={() => void sendDecision("ACCEPT")}
                      >
                        <Check aria-hidden />
                        Accept
                      </Button>
                      <Button
                        variant="outline"
                        size="xl"
                        disabled={submitting || secondsLeft === 0}
                        onClick={() => void sendDecision("DECLINE")}
                      >
                        <X aria-hidden />
                        Decline
                      </Button>
                    </div>
                  </div>
                )}
              </>
            )}
          </CardContent>
        </Card>

        <Card className="h-fit border-0 bg-secondary/60 ring-1 ring-foreground/10">
          <CardHeader className="border-b">
            <div className="flex items-center justify-between">
              <CardTitle>Mission controls</CardTitle>
              {ambulance && <Badge variant="outline">{ambulance.id}</Badge>}
            </div>
          </CardHeader>
          <CardContent className="space-y-2 py-4">
            {statusActions.map((item) => (
              <Button
                key={item.action}
                variant={item.action === "OUT_OF_SERVICE" ? "destructive" : "secondary"}
                className="w-full justify-between"
                disabled={!item.enabled || submitting}
                onClick={() => void sendStatus(item.action)}
              >
                {item.label}
                {item.enabled ? <Check className="size-4" /> : <span className="text-xs text-muted-foreground">Locked</span>}
              </Button>
            ))}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}

function Detail({
  label,
  value,
  icon: Icon,
}: {
  label: string;
  value: string;
  icon: typeof MapPin;
}) {
  return (
    <div className="flex gap-3">
      <span className="flex size-9 shrink-0 items-center justify-center rounded-md bg-secondary">
        <Icon className="size-4" aria-hidden />
      </span>
      <div className="min-w-0">
        <p className="text-xs font-semibold uppercase tracking-[0.14em] text-muted-foreground">{label}</p>
        <p className="mt-1 break-words text-sm font-medium">{value}</p>
      </div>
    </div>
  );
}
