package pt.ua.deti.tqs.p11.adapter.in.web.kpi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import pt.ua.deti.tqs.p11.application.kpi.BusinessKpis;
import pt.ua.deti.tqs.p11.application.kpi.DailyUses;
import pt.ua.deti.tqs.p11.application.kpi.HubKpis;
import pt.ua.deti.tqs.p11.domain.kpi.AvailabilityTally;

/**
 * The business KPIs of a period (US15). Percentages have one decimal; null means no data (no
 * counted time, no ticket closed). Days are UTC days.
 */
record BusinessKpiResponse(
    LocalDate from,
    LocalDate to,
    BigDecimal availabilityTarget,
    Rates fleet,
    List<HubRow> hubs,
    List<DayRow> usesPerDay,
    BigDecimal averageTimeToRepairHours) {

  record Rates(BigDecimal availability, BigDecimal utilization) {

    static Rates of(AvailabilityTally tally) {
      return new Rates(
          tally.availabilityPercent().orElse(null), tally.utilizationPercent().orElse(null));
    }
  }

  record HubRow(
      UUID hubId,
      String code,
      String name,
      BigDecimal availability,
      BigDecimal utilization,
      boolean belowSla) {

    static HubRow from(HubKpis kpis) {
      Rates rates = Rates.of(kpis.tally());
      return new HubRow(
          kpis.hub().id(),
          kpis.hub().code().value(),
          kpis.hub().name(),
          rates.availability(),
          rates.utilization(),
          kpis.belowSla());
    }
  }

  record DayRow(LocalDate day, int uses) {

    static DayRow from(DailyUses uses) {
      return new DayRow(uses.day(), uses.uses());
    }
  }

  static BusinessKpiResponse from(BusinessKpis kpis) {
    return new BusinessKpiResponse(
        kpis.from(),
        kpis.to(),
        kpis.serviceLevel().availabilityTarget(),
        Rates.of(kpis.fleet()),
        kpis.hubs().stream().map(HubRow::from).toList(),
        kpis.usesPerDay().stream().map(DayRow::from).toList(),
        kpis.averageTimeToRepair().map(BusinessKpiResponse::hours).orElse(null));
  }

  private static BigDecimal hours(Duration time) {
    return BigDecimal.valueOf(time.toSeconds())
        .divide(BigDecimal.valueOf(Duration.ofHours(1).toSeconds()), 1, RoundingMode.HALF_UP);
  }
}
