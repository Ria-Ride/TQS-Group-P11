package pt.ua.deti.tqs.p11.adapter.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.support.ApiClient;

/**
 * D6 (KAN-2269): Prometheus scrapes the SLO metrics from the management port, which only the Docker
 * network reaches; nginx forwards /api/ to the API port only. The API port keeps /actuator/health
 * (Compose health check, smoke check) and never serves the metrics.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ObservabilityEndpointsIT {

  @Value("${local.server.port}")
  private int apiPort;

  @LocalManagementPort private int managementPort;

  private RestClient api;

  @BeforeEach
  void callOneApiEndpoint() {
    api = ApiClient.forPort(apiPort);
    // One API request, so the latency histograms have a sample to show.
    get(api, "/gbfs/v3/gbfs.json");
  }

  private static ResponseEntity<String> get(RestClient client, String path) {
    // ApiClient never throws on an error status, so the status can be asserted.
    return client.get().uri(path).retrieve().toEntity(String.class);
  }

  private ResponseEntity<String> scrape() {
    return get(ApiClient.forPort(managementPort), "/actuator/prometheus");
  }

  @Test
  void prometheus_onTheManagementPort_exposesTheSloMetrics() {
    ResponseEntity<String> scrape = scrape();

    assertThat(scrape.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(scrape.getBody())
        // SLO1: API latency, all endpoints and per endpoint (POST /bookings), as histograms so
        // PromQL computes the p95 over any window, with a bucket at the 500 ms target.
        .contains("p11_api_latency_seconds_bucket{le=\"0.5\"")
        .contains("http_server_requests_seconds_bucket{")
        .containsPattern("http_server_requests_seconds_bucket\\{[^}]*le=\"0\\.5\"")
        // Error rate: the 5xx counter and the request count it is divided by.
        .contains("p11_api_server_errors_total")
        .contains("p11_api_latency_seconds_count")
        // SLO2: telemetry lag, with a bucket at the 5 s target.
        .contains("p11_telemetry_lag_seconds_bucket{le=\"5.0\"");
  }

  @Test
  void prometheus_onTheApiPort_isNotServed() {
    assertThat(get(api, "/actuator/prometheus").getStatusCode().is2xxSuccessful()).isFalse();
  }

  @Test
  void health_onTheApiPort_isStillUp() {
    ResponseEntity<String> health = get(api, "/actuator/health");

    assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(health.getBody()).contains("\"status\":\"UP\"");
  }
}
