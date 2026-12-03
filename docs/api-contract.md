# RescueLink API Contract

Hospital Ambulance Emergency Dispatch System. Agreed contract, 16 November 2026.

## 1. Basics

| Setting           | Value                                                                  |
| ----------------- | ---------------------------------------------------------------------- |
| Base URL          | `http://localhost:8080/api`                                            |
| Format            | JSON. Timestamps are UTC ISO 8601                                      |
| Dispatcher access | Header `X-Role: DISPATCHER`                                            |
| Operator access   | Headers `X-Role: OPERATOR` and `X-Ambulance-Id: AMB-01`                |
| Public reporting  | No role header required                                                |
| Note              | Role headers are for demo separation only, not real authentication.    |

## 2. Emergency reports (Member 1)

| Method | Endpoint                   | Description                                                   |
| ------ | -------------------------- | ------------------------------------------------------------- |
| GET    | `/reports/form-options`    | Emergency types and predefined locations                      |
| POST   | `/reports`                 | Public user submits a report                                  |
| GET    | `/reports?status=PENDING`  | Dispatcher lists reports; status filter optional              |
| GET    | `/reports/{id}`            | Dispatcher views one report                                   |
| POST   | `/reports/{id}/resolve`    | Resolve an `IN_PROGRESS` report after its assignment is `COMPLETED` |
| POST   | `/reports/{id}/cancel`     | Cancel a `PENDING` report                                     |
| GET    | `/reports/track/{token}`   | Public: live status of one report by its tracking token       |
| POST   | `/reports/track/lookup`    | Public: find a report by reference + phone; returns its tracking token |

**POST /reports**

```json
{
  "emergencyType": "ACCIDENT",
  "locationText": "Main Gate, Galle Road",
  "description": "Two-vehicle collision",
  "reporterPhone": "+94771234567"
}
```

Returns `201 Created` with the report (status `PENDING`) and its secret `trackingToken`. Emits SSE `report.created`.

Public writes are limited per client address (`rescuelink.reports.max-per-client`, default 10 per `rescuelink.reports.rate-window` = 10 minutes, counted separately for `POST /reports` and the lookup). Over the limit: `429 TOO_MANY_REPORTS` / `TOO_MANY_LOOKUPS` with `Retry-After`.

**POST /reports/track/lookup**

```json
{ "reference": "RPT-0071", "phone": "077 123 4567" }
```

Returns `200 { "reference": "RPT-0071", "trackingToken": "..." }` when both match (phone formats such as `+94 77...`, `0094...` and `077...` are treated as equal). A wrong phone and an unknown reference both return the same `404`.

## 3. Ambulance assignments (Member 2)

| Method | Endpoint                     | Description                                                    |
| ------ | ---------------------------- | -------------------------------------------------------------- |
| POST   | `/assignments`               | Reserve a reachable `AT_HOSPITAL` ambulance for a `PENDING` report |
| GET    | `/assignments?active=true`   | List assignments; active filter optional                       |
| GET    | `/assignments/{id}`          | View one assignment                                            |
| GET    | `/reports/{id}/assignments`  | Assignment history for one report                              |

**POST /assignments**

```json
{ "reportId": 12, "ambulanceId": "AMB-02" }
```

