package pt.ua.deti.tqs.p11.adapter.out.persistence.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.application.kpi.ServiceLevelRepository;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/**
 * The service level (US15, BR22) against a real PostgreSQL. The migration seeds a 90.0 target; a
 * test that changes it puts it back, so the rest of the suite starts from 90.0.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ServiceLevelPersistenceAdapterIT {

  @Autowired private ServiceLevelRepository serviceLevels;
  @Autowired private JdbcTemplate jdbc;

  @AfterEach
  void backToTheSeededTarget() {
    jdbc.update("UPDATE service_level SET availability_target = 90.0");
  }

  @Test
  void current_isTheSeededTarget() {
    assertThat(serviceLevels.current().availabilityTarget()).isEqualByComparingTo("90.0");
  }

  @Test
  void save_replacesTheTargetAndKeepsOneRow() {
    serviceLevels.save(new ServiceLevel(new BigDecimal("95.5")));

    assertThat(serviceLevels.current().availabilityTarget()).isEqualByComparingTo("95.5");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM service_level", Integer.class))
        .isEqualTo(1);
  }
}
