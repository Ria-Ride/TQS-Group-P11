package pt.ua.deti.tqs.p11.e2e.journeys;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.LoadState;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Account;

/**
 * US16: a tourist whose phone is set to German gets the tourist pages in German, can use them
 * without scrolling sideways, and can switch to Portuguese, which is kept after a reload. This
 * story has no business rule, so the web UI tests are where it is checked (QA Manual 5.3).
 */
@Tag("US16")
@DisplayName("US16: a tourist uses the web UI on a phone in German, then in Portuguese")
class TouristLanguageOnPhoneTest extends E2eTest {

  /** The tourist pages of the story and their titles in German. */
  private static final Map<String, String> GERMAN_TITLES =
      Map.of(
          "/vehicles/search", "Fahrzeug finden",
          "/passes/buy", "Pass kaufen",
          "/bookings", "Meine Fahrten");

  /** A phone-sized browser asking for German first, as Martha's would. */
  @Override
  protected Browser.NewContextOptions contextOptions() {
    return super.contextOptions()
        .setLocale("de-DE")
        .setViewportSize(390, 844)
        .setIsMobile(true)
        .setHasTouch(true);
  }

  @Test
  void touristUsesThePhoneInGermanAndSwitchesToPortuguese() {
    Account tourist = data.guest();

    // The browser asks for German, so the login page is in German.
    page.navigate("/login");
    assertThat(title()).hasText("Anmelden");
    page.getByLabel("E-Mail").fill(tourist.email());
    page.getByLabel("Passwort").fill(tourist.password());
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Anmelden")).click();
    assertThat(title()).hasText("Hallo, " + tourist.name());

    // Search, pass purchase and dashboard: in German, and no horizontal scrolling on a phone.
    GERMAN_TITLES.forEach((path, germanTitle) -> {
      page.navigate(path);
      assertThat(title()).hasText(germanTitle);
      page.waitForLoadState(LoadState.NETWORKIDLE);
      assertTrue(fitsTheScreenWidth(), path + " scrolls sideways on a phone");
    });

    // The selector switches the language, and the choice is kept after a reload.
    page.navigate("/vehicles/search");
    page.getByLabel("Sprache").selectOption("pt");
    assertThat(title()).hasText("Encontrar um veículo");
    page.reload();
    assertThat(title()).hasText("Encontrar um veículo");
  }

  private Locator title() {
    return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1));
  }

  private boolean fitsTheScreenWidth() {
    return (Boolean)
        page.evaluate(
            "() => document.documentElement.scrollWidth <= document.documentElement.clientWidth");
  }
}
