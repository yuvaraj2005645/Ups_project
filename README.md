# FleetOps - Delivery Route and Vehicle Capacity Management

> **Persistent application:** FleetOps uses Neon PostgreSQL and Flyway migrations. Configure database credentials and JWT secrets through environment variables. No sample accounts or application records are seeded automatically.

---

## Overview

FleetOps is a full-stack logistics management demo for coordinating shipments, delivery routes, vehicles, drivers, warehouses, customers, and delivery proof. It provides role-specific Admin, Dispatcher, and Driver experiences backed by a Spring Boot REST API.

The frontend source uses **JavaScript (ES6) and JSX only**. Application components and services are not written in TypeScript.

**Core Capabilities:**
- 🧭 **5-Step Shipment Assignment Wizard** – Beginner-friendly guided workflow (`Select Shipments` → `Select or Create Route` → `Select Vehicle` → `Select Driver` → `Review and Confirm`) with route compatibility evaluation and atomic assignment.
- 🗺️ **Corridor Mapping & Route Optimization** – Interactive OpenStreetMap (`CorridorRouteMap`) powered by OSRM road-network geometry for `Origin → Stops → Return Warehouse`, paired with a constrained Nearest-Neighbor + 2-opt Haversine optimizer.
- 🚛 **Vehicle Capacity Management** – Real-time weight (`kg`) and volume (`m³`) constraint enforcement with pessimistic row locking (`SELECT ... FOR UPDATE`) and fit-score recommendations.
- 📦 **End-to-End Shipment & Delivery Lifecycle** – Status transition enforcement (`shipment_history`), pre-trip vehicle inspections, breakdown reporting, trip logs, exception reassignment, and digital Proof of Delivery (POD).
- 👨‍✈️ **Driver Portal** – Role-isolated portal for drivers to complete credential verification, start/complete routes and stops, update delivery status, submit POD signatures/photos, and view live SSE updates.
- 🔐 **Role Hierarchy, Approval & Account Security** – `SUPER_ADMIN` > `ADMIN` hierarchy, Super Admin email invitations, Admin registration approval for Dispatchers/Drivers, driver license verification, 2FA email OTP, session tracking, and OTP password reset.
- 📊 **Analytics, Reports & AI Operations Assistants** – Live dashboard with 10 KPI cards, 6 drill-down analytics charts, 5 report endpoints + CSV export, and role-scoped AI assistants (`AdminAi`, `DispatcherAi`, `DriverAi`, `OperationsAssistant`) with deterministic fallbacks.

---

## Technology Stack

### Frontend
| Technology | Version | Purpose |
|-----------|---------|---------|
| JavaScript (ES6) + JSX | – | Frontend language and component format; no TypeScript source |
| React | 18.3 | UI framework |
| Vite | 5 | Build tool & dev server |
| Tailwind CSS | 3 | Utility-first styling |
| React Router DOM | 6 | Client-side routing |
| Axios | 1.x | HTTP client + JWT interceptors |
| Recharts | 2.x | Charts & analytics |
| Lucide React | 0.383.x | Icon library |
| React Hook Form | 7 | Form management |
| Zod | 3 | Schema validation |
| React Leaflet + Leaflet | 4/1.9 | Interactive maps (OpenStreetMap) |
| Vitest | 3.2.x | Frontend test runner |
| jsdom | 27.x | DOM environment for component tests |

### Backend
| Technology | Version | Purpose |
|-----------|---------|---------|
| Java | 21 bytecode on JDK 25+ | Compiler release `21` (`pom.xml`), verified on JDK 25 |
| Spring Boot | 3.5.16 | Application framework |
| Spring Security | 6 | Authentication, role hierarchy & `@PreAuthorize` RBAC |
| JJWT | 0.12.6 | JWT token generation/validation |
| Gmail API + Jakarta Mail | v1 / 2.0.3 | Asynchronous Gmail API over HTTPS (OAuth2 `gmail.send`) for OTP, registration, approval, and security emails |
| Lombok | 1.18.46 | Boilerplate reduction |
| Maven | 3.9+ | Build tool |
| Spring Data JPA | 3.x | PostgreSQL repositories and entity persistence |
| Flyway | 10.x | Versioned database schema migrations (`V1`–`V19`) |
| PostgreSQL | 15+ / Neon | Relational database storage |

> **Neon PostgreSQL integration is configured.** Supply `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` before startup.

---

## Features

