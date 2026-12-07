package pt.ua.deti.tqs.p11.e2e.accessibility;

import org.junit.jupiter.api.DisplayName;

/** T8 on the desktop browser of every journey: 1280 × 800, in English. */
@DisplayName("T8: every page passes axe (WCAG 2.1 A/AA) on a desktop")
class AccessibilityDesktopTest extends AccessibilityCheck {

  @Override
  protected String viewport() {
    return "desktop";
  }
}
