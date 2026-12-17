# Domain model (draft)

Sections 3.1 and 3.3 of the Product Specification report (KAN-26). Mermaid sources, versioned in this file.

## 3.1 Conceptual model

Logical model (UML class diagram) of the information the platform manages. It is not a database model: no keys, no join tables. Types are conceptual. `<<enumeration>>` lists the allowed values of an attribute. Module names match the architecture view (4.3).

The model is shown in two views to stay readable. Classes that appear in both are repeated.

### View 1: fleet, hubs, maintenance and client rules

```mermaid
classDiagram
  direction LR

  class Client {
    name
  }
  class RulesOfUse {
    maxBookingDuration
    minBatteryPercent
    batteryPercentPer30Minutes
    startWindow
    repositioningWindow
    overtimeGrace
    overtimeBlock
    overtimeRatePerBlock
  }
  class DepositRate {
    amount
  }
  class ServiceLevel {
    maxRepairHours
    availabilityTarget
  }
  class Hub {
    code
    name
    latitude
    longitude
    capacity
  }
  class Vehicle {
    code
    type : VehicleType
    state : VehicleState
    batteryPercent
    lockState : LockState
  }
  class VehicleReading {
    batteryPercent
    position
    lockState
    faultCode
    timestamp
  }
  class VehicleStateChange {
    from : VehicleState
    to : VehicleState
    at
  }
  class MaintenanceTicket {
    faultCode
    description
    openedAt
    slaDeadline
    closedAt
    workDone
    state : TicketState
  }
  class Account {
    name
    email
    language
    guest
    roles : Role
    fieldTechnician
  }
  class VehicleType {
    <<enumeration>>
    E_BIKE
    E_SCOOTER
  }
  class Role {
    <<enumeration>>
    END_USER
    OPERATOR
    CLIENT_MANAGER
    ADMIN
  }

  Client "1" --> "1" RulesOfUse : sets
  Client "1" --> "1" ServiceLevel : contracts
  Client "1" --> "1..*" Hub : owns
  RulesOfUse "1" --> "1..*" DepositRate : configures
  DepositRate "0..*" --> "1" VehicleType : per type
  Hub "0..1 current hub" --> "0..*" Vehicle : holds
  Vehicle "1" --> "0..*" VehicleReading : reports
  Vehicle "1" --> "0..*" VehicleStateChange : history
  Vehicle "1" --> "0..*" MaintenanceTicket : needs
  MaintenanceTicket "0..*" --> "0..1 technician" Account : assigned to
  MaintenanceTicket "0..*" --> "0..1 opened by" Account : opened by
  Vehicle --> VehicleType
  Account --> Role
```

### View 2: accounts, passes, bookings and payments

```mermaid
classDiagram
  direction LR

  class Account {
    name
    email
    language
    guest
    roles : Role
    fieldTechnician
  }
  class Role {
    <<enumeration>>
    END_USER
    OPERATOR
    CLIENT_MANAGER
    ADMIN
  }
  class VehicleType {
    <<enumeration>>
    E_BIKE
    E_SCOOTER
  }
  class Client {
    name
  }
  class PartnerAccommodation {
    name
    discountPercent
  }
  class Stay {
    code
    checkIn
    checkOut
  }
  class PassType {
    name
    validityDays
    basePrice
  }
  class Pass {
    validFrom
    validTo
    price
  }
  class Booking {
    plannedStart
    plannedEnd
    startedAt
    endedAt
    fullHubAttemptAt
    cancelReason
    state : BookingState
  }
  class Vehicle {
    code
    type
  }
  class Hub {
    code
    name
  }
  class Payment {
    kind : PaymentKind
    amount
    capturedAmount
    state : PaymentState
  }
  class Route {
    name
  }
  class Notification {
    kind
    sentAt
  }

  Account --> Role
  Client "1" --> "0..*" PartnerAccommodation : partners with
  PartnerAccommodation "1" --> "0..*" Stay : hosts
  Account "0..1 redeemed by" --> "0..*" Stay : redeems
  Stay "0..1" --> "0..*" Pass : discounts
  PassType "1" --> "0..*" Pass : instance of
  PassType "0..*" --> "1..*" VehicleType : allows
  Account "1" --> "0..*" Pass : buys
  Pass "1" --> "1" Payment : paid by
  Pass "1" --> "0..*" Booking : covers
  Booking "0..*" --> "1" Vehicle : for
  Booking "0..*" --> "1 start hub" Hub
  Booking "0..*" --> "0..1 end hub" Hub
  Booking "1" --> "0..1" Payment : deposit
  Route "0..*" --> "2..*" Hub : passes through
  Account "1" --> "0..*" Notification : receives
```

