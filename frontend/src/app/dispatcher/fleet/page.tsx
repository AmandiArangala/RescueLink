"use client";

import { useEffect, useState } from "react";
import { Ambulance as AmbulanceIcon, History, Power, PowerOff, Truck, X } from "lucide-react";
import { useDispatcherData } from "@/components/dispatcher/dispatcher-data";
import { Dot } from "@/components/live-indicator";
import { EmptyState, Notice, Panel, Skeleton, UpdatedLabel } from "@/components/staff/console-ui";
import { StatusBadge } from "@/components/status-badge";
import { Button } from "@/components/ui/button";
import { type Ambulance } from "@/lib/dispatch";
import { subscribeStream } from "@/lib/events";
import {
  getAmbulanceHistory,
  markAmbulanceOutOfService,
  returnAmbulanceToService,
  type StatusHistoryEntry,
} from "@/lib/fleet";
import { formatDateTime, humanize, timeAgo } from "@/lib/format";
import { useNow } from "@/lib/hooks";
import { DISPATCHER_STREAM } from "@/lib/streams";
import { cn } from "@/lib/utils";

// Member 4 - fleet health (UDP heartbeats), availability controls and status history.

const HEARTBEAT_STALE_S = 15;

export default function FleetPage() {
  const data = useDispatcherData();
  const now = useNow(1000);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [notice, setNotice] = useState<{ tone: "success" | "error"; text: string } | null>(null);
  const [historyId, setHistoryId] = useState<string | null>(null);

  async function changeAvailability(unit: Ambulance, action: "out" | "back") {
    setBusyId(unit.id);
    setNotice(null);
    try {
      const updated =
        action === "out"
          ? await markAmbulanceOutOfService(unit.id)
          : await returnAmbulanceToService(unit.id);
      await data.reload.fleet();
      setNotice({ tone: "success", text: `${updated.id} is now ${humanize(updated.status).toLowerCase()}.` });
    } catch (error) {
      setNotice({
        tone: "error",
        text: error instanceof Error ? error.message : "Could not update the ambulance.",
      });
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div className="mx-auto max-w-7xl space-y-6 px-4 py-6 sm:px-6 sm:py-8">
      <div className="flex flex-col gap-1 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Fleet</h1>
          <p className="text-sm text-muted-foreground">
            Heartbeat health, availability and status history for every unit.
          </p>
        </div>
        <UpdatedLabel updatedAt={data.updatedAt} now={now} />
      </div>

      {notice && <Notice tone={notice.tone}>{notice.text}</Notice>}

      {!data.loaded.fleet ? (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {[0, 1, 2].map((i) => (
            <Skeleton key={i} className="h-56 rounded-2xl" />
          ))}
        </div>
      ) : data.ambulances.length === 0 ? (
        <Panel>
          <EmptyState icon={Truck} title="No ambulances registered" />
        </Panel>
      ) : (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {data.ambulances.map((unit) => {
            const beatAge = unit.lastHeartbeatAt
              ? Math.max(0, Math.round((now - new Date(unit.lastHeartbeatAt).getTime()) / 1000))
              : null;
            const stale = beatAge === null || beatAge > HEARTBEAT_STALE_S;
            return (
              <article
                key={unit.id}
                className={cn(
                  "flex flex-col rounded-2xl bg-background p-5 shadow-xs ring-1 transition-shadow",
                  unit.reachable ? "ring-border" : "ring-emergency/30",
                  historyId === unit.id && "ring-2 ring-foreground/30",
                )}
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-center gap-3">
                    <span
                      className={cn(
                        "flex size-11 items-center justify-center rounded-xl",
                        unit.reachable ? "bg-secondary" : "bg-emergency-soft text-emergency-soft-foreground",
                      )}
                    >
                      <AmbulanceIcon className="size-5" aria-hidden />
                    </span>
                    <div>
                      <p className="font-semibold tracking-tight">{unit.id}</p>
                      <p className="text-xs text-muted-foreground">
                        {unit.displayName}
                        {unit.vehicleNumber ? ` · ${unit.vehicleNumber}` : ""}
                      </p>
                    </div>
                  </div>
                  <StatusBadge status={unit.status} />
                </div>

                <dl className="mt-5 grid grid-cols-2 gap-3 rounded-xl bg-secondary/60 p-3 text-sm">
                  <div>
                    <dt className="text-xs text-muted-foreground">Connection</dt>
                    <dd className="mt-1 flex items-center gap-1.5 font-medium">
                      <Dot
                        className={unit.reachable ? "bg-status-available" : "bg-status-critical"}
                        ping={unit.reachable}
                      />
                      {unit.reachable ? "Reachable" : "Unreachable"}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-muted-foreground">Last heartbeat</dt>
                    <dd
                      className={cn(
                        "tabular mt-1 font-medium",
                        stale && "text-emergency-soft-foreground",
                      )}
                      title={formatDateTime(unit.lastHeartbeatAt)}
                    >
                      {timeAgo(unit.lastHeartbeatAt, now)}
                    </dd>
                  </div>
                </dl>

                {!unit.reachable && (
                  <p className="mt-3 text-xs text-emergency-soft-foreground">
                    No heartbeat for over {HEARTBEAT_STALE_S}s. Not dispatchable until it reconnects.
                  </p>
                )}

                <div className="mt-auto flex flex-wrap gap-2 pt-5">
                  {unit.status === "OUT_OF_SERVICE" ? (
                    <Button
                      variant="secondary"
                      size="sm"
                      disabled={busyId === unit.id}
                      onClick={() => void changeAvailability(unit, "back")}
                    >
                      <Power /> Return to service
                    </Button>
                  ) : (
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={busyId === unit.id || unit.status !== "AT_HOSPITAL"}
                      title={unit.status !== "AT_HOSPITAL" ? "Only a unit at the hospital can be taken out of service" : undefined}
                      onClick={() => void changeAvailability(unit, "out")}
                    >
                      <PowerOff /> Out of service
                    </Button>
                  )}
                  <Button
                    variant={historyId === unit.id ? "default" : "ghost"}
                    size="sm"
                    onClick={() => setHistoryId(historyId === unit.id ? null : unit.id)}
                  >
                    <History /> History
                  </Button>
                </div>
              </article>
            );
          })}
        </div>
      )}

      {historyId && (
        <HistoryPanel key={historyId} ambulanceId={historyId} onClose={() => setHistoryId(null)} />
      )}
    </div>
  );
}

function HistoryPanel({ ambulanceId, onClose }: { ambulanceId: string; onClose: () => void }) {
  const [entries, setEntries] = useState<StatusHistoryEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const load = () =>
      getAmbulanceHistory(ambulanceId, 50)
        .then((next) => {
          if (!active) return;
          setEntries(next);
          setError(null);
        })
        .catch((caught: unknown) => {
          if (active) setError(caught instanceof Error ? caught.message : "Could not load history.");
        });
    queueMicrotask(() => void load());
    // Refresh when this unit's status changes.
    const unsubscribe = subscribeStream(DISPATCHER_STREAM, {
      onEvent: (payload, eventName) => {
        if (eventName === "ambulance.updated" && (payload as { id?: string })?.id === ambulanceId) {
          void load();
        }
      },
    });
    return () => {
      active = false;
      unsubscribe();
    };
  }, [ambulanceId]);

  return (
    <Panel
      title={`Status history · ${ambulanceId}`}
      description="The 50 most recent status changes."
      action={
        <Button variant="ghost" size="icon-sm" onClick={onClose} aria-label="Close history">
          <X />
        </Button>
      }
      bodyClassName="p-0"
    >
      {error ? (
        <p className="p-5 text-sm text-emergency-soft-foreground">{error}</p>
      ) : entries === null ? (
        <div className="space-y-2 p-5">
          {[0, 1, 2].map((i) => (
            <Skeleton key={i} className="h-10" />
          ))}
        </div>
      ) : entries.length === 0 ? (
        <EmptyState icon={History} title="No status changes recorded yet" />
      ) : (
        <ol className="divide-y">
          {entries.map((entry) => (
            <li
              key={entry.id}
              className="flex flex-col gap-2 px-5 py-3 text-sm sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="flex flex-wrap items-center gap-2">
                <StatusBadge status={entry.oldStatus} />
                <span className="text-muted-foreground" aria-label="to">
                  →
                </span>
                <StatusBadge status={entry.newStatus} />
                {entry.assignmentId !== null && (
                  <span className="text-xs text-muted-foreground">Assignment #{entry.assignmentId}</span>
                )}
              </div>
              <time className="tabular text-xs text-muted-foreground" dateTime={entry.changedAt}>
                {formatDateTime(entry.changedAt)}
              </time>
            </li>
          ))}
        </ol>
      )}
    </Panel>
  );
}
