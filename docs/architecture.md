# Architecture notebook (draft)

Sections 4.1, 4.3 and 4.4 of the Product Specification report. Diagrams are Mermaid, versioned in this file, except the deployment diagram, which is PlantUML in [deployment.puml](deployment.puml).

## 4.1 Key requirements and constraints

The characteristics below drive the structure of the system. SLO values live in section 4.2.

| ID | Driver | Consequence for the design |
|----|--------|----------------------------|
| K1 | **Interoperability**: the fleet telemetry simulator is a separate service, and a simulator supplied by the teaching staff must be able to replace ours | Telemetry enters through one port with one adapter. The core knows nothing about MQTT or the message format |
| K2 | **Interoperability**: payments go through a simulated gateway running as a separate service | One port and adapter; a fake adapter for tests and demos |
| K3 | **Consistency**: two users may try to book the same vehicle at the same time, and telemetry keeps arriving while users book | A vehicle state change is a single atomic operation owned by one module (Fleet). It checks the vehicle state, the minimum battery and the hub capacity inside the operation, not only in the search. Telemetry and bookings go through the same operation |
| K4 | **Performance**: booking latency and telemetry lag are bounded (SLOs, section 4.2) | Telemetry is processed outside the request path; metrics exposed for k6 and monitoring |
| K5 | **Testability**: TDD, unit tests without a database or broker, time-dependent rules (pass validity, overtime, windows) | Business logic is free of Spring, JPA and MQTT. Time comes from an injected `Clock` |
| K6 | **Security**: four roles (end user or guest, operator, client manager, admin), guest personal data, payments. A field technician is an operator account with a `fieldTechnician` flag | Role-based access enforced in the API layer; payment data never stored beyond what the gateway returns |
| K7 | **Usability**: tourists use phones, several languages | One web UI over one REST API; texts are translated in the UI |
| K8 | **Modifiability**: optional later features (notifications, suggested routes, GBFS feed, identity provider) | They plug into existing ports without changing the core |
| K9 | **Deployability**: containers, CI/CD, staging and production | One backend container plus broker, database, telemetry simulator and payment gateway containers |
| K10 | **Measurability**: availability against the SLA and utilization are computed from how long vehicles stay in each state | Fleet records every state change in the state history that the KPIs read |

Constraints: Java 21, Spring Boot, PostgreSQL, React web UI, Docker; a team of four and five one-week iterations, so the structure favours the simplest option that satisfies K1–K10.

## 4.3 Architecture view

### System architecture

**Style: hexagonal architecture (ports and adapters), as a modular monolith.** The application is one deployable unit. Its core (domain and use cases) defines **ports**: Java interfaces that say what the core offers (inbound ports) or needs (outbound ports). **Adapters** connect the outside world to those ports: REST, MQTT, database, payment gateway, scheduled jobs and metrics. Dependencies point inwards only: adapters know the core, the core knows no adapter. The core is split into **feature modules**, each owning its data and rules.

