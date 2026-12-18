package pt.ua.deti.tqs.p11.application.user;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import pt.ua.deti.tqs.p11.application.auth.EmailAlreadyInUseException;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.ProtectedAccountException;
import pt.ua.deti.tqs.p11.domain.user.Role;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * What a platform admin can do with accounts (US13): create, list, change role, (de)activate. One
 * class for the four, as they share the actor and the dependencies. The rules on admin accounts and
 * on the technician flag (BR20) live in User; this class loads, applies and saves. It also refuses
 * a change that would leave tickets in progress with nobody to close them (KAN-2396), or a ride in
 * progress with nobody to end it (KAN-2397).
 */
public class AccountAdministrationUseCase {

  private final UserRepository users;
  private final PasswordHasher passwordHasher;
  private final TicketsInProgress ticketsInProgress;
  private final ActiveRides activeRides;
  private final Supplier<UUID> idGenerator;

  public AccountAdministrationUseCase(
      UserRepository users,
      PasswordHasher passwordHasher,
      TicketsInProgress ticketsInProgress,
      ActiveRides activeRides,
      Supplier<UUID> idGenerator) {
    this.users = Objects.requireNonNull(users, "users");
    this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher");
    this.ticketsInProgress = Objects.requireNonNull(ticketsInProgress, "ticketsInProgress");
    this.activeRides = Objects.requireNonNull(activeRides, "activeRides");
    this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
  }

  /** Creates an active account with any role but ADMIN (admins are made only in the database). */
  public User create(CreateAccountCommand command) {
    if (command.role() == Role.ADMIN) {
      throw new ProtectedAccountException("Admin accounts are created directly in the database");
    }
    EmailAddress email = new EmailAddress(command.email());
    if (users.existsByEmail(email)) {
      throw new EmailAlreadyInUseException();
    }
    return users.save(
        User.account(
            idGenerator.get(),
            command.name(),
            email,
            passwordHasher.hash(command.password()),
            command.role(),
            command.fieldTechnician()));
  }

  public List<User> list() {
    return users.findAll();
  }

  /**
   * @throws TechnicianHasTicketsInProgressException if the account would stop being a field
   *     technician with tickets in progress
   * @throws TouristHasRideInProgressException if the account would stop being a tourist (END_USER)
   *     with a ride in progress
   */
  public User changeRole(UUID id, Role role, boolean fieldTechnician) {
    User changed = find(id).changeRole(role, fieldTechnician);
    if (!fieldTechnician) {
      requireNoTicketsInProgress(id);
    }
    if (role != Role.END_USER) {
      requireNoRideInProgress(id);
    }
    return users.save(changed);
  }

  /**
   * @throws TechnicianHasTicketsInProgressException if the account would be deactivated with
   *     tickets in progress
   * @throws TouristHasRideInProgressException if the account would be deactivated with a ride in
   *     progress
   */
  public User setActive(UUID id, boolean active) {
    User user = find(id);
    if (active) {
      return users.save(user.activate());
    }
    User deactivated = user.deactivate();
    requireNoTicketsInProgress(id);
    requireNoRideInProgress(id);
    return users.save(deactivated);
  }

  private void requireNoTicketsInProgress(UUID id) {
    if (ticketsInProgress.existFor(id)) {
      throw new TechnicianHasTicketsInProgressException();
    }
  }

  private void requireNoRideInProgress(UUID id) {
    if (activeRides.existFor(id)) {
      throw new TouristHasRideInProgressException();
    }
  }

  private User find(UUID id) {
    return users.findById(id).orElseThrow(UserNotFoundException::new);
  }
}
