# Handover - Member 2: Secure Dispatch (TLS)

Branch: `feature/m2-secure-dispatch` (based on `dev`).

This note explains what Member 2 built, the seams teammates plug into, and two
pre-existing issues on `dev` that are **not** part of this work.

## What is implemented

### Networking core - TLS assignment channel (`com.rescuelink.tls`)
- `TlsAssignmentServer` - JSSE `SSLServerSocket` on port 9443. Accepts the
  simulator's TLS connection, then `deliver(json)` writes a **4-byte length
  prefix + UTF-8 JSON** frame (shared framing from api-contract section 7).
- `TlsProperties` - binds `rescuelink.tls.*`; falls back to the committed dev
  keystore (`backend/certs/rescuelink-tls.p12`, password `changeit`) when the
  `TLS_KEYSTORE_*` env vars are blank.
- `AssignmentDeliveryService` - builds the assignment payload (no JSON library,
  so it is immune to the Jackson 2 -> 3 package change in Spring Boot 4) and
  delivers it after the reservation commits.
- Keystore helpers: `backend/certs/generate-keystore.{sh,cmd}` + `certs/README.md`.
- Proof: `TlsAssignmentServerTest` starts the server, connects a real TLS
  client and asserts the frame arrives intact (passes, no DB needed).

### Assignments REST API (api-contract section 3)
- `AssignmentController` (dispatcher-only via `X-Role: DISPATCHER`):
  `POST /assignments`, `GET /assignments[?active=true]`, `GET /assignments/{id}`,
  `GET /reports/{reportId}/assignments`. Errors map to the section 11 envelope
  via controller-local `@ExceptionHandler`s (no global handler edited).
- `AssignmentServiceImpl` - the reservation + report transition + assignment row
  run in one `@Transactional`; TLS delivery is registered `afterCommit`.
- `AssignmentReservationRepository.reserve(...)` - the conditional
  `UPDATE ... WHERE status = AT_HOSPITAL AND reachable = true`, so two
  dispatchers cannot both grab one ambulance.

### Dispatcher dashboard (`frontend/src/app/dispatcher/page.tsx`)
- Pending reports + fleet + one-click assign + active-assignment list, with a
  4s poll and an SSE subscription for live refresh.
- `frontend/src/lib/dispatch.ts` - dispatcher API calls (kept out of the shared
  `lib/api.ts`).

## Seams for teammates

- **Member 5 (SSE):** secure dispatch emits events through the
  `DispatchEventPublisher` interface. The default `LoggingDispatchEventPublisher`
  only logs. Provide an SSE-backed implementation annotated **`@Primary`** and it
  is injected automatically - no Member 2 code changes.
- **Member 3 (simulator TLS client):** each simulator opens its own TLS
  connection to port 9443 and, as its **first frame**, sends a **registration
  frame** - its ambulance id as UTF-8 text with the shared 4-byte big-endian
  length prefix (e.g. `AMB-02`). The server keeps one connection *per ambulance
  id* and routes each assignment to the matching socket, so three simulators no
  longer share one connection. After registering, the simulator reads assignment
  frames (length-prefixed UTF-8 JSON) on that connection.
- **Members 1/3 (TCP):** after TLS delivery, the simulator must ACK `DELIVERED`
  on the TCP control channel (port 9001). The TLS payload is a JSON object with
  `type, assignmentId, reportId, ambulanceId, emergencyType, locationText,
  description, responseDeadline`. The backend turns that `DELIVERED` ACK into an
  `ASSIGNMENT_DELIVERED` live notification for the dispatcher.
- **Member 5 (timers):** `AssignmentServiceImpl` sets `responseDeadline` to
  `now + rescuelink.assignment.response-timeout-seconds` (30s). The 30s timeout
  job that returns a report to `PENDING` is Member 5's to add.

## Conflict-free merge notes

These shared files were copied **verbatim** from `feature/m3-ambulance-simulator`
so an add/add merge is identical: `entity/Assignment.java`, `entity/Ambulance.java`,
`repository/AssignmentRepository.java`, `repository/AmbulanceRepository.java`,
`config/DataInitializer.java`. If Member 3 changes any of them before merging,
re-sync to their version. No shared file was edited by Member 2.

## Pre-existing issues on `dev` (NOT part of this work)

1. `service/EmergencyReportServiceImpl.java` (Member 1) is missing
   `import com.rescuelink.entity.EmergencyType;`, so `dev` does not compile until
   that import is added. Member 1 should fix it on their branch.
2. `frontend/src/app/layout.tsx` references `LayoutProps`, a Next.js generated
   type that only exists after `next build`/`next dev` runs. Plain `tsc --noEmit`
   reports it until the app is built once.
