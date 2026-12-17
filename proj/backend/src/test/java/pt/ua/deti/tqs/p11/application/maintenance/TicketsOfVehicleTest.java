package pt.ua.deti.tqs.p11.application.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.domain.maintenance.FaultCode;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;

/** What Maintenance does for a vehicle of Fleet (BR16, KAN-2398). */
@ExtendWith(MockitoExtension.class)
class TicketsOfVehicleTest {

  private static final UUID BIKE_ID = UUID.fromString("3c4d5e6f-0000-4000-8000-000000000009");

  @Mock private TicketRepository tickets;

  private TicketsOfVehicle ofVehicle;

  @BeforeEach
  void setUp() {
    ofVehicle = new TicketsOfVehicle(tickets);
  }

  private static MaintenanceTicket ticket(String fault) {
    return MaintenanceTicket.openFromFault(
        UUID.randomUUID(),
        BIKE_ID,
        FaultCode.of(fault),
        Instant.parse("2026-11-10T10:00:00Z"),
        Duration.ofHours(24));
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void existFor_answersFromTheTickets(boolean open) {
    when(tickets.existsOpenFor(BIKE_ID)).thenReturn(open);

    assertThat(ofVehicle.existFor(BIKE_ID)).isEqualTo(open);
  }

  @Test
  void cancelFor_savesEveryOpenTicketCancelled() {
    MaintenanceTicket brakes = ticket("BRAKE_WEAR");
    MaintenanceTicket tyre = ticket("FLAT_TIRE");
    when(tickets.findOpenOf(BIKE_ID)).thenReturn(List.of(brakes, tyre));

    ofVehicle.cancelFor(BIKE_ID);

    verify(tickets).save(brakes.cancel());
    verify(tickets).save(tyre.cancel());
  }

  @Test
  void cancelFor_vehicleWithoutOpenTickets_savesNothing() {
    when(tickets.findOpenOf(BIKE_ID)).thenReturn(List.of());

    ofVehicle.cancelFor(BIKE_ID);

    verify(tickets, never()).save(any());
  }
}
