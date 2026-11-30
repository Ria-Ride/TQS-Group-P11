package pt.ua.deti.tqs.p11.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.support.ApiClient;
import pt.ua.deti.tqs.p11.support.ApiClient.Registered;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * KAN-734: errors raised by Spring MVC itself (an id of the wrong type, an endpoint that does not
 * exist, a method or media type it does not support, a body that is not JSON) carry the same
 * problem details as every other API error. ZAP (KAN-732) asks for HTML like a browser does, so
 * every case runs with both Accept headers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ApiErrorsApiIT {

  /** What the client accepts: an API client, or a browser and ZAP. */
  enum Accept {
    JSON(MediaType.APPLICATION_JSON),
    HTML(MediaType.TEXT_HTML);

    private final MediaType mediaType;

    Accept(MediaType mediaType) {
      this.mediaType = mediaType;
    }
  }

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {};

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private RestClient http;
  private Registered tourist;
  private Registered admin;

  @BeforeEach
  void registerATouristAndAnAdmin() {
    jdbc.update("DELETE FROM users");
    http = ApiClient.forPort(port);
    tourist = ApiClient.registerGuest(http, "Ana Sousa", "ana.sousa@example.com", "Passw0rd!");
    admin = ApiClient.registerGuest(http, "Carla Mota", "carla.mota@example.com", "Adm1nPass!");
    // Admin roles are only given in the database (US13); the role is read on every request.
    jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.id());
  }

  private ResponseEntity<String> send(HttpMethod method, String uri, String token, Accept accept) {
    return send(method, uri, token, accept, null, null);
  }

  private ResponseEntity<String> send(
      HttpMethod method,
      String uri,
      String token,
      Accept accept,
      MediaType contentType,
      String body) {
    RestClient.RequestBodySpec request =
        http.method(method)
            .uri(uri)
            .accept(accept.mediaType)
            .headers(headers -> {
              if (token != null) {
                headers.setBearerAuth(token);
              }
            });
    if (contentType != null) {
      request = request.contentType(contentType).body(body);
    }
    return request.retrieve().toEntity(String.class);
  }

  /** Same shape as every ApiExceptionHandler error, and nothing about the server's internals. */
  private static Map<String, Object> assertProblem(
      ResponseEntity<String> response, HttpStatus status) {
    assertThat(response.getStatusCode()).isEqualTo(status);
    MediaType type = response.getHeaders().getContentType();
    assertThat(type != null && type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .as("Content-Type was %s", type)
        .isTrue();
    Map<String, Object> body = JSON.readValue(response.getBody(), JSON_OBJECT);
    assertThat(body).containsEntry("status", status.value()).containsKey("errors");
    assertThat((String) body.get("detail"))
        .isNotBlank()
        .doesNotContain("Exception", "java.", "org.springframework");
    return body;
  }

  @ParameterizedTest
  @EnumSource(Accept.class)
  void idOfTheWrongType_returns400ProblemOnThatField(Accept accept) {
    ResponseEntity<String> response =
        send(HttpMethod.GET, "/users/not-a-uuid", tourist.token(), accept);

    Map<String, Object> body = assertProblem(response, HttpStatus.BAD_REQUEST);
    assertThat(body).containsEntry("errors", Map.of("id", "has an invalid value"));
    // The value sent is not echoed back to the client.
    assertThat((String) body.get("detail")).doesNotContain("not-a-uuid");
  }

  @ParameterizedTest
  @EnumSource(Accept.class)
  void endpointThatDoesNotExist_returns404Problem(Accept accept) {
    // Only /admin/** lets any path through security; elsewhere an unknown path is denied by
    // default with a 403 (SecurityErrorsApiIT) and never reaches Spring MVC.
    ResponseEntity<String> response =
        send(HttpMethod.GET, "/admin/no-such-endpoint", admin.token(), accept);

    assertThat(assertProblem(response, HttpStatus.NOT_FOUND)).containsEntry("errors", Map.of());
  }

  @ParameterizedTest
  @EnumSource(Accept.class)
  void methodTheEndpointDoesNotSupport_returns405ProblemListingTheAllowedOnes(Accept accept) {
    ResponseEntity<String> response =
        send(HttpMethod.DELETE, "/admin/users", admin.token(), accept);

    assertThat(assertProblem(response, HttpStatus.METHOD_NOT_ALLOWED))
        .containsEntry("errors", Map.of());
    // RFC 9110: a 405 says which methods the endpoint does support.
    assertThat(response.getHeaders().getAllow()).contains(HttpMethod.GET);
  }

  @ParameterizedTest
  @EnumSource(Accept.class)
  void bodyInAMediaTypeTheEndpointDoesNotRead_returns415Problem(Accept accept) {
    ResponseEntity<String> response =
        send(
            HttpMethod.POST,
            "/auth/login",
            null,
            accept,
            MediaType.TEXT_PLAIN,
            "email=ana.sousa@example.com");

    assertThat(assertProblem(response, HttpStatus.UNSUPPORTED_MEDIA_TYPE))
        .containsEntry("errors", Map.of());
  }

  @ParameterizedTest
  @EnumSource(Accept.class)
  void bodyThatIsNotValidJson_returns400Problem(Accept accept) {
    ResponseEntity<String> response =
        send(
            HttpMethod.POST,
            "/auth/login",
            null,
            accept,
            MediaType.APPLICATION_JSON,
            "{\"email\": ");

    assertThat(assertProblem(response, HttpStatus.BAD_REQUEST)).containsEntry("errors", Map.of());
  }
}
