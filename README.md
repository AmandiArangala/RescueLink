# RescueLink

Hospital Ambulance Emergency Dispatch System: an educational prototype that demonstrates Java networking (NIO TCP, TLS, UDP, concurrency) behind a Next.js dashboard.

- Architecture diagram: [docs/architecture/system-architecture.png](docs/architecture/system-architecture.png)
- API contract: [docs/api-contract.md](docs/api-contract.md)

## Tech stack

| Layer      | Technology |
| ---------- | ---------- |
| Frontend   | Next.js, React, TypeScript, Tailwind CSS, shadcn/ui |
| Backend    | Java 21, Spring Boot, Maven, REST, SSE |
| Networking | Java NIO TCP, UDP (DatagramChannel), JSSE TLS, ExecutorService, InetAddress |
| Database   | Neon PostgreSQL, Spring Data JPA, PostgreSQL JDBC |

## Ports

| Service              | Port |
| -------------------- | ---- |
| Frontend (Next.js)   | 3000 |
| REST + SSE (`/api`)  | 8080 |
| NIO TCP (control)    | 9001 |
| UDP (heartbeat)      | 9002 |
| TLS (assignments)    | 9443 |

## Getting started

### Backend

```bash
cd backend
cp .env.example .env      # fill in Neon credentials
./mvnw spring-boot:run    # Windows: mvnw.cmd spring-boot:run
```

Run from the `backend/` folder so Spring finds `.env`. Neon suspends idle databases, so warm it up before a demo.

### Frontend

```bash
cd frontend
cp .env.local.example .env.local
npm install
npm run dev               # http://localhost:3000
```

## Team ownership

| Member | Area                                  | Networking concept                         | Backend packages              | Frontend |
| ------ | ------------------------------------- | ------------------------------------------ | ----------------------------- | -------- |
| 1      | Emergency reporting & TCP server      | NIO `ServerSocketChannel` + `Selector`     | `tcpserver`, reports API      | `app/report` |
| 2      | Secure dispatch                       | TLS `SSLServerSocket` / `SSLSocket`        | `tls`, assignments API | `app/dispatcher` |
| 3      | Ambulance operator & simulator        | NIO `SocketChannel` + `ByteBuffer`         | `tcpclient`, operator API     | `app/operator` |
| 4      | Ambulance monitoring                  | UDP `DatagramChannel`                      | `udp`, ambulances API         | Fleet panel (dispatcher) |
| 5      | Concurrent jobs & live notifications  | `ExecutorService`, `ScheduledExecutorService`, `InetAddress` | `concurrency`, SSE, `security` (role headers) | Alerts, SSE, role picker (`app/page.tsx`) |

Shared packages: `config`, `controller`, `service`, `entity`, `repository`, `dto`.

## Project structure

```
rescuelink/
├── frontend/          Next.js app (src/app, components, lib, types)
├── backend/           Spring Boot app (com.rescuelink.*)
├── docs/              Architecture diagram + API contract
└── README.md
```
