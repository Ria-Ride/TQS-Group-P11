package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.application.fleet.HubAvailability;
import pt.ua.deti.tqs.p11.domain.fleet.FleetCode;
import pt.ua.deti.tqs.p11.domain.fleet.GeoPosition;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;

/**
 * T9 (KAN-2275): how the fleet is published in GBFS v3.0. Mapping decisions (recorded in the
 * Product Specs): a hub is a virtual station (no docks; its capacity limits how many vehicles it
 * holds, BR14), and its free slots are published as docks available; an e-bike is an
 * electric-assisted bicycle and an e-scooter an electric standing scooter. Text is published in the
 * languages of the UI (US16). Whether the output conforms to the official schema is checked by
 * GbfsFeedContractApiIT.
 */
class GbfsFeedMapperTest {

  private static final GbfsSystem SYSTEM =
      new GbfsSystem(
          "ria-ride", "Ria Ride", "opendata@riaride.example", ZoneId.of("Europe/Lisbon"), "24/7");

  /** Fractions of a second are dropped from the timestamps. */
  private static final Instant NOW = Instant.parse("2026-12-08T11:40:00.123Z");

  private static final String NOW_RFC_3339 = "2026-12-08T11:40:00Z";

  private static final String BASE_URL = "https://ride.example/api/gbfs/v3";

  private static final Hub CENTRAL = hub("hub-03", "Ria Central", 40.6405, -8.6538, 10);
  private static final Hub STATION = hub("hub-05", "Ria Station", 40.6436, -8.6410, 4);

  private final GbfsFeedMapper mapper = new GbfsFeedMapper(SYSTEM);

