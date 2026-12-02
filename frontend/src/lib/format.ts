import type { EmergencyType } from "@/types";

/** "CARDIAC" -> "Cardiac", "OUT_OF_SERVICE" -> "Out of service". */
export function humanize(value: string | null | undefined): string {
  if (!value) return "";
  const text = value.replace(/_/g, " ").toLowerCase();
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** Public report reference, e.g. 7 -> "RPT-0007". */
export function reportReference(id: number): string {
  return `RPT-${String(id).padStart(4, "0")}`;
}

/** Short relative time: "just now", "45s ago", "3m ago", "2h ago", "4d ago". */
export function timeAgo(iso: string | null | undefined, now = Date.now()): string {
  if (!iso) return "never";
  const then = new Date(iso).getTime();
  if (Number.isNaN(then)) return "unknown";
  const seconds = Math.max(0, Math.round((now - then) / 1000));
  if (seconds < 5) return "just now";
  if (seconds < 60) return `${seconds}s ago`;
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `${minutes}m ago`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours}h ago`;
  return `${Math.floor(hours / 24)}d ago`;
}

/** Seconds left until a deadline, never negative; null without a deadline. */
export function secondsUntil(iso: string | null | undefined, now = Date.now()): number | null {
  if (!iso) return null;
  const then = new Date(iso).getTime();
  if (Number.isNaN(then)) return null;
  return Math.max(0, Math.ceil((then - now) / 1000));
}

/** Countdown text, e.g. 105 -> "1:45", 9 -> "0:09". */
export function formatCountdown(seconds: number): string {
  const safe = Math.max(0, Math.floor(seconds));
  return `${Math.floor(safe / 60)}:${String(safe % 60).padStart(2, "0")}`;
}

/** Local date and time, e.g. "3 Dec, 14:05:09". */
export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return "—";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "—";
  return date.toLocaleString([], {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
}

/** Clinical urgency used to order and color the dispatch queue. */
export const TYPE_PRIORITY: Record<EmergencyType, "critical" | "high" | "standard"> = {
  CARDIAC: "critical",
  STROKE: "critical",
  BREATHING: "critical",
  ACCIDENT: "high",
  INJURY: "high",
  OTHER: "standard",
};
