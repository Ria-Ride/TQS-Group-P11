package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import pt.ua.deti.tqs.p11.application.fleet.HubAvailability;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;

/**
 * Turns the fleet into the files of a GBFS v3.0 feed (T9). Only hubs and vehicle types are
 * published: no vehicle ids, positions or bookings, so nobody can follow a ride, and no personal
 * data.
 *
 * <p>Mapping decisions (recorded in the Product Specs): a hub is a virtual station, an area where
 * vehicles are parked and lock themselves, with no docks; its capacity limits how many vehicles it
 * holds (BR14), so its free slots are published as docks available. Text is published in the
 * languages of the UI (US16).
 */
public class GbfsFeedMapper {

  static final String VERSION = "3.0";

  /** The languages of the UI (US16), in the order the feed lists them. */
  static final List<String> LANGUAGES = List.of("pt", "en", "de");

  /** Availability changes all the time, so clients must fetch it again every time. */
  static final int STATUS_TTL_SECONDS = 0;

  /** The system, vehicle types and hubs change rarely. */
  static final int TTL_SECONDS = 60;

  /** The files gbfs.json links to, in the order it lists them. */
  static final List<String> LINKED_FILES =
      List.of("system_information", "vehicle_types", "station_information", "station_status");

  private final GbfsSystem system;

  public GbfsFeedMapper(GbfsSystem system) {
    this.system = Objects.requireNonNull(system, "system");
  }

  /**
   * gbfs.json.
   *
   * @param baseUrl the public URL of the feed, such as https://host/api/gbfs/v3
   */
  public GbfsFile<GbfsDiscovery> discovery(String baseUrl, Instant now) {
    String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    List<GbfsDiscovery.Feed> feeds =
        LINKED_FILES.stream()
            .map(name -> new GbfsDiscovery.Feed(name, base + "/" + name + ".json"))
            .toList();
    return file(now, TTL_SECONDS, new GbfsDiscovery(feeds));
  }

  public GbfsFile<GbfsSystemInformation> systemInformation(Instant now) {
    return file(
        now,
        TTL_SECONDS,
        new GbfsSystemInformation(
            system.systemId(),
            LANGUAGES,
            inEveryLanguage(system.name()),
            system.openingHours(),
            system.feedContactEmail(),
            system.timezone().getId()));
  }

  public GbfsFile<GbfsVehicleTypes> vehicleTypes(Instant now) {
    List<GbfsVehicleTypes.VehicleTypeEntry> types =
        Arrays.stream(VehicleType.values())
            .map(type -> {
              TypeMapping mapping = mappingOf(type);
              return new GbfsVehicleTypes.VehicleTypeEntry(
                  mapping.id(),
                  mapping.formFactor(),
                  mapping.propulsionType(),
                  mapping.maxRangeMeters(),
                  mapping.name());
            })
            .toList();
    return file(now, TTL_SECONDS, new GbfsVehicleTypes(types));
  }

  public GbfsFile<GbfsStationInformation> stationInformation(List<Hub> hubs, Instant now) {
    List<GbfsStationInformation.Station> stations =
        hubs.stream()
            .map(hub ->
                new GbfsStationInformation.Station(
                    hub.code().value(),
                    inEveryLanguage(hub.name()),
                    hub.position().latitude(),
                    hub.position().longitude(),
                    hub.capacity(),
                    true))
            .toList();
    return file(now, TTL_SECONDS, new GbfsStationInformation(stations));
  }

  public GbfsFile<GbfsStationStatus> stationStatus(List<HubAvailability> hubs, Instant now) {
    String reported = timestamp(now);
    List<GbfsStationStatus.Station> stations =
        hubs.stream()
            .map(hub ->
                new GbfsStationStatus.Station(
                    hub.hub().code().value(),
                    hub.vehiclesAvailable(),
                    hub.availableByType().entrySet().stream()
                        .map(entry ->
                            new GbfsStationStatus.VehicleTypeCount(
                                mappingOf(entry.getKey()).id(), entry.getValue()))
                        .toList(),
                    hub.freeSlots(),
                    true,
                    true,
                    // BR14: a full hub refuses the end of a ride.
                    hub.freeSlots() > 0,
                    reported))
            .toList();
    return file(now, STATUS_TTL_SECONDS, new GbfsStationStatus(stations));
  }

  private static <T> GbfsFile<T> file(Instant now, int ttl, T data) {
    return new GbfsFile<>(timestamp(now), ttl, VERSION, data);
  }

  /** RFC 3339 in UTC, without fractions of a second, for example 2026-12-08T11:40:00Z. */
  private static String timestamp(Instant instant) {
    return instant.truncatedTo(ChronoUnit.SECONDS).toString();
  }

  /** For proper names, such as a hub's, which are the same in every language. */
  private static List<LocalizedString> inEveryLanguage(String text) {
    return LANGUAGES.stream().map(language -> new LocalizedString(text, language)).toList();
  }

  /**
   * How a vehicle type is published. The switch has no default, so a new type does not compile
   * until it is mapped. The ranges are nominal values for a full battery: the fleet does not report
   * them, and GBFS requires one for every motorized vehicle. Names are those of the UI.
   */
  private static TypeMapping mappingOf(VehicleType type) {
    return switch (type) {
      case E_BIKE ->
          new TypeMapping(
              "e_bike",
              "bicycle",
              "electric_assist",
              60_000,
              names("Bicicleta elétrica", "E-bike", "E-Bike"));
      case E_SCOOTER ->
          new TypeMapping(
              "e_scooter",
              "scooter_standing",
              "electric",
              30_000,
              names("Trotinete elétrica", "E-scooter", "E-Scooter"));
    };
  }

  /** One name per language, in the order of LANGUAGES (pt, en, de). */
  private static List<LocalizedString> names(String pt, String en, String de) {
    return List.of(
        new LocalizedString(pt, "pt"),
        new LocalizedString(en, "en"),
        new LocalizedString(de, "de"));
  }

  private record TypeMapping(
      String id,
      String formFactor,
      String propulsionType,
      int maxRangeMeters,
      List<LocalizedString> name) {}
}
