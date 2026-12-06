package pt.ua.deti.tqs.p11.application.demo;

import java.util.Objects;

/**
 * KAN-752: the tourist someone logs in as to see a tourist dashboard (US07) with past rides. Its
 * email and password come from the environment (DEMO_TOURIST_*), never from the repository.
 */
public record DemoTourist(String name, String email, String password) {

  public DemoTourist {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(password, "password");
  }

  /** Hides the password, so it never reaches a log. */
  @Override
  public String toString() {
    return "DemoTourist[" + name + ", " + email + "]";
  }
}
