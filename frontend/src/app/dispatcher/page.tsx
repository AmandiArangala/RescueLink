"use client";

import { useCallback, useEffect, useState } from "react";
import { FleetMonitoringPanel } from "@/components/fleet-monitoring-panel";
import { LiveNotifications } from "@/components/live-notifications";
import { SimulatorNetworkPanel } from "@/components/simulator-network-panel";
import { PageHeader } from "@/components/page-header";
import { StatusBadge } from "@/components/status-badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { cn } from "@/lib/utils";
import { subscribe } from "@/lib/events";
import {
  cancelReport,
  createAssignment,
  getAmbulances,
  getAssignments,
  getInProgressReports,
  getPendingReports,
  isAssignable,
  resolveReport,
  type Ambulance,
  type Assignment,
  type PendingReport,
} from "@/lib/dispatch";

const REFRESH_MS = 4000;
const DISPATCHER_STREAM = "/events?role=DISPATCHER";

export default function DispatcherPage() {
  const [reports, setReports] = useState<PendingReport[]>([]);
  const [ambulances, setAmbulances] = useState<Ambulance[]>([]);
  const [assignments, setAssignments] = useState<Assignment[]>([]);
  const [incidents, setIncidents] = useState<PendingReport[]>([]);

  const [selectedReportId, setSelectedReportId] = useState<number | null>(null);
  const [selectedAmbulanceId, setSelectedAmbulanceId] = useState<string | null>(null);

  const [loadError, setLoadError] = useState<string | null>(null);
  const [assigning, setAssigning] = useState(false);
  const [closingId, setClosingId] = useState<number | null>(null);
  const [actionMessage, setActionMessage] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);

  const refresh = useCallback(async () => {
    const [reportsResult, ambulancesResult, assignmentsResult, incidentsResult] =
      await Promise.allSettled([
        getPendingReports(),
        getAmbulances(),
        getAssignments(true),
        getInProgressReports(),
      ]);

    // Drop a selection the new data no longer offers, so it cannot silently
    // come back (e.g. when a declined report returns to PENDING later).
    if (reportsResult.status === "fulfilled") {
      const nextReports = reportsResult.value;
      setReports(nextReports);
      setSelectedReportId((id) =>
        id !== null && nextReports.some((report) => report.id === id) ? id : null,
      );
    }
    if (ambulancesResult.status === "fulfilled") {
      const nextAmbulances = ambulancesResult.value;
      setAmbulances(nextAmbulances);
      setSelectedAmbulanceId((id) =>
        id !== null &&
        nextAmbulances.some((ambulance) => ambulance.id === id && isAssignable(ambulance))
          ? id
          : null,
      );
    }
    if (assignmentsResult.status === "fulfilled") setAssignments(assignmentsResult.value);
    if (incidentsResult.status === "fulfilled") setIncidents(incidentsResult.value);

    const failed = [reportsResult, ambulancesResult, assignmentsResult, incidentsResult].some(
      (result) => result.status === "rejected",
    );
    setLoadError(
      failed ? "Some data could not be loaded. Is the backend running on port 8080?" : null,
    );
  }, []);

  // Close an incident (resolve a completed mission, or cancel a still-pending
  // report). Both hit Member 1's report API; the dashboard then reloads.
  async function closeReport(
    id: number,
    action: (id: number) => Promise<unknown>,
    doneLabel: string,
    failLabel: string,
  ) {
    setClosingId(id);
    setActionMessage(null);
    setActionError(null);
    try {
      await action(id);
      setActionMessage(`Report #${id} ${doneLabel}.`);
      await refresh();
    } catch (error) {
      setActionError(error instanceof Error ? error.message : failLabel);
    } finally {
      setClosingId(null);
    }
  }

  useEffect(() => {
    // Kick off the first load as a microtask so the fetch (and its setState)
    // runs after the effect commits rather than synchronously inside it.
    // The flag stops a queued first load from running after cleanup
    // (fast unmount, or StrictMode's double mount in development).
    let cancelled = false;
    queueMicrotask(() => {
      if (!cancelled) void refresh();
    });
    const interval = setInterval(() => void refresh(), REFRESH_MS);
    // Live updates (Member 5's SSE). Any event triggers a reload, and so does
    // reconnecting, to catch anything missed while the stream was down.
    const unsubscribe = subscribe(
      DISPATCHER_STREAM,
      () => void refresh(),
      () => void refresh(),
    );
    return () => {
      cancelled = true;
      clearInterval(interval);
      unsubscribe();
    };
  }, [refresh]);

  // A selection the latest data no longer offers is treated as "no selection".
  // Deriving this during render (instead of syncing with setState in an effect)
  // avoids cascading renders and keeps the UI consistent with every refresh.
  const activeReportId =
    selectedReportId !== null && reports.some((report) => report.id === selectedReportId)
      ? selectedReportId
      : null;
  const activeAmbulanceId =
    selectedAmbulanceId !== null &&
    ambulances.some((ambulance) => ambulance.id === selectedAmbulanceId && isAssignable(ambulance))
      ? selectedAmbulanceId
      : null;

  const canAssign = activeReportId !== null && activeAmbulanceId !== null && !assigning;

  async function handleAssign() {
    if (activeReportId === null || activeAmbulanceId === null) return;
    setAssigning(true);
    setActionMessage(null);
    setActionError(null);
    try {
      const assignment = await createAssignment(activeReportId, activeAmbulanceId);
      setActionMessage(
        `Assigned ${assignment.ambulanceId} to report #${assignment.reportId}. Awaiting operator response.`,
      );
      setSelectedReportId(null);
      setSelectedAmbulanceId(null);
      await refresh();
    } catch (error) {
      setActionError(error instanceof Error ? error.message : "Assignment failed");
    } finally {
      setAssigning(false);
    }
  }

  const assignableCount = ambulances.filter(isAssignable).length;

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <PageHeader
        title="Dispatcher dashboard"
        description="Pending reports, available ambulances and live assignment progress."
      />

      {loadError && (
        <p className="mt-6 rounded-lg border border-dashed bg-card px-4 py-3 text-sm text-muted-foreground">
          {loadError}
        </p>
      )}

      <div className="mt-8 grid gap-6 lg:grid-cols-2">
        {/* Pending reports */}
        <Card>
          <CardHeader>
            <CardTitle>Pending reports</CardTitle>
            <CardDescription>
              {reports.length} waiting for dispatch. Select one to assign.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-2">
            {reports.length === 0 && (
              <p className="py-6 text-center text-sm text-muted-foreground">No pending reports.</p>
            )}
            {reports.map((report) => (
              <div
                key={report.id}
                className={cn(
                  "flex items-start justify-between gap-2 rounded-lg border p-3 transition-colors",
                  activeReportId === report.id ? "border-primary bg-muted" : "border-border",
                )}
              >
                <button
                  type="button"
                  onClick={() => setSelectedReportId(report.id)}
                  className="flex flex-1 items-start justify-between gap-3 text-left"
                >
                  <div>
                    <p className="text-sm font-medium">
                      #{report.id} · {report.emergencyType}
                    </p>
                    <p className="text-sm text-muted-foreground">{report.locationText}</p>
                  </div>
                  <StatusBadge status={report.status} />
                </button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => void closeReport(report.id, cancelReport, "cancelled", "Cancel failed")}
                  disabled={closingId === report.id}
                >
                  {closingId === report.id ? "Cancelling…" : "Cancel"}
                </Button>
              </div>
            ))}
          </CardContent>
        </Card>

        {/* Ambulance fleet */}
        <Card>
          <CardHeader>
            <CardTitle>Ambulance fleet</CardTitle>
            <CardDescription>
              {assignableCount} reachable and idle at the hospital.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-2">
            {ambulances.length === 0 && (
              <p className="py-6 text-center text-sm text-muted-foreground">
                No ambulances available yet.
              </p>
            )}
            {ambulances.map((ambulance) => {
              const assignable = isAssignable(ambulance);
              return (
                <button
                  key={ambulance.id}
                  type="button"
                  disabled={!assignable}
                  onClick={() => setSelectedAmbulanceId(ambulance.id)}
                  className={cn(
                    "flex w-full items-center justify-between gap-3 rounded-lg border p-3 text-left transition-colors",
                    !assignable && "cursor-not-allowed opacity-60",
                    activeAmbulanceId === ambulance.id
                      ? "border-primary bg-muted"
                      : "border-border hover:bg-muted/50",
                  )}
                >
                  <div>
                    <p className="text-sm font-medium">{ambulance.displayName}</p>
                    <p className="text-sm text-muted-foreground">{ambulance.id}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusBadge status={ambulance.reachable ? "REACHABLE" : "UNREACHABLE"} />
                    <StatusBadge status={ambulance.status} />
                  </div>
                </button>
              );
            })}
          </CardContent>
        </Card>
      </div>

      {/* Assign action */}
      <div className="mt-6 flex flex-col gap-3 rounded-xl border bg-card p-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="text-sm text-muted-foreground">
          {activeReportId !== null && activeAmbulanceId !== null ? (
            <span>
              Assign <span className="font-medium text-foreground">{activeAmbulanceId}</span> to
              report <span className="font-medium text-foreground">#{activeReportId}</span>.
            </span>
          ) : (
            <span>Select a pending report and a reachable ambulance to dispatch.</span>
          )}
        </div>
        <Button onClick={() => void handleAssign()} disabled={!canAssign}>
          {assigning ? "Assigning…" : "Assign ambulance"}
        </Button>
      </div>

      {actionMessage && <p className="mt-3 text-sm text-status-available">{actionMessage}</p>}
      {actionError && <p className="mt-3 text-sm text-emergency-soft-foreground">{actionError}</p>}

      {/* Active assignments */}
      <Card className="mt-8">
        <CardHeader>
          <CardTitle>Active assignments</CardTitle>
          <CardDescription>Assignments awaiting or holding an operator response.</CardDescription>
        </CardHeader>
        <CardContent className="space-y-2">
          {assignments.length === 0 && (
            <p className="py-6 text-center text-sm text-muted-foreground">No active assignments.</p>
          )}
          {assignments.map((assignment) => (
            <div
              key={assignment.id}
              className="flex items-center justify-between gap-3 rounded-lg border border-border p-3"
            >
              <div>
                <p className="text-sm font-medium">
                  {assignment.ambulance?.displayName ?? assignment.ambulanceId} → report #
                  {assignment.reportId}
                </p>
                <p className="text-sm text-muted-foreground">
                  {assignment.report?.locationText ?? "—"}
                </p>
              </div>
              <StatusBadge status={assignment.status} />
            </div>
          ))}
        </CardContent>
      </Card>

      {/* Active incidents - the dispatcher closes them once the mission is done */}
      <Card className="mt-8">
        <CardHeader>
          <CardTitle>Active incidents</CardTitle>
          <CardDescription>
            Reports in progress. Resolve to close the incident once the mission is complete.
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-2">
          {incidents.length === 0 && (
            <p className="py-6 text-center text-sm text-muted-foreground">
              No incidents in progress.
            </p>
          )}
          {incidents.map((report) => (
            <div
              key={report.id}
              className="flex items-center justify-between gap-3 rounded-lg border border-border p-3"
            >
              <div>
                <p className="text-sm font-medium">
                  #{report.id} · {report.emergencyType}
                </p>
                <p className="text-sm text-muted-foreground">{report.locationText}</p>
              </div>
              <div className="flex items-center gap-2">
                <StatusBadge status={report.status} />
                <Button
                  size="sm"
                  onClick={() =>
                    void closeReport(report.id, resolveReport, "resolved and closed", "Resolve failed")
                  }
                  disabled={closingId === report.id}
                >
                  {closingId === report.id ? "Resolving…" : "Resolve & close"}
                </Button>
              </div>
            </div>
          ))}
        </CardContent>
      </Card>

      <FleetMonitoringPanel className="mt-8" />
      <SimulatorNetworkPanel className="mt-8" />
      <LiveNotifications stream={DISPATCHER_STREAM} role="DISPATCHER" />
    </div>
  );
}
