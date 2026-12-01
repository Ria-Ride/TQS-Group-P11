@REQ_KAN-64
Feature: Operator dashboard with fleet status and open tickets (US12)
  As a service operator
  I want a dashboard with fleet status and open tickets
  So that I can run my morning fleet check in one view

  # The fleet status is GET /fleet/overview: how many vehicles are in each state, across the fleet
  # and per hub, and which hubs are nearly empty or full. The open tickets are GET /tickets (US10).
  # A hub holds the vehicles physically at it: Deactivated, Available, Reserved and Maintenance
  # (BR14). InUse, InTransit and Retired vehicles belong to no hub, so they only count across the
  # fleet; the "hub" given for them below is where they were registered.
  # A hub is full when it holds as many vehicles as its capacity (BR14). It is nearly empty when its
  # Available vehicles are at most 20 % of its capacity (BR24, 20 % is a placeholder value): what
  # matters is what tourists can rent, so Reserved and Maintenance vehicles do not count. Both can
  # be true at once, for a hub full of vehicles that cannot be rented.
  # @wip: the steps and GET /fleet/overview come in KAN-741, which removes the tag.

  Background:
    Given an operator is logged in

  # ---------------------------------------------------------------- Fleet status

  @TEST_KAN-xxx @wip
  Scenario: The operator sees how many vehicles are in each state, across the fleet and per hub
    Given hub "hub-01" with capacity 10 exists
    And hub "hub-02" with capacity 4 exists
    And the fleet has these vehicles:
      | vehicle   | hub    | state       |
      | bike-0001 | hub-01 | Available   |
      | bike-0002 | hub-01 | Available   |
      | bike-0003 | hub-01 | Reserved    |
      | bike-0004 | hub-01 | Maintenance |
      | bike-0005 | hub-02 | Deactivated |
      | bike-0006 | hub-02 | Available   |
      | bike-0007 | hub-01 | InUse       |
      | bike-0008 | hub-02 | InTransit   |
      | bike-0009 | hub-02 | Retired     |
    When the operator opens the fleet overview
    Then the fleet has this many vehicles per state:
      | Deactivated | Available | Reserved | InUse | Maintenance | InTransit | Retired |
      | 1           | 3         | 1        | 1     | 1           | 1         | 1       |
    And the overview shows these hubs:
      | hub    | capacity | held | Deactivated | Available | Reserved | Maintenance |
      | hub-01 | 10       | 4    | 0           | 2         | 1        | 1           |
      | hub-02 | 4        | 2    | 1           | 1         | 0        | 0           |

  @BR14 @BR24 @TEST_KAN-xxx @wip
  Scenario Outline: Nearly empty and full hubs stand out
    Given hub "hub-01" with capacity <capacity> holds <available> Available, <reserved> Reserved and <maintenance> Maintenance vehicles
    When the operator opens the fleet overview
    Then hub "hub-01" is shown as <shown as>

    Examples:
      | capacity | available | reserved | maintenance | shown as              |
      | 10       | 2         | 0        | 0           | nearly empty          |
      | 10       | 3         | 0        | 0           | not flagged           |
      | 10       | 2         | 5        | 0           | nearly empty          |
      | 4        | 0         | 0        | 0           | nearly empty          |
      | 4        | 1         | 0        | 0           | not flagged           |
      | 10       | 10        | 0        | 0           | full                  |
      | 10       | 9         | 0        | 0           | not flagged           |
      | 10       | 1         | 0        | 9           | nearly empty and full |

  # ---------------------------------------------------------------- Open tickets

  # Tickets come from fault readings, as in US10. The technician is named by their email; an empty
  # cell is a ticket not assigned yet. The exact limits of BR19 are tested in MaintenanceTicketTest.
  @BR19 @TEST_KAN-xxx @wip
  Scenario: The operator sees each open ticket's deadline, status and technician, breached ones highlighted
    Given field technician "tiago.lopes@example.com" is logged in
    And a vehicle "bike-0009" in state "Available"
    And a vehicle "bike-0010" in state "Available"
    And the simulator has reported fault "BRAKE_WEAR" for "bike-0009" at "2026-11-10T10:00:00Z"
    And the simulator has reported fault "FLAT_TIRE" for "bike-0010" at "2026-11-10T10:00:00Z"
    And the ticket for fault "BRAKE_WEAR" of vehicle "bike-0009" is assigned to "tiago.lopes@example.com"
    And the ticket for fault "BRAKE_WEAR" of vehicle "bike-0009" was opened 25 hours ago
    When the operator opens the open tickets of the dashboard
    Then the dashboard lists these open tickets, nearest deadline first:
      | vehicle   | fault      | state    | technician              | breached |
      | bike-0009 | BRAKE_WEAR | Assigned | tiago.lopes@example.com | yes      |
      | bike-0010 | FLAT_TIRE  | Open     |                         | no       |

  # ---------------------------------------------------------------- Access

  # The full role x endpoint matrix is checked by AccessMatrixApiIT; CLIENT_MANAGER on
  # /fleet/overview is already illustrated in US13.
  @BR23 @TEST_KAN-xxx @wip
  Scenario Outline: Only operators reach the dashboard
    Given a user with role "<role>" is logged in
    When they request GET "<path>"
    Then the response status is <status>

    Examples:
      | role           | path            | status |
      | END_USER       | /fleet/overview | 403    |
      | END_USER       | /tickets        | 403    |
      | CLIENT_MANAGER | /tickets        | 403    |
      | OPERATOR       | /fleet/overview | 200    |