### Concepts

| Concept | Module | Description |
|---------|--------|-------------|
| Account | Accounts and Access | A person using the platform. A guest is an account created with name and email only, with no institutional identity. Roles define what the person may do. A field technician is an OPERATOR account with `fieldTechnician` set |
| Role | Accounts and Access | END_USER, OPERATOR, CLIENT_MANAGER, ADMIN |
| Client | Client Rules and KPIs | The institution that contracts the service (the hotel group). Owns the hubs, sets the rules and issues the stay codes of its partner accommodations |
| RulesOfUse | Client Rules and KPIs | Configuration the client manager edits (US14). It is kept as versions: a change makes the next version and never edits an old one, so a booking keeps the version it was created with (BR21). The first version is seeded. Values: longest booking (more than 0, at most 24 hours), minimum battery (0 to 100%), the battery a ride uses per started 30 minutes of each vehicle type, start window, repositioning window, overtime parameters, and the deposit of each vehicle type. Configuration the client edits: maximum booking duration, minimum battery to book and the battery a ride uses per started 30 minutes (one rate for each vehicle type), start window of a reservation, repositioning window after a refused return, and the overtime parameters (grace period, block length, rate per block) |
| DepositRate | Client Rules and KPIs | Deposit amount for one vehicle type |
| ServiceLevel | Client Rules and KPIs | The contracted SLA: maximum repair time for maintenance tickets and the availability target used by the KPIs |
| Hub | Fleet | A place where vehicles are picked up and returned: a code, a name, a location and a capacity. It holds at most `capacity` vehicles (BR14). Operators register hubs and change the capacity (US08); client managers can change it too (US14). On the operator dashboard (US12) a hub is **full** when it holds `capacity` vehicles (BR14), and **nearly empty** when its Available vehicles are at most 20 % of its capacity (BR24): Reserved and Maintenance vehicles take a slot but cannot be rented, so a hub can be both |
| Vehicle | Fleet | A fleet vehicle: code, type, lifecycle state, last known battery level and lock state. Held by one hub, or by none while in use, in transit or retired |
| VehicleType | Fleet | E_BIKE, E_SCOOTER |
| VehicleReading | Fleet | A telemetry reading about a vehicle: battery, position or hub, lock state, fault code, timestamp. Applied to the vehicle; readings are not kept as business data |
| VehicleStateChange | Fleet | One entry in a vehicle's state history (from, to, when); `from` is empty for the registration. It is the source of the availability and utilization KPIs |
| MaintenanceTicket | Maintenance | A repair job for one vehicle and fault, opened automatically from a fault reading or manually by an operator, with an SLA deadline, an optional technician, and a record of the work done when closed. Time to repair is measured from it |
| PartnerAccommodation | Passes and Booking | A hotel or accommodation of the client's group whose guests receive a discount |
| Stay | Passes and Booking | A guest's stay at a partner accommodation, identified by a code issued by the client. The guest enters the code when buying a pass. A code links to one account only and is valid for purchases between check-in and check-out |
| PassType | Passes and Booking | A kind of pass (day, multi-day): validity in days, base price, and the vehicle types it allows (configured in Client Rules and KPIs) |
| Pass | Passes and Booking | A pass bought by an account and paid through Billing: validity period and the price after any stay discount |
| Booking | Passes and Booking | The right to use one vehicle, for a planned period or starting immediately: start and end hub, planned and actual times, state. Records the time of the first refused return at a full hub and the reason when cancelled |
| Payment | Billing | A money movement: the payment of a pass, or the deposit of a booking. A deposit is authorized, then captured up to the overtime charge and released for the rest |
| Route | Routes (low priority) | A suggested route through an ordered sequence of hubs |
| Notification | Notifications (low priority) | A message sent to an account (confirmation, reminder, SLA alert, cancellation) |

