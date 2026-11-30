@REQ_KAN-59
Feature: Follow my active and past uses and their charges on a dashboard (US07)
  As a tourist
  I want a dashboard with my active and past uses and my charges
  So that I can follow my activity and costs

  # The rules of use in force are those of the booking tests (TestRules): the deposit is 30.00 EUR
  # for an E_BIKE (BR11); overtime starts after 10 minutes of grace and costs 2.00 EUR per started
  # block of 15 minutes (BR12), taken from the deposit and never more than it (BR13).
  # The platform clock is fixed at "now" and moved only by the steps, so the elapsed time and the
  # periods are exact. Times are minutes from "now". Rides started here start now.
  # The dashboard is GET /users/me/bookings: the caller's ongoing bookings (Active and Reserved) and
  # their past ones (Completed, Cancelled, Expired), newest first. A cancellation reason is a stable
  # code, translated by the frontend (US16).
  # The amounts captured and released are those recorded in the payments table, not recomputed.
  #
  # @wip: the steps and the endpoint come in KAN-737, which removes the tag.

  Background:
    #@PRECOND_KAN-2061
    Given the rules of use in force are those of the booking tests
    And the platform clock is fixed
    And the vehicles answer lock commands
    And tourist "Ana" is logged in
    And "Ana" has a valid "DAY" pass
    And these hubs exist:
      | code   | latitude | longitude | capacity | vehicles |
      | hub-03 | 40.6405  | -8.6538   | 10       | 0        |
      | hub-05 | 40.6432  | -8.6538   | 10       | 0        |
    And hub "hub-03" holds these available vehicles:
      | code      | type   | battery |
      | bike-0001 | E_BIKE | 100     |

  # ---------------------------------------------------------------- ongoing uses

  @TEST_KAN-2058 @wip
  Scenario: An Active Booking shows its vehicle, start hub and elapsed time
    Given "Ana" has started using "bike-0001" for 30 minutes
    And 12 minutes have passed
    When "Ana" opens the dashboard
    Then the active ride is "bike-0001" of type "E_BIKE" from hub "hub-03"
    And its elapsed time is 12 minutes
    And there are no past uses

  @TEST_KAN-2060 @wip
  Scenario: A Booking for later is shown as upcoming, not as a past use
    Given "Ana" has booked "bike-0001" from minute 60 to minute 120
    When "Ana" opens the dashboard
    Then there is no active ride
    And the upcoming booking is "bike-0001" at hub "hub-03" from minute 60 to minute 120
    And there are no past uses

  # ---------------------------------------------------------------- past uses and charges

  @BR12 @BR13 @TEST_KAN-2056 @wip
  Scenario Outline: A past use shows its period, hubs, deposit, overtime breakdown and total
    Given "Ana" has started using "bike-0001" for 5 minutes
    And it is <late> minutes late
    And "Ana" ends the ride at hub "hub-05"
    When "Ana" opens the dashboard
    Then there is no active ride
    And the past use is "bike-0001" from hub "hub-03" to hub "hub-05"
    And it ran from minute 0 to minute <ended>
    And its charges are:
      | deposit | late minutes | overtime | captured   | released   | total   |
      | 30.00   | <late>       | <charge> | <captured> | <released> | <total> |

    # 5 minutes planned; late is counted from the planned end, so the ride ended at 5 + late.
    Examples: Grace 10 min, block 15 min, 2.00 EUR per block, deposit 30.00 EUR
      | late | ended | charge | captured | released | total |
      | 0    | 5     | 0.00   | 0.00     | 30.00    | 0.00  |
      | 26   | 31    | 4.00   | 4.00     | 26.00    | 4.00  |
      | 251  | 256   | 34.00  | 30.00    | 0.00     | 30.00 |

  @BR18 @TEST_KAN-2057 @wip
  Scenario: A Booking cancelled by a vehicle fault shows the reason and the released deposit
    Given "Ana" has booked "bike-0001" from minute 60 to minute 120
    And the simulator has reported fault "BRAKE_WEAR" for "bike-0001" at "2026-11-20T10:00:00Z"
    When "Ana" opens the dashboard
    Then there is no upcoming booking
    And the past use of "bike-0001" at hub "hub-03" is "CANCELLED" with reason "VEHICLE_FAULT"
    And its planned period was from minute 60 to minute 120
    And its deposit of 30.00 EUR was released in full and nothing was charged

  # ---------------------------------------------------------------- own data only

  @BR23 @TEST_KAN-2059 @wip
  Scenario: A tourist sees only their own uses
    Given "Ana" has started using "bike-0001" for 5 minutes
    And it is 26 minutes late
    And "Ana" ends the ride at hub "hub-05"
    And tourist "Bruno" is logged in
    When "Bruno" opens the dashboard
    Then there is no active ride
    And there are no past uses