package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/**
 * /client/kpis, the client manager's backoffice (US15): business KPIs per hub, uses per day and
 * technical metrics against the SLOs. It opens on the last 7 days.
 */
public final class KpiPage {

  private final Page page;

  KpiPage(Page page) {
    this.page = page;
    assertThat(
            page.getByRole(
                AriaRole.HEADING, new Page.GetByRoleOptions().setName("Service KPIs").setLevel(1)))
        .isVisible();
  }

  /** The hub's row: code, name, availability, utilization, SLA ("Compliant" or "Below the SLA"). */
  public Locator hubRow(String code) {
    return Rows.withCell(page, table("Hubs"), code);
  }

  /** The data rows of the "Uses per day" table, one per day with uses. */
  public Locator usesPerDay() {
    return table("Uses per day").locator("tbody tr");
  }

  /** The row of one technical metric, such as "API latency (p95)": value, SLO, status. */
  public Locator technicalMetric(String name) {
    return Rows.withCell(page, table("Technical metrics"), name);
  }

  private Locator table(String name) {
    return page.getByRole(AriaRole.TABLE, new Page.GetByRoleOptions().setName(name).setExact(true));
  }
}