Hub and vehicle codes follow the identifier format of the telemetry contract (letters, digits, `-` and `_`, 1 to 64 characters), so they are also the hub and vehicle ids of the fleet simulator. Each code is unique and stays taken after a vehicle is retired.

Key derived values, not stored as concepts: the booking's overtime and charge breakdown, the business KPIs (utilization, availability against the SLA, bookings per day, time to repair) and the technical KPIs (API latency, error rate, telemetry lag).

## 3.3 Special lifecycles

Mermaid state diagrams have no line-style option, so the layout follows the tool.

### Vehicle lifecycle

```mermaid
stateDiagram-v2
  direction LR
  [*] --> Deactivated : register
  Deactivated --> Available : activate
  Available --> Deactivated : deactivate
  Available --> Reserved : booking created for a later start
  Available --> InUse : booking started immediately
  Reserved --> InUse : user starts the booking
  Reserved --> Available : booking cancelled or expired
  InUse --> Available : booking ended at a hub
  Available --> Maintenance : fault reported or sent to maintenance
  Reserved --> Maintenance : fault reported
  InUse --> Maintenance : booking ended with fault open
  Maintenance --> Available : no open ticket left
  Available --> InTransit : operator starts relocation
  InTransit --> Available : operator confirms arrival at a hub
  Deactivated --> Retired : retire
  Available --> Retired : retire
  Maintenance --> Retired : retire
  Retired --> [*]
```

A vehicle is **bookable** only in Available (BR2), and then only if its battery is at or above the minimum (BR1). When the duration of the ride is known, the vehicle needs more: the minimum plus the rate of its type for every started 30 minutes of the ride (for example, with a minimum of 20% and 5% per 30 minutes, a ride of 31 minutes needs 30%). Without a duration only the minimum applies. A vehicle that has not reported its battery yet is not bookable. A vehicle in InTransit is being moved between hubs by the operator and belongs to no hub. A Retired vehicle leaves its hub too, so the vehicles a hub holds (BR14) are exactly those whose current hub it is: Deactivated, Available, Reserved and Maintenance.

| From | To | Trigger | Condition |
|------|----|---------|-----------|
| (new) | Deactivated | Operator registers the vehicle | Hub and type given; the hub has a free slot |
| Deactivated | Available | Operator activates the vehicle | No open maintenance ticket |
| Available | Deactivated | Operator deactivates the vehicle | |
| Available | Reserved | User creates a booking starting later | Battery at or above the minimum, checked in the atomic state change |
| Available | InUse | User starts an immediate booking | Battery at or above the minimum, checked in the atomic state change; rules of use satisfied |
| Reserved | InUse | User starts the booking | Within the booking's start window; only the booking that reserved the vehicle |
| Reserved | Available | User or operator cancels, or the start window passes | Deposit released |
| InUse | Available | User ends the booking at a hub | No open maintenance ticket; hub has a free slot, vehicle locked. If the hub is full the end is refused, the vehicle stays InUse and the time of the first refusal is recorded on the booking |
| Available | Maintenance | A fault reading arrives, or an operator opens a manual ticket and sends the vehicle to maintenance | A ticket is opened |
| Reserved | Maintenance | A fault reading arrives | The booking is cancelled (reason "vehicle fault") and its deposit released |
| InUse | Maintenance | User ends the booking at a hub | A maintenance ticket is open (a fault reported during the ride does not interrupt it); hub has a free slot, vehicle locked. The vehicle stays at that hub, and the ticket is not changed |
| Maintenance | Available | A technician closes a ticket, or a ticket is cancelled | No other ticket is open for the vehicle |
| Available | InTransit | Operator starts moving the vehicle to another hub | No active booking |
| InTransit | Available | Operator confirms arrival | Destination hub has a free slot |
| Deactivated, Available, Maintenance | Retired | Operator retires the vehicle | No active booking; retirement is final, so the open tickets of the vehicle are cancelled |

