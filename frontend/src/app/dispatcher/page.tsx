"use client";

import { useEffect, useMemo, useState } from "react";
import {
  Ambulance as AmbulanceIcon,
  ChevronDown,
  CircleCheck,
  History,
  Inbox,
  MapPin,
  Phone,
  Radio,
  Send,
  Siren,
  Timer,
  WifiOff,
  X,
} from "lucide-react";
import { useDispatcherData } from "@/components/dispatcher/dispatcher-data";
import { EmergencyTypeIcon } from "@/components/emergency-type-icon";
import { Dot } from "@/components/live-indicator";
import {
  EmptyState,
  Notice,
  Panel,
  Skeleton,
  StatCard,
  UpdatedLabel,
} from "@/components/staff/console-ui";
import { StatusBadge } from "@/components/status-badge";
import { Button } from "@/components/ui/button";
import {
  cancelReport,
  createAssignment,
  getReportAssignments,
  isAssignable,
  resolveReport,
  type Ambulance,
  type Assignment,
  type PendingReport,
} from "@/lib/dispatch";
import {
  formatCountdown,
  humanize,
  reportReference,
  secondsUntil,
  timeAgo,
  TYPE_PRIORITY,
} from "@/lib/format";
import { useNow } from "@/lib/hooks";
import { cn } from "@/lib/utils";
import type { EmergencyType } from "@/types";

/** A report this recent is highlighted as new. */
const NEW_FOR_MS = 5 * 60_000;
/** A report still undispatched after this long moves to "Older reports". */
const OLDER_AFTER_MS = 60 * 60_000;

/** Newest report first. */
function queueOrder(a: PendingReport, b: PendingReport): number {
  return new Date(b.reportedAt).getTime() - new Date(a.reportedAt).getTime();
}

const ageMs = (report: PendingReport, now: number) =>
  now - new Date(report.reportedAt).getTime();

function unavailableReason(ambulance: Ambulance): string | null {
  if (!ambulance.reachable) return "No heartbeat";
  if (ambulance.status !== "AT_HOSPITAL") return humanize(ambulance.status);
  return null;
}

const errorText = (error: unknown, fallback: string) =>
  error instanceof Error ? error.message : fallback;

