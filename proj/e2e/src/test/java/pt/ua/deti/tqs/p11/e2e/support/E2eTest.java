package pt.ua.deti.tqs.p11.e2e.support;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Tracing;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import java.lang.reflect.Method;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;

/**
 * Base class of every journey: one browser per test class, and a fresh browser context (cookies,
 * storage, session) per test, so no test sees another's login.
 *
 * <p>Each test records a Playwright trace (screenshots and DOM of every step) in
 * target/playwright-traces. To see what happened, drop the file on https://trace.playwright.dev (it
 * runs in the browser; the trace is not uploaded).
 */
public abstract class E2eTest {

  private static final Path TRACES = Path.of("target", "playwright-traces");

  /** Waits of actions; a journey waits for telemetry, which arrives every 10 s. */
  private static final double ACTION_TIMEOUT_MS = 15_000;

  private static final double ASSERTION_TIMEOUT_MS = 10_000;

  protected static Playwright playwright;
  protected static Browser browser;
  protected static ApiClient api;
  protected static TestData data;

  protected BrowserContext context;
  protected Page page;

  @BeforeAll
  static void launchBrowser() {
    playwright = Playwright.create();
    browser =
        playwright
            .chromium()
            .launch(new BrowserType.LaunchOptions().setHeadless(E2eSettings.headless()));
    PlaywrightAssertions.setDefaultAssertionTimeout(ASSERTION_TIMEOUT_MS);
    api = new ApiClient(playwright);
    data = new TestData(api);
  }

  @AfterAll
  static void closeBrowser() {
    if (playwright != null) {
      playwright.close();
    }
  }

  @BeforeEach
  void openPage() {
    context = browser.newContext(contextOptions());
    context.setDefaultTimeout(ACTION_TIMEOUT_MS);
    context.tracing().start(new Tracing.StartOptions().setScreenshots(true).setSnapshots(true));
    page = context.newPage();
  }

  @AfterEach
  void closePage(TestInfo info) {
    context.tracing().stop(new Tracing.StopOptions().setPath(TRACES.resolve(traceName(info))));
    context.close();
  }

  /**
   * A desktop browser in English, on Lisbon time. The tourist pages follow the browser language
   * (US16), so it is fixed here; the US16 test overrides this for German on a phone.
   */
  protected Browser.NewContextOptions contextOptions() {
    return new Browser.NewContextOptions()
        .setBaseURL(E2eSettings.baseUrl())
        .setLocale("en-GB")
        .setTimezoneId("Europe/Lisbon")
        .setViewportSize(1280, 800);
  }

  private static String traceName(TestInfo info) {
    String testClass = info.getTestClass().map(Class::getSimpleName).orElse("E2eTest");
    String method = info.getTestMethod().map(Method::getName).orElse("test");
    return testClass + "-" + method + ".zip";
  }
}
