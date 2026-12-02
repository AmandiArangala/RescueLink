# RescueLink

Hospital Ambulance Emergency Dispatch System: an educational prototype that demonstrates Java networking (NIO TCP, TLS, UDP, concurrency) behind a Next.js dashboard.

- Architecture diagram: [docs/architecture/system-architecture.png](docs/architecture/system-architecture.png)
- API contract: [docs/api-contract.md](docs/api-contract.md)
- UI theme and shared components: [docs/ui-theme.md](docs/ui-theme.md)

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

### Step 1: Install the tools (once per computer)

| Tool | Version | Check with | Download |
| ---- | ------- | ---------- | -------- |
| Git | any recent | `git --version` | https://git-scm.com/downloads |
| Java JDK | **21** | `java -version` | https://adoptium.net (Temurin 21) |
| Node.js | **20.9 or newer** (LTS recommended) | `node -v` and `npm -v` | https://nodejs.org |

You do **not** need to install Maven. The backend includes the Maven Wrapper (`mvnw` / `mvnw.cmd`), which downloads the right Maven version the first time you run it.

If `java -version` shows a version other than 21, install JDK 21 and set `JAVA_HOME` to its folder.

### Step 2: Get the code

```bash
git clone <repository-url>
cd RescueLink
```

### Step 3: Run the backend (Spring Boot)

All backend commands run inside the `backend` folder.

**3.1 Go to the backend folder**

```bash
cd backend
```

**3.2 Create your `.env` file**

Copy the template:

```bash
# Windows (PowerShell)
Copy-Item .env.example .env

# Windows (Command Prompt)
copy .env.example .env

# macOS / Linux
cp .env.example .env
```

Open `backend/.env` and fill in the Neon database values. Ask the project lead for them:

```properties
DB_URL=jdbc:postgresql://<neon-host>/rescuelink?sslmode=require
DB_USERNAME=<neon-username>
DB_PASSWORD=<neon-password>
```

Also set a login signing key, so signed-in users stay signed in when the backend restarts (without it every restart signs everyone out). Any 32+ random characters work; each teammate can use their own:

```properties
JWT_SECRET=<32 or more random characters>
```

```powershell
# Windows (PowerShell): generate one
[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
```

```bash
# macOS / Linux
openssl rand -base64 48
```

Never commit `.env`. It is already listed in `.gitignore`.

**3.3 Generate the TLS keystore (once per computer)**

Assignments reach the ambulance over TLS on port 9443, which needs a development keystore. It is not in git, so generate it once (uses `keytool` from the JDK):

```bash
# Windows (Command Prompt or PowerShell)
certs\generate-keystore.cmd

# macOS / Linux
./certs/generate-keystore.sh
```

Without it the backend still starts, but logs `TLS assignment server failed to start` and assignments are never delivered to ambulances.

**3.4 Start the backend**

The first run downloads Maven and all Java libraries, so it takes a few minutes. Later runs are fast.

```bash
# Windows (PowerShell)
.\mvnw.cmd spring-boot:run

# Windows (Command Prompt)
mvnw.cmd spring-boot:run

# macOS / Linux
chmod +x mvnw        # first time only
./mvnw spring-boot:run
```

**3.5 Check it is running**

The terminal should end with a line like:

```
Started RescuelinkApplication in 6.5 seconds
```

and earlier show `TLS assignment server listening on port 9443`. The API is now at http://localhost:8080/api (try http://localhost:8080/api/health).

Keep this terminal open. Press `Ctrl + C` to stop the backend.

### Step 4: Run the frontend (Next.js)

Open a **second terminal** and start from the project root (`RescueLink`).

**4.1 Go to the frontend folder**

```bash
cd frontend
```

**4.2 Install the packages (first time, and whenever `package.json` changes)**

```bash
npm install
```

This installs Next.js, React, Tailwind CSS, shadcn/ui and everything else listed in `package.json` into `node_modules`.

**4.3 Create your environment file**

```bash
# Windows (PowerShell)
Copy-Item .env.local.example .env.local

# Windows (Command Prompt)
copy .env.local.example .env.local

# macOS / Linux
cp .env.local.example .env.local
```

It contains one setting, the backend address:

```properties
NEXT_PUBLIC_API_URL=http://localhost:8080/api
```

**4.4 Start the frontend**

```bash
npm run dev
```

Open http://localhost:3000. The main pages are:

| Page | Who | Sign in |
| ---- | --- | ------- |
| http://localhost:3000/report | Public: report an emergency | No |
| http://localhost:3000/report/track | Public: follow your reports | No |
| http://localhost:3000/login/dispatcher → `/dispatcher` | Hospital dispatcher | `dispatcher` / `dispatcher123` |
| http://localhost:3000/login/operator → `/operator` | Ambulance crew | `amb01`, `amb02`, `amb03` / `operator123` |

The footer's **Staff portal** link also leads to both sign-in pages.

These are the **public default passwords**, fine for development; the backend logs a warning on every start while they are in use. Before a real demo, change them for the whole team (the accounts live in the shared database):

