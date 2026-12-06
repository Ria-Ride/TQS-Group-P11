package pt.ua.deti.tqs.p11.config;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import pt.ua.deti.tqs.p11.application.kpi.Slo;

/**
 * The SLOs the technical metrics are shown against (US15), read from app.slo.*: API latency p95,
 * error rate (5xx) in percent, telemetry lag p95.
 */
@ConfigurationProperties("app.slo")
public record SloProperties(
    @DefaultValue("500ms") Duration apiLatencyP95,
    @DefaultValue("1.0") BigDecimal errorRatePercent,
    @DefaultValue("5s") Duration telemetryLagP95) {

  Slo toSlo() {
    return new Slo(apiLatencyP95, errorRatePercent, telemetryLagP95);
  }
}
