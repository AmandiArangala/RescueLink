"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import {
  Ambulance,
  Check,
  CircleCheck,
  Hospital,
  MapPin,
  Navigation,
  Phone,
  PowerOff,
  Radio,
  ShieldCheck,
  X,
} from "lucide-react";
import { EmergencyTypeIcon } from "@/components/emergency-type-icon";
import { Dot } from "@/components/live-indicator";
import { LiveNotifications } from "@/components/live-notifications";
import { Notice, Skeleton } from "@/components/staff/console-ui";
import { StatusBadge } from "@/components/status-badge";
import { Button } from "@/components/ui/button";
import { ApiError, apiFetch } from "@/lib/api";
import { subscribeStream } from "@/lib/events";
import { formatCountdown, humanize, reportReference, secondsUntil, timeAgo } from "@/lib/format";
import { useNow } from "@/lib/hooks";
import { createRefresher, pageVisible, type Refresher } from "@/lib/refresher";
import { useSession } from "@/lib/session";
import { operatorStream } from "@/lib/streams";
import { cn } from "@/lib/utils";
import type { ActionResponse, AmbulanceStatus, OperatorCurrentResponse } from "@/types";

/** Fallback response window when an assignment has no start time (backend default: 2 min). */
const RESPONSE_WINDOW_S = 120;
/** Give up waiting for the simulator's confirmation after this long (backend times out at 5 s). */
const CONFIRM_WAIT_MS = 7_000;

type StatusAction = "MISSION_COMPLETED" | "AT_HOSPITAL" | "OUT_OF_SERVICE";

export default function OperatorPage() {
  // The ambulance comes from the operator's login (the shell only renders this
  // page for a signed-in operator).
  const session = useSession();
  if (!session || session.role !== "OPERATOR" || !session.ambulanceId) {
    // Server render and the first browser paint, before the session cookie is read.
    return (
      <div className="mx-auto max-w-5xl space-y-5 px-4 py-6 sm:px-6 sm:py-8" aria-busy="true">
        <Skeleton className="h-24 rounded-2xl" />
        <Skeleton className="h-80 rounded-2xl" />
      </div>
    );
  }
  // Keyed by ambulance so a different operator never sees the previous unit's data.
  return (
    <CrewConsole
      key={session.ambulanceId}
      ambulanceId={session.ambulanceId}
      crewName={session.displayName}
    />
  );
}

function errorMessage(caught: unknown, fallback: string): string {
  if (caught instanceof ApiError) {
    const body = caught.body as Record<string, unknown> | null;
    if (body && typeof body === "object" && typeof body.message === "string") return body.message;
    return caught.message;
  }
  return fallback;
}

