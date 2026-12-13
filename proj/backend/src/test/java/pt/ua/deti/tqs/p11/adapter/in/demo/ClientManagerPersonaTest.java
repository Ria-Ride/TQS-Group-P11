package pt.ua.deti.tqs.p11.adapter.in.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.application.kpi.BusinessKpis;
import pt.ua.deti.tqs.p11.application.kpi.ClientKpiUseCase;
import pt.ua.deti.tqs.p11.domain.kpi.AvailabilityTally;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/** Helena, the client manager persona (KAN-2351): she only looks at the KPIs. */
@ExtendWith(MockitoExtension.class)
class ClientManagerPersonaTest {

  @Mock private ClientKpiUseCase kpis;

  @Test
  void review_readsTheBusinessKpisOfTheLastSevenDaysOfEveryHub() {
    BusinessKpis lastWeek =
        new BusinessKpis(
            LocalDate.parse("2026-12-03"),
            LocalDate.parse("2026-12-09"),
            new ServiceLevel(new BigDecimal("95")),
            new AvailabilityTally(Duration.ofHours(90), Duration.ofHours(5), Duration.ofHours(5)),
            List.of(),
            List.of(),
            Optional.of(Duration.ofMinutes(25)));
    when(kpis.business(null, null, null)).thenReturn(lastWeek);

    assertThat(new ClientManagerPersona(kpis).review()).contains(lastWeek);
    verify(kpis).business(null, null, null);
  }

  /** She only looks: a failure is logged, never passed on to the schedule. */
  @Test
  void review_whenTheKpisCannotBeRead_isEmpty() {
    when(kpis.business(null, null, null)).thenThrow(new IllegalStateException("database down"));

    assertThat(new ClientManagerPersona(kpis).review()).isEmpty();
  }
}
