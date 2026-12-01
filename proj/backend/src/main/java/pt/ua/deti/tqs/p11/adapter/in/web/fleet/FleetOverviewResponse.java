package pt.ua.deti.tqs.p11.adapter.in.web.fleet;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import pt.ua.deti.tqs.p11.application.fleet.FleetOverview;
import pt.ua.deti.tqs.p11.application.fleet.HubOverview;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;

/**
 * The fleet status of the operator dashboard (US12). The states keep the order of the vehicle
 * lifecycle (Product Specs 3.3), so the dashboard shows them the same way every time.
 */
record FleetOverviewResponse(Map<VehicleState, Integer> vehiclesByState, List<HubStatus> hubs) {

  /**
   * One hub: the vehicles it holds per state (only the states of a vehicle at a hub), how many in
   * all (BR14), and whether it is nearly empty (BR24) or full (BR14).
   */
  record HubStatus(
      UUID id,
      String code,
      String name,
      int capacity,
      int vehiclesHeld,
      Map<VehicleState, Integer> vehiclesByState,
      boolean nearlyEmpty,
      boolean full) {

    static HubStatus from(HubOverview overview) {
      Hub hub = overview.hub();
      return new HubStatus(
          hub.id(),
          hub.code().value(),
          hub.name(),
          hub.capacity(),
          overview.held(),
          inLifecycleOrder(overview.vehiclesByState()),
          overview.nearlyEmpty(),
          overview.full());
    }
  }

  static FleetOverviewResponse from(FleetOverview overview) {
    return new FleetOverviewResponse(
        inLifecycleOrder(overview.vehiclesByState()),
        overview.hubs().stream().map(HubStatus::from).toList());
  }

  /** VehicleState is declared in lifecycle order; states that were not counted are left out. */
  private static Map<VehicleState, Integer> inLifecycleOrder(Map<VehicleState, Integer> counts) {
    Map<VehicleState, Integer> ordered = new LinkedHashMap<>();
    for (VehicleState state : VehicleState.values()) {
      if (counts.containsKey(state)) {
        ordered.put(state, counts.get(state));
      }
    }
    return ordered;
  }
}
