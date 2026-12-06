package pt.ua.deti.tqs.p11.adapter.in.web.kpi;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import pt.ua.deti.tqs.p11.application.kpi.Slo;
import pt.ua.deti.tqs.p11.application.kpi.TechnicalKpis;
import pt.ua.deti.tqs.p11.application.kpi.TechnicalMetrics;

/**
 * The technical metrics against the SLOs (US15). Latency and lag are in milliseconds, the error
 * rate in percent. A metric not measured yet has a null value and a null met.
 */
record TechnicalKpiResponse(
    Instant since, Metric apiLatencyP95, Metric errorRate, Metric telemetryLag) {

  record Metric(BigDecimal value, BigDecimal slo, String unit, Boolean met) {}

  static TechnicalKpiResponse from(TechnicalKpis kpis) {
    TechnicalMetrics measured = kpis.measured();
    Slo slo = kpis.slo();
    return new TechnicalKpiResponse(
        measured.since(),
        new Metric(
            millis(measured.apiLatencyP95()),
            millis(slo.apiLatencyP95()),
            "ms",
            kpis.apiLatencyMet().orElse(null)),
        new Metric(
            measured.errorRatePercent().orElse(null),
            slo.errorRatePercent(),
            "%",
            kpis.errorRateMet().orElse(null)),
        new Metric(
            millis(measured.telemetryLagP95()),
            millis(slo.telemetryLagP95()),
            "ms",
            kpis.telemetryLagMet().orElse(null)));
  }

  private static BigDecimal millis(Optional<Duration> time) {
    return time.map(TechnicalKpiResponse::millis).orElse(null);
  }

  private static BigDecimal millis(Duration time) {
    return BigDecimal.valueOf(time.toMillis());
  }
}
