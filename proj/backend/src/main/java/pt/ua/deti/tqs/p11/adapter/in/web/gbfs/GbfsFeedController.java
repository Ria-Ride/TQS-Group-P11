package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(
    name = "Open data (GBFS)",
    description =
        "Public GBFS v3.0 feed of the hubs and what they hold (T9), for trip planners. No token;"
            + " no personal data and no vehicle ids. Every file conforms to the official GBFS"
            + " JSON schema (contract tests in CI).")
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
  @Operation(
      summary = "Discovery file: the absolute URL of every other file of the feed",
      description = "The entry point of the feed: trip planners only need this URL.")
  @ApiResponse(responseCode = "200", description = "gbfs.json")
  @GetMapping("/gbfs.json")
  GbfsFile<GbfsDiscovery> discovery() {
    String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().path(PATH).toUriString();
    return mapper.discovery(baseUrl, clock.instant());
  }

  @Operation(
      summary = "The system: name, languages (pt, en, de), time zone, opening hours, contact")
  @ApiResponse(responseCode = "200", description = "system_information.json")
  @GetMapping("/system_information.json")
  GbfsFile<GbfsSystemInformation> systemInformation() {
    return mapper.systemInformation(clock.instant());
  }

  @Operation(
      summary = "The vehicle types: form factor, propulsion, nominal range and localized name",
      description =
          "E_BIKE is published as e_bike (bicycle, electric_assist), E_SCOOTER as e_scooter"
              + " (scooter_standing, electric).")
  @ApiResponse(responseCode = "200", description = "vehicle_types.json")
  @GetMapping("/vehicle_types.json")
  GbfsFile<GbfsVehicleTypes> vehicleTypes() {
    return mapper.vehicleTypes(clock.instant());
  }

  @Operation(summary = "The hubs as virtual stations: code, name, position and capacity (BR14)")
  @ApiResponse(responseCode = "200", description = "station_information.json")
  @GetMapping("/station_information.json")
  GbfsFile<GbfsStationInformation> stationInformation() {
    List<HubOccupancy> occupancy = hubs.list();
    return mapper.stationInformation(
        occupancy.stream().map(HubOccupancy::hub).toList(), clock.instant());
  }

  @Operation(
      summary = "What can be rented and returned at each hub now",
      description =
          "Vehicles available, in total and per type, are the ones the US02 search marks"
              + " bookable (BR1, BR2). Docks available are the free slots of the hub (BR14); a full"
              + " hub is not returning. ttl is 0: fetch it again every time.")
  @ApiResponse(responseCode = "200", description = "station_status.json")
  @GetMapping("/station_status.json")
  GbfsFile<GbfsStationStatus> stationStatus() {
    return mapper.stationStatus(availability.all(), clock.instant());
  }
}