```mermaid
flowchart LR
  UI["Web UI"]
  TP["Trip planners"]
  SIM["Fleet simulator"]
  GW["Simulated<br/>payment gateway"]
  DB[("PostgreSQL")]
  PROM["Prometheus"]

  subgraph IN["Inbound adapters"]
    REST["REST API"]
    GBFSAD["GBFS feed"]
    JOBS["Scheduled jobs"]
    MQTTIN["MQTT telemetry<br/>subscriber"]
  end

  subgraph CORE["Core: domain and application"]
    TPORT(["TelemetryIngestionPort"])
    ACC["Accounts and Access"]
    RULES["Client Rules and KPIs"]
    BOOK["Passes and Booking"]
    MAINT["Maintenance"]
    FLEET["Fleet"]
    BILL["Billing"]
    PPORT(["PaymentPort"])
    CPORT(["VehicleCommandPort"])
    MPORT(["TechnicalMetricsPort"])
    RPORT(["Repository ports<br/>(every module)"])
  end

  subgraph OUT["Outbound adapters"]
    PAYAD["Payment gateway<br/>adapter"]
    CMDAD["MQTT command<br/>publisher"]
    METAD["Micrometer<br/>metrics"]
    DBAD["JPA persistence"]
  end

  UI -- HTTP --> REST
  TP -- HTTP --> GBFSAD
  SIM -. "MQTT, through the broker" .-> MQTTIN

  REST --> ACC
  REST --> RULES
  REST --> BOOK
  REST --> MAINT
  REST --> FLEET
  GBFSAD --> FLEET
  JOBS --> BOOK
  MQTTIN --> TPORT --> FLEET

  BOOK --> FLEET
  BOOK --> BILL
  BOOK --> RULES
  MAINT --> FLEET
  MAINT --> ACC
  RULES -- KPIs read --> FLEET

  BILL --> PPORT --> PAYAD -- HTTP --> GW
  BOOK --> CPORT
  MAINT --> CPORT
  CPORT --> CMDAD -. "MQTT, through the broker" .-> SIM
  RULES --> MPORT --> METAD
  PROM -- scrapes --> METAD
  CORE ~~~ DBAD
  RPORT --> DBAD -- JDBC --> DB
```

Solid arrows are calls; dotted arrows are MQTT messages. For readability, the diagram leaves out the demo job and the ports between modules, listed below.

When one module must react to another without depending on it, the module that needs the reaction owns a small **port**, and the other module implements it. Dependencies between modules therefore form no cycles. Reactions happen in the same transaction as the change that causes them, so there is no domain event bus. Read-only views (the KPIs, the dashboards, the GBFS feed) read the repositories of the modules they report on and change nothing.

| Interaction | Port, owned by | Implemented by | Why a port |
|-------------|----------------|----------------|------------|
| A telemetry reading reports a fault | `FaultReportListener`, Telemetry (Fleet) | Maintenance (`OpenFaultTicketUseCase`): opens the ticket (BR20) and sends the vehicle to Maintenance (BR18) | Telemetry must not depend on Maintenance. The listener is called inside the transaction that applied the reading, with the vehicle locked |
| A fault hits a Reserved booking | `FaultBookingCancellation`, Maintenance | Passes and Booking (`FaultReservationCancellation`): cancels the booking with reason "vehicle fault" and releases its deposit through Billing | Maintenance must not depend on Booking, which already depends on Fleet |
| A vehicle is activated or retired | `OpenTickets`, Fleet | Maintenance (`TicketsOfVehicle`): tells whether the vehicle has open tickets, and cancels them on retirement (BR16) | Fleet must not depend on Maintenance, which already depends on Fleet |
| A vehicle must unlock, lock or forget a fault | `VehicleCommandPort`, Fleet | Simulator adapter (`MqttVehicleCommandPublisher`) | Booking (start and end) and Maintenance (ticket closed) command the vehicle without knowing MQTT (K1) |
| KPIs and dashboards | Repositories of Fleet (state history), Booking and Maintenance | Client Rules and KPIs (`ClientKpiUseCase`), operator dashboard | Read side only. Fleet records every state change and needs to know nothing about KPIs |
| Technical metrics | `TechnicalMetricsPort`, Client Rules and KPIs | Metrics adapter (`MicrometerTechnicalMetrics`) | The core compares the values with the SLOs and knows nothing about Micrometer |

