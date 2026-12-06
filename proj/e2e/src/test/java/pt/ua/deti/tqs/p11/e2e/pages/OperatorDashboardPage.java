package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/** /operator/dashboard: vehicles per state, hubs and open tickets in one view (US12). */
public final class OperatorDashboardPage {

  private final Page page;

  OperatorDashboardPage(Page page) {
    this.page = page;
    assertThat(
            page.getByRole(
                AriaRole.HEADING,
                new Page.GetByRoleOptions().setName("Operator dashboard").setLevel(1)))
        .isVisible();
  }

  /** The hub's row: code, name, held / capacity, Available, Reserved, Maintenance, ... */
  public Locator hubRow(String code) {
    return Rows.withCell(page, table("Hubs"), code);
  }

  /** The open ticket's row: vehicle, fault, state, deadline, technician. */
  public Locator ticketRow(String vehicleCode) {
    return Rows.withCell(page, table("Open tickets"), vehicleCode);
  }

  private Locator table(String name) {
    return page.getByRole(AriaRole.TABLE, new Page.GetByRoleOptions().setName(name).setExact(true));
  }
}
