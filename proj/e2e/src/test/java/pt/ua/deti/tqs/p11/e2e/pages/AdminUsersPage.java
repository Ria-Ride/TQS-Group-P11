package pt.ua.deti.tqs.p11.e2e.pages;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;

/** /admin/users: the platform admin creates accounts and manages their roles (US13). */
public final class AdminUsersPage {

  private final Page page;

  AdminUsersPage(Page page) {
    this.page = page;
    assertThat(
            page.getByRole(
                AriaRole.HEADING,
                new Page.GetByRoleOptions().setName("Manage accounts").setLevel(1)))
        .isVisible();
  }

  /** Creates an account; roleLabel is how the page names the role, such as "Operator". */
  public AdminUsersPage createAccount(
      String name, String email, String password, String roleLabel, boolean fieldTechnician) {
    Locator form =
        page.getByRole(AriaRole.FORM, new Page.GetByRoleOptions().setName("New account"));
    form.getByLabel("Name").fill(name);
    form.getByLabel("Email").fill(email);
    form.getByLabel("Password").fill(password);
    form.getByLabel("Role").selectOption(new SelectOption().setLabel(roleLabel));
    form.getByLabel("Field technician").setChecked(fieldTechnician);
    form.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Create account"))
        .click();
    return this;
  }

  /** The account's row, found by its email: name, email, role, technician, status, actions. */
  public Locator accountRow(String email) {
    return Rows.withCell(page, page.getByRole(AriaRole.TABLE), email);
  }

  /** Logs the admin out, to hand over to the account just created. */
  public LoginPage logOut() {
    return HomePage.open(page).logOut();
  }
}