| Module | Responsibility |
|--------|----------------|
| Accounts and Access | Guest and registered accounts, roles (end user, operator with an optional `fieldTechnician` flag, client manager, admin), authentication |
| Fleet | Vehicles, hubs, vehicle lifecycle, relocation of vehicles between hubs (rebalancing), applying telemetry readings, state history, hub capacities. The only module that defines the vehicle lifecycle (the table of allowed transitions): it checks state, minimum battery and hub capacity inside one atomic operation, locking the vehicle and then the hub. Maintenance applies two of these transitions (to Maintenance on a fault, back to Available when the last open ticket is closed) to a vehicle it has locked. Reads the minimum battery from Client Rules |
| Passes and Booking | Pass types and passes, stay codes issued by the client and redeemed by guests, bookings and immediate starts, ending a booking at a hub, expiry and cancellation. Reads which vehicle types a pass allows from Client Rules |
| Billing | Pass price and stay discount, pass payment, deposit authorization, overtime charge, capture and release of the deposit; talks to the payment gateway through `PaymentPort` |
| Maintenance | Maintenance tickets with SLA deadlines, assignment to field technicians, closing. Two entry points: `FaultReportListener` (a reading with a fault) and a REST endpoint for operators (faults the simulator cannot detect). A vehicle cannot have two open tickets for the same fault (also checked by a partial unique index): a repeated fault reading opens nothing, and a manual ticket on a covered fault is refused with the id of the open ticket. On a new ticket it applies Fleet's own fault transition (Available or Reserved to Maintenance) to the vehicle, which the caller has locked. Retiring a vehicle cancels its open tickets (Fleet asks through `OpenTickets`), and faults of a Retired vehicle open no ticket. Field technicians see their open tickets, nearest deadline first, and start and close only their own; closing records the work done, and the last open ticket of a vehicle in Maintenance closed returns it to Available |
| Client Rules and KPIs | Configuration set by the client: maximum booking duration, minimum battery and battery used per 30 minutes of riding (per vehicle type), vehicle types per pass type, deposit amounts, overtime and window parameters, SLA targets. Also the business and technical KPIs |
| Routes (not built) | Suggested routes between hubs. Planned as low priority and not delivered |
| Notifications (not built) | Booking confirmation, end-of-use reminder, SLA breach alert, booking cancellation. Not delivered: the user sees a cancellation and its reason in the dashboard |

The GBFS feed is an inbound adapter over Fleet, not a module. Rules are enforced by architecture tests (ArchUnit): the core imports no adapter or framework type, and modules call each other only through their public interfaces.

### Modules interaction

Core flow, scenario S1: a guest buys a day pass, books an e-bike, rides while telemetry arrives, ends the booking at another hub and is charged. It is shown in two diagrams, followed by a third for the fault case. The guest account already exists (`POST /auth/guest` with name, email and password) and the guest holds an access token.

**Buying a pass and starting a booking.** The guest enters a stay code issued by the hotel. The deposit is authorized before any vehicle state change. If the vehicle can no longer be booked, the authorization is released. The vehicle is told to unlock once the booking is stored, without waiting for its answer.

```mermaid
sequenceDiagram
  autonumber
  actor G as Guest (Web UI)
  participant API as REST API
  participant BK as Passes and Booking
  participant RL as Client Rules
  participant FL as Fleet
  participant BL as Billing
  participant GW as Simulated payment gateway
  participant SIM as Fleet simulator

  G->>API: POST /passes (day pass, stay code)
  API->>BK: buy
  Note over BK: stay discount<br/>applied (BR9)
  BK->>BL: charge(price)
  BL->>GW: charge
  alt payment declined or timed out
    GW-->>BL: declined or no answer
    BK-->>G: no pass issued (BR10)
  else payment approved
    GW-->>BL: approved
    BK-->>G: pass issued
  end

  G->>API: GET /hubs/{id}/vehicles?type=E_BIKE
  API->>FL: search(hub, type)
  FL-->>G: vehicles of the hub, each bookable or with the reason why not

  G->>API: POST /bookings (vehicle, planned end)
  API->>BK: start
  BK->>RL: rules of use in force
  Note over BK: booking rules<br/>checked, no locks
  BK->>BL: authorize the deposit (BR11)
  BL->>GW: authorize
  alt deposit declined or timed out
    GW-->>BL: declined or no answer
    BK-->>G: no booking created
  else deposit authorized
    GW-->>BL: authorized
    BK->>FL: startUse(vehicle)
    Note over BK,FL: one transaction: account and vehicle<br/>locked, rules checked again, then InUse
    alt vehicle can no longer be booked
      FL-->>BK: refused
      BK->>BL: release the deposit
      BL->>GW: release
      BK-->>G: booking refused
    else started
      FL-->>BK: started
      BK-)SIM: unlock (MQTT, answer not waited for)
      BK-->>G: booking Active
    end
  end
```

