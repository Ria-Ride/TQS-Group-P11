package pt.ua.deti.tqs.p11.application.fleet;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.Vehicle;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;

/**
 * The fleet status of the operator dashboard (US12): vehicles per state across the fleet and per
 * hub, and which hubs are nearly empty (BR24) or full (BR14). Read-only.
 */
public class FleetOverviewUseCase {

  private final HubRepository hubs;
  private final VehicleRepository vehicles;

  public FleetOverviewUseCase(HubRepository hubs, VehicleRepository vehicles) {
    this.hubs = Objects.requireNonNull(hubs, "hubs");
    this.vehicles = Objects.requireNonNull(vehicles, "vehicles");
  }

  /**
   * Reads every hub and every vehicle once and counts in memory: fine for a fleet of a few hundred
   * vehicles. If the k6 load test (KAN-753) shows it is too slow, replace it with a count grouped
   * by hub and state in VehicleRepository. The two reads are not one snapshot: a change between
   * them shows up at the next refresh, which is enough for a dashboard.
   */
  public FleetOverview overview() {
    List<Hub> allHubs = hubs.findAll();
    List<Vehicle> allVehicles = vehicles.findAll();

    Map<VehicleState, Integer> fleetCounts = zeroFor(Arrays.asList(VehicleState.values()));
    Map<UUID, Map<VehicleState, Integer>> hubCounts = new HashMap<>();
    for (Hub hub : allHubs) {
      hubCounts.put(hub.id(), zeroFor(statesAtHub()));
    }
    for (Vehicle vehicle : allVehicles) {
      fleetCounts.merge(vehicle.state(), 1, Integer::sum);
      Map<VehicleState, Integer> atHub = hubCounts.get(vehicle.hubId());
      // Only vehicles at a hub have one; a hub registered after the hubs were read is left out.
      if (atHub != null) {
        atHub.merge(vehicle.state(), 1, Integer::sum);
      }
    }

    List<HubOverview> hubOverviews =
        allHubs.stream().map(hub -> overviewOf(hub, hubCounts.get(hub.id()))).toList();
    return new FleetOverview(fleetCounts, hubOverviews);
  }

  private static HubOverview overviewOf(Hub hub, Map<VehicleState, Integer> counts) {
    int held = counts.values().stream().mapToInt(Integer::intValue).sum();
    // BR24 looks at what can be rented; BR14 at every slot taken.
    boolean nearlyEmpty = hub.isNearlyEmpty(counts.get(VehicleState.AVAILABLE));
    boolean full = !hub.hasFreeSlot(held);
    return new HubOverview(hub, counts, held, nearlyEmpty, full);
  }

  /** BR14: the states of a vehicle that is physically at a hub. */
  private static List<VehicleState> statesAtHub() {
    return Arrays.stream(VehicleState.values()).filter(VehicleState::isAtHub).toList();
  }

  private static Map<VehicleState, Integer> zeroFor(List<VehicleState> states) {
    Map<VehicleState, Integer> counts = new EnumMap<>(VehicleState.class);
    states.forEach(state -> counts.put(state, 0));
    return counts;
  }
}