export default function DispatcherOverviewPage() {
  const data = useDispatcherData();
  const now = useNow(1000);

  const [selectedReportId, setSelectedReportId] = useState<number | null>(null);
  const [selectedUnitId, setSelectedUnitId] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [notice, setNotice] = useState<{ tone: "success" | "error"; text: string } | null>(null);

  const queue = useMemo(() => [...data.pending].sort(queueOrder), [data.pending]);

  // Derive the active selection from fresh data, so a report that was just
  // assigned (or a unit that just went busy) can never stay selected.
  const selectedReport = queue.find((report) => report.id === selectedReportId) ?? null;
  const selectedUnit =
    data.ambulances.find((unit) => unit.id === selectedUnitId && isAssignable(unit)) ?? null;

  const readyUnits = data.ambulances.filter(isAssignable);
  const unreachable = data.ambulances.filter((unit) => !unit.reachable);
  const critical = queue.filter((report) => TYPE_PRIORITY[report.emergencyType] === "critical");
  const closable = data.incidents.filter(
    (report) => !data.assignments.some((assignment) => assignment.reportId === report.id),
  );

  // Fresh reports stay in the main queue; reports nobody dispatched for over
  // an hour move to a collapsed "Older reports" section (still dispatchable).
  const clockReady = now > 0;
  const recent = clockReady ? queue.filter((r) => ageMs(r, now) < OLDER_AFTER_MS) : queue;
  const older = clockReady ? queue.filter((r) => ageMs(r, now) >= OLDER_AFTER_MS) : [];
  const isNew = (report: PendingReport) => clockReady && ageMs(report, now) < NEW_FOR_MS;
  const newCount = recent.filter(isNew).length;

  const [showOlder, setShowOlder] = useState(false);
  const [confirmClear, setConfirmClear] = useState(false);

  function cancelOlder() {
    const targets = older;
    setConfirmClear(false);
    void run(
      "cancel-older",
      async () => {
        const results = await Promise.allSettled(targets.map((report) => cancelReport(report.id)));
        await data.reload.reports();
        const failed = results.filter((result) => result.status === "rejected").length;
        if (failed > 0) {
          throw new Error(`${targets.length - failed} older reports cancelled, ${failed} could not be.`);
        }
        return `${targets.length} older report${targets.length === 1 ? "" : "s"} cancelled.`;
      },
      "Could not cancel the older reports",
    );
  }

  const renderReport = (report: PendingReport, overdue = false) => (
    <QueueItem
      key={report.id}
      report={report}
      now={now}
      active={report.id === selectedReport?.id}
      fresh={isNew(report)}
      overdue={overdue}
      cancelling={busy === `cancel-${report.id}` || busy === "cancel-older"}
      onSelect={() => setSelectedReportId(report.id === selectedReport?.id ? null : report.id)}
      onCancel={() => cancel(report)}
    />
  );

  async function run(key: string, action: () => Promise<string>, failure: string) {
    setBusy(key);
    setNotice(null);
    try {
      setNotice({ tone: "success", text: await action() });
    } catch (error) {
      setNotice({ tone: "error", text: errorText(error, failure) });
    } finally {
      setBusy(null);
    }
  }

  function assign() {
    if (!selectedReport || !selectedUnit) return;
    const report = selectedReport;
    const unit = selectedUnit;
    void run(
      "assign",
      async () => {
        await createAssignment(report.id, unit.id);
        setSelectedReportId(null);
        setSelectedUnitId(null);
        await Promise.all([data.reload.assignments(), data.reload.reports(), data.reload.fleet()]);
        return `${unit.id} dispatched to ${reportReference(report.id)}. Waiting for the crew to accept.`;
      },
      "Assignment failed",
    );
  }

  function cancel(report: PendingReport) {
    void run(
      `cancel-${report.id}`,
      async () => {
        await cancelReport(report.id);
        await data.reload.reports();
        return `${reportReference(report.id)} cancelled.`;
      },
      "Cancel failed",
    );
  }

  function resolve(reportId: number) {
    void run(
      `resolve-${reportId}`,
      async () => {
        await resolveReport(reportId);
        await Promise.all([data.reload.reports(), data.reload.assignments()]);
        return `${reportReference(reportId)} resolved and closed.`;
      },
      "Resolve failed",
    );
  }

  // Earlier dispatch attempts for the selected report: shown in the panel, and
  // units that already declined or ignored it are flagged in the unit picker.
  const attempts = useReportAttempts(selectedReport?.id ?? null, data.assignments);
  const failedAttempts = attempts.filter(
    (attempt) => attempt.status === "DECLINED" || attempt.status === "TIMED_OUT",
  );
  const refusedBy = new Map(failedAttempts.map((attempt) => [attempt.ambulanceId, attempt.status]));

  const firstError = Object.values(data.errors)[0];

  return (
    <div className="mx-auto max-w-7xl space-y-6 px-4 py-6 sm:px-6 sm:py-8">
      <div className="flex flex-col gap-1 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Overview</h1>
          <p className="text-sm text-muted-foreground">
            Triage incoming reports, dispatch a ready unit and follow every mission live.
          </p>
        </div>
        <UpdatedLabel updatedAt={data.updatedAt} now={now} />
      </div>

      {firstError && (
        <Notice tone="error">
          Some data could not be refreshed ({firstError}). Showing the last known state; retrying
          automatically.
        </Notice>
      )}

      {/* KPI strip */}
      <div className="grid grid-cols-2 gap-3 sm:gap-4 lg:grid-cols-4">
        <StatCard
          label="Waiting for dispatch"
          value={queue.length}
          hint={critical.length > 0 ? `${critical.length} critical` : "Queue is clear"}
          icon={Siren}
          tone={queue.length > 0 ? "critical" : "neutral"}
          loading={!data.loaded.reports}
        />
        <StatCard
          label="Ready units"
          value={
            <>
              {readyUnits.length}
              <span className="text-lg font-medium text-muted-foreground">
                /{data.ambulances.length}
              </span>
            </>
          }
          hint="At hospital and reachable"
          icon={AmbulanceIcon}
          tone={readyUnits.length > 0 ? "good" : "warning"}
          loading={!data.loaded.fleet}
        />
        <StatCard
          label="Active missions"
          value={data.assignments.length + closable.length}
          hint={`${data.assignments.filter((a) => a.status === "AWAITING_RESPONSE").length} awaiting crew`}
          icon={Radio}
          loading={!data.loaded.assignments || !data.loaded.reports}
        />
        <StatCard
          label="Unreachable units"
          value={unreachable.length}
          hint={unreachable.length > 0 ? unreachable.map((u) => u.id).join(", ") : "All heartbeats OK"}
          icon={WifiOff}
          tone={unreachable.length > 0 ? "critical" : "good"}
          loading={!data.loaded.fleet}
        />
      </div>

      {notice && <Notice tone={notice.tone}>{notice.text}</Notice>}

      {/* Queue + dispatch */}
      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1.2fr)_minmax(0,1fr)]">
        <Panel
          title={
            <span className="flex items-center gap-2">
              Incoming reports
              {newCount > 0 && (
                <span className="inline-flex items-center gap-1.5 rounded-full bg-emergency px-2 py-0.5 text-[11px] font-semibold text-emergency-foreground">
                  {newCount} new
                </span>
              )}
            </span>
          }
          description="Newest first. Reports from the last 5 minutes are highlighted."
          bodyClassName="p-2"
        >
          {!data.loaded.reports ? (
            <div className="space-y-2 p-2">
              {[0, 1, 2].map((i) => (
                <Skeleton key={i} className="h-20" />
              ))}
            </div>
          ) : queue.length === 0 ? (
            <EmptyState icon={Inbox} title="No reports waiting">
              New emergencies appear here the moment they are submitted.
            </EmptyState>
          ) : (
            <div className="space-y-2">
              {recent.length > 0 ? (
                <ul className="space-y-1">{recent.map((report) => renderReport(report))}</ul>
              ) : (
                <EmptyState icon={Inbox} title="No new reports" className="py-6">
                  Nothing reported in the last hour.
                </EmptyState>
              )}

              {older.length > 0 && (
                <div className="rounded-xl border border-dashed">
                  <div className="flex flex-wrap items-center justify-between gap-2 px-3 py-2.5">
                    <button
                      type="button"
                      onClick={() => setShowOlder((value) => !value)}
                      aria-expanded={showOlder}
                      className="flex items-center gap-2 text-sm font-medium"
                    >
                      <ChevronDown
                        className={cn("size-4 transition-transform", !showOlder && "-rotate-90")}
                        aria-hidden
                      />
                      <History className="size-4 text-muted-foreground" aria-hidden />
                      Older reports
                      <span className="rounded-full bg-secondary px-2 py-0.5 text-xs text-muted-foreground">
                        {older.length}
                      </span>
                    </button>
                    {confirmClear ? (
                      <span className="flex items-center gap-1.5">
                        <span className="text-xs text-muted-foreground">Cancel all {older.length}?</span>
                        <Button size="sm" variant="destructive" onClick={cancelOlder}>
                          Yes, cancel
                        </Button>
                        <Button size="sm" variant="ghost" onClick={() => setConfirmClear(false)}>
                          Keep
                        </Button>
                      </span>
                    ) : (
                      <Button
                        size="sm"
                        variant="ghost"
                        className="text-muted-foreground"
                        disabled={busy === "cancel-older"}
                        onClick={() => setConfirmClear(true)}
                      >
                        {busy === "cancel-older" ? "Cancelling…" : "Cancel all older"}
                      </Button>
                    )}
                  </div>
                  <p className="px-3 pb-2.5 text-xs text-muted-foreground">
                    Not dispatched for over an hour. Call the reporter to check whether help is
                    still needed, then dispatch or cancel.
                  </p>
                  {showOlder && (
                    <ul className="space-y-1 border-t p-1.5">
                      {older.map((report) => renderReport(report, true))}
                    </ul>
                  )}
                </div>
              )}
            </div>
          )}
        </Panel>

        <div className="lg:sticky lg:top-32">
          <Panel title="Dispatch" description="Pick a report, then a ready unit.">
            {!selectedReport ? (
              <EmptyState icon={Send} title="No report selected" className="py-8">
                Select a report from the queue to see its details and dispatch a unit.
              </EmptyState>
            ) : (
              <div className="space-y-5">
                <div className="flex items-start gap-3">
                  <EmergencyTypeIcon type={selectedReport.emergencyType} size="lg" />
                  <div className="min-w-0">
                    <p className="text-lg font-semibold tracking-tight">
                      {humanize(selectedReport.emergencyType)}
                    </p>
                    <p className="text-xs text-muted-foreground">
                      <span className="font-mono">{reportReference(selectedReport.id)}</span> ·
                      reported {timeAgo(selectedReport.reportedAt, now)}
                    </p>
                  </div>
                </div>
                <dl className="grid gap-3 rounded-xl bg-secondary/70 p-4 text-sm">
                  <div className="flex gap-2.5">
                    <MapPin className="mt-0.5 size-4 shrink-0 text-muted-foreground" aria-hidden />
                    <div>
                      <dt className="sr-only">Location</dt>
                      <dd className="font-medium">{selectedReport.locationText}</dd>
                    </div>
                  </div>
                  {selectedReport.reporterPhone && (
                    <div className="flex gap-2.5">
                      <Phone className="mt-0.5 size-4 shrink-0 text-muted-foreground" aria-hidden />
                      <div>
                        <dt className="sr-only">Caller</dt>
                        <dd>
                          <a
                            className="font-medium hover:underline"
                            href={`tel:${selectedReport.reporterPhone}`}
                          >
                            {selectedReport.reporterPhone}
                          </a>
                        </dd>
                      </div>
                    </div>
                  )}
                  {selectedReport.description && (
                    <div className="border-t border-border/70 pt-3">
                      <dt className="sr-only">Situation</dt>
                      <dd className="leading-relaxed text-muted-foreground">
                        {selectedReport.description}
                      </dd>
                    </div>
                  )}
                </dl>

                <PreviousAttempts attempts={failedAttempts} now={now} />

                <div>
                  <p className="mb-2 text-xs font-semibold tracking-wider text-muted-foreground uppercase">
                    Choose a unit
                  </p>
                  <div className="space-y-1.5">
                    {data.ambulances.map((unit) => {
                      const reason = unavailableReason(unit);
                      const chosen = unit.id === selectedUnit?.id;
                      const refused = refusedBy.get(unit.id);
                      return (
                        <button
                          key={unit.id}
                          type="button"
                          disabled={reason !== null}
                          onClick={() => setSelectedUnitId(chosen ? null : unit.id)}
                          aria-pressed={chosen}
                          className={cn(
                            "flex w-full items-center gap-3 rounded-xl border px-3 py-2.5 text-left transition-colors",
                            chosen
                              ? "border-foreground bg-secondary"
                              : "border-border hover:bg-secondary/60",
                            reason !== null && "cursor-not-allowed opacity-55 hover:bg-transparent",
                          )}
                        >
                          <span
                            className={cn(
                              "flex size-5 items-center justify-center rounded-full border",
                              chosen
                                ? "border-foreground bg-foreground text-background"
                                : "border-border",
                            )}
                            aria-hidden
                          >
                            {chosen && <CircleCheck className="size-3.5" />}
                          </span>
                          <span className="min-w-0 flex-1">
                            <span className="block text-sm font-medium">{unit.id}</span>
                            <span className="block truncate text-xs text-muted-foreground">
                              {unit.displayName}
                            </span>
                            {refused && (
                              <span className="mt-0.5 block text-xs font-medium text-emergency-soft-foreground">
                                {refused === "DECLINED" ? "Declined" : "Did not respond to"} this
                                report before
                              </span>
                            )}
                          </span>
                          {reason ? (
                            <span className="text-xs text-muted-foreground">{reason}</span>
                          ) : (
                            <span className="inline-flex items-center gap-1.5 text-xs font-medium">
                              <Dot className="bg-status-available" /> Ready
                            </span>
                          )}
                        </button>
                      );
                    })}
                  </div>
                </div>

                <Button
                  variant="emergency"
                  size="xl"
                  className="w-full"
                  disabled={!selectedUnit || busy === "assign"}
                  onClick={assign}
                >
                  <Send aria-hidden />
                  {busy === "assign"
                    ? "Dispatching…"
                    : selectedUnit
                      ? `Dispatch ${selectedUnit.id}`
                      : readyUnits.length === 0
                        ? "No unit ready"
                        : "Select a unit"}
                </Button>
              </div>
            )}
          </Panel>
        </div>
      </div>

      <MissionsPanel
        assignments={data.assignments}
        incidents={data.incidents}
        loading={!data.loaded.assignments || !data.loaded.reports}
        now={now}
        busy={busy}
        onResolve={resolve}
      />
    </div>
  );
}