**Telemetry during the ride, ending the booking and charging.** A hub with no free slot refuses the end, and the user is shown nearby hubs with room. The vehicle must confirm that it is locked (up to 10 s); if it refuses or does not answer, the ride stays Active.

```mermaid
sequenceDiagram
  autonumber
  actor G as Guest (Web UI)
  participant API as REST API
  participant BK as Passes and Booking
  participant FL as Fleet
  participant BL as Billing
  participant GW as Simulated payment gateway
  participant SIM as Fleet simulator

  loop every reading during the ride
    SIM-)FL: battery, position, lock state (MQTT, TelemetryIngestionPort)
    Note over FL: reading applied (BR17)
  end

  G->>API: POST /bookings/{id}/end (hub)
  API->>BK: end
  alt hub has no free slot
    Note over BK: first refusal<br/>recorded (BR15)
    BK-->>G: refused, nearby hubs with room listed
  else hub has a free slot
    BK->>SIM: lock (MQTT, VehicleCommandPort)
    alt vehicle refuses or gives no answer in 10 s
      SIM-->>BK: refused or no answer
      BK-->>G: not ended, the ride stays Active
    else locked
      SIM-->>BK: locked
      BK->>FL: endUse(vehicle, hub)
      Note over BK,FL: one transaction: free slot<br/>checked again, vehicle at<br/>the hub, booking Completed
      BK->>BL: settle the deposit (BR12, BR13)
      BL->>GW: capture the overtime charge, release the rest
      BK-->>G: booking summary and charges
    end
  end
```

**Fault reported while a booking is reserved.** Fleet (its telemetry package) tells Maintenance through a port it owns; Maintenance opens the ticket and asks Booking to cancel the reservation, and the user sees the cancellation in the dashboard. Everything up to the cancellation happens in the transaction of the reading, with the vehicle locked, so two readings of the same fault cannot both open a ticket.

```mermaid
sequenceDiagram
  autonumber
  participant SIM as Fleet simulator
  participant MQ as MQTT telemetry adapter
  participant FL as Fleet
  participant MT as Maintenance
  participant BK as Passes and Booking
  participant BL as Billing
  participant GW as Simulated payment gateway

  SIM-)MQ: reading with fault code
  MQ->>FL: TelemetryIngestionPort.report(VehicleReading)
  Note over FL: reading applied,<br/>vehicle locked
  FL->>MT: FaultReportListener.faultReported(vehicle, fault)
  MT->>MT: open ticket, if the fault has none open
  Note over MT: vehicle goes from Available<br/>or Reserved to Maintenance
  MT->>BK: FaultBookingCancellation.cancelReservedBookingOf(vehicle)
  BK->>BK: cancel the Reserved booking (reason: vehicle fault)
  BK->>BL: releaseDeposit
  BL->>GW: release
```

Persistence calls are omitted for readability; every module stores its own state through repository ports.

### Concurrency: one booking per vehicle (BR3)

Several tourists may ask for the same vehicle at the same moment, and one tourist may send two
requests at once (K3). Exactly one booking may win, and every request that loses must give back the
deposit it held (BR11, BR13).

**Mechanism: pessimistic locks on the rows that decide, plus a database constraint as a safety net.**

1. The booking rules are checked first without locks, so most refusals cost nothing and hold no
   money.
2. The deposit is authorized outside any transaction, so no database lock is held while waiting for
   the gateway (up to the read timeout).
3. In one transaction, the account and then the vehicle are locked (`SELECT ... FOR UPDATE`), the
   rules are checked again on the locked rows, the vehicle goes InUse through the Fleet module, and
   the booking and its deposit are stored. A second request for the same vehicle waits on the
   vehicle lock, then finds it InUse and is refused; a second request of the same tourist waits on
   the account lock, then finds the first ride and is refused (BR6).
4. A request refused on the locked rows releases its deposit.

