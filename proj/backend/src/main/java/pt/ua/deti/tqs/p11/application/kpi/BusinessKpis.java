package pt.ua.deti.tqs.p11.application.kpi;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import pt.ua.deti.tqs.p11.domain.kpi.AvailabilityTally;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/**
 * US15: the business KPIs of a period of UTC days, both ends included.
 *
 * @param fleet availability and utilization of the whole fleet (BR22), whatever hub was asked
 * @param hubs every hub, or only the one asked for, in code order
 * @param usesPerDay one entry per day of the period, days with no use included
 * @param averageTimeToRepair of the tickets closed in the period; empty if none was
 */
public record BusinessKpis(
    LocalDate from,
    LocalDate to,
    ServiceLevel serviceLevel,
    AvailabilityTally fleet,
    List<HubKpis> hubs,
    List<DailyUses> usesPerDay,
    Optional<Duration> averageTimeToRepair) {

  public BusinessKpis {
    hubs = List.copyOf(hubs);
    usesPerDay = List.copyOf(usesPerDay);
  }
}
