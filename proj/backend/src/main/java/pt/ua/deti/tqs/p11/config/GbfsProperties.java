package pt.ua.deti.tqs.p11.config;

import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The facts the public GBFS feed (T9) publishes about the system and the domain does not hold
 * (app.gbfs.*). Fictional values only.
 *
 * @param timezone where the system is located; application.properties sets it to app.passes.zone,
 *     so the service has one local zone
 * @param openingHours when vehicles can be rented, in OSM opening_hours format: nothing in the
 *     rules of use limits the hours, so 24/7
 */
@ConfigurationProperties("app.gbfs")
public record GbfsProperties(
    @DefaultValue("ria-ride") String systemId,
    @DefaultValue("Ria Ride") String name,
    @DefaultValue("opendata@example.com") String feedContactEmail,
    @DefaultValue("Europe/Lisbon") ZoneId timezone,
    @DefaultValue("24/7") String openingHours) {}
