// Shared TypeScript types. Values match docs/api-contract.md (section 9).

export type ReportStatus = "PENDING" | "ASSIGNED" | "IN_PROGRESS" | "RESOLVED" | "CANCELLED";

export type AssignmentStatus =
  | "AWAITING_RESPONSE"
  | "ACCEPTED"
  | "DECLINED"
  | "TIMED_OUT"
  | "COMPLETED";

export type AmbulanceStatus =
  | "AT_HOSPITAL"
  | "ASSIGNED"
  | "ON_EMERGENCY"
  | "RETURNING"
  | "OUT_OF_SERVICE";

export type EmergencyType = "CARDIAC" | "BREATHING" | "ACCIDENT" | "INJURY" | "STROKE" | "OTHER";

/** Reachability is separate from ambulance status (UDP heartbeat). */
export type Reachability = "REACHABLE" | "UNREACHABLE";

export type AnyStatus = ReportStatus | AssignmentStatus | AmbulanceStatus | Reachability;

export * from "./report";

