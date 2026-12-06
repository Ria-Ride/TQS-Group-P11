package pt.ua.deti.tqs.p11.config;

import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;
import pt.ua.deti.tqs.p11.application.demo.DemoTourist;

/**
 * The demo history (KAN-752), read from app.demo.history.*: the seed of its random source and the
 * tourist who can log in to see it (US07). The tourist comes from DEMO_TOURIST_NAME,
 * DEMO_TOURIST_EMAIL and DEMO_TOURIST_PASSWORD (see application.properties); never committed.
 */
@ConfigurationProperties("app.demo.history")
public record DemoHistoryProperties(
    @DefaultValue("752") long seed,
    @DefaultValue("Demo Tourist") String touristName,
    String touristEmail,
    String touristPassword) {

  /** The tourist, when both email and password are set. */
  Optional<DemoTourist> tourist() {
    if (StringUtils.hasText(touristEmail) && StringUtils.hasText(touristPassword)) {
      return Optional.of(new DemoTourist(touristName, touristEmail, touristPassword));
    }
    return Optional.empty();
  }

  /** Hides the password, so it never reaches a log. */
  @Override
  public String toString() {
    return "DemoHistoryProperties[seed=" + seed + ", touristEmail=" + touristEmail + "]";
  }
}
