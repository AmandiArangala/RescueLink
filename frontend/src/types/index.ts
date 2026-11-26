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

export type OperatorAmbulance = {
  id: string;
  vehicleNumber?: string;
  displayName?: string;
  status: AmbulanceStatus;
  reachable: boolean;
};

export type OperatorAssignment = {
  id: number;
  status: AssignmentStatus;
  assignedAt?: string;
  responseDeadline?: string;
  reportId?: number;
};

export type OperatorReport = {
  id: number;
  emergencyType: EmergencyType;
  locationText: string;
  description?: string;
  reporterPhone?: string;
  status: ReportStatus;
  reportedAt?: string;
};

export type OperatorCurrentResponse = {
  ambulance: OperatorAmbulance;
  assignment?: OperatorAssignment | null;
  report?: OperatorReport | null;
  currentAssignment?: OperatorAssignment | null;
  currentReport?: OperatorReport | null;
};

export type ActionResponse = {
  actionId: string;
  status: "WAITING_FOR_SIMULATOR";
};
export * from "./report";

