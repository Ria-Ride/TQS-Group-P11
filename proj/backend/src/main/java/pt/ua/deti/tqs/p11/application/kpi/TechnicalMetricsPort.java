package pt.ua.deti.tqs.p11.application.kpi;

/** Port: where the technical metrics are measured (US15). The core does not know how. */
public interface TechnicalMetricsPort {

  TechnicalMetrics read();
}
