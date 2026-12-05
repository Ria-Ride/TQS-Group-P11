package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;

/** /operator/fleet: hubs and vehicles, with the forms to register them (US08). */
public final class FleetPage {

  private final Page page;

  FleetPage(Page page) {
    this.page = page;
    assertThat(heading("Fleet")).isVisible();
  }

  public FleetPage registerHub(String code, String name, int capacity) {
    Locator form = form("New hub");
    form.getByLabel("Code").fill(code);
    form.getByLabel("Name").fill(name);
    form.getByLabel("Latitude").fill("40.6405");
    form.getByLabel("Longitude").fill("-8.6538");
    form.getByLabel("Capacity").fill(String.valueOf(capacity));
    form.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Register hub")).click();
    return this;
  }

  /** The hub's row in the Hubs table; its first cell is the code. */
  public Locator hubRow(String code) {
    return Rows.withHeader(page, table("Hubs"), code);
  }

  /** Registers a vehicle; typeLabel is how the page names the type, such as "E-bike". */
  public FleetPage registerVehicle(String code, String typeLabel, String hubCode, String hubName) {
    Locator form = form("New vehicle");
    form.getByLabel("Code").fill(code);
    form.getByLabel("Type").selectOption(new SelectOption().setLabel(typeLabel));
    form.getByLabel("Hub").selectOption(new SelectOption().setLabel(hubCode + " · " + hubName));
    form.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Register vehicle"))
        .click();
    return this;
  }

  /** The vehicle's row in the Vehicles table: code, type, state, hub, actions. */
  public Locator vehicleRow(String code) {
    return Rows.withHeader(page, table("Vehicles"), code);
  }

  public FleetPage activate(String vehicleCode) {
    vehicleRow(vehicleCode)
        .getByRole(
            AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Activate").setExact(true))
        .click();
    return this;
  }

  public OperatorDashboardPage backToDashboard() {
    page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Back to home")).click();
    return new HomePage(page).operatorDashboard();
  }

  private Locator heading(String name) {
    return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(name).setLevel(1));
  }

  private Locator form(String name) {
    return page.getByRole(AriaRole.FORM, new Page.GetByRoleOptions().setName(name));
  }

  private Locator table(String name) {
    return page.getByRole(AriaRole.TABLE, new Page.GetByRoleOptions().setName(name).setExact(true));
  }
}
