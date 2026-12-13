package pt.ua.deti.tqs.p11.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The demo personas at work (KAN-2351), read from app.demo.activity.*: who they are (the accounts
 * deploy/seed-demo-users.sh creates) and how long their work takes. Turned on with
 * app.demo.activity.enabled, only in the deployed environments; how often each one acts is in
 * {@link pt.ua.deti.tqs.p11.adapter.in.scheduling.DemoActivityJob}.
 */
@ConfigurationProperties("app.demo.activity")
public record DemoActivityProperties(
    @DefaultValue("ines.duarte@demo.example") String technicianEmail,
    @DefaultValue("martha.keller@demo.example") String touristEmail,
    @DefaultValue("PT10M") Duration shortestRepair,
    @DefaultValue("PT40M") Duration longestRepair,
    @DefaultValue("PT5M") Duration shortestRide,
    @DefaultValue("PT20M") Duration longestRide,
    @DefaultValue("PT15M") Duration rideInterval,
    @DefaultValue("2351") long seed) {}
