package pt.ua.deti.tqs.p11.e2e.accessibility;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Keeps the route matrix of the accessibility checks (T8) in step with the router of the web UI: a
 * route added to App.tsx with no accessibility checks fails here, and so does a route still in the
 * matrix after it left App.tsx. Plain JUnit: no browser and no stack needed.
 */
@DisplayName("T8: the accessibility checks cover every route of the web UI")
class UiRoutesTest {

  /** The router of the web UI. Maven runs the tests from proj/e2e. */
  private static final Path APP = Path.of("..", "frontend", "src", "App.tsx");

  private static final Pattern ROUTE_PATH = Pattern.compile("<Route\\s+path=\"([^\"]+)\"");

  /** The catch-all route only redirects to "/", so it has no page of its own. */
  private static final String CATCH_ALL = "*";

  @Test
  void everyRouteOfTheWebUiIsChecked() throws IOException {
    Set<String> unchecked = new TreeSet<>(routesOfTheWebUi());
    unchecked.removeAll(UiRoutes.all());
    assertTrue(
        unchecked.isEmpty(), "Routes of App.tsx with no accessibility checks: " + unchecked);
  }

  @Test
  void everyCheckedRouteExistsInTheWebUi() throws IOException {
    Set<String> unknown = new TreeSet<>(UiRoutes.all());
    unknown.removeAll(routesOfTheWebUi());
    assertTrue(unknown.isEmpty(), "Routes checked but no longer in App.tsx: " + unknown);
  }

  private static Set<String> routesOfTheWebUi() throws IOException {
    Matcher matcher = ROUTE_PATH.matcher(Files.readString(APP));
    Set<String> routes = new TreeSet<>();
    while (matcher.find()) {
      routes.add(matcher.group(1));
    }
    routes.remove(CATCH_ALL);
    assertFalse(routes.isEmpty(), "No <Route path=...> found in " + APP.toAbsolutePath());
    return routes;
  }
}