  private static Hub hub(String code, String name, double lat, double lon, int capacity) {
    UUID id = UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8));
    return new Hub(id, FleetCode.of(code), name, new GeoPosition(lat, lon), capacity);
  }

  private static List<LocalizedString> inEveryLanguage(String text) {
    return List.of(
        new LocalizedString(text, "pt"),
        new LocalizedString(text, "en"),
        new LocalizedString(text, "de"));
  }

  // ------------------------------------------------------------- every file

  @Test
  void everyFile_hasVersion30AndTheTimeOfTheFeedInRfc3339WithoutFractions() {
    List<GbfsFile<?>> files =
        List.of(
            mapper.discovery(BASE_URL, NOW),
            mapper.systemInformation(NOW),
            mapper.vehicleTypes(NOW),
            mapper.stationInformation(List.of(CENTRAL), NOW),
            mapper.stationStatus(List.of(), NOW));

    assertThat(files)
        .allSatisfy(file -> {
          assertThat(file.version()).isEqualTo("3.0");
          assertThat(file.lastUpdated()).isEqualTo(NOW_RFC_3339);
        });
  }

  /** Availability changes all the time: clients must fetch it again; the rest changes rarely. */
  @Test
  void ttl_isZeroForTheStationStatusAndOneMinuteForTheOtherFiles() {
    assertThat(mapper.stationStatus(List.of(), NOW).ttl()).isZero();
    assertThat(
            List.of(
                mapper.discovery(BASE_URL, NOW).ttl(),
                mapper.systemInformation(NOW).ttl(),
                mapper.vehicleTypes(NOW).ttl(),
                mapper.stationInformation(List.of(), NOW).ttl()))
        .containsOnly(60);
  }

  // ------------------------------------------------------------- gbfs.json

  @Test
  void discovery_linksTheOtherFilesUnderTheBaseUrl() {
    GbfsDiscovery data = mapper.discovery(BASE_URL, NOW).data();

    assertThat(data.feeds())
        .extracting(GbfsDiscovery.Feed::name, GbfsDiscovery.Feed::url)
        .containsExactly(
            tuple("system_information", BASE_URL + "/system_information.json"),
            tuple("vehicle_types", BASE_URL + "/vehicle_types.json"),
            tuple("station_information", BASE_URL + "/station_information.json"),
            tuple("station_status", BASE_URL + "/station_status.json"));
  }

  @Test
  void discovery_baseUrlWithATrailingSlash_doesNotDoubleIt() {
    GbfsDiscovery data = mapper.discovery(BASE_URL + "/", NOW).data();

    assertThat(data.feeds().getFirst().url()).isEqualTo(BASE_URL + "/system_information.json");
  }

  // ------------------------------------------------------------- system_information.json

  @Test
  void systemInformation_publishesTheSystemInTheLanguagesOfTheUi() {
    GbfsSystemInformation data = mapper.systemInformation(NOW).data();

    assertThat(data.systemId()).isEqualTo("ria-ride");
    assertThat(data.languages()).containsExactly("pt", "en", "de");
    assertThat(data.name()).isEqualTo(inEveryLanguage("Ria Ride"));
    assertThat(data.feedContactEmail()).isEqualTo("opendata@riaride.example");
    assertThat(data.timezone()).isEqualTo("Europe/Lisbon");
    assertThat(data.openingHours()).isEqualTo("24/7");
  }

  // ------------------------------------------------------------- vehicle_types.json

  @Test
  void vehicleTypes_mapsEveryTypeToAFormFactorAPropulsionAndARange() {
    List<GbfsVehicleTypes.VehicleTypeEntry> types = mapper.vehicleTypes(NOW).data().vehicleTypes();

    assertThat(types)
        .extracting(
            GbfsVehicleTypes.VehicleTypeEntry::vehicleTypeId,
            GbfsVehicleTypes.VehicleTypeEntry::formFactor,
            GbfsVehicleTypes.VehicleTypeEntry::propulsionType)
        .containsExactly(
            tuple("e_bike", "bicycle", "electric_assist"),
            tuple("e_scooter", "scooter_standing", "electric"));
    assertThat(types).allSatisfy(type -> assertThat(type.maxRangeMeters()).isPositive());
    assertThat(types).hasSameSizeAs(VehicleType.values());
  }

  /** The same names as the UI (frontend i18n locales). */
  @Test
  void vehicleTypes_haveTheirNameInEveryLanguageOfTheUi() {
    List<GbfsVehicleTypes.VehicleTypeEntry> types = mapper.vehicleTypes(NOW).data().vehicleTypes();

    assertThat(types.get(0).name())
        .containsExactly(
            new LocalizedString("Bicicleta elétrica", "pt"),
            new LocalizedString("E-bike", "en"),
            new LocalizedString("E-Bike", "de"));
    assertThat(types.get(1).name())
        .containsExactly(
            new LocalizedString("Trotinete elétrica", "pt"),
            new LocalizedString("E-scooter", "en"),
            new LocalizedString("E-Scooter", "de"));
  }

  // ------------------------------------------------------------- station_information.json

  @Test
  void stationInformation_publishesEveryHubAsAVirtualStationWithItsCapacity() {
    List<GbfsStationInformation.Station> stations =
        mapper.stationInformation(List.of(CENTRAL, STATION), NOW).data().stations();

    assertThat(stations)
        .extracting(
            GbfsStationInformation.Station::stationId,
            GbfsStationInformation.Station::lat,
            GbfsStationInformation.Station::lon,
            GbfsStationInformation.Station::capacity,
            GbfsStationInformation.Station::virtualStation)
        .containsExactly(
            tuple("hub-03", 40.6405, -8.6538, 10, true),
            tuple("hub-05", 40.6436, -8.6410, 4, true));
    assertThat(stations.getFirst().name()).isEqualTo(inEveryLanguage("Ria Central"));
  }

  // ------------------------------------------------------------- station_status.json

  @Test
  void stationStatus_publishesTheBookableVehiclesByTypeAndTheFreeSlotsAsDocks() {
    HubAvailability central =
        new HubAvailability(CENTRAL, 6, Map.of(VehicleType.E_BIKE, 2, VehicleType.E_SCOOTER, 1));

    GbfsStationStatus.Station station =
        mapper.stationStatus(List.of(central), NOW).data().stations().getFirst();

    assertThat(station.stationId()).isEqualTo("hub-03");
    assertThat(station.numVehiclesAvailable()).isEqualTo(3);
    assertThat(station.vehicleTypesAvailable())
        .extracting(
            GbfsStationStatus.VehicleTypeCount::vehicleTypeId,
            GbfsStationStatus.VehicleTypeCount::count)
        .containsExactly(tuple("e_bike", 2), tuple("e_scooter", 1));
    assertThat(station.numDocksAvailable()).isEqualTo(4);
    assertThat(station.installed()).isTrue();
    assertThat(station.renting()).isTrue();
    assertThat(station.returning()).isTrue();
    assertThat(station.lastReported()).isEqualTo(NOW_RFC_3339);
  }

  @Test
  void stationStatus_typeWithNoBookableVehicle_isPublishedWithZero() {
    HubAvailability empty =
        new HubAvailability(STATION, 0, Map.of(VehicleType.E_BIKE, 0, VehicleType.E_SCOOTER, 0));

    GbfsStationStatus.Station station =
        mapper.stationStatus(List.of(empty), NOW).data().stations().getFirst();

    assertThat(station.numVehiclesAvailable()).isZero();
    assertThat(station.vehicleTypesAvailable())
        .extracting(GbfsStationStatus.VehicleTypeCount::count)
        .containsExactly(0, 0);
  }

  /** BR14: a full hub refuses the end of a ride, so it does not accept returns. */
  @Test
  void stationStatus_fullHub_isNotReturningAndHasNoDocksAvailable() {
    HubAvailability full =
        new HubAvailability(STATION, 4, Map.of(VehicleType.E_BIKE, 1, VehicleType.E_SCOOTER, 0));

    GbfsStationStatus.Station station =
        mapper.stationStatus(List.of(full), NOW).data().stations().getFirst();

    assertThat(station.numDocksAvailable()).isZero();
    assertThat(station.returning()).isFalse();
    assertThat(station.renting()).isTrue();
  }
}
