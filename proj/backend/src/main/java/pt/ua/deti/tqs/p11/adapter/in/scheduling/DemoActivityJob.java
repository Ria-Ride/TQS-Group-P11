package pt.ua.deti.tqs.p11.adapter.in.scheduling;

import java.util.Objects;
import org.springframework.scheduling.annotation.Scheduled;
import pt.ua.deti.tqs.p11.adapter.in.demo.ClientManagerPersona;
import pt.ua.deti.tqs.p11.adapter.in.demo.OperatorPersona;
import pt.ua.deti.tqs.p11.adapter.in.demo.TechnicianPersona;
import pt.ua.deti.tqs.p11.adapter.in.demo.TouristPersona;

/**
 * The demo personas at work (KAN-2351): each one is called on its own schedule, so the deployed
 * platform shows a living fleet. Only a trigger, like {@link ReservationExpiryJob}: what each one
 * does, and its safety against failures, is in the persona. Every interval is a property, so a test
 * can make them long enough never to fire. Off unless app.demo.activity.enabled is true.
 */
public class DemoActivityJob {

  private final OperatorPersona operator;
  private final TechnicianPersona technician;
  private final TouristPersona tourist;
  private final ClientManagerPersona clientManager;

  public DemoActivityJob(
      OperatorPersona operator,
      TechnicianPersona technician,
      TouristPersona tourist,
      ClientManagerPersona clientManager) {
    this.operator = Objects.requireNonNull(operator, "operator");
    this.technician = Objects.requireNonNull(technician, "technician");
    this.tourist = Objects.requireNonNull(tourist, "tourist");
    this.clientManager = Objects.requireNonNull(clientManager, "clientManager");
  }

  /** Rui hands the new tickets to Inês. */
  @Scheduled(
      fixedDelayString = "${app.demo.activity.operator-interval:PT5M}",
      initialDelayString = "${app.demo.activity.initial-delay:PT1M}")
  public void operator() {
    operator.assignOpenTickets();
  }

  /** Inês starts and closes her tickets; checked often, so a repair ends close to its time. */
  @Scheduled(
      fixedDelayString = "${app.demo.activity.technician-interval:PT1M}",
      initialDelayString = "${app.demo.activity.initial-delay:PT1M}")
  public void technician() {
    technician.work();
  }

  /** Martha rides; checked often, so a ride ends close to its planned end. */
  @Scheduled(
      fixedDelayString = "${app.demo.activity.tourist-interval:PT1M}",
      initialDelayString = "${app.demo.activity.initial-delay:PT1M}")
  public void tourist() {
    tourist.ride();
  }

  /** Helena looks at the KPIs. */
  @Scheduled(
      fixedDelayString = "${app.demo.activity.client-manager-interval:PT15M}",
      initialDelayString = "${app.demo.activity.initial-delay:PT1M}")
  public void clientManager() {
    clientManager.review();
  }
}
