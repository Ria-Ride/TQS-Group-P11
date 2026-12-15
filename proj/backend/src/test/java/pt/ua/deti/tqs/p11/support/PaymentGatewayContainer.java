package pt.ua.deti.tqs.p11.support;

import java.nio.file.Path;
import java.time.Duration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.utility.DockerImageName;

/**
 * The simulated payment gateway (proj/payment-gateway) in a container, built from its Dockerfile,
 * for integration and acceptance tests. The test card in each charge decides the answer:
 * tok_approve, tok_decline, or tok_timeout (answers only after {@link #TIMEOUT_DELAY}, so the
 * backend's read timeout fires first). The image is kept after the tests, so it is built once.
 */
public final class PaymentGatewayContainer {

  /** How long the gateway holds a tok_timeout answer; keep the backend's read timeout below it. */
  public static final Duration TIMEOUT_DELAY = Duration.ofSeconds(5);

  /**
   * The backend's read timeout in tests that use this gateway: below {@link #TIMEOUT_DELAY}, so a
   * tok_timeout charge is still not answered in time, and above how long a gateway that has just
   * started takes to answer its first requests (over one second on slower machines, which made the
   * first charges of a run fail with 504).
   */
  public static final Duration READ_TIMEOUT = Duration.ofSeconds(3);

  private static final int HTTP_PORT = 8080;
  private static final Path SOURCES = Path.of("..", "payment-gateway");

  /**
   * Names an image of the gateway that is already built, so the tests do not build it. CI sets it:
   * there the image is built from the shared layer cache, because a build from scratch downloads
   * the gateway's dependencies from Maven Central, which rate-limits (HTTP 429) the shared runner
   * addresses. Unset (local runs), the image is built from the Dockerfile.
   */
  private static final String IMAGE_VARIABLE = "PAYMENT_GATEWAY_IMAGE";

  private final GenericContainer<?> container =
      newContainer()
          .withEnv("GATEWAY_TIMEOUT_DELAY", TIMEOUT_DELAY.toString())
          .withExposedPorts(HTTP_PORT)
          .waitingFor(Wait.forHttp("/health").forStatusCode(200));

  private static GenericContainer<?> newContainer() {
    String image = System.getenv(IMAGE_VARIABLE);
    if (image != null && !image.isBlank()) {
      return new GenericContainer<>(DockerImageName.parse(image));
    }
    return new GenericContainer<>(
        new ImageFromDockerfile("p11-payment-gateway-test", false)
            .withFileFromPath("Dockerfile", SOURCES.resolve("Dockerfile"))
            .withFileFromPath("pom.xml", SOURCES.resolve("pom.xml"))
            .withFileFromPath("mvnw", SOURCES.resolve("mvnw"))
            .withFileFromPath(".mvn", SOURCES.resolve(".mvn"))
            .withFileFromPath("src", SOURCES.resolve("src")));
  }

  public void start() {
    container.start();
  }

  public void stop() {
    container.stop();
  }

  public String baseUrl() {
    return "http://%s:%d".formatted(container.getHost(), container.getMappedPort(HTTP_PORT));
  }
}
