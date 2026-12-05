package pt.ua.deti.tqs.p11.application.fleet;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleStateChange;

/** Port: the vehicles' state history (BR16). Entries are only added, never changed. */
public interface VehicleStateChangeRepository {

  void save(VehicleStateChange change);

  /** The history of one vehicle, in the order it happened. Empty if it has none. */
  List<VehicleStateChange> findByVehicleId(UUID vehicleId);

  /**
   * US15, BR22: every change made before the instant, of every vehicle; each vehicle's changes in
   * the order they happened. Changes before a KPI period are needed to know the state it starts in.
   */
  List<VehicleStateChange> findAllBefore(Instant at);
}