Activation always leads to Available; a vehicle never resumes an earlier state. Vehicles cannot be deactivated while Reserved or InUse: the booking has to be cancelled or ended first.

### Booking lifecycle

```mermaid
stateDiagram-v2
  direction LR
  [*] --> Reserved : booking for a later start
  [*] --> Active : immediate start
  Reserved --> Active : user starts
  Reserved --> Cancelled : user or operator cancels, or vehicle fault
  Reserved --> Expired : start window passes
  Active --> Completed : ended at a hub with a free slot
  Completed --> [*]
  Cancelled --> [*]
  Expired --> [*]
```

Overtime is not a state: a booking that ends after its planned end stays Active until the user ends it, and the overtime charge is computed at that moment. A refused end at a full hub keeps the booking Active and records the time of the first refusal; overtime is counted up to that time if the user ends the booking at another hub within the repositioning window.

### Maintenance ticket lifecycle

```mermaid
stateDiagram-v2
  direction LR
  [*] --> Open : fault reading, or operator opens manually
  Open --> Assigned : operator assigns a field technician
  Assigned --> Assigned : operator assigns another field technician
  Assigned --> InProgress : technician starts the job
  InProgress --> Closed : technician records the work and closes
  Open --> Cancelled : false alarm, duplicate or vehicle retired
  Assigned --> Cancelled : false alarm, duplicate or vehicle retired
  InProgress --> Cancelled : vehicle retired
  Closed --> [*]
  Cancelled --> [*]
```

A ticket is **open** while it is Open, Assigned or InProgress. A vehicle has at most one open ticket per fault code (BR20): the simulator repeats the current fault in every reading, and only the first reading opens a ticket; a manual ticket for a fault already covered is refused, with the id of the open ticket. A different fault opens a ticket of its own. A Retired vehicle gets no ticket. The SLA deadline is the opening time plus the contracted repair time, 24 hours by default (BR19). Only an active OPERATOR with `fieldTechnician` set can be assigned, and a ticket can be reassigned until the job starts (BR20). Once it has started, the technician must close it: until then their account cannot be deactivated or stop being a field technician.

Only the assigned technician starts the job and closes the ticket. Closing needs a non-empty record of the work done, and keeps it with the closing time; the time to repair is from opening to closing (BR19). Missing the SLA deadline does not change the state; it marks the ticket as breached for the KPIs and alerts: an open ticket once now is past its deadline, a closed one if it was closed after it (closed exactly at the deadline is on time). When a ticket is closed or cancelled, the vehicle leaves Maintenance only if no other ticket is open for it (BR20); a vehicle that is InUse or Deactivated keeps its state.

### Payment lifecycle

```mermaid
stateDiagram-v2
  direction LR
  [*] --> Authorized : deposit authorized
  [*] --> Declined : gateway declines or times out
  [*] --> Captured : pass paid
  Authorized --> Captured : booking ended, overtime charge taken up to the deposit
  Authorized --> Released : booking cancelled, expired, cancelled by fault or failed to start
  Captured --> [*]
  Released --> [*]
  Declined --> [*]
```

A pass payment is captured at once or declined; no pass is issued when it is declined. A deposit is authorized before any vehicle state change. When the booking ends, the overtime charge is captured up to the deposit and the rest of the deposit is released in the same step.
