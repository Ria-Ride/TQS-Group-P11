package pt.ua.deti.tqs.p11.application.kpi;

import java.util.Objects;
import java.util.Optional;

/**
 * US15: the technical metrics next to their SLOs. A metric is met when it is at most its SLO; one
 * not measured yet is neither met nor not (empty).
 */
public record TechnicalKpis(TechnicalMetrics measured, Slo slo) {

  public TechnicalKpis {
    Objects.requireNonNull(measured, "measured");
    Objects.requireNonNull(slo, "slo");
  }

  public Optional<Boolean> apiLatencyMet() {
    return measured.apiLatencyP95().map(p95 -> p95.compareTo(slo.apiLatencyP95()) <= 0);
  }

  public Optional<Boolean> errorRateMet() {
    return measured.errorRatePercent().map(rate -> rate.compareTo(slo.errorRatePercent()) <= 0);
  }

  public Optional<Boolean> telemetryLagMet() {
    return measured.telemetryLagP95().map(p95 -> p95.compareTo(slo.telemetryLagP95()) <= 0);
  }
}
