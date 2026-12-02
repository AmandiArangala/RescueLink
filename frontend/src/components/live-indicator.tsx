import type { StreamStatus } from "@/lib/events";
import { cn } from "@/lib/utils";

const COPY: Record<StreamStatus, { label: string; dot: string; ping: boolean }> = {
  live: { label: "Live", dot: "bg-status-available", ping: true },
  connecting: { label: "Connecting", dot: "bg-status-pending", ping: false },
  reconnecting: { label: "Reconnecting", dot: "bg-status-pending", ping: false },
  offline: { label: "Offline", dot: "bg-status-critical", ping: false },
};

/** One small pill for the live connection, shown in the console top bar. */
export function LiveIndicator({ status, className }: { status: StreamStatus; className?: string }) {
  const copy = COPY[status];
  return (
    <span
      className={cn(
        "inline-flex items-center gap-2 rounded-full border bg-background px-2.5 py-1 text-xs font-medium",
        status === "offline" ? "text-emergency-soft-foreground" : "text-foreground",
        className,
      )}
      title={
        status === "live"
          ? "Receiving live updates"
          : status === "offline"
            ? "Live updates paused; data refreshes every few seconds instead"
            : "Connecting to live updates"
      }
    >
      <Dot className={copy.dot} ping={copy.ping} />
      {copy.label}
    </span>
  );
}

/** A colored status dot, optionally with a soft pulsing ring. */
export function Dot({ className, ping = false }: { className?: string; ping?: boolean }) {
  return (
    <span className="relative inline-flex size-2 shrink-0" aria-hidden>
      {ping && <span className={cn("absolute inset-0 rounded-full animate-rl-ping", className)} />}
      <span className={cn("relative inline-flex size-2 rounded-full", className)} />
    </span>
  );
}