/** Dispatch attempts for one report; reloads whenever the active assignments change. */
function useReportAttempts(reportId: number | null, activeAssignments: Assignment[]): Assignment[] {
  const [state, setState] = useState<{ reportId: number; attempts: Assignment[] } | null>(null);
  useEffect(() => {
    if (reportId === null) return;
    let cancelled = false;
    getReportAssignments(reportId)
      .then((attempts) => {
        if (!cancelled) setState({ reportId, attempts });
      })
      .catch(() => {
        // Optional context only; the dispatch panel works without it.
      });
    return () => {
      cancelled = true;
    };
  }, [reportId, activeAssignments]);
  return state && state.reportId === reportId ? state.attempts : [];
}

function PreviousAttempts({ attempts, now }: { attempts: Assignment[]; now: number }) {
  if (attempts.length === 0) return null;
  return (
    <div className="rounded-xl border border-status-pending/40 bg-[color-mix(in_oklch,var(--status-pending)_8%,var(--background))] p-3.5">
      <p className="flex items-center gap-2 text-sm font-medium">
        <History className="size-4" aria-hidden />
        {attempts.length} earlier attempt{attempts.length === 1 ? "" : "s"} failed
      </p>
      <ul className="mt-2 space-y-1 text-xs text-muted-foreground">
        {attempts.map((attempt) => (
          <li key={attempt.id} className="flex justify-between gap-3">
            <span>
              <span className="font-medium text-foreground">{attempt.ambulanceId}</span>{" "}
              {attempt.status === "DECLINED" ? "declined" : "did not respond in time"}
              {attempt.assignedBy && <> · sent by {attempt.assignedBy}</>}
            </span>
            <span className="tabular shrink-0">{timeAgo(attempt.respondedAt ?? attempt.assignedAt, now)}</span>
          </li>
        ))}
      </ul>
      {attempts.length >= 2 && (
        <p className="mt-2 text-xs font-medium text-foreground">
          Several units have refused this report. Consider calling the reporter or escalating.
        </p>
      )}
    </div>
  );
}

