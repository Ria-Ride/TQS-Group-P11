package pt.ua.deti.tqs.p11.application.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static pt.ua.deti.tqs.p11.domain.fleet.VehicleState.AVAILABLE;
import static pt.ua.deti.tqs.p11.domain.fleet.VehicleState.DEACTIVATED;
import static pt.ua.deti.tqs.p11.domain.fleet.VehicleState.IN_TRANSIT;
import static pt.ua.deti.tqs.p11.domain.fleet.VehicleState.IN_USE;
import static pt.ua.deti.tqs.p11.domain.fleet.VehicleState.MAINTENANCE;
import static pt.ua.deti.tqs.p11.domain.fleet.VehicleState.RESERVED;
import static pt.ua.deti.tqs.p11.domain.fleet.VehicleState.RETIRED;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;

/**
 * The operator's fleet overview (US12): vehicles per state across the fleet and per hub, and
 * which hubs are nearly empty (BR24) or full (BR14). The limits of both rules are tested in
 * HubTest; here, that the use case counts the right vehicles and gives each rule the right count.
 */
@ExtendWith(MockitoExtension.class)
class FleetOverviewUseCaseTest {

  private static final GeoPosition CANAL_CENTRAL = new GeoPosition(40.6405, -8.6538);
  private static final Hub HUB_01 = hub("hub-01", 1, 10);
  private static final Hub HUB_02 = hub("hub-02", 2, 5);

  @Mock private HubRepository hubs;
  @Mock private VehicleRepository vehicles;

  private FleetOverviewUseCase useCase;
  private final List<Vehicle> fleet = new ArrayList<>();

  @BeforeEach
  void setUp() {
    useCase = new FleetOverviewUseCase(hubs, vehicles);
  }

  private static Hub hub(String code, int n, int capacity) {
    UUID id = UUID.fromString("2b3c4d5e-0000-4000-8000-00000000010" + n);
    return new Hub(id, FleetCode.of(code), "Hub " + code, CANAL_CENTRAL, capacity);
  }

  /** count vehicles in the state, at the hub; hub is null for states that belong to no hub. */
  private void given(int count, VehicleState state, Hub hub) {
    for (int i = 0; i < count; i++) {
      String code = "bike-%04d".formatted(fleet.size() + 1);
      fleet.add(
          new Vehicle(
              UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8)),
              FleetCode.of(code),
              VehicleType.E_BIKE,
              state,
              hub == null ? null : hub.id()));
    }
  }

  private FleetOverview overviewOf(Hub... registered) {
    when(hubs.findAll()).thenReturn(List.of(registered));
    when(vehicles.findAll()).thenReturn(fleet);
    return useCase.overview();
  }

  @Test
  void overview_countsEveryVehicleByState_acrossTheFleet() {
    given(1, DEACTIVATED, HUB_02);
    given(3, AVAILABLE, HUB_01);
    given(1, RESERVED, HUB_01);
    given(2, IN_USE, null);
    given(1, IN_TRANSIT, null);
    given(1, RETIRED, null);

    assertThat(overviewOf(HUB_01, HUB_02).vehiclesByState())
        .isEqualTo(
            Map.of(
                DEACTIVATED, 1,
                AVAILABLE, 3,
                RESERVED, 1,
                IN_USE, 2,
                MAINTENANCE, 0,
                IN_TRANSIT, 1,
                RETIRED, 1));
  }

  @Test
  void overview_countsTheVehiclesOfEachHubByState_inTheOrderOfTheHubs() {
    given(2, AVAILABLE, HUB_01);
    given(1, RESERVED, HUB_01);
    given(1, MAINTENANCE, HUB_01);
    given(1, DEACTIVATED, HUB_02);
    given(1, AVAILABLE, HUB_02);
    given(1, IN_USE, null);

    List<HubOverview> overview = overviewOf(HUB_01, HUB_02).hubs();

    assertThat(overview).extracting(HubOverview::hub).containsExactly(HUB_01, HUB_02);
    assertThat(overview.get(0).vehiclesByState())
        .isEqualTo(Map.of(DEACTIVATED, 0, AVAILABLE, 2, RESERVED, 1, MAINTENANCE, 1));
    assertThat(overview.get(0).held()).isEqualTo(4);
    assertThat(overview.get(1).vehiclesByState())
        .isEqualTo(Map.of(DEACTIVATED, 1, AVAILABLE, 1, RESERVED, 0, MAINTENANCE, 0));
    assertThat(overview.get(1).held()).isEqualTo(2);
  }

  /** BR24 counts only Available vehicles: with all 7 held, hub-01 would not be nearly empty. */
  @Test
  void overview_hubWithFewAvailableButManyReserved_isNearlyEmptyAndNotFull() {
    given(2, AVAILABLE, HUB_01);
    given(5, RESERVED, HUB_01);

    HubOverview hub01 = overviewOf(HUB_01).hubs().get(0);

    assertThat(hub01.nearlyEmpty()).isTrue();
    assertThat(hub01.full()).isFalse();
  }

  /** BR14 counts every vehicle held: hub-02 (capacity 5) is full of vehicles nobody can rent. */
  @Test
  void overview_hubFullOfVehiclesInMaintenance_isNearlyEmptyAndFull() {
    given(1, AVAILABLE, HUB_02);
    given(4, MAINTENANCE, HUB_02);

    HubOverview hub02 = overviewOf(HUB_02).hubs().get(0);

    assertThat(hub02.nearlyEmpty()).isTrue();
    assertThat(hub02.full()).isTrue();
  }

  @Test
  void overview_hubWithEnoughAvailableAndFreeSlots_isNotFlagged() {
    given(3, AVAILABLE, HUB_01);

    HubOverview hub01 = overviewOf(HUB_01).hubs().get(0);

    assertThat(hub01.nearlyEmpty()).isFalse();
    assertThat(hub01.full()).isFalse();
  }

  @Test
  void overview_noHubsAndNoVehicles_givesZeroForEveryState() {
    FleetOverview overview = overviewOf();

    assertThat(overview.hubs()).isEmpty();
    assertThat(overview.vehiclesByState())
        .hasSize(VehicleState.values().length)
        .allSatisfy((state, count) -> assertThat(count).isZero());
  }
}