function CrewConsole({ ambulanceId, crewName }: { ambulanceId: string; crewName: string }) {
  const stream = operatorStream(ambulanceId);
  const now = useNow(1000);

  const [current, setCurrent] = useState<OperatorCurrentResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  /** An action sent to the ambulance, waiting for its confirmation. */
  const [pending, setPending] = useState<string | null>(null);
  const refresher = useRef<Refresher | null>(null);
  const pendingTimer = useRef<number | null>(null);

  useEffect(() => {
    const r = createRefresher(async () => {
      try {
        const data = await apiFetch<OperatorCurrentResponse>(
          `/operator/${encodeURIComponent(ambulanceId)}/current`,
          { cache: "no-store" },
        );
        setCurrent(data);
        setError(null);
      } catch (caught) {
        // Keep showing the last good state; just report the failure.
        setError(errorMessage(caught, "Could not reach the RescueLink backend."));
      }
    }, 150);
    refresher.current = r;
    queueMicrotask(() => void r.now());

    let live = false;
    let lastLoad = Date.now();
    const load = () => {
      lastLoad = Date.now();
      void r.now();
    };

    const unsubscribe = subscribeStream(stream, {
      onEvent: (_data, eventName) => {
        if (eventName === "assignment.updated" || eventName === "ambulance.updated" || eventName === "alert") {
          // The ambulance answered (or something changed): stop waiting.
          setPending(null);
        }
        lastLoad = Date.now();
        r.soon();
      },
      onReconnect: load,
      onStatus: (status) => {
        live = status === "live";
      },
    });

    // Safety net only: every 10 s while the live stream is down, 60 s while it is up.
    const poll = window.setInterval(() => {
      if (!pageVisible()) return;
      if (Date.now() - lastLoad >= (live ? 60_000 : 10_000)) load();
    }, 5_000);
    const onVisible = () => {
      if (pageVisible()) load();
    };
    document.addEventListener("visibilitychange", onVisible);

    return () => {
      unsubscribe();
      window.clearInterval(poll);
      document.removeEventListener("visibilitychange", onVisible);
      r.cancel();
      refresher.current = null;
      if (pendingTimer.current !== null) window.clearTimeout(pendingTimer.current);
    };
  }, [ambulanceId, stream]);

  const assignment = current?.assignment ?? current?.currentAssignment ?? null;
  const report = current?.report ?? current?.currentReport ?? null;
  const ambulance = current?.ambulance ?? null;
  const status = ambulance?.status as AmbulanceStatus | undefined;

  async function send(path: "decision" | "status", body: object, waitingFor: string) {
    setSubmitting(true);
    setError(null);
    try {
      await apiFetch<ActionResponse>(`/operator/${encodeURIComponent(ambulanceId)}/${path}`, {
        method: "POST",
        body: JSON.stringify(body),
      });
      setPending(waitingFor);
      if (pendingTimer.current !== null) window.clearTimeout(pendingTimer.current);
      pendingTimer.current = window.setTimeout(() => {
        setPending(null);
        void refresher.current?.now();
      }, CONFIRM_WAIT_MS);
    } catch (caught) {
      setError(errorMessage(caught, "The action could not be sent."));
      void refresher.current?.now();
    } finally {
      setSubmitting(false);
    }
  }

  const decide = (decision: "ACCEPT" | "DECLINE") =>
    assignment &&
    void send(
      "decision",
      { assignmentId: assignment.id, decision },
      decision === "ACCEPT" ? "Confirming acceptance with the ambulance…" : "Sending decline…",
    );
  const setStatus = (action: StatusAction, label: string) =>
    void send("status", { action }, `${label}: waiting for the ambulance to confirm…`);

  const busy = submitting || pending !== null;
  const awaiting = assignment?.status === "AWAITING_RESPONSE";
  const accepted = assignment?.status === "ACCEPTED";
  const secondsLeft = awaiting ? secondsUntil(assignment?.responseDeadline, now) : null;

  return (
    <div className="mx-auto max-w-5xl space-y-5 px-4 py-6 sm:px-6 sm:py-8">
      {/* Unit strip */}
      <div className="flex flex-col gap-4 rounded-2xl bg-background p-5 shadow-xs ring-1 ring-border sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-4">
          <span className="flex size-12 items-center justify-center rounded-2xl bg-primary text-primary-foreground">
            <Ambulance className="size-6" aria-hidden />
          </span>
          <div>
            <p className="text-xl font-semibold tracking-tight">{ambulanceId}</p>
            <p className="text-sm text-muted-foreground">{crewName || "Signed-in crew"}</p>
          </div>
        </div>
        {ambulance ? (
          <div className="flex flex-wrap items-center gap-2">
            <StatusBadge status={ambulance.status} />
            <span className="inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-medium">
              <Dot
                className={ambulance.reachable ? "bg-status-available" : "bg-status-critical"}
                ping={ambulance.reachable}
              />
              {ambulance.reachable ? "Heartbeat OK" : "No heartbeat"}
            </span>
          </div>
        ) : (
          <Skeleton className="h-6 w-48" />
        )}
      </div>

      {error && <Notice tone="error">{error}</Notice>}
      {pending && (
        <div
          role="status"
          className="flex items-center gap-3 rounded-xl bg-secondary px-4 py-3 text-sm font-medium"
        >
          <Radio className="size-4 animate-pulse text-status-pending" aria-hidden />
          {pending}
        </div>
      )}

      <div className="grid items-start gap-5 lg:grid-cols-[minmax(0,1fr)_320px]">
        {/* Mission card */}
        {current === null ? (
          <Skeleton className="h-80 rounded-2xl" />
        ) : !assignment || !report ? (
          <section className="flex min-h-80 flex-col items-center justify-center rounded-2xl bg-background p-8 text-center shadow-xs ring-1 ring-border">
            <span className="relative flex size-16 items-center justify-center rounded-full bg-secondary">
              <ShieldCheck className="size-7 text-muted-foreground" aria-hidden />
            </span>
            <h1 className="mt-5 text-xl font-semibold tracking-tight">Standing by</h1>
            <p className="mt-1 max-w-sm text-sm text-muted-foreground">
              {status === "AT_HOSPITAL"
                ? "Ready for dispatch. A new assignment will appear here instantly with a 2-minute response window."
                : `Unit is ${humanize(status).toLowerCase()}. Update the vehicle status when you are ready again.`}
            </p>
          </section>
        ) : (
          <section
            className={cn(
              "relative overflow-hidden rounded-2xl bg-background shadow-xs ring-1",
              awaiting ? "ring-2 ring-emergency/60" : "ring-border",
            )}
          >
            <div
              className={cn(
                "flex items-center justify-between gap-4 px-6 py-4",
                awaiting ? "bg-emergency text-emergency-foreground" : "border-b",
              )}
            >
              <div className="flex items-center gap-2.5">
                {awaiting ? (
                  <span className="relative flex size-2.5">
                    <span className="absolute inset-0 rounded-full bg-white animate-rl-ping" />
                    <span className="relative size-2.5 rounded-full bg-white" />
                  </span>
                ) : (
                  <Navigation className="size-4" aria-hidden />
                )}
                <p className="text-sm font-semibold tracking-wide uppercase">
                  {awaiting ? "Incoming emergency" : accepted ? "Active mission" : humanize(assignment.status)}
                </p>
              </div>
              <span className={cn("font-mono text-xs", awaiting ? "text-white/80" : "text-muted-foreground")}>
                {reportReference(report.id)}
              </span>
            </div>

            <div className="space-y-6 p-6">
              <div className="flex items-start justify-between gap-4">
                <div className="flex items-start gap-4">
                  <EmergencyTypeIcon type={report.emergencyType} size="lg" />
                  <div>
                    <h1 className="text-2xl font-semibold tracking-tight">{humanize(report.emergencyType)}</h1>
                    {report.reportedAt && (
                      <p className="text-sm text-muted-foreground">Reported {timeAgo(report.reportedAt, now)}</p>
                    )}
                  </div>
                </div>
                {awaiting && secondsLeft !== null && (
                  <Countdown seconds={secondsLeft} total={windowSeconds(assignment?.assignedAt, assignment?.responseDeadline)} />
                )}
              </div>

              <div className="grid gap-3 sm:grid-cols-2">
                <InfoTile icon={MapPin} label="Location">
                  {report.locationText}
                  <a
                    className="mt-1 block text-xs font-medium text-muted-foreground underline-offset-4 hover:text-foreground hover:underline"
                    href={`https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(report.locationText)}`}
                    target="_blank"
                    rel="noreferrer"
                  >
                    Open in Maps
                  </a>
                </InfoTile>
                <InfoTile icon={Phone} label="Caller">
                  {report.reporterPhone ? (
                    <a className="hover:underline" href={`tel:${report.reporterPhone}`}>
                      {report.reporterPhone}
                    </a>
                  ) : (
                    "Not provided"
                  )}
                </InfoTile>
              </div>

              {report.description && (
                <div className="rounded-xl bg-secondary/70 p-4">
                  <p className="text-xs font-semibold tracking-wider text-muted-foreground uppercase">
                    Situation
                  </p>
                  <p className="mt-1.5 text-sm leading-relaxed">{report.description}</p>
                </div>
              )}

              {awaiting && (
                <div className="grid grid-cols-2 gap-3">
                  <Button
                    variant="emergency"
                    size="xl"
                    className="h-14 text-base"
                    disabled={busy || secondsLeft === 0}
                    onClick={() => decide("ACCEPT")}
                  >
                    <Check aria-hidden /> Accept
                  </Button>
                  <Button
                    variant="outline"
                    size="xl"
                    className="h-14 text-base"
                    disabled={busy || secondsLeft === 0}
                    onClick={() => decide("DECLINE")}
                  >
                    <X aria-hidden /> Decline
                  </Button>
                </div>
              )}

              {accepted && (
                <Button
                  size="xl"
                  className="h-14 w-full text-base"
                  disabled={busy || status !== "ON_EMERGENCY"}
                  onClick={() => setStatus("MISSION_COMPLETED", "Mission complete")}
                >
                  <CircleCheck aria-hidden /> Mission complete
                </Button>
              )}
            </div>
          </section>
        )}

        <VehicleStatus status={status} busy={busy} onAction={setStatus} />
      </div>

      <LiveNotifications stream={stream} role="OPERATOR" />
    </div>
  );
}

