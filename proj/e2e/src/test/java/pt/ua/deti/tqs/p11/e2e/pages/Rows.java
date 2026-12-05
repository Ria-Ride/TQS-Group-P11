package pt.ua.deti.tqs.p11.e2e.pages;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/**
 * Finds a table row by the exact text of one of its cells. Exact, because codes of one run share a
 * prefix: "e2e-hub-x-1" must not match the row of "e2e-hub-x-12".
 */
final class Rows {

  private Rows() {}

  /** A row whose header cell ({@code <th scope="row">}) is exactly the text. */
  static Locator withHeader(Page page, Locator table, String text) {
    return table
        .getByRole(AriaRole.ROW)
        .filter(
            new Locator.FilterOptions().setHas(page.getByRole(AriaRole.ROWHEADER, exact(text))));
  }

  /** A row with a data cell ({@code <td>}) that is exactly the text. */
  static Locator withCell(Page page, Locator table, String text) {
    return table
        .getByRole(AriaRole.ROW)
        .filter(new Locator.FilterOptions().setHas(page.getByRole(AriaRole.CELL, exact(text))));
  }

  private static Page.GetByRoleOptions exact(String name) {
    return new Page.GetByRoleOptions().setName(name).setExact(true);
  }
}
