package pt.ua.deti.tqs.p11.e2e.accessibility;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.deque.html.axecore.results.AxeResults;
import com.deque.html.axecore.results.Rule;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.LoadState;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import pt.ua.deti.tqs.p11.e2e.accessibility.UiRoutes.Persona;
import pt.ua.deti.tqs.p11.e2e.support.E2eSettings;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Account;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Hub;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Vehicle;

/**
 * T8: runs axe on every route of the web UI, as every persona that can open it ({@link UiRoutes}).
 * A check fails on serious and critical violations of WCAG 2.1 A and AA; minor and moderate ones
 * are only reported. Each check writes its findings to target/axe-reports, plus one row of a
 * summary table for all checks; the Extended tests workflow keeps both.
 *
 * <p>Only the state a page opens in is checked, with data prepared through the API so that lists
 * and tables are not empty. The session is put in sessionStorage before the page loads, as the
 * login page does, so each check opens its page directly. The subclasses set the viewport.
 */
@Tag("T8")
abstract class AccessibilityCheck extends E2eTest {

  private static final List<String> WCAG_21_A_AA =
      List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa");

  /** The impacts that fail a check; the others are only reported. */
  private static final Set<String> BLOCKING = Set.of("critical", "serious");

  private static final List<String> IMPACTS = List.of("critical", "serious", "moderate", "minor");

  private static final Path REPORTS = Path.of("target", "axe-reports");
  private static final Path SUMMARY = REPORTS.resolve("summary.md");

  /** Same key and shape as auth/session.ts of the web UI. */
  private static final String SESSION_KEY = "riaride.session";

  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

  private static final Map<Persona, JsonObject> SESSIONS = new EnumMap<>(Persona.class);

  /** The reports of an earlier run are deleted once, before the first check of this run. */
  private static boolean reportsCleared;

  /** One violated rule, with the elements that break it (CSS selectors). */
  record Finding(String rule, String impact, String help, String helpUrl, List<String> targets) {}

  /** The result of one check, as written to its JSON report. */
  record Scan(
      String viewport, String persona, String route, String url, List<Finding> violations) {}

  /** "desktop" or "phone": names the reports and the summary rows. */
  protected abstract String viewport();

  @BeforeAll
  static void prepareAccountsAndData() throws IOException {
    clearReportsOnce();
    Account operator = data.operator();
    Account technician = data.technician();
    Account clientManager = data.clientManager();
    Account tourist = data.guest();

    // Something in every list: a hub with an available vehicle, a vehicle in maintenance with a
    // ticket assigned to the technician (BR18), and a stay code at a partner hotel. The tourist
    // has no pass, so /passes/buy shows its purchase form, the part of the page with the controls.
    String operatorToken = data.tokenOf(operator);
    Hub hub = data.hub(operatorToken);
    data.activeVehicle(operatorToken, hub.id(), "E_BIKE");
    Vehicle inRepair = data.activeVehicle(operatorToken, hub.id(), "E_BIKE");
    data.assignedTicket(operatorToken, inRepair.id(), technician.id());
    data.stayCode(data.tokenOf(clientManager));

    SESSIONS.put(Persona.TOURIST, grantOf(tourist));
    SESSIONS.put(Persona.OPERATOR, grantOf(operator));
    SESSIONS.put(Persona.TECHNICIAN, grantOf(technician));
    SESSIONS.put(Persona.CLIENT_MANAGER, grantOf(clientManager));
    SESSIONS.put(
        Persona.ADMIN, api.logInGrant(E2eSettings.adminEmail(), E2eSettings.adminPassword()));
  }

  /** Every route of every persona, as (persona, route). */
  static Stream<Arguments> pages() {
    return Stream.of(Persona.values())
        .flatMap(persona -> UiRoutes.of(persona).stream().map(r -> Arguments.of(persona, r)));
  }

  @ParameterizedTest(name = "{0} {1}")
  @MethodSource("pages")
  void pageHasNoSeriousOrCriticalViolations(Persona persona, String route) throws IOException {
    openAs(persona, route);

    AxeResults results = new AxeBuilder(page).withTags(WCAG_21_A_AA).analyze();
    assertFalse(results.isErrored(), () -> "axe failed: " + results.getErrorMessage());
    Scan scan =
        new Scan(viewport(), nameOf(persona), route, page.url(), findings(results.getViolations()));
    report(scan);

    List<Finding> blocking =
        scan.violations().stream().filter(f -> BLOCKING.contains(f.impact())).toList();
    assertTrue(blocking.isEmpty(), () -> describe(blocking));
  }