1. In `backend/.env` set new `DEMO_DISPATCHER_PASSWORD` / `DEMO_OPERATOR_PASSWORD` and `RESET_DEMO_PASSWORDS=true`.
2. Start the backend once (the log shows `password reset from configuration`), then set `RESET_DEMO_PASSWORDS=false` again.
3. In `frontend/.env.local` set `NEXT_PUBLIC_SHOW_DEMO_ACCOUNTS=false` so the sign-in pages stop offering the old defaults (production builds hide them already), and share the new passwords with the team privately.

Press `Ctrl + C` to stop the frontend.

### Step 5: Run the ambulance simulator

The crew's **Accept**, **Decline** and status buttons go through the ambulance's simulator (TCP 9001), and simulators send the UDP heartbeats that make ambulances *reachable*. Without a simulator, ambulances show as unreachable and the crew console answers `SIMULATOR_NOT_CONNECTED`.

Open a **third terminal** in the project root:

```bash
cd simulator

# Build (first time, and after simulator code changes)
..\backend\mvnw.cmd -f pom.xml -DskipTests package     # Windows
../backend/mvnw -f pom.xml -DskipTests package         # macOS / Linux

# Run all three ambulances (or one: AMB-01, AMB-02, AMB-03)
java -jar target/rescuelink-simulator.jar ALL
```

The backend log then shows `Successfully registered ambulance [AMB-01] on TCP control channel` for each unit, and the dispatcher's **Fleet** tab shows them reachable. To run simulators on another computer, set `RESCUELINK_TCP_HOST` to the backend's address (the dispatcher's **Network** tab shows it).

### Step 6: Check everything is connected

With both apps running, check each of these:

| Check | How | Expected result |
| ----- | --- | --------------- |
| Backend is up | Open http://localhost:8080/api/health | `{"status":"UP","application":"RescueLink","database":"UP"}` |
| Database works | In `backend`, run `.\mvnw.cmd test` (Windows) or `./mvnw test` | `DatabaseConnectionTests` passes (it writes and reads a temporary row) |
| Live updates work | Open http://localhost:8080/api/events/test | Shows `event:test` and `SSE connected` |
| Frontend reaches backend | Open http://localhost:3000 and look at the footer | **API**, **Database** and **Live updates** all show a green dot |

If a dot is red, the backend is not running, or `.env.local` points to the wrong address.

### Daily routine

After the first setup, you need three terminals:

| Terminal | Folder | Command |
| -------- | ------ | ------- |
| 1 | `backend` | `.\mvnw.cmd spring-boot:run` (Windows) or `./mvnw spring-boot:run` |
| 2 | `frontend` | `npm run dev` |
| 3 | `simulator` | `java -jar target/rescuelink-simulator.jar ALL` |

Run `git pull` first, then `npm install` again if someone changed `package.json`.

### Other useful commands

| What | Folder | Command |
| ---- | ------ | ------- |
| Run backend tests | `backend` | `.\mvnw.cmd test` or `./mvnw test` (safe while your backend runs: tests use the `test` profile, with no fixed ports and no background jobs touching shared data) |
| Run frontend tests | `frontend` | `npm test` |
| Build the backend JAR | `backend` | `.\mvnw.cmd clean package` or `./mvnw clean package` |
| Check frontend code style | `frontend` | `npm run lint` |
| Production build of the frontend | `frontend` | `npm run build` |
| Add a shadcn/ui component | `frontend` | `npx shadcn@latest add card` (replace `card` with any component name) |

### Troubleshooting

| Problem | Fix |
| ------- | --- |
| `Could not resolve placeholder 'DB_URL'` | `backend/.env` is missing, or you started the backend from the wrong folder. Run the command inside `backend`. |
| Database connection timeout on first start | Neon pauses idle databases. Wait a few seconds and start again. Warm it up before a demo. |
| `Port 8080 was already in use` | Another backend is still running. Stop it with `Ctrl + C`, or close the old terminal. |
| `Port 3000 is in use` | Next.js offers another port such as 3001. Use the URL it prints. |
| `JAVA_HOME is not defined` or the wrong Java version | Install JDK 21 and set `JAVA_HOME` to its install folder, then open a new terminal. |
| `./mvnw: Permission denied` (macOS / Linux) | Run `chmod +x mvnw` once. |
| PowerShell says `npm.ps1 cannot be loaded because running scripts is disabled` | Use `npm.cmd` instead, for example `npm.cmd install` and `npm.cmd run dev`. |
| Frontend calls fail with a CORS error | Make sure the backend is running and the frontend runs on http://localhost:3000. |
| Crew console says `SIMULATOR_NOT_CONNECTED` | No simulator is running for that ambulance. Start it (Step 5). |
| Backend logs `TLS assignment server failed to start` | Generate the keystore (Step 3.3) and restart the backend. |
| Everyone is signed out after a backend restart | Set `JWT_SECRET` in `backend/.env` (Step 3.2). |
| Backend warns `still use the public default password` | Expected in development. Before a demo, rotate the demo passwords (see Step 4.4). |
| Report page says "Too many reports from this device" | Public reports are limited to 10 per 10 minutes per address. Change `rescuelink.reports.max-per-client` (0 = off) for testing. |
| Pages look outdated or show two headers after pulling | The dev server kept old compiled code. Stop it, delete `frontend/.next`, and run `npm run dev` again. |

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