**Lock order.** Always account, then vehicle, then hub (US08 already locks vehicle before hub). No
operation takes them in another order, so two operations never wait for each other (no deadlock).

**Safety net.** A partial unique index allows one Reserved or Active booking per vehicle
(`uk_bookings_ongoing_vehicle`). Through the use case it is never reached; if a future path forgets
the lock, the database still refuses, and the adapter reports it as "vehicle not available", the
same refusal the losers of a race get.

**Alternatives considered.**

| Option | Why not chosen |
|--------|----------------|
| Optimistic locking (`@Version` on the vehicle) | Under a burst of requests most of them fail at commit and would have to retry or report a generic conflict; telemetry also writes the vehicle, so readings would make bookings fail. The pessimistic lock makes losers wait a few milliseconds and get the real reason |
| Database constraint only | Prevents two bookings, but the vehicle state change and the booking would be checked separately, and the loser would learn it only from a constraint error after its vehicle change |
| Application lock (`synchronized`, a map of locks) | Holds only inside one backend instance; the database lock also holds with several instances |

**Evidence.** `BookingApiIT` (real PostgreSQL): 2 and 10 simultaneous requests for one vehicle give
exactly one booking and one held deposit; the 10-request race runs 5 times on every build. One
tourist starting two vehicles at once rides one. The US04 Gherkin scenario runs the same race
through Cucumber.

### External integrations

| Integration | Interface (port) | Protocol | Adapter | How it is tested |
|-------------|------------------|----------|---------|------------------|
| Fleet telemetry simulator | `TelemetryIngestionPort`, owned by the core. It receives a core type `VehicleReading` (vehicle, battery, position or hub, lock state, fault, timestamp) | MQTT, one topic per vehicle, JSON payload (defined by the simulator interface contract) | `MqttTelemetryAdapter` subscribes to the broker, validates the message, translates it to `VehicleReading` and calls the port. A different simulator means a new adapter and no change to the core | Unit tests of the message translation; contract test of the JSON message against its schema; integration test with a broker in Testcontainers and a test publisher; core tests use an in-memory fake that calls the port directly; ArchUnit forbids MQTT types in the core |
| Simulated payment gateway (separate service) | `PaymentPort` (charge, authorize deposit, capture, release), owned by the core | HTTP, REST | `PaymentGatewayAdapter` calls the gateway service; `FakePaymentAdapter` (in memory) for core tests | Fake adapter in unit tests; integration tests of the adapter against the gateway service in Testcontainers with configurable outcomes (approved, declined, timeout); no external network in the default build |
| PostgreSQL | Repository ports, one set per module | JDBC | JPA persistence adapter | Integration tests against real PostgreSQL in Testcontainers |
| Identity provider (optional, not in the MVP) | Would sit behind the Accounts module's authentication port | OpenID Connect | Not built; local authentication is used | n/a |
| GBFS feed | Reads Fleet through a query port | HTTPS, GBFS v3.0 JSON | Inbound `GbfsFeedAdapter` | Contract test against the official GBFS JSON schema |

**Replacing the simulator.** The core owns the shape of the data (`VehicleReading`) and the port. The adapter is the only code that knows the wire format. To use another simulator, write one adapter that produces `VehicleReading`s; nothing in Fleet or Booking changes, and the core test-suite already runs against a fake adapter that proves this.

## 4.4 Deployment view

This section describes the deployed system (D3 to D6); the setup guide is [deployment.md](deployment.md).

**Target environment.** Production and staging run on a **virtual machine provided by the teaching staff** (department VM `deti-tqs-01.ua.pt`), reachable only from the UA network or the UA VPN. The whole stack runs there with Docker Compose, from the same `docker-compose.yml` used in development (KAN-20), so the environment is described as code (D3).

The diagram is in [deployment.puml](deployment.puml). GitHub does not render PlantUML; open it with the PlantUML extension of VS Code or IntelliJ, or export it to SVG.

### Containers

