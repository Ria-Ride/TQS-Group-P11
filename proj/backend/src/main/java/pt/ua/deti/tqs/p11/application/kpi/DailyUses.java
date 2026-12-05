package pt.ua.deti.tqs.p11.application.kpi;

import java.time.LocalDate;

/** US15: how many uses started on one UTC day. */
public record DailyUses(LocalDate day, int uses) {}