### Admin / Dispatcher Features
- ✅ Dashboard with 10 KPI cards, 6 interactive drill-down charts, date-range filters, recent activity, and SSE real-time refresh
- ✅ Simplified 5-step Shipment Assignment Wizard with corridor compatibility checks (`POST /api/routes/compatibility`)
- ✅ Shipment management (create, edit, assign, track, status timeline, delete)
- ✅ Fleet management with capacity progress bars & automatic ranked vehicle recommendations
- ✅ Driver management, license expiry checks, and Admin credential verification (`VERIFIED` / `REJECTED`)
- ✅ Route planning & optimization with OSRM road-network polylines and Nearest-Neighbor + 2-opt stop ordering
- ✅ Customer management with shipment history & persistent warehouse management
- ✅ Delivery management with digital proof of delivery, exception handling, and reassignment
- ✅ User management (`SUPER_ADMIN` invitations, pending registration approval/rejection, role management, session revocation)
- ✅ Persistent system settings (`/api/settings`), audit logs (`/api/audit-logs`), and notifications inbox
- ✅ 5 report types with CSV export (`/api/reports/shipments/export`)
- ✅ Admin & Dispatcher AI tools (Demand Forecast, Fleet Utilization, Anomaly Radar, Conflict Detector, Recovery Copilot, Delay Risk, Prioritization)

### Shared Authentication & Account Security
- ✅ Unified email/password login (`LoginPage`) with role-based automatic redirection (`ADMIN` / `DISPATCHER` → `/dashboard`, `DRIVER` → `/driver/dashboard`)
- ✅ Self-registration for `DISPATCHER` and `DRIVER` accounts (`PENDING` Admin approval) + Super Admin invitation acceptance flow
- ✅ Two-Factor Authentication (2FA via email OTP), active session management, login history, notification preferences, and OTP password reset

### Driver Features
- ✅ Driver dashboard with live SSE sync, assigned routes, assigned vehicle capacity, AI Day Planner, and Fatigue/Safety alerts
- ✅ Credential submission (`POST /api/drivers/me/credentials`) & duty status management (`PATCH /api/drivers/me`)
- ✅ Pre-trip vehicle inspections, breakdown reporting, and trip logs (`/api/driver/inspections`, `/breakdowns`, `/trip-logs`)
- ✅ View only own assigned routes, stops, shipments, and deliveries (strict server-side ownership checks)
- ✅ Interactive route map (`DriverRouteMap`) and GPS navigation (`/driver/navigate`)
- ✅ Manual delivery & stop status updates (`UpdateStatus.jsx`), delivery exception reporting, and digital Proof of Delivery with signature canvas, optional photo, customer feedback, and Smart POD checker
- ✅ Delivery history, profile activity timeline, and driver-scoped notifications

### Security
- ✅ JWT-based stateless authentication (24-hour tokens, per-session tracking, and token-version revocation)
- ✅ BCrypt password hashing + `ROLE_SUPER_ADMIN > ROLE_ADMIN` hierarchy
- ✅ Role-based access control (`SUPER_ADMIN`, `ADMIN`, `DISPATCHER`, `DRIVER`)
- ✅ Server-side ownership checks for driver routes, stops, shipments, vehicles, customers, and deliveries
- ✅ CORS configured for `http://localhost:5173` and `http://localhost:3000` (configurable via `CORS_ALLOWED_ORIGINS`)

---

## Project Structure

```
Delivery Route and Vehicle Capacity Management/
├── backend/                          # Spring Boot application
│   ├── pom.xml                      # Java 25, Spring Boot 3.5.16
│   └── src/main/java/com/fleetops/
│       ├── FleetOpsApplication.java
│       ├── config/                   # CORS configuration
│       ├── controller/               # REST API endpoints
│       ├── service/                  # Business rules and transactional workflows
│       ├── repository/               # Spring Data JPA PostgreSQL repositories
│       ├── model/                    # Domain entities, tables, and enums
│       ├── dto/                      # Validated API request/response types
│       ├── exception/                # Domain exceptions and API error handling
│       ├── initializer/              # Startup demo-data seeding
│       └── security/                 # Stateless JWT security
│
├── frontend/                         # Vite React application
│   ├── index.html
│   ├── package.json                  # npm scripts and dependencies
│   ├── vite.config.js
│   ├── tailwind.config.js
│   ├── public/
│   └── src/
│       ├── App.jsx, main.jsx, index.css
│       ├── components/               # Shared UI components
│       ├── contexts/                 # Authentication state
│       ├── hooks/                    # Reusable UI hooks
│       ├── layouts/                  # Admin, driver, and auth layouts
│       ├── pages/                    # Admin, auth, and driver screens
│       ├── services/                 # Axios client and API modules (.js)
│       ├── types/index.js            # Shared JavaScript domain constants
│       └── utils/                    # Formatting helpers
│
└── README.md
```