All containers join one private Compose network and reach each other by service name. Only the frontend and Grafana publish a port on the VM; the database, broker, simulator, payment gateway, backend and Prometheus are not reachable from outside.

| Container | Technology | Role | Port | Talks to |
|-----------|------------|------|------|----------|
| `frontend` | nginx (official image, run as the non-root user `nginx`) serving the React build | Web UI; forwards `/api` to the backend, so the browser talks to one origin only | 8080 in the container, published on the host as `FRONTEND_PORT` (80 by default) | `backend` (HTTP) |
| `backend` | Java 21, Spring Boot 4 | REST API and the core (modular monolith, section 4.3) | 8080 (API), internal; 8081 (actuator: health, Prometheus metrics), internal and never forwarded by nginx | `db` (JDBC), `broker` (MQTT), `payment-gateway` (HTTP) |
| `db` | PostgreSQL | Persistence of every module | 5432, internal | none |
| `broker` | Eclipse Mosquitto 2.0.23 (MQTT), official image plus the latest Alpine fixes (`proj/broker`) | Carries telemetry from the simulator to the backend | 1883, internal | none |
| `simulator` | Fleet telemetry simulator (Java 21, Spring Boot; image `ghcr.io/o-reis/tqs-telemetry-simulator`, release pinned in Compose) | Publishes vehicle readings (battery, position, lock state, faults) | none | `broker` (MQTT) |
| `prometheus` | Prometheus 3.17, official image plus our configuration and SLO alert rules (`proj/prometheus`) | Scrapes the backend's metrics every 15 s, keeps them 15 days (volume `prometheus-data`) and evaluates one alert rule per SLO (D6) | 9090, internal | `backend` (HTTP :8081) |
| `grafana` | Grafana 13.4, official image plus the data source and dashboards as code, without the bundled Tempo plugin (`proj/grafana`) | SLO and service dashboards, read only for anonymous viewers (D6); volume `grafana-data` | 3000, published on the host as `GRAFANA_PORT` (3000 production, 3001 staging) | `prometheus` (HTTP) |
| `payment-gateway` | Simulated payment gateway: Java 21, Spring Boot 4 (`proj/payment-gateway`) | Charges passes (US03) and authorizes, captures and releases deposits (US04 to US06). A test card in each charge decides the answer (`tok_approve`, `tok_decline`, `tok_timeout`) | 8080, internal | none |

The database keeps its data in the named volume `db-data` (Prometheus and Grafana in `prometheus-data` and `grafana-data`), so data survives a restart or a rebuild of the containers. Credentials come from a git-ignored `.env` file on each machine; the repository holds only `.env.example` with placeholder values.

### Consistency with the other views

- Each external integration of section 4.3 is one container here: the fleet simulator and the broker (telemetry, MQTT), the simulated payment gateway (HTTP), PostgreSQL (JDBC).
- The core and its adapters are one deployable unit, the `backend` container, as the modular monolith style requires.
- Container names, ports and the volume must match `docker-compose.yml` (KAN-20). When one changes, the other changes in the same pull request.

### Environments and delivery

- Host: `deti-tqs-01.ua.pt`. The web UI is served over HTTP, not HTTPS.
- Continuous delivery (D4): when CI passes on `main`, the Deploy workflow pushes the images to GHCR, tagged with the commit SHA. GitHub cannot reach the VM, so a self-hosted runner on the VM connects out and starts them with `docker-compose.deploy.yml`.
- Representative data (D4): pass types, a partner hotel and its stay codes, the 20 vehicles and the hubs of the simulator's scenario, 14 days of past activity and one demo account per role. All of it is synthetic.
- Staging next to production (D5, KAN-2277): two Compose projects on the same VM, `riaride-staging` (port 8081, database emptied on every deploy) and `riaride-prod` (port 80). A merge to `main` reaches staging automatically; production gets the same image tag after an approved promotion. See [docs/deployment.md](deployment.md).
- Observability (D6, KAN-2269): Prometheus and Grafana in every Compose project, see the table above and [docs/deployment.md](deployment.md#observability-d6).
