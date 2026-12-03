"use client";

import { Suspense, useEffect, useRef, useState, type SubmitEvent } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import Link from "next/link";
import {
  ArrowLeft,
  Check,
  ChevronRight,
  Inbox,
  Link2,
  Loader2,
  MapPin,
  Search,
  Trash2,
  XCircle,
} from "lucide-react";
import { PageHeader } from "@/components/page-header";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { StatusBadge } from "@/components/status-badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { cn } from "@/lib/utils";
import { ApiError, lookupReport, trackReport } from "@/lib/api";
import { humanize, timeAgo } from "@/lib/format";
import {
  extractToken,
  forgetReport,
  listMyReports,
  rememberReport,
  type SavedReport,
} from "@/lib/my-reports";
import { createRefresher, pageVisible } from "@/lib/refresher";
import type { AnyStatus, ReportStatus, ReportTracking, TrackingStage } from "@/types";

const DETAIL_POLL_MS = 5_000;
const LIST_POLL_MS = 10_000;

// The reporter's steps follow the backend's tracking `stage`, which adds
// "Mission complete" between "on the way" and the dispatcher closing the report,
// so the page never says the crew is still coming once they have finished.
const STEPS: { stage: TrackingStage; title: string; detail: string }[] = [
  { stage: "RECEIVED", title: "Report received", detail: "Logged and queued for dispatch" },
  { stage: "AMBULANCE_ASSIGNED", title: "Ambulance assigned", detail: "Waiting for the crew to accept" },
  { stage: "CREW_RESPONDING", title: "Crew on the way", detail: "Paramedics are responding" },
  { stage: "MISSION_COMPLETE", title: "Mission complete", detail: "The crew has finished; the hospital will close the report" },
  { stage: "RESOLVED", title: "Report closed", detail: "The incident is resolved" },
];

const STAGE_FROM_STATUS: Record<ReportStatus, TrackingStage> = {
  PENDING: "RECEIVED",
  ASSIGNED: "AMBULANCE_ASSIGNED",
  IN_PROGRESS: "CREW_RESPONDING",
  RESOLVED: "RESOLVED",
  CANCELLED: "CANCELLED",
};

function stageOf(report: ReportTracking): TrackingStage {
  return report.stage ?? STAGE_FROM_STATUS[report.status];
}

function currentStep(report: ReportTracking): number {
  return STEPS.findIndex((step) => step.stage === stageOf(report));
}

/** Badge for a tracked report: "Completed" once the crew has finished the mission. */
function badgeStatus(report: ReportTracking): AnyStatus {
  return stageOf(report) === "MISSION_COMPLETE" ? "COMPLETED" : report.status;
}

/** Poll `load` every `everyMs` without overlapping requests; pauses in background tabs. */
function usePolling(load: (() => Promise<void>) | null, everyMs: number) {
  const loadRef = useRef(load);
  useEffect(() => {
    loadRef.current = load;
  });
  const enabled = load !== null;
  useEffect(() => {
    if (!enabled) return;
    const r = createRefresher(() => loadRef.current?.() ?? Promise.resolve());
    queueMicrotask(() => void r.now());
    const id = window.setInterval(() => {
      if (pageVisible()) void r.now();
    }, everyMs);
    const onVisible = () => {
      if (pageVisible()) void r.now();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      window.clearInterval(id);
      document.removeEventListener("visibilitychange", onVisible);
      r.cancel();
    };
  }, [enabled, everyMs]);
}

function TrackView() {
  const searchParams = useSearchParams();
  const token = searchParams.get("token");
  return token ? <ReportDetail key={token} token={token} /> : <MyReports />;
}

/* ------------------------------------------------------------------ */
/* All reports made from this device                                   */
/* ------------------------------------------------------------------ */

type Row = SavedReport & { live?: ReportTracking; missing?: boolean };

