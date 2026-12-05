package pt.ua.deti.tqs.p11.e2e.pages;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/** /register: a tourist creates a guest account with a name and an email (US01). */
public final class RegisterPage {

  private final Page page;

  private RegisterPage(Page page) {
    this.page = page;
  }

  public static RegisterPage open(Page page) {
    page.navigate("/register");
    return new RegisterPage(page);
  }

  public HomePage createAccount(String name, String email, String password) {
    page.getByLabel("Name").fill(name);
    page.getByLabel("Email").fill(email);
    page.getByLabel("Password").fill(password);
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Create account")).click();
    return new HomePage(page);
  }
}
