package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;

/** /vehicles/search: vehicles of a hub by type (US02), and starting a ride now (US04). */
public final class SearchPage {

  private final Page page;

  SearchPage(Page page) {
    this.page = page;
    assertThat(
            page.getByRole(
                AriaRole.HEADING,
                new Page.GetByRoleOptions().setName("Find a vehicle").setLevel(1)))
        .isVisible();
  }

  public SearchPage atHub(String hubCode, String hubName) {
    page.getByLabel("Hub", new Page.GetByLabelOptions().setExact(true))
        .selectOption(new SelectOption().setLabel(hubCode + " · " + hubName));
    return this;
  }

  /** Filters by type, as the page names it, such as "E-bike". */
  public SearchPage ofType(String typeLabel) {
    page.getByLabel("Vehicle type").selectOption(new SelectOption().setLabel(typeLabel));
    return this;
  }

  /** The vehicle's row: code, type, battery, status, select button. */
  public Locator vehicleRow(String code) {
    Locator vehicles =
        page.getByRole(AriaRole.TABLE, new Page.GetByRoleOptions().setName("Vehicles at this hub"));
    return Rows.withHeader(page, vehicles, code);
  }

  /**
   * Selects the vehicle and starts a ride now, with the default duration and the test card that the
   * gateway approves for the deposit.
   */
  public SearchPage startRideNow(String code) {
    vehicleRow(code)
        .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Select"))
        .click();
    page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName("Now").setExact(true))
        .check();
    page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName("Payment approved")).check();
    page.getByRole(
            AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Start ride").setExact(true))
        .click();
    assertThat(
            page.getByRole(
                AriaRole.HEADING, new Page.GetByRoleOptions().setName("Your ride has started")))
        .isVisible();
    return this;
  }

  public MyRidesPage myRides() {
    page.navigate("/bookings");
    return new MyRidesPage(page);
  }
}