function QueueItem({
  report,
  now,
  active,
  fresh,
  overdue,
  cancelling,
  onSelect,
  onCancel,
}: {
  report: PendingReport;
  now: number;
  active: boolean;
  fresh: boolean;
  overdue: boolean;
  cancelling: boolean;
  onSelect: () => void;
  onCancel: () => void;
}) {
  return (
    <li>
      <div
        className={cn(
          "group relative flex items-start gap-3 overflow-hidden rounded-xl p-3 transition-colors",
          active
            ? "bg-secondary ring-1 ring-foreground/15"
            : fresh
              ? "bg-emergency-soft/60 ring-1 ring-emergency/20 hover:bg-emergency-soft"
              : "hover:bg-secondary/60",
          overdue && !active && "opacity-80",
        )}
      >
        {fresh && <span className="absolute inset-y-0 left-0 w-1 bg-emergency" aria-hidden />}
        <button
          type="button"
          onClick={onSelect}
          className="flex min-w-0 flex-1 items-start gap-3 text-left"
          aria-pressed={active}
        >
          <EmergencyTypeIcon type={report.emergencyType} />
          <span className="min-w-0 flex-1">
            <span className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
              <span className="text-sm font-semibold">{humanize(report.emergencyType)}</span>
              <span className="font-mono text-xs text-muted-foreground">
                {reportReference(report.id)}
              </span>
              {fresh && (
                <span className="inline-flex items-center gap-1 rounded-full bg-emergency px-1.5 py-px text-[10px] font-semibold tracking-wide text-emergency-foreground uppercase">
                  <span className="relative flex size-1.5">
                    <span className="absolute inset-0 rounded-full bg-white animate-rl-ping" />
                    <span className="relative size-1.5 rounded-full bg-white" />
                  </span>
                  New
                </span>
              )}
              {TYPE_PRIORITY[report.emergencyType] === "critical" && (
                <span className="rounded-full bg-emergency-soft px-1.5 py-px text-[10px] font-semibold tracking-wide text-emergency-soft-foreground uppercase ring-1 ring-emergency/15">
                  Critical
                </span>
              )}
              {overdue && (
                <span className="rounded-full bg-secondary px-1.5 py-px text-[10px] font-semibold tracking-wide text-muted-foreground uppercase">
                  Overdue
                </span>
              )}
            </span>
            <span className="mt-0.5 flex items-center gap-1 text-sm text-muted-foreground">
              <MapPin className="size-3.5 shrink-0" aria-hidden />
              <span className="truncate">{report.locationText}</span>
            </span>
            {report.description && (
              <span className="mt-1 line-clamp-1 block text-xs text-muted-foreground">
                {report.description}
              </span>
            )}
          </span>
          <span
            className={cn(
              "tabular shrink-0 text-xs",
              fresh ? "font-medium text-emergency-soft-foreground" : "text-muted-foreground",
            )}
          >
            {timeAgo(report.reportedAt, now)}
          </span>
        </button>
        <Button
          variant="ghost"
          size="icon-sm"
          className="text-muted-foreground opacity-60 group-hover:opacity-100"
          title={`Cancel ${reportReference(report.id)}`}
          aria-label={`Cancel ${reportReference(report.id)}`}
          disabled={cancelling}
          onClick={onCancel}
        >
          <X />
        </Button>
      </div>
    </li>
  );
}

