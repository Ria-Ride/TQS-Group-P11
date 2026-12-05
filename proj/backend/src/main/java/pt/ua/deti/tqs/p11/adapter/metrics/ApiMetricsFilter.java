package pt.ua.deti.tqs.p11.adapter.metrics;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Times every API request and records its status for the technical metrics (US15). The actuator
 * (health checks, metrics scraping) is not the API, so it is left out. One timer for every endpoint
 * gives one p95 for the API; Spring's own http.server.requests keeps one per endpoint.
 */
public class ApiMetricsFilter extends OncePerRequestFilter {

  private final MicrometerTechnicalMetrics metrics;
  private final Clock clock;

  public ApiMetricsFilter(MicrometerTechnicalMetrics metrics, Clock clock) {
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return request.getRequestURI().startsWith("/actuator");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Instant start = clock.instant();
    // An exception that escapes is answered by the server with 500.
    int status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
    try {
      chain.doFilter(request, response);
      status = response.getStatus();
    } finally {
      metrics.recordApiRequest(Duration.between(start, clock.instant()), status);
    }
  }
}
