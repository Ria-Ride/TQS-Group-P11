package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;

/** /operator/tickets: the operator opens tickets by hand and assigns them (US10). */
public final class TicketsPage {

  private final Page page;

  TicketsPage(Page page) {
    this.page = page;
    assertThat(
            page.getByRole(
                AriaRole.HEADING, new Page.GetByRoleOptions().setName("Maintenance").setLevel(1)))
        .isVisible();
  }

  /** Opens a manual ticket; faultCode in capitals, such as "BRAKE_WEAR". */
  public TicketsPage openTicket(String vehicleCode, String faultCode, String description) {
    Locator form = page.getByRole(AriaRole.FORM, new Page.GetByRoleOptions().setName("New ticket"));
    form.getByLabel("Vehicle").selectOption(new SelectOption().setLabel(vehicleCode));
    form.getByLabel("Fault code").fill(faultCode);
    form.getByLabel("Description").fill(description);
    form.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Open ticket")).click();
    return this;
  }

  /** The open ticket's row: vehicle, fault, opened by, state, deadline, technician, assign. */
  public Locator ticketRow(String vehicleCode) {
    Locator tickets =
        page.getByRole(
            AriaRole.TABLE, new Page.GetByRoleOptions().setName("Open tickets").setExact(true));
    return Rows.withCell(page, tickets, vehicleCode);
  }

  /**
   * Assigns the ticket to a field technician, chosen by account id: every test technician has the
   * same display name, so the name would not tell them apart.
   */
  public TicketsPage assign(String vehicleCode, String technicianId) {
    Locator row = ticketRow(vehicleCode);
    row.getByLabel("Technician").selectOption(technicianId);
    row.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Assign")).click();
    return this;
  }

  public HomePage backHome() {
    page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Home").setExact(true))
        .click();
    return new HomePage(page);
  }
}
