package pt.ua.deti.tqs.p11.adapter.out.persistence.kpi;

import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import pt.ua.deti.tqs.p11.application.kpi.ServiceLevelRepository;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/**
 * ServiceLevelRepository backed by PostgreSQL: the single row of service_level, seeded by the
 * migration. Plain JDBC, as one row with one value needs no JPA entity.
 */
@Component
class ServiceLevelPersistenceAdapter implements ServiceLevelRepository {

  private final JdbcTemplate jdbc;

  ServiceLevelPersistenceAdapter(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public ServiceLevel current() {
    BigDecimal target =
        jdbc.queryForObject(
            "SELECT availability_target FROM service_level WHERE id = 1", BigDecimal.class);
    return new ServiceLevel(target);
  }

  @Override
  public ServiceLevel save(ServiceLevel serviceLevel) {
    jdbc.update(
        "UPDATE service_level SET availability_target = ? WHERE id = 1",
        serviceLevel.availabilityTarget());
    return serviceLevel;
  }
}
