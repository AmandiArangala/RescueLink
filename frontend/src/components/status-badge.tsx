import { cn } from "@/lib/utils";
import type { AnyStatus } from "@/types";

type Tone = "available" | "pending" | "active" | "critical" | "offline";

/** One place that decides which color each status uses. Reuse it on every dashboard. */
const STATUS_STYLE: Record<AnyStatus, { label: string; tone: Tone }> = {
  // Ambulance
  AT_HOSPITAL: { label: "At hospital", tone: "available" },
  ASSIGNED: { label: "Assigned", tone: "pending" },
  ON_EMERGENCY: { label: "On emergency", tone: "active" },
  RETURNING: { label: "Returning", tone: "active" },
  OUT_OF_SERVICE: { label: "Out of service", tone: "offline" },
  // Reachability
  REACHABLE: { label: "Reachable", tone: "available" },
  UNREACHABLE: { label: "Unreachable", tone: "critical" },
  // Report
  PENDING: { label: "Pending", tone: "critical" },
  IN_PROGRESS: { label: "In progress", tone: "active" },
  RESOLVED: { label: "Resolved", tone: "available" },
  CANCELLED: { label: "Cancelled", tone: "offline" },
  // Assignment
  AWAITING_RESPONSE: { label: "Awaiting response", tone: "pending" },
  ACCEPTED: { label: "Accepted", tone: "active" },
  DECLINED: { label: "Declined", tone: "critical" },
  TIMED_OUT: { label: "Timed out", tone: "critical" },
  COMPLETED: { label: "Completed", tone: "available" },
};

const TONE_CLASS: Record<Tone, string> = {
  // Neutral pills; the dot carries the meaning. Only "critical" turns red.
  available: "bg-muted text-foreground ring-border",
  pending: "bg-muted text-foreground ring-border",
  active: "bg-muted text-foreground ring-border",
  critical: "bg-emergency-soft text-emergency-soft-foreground ring-status-critical/20",
  offline: "bg-muted text-muted-foreground ring-border",
};

const DOT_CLASS: Record<Tone, string> = {
  available: "bg-status-available",
  pending: "bg-status-pending",
  active: "bg-status-active",
  critical: "bg-status-critical",
  offline: "bg-status-offline",
};

export function StatusBadge({ status, className }: { status: AnyStatus; className?: string }) {
  const { label, tone } = STATUS_STYLE[status];
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ring-inset",
        TONE_CLASS[tone],
        className,
      )}
    >
      <span className={cn("size-1.5 rounded-full", DOT_CLASS[tone])} aria-hidden />
      {label}
    </span>
  );
}