---

## Prerequisites

- **JDK 25+** – [Download](https://www.oracle.com/java/technologies/downloads/) (JDK 25 LTS or newer)
- **Maven 3.9+** – [Download](https://maven.apache.org/download.cgi)
- **Node.js 20.19+** – [Download](https://nodejs.org/) (npm is included; needed by the frontend test environment)
- **npm 9+** – Included with Node.js

---

## Installation & Running

### Backend

```powershell
cd backend
mvn spring-boot:run
```

Backend URL: **http://localhost:8080**  
API Base URL: **http://localhost:8080/api**

> The backend initializes database schema and indexes automatically via Flyway on startup.
> Administrators can be bootstrapped on first launch using environment variables (`FLEETOPS_BOOTSTRAP_ADMIN_*`).

### Frontend

```powershell
cd frontend
npm ci
npm run dev -- --strictPort
```

Frontend URL: **http://localhost:5173**

> Both servers must be running simultaneously for the application to function.
> On Windows, run each server in a separate PowerShell terminal. If Java 25 is not the active JDK, set `JAVA_HOME` to your JDK 25 installation before running Maven.

### Test, build, and package

```powershell
# Frontend JSX tests and production bundle
cd frontend
npm test
npm run build

# Backend: clean build and executable JAR
cd ..\backend
mvn clean install
java -jar target\fleetops-backend-0.0.1-SNAPSHOT.jar
```

The frontend production bundle is written to `frontend/dist`. `npm run preview` serves that bundle locally after a build.
- **Frontend verification:** ESLint (`npm run lint`, 0 errors), Vitest suite (`20` test files, `61` tests passing via `npm test -- --run`), and `vite build`.
- **Backend verification:** JUnit + `@WebMvcTest` suite in `backend/src/test/java/com/fleetops/` (`162` tests passing across `35` test classes via `mvn clean test`) covering authentication, role hierarchy, Super Admin invitations, driver credential verification, conflict detection, vehicle capacity locking, route optimization/compatibility, stop persistence, delivery/POD workflows, and AI services.

### Configuration

| Setting | Default | Description |
|---------|---------|-------------|
| Backend port | `8080` | Spring Boot HTTP port (`SERVER_PORT` can override it). |
| Frontend dev port | `5173` | Vite development server port, set in `frontend/vite.config.js`. |
| Frontend API URL | `http://localhost:8080/api` | Axios base URL. Override with `VITE_API_URL` (for example, in `frontend/.env.local`). |
| Database URL | Environment variable | `DB_URL` JDBC connection string (e.g. Neon or local PostgreSQL). |
| Database credentials | Environment variables | `DB_USERNAME` and `DB_PASSWORD`. |
| JWT expiration | `86400000` ms (24 hours) | Spring property `fleetops.jwt.expiration`; may be supplied as `JWT_EXPIRATION` or `FLEETOPS_JWT_EXPIRATION`. |
| JWT signing secret | Required | Must be supplied via `JWT_SECRET` (or `FLEETOPS_JWT_SECRET`). Must be at least 256 bits (32 bytes). Insecure default values are rejected at startup. |
| Allowed browser origins | `http://localhost:5173,http://localhost:3000` | Configured via `fleetops.cors.allowed-origins` / `CORS_ALLOWED_ORIGINS` environment variable. |

Spring properties can be supplied through standard Spring Boot configuration, including environment variables such as `SERVER_PORT`, `FLEETOPS_JWT_SECRET`, and `FLEETOPS_JWT_EXPIRATION`. Vite variables must use the `VITE_` prefix and are incorporated into the frontend build. The map uses OpenStreetMap tiles and needs network access; browser geolocation requires permission and, outside localhost, a secure HTTPS origin.

---

## Neon Database Setup

1. Open [Neon](https://neon.com/) and create or sign in to an account.
2. Create a project named `fleetops`.
3. Select PostgreSQL and a region close to your users.
4. Open **Connection Details** and copy the JDBC URL, host, database name, username, and password.
5. Copy `backend/.env.example` to `backend/.env`.
6. Set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`.
7. Never commit `backend/.env` or database passwords.

Optionally set `FLEETOPS_BOOTSTRAP_ADMIN_NAME`, `FLEETOPS_BOOTSTRAP_ADMIN_EMAIL`, and `FLEETOPS_BOOTSTRAP_ADMIN_PASSWORD` to create the first administrator securely. This bootstrap runs only when no users exist.

---

## API Endpoint Reference

The API is rooted at `http://localhost:8080/api`. Except for the authentication endpoints, API requests require a valid JWT in the `Authorization: Bearer <token>` header. Responses are wrapped in the backend's `ApiResponse` type. Query and JSON body fields are validated by the request DTOs; see `backend/src/main/java/com/fleetops/dto/` for their exact schemas.

### Authentication & Account Security
```
POST   /api/auth/login
POST   /api/auth/register
POST   /api/auth/forgot-password
POST   /api/auth/verify-otp
POST   /api/auth/reset-password
GET    /api/auth/invitations/verify
POST   /api/auth/invitations/accept
POST   /api/auth/invitations/reject
GET    /api/auth/me
GET    /api/auth/profile
PUT    /api/auth/profile
POST   /api/auth/change-password
PUT    /api/auth/onboarding
GET    /api/auth/login-history
GET    /api/auth/sessions
POST   /api/auth/logout
POST   /api/auth/logout-other-sessions
GET    /api/auth/notification-preferences
PUT    /api/auth/notification-preferences
GET    /api/auth/2fa/status
POST   /api/auth/2fa/setup
POST   /api/auth/2fa/verify
POST   /api/auth/2fa/disable
```

`POST /api/auth/login` returns the JWT token, active session ID, and user details (or `twoFactorRequired` when 2FA is enabled). `POST /api/auth/register` creates pending `DISPATCHER` or `DRIVER` registrations requiring Admin approval. `POST /api/auth/forgot-password`, `/verify-otp`, and `/reset-password` provide enumeration-safe OTP password recovery.

### Dashboard & Stream
```
GET    /api/dashboard/overview
GET    /api/dashboard/analytics/{chartId}
GET    /api/dashboard/stream
```

### Shipments
```
GET    /api/shipments
GET    /api/shipments/{id}
POST   /api/shipments
PUT    /api/shipments/{id}
DELETE /api/shipments/{id}
PATCH  /api/shipments/{id}/status
GET    /api/shipments/{id}/history
POST   /api/shipments/{id}/assign
```

`GET /api/shipments` supports optional `status`, `driverId`, `vehicleId`, `customerId`, and `priority` query parameters.

### Vehicles
```
GET    /api/vehicles
GET    /api/vehicles/{id}
POST   /api/vehicles
PUT    /api/vehicles/{id}
GET    /api/vehicles/{id}/capacity
GET    /api/vehicles/available
POST   /api/vehicles/allocate
POST   /api/vehicles/confirm-allocation
DELETE /api/vehicles/{id}
```

### Drivers
```
GET    /api/drivers
GET    /api/drivers/submissions
GET    /api/drivers/available
GET    /api/drivers/me
PATCH  /api/drivers/me
POST   /api/drivers/me/credentials
PATCH  /api/drivers/{id}/verify
PATCH  /api/drivers/{id}/status
POST   /api/drivers/{id}/assign-vehicle
GET    /api/drivers/{id}
GET    /api/drivers/{id}/shipments
POST   /api/drivers
PUT    /api/drivers/{id}
DELETE /api/drivers/{id}
```

### Driver Portal Operations
```
GET    /api/driver/stream
GET    /api/driver/dashboard
GET    /api/driver/routes
GET    /api/driver/routes/{routeId}
PATCH  /api/driver/routes/{routeId}/status
PATCH  /api/driver/routes/{routeId}/stops/{sequence}/status
GET    /api/driver/shipments
GET    /api/driver/deliveries
POST   /api/driver/deliveries/{deliveryId}/feedback
POST   /api/driver/deliveries/{deliveryId}/exception
GET    /api/driver/inspections
GET    /api/driver/inspections/all
POST   /api/driver/inspections
GET    /api/driver/breakdowns
GET    /api/driver/breakdowns/all
POST   /api/driver/breakdowns
PATCH  /api/driver/breakdowns/{id}/status
GET    /api/driver/trip-logs
GET    /api/driver/trip-logs/all
POST   /api/driver/trip-logs
GET    /api/driver/profile-activity
```

### Routes
```
GET    /api/routes
GET    /api/routes/{id}
POST   /api/routes
PUT    /api/routes/{id}
POST   /api/routes/optimize
POST   /api/routes/compatibility
POST   /api/routes/assign
POST   /api/routes/{id}/assign
PATCH  /api/routes/{id}/status
PATCH  /api/routes/{id}/stops/{sequence}/status
DELETE /api/routes/{id}
```

### Customers
```
GET    /api/customers
GET    /api/customers/{id}
POST   /api/customers
PUT    /api/customers/{id}
DELETE /api/customers/{id}
```

### Warehouses
```
GET    /api/warehouses
GET    /api/warehouses/{id}
POST   /api/warehouses
PUT    /api/warehouses/{id}
DELETE /api/warehouses/{id}
```

### Deliveries
```
GET    /api/deliveries
GET    /api/deliveries/{id}
POST   /api/deliveries
PATCH  /api/deliveries/{id}/status
POST   /api/deliveries/{id}/proof
DELETE /api/deliveries/{id}
```

Driver delivery list, detail, status-update, and proof operations are scoped to the authenticated driver's records. Proof submission requires both the delivery and its shipment to be `OUT_FOR_DELIVERY`; a recipient name and signature are required. A delivery photograph is optional in the current request contract.

### Reports & Export
```
GET    /api/reports/shipments
GET    /api/reports/shipments/export
GET    /api/reports/vehicles
GET    /api/reports/routes
GET    /api/reports/drivers
GET    /api/reports/deliveries
```

### Users, Admin Invitations, Audit Logs & Settings
```
GET    /api/users
GET    /api/users/pending
GET    /api/users/{id}/details
POST   /api/users/{id}/approve
POST   /api/users/{id}/reject
POST   /api/users/{id}/resend-email
GET    /api/users/{id}
POST   /api/users
PUT    /api/users/{id}
PATCH  /api/users/{id}/role
PATCH  /api/users/{id}/activate
PATCH  /api/users/{id}/deactivate
PATCH  /api/users/{id}/reset-password
DELETE /api/users/{id}
GET    /api/admin/invitations
POST   /api/admin/invitations
POST   /api/admin/invitations/{id}/resend
POST   /api/admin/invitations/{id}/revoke
GET    /api/audit-logs
GET    /api/settings
PUT    /api/settings
```

### AI Operations Assistants
```
GET    /api/ai/admin/demand-forecast
GET    /api/ai/admin/fleet-utilization
GET    /api/ai/admin/anomalies
POST   /api/ai/admin/report-summary
POST   /api/ai/admin/query
POST   /api/ai/dispatcher/recovery/recommendations
POST   /api/ai/dispatcher/recovery/apply
POST   /api/ai/dispatcher/conflicts/check
GET    /api/ai/dispatcher/delay-risk/{shipmentId}
GET    /api/ai/dispatcher/prioritization
GET    /api/ai/dispatcher/workload-summary
POST   /api/ai/dispatcher/query
GET    /api/ai/driver/day-plan
POST   /api/ai/driver/exceptions
POST   /api/ai/driver/smart-pod/check
GET    /api/ai/driver/safety-alerts
POST   /api/ai/driver/query
POST   /api/ai/assistant/query
```

All API routes outside `/api/auth/**` require a bearer token. Authentication endpoints can be called without a token, but `GET /api/auth/me` returns `401` when there is no authenticated user. Controller-level role checks further restrict writes:

| Role | Access summary |
|------|----------------|
| `ADMIN` | Full administrative access, including user and warehouse management and admin-only deletes. |
| `DISPATCHER` | Operational management for shipments, routes, vehicles, deliveries, drivers, and customers; user administration and admin-only deletes are restricted. |
| `DRIVER` | Assigned shipments and deliveries, permitted status/proof operations, and own profile operations. Driver ownership is checked server-side. |

Successful responses use the `ApiResponse` envelope (`success`, `message`, `data`, and `timestamp`). Request DTOs and validation rules are in `backend/src/main/java/com/fleetops/dto/`.

### Notifications
```
GET    /api/notifications
PATCH  /api/notifications/{id}/read
PATCH  /api/notifications/mark-all-read
```

---

## Route Optimization Algorithm

The system implements a **Nearest-Neighbor Heuristic** with **Haversine distance calculations**:

```
1. Start at warehouse (origin) coordinates when a valid warehouse is supplied; otherwise use the first stop as origin
2. Mark all delivery stops as unvisited
3. While unvisited stops remain:
   a. Find the nearest unvisited stop using Haversine formula
   b. Add it to the optimized sequence
   c. Mark as visited, move to this stop as current position
4. Return optimized stop order
5. Calculate:
   - Original distance = origin-to-first-stop plus legs in the original input order
   - Optimized distance = origin-to-first-stop plus legs in the optimized order
   - Savings = original - optimized
   - Estimated time saved = savings / 40 km/h average speed
```

**Haversine Formula** accounts for Earth's curvature:
```
R = 6371 km
dLat = lat2 - lat1 (radians)
dLon = lon2 - lon1 (radians)
a = sin²(dLat/2) + cos(lat1)·cos(lat2)·sin²(dLon/2)
distance = 2R·atan2(√a, √(1−a))
```

> **Note**: Distances are point-to-point geodesic (great-circle) estimates, not road distances or turn-by-turn directions. The nearest-neighbor heuristic is a practical ordering heuristic, not a guarantee of a globally shortest route. Route creation estimates duration at 45 km/h; the optimization response estimates time savings at 40 km/h.

---

## Vehicle Capacity & Allocation Algorithm

**Allocation behavior:**
- Never allow `currentWeight + newShipmentWeight > maxWeight`
- Never allow `currentVolume + newShipmentVolume > maxVolume`
- Exclude UNDER_MAINTENANCE and INACTIVE vehicles from recommendations
- Optionally filter recommendations by vehicle type

**Recommendation Scoring:**
```
After-load weight utilization = (currentWeight + shipmentWeight) / maxWeight × 100
After-load volume utilization = (currentVolume + shipmentVolume) / maxVolume × 100
Score = (weightUtil + volumeUtil) / 2

Labels:
  score > 85% → "Tight Fit"
  score > 60% → "Good Fit"
  score ≤ 60% → "Optimal"

Sort: Higher score first (best-fit packing = less unused capacity)
```

Recommendations are estimates; confirming an allocation applies pessimistic row locking and atomic updates to the vehicle's capacity in PostgreSQL.

---

## Persistence and Data Integrity

FleetOps utilizes PostgreSQL with Flyway database migrations for complete data durability.

| Capability | Details |
|-----------|---------|
| **Database Persistence** | All records are persisted to PostgreSQL tables managed by versioned Flyway migrations. |
| **Concurrency Control** | Vehicle allocations use database pessimistic row-level locking (`SELECT ... FOR UPDATE`) to prevent concurrent allocation race conditions. |
| **Relational Integrity** | Foreign key constraints enforce relational consistency across shipments, routes, stops, vehicles, and drivers. |
| **Database Constraints** | Schema checks enforce `current_weight_kg <= max_weight_kg` and non-negative capacity bounds. |
| **Timezone Precision** | Timestamps use `TIMESTAMP WITH TIME ZONE` stored in UTC across the database and application. |
| **Stateless Security** | JWT tokens with HMAC-SHA-256 signing, strict validation, and account enumeration protection. |

---

## Typical Workflows

| Workflow | Steps |
|---------|-------|
| **Admin Login → Dashboard** | Login as admin → verify 10 KPI cards loaded from API |
| **Create Shipment** | Navigate to Shipments → Create → fill form → submit → verify in list |
| **Vehicle Allocation** | Fleet → Allocate → enter weight/volume → view ranked recommendations → confirm |
| **Route Optimization** | Routes → Optimize → add 3+ stops → click Optimize → see before/after comparison |
| **Driver Login → Delivery** | Login as driver → My Shipments → Start Delivery → Update Status → Submit POD |
| **Capacity Validation** | Try allocating shipment exceeding vehicle max weight → expect rejection with reason |

---

## Architecture Notes

- **Frontend ↔ Backend**: REST JSON over HTTP. All business logic is in Spring Boot. Frontend never calculates capacity or optimizes routes.
- **Transactions & Concurrency**: `@Transactional` services manage atomic workflows, and pessimistic locking ensures race-free capacity management.
- **Data Persistence**: Spring Data JPA with PostgreSQL and Flyway schema migrations.
- **Status Machines**: Shipment and delivery status transitions are enforced server-side.
- **JWT**: Tokens expire after 24 hours. Role is embedded in token claims.
- **CORS**: Configurable via `CORS_ALLOWED_ORIGINS` (defaults to `http://localhost:5173,http://localhost:3000`).

### Domain status values

| Domain | Values |
|--------|--------|
| Shipment | `PENDING`, `SCHEDULED`, `ASSIGNED`, `IN_TRANSIT`, `OUT_FOR_DELIVERY`, `DELIVERED`, `DELAYED`, `CANCELLED`, `FAILED_DELIVERY`, `RETURNED` |
| Delivery | `SCHEDULED`, `IN_TRANSIT`, `OUT_FOR_DELIVERY`, `DELIVERED`, `FAILED`, `RETURNED` |
| Vehicle | `AVAILABLE`, `ASSIGNED`, `IN_TRANSIT`, `UNDER_MAINTENANCE`, `INACTIVE` |
| Driver | `AVAILABLE`, `ASSIGNED`, `ON_DELIVERY`, `ON_LEAVE`, `INACTIVE` |
| Route | `PLANNED`, `ACTIVE`, `COMPLETED`, `CANCELLED` |
| Route stop | `PENDING`, `ARRIVED`, `COMPLETED`, `SKIPPED` |
| Warehouse | `ACTIVE`, `INACTIVE`, `MAINTENANCE` |

Shipment status changes are validated on the backend. The current transitions are:

| Current status | Allowed next status |
|----------------|---------------------|
| `PENDING` | `SCHEDULED`, `ASSIGNED`, `CANCELLED` |
| `SCHEDULED` | `ASSIGNED`, `PENDING`, `CANCELLED` |
| `ASSIGNED` | `IN_TRANSIT`, `PENDING`, `CANCELLED` |
| `IN_TRANSIT` | `OUT_FOR_DELIVERY`, `DELAYED` |
| `OUT_FOR_DELIVERY` | `DELIVERED`, `FAILED_DELIVERY` |
| `DELAYED` | `IN_TRANSIT`, `PENDING`, `CANCELLED` |
| `FAILED_DELIVERY` | `RETURNED`, `IN_TRANSIT`, `PENDING` |
| `DELIVERED`, `CANCELLED`, `RETURNED` | Terminal |

`POST /api/deliveries/{id}/proof` completes the linked shipment through `ShipmentService`, records recipient details, signature, optional photo, GPS coordinates, customer rating/feedback, and remarks, marks matching route stops `COMPLETED`, and updates driver/vehicle assignment metrics. `ShipmentService` and `DeliveryService` are authoritative for the business rules.

## Login and frontend behavior

- `LoginPage` uses a single unified login form (`email` + `password`, with optional 2FA OTP step) and automatically routes authenticated users by backend role (`SUPER_ADMIN` / `ADMIN` / `DISPATCHER` → `/dashboard`, `DRIVER` → `/driver/dashboard`).
- Separate registration (`/register`) supports `DISPATCHER` and `DRIVER` accounts in `PENDING` status until approved by an Admin; Administrators are onboarded exclusively via `SUPER_ADMIN` email invitations.
- Password visibility, Remember Me, Forgot Password OTP flow, and inline validation are built into the auth flow.
- Toast notifications (`ToastProvider`) deduplicate identical active notifications and cap the visible stack to prevent repeated error stacking during reconnects.
- Desktop uses a two-panel auth layout; tablet and mobile collapse cleanly into a single-column scrollable layout.
- Authentication state is managed by `AuthContext`, and real-time operational refreshes use SSE (`opsSync.js`) alongside the shared Axios bearer token client.

## Troubleshooting

| Symptom | Check |
|---------|-------|
| Frontend cannot reach the API or reports CORS errors | Confirm the backend is listening on `8080`, the API base URL is correct, and the browser origin matches `CorsConfig` (`http://localhost:5173` by default). |
| Login returns `401` or a protected page redirects to login | Verify user account credentials and that the account is active; if using a bootstrap account, ensure `FLEETOPS_BOOTSTRAP_ADMIN_*` was set on initial startup. |
| Maven reports Java version or class-file errors | Verify `java --version` and `mvn --version` use JDK 25 or newer; run `mvn clean` before recompiling. |
| Map tiles do not appear | Check network access to OpenStreetMap tile servers. |
| Browser route navigation does not work | Use the Vite dev server or `npm run preview`; opening `index.html` directly does not provide SPA routing. |

---

## License

This project is a demonstration application for educational purposes.
