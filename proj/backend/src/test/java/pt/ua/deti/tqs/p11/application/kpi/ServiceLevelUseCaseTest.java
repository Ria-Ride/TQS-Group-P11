package pt.ua.deti.tqs.p11.application.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.domain.kpi.InvalidServiceLevelException;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/** US15, BR22: the client manager reads and changes the availability target. */
class ServiceLevelUseCaseTest {

  private final ServiceLevelRepository repository = mock(ServiceLevelRepository.class);
  private final ServiceLevelUseCase useCase = new ServiceLevelUseCase(repository);

  @Test
  void current_isTheStoredServiceLevel() {
    ServiceLevel stored = new ServiceLevel(new BigDecimal("90.0"));
    when(repository.current()).thenReturn(stored);

    assertThat(useCase.current()).isEqualTo(stored);
  }

  @Test
  void change_validTarget_isSaved() {
    when(repository.save(any())).then(returnsFirstArg());

    ServiceLevel changed = useCase.change(new BigDecimal("95.0"));

    assertThat(changed.availabilityTarget()).isEqualByComparingTo("95.0");
    verify(repository).save(changed);
  }

  @Test
  void change_invalidTarget_isRefusedAndNothingIsSaved() {
    BigDecimal tooHigh = new BigDecimal("100.1");

    assertThatThrownBy(() -> useCase.change(tooHigh))
        .isInstanceOf(InvalidServiceLevelException.class);
    verify(repository, never()).save(any());
  }
}
