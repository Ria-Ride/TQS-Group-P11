package pt.ua.deti.tqs.p11.adapter.in.demo;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pt.ua.deti.tqs.p11.application.kpi.BusinessKpis;
import pt.ua.deti.tqs.p11.application.kpi.ClientKpiUseCase;

/**
 * Helena Sousa, the institutional client manager of the demo (KAN-2351). She follows the service
 * without depending on the operator (US13): every so often she reads the business KPIs of the last
 * seven days, for every hub, and they are logged. She changes nothing.
 */
public class ClientManagerPersona {

  private static final Logger LOG = LoggerFactory.getLogger(ClientManagerPersona.class);

  private final ClientKpiUseCase kpis;

  public ClientManagerPersona(ClientKpiUseCase kpis) {
    this.kpis = Objects.requireNonNull(kpis, "kpis");
  }

  /**
   * Reads the KPIs. A failure is logged and never passed on, since she only looks.
   *
   * @return the KPIs read, or empty if they could not be read
   */
  public Optional<BusinessKpis> review() {
    try {
      BusinessKpis read = kpis.business(null, null, null);
      LOG.info(
          "Demo client manager: availability {} % (target {} %), average repair {} min",
          read.fleet().availabilityPercent().map(Object::toString).orElse("n/a"),
          read.serviceLevel().availabilityTarget(),
          read.averageTimeToRepair().map(Duration::toMinutes).map(Object::toString).orElse("n/a"));
      return Optional.of(read);
    } catch (RuntimeException e) {
      LOG.warn("Demo client manager could not read the KPIs: {}", e.getMessage());
      return Optional.empty();
    }
  }
}