function windowSeconds(assignedAt?: string, deadline?: string): number {
  const start = assignedAt ? new Date(assignedAt).getTime() : NaN;
  const end = deadline ? new Date(deadline).getTime() : NaN;
  const total = Math.round((end - start) / 1000);
  return Number.isFinite(total) && total > 0 ? total : RESPONSE_WINDOW_S;
}

function Countdown({ seconds, total }: { seconds: number; total: number }) {
  const radius = 26;
  const circumference = 2 * Math.PI * radius;
  const progress = Math.min(1, seconds / total);
  const urgent = seconds <= 20;
  return (
    <div className="relative flex size-20 shrink-0 items-center justify-center" role="timer" aria-label={`${seconds} seconds left to respond`}>
      <svg viewBox="0 0 64 64" className="absolute inset-0 -rotate-90" aria-hidden>
        <circle cx="32" cy="32" r={radius} fill="none" strokeWidth="5" className="stroke-secondary" />
        <circle
          cx="32"
          cy="32"
          r={radius}
          fill="none"
          strokeWidth="5"
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={circumference * (1 - progress)}
          className={cn("transition-[stroke-dashoffset] duration-1000 ease-linear", urgent ? "stroke-emergency" : "stroke-foreground")}
        />
      </svg>
      <span className={cn("tabular text-base font-semibold", urgent && "text-emergency")}>{formatCountdown(seconds)}</span>
    </div>
  );
}

