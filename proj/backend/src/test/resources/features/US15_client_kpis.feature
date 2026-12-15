@REQ_KAN-67
Feature: Business KPIs, technical metrics and hubs below the SLA (US15)
  As an institutional client manager
  I want to see business KPIs and technical metrics, and which hubs are below the SLA
  So that I can follow the service without depending on operator reports

  # The business KPIs are GET /kpis?from=<date>&to=<date>&hubId=<id>. Days are UTC calendar days,
  # both ends included; without from and to the period is the last 7 days up to today. The web UI
  # shows them in the viewer's time zone.
  # BR22: over the period, availability = time in Available, Reserved or InUse divided by that time
  # plus the time in Maintenance; utilization = time in InUse divided by the same. Deactivated,
  # InTransit and Retired time is left out of both. Each state change records the hub the vehicle
  # is at (or, for InUse, InTransit and Retired, the hub it left), so a vehicle moved between hubs
  # counts for each hub only while it belonged to it. A hub is below the SLA when its availability
  # is under the availability target of the service level (GET/PUT /service-level, 90.0 % seeded).
  # A use is a booking whose use started that day, at its start hub. The time to repair of a ticket
  # is from opening to closing; it counts in the period it was closed in, for the hub where the
  # vehicle entered Maintenance.
  # The technical metrics are GET /kpis/technical, measured since the backend started; the SLOs are
  # API latency p95 at most 500 ms, error rate (5xx) at most 1 %, telemetry lag p95 at most 5 s.
  # Times in the history tables are UTC.

  Background:
    #@PRECOND_KAN-2430
    Given a client manager is logged in
    And hub "hub-01" with capacity 10 exists

  # ---------------------------------------------------------------- BR22: availability, utilization

  @BR22 @TEST_KAN-2423
  Scenario: Availability and utilization come from the time each vehicle spent in each state
    Given vehicle "bike-0001" of hub "hub-01" has this history on "2026-11-10":
      | at    | state       |
      | 00:00 | Available   |
      | 10:00 | InUse       |
      | 16:00 | Maintenance |
      | 20:00 | Deactivated |
    And it is "2026-11-11T09:00:00Z"
    When the client manager opens the KPIs from "2026-11-10" to "2026-11-10"
    Then hub "hub-01" has availability 80.0 % and utilization 30.0 %

  @BR22 @TEST_KAN-2429
  Scenario Outline: A hub under the availability target is flagged as below the SLA
    Given vehicle "bike-0001" of hub "hub-01" has this history on "2026-11-10":
      | at                | state       |
      | 00:00             | Available   |
      | <maintenance at>  | Maintenance |
      | 16:40             | Deactivated |
    And it is "2026-11-11T09:00:00Z"
    When the client manager opens the KPIs from "2026-11-10" to "2026-11-10"
    Then hub "hub-01" has availability <availability> % and is <shown as>

    # 1000 minutes count (00:00 to 16:40): 900 of them Available is 90.0 %, 899 is 89.9 %.
    Examples:
      | maintenance at | availability | shown as          |
      | 15:00          | 90.0         | compliant         |
      | 14:59          | 89.9         | below the SLA     |

  @BR22 @TEST_KAN-2422
  Scenario: The availability target is the one the client manager set
    Given vehicle "bike-0001" of hub "hub-01" has this history on "2026-11-10":
      | at    | state       |
      | 00:00 | Available   |
      | 21:36 | Maintenance |
    And it is "2026-11-11T09:00:00Z"
    When the client manager sets the availability target to 95.0 %
    And the client manager opens the KPIs from "2026-11-10" to "2026-11-10"
    Then hub "hub-01" has availability 90.0 % and is below the SLA

  @BR22 @TEST_KAN-2424
  Scenario Outline: An availability target outside 0.0 to 100.0 is refused
    When the client manager sets the availability target to <target> %
    Then the service level is <outcome>

    Examples:
      | target | outcome  |
      | 0.0    | accepted |
      | 100.0  | accepted |
      | -0.1   | refused  |
      | 100.1  | refused  |

  @BR22 @TEST_KAN-2428
  Scenario: A vehicle moved to another hub counts for each hub only while it was there
    Given hub "hub-02" with capacity 10 exists
    And vehicle "bike-0001" has this history on "2026-11-10":
      | at    | state       | hub    |
      | 00:00 | Available   | hub-01 |
      | 12:00 | InTransit   | hub-01 |
      | 13:00 | Available   | hub-02 |
      | 18:00 | Maintenance | hub-02 |
    And it is "2026-11-11T09:00:00Z"
    When the client manager opens the KPIs from "2026-11-10" to "2026-11-10"
    Then hub "hub-01" has availability 100.0 % and utilization 0.0 %
    And hub "hub-02" has availability 45.5 % and utilization 0.0 %

  # ---------------------------------------------------------------- Uses and time to repair

  @TEST_KAN-2426
  Scenario: The client manager sees uses per day and the average time to repair for a period and hub
    Given hub "hub-02" with capacity 10 exists
    And these uses started:
      | hub    | at                   |
      | hub-01 | 2026-11-10T08:00:00Z |
      | hub-01 | 2026-11-10T19:30:00Z |
      | hub-01 | 2026-11-11T09:00:00Z |
      | hub-02 | 2026-11-10T10:00:00Z |
      | hub-01 | 2026-11-13T10:00:00Z |
    And these tickets were closed:
      | hub    | opened               | closed               |
      | hub-01 | 2026-11-10T08:00:00Z | 2026-11-10T12:00:00Z |
      | hub-01 | 2026-11-11T08:00:00Z | 2026-11-11T16:00:00Z |
      | hub-02 | 2026-11-10T08:00:00Z | 2026-11-10T20:00:00Z |
      | hub-01 | 2026-11-09T08:00:00Z | 2026-11-13T08:00:00Z |
    And it is "2026-11-14T09:00:00Z"
    When the client manager opens the KPIs of hub "hub-01" from "2026-11-10" to "2026-11-12"
    Then the uses per day are:
      | day        | uses |
      | 2026-11-10 | 2    |
      | 2026-11-11 | 1    |
      | 2026-11-12 | 0    |
    And the average time to repair is 6.0 hours

  # ---------------------------------------------------------------- Technical metrics

  @TEST_KAN-2425
  Scenario: The technical metrics are shown against the SLOs
    Given the platform has answered some requests
    When the client manager opens the technical metrics
    Then they see the API latency, the error rate and the telemetry lag
    And each is shown against its SLO:
      | metric        | slo  |
      | apiLatencyP95 | 500  |
      | errorRate     | 1.0  |
      | telemetryLag  | 5000 |

  # ---------------------------------------------------------------- Access

  # The full role x endpoint matrix is checked by AccessMatrixApiIT.
  @BR23 @TEST_KAN-2427
  Scenario Outline: Only client managers reach the KPIs
    Given a user with role "<role>" is logged in
    When they request GET "<path>"
    Then the response status is <status>

    Examples:
      | role           | path            | status |
      | END_USER       | /kpis           | 403    |
      | OPERATOR       | /kpis           | 403    |
      | OPERATOR       | /kpis/technical | 403    |
      | CLIENT_MANAGER | /kpis           | 200    |
      | CLIENT_MANAGER | /kpis/technical | 200    |
      | CLIENT_MANAGER | /service-level  | 200    |
