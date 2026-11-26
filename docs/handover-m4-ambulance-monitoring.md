# Handover - Member 4: Ambulance Monitoring (UDP & Fleet)

Branch: `dev` (merged via PR #10).

This document outlines the architecture, components, integration seams, and verification steps for Member 4's Ambulance Monitoring responsibilities.

---

## 1. What is Implemented

### Networking Core — Java NIO UDP Channel (`com.rescuelink.udp`)
- **`UdpHeartbeatReceiver`** — Non-blocking Java NIO `DatagramChannel` bound to port `9002` using a `Selector` on a daemon thread. Decodes datagrams into `HeartbeatMessage` and safely discards empty or malformed packets.
- **`HeartbeatMessage`** — Wire-format parser and validator for `HB|<ambulanceId>|<sequence>|<timestampEpochMs>` (e.g. `HB|AMB-02|42|1794846600000`).
- **`HeartbeatMonitorService`** — Manages reachability state in memory and database:
  - Unknown ambulance IDs are safely ignored.
  - When an ambulance receives a heartbeat, `lastHeartbeatAt` is updated; if it was unreachable, it flips to `reachable = true` and emits `ambulance.updated`.
  - A scheduled check (every 1s) verifies ambulances with `reachable = true`. If no heartbeat is received for more than 15 seconds, it flips to `reachable = false` and emits `ambulance.updated` and an `AMBULANCE_UNREACHABLE` alert.
  - Events are emitted **only** when `reachable` transitions between states.
- **`UdpHeartbeatSender`** — Reusable standalone sender using `DatagramChannel` that sends heartbeats every 5 seconds. Can be reused directly by Member 3's simulator or run standalone via CLI (`-Dexec.args="AMB-01 AMB-02"`).
- **`UdpProperties`** — Binds configuration properties from `application.properties` (`rescuelink.udp.*`).

### Fleet Availability & Status History (`com.rescuelink.service`, `com.rescuelink.controller`)
- **`StatusHistory` & `StatusHistoryRepository`** — Entity mapped to `status_history` table (`id`, `ambulance_id`, `assignment_id`, `old_status`, `new_status`, `changed_at`).
- **`StatusHistoryService`** — Shared, reusable service with `recordTransition(...)` methods for logging status changes.
- **`AmbulanceService` & `AmbulanceServiceImpl`** — Manages fleet state transitions:
  - `markOutOfService(id)`: allowed only from `AT_HOSPITAL` → transitions to `OUT_OF_SERVICE`.
  - `returnToService(id)`: allowed only from `OUT_OF_SERVICE` → transitions to `AT_HOSPITAL`.
  - `getHistory(id, limit)`: retrieves historical transitions ordered by `changedAt DESC`.
- **`AmbulanceController`** — REST endpoints under `/api/ambulances`:
  - `GET /api/ambulances`
  - `GET /api/ambulances/{id}`
  - `GET /api/ambulances/{id}/history?limit=50`
  - `POST /api/ambulances/{id}/out-of-service`
  - `POST /api/ambulances/{id}/return-to-service`
  - Enforces `X-Role: DISPATCHER` role check and maps domain exceptions to Section 11 `ApiErrorResponse` envelope (`400`, `403`, `404`, `409`).

### Frontend — Fleet Monitoring Panel (`frontend`)
- **`frontend/src/lib/fleet.ts`** — Dispatcher-authenticated REST client wrapper functions.
- **`frontend/src/components/fleet-monitoring-panel.tsx`** — Client component integrated into the Dispatcher page:
  - Displays ID, status, reachable status, last heartbeat timestamp, and connection warnings.
  - Contextual Out of Service / Return to Service action buttons.
  - Expandable status history viewer (50 most recent records).
  - SSE listener for `ambulance.updated` and `alert` with a 5-second polling fallback.
- **`frontend/src/app/dispatcher/page.tsx`** — Minimal integration placing `<FleetMonitoringPanel />` below Active assignments.

---

## 2. Seams for Teammates

### Member 5 (SSE & Real-Time Events)
- Member 4 emits fleet updates through the `AmbulanceEventPublisher` interface.
- A fallback `LoggingAmbulanceEventPublisher` is provided.
- **Action for Member 5:** Create an SSE-backed implementation of `AmbulanceEventPublisher` annotated with **`@Primary`**. Spring Boot will automatically inject it without changing any Member 4 code.

### Member 3 (Ambulance Simulator)
- **UDP Heartbeats:** Member 3 can instantiate `com.rescuelink.udp.UdpHeartbeatSender` directly in the simulator client to transmit periodic heartbeats on port 9002:
  ```java
  UdpHeartbeatSender sender = new UdpHeartbeatSender("localhost", 9002, 5000L);
  sender.sendHeartbeat("AMB-01"); // or sender.startPeriodic(List.of("AMB-01", "AMB-02"));
  ```
- **Status History:** When handling simulator transitions (`ASSIGNED` → `ON_EMERGENCY` → `RETURNING` → `AT_HOSPITAL`), inject `StatusHistoryService` and call:
  ```java
  statusHistoryService.recordTransition(ambulance, assignment, oldStatus, newStatus);
  ```

### Member 2 (Secure Dispatch)
- When reserving an ambulance in `AssignmentServiceImpl`, optionally call `statusHistoryService.recordTransition(ambulance, assignment, AmbulanceStatus.AT_HOSPITAL, AmbulanceStatus.ASSIGNED)` to record the dispatch transition in the audit history.

---

## 3. Verification & Testing

### Run Backend Tests (Unit + UDP Integration)
```powershell
cd backend
.\mvnw.cmd test "-Dtest=HeartbeatMessageTests,HeartbeatMonitorServiceTests,UdpHeartbeatIntegrationTests,AmbulanceServiceTests,AmbulanceControllerTests"
```

### Run Frontend Production Build & Lint
```powershell
cd frontend
npm.cmd run lint
npm.cmd run build
```

### Interactive Standalone UDP Test
1. Start backend: `.\mvnw.cmd spring-boot:run`
2. Start test UDP sender: `.\mvnw.cmd -q test-compile exec:java "-Dexec.mainClass=com.rescuelink.udp.UdpHeartbeatSender" "-Dexec.args=AMB-01 AMB-02"`
3. Observe ambulance reachability flip to `REACHABLE` on `http://localhost:3000/dispatcher`.
4. Stop the sender and wait 15 seconds to observe `UNREACHABLE` warnings.