type MissionRow = {
  reportId: number;
  emergencyType: EmergencyType | null;
  location: string;
  assignment: Assignment | null;
};

function MissionsPanel({
  assignments,
  incidents,
  loading,
  now,
  busy,
  onResolve,
}: {
  assignments: Assignment[];
  incidents: PendingReport[];
  loading: boolean;
  now: number;
  busy: string | null;
  onResolve: (reportId: number) => void;
}) {
  // One row per report: an active assignment (awaiting crew / en route), or an
  // in-progress report whose mission is complete and ready to close.
  const rows = useMemo<MissionRow[]>(() => {
    const byReport = new Map<number, MissionRow>();
    for (const assignment of assignments) {
      byReport.set(assignment.reportId, {
        reportId: assignment.reportId,
        emergencyType: assignment.report?.emergencyType ?? null,
        location: assignment.report?.locationText ?? "—",
        assignment,
      });
    }
    for (const report of incidents) {
      if (!byReport.has(report.id)) {
        byReport.set(report.id, {
          reportId: report.id,
          emergencyType: report.emergencyType,
          location: report.locationText,
          assignment: null,
        });
      }
    }
    return [...byReport.values()];
  }, [assignments, incidents]);

  return (
    <Panel
      title="Active missions"
      description="Live progress of every dispatched unit. Close an incident once its mission is complete."
      bodyClassName="p-0"
    >
      {loading ? (
        <div className="space-y-2 p-5">
          {[0, 1].map((i) => (
            <Skeleton key={i} className="h-14" />
          ))}
        </div>
      ) : rows.length === 0 ? (
        <EmptyState icon={Radio} title="No active missions">
          Dispatched units and their progress will show here.
        </EmptyState>
      ) : (
        <ul className="divide-y">
          {rows.map((row) => {
            const assignment = row.assignment;
            const left =
              assignment?.status === "AWAITING_RESPONSE"
                ? secondsUntil(assignment.responseDeadline, now)
                : null;
            return (
              <li
                key={row.reportId}
                className="flex flex-col gap-3 px-5 py-4 sm:flex-row sm:items-center"
              >
                <div className="flex min-w-0 flex-1 items-center gap-3">
                  {row.emergencyType ? (
                    <EmergencyTypeIcon type={row.emergencyType} size="sm" />
                  ) : (
                    <span className="size-8" />
                  )}
                  <div className="min-w-0">
                    <p className="text-sm font-medium">
                      {row.emergencyType ? humanize(row.emergencyType) : "Report"}{" "}
                      <span className="font-mono text-xs font-normal text-muted-foreground">
                        {reportReference(row.reportId)}
                      </span>
                    </p>
                    <p className="truncate text-xs text-muted-foreground">{row.location}</p>
                  </div>
                </div>

                <div className="flex items-center gap-2 text-sm sm:w-40">
                  <AmbulanceIcon className="size-4 shrink-0 text-muted-foreground" aria-hidden />
                  <span className="min-w-0 leading-tight">
                    <span className="block font-medium">{assignment?.ambulanceId ?? "Mission done"}</span>
                    {assignment?.assignedBy && (
                      <span className="block truncate text-xs text-muted-foreground">
                        by {assignment.assignedBy}
                      </span>
                    )}
                  </span>
                </div>

                <div className="flex items-center gap-3 sm:w-72 sm:justify-end">
                  {assignment ? (
                    <>
                      {left !== null && (
                        <span
                          className={cn(
                            "tabular inline-flex items-center gap-1 text-xs font-medium",
                            left <= 20 ? "text-emergency" : "text-muted-foreground",
                          )}
                        >
                          <Timer className="size-3.5" aria-hidden />
                          {formatCountdown(left)}
                        </span>
                      )}
                      {assignment.status === "ACCEPTED" && assignment.respondedAt && (
                        <span className="text-xs text-muted-foreground">
                          accepted {timeAgo(assignment.respondedAt, now)}
                        </span>
                      )}
                      <StatusBadge status={assignment.status} />
                    </>
                  ) : (
                    <>
                      <StatusBadge status="COMPLETED" />
                      <Button
                        size="sm"
                        disabled={busy === `resolve-${row.reportId}`}
                        onClick={() => onResolve(row.reportId)}
                      >
                        {busy === `resolve-${row.reportId}` ? "Closing…" : "Resolve & close"}
                      </Button>
                    </>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </Panel>
  );
}
