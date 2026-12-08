package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Data of station_information.json: the hubs, as stations that change rarely. */
public record GbfsStationInformation(List<Station> stations) {

  /** One hub. */
  public record Station(
      @JsonProperty("station_id") String stationId,
      List<LocalizedString> name,
      double lat,
      double lon,
      int capacity,
      @JsonProperty("is_virtual_station") boolean virtualStation) {}
}
