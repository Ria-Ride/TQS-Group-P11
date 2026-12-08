package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Data of station_status.json: what can be rented and returned at each hub now. */
public record GbfsStationStatus(List<Station> stations) {

  /** The state of one hub. */
  public record Station(
      @JsonProperty("station_id") String stationId,
      @JsonProperty("num_vehicles_available") int numVehiclesAvailable,
      @JsonProperty("vehicle_types_available") List<VehicleTypeCount> vehicleTypesAvailable,
      @JsonProperty("num_docks_available") int numDocksAvailable,
      @JsonProperty("is_installed") boolean installed,
      @JsonProperty("is_renting") boolean renting,
      @JsonProperty("is_returning") boolean returning,
      @JsonProperty("last_reported") String lastReported) {}

  /** How many vehicles of one type can be rented at the hub. */
  public record VehicleTypeCount(
      @JsonProperty("vehicle_type_id") String vehicleTypeId, int count) {}
}
