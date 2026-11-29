package pt.ua.deti.tqs.p11.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.support.ApiClient;

/**
 * KAN-732: behind the frontend's nginx the API is served under /api. The OpenAPI description must
 * announce that public URL, taken from the X-Forwarded-* headers nginx sets, so Swagger UI and the
 * ZAP API scan call the API and not the web pages. Called directly, it keeps the direct URL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class OpenApiBehindProxyApiIT {

  @Value("${local.server.port}")
  private int port;

  private RestClient http;

  @BeforeEach
  void client() {
    http = ApiClient.forPort(port);
  }

  @Test
  void behindTheProxy_announcesThePublicUrlWithTheApiPrefix() {
    ResponseEntity<Map<String, Object>> response =
        http.get()
            .uri("/v3/api-docs")
            .header("X-Forwarded-Proto", "https")
            .header("X-Forwarded-Host", "ria-ride.example")
            .header("X-Forwarded-Prefix", "/api")
            .retrieve()
            .toEntity(ApiClient.JSON_OBJECT);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody())
        .extractingByKey("servers")
        .asInstanceOf(InstanceOfAssertFactories.LIST)
        .extracting("url")
        .containsExactly("https://ria-ride.example/api");
  }

  @Test
  void calledDirectly_announcesTheDirectUrl() {
    ResponseEntity<Map<String, Object>> response =
        http.get().uri("/v3/api-docs").retrieve().toEntity(ApiClient.JSON_OBJECT);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody())
        .extractingByKey("servers")
        .asInstanceOf(InstanceOfAssertFactories.LIST)
        .extracting("url")
        .containsExactly("http://localhost:" + port);
  }
}
