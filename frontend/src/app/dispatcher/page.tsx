"use client";

import { useMemo, useState } from "react";
import {
  Ambulance as AmbulanceIcon,
  CircleCheck,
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
  isAssignable,
  resolveReport,
  type Ambulance,
  type Assignment,
  type PendingReport,
} from "@/lib/dispatch";
import { humanize, reportReference, secondsUntil, timeAgo, TYPE_PRIORITY } from "@/lib/format";
import { useNow } from "@/lib/hooks";
import { cn } from "@/lib/utils";
import type { EmergencyType } from "@/types";

const PRIORITY_RANK = { critical: 0, high: 1, standard: 2 } as const;

/** Critical types first, then the longest-waiting report. */
function queueOrder(a: PendingReport, b: PendingReport): number {
  const rank =
    PRIORITY_RANK[TYPE_PRIORITY[a.emergencyType] ?? "standard"] -
    PRIORITY_RANK[TYPE_PRIORITY[b.emergencyType] ?? "standard"];
  if (rank !== 0) return rank;
  return new Date(a.reportedAt).getTime() - new Date(b.reportedAt).getTime();
}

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
          title="Incoming reports"
          description="Critical emergencies first, then the longest wait."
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
            <ul className="space-y-1">
              {queue.map((report) => {
                const active = report.id === selectedReport?.id;
                return (
                  <li key={report.id}>
                    <div
                      className={cn(
                        "group flex items-start gap-3 rounded-xl p-3 transition-colors",
                        active ? "bg-secondary ring-1 ring-foreground/15" : "hover:bg-secondary/60",
                      )}
                    >
                      <button
                        type="button"
                        onClick={() => setSelectedReportId(active ? null : report.id)}
                        className="flex min-w-0 flex-1 items-start gap-3 text-left"
                        aria-pressed={active}
                      >
                        <EmergencyTypeIcon type={report.emergencyType} />
                        <span className="min-w-0 flex-1">
                          <span className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
                            <span className="text-sm font-semibold">
                              {humanize(report.emergencyType)}
                            </span>
                            <span className="font-mono text-xs text-muted-foreground">
                              {reportReference(report.id)}
                            </span>
                            {TYPE_PRIORITY[report.emergencyType] === "critical" && (
                              <span className="rounded-full bg-emergency-soft px-1.5 py-px text-[10px] font-semibold tracking-wide text-emergency-soft-foreground uppercase">
                                Critical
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
                        <span className="tabular shrink-0 text-xs text-muted-foreground">
                          {timeAgo(report.reportedAt, now)}
                        </span>
                      </button>
                      <Button
                        variant="ghost"
                        size="icon-sm"
                        className="text-muted-foreground opacity-60 group-hover:opacity-100"
                        title={`Cancel ${reportReference(report.id)}`}
                        aria-label={`Cancel ${reportReference(report.id)}`}
                        disabled={busy === `cancel-${report.id}`}
                        onClick={() => cancel(report)}
                      >
                        <X />
                      </Button>
                    </div>
                  </li>
                );
              })}
            </ul>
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

                <div>
                  <p className="mb-2 text-xs font-semibold tracking-wider text-muted-foreground uppercase">
                    Choose a unit
                  </p>
                  <div className="space-y-1.5">
                    {data.ambulances.map((unit) => {
                      const reason = unavailableReason(unit);
                      const chosen = unit.id === selectedUnit?.id;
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
                  <AmbulanceIcon className="size-4 text-muted-foreground" aria-hidden />
                  <span className="font-medium">{assignment?.ambulanceId ?? "Mission done"}</span>
                </div>

                <div className="flex items-center gap-3 sm:w-72 sm:justify-end">
                  {assignment ? (
                    <>
                      {left !== null && (
                        <span
                          className={cn(
                            "tabular inline-flex items-center gap-1 text-xs font-medium",
                            left <= 10 ? "text-emergency" : "text-muted-foreground",
                          )}
                        >
                          <Timer className="size-3.5" aria-hidden />
                          0:{String(left).padStart(2, "0")}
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
