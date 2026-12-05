package pt.ua.deti.tqs.p11.adapter.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.application.telemetry.ReadingOutcome;
import pt.ua.deti.tqs.p11.application.telemetry.TelemetryIngestionPort;
import pt.ua.deti.tqs.p11.application.telemetry.VehicleReading;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.LockState;

/** US15: the telemetry lag is from the reading's timestamp to when the platform processes it. */
class LagMeasuringTelemetryIngestionTest {

  private static final Instant NOW = Instant.parse("2026-11-14T09:00:03Z");

  private final TelemetryIngestionPort ingestion = mock(TelemetryIngestionPort.class);
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final MicrometerTechnicalMetrics metrics =
      new MicrometerTechnicalMetrics(new SimpleMeterRegistry(), clock);
  private final LagMeasuringTelemetryIngestion measuring =
      new LagMeasuringTelemetryIngestion(ingestion, metrics, clock);

  @Test
  void report_passesTheReadingOnAndRecordsItsLag() {
    VehicleReading reading =
        new VehicleReading(
            FleetCode.of("bike-0001"),
            80,
            LockState.LOCKED,
            new GeoPosition(40.64, -8.65),
            Instant.parse("2026-11-14T09:00:00Z"));
    when(ingestion.report(reading)).thenReturn(ReadingOutcome.APPLIED);

    assertThat(measuring.report(reading)).isEqualTo(ReadingOutcome.APPLIED);
    assertThat(metrics.read().telemetryLagP95())
        .hasValueSatisfying(
            lag -> assertThat(lag).isBetween(Duration.ofMillis(2900), Duration.ofMillis(3100)));
  }
}
