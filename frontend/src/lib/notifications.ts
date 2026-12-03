import type { LiveEventName } from "@/lib/events";
import type { StaffRole } from "@/lib/session-token";

// Member 5 - which live events become on-screen notifications, and how they read.

export type NotificationTone = "critical" | "warning" | "success" | "info";

export type LiveNotification = {
  tone: NotificationTone;
  title: string;
  message: string;
};

type Payload = Record<string, unknown>;

const text = (value: unknown): string | undefined =>
  typeof value === "string" && value.trim() ? value : undefined;

const label = (value: unknown): string =>
  (text(value) ?? "").replace(/_/g, " ").toLowerCase().replace(/^\w/, (c) => c.toUpperCase());

/** Alert codes from the backend (dispatcher: `code`; operator: `error`). */
const ALERTS: Record<string, { tone: NotificationTone; title: string }> = {
  ASSIGNMENT_DELIVERED: { tone: "success", title: "Assignment delivered" },
  ASSIGNMENT_DECLINED: { tone: "warning", title: "Assignment declined" },
  ASSIGNMENT_TIMED_OUT: { tone: "warning", title: "No response in 30 seconds" },
  DELIVERY_FAILED: { tone: "critical", title: "Assignment not delivered" },
  AMBULANCE_UNREACHABLE: { tone: "critical", title: "Ambulance unreachable" },
  SIMULATOR_CONFIRMATION_TIMEOUT: { tone: "warning", title: "Ambulance did not confirm" },
  SIMULATOR_REJECTED: { tone: "critical", title: "Ambulance rejected the action" },
  OPERATOR_ACTION_FAILED: { tone: "critical", title: "Action could not be saved" },
};

function fromAlert(data: Payload): LiveNotification {
  const code = text(data.code) ?? text(data.error) ?? "ALERT";
  const known = ALERTS[code];
  return {
    tone: known?.tone ?? "warning",
    title: known?.title ?? label(code),
    message: text(data.message) ?? "",
  };
}

/**
 * The notification for one SSE event, or null when the event is only a
 * data refresh (the dashboards already reload on every event).
 */
export function toNotification(
  eventName: LiveEventName | "message",
  data: unknown,
  role: StaffRole,
): LiveNotification | null {
  if (!data || typeof data !== "object") return null;
  const payload = data as Payload;

  if (eventName === "alert") return fromAlert(payload);

  if (role === "DISPATCHER") {
    if (eventName === "report.created") {
      const where = text(payload.locationText);
      return {
        tone: "critical",
        title: "New emergency report",
        message: `#${payload.id} · ${label(payload.emergencyType)}${where ? ` at ${where}` : ""}`,
      };
    }
    if (eventName === "assignment.updated") {
      // Declines and timeouts arrive as alerts; announce only good news here.
      if (payload.status === "ACCEPTED") {
        return {
          tone: "success",
          title: "Assignment accepted",
          message: `${payload.ambulanceId} is responding to report #${payload.reportId}`,
        };
      }
      if (payload.status === "COMPLETED") {
        return {
          tone: "success",
          title: "Mission completed",
          message: `${payload.ambulanceId} completed report #${payload.reportId}`,
        };
      }
    }
    return null;
  }

  // OPERATOR
  if (eventName === "assignment.updated") {
    if (payload.status === "AWAITING_RESPONSE") {
      return {
        tone: "critical",
        title: "New emergency assignment",
        message: "Review it and accept or decline within 30 seconds.",
      };
    }
    if (payload.status === "TIMED_OUT") {
      return {
        tone: "warning",
        title: "Assignment timed out",
        message: "No response was sent in time; the dispatcher has been told.",
      };
    }
  }
  return null;
}
