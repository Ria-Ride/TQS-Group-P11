package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import java.time.Clock;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import pt.ua.deti.tqs.p11.application.fleet.HubAvailabilityUseCase;
import pt.ua.deti.tqs.p11.application.fleet.HubManagementUseCase;
import pt.ua.deti.tqs.p11.application.fleet.HubOccupancy;

/**
 * The public GBFS v3.0 feed (T9), so trip planners can show the hubs and what they hold. Read only
 * and open to anyone without a token (SecurityConfiguration and the access matrix). Every file is
 * made from the current state at each request.
 */
@RestController
@RequestMapping(path = GbfsFeedController.PATH, produces = MediaType.APPLICATION_JSON_VALUE)
class GbfsFeedController {

  static final String PATH = "/gbfs/v3";

  private final GbfsFeedMapper mapper;
  private final HubManagementUseCase hubs;
  private final HubAvailabilityUseCase availability;
  private final Clock clock;

  GbfsFeedController(
      GbfsFeedMapper mapper,
      HubManagementUseCase hubs,
      HubAvailabilityUseCase availability,
      Clock clock) {
    this.mapper = mapper;
    this.hubs = hubs;
    this.availability = availability;
    this.clock = clock;
  }

  /**
   * The URLs are absolute, as GBFS requires. Behind nginx they carry the public host and the /api
   * prefix, taken from the X-Forwarded-* headers (server.request.header.forwarded.*).
   */
  @GetMapping("/gbfs.json")
  GbfsFile<GbfsDiscovery> discovery() {
    String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().path(PATH).toUriString();
    return mapper.discovery(baseUrl, clock.instant());
  }

  @GetMapping("/system_information.json")
  GbfsFile<GbfsSystemInformation> systemInformation() {
    return mapper.systemInformation(clock.instant());
  }

  @GetMapping("/vehicle_types.json")
  GbfsFile<GbfsVehicleTypes> vehicleTypes() {
    return mapper.vehicleTypes(clock.instant());
  }

  @GetMapping("/station_information.json")
  GbfsFile<GbfsStationInformation> stationInformation() {
    List<HubOccupancy> occupancy = hubs.list();
    return mapper.stationInformation(
        occupancy.stream().map(HubOccupancy::hub).toList(), clock.instant());
  }

  @GetMapping("/station_status.json")
  GbfsFile<GbfsStationStatus> stationStatus() {
    return mapper.stationStatus(availability.all(), clock.instant());
  }
}
