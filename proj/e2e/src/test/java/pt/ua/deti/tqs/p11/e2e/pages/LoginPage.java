package pt.ua.deti.tqs.p11.e2e.pages;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/** /login, in English. The US16 test logs in in German on its own, to check the words. */
public final class LoginPage {

  private final Page page;

  private LoginPage(Page page) {
    this.page = page;
  }

  public static LoginPage open(Page page) {
    page.navigate("/login");
    return new LoginPage(page);
  }

  public HomePage logIn(String email, String password) {
    page.getByLabel("Email").fill(email);
    page.getByLabel("Password").fill(password);
    page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Log in")).click();
    return new HomePage(page);
  }
}
