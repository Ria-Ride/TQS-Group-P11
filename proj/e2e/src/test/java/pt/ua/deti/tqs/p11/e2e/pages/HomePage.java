package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/** /, after logging in: the greeting and one link per thing the role may do. */
public final class HomePage {

  private final Page page;

  HomePage(Page page) {
    this.page = page;
  }

  /** Checks that the login worked: the page greets the account by name. */
  public HomePage greets(String name) {
    assertThat(page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1)))
        .hasText("Hello, " + name);
    return this;
  }

  public FleetPage manageFleet() {
    follow("Manage fleet");
    return new FleetPage(page);
  }

  public OperatorDashboardPage operatorDashboard() {
    follow("Operator dashboard");
    return new OperatorDashboardPage(page);
  }

  public TechnicianTicketsPage myTickets() {
    follow("My tickets");
    return new TechnicianTicketsPage(page);
  }

  public TicketsPage maintenanceTickets() {
    follow("Maintenance tickets");
    return new TicketsPage(page);
  }

  public AdminUsersPage manageAccounts() {
    follow("Manage accounts");
    return new AdminUsersPage(page);
  }

  public SearchPage findVehicle() {
    follow("Find a vehicle");
    return new SearchPage(page);
  }

  /** Ends the session; the app goes back to the login page. */
  public LoginPage logOut() {
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Log out")).click();
    return new LoginPage(page);
  }

  /** Opens the home page of whoever is logged in, from anywhere in the app. */
  static HomePage open(Page page) {
    page.navigate("/");
    return new HomePage(page);
  }

  public KpiPage serviceKpis() {
    follow("Service KPIs");
    return new KpiPage(page);
  }

  public BuyPassPage buyPass() {
    follow("Buy a pass");
    return new BuyPassPage(page);
  }

  private void follow(String link) {
    page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(link).setExact(true)).click();
  }
}