function MyReports() {
  const [rows, setRows] = useState<Row[] | null>(null);

  useEffect(() => {
    const saved = listMyReports();
    queueMicrotask(() => setRows(saved));
  }, []);

  const hasReports = rows !== null && rows.length > 0;
  usePolling(
    hasReports
      ? async () => {
          const saved = listMyReports();
          const results = await Promise.allSettled(saved.map((item) => trackReport(item.token)));
          setRows(
            saved.map((item, index) => {
              const result = results[index];
              return result.status === "fulfilled"
                ? { ...item, live: result.value, missing: false }
                : { ...item, missing: true };
            }),
          );
        }
      : null,
    LIST_POLL_MS,
  );

  function forget(token: string) {
    forgetReport(token);
    setRows((current) => current?.filter((row) => row.token !== token) ?? null);
  }

  if (rows === null) return <Loading />;

  return (
    <div className="space-y-6">
      {rows.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center py-12 text-center">
            <span className="flex size-12 items-center justify-center rounded-full bg-secondary">
              <Inbox className="size-5 text-muted-foreground" aria-hidden />
            </span>
            <p className="mt-4 font-medium">No reports on this device yet</p>
            <p className="mt-1 max-w-sm text-sm text-muted-foreground">
              Reports you submit from this browser appear here automatically. Reported from another
              phone? Paste its tracking link below.
            </p>
            <Link href="/report" className={buttonVariants({ variant: "emergency", className: "mt-5" })}>
              Report an emergency
            </Link>
          </CardContent>
        </Card>
      ) : (
        <Card className="gap-0 py-0">
          <CardHeader className="border-b py-4">
            <CardTitle>Your reports</CardTitle>
            <CardDescription>
              {rows.length} report{rows.length === 1 ? "" : "s"} from this device · updates
              automatically
            </CardDescription>
          </CardHeader>
          <ul className="divide-y">
            {rows.map((row) => {
              const live = row.live;
              return (
                <li key={row.token} className="flex items-center gap-2 pr-3">
                  <Link
                    href={`/report/track?token=${encodeURIComponent(row.token)}`}
                    className="group flex min-w-0 flex-1 items-center gap-4 px-5 py-4 transition-colors hover:bg-secondary/50"
                  >
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-sm font-semibold">
                          {row.live?.reference ?? row.reference}
                        </span>
                        <span className="text-sm text-muted-foreground">
                          {humanize(row.live?.emergencyType ?? row.emergencyType)}
                        </span>
                      </div>
                      <p className="mt-0.5 flex items-center gap-1 truncate text-xs text-muted-foreground">
                        <MapPin className="size-3 shrink-0" aria-hidden />
                        <span className="truncate">
                          {row.live?.locationText ?? row.locationText ?? "Location not saved"}
                        </span>
                        {(row.live?.reportedAt ?? row.reportedAt) && (
                          <span className="shrink-0">· {timeAgo(row.live?.reportedAt ?? row.reportedAt)}</span>
                        )}
                      </p>
                    </div>
                    {live ? (
                      <StatusBadge status={badgeStatus(live)} />
                    ) : row.missing ? (
                      <span className="text-xs text-muted-foreground">Not found</span>
                    ) : (
                      <Loader2 className="size-4 animate-spin text-muted-foreground" aria-label="Loading status" />
                    )}
                    <ChevronRight className="size-4 shrink-0 text-muted-foreground" aria-hidden />
                  </Link>
                  <Button
                    variant="ghost"
                    size="icon-sm"
                    className="text-muted-foreground"
                    title="Remove from this device"
                    aria-label={`Remove ${row.reference} from this device`}
                    onClick={() => forget(row.token)}
                  >
                    <Trash2 />
                  </Button>
                </li>
              );
            })}
          </ul>
        </Card>
      )}

      <FindByReference />
      <AddByLink />

      <p className="text-xs text-muted-foreground">
        Reports are remembered in this browser. On another device, find one with its reference and
        phone number, or open its tracking link. Removing a report here does not cancel it.
      </p>
    </div>
  );
}

const FIELD_CLASS =
  "h-10 w-full rounded-full border border-input bg-background px-4 text-sm placeholder:text-muted-foreground focus-visible:border-foreground focus-visible:outline-none";

