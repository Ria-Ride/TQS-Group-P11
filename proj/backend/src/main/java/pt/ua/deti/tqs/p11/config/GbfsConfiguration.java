package pt.ua.deti.tqs.p11.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pt.ua.deti.tqs.p11.adapter.in.web.gbfs.GbfsFeedMapper;
import pt.ua.deti.tqs.p11.adapter.in.web.gbfs.GbfsSystem;
import pt.ua.deti.tqs.p11.application.fleet.HubAvailabilityUseCase;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleSearchUseCase;

/** Wires the public GBFS feed (T9): an inbound adapter over Fleet, as in the architecture. */
@Configuration
@EnableConfigurationProperties(GbfsProperties.class)
class GbfsConfiguration {

  /** Counts from the US02 search, so the feed and the app agree on what can be booked. */
  @Bean
  HubAvailabilityUseCase hubAvailabilityUseCase(HubRepository hubs, VehicleSearchUseCase search) {
    return new HubAvailabilityUseCase(hubs, search);
  }

  @Bean
  GbfsFeedMapper gbfsFeedMapper(GbfsProperties properties) {
    return new GbfsFeedMapper(
        new GbfsSystem(
            properties.systemId(),
            properties.name(),
            properties.feedContactEmail(),
            properties.timezone(),
            properties.openingHours()));
  }
}
