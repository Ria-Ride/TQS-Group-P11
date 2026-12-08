package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import java.time.ZoneId;
import java.util.Objects;

/**
 * The facts about the system the feed publishes and the domain does not hold (app.gbfs.*).
 *
 * @param timezone where the system is located: the same zone as the rest of the service
 * @param openingHours when vehicles can be rented, in OSM opening_hours format (for example 24/7)
 */
public record GbfsSystem(
    String systemId, String name, String feedContactEmail, ZoneId timezone, String openingHours) {

  public GbfsSystem {
    Objects.requireNonNull(systemId, "systemId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(feedContactEmail, "feedContactEmail");
    Objects.requireNonNull(timezone, "timezone");
    Objects.requireNonNull(openingHours, "openingHours");
  }
}