/** Find a report from any device: its reference (e.g. RPT-0071) + the reporting phone number. */
function FindByReference() {
  const router = useRouter();
  const [reference, setReference] = useState("");
  const [phone, setPhone] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!reference.trim() || !phone.trim()) {
      setError("Enter the report reference and the phone number you reported with.");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const found = await lookupReport(reference, phone);
      // Opening the report also saves it to this device's list.
      router.push(`/report/track?token=${encodeURIComponent(found.trackingToken)}`);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 429) {
        const body = caught.body as { message?: string } | null;
        setError(body?.message ?? "Too many attempts. Please wait a few minutes.");
      } else if (caught instanceof ApiError && caught.status === 404) {
        setError("No report matches that reference and phone number.");
      } else {
        setError("Could not look up the report. Please try again.");
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex items-center gap-2 text-base">
          <Search className="size-4" aria-hidden /> Find a report
        </CardTitle>
        <CardDescription>
          On another device? Enter the report reference (shown after reporting, e.g. RPT-0071) and
          the phone number you reported with.
        </CardDescription>
      </CardHeader>
      <CardContent>
        <form onSubmit={submit} className="grid gap-2 sm:grid-cols-[1fr_1fr_auto]" noValidate>
          <label htmlFor="find-reference" className="sr-only">
            Report reference
          </label>
          <input
            id="find-reference"
            value={reference}
            onChange={(event) => setReference(event.target.value)}
            placeholder="RPT-0071"
            autoCapitalize="characters"
            spellCheck={false}
            className={FIELD_CLASS}
            aria-invalid={Boolean(error)}
          />
          <label htmlFor="find-phone" className="sr-only">
            Phone number
          </label>
          <input
            id="find-phone"
            type="tel"
            inputMode="tel"
            autoComplete="tel"
            value={phone}
            onChange={(event) => setPhone(event.target.value)}
            placeholder="077 123 4567"
            className={FIELD_CLASS}
            aria-invalid={Boolean(error)}
            aria-describedby={error ? "find-error" : undefined}
          />
          <Button type="submit" size="lg" className="h-10 px-5" disabled={busy}>
            {busy ? "Finding…" : "Find"}
          </Button>
        </form>
        {error && (
          <p id="find-error" role="alert" className="mt-2 text-sm text-emergency-soft-foreground">
            {error}
          </p>
        )}
      </CardContent>
    </Card>
  );
}

function AddByLink() {
  const router = useRouter();
  const [value, setValue] = useState("");
  const [error, setError] = useState<string | null>(null);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const token = extractToken(value);
    if (!token) {
      setError("Paste the full tracking link you received after reporting.");
      return;
    }
    setError(null);
    router.push(`/report/track?token=${encodeURIComponent(token)}`);
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex items-center gap-2 text-base">
          <Link2 className="size-4" aria-hidden /> Track with a link
        </CardTitle>
        <CardDescription>Reported from another device? Paste its tracking link.</CardDescription>
      </CardHeader>
      <CardContent>
        <form onSubmit={submit} className="flex flex-col gap-2 sm:flex-row" noValidate>
          <label htmlFor="tracking-link" className="sr-only">
            Tracking link
          </label>
          <input
            id="tracking-link"
            value={value}
            onChange={(event) => setValue(event.target.value)}
            placeholder="https://…/report/track?token=…"
            className="h-10 flex-1 rounded-full border border-input bg-background px-4 text-sm placeholder:text-muted-foreground focus-visible:border-foreground focus-visible:outline-none"
            aria-invalid={Boolean(error)}
            aria-describedby={error ? "tracking-link-error" : undefined}
          />
          <Button type="submit" size="lg" className="h-10 px-5">
            Track
          </Button>
        </form>
        {error && (
          <p id="tracking-link-error" role="alert" className="mt-2 text-sm text-emergency-soft-foreground">
            {error}
          </p>
        )}
      </CardContent>
    </Card>
  );
}

/* ------------------------------------------------------------------ */
/* One report                                                          */
/* ------------------------------------------------------------------ */

