"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { AlertTriangle, CheckCircle2, Info, Radio, Siren, WifiOff, X } from "lucide-react";
import { subscribeStream, type StreamStatus } from "@/lib/events";
import { toNotification, type LiveNotification, type NotificationTone } from "@/lib/notifications";
import type { StaffRole } from "@/lib/session-token";
import { cn } from "@/lib/utils";

// Member 5 - live notification pop-ups for the dispatcher and operator dashboards.

const MAX_VISIBLE = 4;
const DISMISS_MS: Record<NotificationTone, number> = {
  critical: 12_000,
  warning: 9_000,
  success: 6_000,
  info: 6_000,
};

const TONE: Record<NotificationTone, { icon: typeof Info; bar: string; iconClass: string }> = {
  critical: { icon: Siren, bar: "bg-status-critical", iconClass: "text-status-critical" },
  warning: { icon: AlertTriangle, bar: "bg-status-pending", iconClass: "text-status-pending" },
  success: { icon: CheckCircle2, bar: "bg-status-available", iconClass: "text-status-available" },
  info: { icon: Info, bar: "bg-primary", iconClass: "text-primary" },
};

type Toast = LiveNotification & { id: number; at: Date };

let nextId = 1;

/**
 * Shows notifications for the signed-in role's live events (new reports,
 * accepted assignments, timeouts, delivery failures, unreachable units...)
 * and warns when the live connection drops.
 */
export function LiveNotifications({ stream, role }: { stream: string; role: StaffRole }) {
  const [toasts, setToasts] = useState<Toast[]>([]);
  const [status, setStatus] = useState<StreamStatus>("connecting");
  const wasDown = useRef(false);

  useEffect(() => {
    const push = (notification: LiveNotification) =>
      setToasts((current) =>
        [{ ...notification, id: nextId++, at: new Date() }, ...current].slice(0, MAX_VISIBLE),
      );

    return subscribeStream(stream, {
      onEvent: (data, eventName) => {
        const notification = toNotification(eventName, data, role);
        if (notification) push(notification);
      },
      onStatus: (next) => {
        setStatus(next);
        if (next === "reconnecting" || next === "offline") {
          wasDown.current = true;
        } else if (next === "live" && wasDown.current) {
          wasDown.current = false;
          push({ tone: "success", title: "Live updates restored", message: "The dashboard is up to date." });
        }
      },
    });
  }, [stream, role]);

  const dismiss = useCallback(
    (id: number) => setToasts((current) => current.filter((toast) => toast.id !== id)),
    [],
  );

  const connectionDown = status === "reconnecting" || status === "offline";

  return (
    <div
      aria-live="polite"
      aria-label="Live notifications"
      className="pointer-events-none fixed inset-x-4 bottom-4 z-50 flex flex-col items-end gap-2 sm:inset-x-auto sm:right-6 sm:bottom-6 sm:w-95"
    >
      {connectionDown && (
        <div className="pointer-events-auto flex w-full items-center gap-3 rounded-xl border bg-card px-4 py-3 text-sm shadow-lg ring-1 ring-foreground/5">
          {status === "offline" ? (
            <WifiOff className="size-4 shrink-0 text-status-critical" aria-hidden />
          ) : (
            <Radio className="size-4 shrink-0 animate-pulse text-status-pending" aria-hidden />
          )}
          <span className="text-muted-foreground">
            {status === "offline"
              ? "Live updates paused. Retrying shortly..."
              : "Reconnecting to live updates..."}
          </span>
        </div>
      )}

      {toasts.map((toast) => (
        <ToastCard key={toast.id} toast={toast} onDismiss={dismiss} />
      ))}
    </div>
  );
}

function ToastCard({ toast, onDismiss }: { toast: Toast; onDismiss: (id: number) => void }) {
  const tone = TONE[toast.tone];
  const Icon = tone.icon;
  const { id, tone: toneName } = toast;

  useEffect(() => {
    const timer = window.setTimeout(() => onDismiss(id), DISMISS_MS[toneName]);
    return () => window.clearTimeout(timer);
  }, [id, toneName, onDismiss]);

  return (
    <div
      role={toast.tone === "critical" ? "alert" : "status"}
      className="pointer-events-auto relative flex w-full gap-3 overflow-hidden rounded-xl border bg-card py-3 pr-3 pl-4 shadow-lg ring-1 ring-foreground/5 animate-in fade-in slide-in-from-bottom-2"
    >
      <span className={cn("absolute inset-y-0 left-0 w-1", tone.bar)} aria-hidden />
      <Icon className={cn("mt-0.5 size-4 shrink-0", tone.iconClass)} aria-hidden />
      <div className="min-w-0 flex-1">
        <div className="flex items-baseline justify-between gap-2">
          <p className="text-sm font-semibold">{toast.title}</p>
          <time className="shrink-0 text-xs text-muted-foreground tabular-nums" dateTime={toast.at.toISOString()}>
            {toast.at.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" })}
          </time>
        </div>
        {toast.message && <p className="mt-0.5 text-sm text-muted-foreground">{toast.message}</p>}
      </div>
      <button
        type="button"
        onClick={() => onDismiss(id)}
        className="flex size-6 shrink-0 items-center justify-center rounded-md text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
        aria-label="Dismiss notification"
      >
        <X className="size-3.5" />
      </button>
    </div>
  );
}
