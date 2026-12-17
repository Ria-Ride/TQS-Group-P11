package pt.ua.deti.tqs.p11.application.fleet;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;

/**
 * The availability of every hub, for the public GBFS feed (T9) and the hubs of the app (KAN-2400:
 * the tourist home page and the hub map). A vehicle is available exactly when the US02 search says
 * a tourist can book it, because the count is made from that search: the feed and the app cannot
 * disagree. Every vehicle the search lists is at the hub and takes a slot (BR14).
 */
public class HubAvailabilityUseCase {

  private final HubRepository hubs;
  private final VehicleSearchUseCase search;

  public HubAvailabilityUseCase(HubRepository hubs, VehicleSearchUseCase search) {
    this.hubs = Objects.requireNonNull(hubs, "hubs");
    this.search = Objects.requireNonNull(search, "search");
  }

  /** Every hub, ordered by code. One search per hub: fine for a fleet of a few dozen hubs. */
  public List<HubAvailability> all() {
    return hubs.findAll().stream().map(this::availability).toList();
  }

  /** One hub, as {@link #all()} counts it. */
  public HubAvailability of(UUID hubId) {
    return availability(hubs.findById(hubId).orElseThrow(() -> new HubNotFoundException(hubId)));
  }

  private HubAvailability availability(Hub hub) {
    List<SearchedVehicle> held = search.search(hub.id());
    Map<VehicleType, Integer> available = new EnumMap<>(VehicleType.class);
    for (SearchedVehicle searched : held) {
      if (searched.bookability().isBookable()) {
        available.merge(searched.vehicle().type(), 1, Integer::sum);
      }
    }
    return new HubAvailability(hub, held.size(), available);
  }
}
