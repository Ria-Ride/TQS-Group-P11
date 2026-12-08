package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Data of vehicle_types.json: the kinds of vehicle in the fleet. */
public record GbfsVehicleTypes(@JsonProperty("vehicle_types") List<VehicleTypeEntry> vehicleTypes) {

  /**
   * One kind of vehicle.
   *
   * @param maxRangeMeters how far it goes on a full battery; required by GBFS for every motorized
   *     vehicle
   */
  public record VehicleTypeEntry(
      @JsonProperty("vehicle_type_id") String vehicleTypeId,
      @JsonProperty("form_factor") String formFactor,
      @JsonProperty("propulsion_type") String propulsionType,
      @JsonProperty("max_range_meters") int maxRangeMeters,
      List<LocalizedString> name) {}
}
