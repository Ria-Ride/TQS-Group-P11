package pt.ua.deti.tqs.p11.application.kpi;

import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.kpi.AvailabilityTally;

/**
 * BR22: availability and utilization of one hub over the period, and whether it is below the SLA.
 */
public record HubKpis(Hub hub, AvailabilityTally tally, boolean belowSla) {}
