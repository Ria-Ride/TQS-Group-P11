package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.regex.Pattern;

/** /passes/buy: choose a pass, enter a stay code, pay in the simulated gateway (US03). */
public final class BuyPassPage {

  private final Page page;

  BuyPassPage(Page page) {
    this.page = page;
    assertThat(heading("Buy a pass")).isVisible();
  }

  /**
   * Chooses a pass type by the start of its name, such as "Day pass". Anchored, because a name
   * match is otherwise a case-insensitive substring and "Multi-day pass" contains "day pass". Not
   * Pattern.quote: Playwright runs the pattern as a JavaScript regex, which has no {@code \Q...\E}.
   */
  public BuyPassPage choose(String passName) {
    Pattern name = Pattern.compile("^" + passName);
    page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName(name)).check();
    return this;
  }

  public BuyPassPage applyStayCode(String code) {
    page.getByLabel("Stay code (optional)").fill(code);
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Apply code")).click();
    return this;
  }

  /** The pay button, whose name carries the price to pay, such as "Pay 9.00 EUR". */
  public Locator payButton() {
    return page.getByRole(
        AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("^Pay ")));
  }

  /** Pays with the test card that the gateway approves, and waits for the issued pass. */
  public BuyPassPage payApproved() {
    page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName("Payment approved")).check();
    payButton().click();
    assertThat(heading("Your pass")).isVisible();
    return this;
  }

  /** The details of the issued pass: paid, valid from, valid until. */
  public Locator issuedPass() {
    return page.getByRole(AriaRole.MAIN);
  }

  public SearchPage findVehicle() {
    page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Find a vehicle")).click();
    return new SearchPage(page);
  }

  private Locator heading(String name) {
    return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(name).setLevel(1));
  }
}
