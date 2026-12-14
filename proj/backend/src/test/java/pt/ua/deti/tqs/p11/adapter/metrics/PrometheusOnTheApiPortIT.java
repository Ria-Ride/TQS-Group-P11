package pt.ua.deti.tqs.p11.adapter.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.support.ApiClient;

/**
 * D6 (KAN-2269), defence in depth: should the actuator be moved back to the API port (no
 * management.server.port), the metrics are still refused there, as nginx forwards that port.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "management.server.port=")
@Import(TestcontainersConfiguration.class)
class PrometheusOnTheApiPortIT {

  @Value("${local.server.port}")
  private int apiPort;

  @Test
  void prometheus_withTheActuatorOnTheApiPort_isRefused() {
    HttpStatus status =
        HttpStatus.valueOf(
            ApiClient.forPort(apiPort)
                .get()
                .uri("/actuator/prometheus")
                .retrieve()
                .toBodilessEntity()
                .getStatusCode()
                .value());

    assertThat(status).isEqualTo(HttpStatus.UNAUTHORIZED);
  }
}
