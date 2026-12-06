package pt.ua.deti.tqs.p11.adapter.metrics;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import pt.ua.deti.tqs.p11.application.telemetry.ReadingOutcome;
import pt.ua.deti.tqs.p11.application.telemetry.TelemetryIngestionPort;
import pt.ua.deti.tqs.p11.application.telemetry.VehicleReading;

/**
 * Decorator of the telemetry port (US15): passes every reading on unchanged and records its lag,
 * from the timestamp the vehicle put on it to the moment the platform processes it. Measuring here
 * keeps Micrometer out of both the MQTT adapter and the core, and works for any simulator adapter.
 */
public class LagMeasuringTelemetryIngestion implements TelemetryIngestionPort {

  private final TelemetryIngestionPort ingestion;
  private final MicrometerTechnicalMetrics metrics;
  private final Clock clock;

  public LagMeasuringTelemetryIngestion(
      TelemetryIngestionPort ingestion, MicrometerTechnicalMetrics metrics, Clock clock) {
    this.ingestion = Objects.requireNonNull(ingestion, "ingestion");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public ReadingOutcome report(VehicleReading reading) {
    metrics.recordTelemetryLag(Duration.between(reading.timestamp(), clock.instant()));
    return ingestion.report(reading);
  }
}
