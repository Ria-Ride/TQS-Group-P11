package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Data of system_information.json: who runs the system, where and when. */
public record GbfsSystemInformation(
    @JsonProperty("system_id") String systemId,
    List<String> languages,
    List<LocalizedString> name,
    @JsonProperty("opening_hours") String openingHours,
    @JsonProperty("feed_contact_email") String feedContactEmail,
    String timezone) {}
