package pt.ua.deti.tqs.p11.application.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.domain.fleet.BatteryLevel;
import pt.ua.deti.tqs.p11.domain.fleet.BatteryRule;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;

/**
 * T9 (KAN-2275): what the public feed says about each hub. Vehicles are counted as available
 * exactly when the US02 search says a tourist can book them (BR1, BR2), so the feed and the app
 * never disagree; every vehicle at the hub takes a slot (BR14). The search itself is real, over
 * mocked repositories, with a battery floor of 20 %.
 */
@ExtendWith(MockitoExtension.class)
class HubAvailabilityUseCaseTest {

  private static final Hub CENTRAL = hub("hub-03", "Ria Central", 10);
  private static final Hub STATION = hub("hub-05", "Ria Station", 2);

  @Mock private HubRepository hubs;
  @Mock private VehicleRepository vehicles;

  private HubAvailabilityUseCase useCase;

  private static Hub hub(String code, String name, int capacity) {
    UUID id = UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8));
    return new Hub(id, FleetCode.of(code), name, new GeoPosition(40.6405, -8.6538), capacity);
  }

  private static Vehicle vehicle(
      Hub hub, String code, VehicleType type, VehicleState state, Integer batteryPercent) {
    UUID id = UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8));
    Vehicle vehicle = new Vehicle(id, FleetCode.of(code), type, state, hub.id());
    return batteryPercent == null ? vehicle : vehicle.withBattery(BatteryLevel.of(batteryPercent));
  }

  @BeforeEach
  void setUp() {
    BatteryRule rule =
        new BatteryRule(
            BatteryLevel.of(20), Map.of(VehicleType.E_BIKE, 5, VehicleType.E_SCOOTER, 8));
    useCase =
        new HubAvailabilityUseCase(hubs, new VehicleSearchUseCase(hubs, vehicles, () -> rule));
  }

  private void fleetIs(Map<Hub, List<Vehicle>> fleet, Hub... inCodeOrder) {
    when(hubs.findAll()).thenReturn(List.of(inCodeOrder));
    fleet.forEach((hub, held) -> {
      when(hubs.findById(hub.id())).thenReturn(Optional.of(hub));
      when(vehicles.findAtHub(hub.id())).thenReturn(held);
    });
  }

  @Test
  void all_noHubs_returnsAnEmptyList() {
    when(hubs.findAll()).thenReturn(List.of());

    assertThat(useCase.all()).isEmpty();
  }

  @Test
  void all_countsOnlyBookableVehiclesAsAvailableButEveryVehicleAsHeld() {
    fleetIs(
        Map.of(
            CENTRAL,
            List.of(
                vehicle(CENTRAL, "bike-0001", VehicleType.E_BIKE, VehicleState.AVAILABLE, 80),
                vehicle(CENTRAL, "bike-0002", VehicleType.E_BIKE, VehicleState.AVAILABLE, null),
                vehicle(CENTRAL, "bike-0003", VehicleType.E_BIKE, VehicleState.RESERVED, 90),
                vehicle(CENTRAL, "bike-0004", VehicleType.E_BIKE, VehicleState.DEACTIVATED, 90),
                vehicle(CENTRAL, "scooter-0001", VehicleType.E_SCOOTER, VehicleState.AVAILABLE, 10),
                vehicle(
                    CENTRAL, "scooter-0002", VehicleType.E_SCOOTER, VehicleState.MAINTENANCE, 70))),
        CENTRAL);

    HubAvailability central = useCase.all().getFirst();

    assertThat(central.hub()).isEqualTo(CENTRAL);
    assertThat(central.vehiclesHeld()).isEqualTo(6);
    assertThat(central.vehiclesAvailable()).isEqualTo(1);
    assertThat(central.availableByType())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(VehicleType.E_BIKE, 1, VehicleType.E_SCOOTER, 0));
    assertThat(central.freeSlots()).isEqualTo(4);
  }

  @Test
  void all_returnsEveryHubInTheOrderOfTheRepositoryWithEveryTypeCounted() {
    fleetIs(
        Map.of(
            CENTRAL,
            List.of(
                vehicle(
                    CENTRAL, "scooter-0001", VehicleType.E_SCOOTER, VehicleState.AVAILABLE, 90)),
            STATION,
            List.of()),
        CENTRAL,
        STATION);

    List<HubAvailability> result = useCase.all();

    assertThat(result).extracting(HubAvailability::hub).containsExactly(CENTRAL, STATION);
    assertThat(result.get(0).availableByType())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(VehicleType.E_BIKE, 0, VehicleType.E_SCOOTER, 1));
    assertThat(result.get(1).availableByType())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(VehicleType.E_BIKE, 0, VehicleType.E_SCOOTER, 0));
    assertThat(result.get(1).vehiclesAvailable()).isZero();
    assertThat(result.get(1).freeSlots()).isEqualTo(2);
  }

  @Test
  void all_fullHub_hasNoFreeSlots() {
    fleetIs(
        Map.of(
            STATION,
            List.of(
                vehicle(STATION, "bike-0001", VehicleType.E_BIKE, VehicleState.AVAILABLE, 80),
                vehicle(STATION, "bike-0002", VehicleType.E_BIKE, VehicleState.MAINTENANCE, 80))),
        STATION);

    assertThat(useCase.all().getFirst().freeSlots()).isZero();
  }

  /** KAN-2400: one hub, for GET /hubs/{id} and a change of capacity. */
  @Test
  void of_countsTheVehiclesOfThatHubOnly() {
    when(hubs.findById(STATION.id())).thenReturn(Optional.of(STATION));
    when(vehicles.findAtHub(STATION.id()))
        .thenReturn(
            List.of(
                vehicle(STATION, "bike-0001", VehicleType.E_BIKE, VehicleState.AVAILABLE, 80),
                vehicle(STATION, "bike-0002", VehicleType.E_BIKE, VehicleState.MAINTENANCE, 80)));

    HubAvailability station = useCase.of(STATION.id());

    assertThat(station.hub()).isEqualTo(STATION);
    assertThat(station.vehiclesHeld()).isEqualTo(2);
    assertThat(station.vehiclesAvailable()).isEqualTo(1);
  }

  @Test
  void of_unknownHub_throwsHubNotFound() {
    UUID unknown = UUID.nameUUIDFromBytes("hub-99".getBytes(StandardCharsets.UTF_8));
    when(hubs.findById(unknown)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> useCase.of(unknown)).isInstanceOf(HubNotFoundException.class);
  }
}