  /** Opens the route as the persona, and waits until the page has loaded its data. */
  private void openAs(Persona persona, String route) {
    if (persona != Persona.ANONYMOUS) {
      JsonObject grant = SESSIONS.get(persona);
      JsonObject session = new JsonObject();
      session.addProperty("userId", grant.get("userId").getAsString());
      session.addProperty("accessToken", grant.get("accessToken").getAsString());
      context.addInitScript(
          "window.sessionStorage.setItem("
              + GSON.toJson(SESSION_KEY)
              + ", "
              + GSON.toJson(session.toString())
              + ");");
    }
    page.navigate(route);
    assertThat(page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1)))
        .isVisible();
    page.waitForLoadState(LoadState.NETWORKIDLE);
    // A page the persona may not open sends it elsewhere: then the wrong page would be checked.
    assertThat(page).hasURL(E2eSettings.baseUrl() + route);
  }

  private static JsonObject grantOf(Account account) {
    return api.logInGrant(account.email(), account.password());
  }

  private static List<Finding> findings(List<Rule> violations) {
    return violations.stream()
        .map(rule ->
            new Finding(
                rule.getId(), rule.getImpact(), rule.getHelp(), rule.getHelpUrl(), targetsOf(rule)))
        .toList();
  }

  /** The CSS selectors of the elements that break the rule. */
  private static List<String> targetsOf(Rule rule) {
    return rule.getNodes().stream().map(node -> String.valueOf(node.getTarget())).toList();
  }

  private static String describe(List<Finding> blocking) {
    StringBuilder text =
        new StringBuilder(blocking.size() + " serious or critical WCAG 2.1 A/AA violation(s):");
    for (Finding finding : blocking) {
      text.append("\n- [")
          .append(finding.impact())
          .append("] ")
          .append(finding.rule())
          .append(": ")
          .append(finding.help())
          .append(" (")
          .append(finding.helpUrl())
          .append(')');
      finding.targets().forEach(target -> text.append("\n    ").append(target));
    }
    return text.toString();
  }

  /** Writes the JSON report of the check and adds its row to the summary table. */
  private static void report(Scan scan) throws IOException {
    Path folder = REPORTS.resolve(scan.viewport());
    Files.createDirectories(folder);
    Files.writeString(
        folder.resolve(scan.persona() + "_" + slugOf(scan.route()) + ".json"), GSON.toJson(scan));

    if (Files.notExists(SUMMARY)) {
      Files.writeString(
          SUMMARY,
          """
          ## Accessibility checks (axe, WCAG 2.1 A and AA)

          Violated rules per page; critical and serious ones fail the check.

          | Viewport | Persona | Route | Critical | Serious | Moderate | Minor |
          |---|---|---|---|---|---|---|
          """);
    }
    StringBuilder row =
        new StringBuilder("| ")
            .append(scan.viewport())
            .append(" | ")
            .append(scan.persona())
            .append(" | `")
            .append(scan.route())
            .append("` |");
    for (String impact : IMPACTS) {
      long count = scan.violations().stream().filter(f -> impact.equals(f.impact())).count();
      row.append(' ').append(count).append(" |");
    }
    Files.writeString(SUMMARY, row.append('\n').toString(), StandardOpenOption.APPEND);
  }

  private static synchronized void clearReportsOnce() throws IOException {
    if (reportsCleared) {
      return;
    }
    if (Files.exists(REPORTS)) {
      try (Stream<Path> paths = Files.walk(REPORTS)) {
        for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
          Files.delete(path);
        }
      }
    }
    reportsCleared = true;
  }

  private static String nameOf(Persona persona) {
    return persona.name().toLowerCase(Locale.ROOT).replace('_', '-');
  }

  /** "/" becomes "home", "/operator/fleet" becomes "operator-fleet". */
  private static String slugOf(String route) {
    return "/".equals(route) ? "home" : route.substring(1).replace('/', '-');
  }
}
