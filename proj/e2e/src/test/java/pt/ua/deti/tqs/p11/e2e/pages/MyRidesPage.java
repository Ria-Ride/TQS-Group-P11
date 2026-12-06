package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;
import java.time.Duration;
import java.time.Instant;

/**
 * /bookings, the tourist's dashboard: the ride in progress under "Now", with the form to end it
 * (US06), and the past rides with their charges under "History" (US07).
 */
public final class MyRidesPage {

  /** How long the page may take to answer an end attempt (the backend waits for the lock). */
  private static final double ANSWER_TIMEOUT_MS = 30_000;

  /** Between two end attempts while the vehicle is still on its way to a hub. */
  private static final double RETRY_PAUSE_MS = 15_000;

  private final Page page;

  MyRidesPage(Page page) {
    this.page = page;
    assertThat(
            page.getByRole(
                AriaRole.HEADING, new Page.GetByRoleOptions().setName("My rides").setLevel(1)))
        .isVisible();
  }

  /** The card of the ride in progress, under "Now". */
  public Locator rideInProgress(String vehicleCode) {
    return card("Now", vehicleCode);
  }

  /** The card of a booking not started yet, also under "Now" (US05). */
  public Locator reservation(String vehicleCode) {
    return card("Now", vehicleCode);
  }

  /** Cancels the reservation; its card then moves to "History". */
  public MyRidesPage cancel(String vehicleCode) {
    Locator reservation = reservation(vehicleCode);
    reservation
        .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Cancel booking"))
        .click();
    assertThat(reservation).hasCount(0);
    return this;
  }

  /** The card of a past ride, under "History". */
  public Locator pastRide(String vehicleCode) {
    return card("History", vehicleCode);
  }

  /**
   * Ends the ride at the hub. The platform asks the vehicle to lock first, and the simulator
   * refuses while the vehicle is between hubs (NOT_AT_HUB in its contract): after an unlock, a
   * vehicle in a scenario with several hubs rides to another one, which can take minutes. So a
   * refusal is retried until {@code patience} runs out. With the single-hub scenario the CI job
   * uses, the vehicle never leaves its hub and the first attempt ends the ride. Any other refusal,
   * such as a full hub, fails at once.
   */
  public MyRidesPage endRide(
      String vehicleCode, String hubCode, String hubName, Duration patience) {
    Locator ride = rideInProgress(vehicleCode);
    Locator refusal = ride.getByRole(AriaRole.ALERT);
    Instant deadline = Instant.now().plus(patience);
    while (true) {
      ride.getByLabel("End at hub")
          .selectOption(new SelectOption().setLabel(hubCode + " · " + hubName));
      ride.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("End ride")).click();
      page.waitForCondition(
          () -> ride.count() == 0 || refusal.isVisible(),
          new Page.WaitForConditionOptions().setTimeout(ANSWER_TIMEOUT_MS));
      if (ride.count() == 0) {
        return this;
      }
      String reason = refusal.textContent();
      if (!isVehicleNotParkedYet(reason) || Instant.now().isAfter(deadline)) {
        throw new AssertionError("The ride of " + vehicleCode + " could not be ended: " + reason);
      }
      page.waitForTimeout(RETRY_PAUSE_MS);
    }
  }

  /** One line of a ride card, by its term: "Overtime charge" gives the charge, such as 0.00 EUR. */
  public Locator detail(Locator card, String term) {
    return card.locator("dt:text-is(\"" + term + "\") + dd");
  }

  /** The two refusals that mean "not parked at a hub yet"; any other one fails at once. */
  private static boolean isVehicleNotParkedYet(String reason) {
    return reason.contains("could not be locked") || reason.contains("did not answer");
  }

  private Locator card(String section, String vehicleCode) {
    return page.getByRole(
            AriaRole.REGION, new Page.GetByRoleOptions().setName(section).setExact(true))
        .getByRole(AriaRole.ARTICLE)
        .filter(new Locator.FilterOptions().setHasText(vehicleCode + " · "));
  }
}