function InfoTile({
  icon: Icon,
  label,
  children,
}: {
  icon: typeof MapPin;
  label: string;
  children: ReactNode;
}) {
  return (
    <div className="flex gap-3 rounded-xl border p-4">
      <Icon className="mt-0.5 size-4 shrink-0 text-muted-foreground" aria-hidden />
      <div className="min-w-0">
        <p className="text-xs text-muted-foreground">{label}</p>
        <div className="mt-0.5 text-sm font-medium break-words">{children}</div>
      </div>
    </div>
  );
}

const STEPS: { status: AmbulanceStatus; label: string }[] = [
  { status: "AT_HOSPITAL", label: "At hospital" },
  { status: "ASSIGNED", label: "Assigned" },
  { status: "ON_EMERGENCY", label: "On emergency" },
  { status: "RETURNING", label: "Returning" },
];

function VehicleStatus({
  status,
  busy,
  onAction,
}: {
  status: AmbulanceStatus | undefined;
  busy: boolean;
  onAction: (action: StatusAction, label: string) => void;
}) {
  const currentIndex = STEPS.findIndex((step) => step.status === status);
  const canReturn = status === "RETURNING" || status === "OUT_OF_SERVICE";
  return (
    <section className="rounded-2xl bg-background shadow-xs ring-1 ring-border">
      <header className="border-b px-5 py-4">
        <h2 className="text-[15px] font-semibold tracking-tight">Vehicle status</h2>
        <p className="text-sm text-muted-foreground">Each change is confirmed by the ambulance.</p>
      </header>
      <div className="p-5">
        {status === "OUT_OF_SERVICE" ? (
          <div className="flex items-center gap-3 rounded-xl bg-secondary p-3 text-sm font-medium">
            <PowerOff className="size-4 text-muted-foreground" aria-hidden /> Out of service
          </div>
        ) : (
          <ol className="space-y-0">
            {STEPS.map((step, index) => {
              const done = currentIndex > index;
              const active = currentIndex === index;
              return (
                <li key={step.status} className="relative flex items-center gap-3 pb-4 last:pb-0">
                  {index < STEPS.length - 1 && (
                    <span
                      className={cn("absolute top-6 left-[11px] h-[calc(100%-16px)] w-0.5", done ? "bg-foreground" : "bg-border")}
                      aria-hidden
                    />
                  )}
                  <span
                    className={cn(
                      "relative z-10 flex size-6 items-center justify-center rounded-full border-2 text-[10px] font-semibold",
                      active && "border-foreground bg-foreground text-background",
                      done && "border-foreground bg-background text-foreground",
                      !active && !done && "border-border bg-background text-muted-foreground",
                    )}
                    aria-hidden
                  >
                    {done ? <Check className="size-3" /> : index + 1}
                  </span>
                  <span className={cn("text-sm", active ? "font-semibold" : "text-muted-foreground")}>
                    {step.label}
                    {active && <span className="sr-only"> (current)</span>}
                  </span>
                </li>
              );
            })}
          </ol>
        )}

        <div className="mt-5 space-y-2 border-t pt-5">
          <Button
            variant={canReturn ? "default" : "secondary"}
            className="w-full justify-start"
            size="lg"
            disabled={busy || !canReturn}
            onClick={() => onAction("AT_HOSPITAL", "Back at hospital")}
          >
            <Hospital /> Back at hospital
          </Button>
          <Button
            variant="destructive"
            className="w-full justify-start"
            size="lg"
            disabled={busy || status !== "AT_HOSPITAL"}
            onClick={() => onAction("OUT_OF_SERVICE", "Out of service")}
          >
            <PowerOff /> Take out of service
          </Button>
        </div>
      </div>
    </section>
  );
}
