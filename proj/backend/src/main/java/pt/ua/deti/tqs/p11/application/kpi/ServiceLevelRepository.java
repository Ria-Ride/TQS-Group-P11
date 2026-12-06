package pt.ua.deti.tqs.p11.application.kpi;

import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/** Port: the one service level of the client (US15, BR22). It always exists; it is seeded. */
public interface ServiceLevelRepository {

  ServiceLevel current();

  /** Replaces the service level. */
  ServiceLevel save(ServiceLevel serviceLevel);
}
