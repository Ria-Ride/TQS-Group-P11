package pt.ua.deti.tqs.p11.e2e.journeys;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.e2e.pages.KpiPage;
import pt.ua.deti.tqs.p11.e2e.pages.LoginPage;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Account;

/**
 * Scenario S5 (Product Specs 2.2), its KPI part: Helena, the client manager, reviews the service
 * without depending on operator reports, and sees which hub is below the SLA.
 *
 * <p>The values come from the demo history (KAN-752), which Docker Compose seeds by default: 14
 * days in which hub-06 is below the SLA, also over the last 7 days the page opens on. Exact values
 * depend on the day and are tested at their boundaries in the unit tests and Gherkin of US15
 * (BR22); this test checks that the backoffice shows them. Only the client manager's account is
 * prepared through the API.
 *
 * <p>Changing the rules of use (US14) is left out: rules apply to every later booking, so a change
 * here would reach the other journeys that share the stack.
 */
@Tag("S5")
@Tag("US15")
@DisplayName("S5: the client manager reviews the KPIs and sees the hub below the SLA")
class ClientManagerKpisJourneyTest extends E2eTest {

  /** The hub the demo history puts below the SLA (KAN-752). */
  private static final String STRUGGLING_HUB = "hub-06";

  @Test
  void clientManagerSeesTheKpisAndTheHubBelowTheSla() {
    Account manager = data.clientManager();

    KpiPage kpis =
        LoginPage.open(page)
            .logIn(manager.email(), manager.password())
            .greets(manager.name())
            .serviceKpis();

    // BR22: the hub below the availability target is written out, not only coloured.
    assertThat(kpis.hubRow(STRUGGLING_HUB)).containsText("Below the SLA");

    // Uses per day over the period, from the rides of the demo history.
    assertThat(kpis.usesPerDay().first()).isVisible();

    // Technical metrics, each shown against its SLO.
    assertThat(kpis.technicalMetric("API latency (p95)")).isVisible();
    assertThat(kpis.technicalMetric("Error rate (5xx)")).isVisible();
    assertThat(kpis.technicalMetric("Telemetry lag (p95)")).isVisible();
  }
}