function ReportDetail({ token }: { token: string }) {
  const [data, setData] = useState<ReportTracking | null>(null);
  const [error, setError] = useState<string | null>(null);

  usePolling(async () => {
    try {
      const next = await trackReport(token);
      setData(next);
      setError(null);
      // Opened from a shared link on this device: remember it too.
      rememberIfNew(token, next);
    } catch {
      setError("We couldn't find a report for this link. Check the link and try again.");
    }
  }, DETAIL_POLL_MS);

  const back = (
    <Link
      href="/report/track"
      className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-muted-foreground hover:text-foreground"
    >
      <ArrowLeft className="size-4" aria-hidden /> All my reports
    </Link>
  );

  if (!data && !error) return <Loading />;

  if (!data) {
    return (
      <div>
        {back}
        <Card>
          <CardContent className="py-10 text-center text-sm text-muted-foreground">{error}</CardContent>
        </Card>
      </div>
    );
  }

  const cancelled = data.status === "CANCELLED";
  const activeStep = currentStep(data);
  const updated = data.updatedAt ?? data.reportedAt;

  return (
    <div>
      {back}
      <Card>
        <CardHeader>
          <div className="flex flex-wrap items-center justify-between gap-2">
            <CardTitle className="font-mono text-lg">{data.reference}</CardTitle>
            <StatusBadge status={badgeStatus(data)} />
          </div>
          <CardDescription className="flex items-center gap-1.5">
            <MapPin className="size-3.5" aria-hidden="true" /> {data.locationText} ·{" "}
            {humanize(data.emergencyType)}
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-6">
          {cancelled ? (
            <div className="flex items-center gap-3 rounded-lg border border-destructive/30 bg-destructive/5 p-4 text-sm">
              <XCircle className="size-5 shrink-0 text-destructive" aria-hidden="true" />
              <span>This report was cancelled. If you still need help, please submit a new report.</span>
            </div>
          ) : (
            <ol className="space-y-5">
              {STEPS.map((step, index) => {
                const done = index < activeStep;
                const active = index === activeStep;
                return (
                  <li key={step.stage} className="flex items-start gap-3">
                    <span
                      className={cn(
                        "mt-0.5 flex size-7 shrink-0 items-center justify-center rounded-full border text-xs font-semibold",
                        done && "border-primary bg-primary text-primary-foreground",
                        active && "border-primary bg-primary/10 text-primary",
                        !done && !active && "border-border bg-secondary text-muted-foreground",
                      )}
                    >
                      {done ? <Check className="size-4" aria-hidden="true" /> : index + 1}
                    </span>
                    <div className={cn(!done && !active && "opacity-60")}>
                      <p className="text-sm font-medium text-foreground">{step.title}</p>
                      <p className="text-xs text-muted-foreground">
                        {active ? (
                          <span className="inline-flex items-center gap-1 text-primary">
                            <span className="size-1.5 animate-pulse rounded-full bg-primary" aria-hidden="true" />
                            {step.detail}
                          </span>
                        ) : (
                          step.detail
                        )}
                      </p>
                    </div>
                  </li>
                );
              })}
            </ol>
          )}

          <p className="border-t border-border/80 pt-4 text-xs text-muted-foreground">
            Updates automatically every few seconds · Last update{" "}
            {new Date(updated).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" })}
          </p>
        </CardContent>
      </Card>
    </div>
  );
}

function rememberIfNew(token: string, report: ReportTracking) {
  if (listMyReports().some((item) => item.token === token)) return;
  rememberReport({
    token,
    reference: report.reference,
    emergencyType: report.emergencyType,
    locationText: report.locationText,
    reportedAt: report.reportedAt,
  });
}

function Loading() {
  return (
    <div className="flex items-center justify-center py-16 text-sm text-muted-foreground">
      <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" /> Loading your reports…
    </div>
  );
}

export default function TrackReportPage() {
  return (
    <div className="mx-auto max-w-2xl px-4 py-10 sm:px-6">
      <PageHeader
        title="Track your reports"
        description="Live status of every emergency you reported — no sign-in needed."
      />
      <div className="mt-6">
        <Suspense fallback={<Loading />}>
          <TrackView />
        </Suspense>
      </div>
    </div>
  );
}
