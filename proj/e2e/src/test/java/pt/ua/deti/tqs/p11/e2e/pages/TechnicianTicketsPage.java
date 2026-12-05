package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/** /technician/tickets: the technician's open tickets, nearest deadline first (US11). */
public final class TechnicianTicketsPage {

  private final Page page;

  TechnicianTicketsPage(Page page) {
    this.page = page;
    assertThat(
            page.getByRole(
                AriaRole.HEADING, new Page.GetByRoleOptions().setName("My tickets").setLevel(1)))
        .isVisible();
  }

  /** The ticket's row: vehicle, fault, where, deadline, state, work. */
  public Locator ticketRow(String vehicleCode) {
    return Rows.withCell(page, page.getByRole(AriaRole.TABLE), vehicleCode);
  }

  public TechnicianTicketsPage start(String vehicleCode) {
    ticketRow(vehicleCode).getByRole(AriaRole.BUTTON, named("Start")).click();
    return this;
  }

  /** Records the work done and closes the ticket, which then leaves the list. */
  public TechnicianTicketsPage close(String vehicleCode, String workDone) {
    Locator row = ticketRow(vehicleCode);
    row.getByLabel("Work done").fill(workDone);
    row.getByRole(AriaRole.BUTTON, named("Close")).click();
    return this;
  }

  private static Locator.GetByRoleOptions named(String name) {
    return new Locator.GetByRoleOptions().setName(name).setExact(true);
  }
}
