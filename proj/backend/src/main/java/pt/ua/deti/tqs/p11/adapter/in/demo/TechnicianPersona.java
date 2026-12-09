package pt.ua.deti.tqs.p11.adapter.in.demo;

import java.time.Clock;
import java.time.Duration;
import java.util.random.RandomGenerator;
import pt.ua.deti.tqs.p11.application.maintenance.TechnicianTicketsUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;

/** Not implemented yet (red step of KAN-2351). */
public class TechnicianPersona {

  public TechnicianPersona(
      TechnicianTicketsUseCase tickets,
      UserRepository users,
      EmailAddress me,
      Clock clock,
      RandomGenerator random,
      Duration shortestRepair,
      Duration longestRepair) {
    // Not implemented yet.
  }

  public int work() {
    return 0;
  }
}
