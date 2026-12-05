package pt.ua.deti.tqs.p11.domain.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** BR22: the availability target is a percentage from 0.0 to 100.0 with at most one decimal. */
class ServiceLevelTest {

  @ParameterizedTest
  @ValueSource(strings = {"0.0", "0", "90.0", "100.0"})
  void new_targetWithinLimits_isAccepted(String target) {
    assertThat(new ServiceLevel(new BigDecimal(target)).availabilityTarget())
        .isEqualByComparingTo(target);
  }

  @ParameterizedTest
  @ValueSource(strings = {"-0.1", "100.1", "90.05"})
  void new_targetOutsideLimitsOrTooPrecise_isRefused(String target) {
    assertThatThrownBy(() -> new ServiceLevel(new BigDecimal(target)))
        .isInstanceOf(InvalidServiceLevelException.class);
  }

  @Test
  void new_missingTarget_isRefused() {
    assertThatThrownBy(() -> new ServiceLevel(null))
        .isInstanceOf(InvalidServiceLevelException.class);
  }
}
