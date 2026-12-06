package pt.ua.deti.tqs.p11.e2e.support;

/**
 * Where the stack under test is and who may set it up, read from environment variables, so the same
 * tests run against a local stack, the one the CI job starts, or the deployed environment.
 */
public final class E2eSettings {

  private E2eSettings() {}

  /** The frontend of the stack under test. nginx forwards /api to the backend (same origin). */
  public static String baseUrl() {
    return optional("BASE_URL", "http://localhost");
  }

  /**
   * The platform admin, who creates the accounts each journey needs. In CI, scripts/ci-env.sh sets
   * E2E_ADMIN_EMAIL; locally, the ADMIN_EMAIL of your .env works too.
   */
  public static String adminEmail() {
    return required("E2E_ADMIN_EMAIL", "ADMIN_EMAIL");
  }

  /** The password of {@link #adminEmail()}. */
  public static String adminPassword() {
    return required("E2E_ADMIN_PASSWORD", "ADMIN_PASSWORD");
  }

  /** HEADED=true shows the browser, to watch a journey run locally. */
  public static boolean headless() {
    return !Boolean.parseBoolean(optional("HEADED", "false"));
  }

  private static String optional(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value;
  }

  private static String required(String name, String alternative) {
    String value = optional(name, optional(alternative, ""));
    if (value.isEmpty()) {
      throw new IllegalStateException(
          "Set " + name + " (or " + alternative + ") to run the end-to-end tests");
    }
    return value;
  }
}
