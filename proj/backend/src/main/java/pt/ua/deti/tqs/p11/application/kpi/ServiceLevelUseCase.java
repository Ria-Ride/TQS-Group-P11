package pt.ua.deti.tqs.p11.application.kpi;

import java.math.BigDecimal;
import java.util.Objects;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/** US15, BR22: the client manager reads and changes the availability target of the SLA. */
public class ServiceLevelUseCase {

  private final ServiceLevelRepository repository;

  public ServiceLevelUseCase(ServiceLevelRepository repository) {
    this.repository = Objects.requireNonNull(repository, "repository");
  }

  public ServiceLevel current() {
    return repository.current();
  }

  /**
   * @throws pt.ua.deti.tqs.p11.domain.kpi.InvalidServiceLevelException if the target is outside 0.0
   *     to 100.0 or has more than one decimal; nothing is saved
   */
  public ServiceLevel change(BigDecimal availabilityTarget) {
    return repository.save(new ServiceLevel(availabilityTarget));
  }
}
