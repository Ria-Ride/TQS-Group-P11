# TQS-Group-P11 — Ria Ride

[![CI](https://github.com/Ria-Ride/TQS-Group-P11/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Ria-Ride/TQS-Group-P11/actions/workflows/ci.yml?query=branch%3Amain)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Ad-Qualquer-Coisa_TQS-Group-P11&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=Ad-Qualquer-Coisa_TQS-Group-P11)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=Ad-Qualquer-Coisa_TQS-Group-P11&metric=coverage)](https://sonarcloud.io/component_measures?id=Ad-Qualquer-Coisa_TQS-Group-P11&metric=coverage)

## 1. Project abstract

**Ria Ride** is a light-mobility fleet-as-a-service platform developed for the
*Teste e Qualidade de Software* (TQS) course at Universidade de Aveiro, 2026.

**Concretization — tourist mobility.** A specialized operator provides a fleet of e-bikes and
e-scooters to a hotel group in Aveiro. Visitors buy day or multi-day passes (discounted when
staying at a partner hotel), find available vehicles at hubs near points of interest and return
them at any hub with room, without an institutional account. The operator
manages the fleet, its maintenance and the rebalancing of vehicles between hubs, while the client
defines the rules of use and follows SLAs and usage KPIs. Tourism-specific challenges include pass
pricing and validity, guest users, seasonal demand peaks and a multilingual interface.

## 2. Project team

| Member          | Role                         |
|-----------------|------------------------------|
| Miguel Neto     | Product Owner / Developer    |
| Diogo Silva     | Team Coordinator / Developer |
| Fernando Santos | QA Engineer / Developer      |
| Bernardo Reis   | DevOps Master / Developer    |

Roles: Team Coordinator, Product Owner, QA Engineer, DevOps Master. Every member is also a Developer.

## 3. Project bookmarks

| Resource                              | Link |
|---------------------------------------|------|
| Jira backlog                          | [Click here](https://tqs-group11.atlassian.net/jira/software/projects/KAN/boards/1/backlog) |
| Related repositories                  | [Fleet telemetry simulator](https://github.com/o-reis/tqs-telemetry-simulator) (own CI, image on GHCR) |
| API documentation (OpenAPI/Swagger)   | [Swagger UI](http://deti-tqs-01.ua.pt/api/swagger-ui.html) (UA network or VPN only) |
| Static analysis dashboard (SonarQube) | [Click here](https://sonarcloud.io/project/overview?id=Ad-Qualquer-Coisa_TQS-Group-P11) |
| Observability dashboard (Grafana)     | Production: http://deti-tqs-01.ua.pt:3000, staging: http://deti-tqs-01.ua.pt:3001 (UA network or VPN only, no account needed to view), see [docs/deployment.md](docs/deployment.md#observability-d6) |
| Open data feed (GBFS v3.0)            | `<deployed application>/api/gbfs/v3/gbfs.json`, see [Open data feed](#open-data-feed-gbfs-t9) |
| Deployed application                  | Production: http://deti-tqs-01.ua.pt, staging: http://deti-tqs-01.ua.pt:8081 (UA network or VPN only), how it is deployed: [docs/deployment.md](docs/deployment.md) |
| Product Specification report          | [docs/](docs/) |
| QA Manual                             | [docs/](docs/) |

## Repository structure

```
README.md
AGENTS.md            agent instructions (AI2)
.github/             workflows, pull request template
docs/                reports (PDF), presentation, testing notes (docs/testing/)
docker-compose.yml   whole stack as code: the eight services
docker-compose.deploy.yml   overlay for staging and production (images from GHCR)
.env.example         variable names for .env (copy, then set the values)
deploy/              deploy, smoke check and demo account scripts
scripts/             CI helpers (throwaway .env, Xray import)
proj/backend/        Spring Boot (Java 21) backend
proj/frontend/       web UI (React, Vite, TypeScript; nginx in the container)
proj/payment-gateway/  simulated payment gateway (Spring Boot)
proj/broker/         MQTT broker image (Eclipse Mosquitto)
proj/prometheus/     metrics and SLO alert rules
proj/grafana/        dashboards as code
proj/e2e/            Playwright end-to-end and accessibility tests
proj/load/           k6 load, stress and soak tests
proj/simulator/      fleet telemetry simulator: separate repository, cloned here, git-ignored
```

## Running locally

Requires Docker with Docker Compose. Nothing else (no local Java, Maven or Node).

```bash
cp .env.example .env          # then edit .env: set your own database password and APP_JWT_SECRET
openssl rand -base64 48       # generates a value for APP_JWT_SECRET (at least 32 bytes)
docker compose up --build     # the whole stack, with simulator, Prometheus and Grafana
```

Never commit `.env`. Compose refuses to start when `APP_JWT_SECRET` is not set.

The first platform admin comes from `ADMIN_EMAIL` and `ADMIN_PASSWORD` (and optionally
`ADMIN_NAME`) in `.env`. At startup the backend creates that ADMIN account if no account has that
e-mail; an existing account is never changed. Without the variables no admin is created and a
warning is logged. Admin roles are changed directly in the database, never through the API.

Open http://localhost (or the `FRONTEND_PORT` set in `.env`). Without a session the login page opens;
from there you can create a guest account. Nginx serves the app and forwards `/api/*` to the backend,
so the browser talks to one origin only (no CORS). `docker compose down` stops the stack and keeps the
data; `docker compose down -v` also deletes the database volume.

### Telemetry

The stack also runs an MQTT broker (Eclipse Mosquitto) and the fleet telemetry simulator (a pinned
release of its public image). The simulator publishes a reading for each of its 20 vehicles every
10 seconds, as in its contract 1.0.0, and the backend applies them: battery, position and lock
state of each vehicle, shown by `GET /vehicles`. A reading is discarded and logged (BR17) when the
battery is outside 0 to 100, the vehicle is unknown, or its timestamp is not newer than the last
one. At start-up the backend registers the simulator's hubs and vehicles (the demo fleet), because
a reading is only applied to a vehicle the platform knows.

| Setting (environment variable) | Default | Meaning |
| --- | --- | --- |
| `APP_TELEMETRY_ENABLED` | `false` (Compose: `true`) | Receive telemetry from the broker |
| `APP_TELEMETRY_HOST`, `APP_TELEMETRY_PORT` | `localhost`, `1883` (Compose: `broker`) | The MQTT broker |
| `APP_TELEMETRY_USERNAME`, `APP_TELEMETRY_PASSWORD` | empty | Broker credentials; empty connects without |
| `APP_TELEMETRY_CLIENT_ID` | generated | MQTT client id; unique per broker |
| `APP_TELEMETRY_FLEET_ID` | `fleet-01` | The only fleet the platform listens to |
| `APP_DEMO_SEED_FLEET` | `false` (Compose: `true`) | Register the simulator's hubs and vehicles at start-up. Set both this and `APP_TELEMETRY_ENABLED` to `false` in `.env` for a run that must start with an empty fleet |
| `SIMULATOR_VERSION`, `SIMULATOR_SCENARIO_FILE` | `1.1.2`, `ria-ride.yml` | Which simulator release and scenario Compose runs |

**Commands to vehicles (US04).** When a ride starts, the backend sends the vehicle an `unlock`
command on `fleet/{fleetId}/vehicles/{vehicleId}/commands/unlock` (QoS 1, not retained), as in the
simulator contract, over the same MQTT connection as telemetry. It does not wait for the answer.
Each command carries an `expiresAt`, `app.telemetry.command-ttl` after it is sent (default `PT30S`),
so a command delayed in the broker is rejected by the vehicle instead of applied late. With
telemetry off, commands are only logged and rides still start.
### Maintenance tickets

A reading with a fault code opens a maintenance ticket (US10), due 24 hours later, and an Available
or Reserved vehicle goes to Maintenance; the fault repeated by later readings opens no other ticket.
A ride is not interrupted by a fault, but a vehicle whose ride ends with a ticket still open stays
at that hub in Maintenance instead of being offered again.
Operators see the open tickets, open one by hand and assign field technicians at
`/operator/tickets` ("Maintenance tickets" on the home page). A vehicle with an open ticket cannot
be activated. Field technicians (operators with `fieldTechnician` set) see their own tickets at
`/technician/tickets` ("My tickets"), late ones marked, start the work and close the ticket with the
work done (US11); closing the last open ticket of a vehicle in Maintenance returns it to Available.
Operators and admins run their morning check at `/operator/dashboard` ("Operator dashboard" on
the home page, US12): how many vehicles are in each state, each hub with its vehicles per state,
nearly empty hubs (Available vehicles at most 20 % of the capacity, BR24) and full ones (BR14)
marked, and the open tickets with their deadline, state and technician, late ones marked. The
fleet status comes from `GET /fleet/overview`.
To watch it happen, run the simulator scenario with scripted faults by adding
`SIMULATOR_SCENARIO_FILE=classpath:scenarios/ria-ride-faults.yml` to `.env`: about 30, 60 and 90
seconds after the simulator starts, `bike-0001`, `scooter-0001` and `bike-0002` report a fault.

| Setting (environment variable) | Default | Meaning |
| --- | --- | --- |
| `APP_MAINTENANCE_SLA_HOURS` | `24` | Contracted repair time (BR19): a ticket is due its opening time plus this; must be positive |

To work on the fleet telemetry simulator, clone its repository into `proj/simulator` (that folder
is git-ignored here, so the two repositories stay separate):

```bash
git clone https://github.com/o-reis/tqs-telemetry-simulator.git proj/simulator
```

## Tests

| Part | Command (run in the folder) | What runs |
| --- | --- | --- |
| Backend (`proj/backend`) | `./mvnw clean verify` | Unit tests, integration tests (Testcontainers), Cucumber scenarios, JaCoCo, Spotless |
| Frontend (`proj/frontend`) | `npm test` | Vitest + Testing Library (jsdom) |
| End-to-end (`proj/e2e`) | `BASE_URL=http://localhost sh ./mvnw -B test` | Playwright journeys and accessibility checks against the running stack |

Backend integration tests and Cucumber scenarios need Docker running. Gherkin features are in
`proj/backend/src/test/resources/features`.

The end-to-end tests need the whole stack running (`docker compose up --build --detach --wait`)
and the admin account of `.env` in the environment (`set -a; . ./.env; set +a` at the repository
root). They are not part of the default build: the *Extended tests* workflow runs them on every push
to `main`, every night and on request. The k6 load test of the SLOs (T5) runs every night and on
request, and the stress and soak tests (T10) on request; see
[`proj/load/README.md`](proj/load/README.md).

`AccessMatrixApiIT` checks every (endpoint, caller) pair of the access matrix over HTTP and fails
when an endpoint of the API has no row in it. The pairwise-testing (T7) evaluation for that matrix
is in [`docs/testing/pairwise-access-matrix.md`](docs/testing/pairwise-access-matrix.md).

### Accessibility (T8)

Every page of the web UI is checked with [axe](https://github.com/dequelabs/axe-core) against WCAG
2.1 A and AA (`proj/e2e`, package `accessibility`): each route, as every role that can open it
(anonymous, tourist, operator, field technician, client manager, admin), on a desktop and on a
phone. A **serious or critical** violation fails the check; minor and moderate ones are reported.
A route added to `App.tsx` with no accessibility check fails `UiRoutesTest`. Each run writes one
JSON report per page and a summary table to `proj/e2e/target/axe-reports`; the *Extended tests*
workflow shows the table on the run page and keeps the reports as the `accessibility-report`
artifact.

axe checks the state each page opens in, with data prepared through the API (no rides); dialogs
and form errors are not checked by it. In the frontend, `theme.test.ts` checks the contrast of every
colour pair the UI uses, computed from `theme.css`.

## API

### Errors

Every error is a [problem details](https://www.rfc-editor.org/rfc/rfc9457) body
(`application/problem+json`, also when the client asks for HTML) with `status`, `detail` and an
`errors` map of field → message, empty when no field is at fault. The `detail` never echoes the
values sent or names server internals.

This includes the errors Spring MVC raises around a controller (KAN-734): an id or parameter of the
wrong type is `400` on that field, a body that cannot be read is `400`, a method the endpoint does
not support is `405` (with an `Allow` header) and a body in a media type it does not read is `415`.
A path that is not in the access matrix is `403` (see Access control below); under `/admin/`, an
admin gets `404` for a path that does not exist.

Text with a NUL character (U+0000), which PostgreSQL cannot store, is refused before it reaches the
database (KAN-735): `400` on the field that held it, with the message "must not contain the NUL
character". In a JSON body the field is its JSON path (e.g. `email`, or `stops[1].name` inside a
list); in a query parameter, path variable or header, its name.

### Authentication

| Endpoint | Body | Success | Errors |
| --- | --- | --- | --- |
| `POST /auth/guest` | `name`, `email`, `password` | `201` | `400` invalid field, `409` e-mail in use |
| `POST /auth/login` | `email`, `password` | `200` | `400` missing field, `401` invalid credentials |

Both return `{ "userId", "accessToken", "tokenType": "Bearer" }`. Errors are problem details
(see Errors above).

**Access token**: JWT signed with HS256. Claims: `sub` (user id, UUID), `role`
(`END_USER`, `OPERATOR`, `CLIENT_MANAGER`, `ADMIN`), `iat`, `exp`. Valid for
`app.jwt.time-to-live` (default `PT1H`, 1 hour), with no clock skew and no refresh token.
Send it as `Authorization: Bearer <token>`.
The signing key comes from the `APP_JWT_SECRET` environment variable (at least 32 bytes).
Never commit it.

Rules: e-mails are case-insensitive. Passwords have 8 characters to 72 bytes (BCrypt limit).
Unknown e-mail and wrong password give the same 401.

On every request the account is read from the database: a token of a deactivated or deleted
account gets `401`, and the role comes from the database, not from the token's `role` claim, so a
role change applies at once. A deactivated account cannot log in (same `401` as wrong credentials).

### Access control (BR23)

Which role may call which endpoint is defined in the access matrix,
[`proj/backend/src/test/resources/security/access-matrix.csv`](proj/backend/src/test/resources/security/access-matrix.csv)
(`Y` allowed, `N` denied, `OWN` own resource only), and enforced in `SecurityConfiguration`.
`ADMIN` is allowed everywhere. Paths that are not in the matrix are denied to everyone.

- No token, an invalid or expired token, or the token of a deactivated account: `401`, with a
  `WWW-Authenticate: Bearer` header.
- A valid token without permission: `403`.

Both use the same problem-details body as the other errors.

**Adding an endpoint:** add its row to the matrix, add its rule to `SecurityConfiguration` and, if
the resource belongs to a user, add its path to `OWNERSHIP_CHECKED` in `AccessMatrixApiIT`. CI
fails until the matrix and the code agree.

### Users

| Endpoint | Success | Errors |
| --- | --- | --- |
| `GET /users/{id}` | `200` with `id`, `name`, `email`, `role` | `401` missing, invalid or expired token; `403` not your own account, unless you are an `ADMIN` (BR23) |

Every endpoint except registration, login, `/actuator/health` and `/error` requires a bearer token.

### Admin accounts (US13)

Only for `ADMIN`. Responses never include the password.

| Endpoint | Body | Success | Errors |
| --- | --- | --- | --- |
| `GET /admin/users` | — | `200`, ordered by name | — |
| `POST /admin/users` | `name`, `email`, `password`, `role`, `fieldTechnician` (optional, default `false`) | `201` | `400` invalid field, `409` e-mail in use or role `ADMIN` |
| `PATCH /admin/users/{id}/role` | `role`, `fieldTechnician` (optional, default `false`) | `200` | `400` invalid field, `404` unknown account, `409` admin account, role `ADMIN`, (on `tickets`) a technician with tickets in progress who would stop being one, or (on `ride`) a tourist with a ride in progress who would stop being one |
| `PATCH /admin/users/{id}/status` | `active` | `200` | `400` missing `active`, `404` unknown account, `409` admin account, or deactivating (on `tickets`) a technician with tickets in progress or (on `ride`) a tourist with a ride in progress; a reservation does not block it, it expires on its own |

Each returns `{ "id", "name", "email", "role", "fieldTechnician", "active" }`. Only an `OPERATOR`
can be a field technician (BR20, also enforced by a database constraint). Admin accounts cannot be
created, changed or deactivated through the API.

### Bookings (US04)

| Endpoint | Body | Success | Errors |
| --- | --- | --- | --- |
| `POST /bookings` | `vehicleId`, `plannedEnd` (UTC instant), `paymentToken` | `201` with the Active booking and `Location: /bookings/{id}` | `400` on `plannedEnd` (not after now, above the longest booking, or after the end of the Pass) or a missing field; `402` on `deposit` (declined); `404` unknown vehicle; `409` on `vehicleId` (not available, not enough battery), `pass` (no valid Pass for the type) or `booking` (another ride in progress); `504` on `deposit` (no answer in time) |
| `GET /vehicle-types` | — | `200` with each vehicle type, its `deposit` and `currency` | — |

`POST /bookings` is for `END_USER` (and `ADMIN`); the booking is always the caller's. It starts a
ride now, in this order: the rules of use are checked (BR1, BR2, BR4 to BR6); the deposit of the
vehicle's type is held at the payment gateway (BR11); then, in one transaction, the account and the
vehicle are locked, the rules are checked again, the vehicle goes InUse and the booking is stored
with a copy of the rules in force (BR21). A refused or failed start keeps no deposit. Of several
simultaneous requests for one vehicle exactly one succeeds (BR3); see "Concurrency" in
[`docs/architecture.md`](docs/architecture.md). The vehicle is then asked to unlock.

The returned booking has `id`, `state`, `vehicleId`, `passId`, `startHubId`, `plannedStart`,
`plannedEnd`, `startedAt`, `deposit` and `currency`.

**Rules of use** are kept in the database as versions (BR21). Version 1 is created by the Flyway
migration `V10__create_rules_of_use.sql` with the values below; the client manager changes them in
the web UI (US14), and a booking keeps the version in force when it was made.

| Rule of use | Initial value | Business rule |
| --- | --- | --- |
| Minimum battery, and battery per started 30 minutes | 20 %, 5 % | BR1 |
| Longest booking | 8 h | BR5 |
| Start window of a reservation | 15 min | BR7 (US05) |
| Deposit: e-bike, e-scooter | 20.00 €, 30.00 € | BR11 |
| Overtime: grace period, block, price per block | 5 min, 15 min, 1.50 € | BR12 (US06) |
| Repositioning window after a refused return at a full hub | 10 min | BR15 (US06) |

The payment gateway simulates deposits too: `POST /authorizations` holds an amount,
`/authorizations/{key}/capture` takes part of it and gives the rest back, and
`/authorizations/{key}/release` gives it all back. The test card decides the answer
(`tok_approve`, `tok_decline`, `tok_timeout`, which holds the amount but answers late).

### Tourist dashboard (US07)

| Endpoint | Query | Success | Errors |
| --- | --- | --- | --- |
| `GET /users/me/bookings` | `page` (from 0, default `0`), `size` (1 to 50, default `10`) | `200` with `ongoing` and `past` | `400` on `page` (below 0) or `size` (out of range) |

For `END_USER` (and `ADMIN`), always on the caller's own bookings (BR23). `ongoing` lists the Active
and Reserved bookings; `past` is one page (`items`, `page`, `size`, `totalItems`, `totalPages`) of
the Completed, Cancelled and Expired ones, latest planned start first. Each booking has its
`vehicle` (`code`, `type`), `startHub` and `endHub` (`code`, `name`), the period, `elapsedSeconds`
(Active only, from the platform clock), `lateMinutes` and `overtimeCharge` (Completed only; a
started minute counts as a whole one, BR12), `cancelReason` and the `deposit` as the payments table
records it: `HELD` (ongoing, or a settlement that did not go through yet), `CAPTURED` or `RELEASED`,
with `captured` and `released`; `total` is the amount captured (BR13). States, cancellation reasons
(`TOURIST`, `VEHICLE_FAULT`) and deposit statuses are stable codes for the frontend to translate.
The deposits, hubs and vehicles of the bookings shown are read in one query each.

### Open data feed: GBFS (T9)

The fleet is published as a [GBFS v3.0](https://github.com/MobilityData/gbfs/blob/v3.0/gbfs.md)
feed, so trip planners can show the Ria Ride hubs and what they hold. It is read only, needs no
token (anyone may read it, the access matrix says `Y` for every caller) and is made from the
current state at each request. Through nginx it is at `/api/gbfs/v3/`, with
`Access-Control-Allow-Origin: *` so that sites on other origins can read it.

| File | What it holds | ttl |
| --- | --- | --- |
| `gbfs.json` | Discovery: the absolute URL of every other file | 60 s |
| `system_information.json` | `ria-ride`, name, languages `pt`, `en`, `de` (US16), `Europe/Lisbon`, `24/7`, contact | 60 s |
| `vehicle_types.json` | `e_bike` (bicycle, electric assist) and `e_scooter` (standing scooter, electric), nominal range, names as in the UI | 60 s |
| `station_information.json` | Each hub as a virtual station: hub code as `station_id`, name, position, capacity | 60 s |
| `station_status.json` | Per hub: vehicles available in total and per type, free slots as docks available, `is_returning` false when full | 0 |

Mapping decisions (recorded in the Product Specs): a hub is a **virtual station** (an area where
vehicles are parked and lock themselves, with no docks); its capacity limits how many vehicles it
holds (BR14), so its free slots are published as `num_docks_available`. A vehicle counts as
available exactly when the US02 search marks it bookable (BR1, BR2), because the count is made
from that search. Timestamps are RFC 3339 in UTC. Only hubs and vehicle types are published: no
vehicle ids or positions (`vehicle_status.json` is not published, so nobody can follow a ride) and
no personal data. The system facts are `app.gbfs.*` in `application.properties`.

Tests:

- `GbfsFeedContractApiIT` (T9): every file, fetched without a token, is validated against the
  official GBFS v3.0 JSON schema of the same name, formats included (`date-time`, `email`). The
  schemas are copied unchanged in `src/test/resources/gbfs/v3.0`, with their source commit.
- `GbfsStationStatusApiIT`: the station status of every hub matches the US02 search of that hub,
  also after the fleet changes.
- `GbfsFeedPrivacyApiIT`: no file holds a vehicle id or code, or an account's id, name or email.
- `GbfsFeedMapperTest` and `HubAvailabilityUseCaseTest`: the mapping and the counting.
- `deploy/smoke.sh`, after every deploy: the feed answers through nginx without a token, with the
  CORS header, the security headers and the public `/api` prefix in its URLs.

## Frontend

React + Vite + TypeScript with React Router. Pages: guest registration (`/register`), login
(`/login`), home (`/`, requires a session), account management (`/admin/users`, for admins only:
list, create, change role, activate or deactivate, which asks for confirmation first; the home
page links to it for admins), pass
purchase (`/passes/buy`), vehicle search (`/vehicles/search`) and the tourist's rides (`/bookings`,
US07): the active ride with its elapsed time going on live, the reservations to start or cancel, and
the history with each ride's hubs, overtime, deposit and total, loading more on request. On the
search page a tourist selects a bookable vehicle and starts a ride: ride duration, the deposit of
the vehicle's type (shown before confirming) and a test card; refusals are explained in words for
tourists. It uses the Ria Ride palette and the Outfit font (served from our own origin with
Fontsource). The colours are CSS variables in `proj/frontend/src/styles/theme.css`, checked for WCAG
AA contrast by `theme.test.ts`; on screen the brand orange is a little darker (`#d8571e`) than in
the brand sheet, to reach 3:1 on the page background. Wide tables scroll inside `TableScroll`, a
named region that takes the keyboard focus. The access token is kept in `sessionStorage` for as
long as the tab is open.

## Contributing

All changes go through a Pull Request from a feature branch named after the Jira story
(`KAN-XX-short-description`). Direct pushes to `main` are blocked; merging requires at least one
approval from another team member.

### Dependency vulnerability scanning

Dependencies are checked for known vulnerabilities (Q3) in two ways:

- **On every pull request**, the [Dependency review](.github/workflows/dependency-review.yml)
  workflow fails when the PR adds or upgrades to a runtime dependency with a known
  vulnerability of **high or critical** severity, and posts a summary comment on the PR.
  It is a required check, so such a PR cannot be merged.
- **On `main`**, Dependabot alerts report vulnerabilities already in the code, in the
  repository's *Security* tab. Dependabot also opens security-fix PRs, and, every Monday,
  grouped version-update PRs for Maven, npm, GitHub Actions, Dockerfile base images and Compose images
  ([configuration](.github/dependabot.yml)).

Limitation: inside a pull request, the review sees changes to direct Maven dependencies
in `pom.xml`. A vulnerable transitive dependency that comes in indirectly (for example,
with a Spring Boot upgrade) is reported by Dependabot alerts after the merge.
The frontend's `package-lock.json` lists every package, so npm has no such gap.

### Container image scanning and DAST

Images, Dockerfiles and the running application are scanned for security problems (Q6):

- **Container images** ([Container scan](.github/workflows/container-scan.yml)), with
  [Trivy](https://trivy.dev/), on every pull request, on `main` and every Monday:
  - our images (backend, frontend, payment gateway, broker, Prometheus, Grafana) are built without
    being pushed and scanned;
  - the third-party images of `docker-compose.yml` (database, simulator) are scanned at the
    versions pinned there;
  - every Dockerfile is checked for misconfigurations (for example, running as root).

  A **fixable CRITICAL or HIGH** vulnerability, or a CRITICAL/HIGH misconfiguration, fails the
  `container-scan` check, which is required on `main`. Every finding, of any severity, appears in
  the repository's *Security* tab. The scan of one image is the reusable action
  [`.github/actions/trivy-image`](.github/actions/trivy-image/action.yml), which the delivery
  pipeline runs between building an image and pushing it.
- **Running application** ([DAST](.github/workflows/dast.yml)), with [ZAP](https://www.zaproxy.org/),
  on `main`, every Monday, on request, and on pull requests that change the DAST setup or
  `nginx.conf`. The whole stack is started with Docker Compose; ZAP runs a passive scan of the web UI
  and an active, authenticated scan of every endpoint in the OpenAPI description. A **High** risk
  alert fails the job, and so does a rule marked `FAIL` in `.zap/rules.tsv`: for example an API
  response that is not JSON (rule 100001, KAN-734). Every alert is listed in the run summary and
  the HTML/JSON reports are kept for 14 days.

**Accepted findings.** A finding that cannot be fixed yet, or does not apply, is accepted with a
written reason and a review date: Trivy in [`.trivyignore.yaml`](.trivyignore.yaml), ZAP in
[`.zap/rules.tsv`](.zap/rules.tsv) (columns separated by tabs). After its review date a Trivy entry
stops applying and the finding fails the scan again. In `.zap/rules.tsv` a rule can also be made
stricter: `FAIL` fails the job when the rule is raised, and `OUTOFSCOPE` (a URL regex in the third
column) keeps a rule off some URLs, such as the web UI pages, which are HTML by design.

**Base images** are updated by Dependabot (minor and patch versions; major versions are a team
decision). The runtime images also run `apk upgrade` when they are built, so Alpine fixes arrive
before the base image is rebuilt.

Run the image scan locally (Trivy installed):

```bash
docker compose build
trivy image --severity HIGH,CRITICAL --ignore-unfixed --ignorefile .trivyignore.yaml tqs-group-p11-backend
trivy config --severity HIGH,CRITICAL proj/
```