Returns `201 Created` with status `AWAITING_RESPONSE` and `assignedBy` (the signed-in dispatcher's username, kept as an audit trail). Reservation uses a conditional update in one transaction to prevent double assignment:

```sql
UPDATE ambulances SET status = 'ASSIGNED'
WHERE id = ? AND status = 'AT_HOSPITAL' AND reachable = true;
-- continue only if exactly 1 row changed; create assignment + set report ASSIGNED in the same transaction
```

TLS delivery runs after the transaction commits. The response deadline is 2 minutes (`rescuelink.assignment.response-timeout-seconds`, default 120).

## 4. Ambulance operator (Member 3)

| Method | Endpoint                            | Description                                              |
| ------ | ----------------------------------- | -------------------------------------------------------- |
| GET    | `/operator/{ambulanceId}/current`   | Ambulance, current assignment and report                 |
| POST   | `/operator/{ambulanceId}/decision`  | Accept or decline an assignment                          |
| POST   | `/operator/{ambulanceId}/status`    | Complete mission, return to hospital, or request Out of Service |

```http
POST /operator/AMB-02/decision
{ "assignmentId": 7, "decision": "ACCEPT" }      // or "DECLINE"

POST /operator/AMB-02/status
{ "action": "MISSION_COMPLETED" }
```

Allowed status actions:

| Action              | Allowed from                    |
| ------------------- | ------------------------------- |
| `MISSION_COMPLETED` | `ON_EMERGENCY`                  |
| `AT_HOSPITAL`       | `RETURNING`, `OUT_OF_SERVICE`   |
| `OUT_OF_SERVICE`    | `AT_HOSPITAL`                   |

Both POST actions return `202 Accepted` with `actionId` and `WAITING_FOR_SIMULATOR`. The database changes **only after the simulator confirms over TCP**. If there is no confirmation within 5 seconds, nothing changes.

## 5. Ambulance fleet (Member 4)

| Method | Endpoint                               | Description                                          |
| ------ | -------------------------------------- | ---------------------------------------------------- |
| GET    | `/ambulances`                          | List ambulances and reachability                     |
| GET    | `/ambulances/{id}`                     | Get one ambulance                                    |
| GET    | `/ambulances/{id}/history?limit=50`    | Status history (`limit` optional)                    |
| POST   | `/ambulances/{id}/out-of-service`      | Dispatcher removes an idle ambulance from service    |
| POST   | `/ambulances/{id}/return-to-service`   | Dispatcher returns an out-of-service ambulance to `AT_HOSPITAL` |

Only the UDP heartbeat monitor changes `reachable`. No REST endpoint sets it.

## 6. Live updates: SSE (Member 5)

```
GET /api/events?role=DISPATCHER
GET /api/events?role=OPERATOR&ambulanceId=AMB-02
Content-Type: text/event-stream
```

| Event                | Meaning                                              |
| -------------------- | ---------------------------------------------------- |
| `report.created`     | New emergency report                                 |
| `report.updated`     | Report status changed                                |
| `assignment.updated` | Assignment status changed                            |
| `ambulance.updated`  | Ambulance status or reachability changed             |
| `alert`              | Timeout, decline, unreachable or delivery failure    |

EventSource cannot send headers, so the stream is opened with `?access_token=<stream token>`: a 60-second token from `POST /auth/stream-token` (signed-in users). The login token is never accepted in a URL, and a stream token is refused on every other endpoint.

The server sends a keep-alive every 15 seconds. After reconnecting, the frontend reloads current data through REST.

## 7. Simulator networking (not browser APIs)

| Concept / owner                     | Port | Purpose |
| ----------------------------------- | ---- | ------- |
| NIO TCP: server M1, client M3       | 9001 | `HELLO` registration; `DELIVERED` and `CONFIRM` ACKs; `APPLY_DECISION` / `APPLY_STATUS` commands. Framing: 4-byte length prefix + UTF-8 JSON |
| TLS: M2                             | 9443 | Encrypted assignment details sent to the simulator. The simulator acknowledges on TCP |
| UDP: M4                             | 9002 | Heartbeat every 5 s: `HB\|AMB-02\|42\|1794846600000` (id, sequence, epoch ms). No heartbeat for more than 15 s means Unreachable |
| ExecutorService + InetAddress: M5   | -    | Concurrent TLS delivery/retry jobs, 2 min assignment timer, 5 s confirmation timer, endpoint resolution |

TLS code lives in `com.rescuelink.tls`. Ports are configured in `backend/src/main/resources/application.properties` (`rescuelink.*`).

## 8. Main assignment flow

1. Public submits a report (`PENDING`).
2. Dispatcher assigns a reachable ambulance (report `ASSIGNED`, ambulance `ASSIGNED`).
3. Backend sends the assignment over TLS; simulator sends `DELIVERED` over TCP.
4. Operator accepts or declines through REST.
5. Backend forwards the decision over TCP; simulator sends `CONFIRM`.
6. Neon PostgreSQL is updated and SSE notifies dashboards.
7. If declined or no response in 2 minutes, the report returns to `PENDING`.
8. Operator requests `MISSION_COMPLETED`, then the ambulance goes `RETURNING` → `AT_HOSPITAL`. Dispatcher marks the report `RESOLVED`.

Late or duplicate confirmations are ignored using assignment ID and state checks.

## 9. Status values

| Model          | Values                                                               |
| -------------- | -------------------------------------------------------------------- |
| Report         | `PENDING`, `ASSIGNED`, `IN_PROGRESS`, `RESOLVED`, `CANCELLED`        |
| Assignment     | `AWAITING_RESPONSE`, `ACCEPTED`, `DECLINED`, `TIMED_OUT`, `COMPLETED`|
| Ambulance      | `AT_HOSPITAL`, `ASSIGNED`, `ON_EMERGENCY`, `RETURNING`, `OUT_OF_SERVICE` (reachability tracked separately) |
| Emergency type | `CARDIAC`, `BREATHING`, `ACCIDENT`, `INJURY`, `STROKE`, `OTHER`      |

## 10. Database tables (Neon PostgreSQL)

| Table               | Key fields |
| ------------------- | ---------- |
| `ambulances`        | id, vehicle_number, display_name, status, reachable, last_heartbeat_at, updated_at |
| `emergency_reports` | id, emergency_type, location_text, description, reporter_phone, status, reported_at |
| `assignments`       | id, report_id, ambulance_id, status, assigned_at, response_deadline, responded_at |
| `status_history`    | id, ambulance_id, assignment_id (nullable), old_status, new_status, changed_at |

## 11. HTTP responses and errors

| Code              | Meaning |
| ----------------- | ------- |
| 200 / 201 / 202   | Success / created / accepted, waiting for simulator confirmation |
| 400               | `VALIDATION_FAILED` |
| 403               | `FORBIDDEN_ROLE` |
| 404               | `NOT_FOUND` |
| 409               | `INVALID_STATE`, `REPORT_NOT_PENDING`, `AMBULANCE_NOT_AVAILABLE`, `RESPONSE_DEADLINE_PASSED` |
| 503               | `SIMULATOR_NOT_CONNECTED` |
| 500               | `INTERNAL_ERROR` |

Error body:

```json
{ "error": "INVALID_STATE", "message": "...", "details": [], "timestamp": "2026-11-16T10:00:00Z" }
```
