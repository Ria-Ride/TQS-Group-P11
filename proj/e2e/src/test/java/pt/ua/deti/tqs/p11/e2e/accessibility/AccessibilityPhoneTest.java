package pt.ua.deti.tqs.p11.e2e.accessibility;

import com.microsoft.playwright.Browser;
import org.junit.jupiter.api.DisplayName;

/**
 * T8 on a phone, as in the US16 test (390 × 844, touch), but in English: the phone layout hides,
 * stacks and reflows elements, which can change what a screen reader or keyboard user gets.
 */
@DisplayName("T8: every page passes axe (WCAG 2.1 A/AA) on a phone")
class AccessibilityPhoneTest extends AccessibilityCheck {

  @Override
  protected Browser.NewContextOptions contextOptions() {
    return super.contextOptions().setViewportSize(390, 844).setIsMobile(true).setHasTouch(true);
  }

  @Override
  protected String viewport() {
    return "phone";
  }
}
