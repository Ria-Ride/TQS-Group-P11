package pt.ua.deti.tqs.p11.e2e.accessibility;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Which routes of the web UI each kind of visitor can open, for the accessibility checks (T8).
 * Taken from the menu of the home page, which links each role to its pages, and from the role
 * checks of the pages. {@link UiRoutesTest} keeps it in step with App.tsx.
 */
public final class UiRoutes {

  /** A kind of visitor: not logged in, or logged in with one of the roles. */
  public enum Persona {
    ANONYMOUS,
    TOURIST,
    OPERATOR,
    /** An operator with fieldTechnician set (BR20): the operator pages plus their own tickets. */
    TECHNICIAN,
    CLIENT_MANAGER,
    ADMIN
  }

  private static final String HOME = "/";
  private static final String SEARCH = "/vehicles/search";
  private static final List<String> OPERATOR_PAGES =
      List.of("/operator/dashboard", "/operator/fleet", "/operator/tickets");
  private static final List<String> CLIENT_PAGES = List.of("/client", "/client/kpis");

  private static final Map<Persona, List<String>> ROUTES = new EnumMap<>(Persona.class);

  static {
    ROUTES.put(Persona.ANONYMOUS, List.of("/login", "/register"));
    ROUTES.put(Persona.TOURIST, List.of(HOME, SEARCH, "/passes/buy", "/bookings"));
    ROUTES.put(Persona.OPERATOR, join(List.of(HOME, SEARCH), OPERATOR_PAGES));
    ROUTES.put(
        Persona.TECHNICIAN,
        join(List.of(HOME, SEARCH), OPERATOR_PAGES, List.of("/technician/tickets")));
    ROUTES.put(Persona.CLIENT_MANAGER, join(List.of(HOME, SEARCH), CLIENT_PAGES));
    ROUTES.put(
        Persona.ADMIN,
        join(List.of(HOME, SEARCH), OPERATOR_PAGES, CLIENT_PAGES, List.of("/admin/users")));
  }

  private UiRoutes() {}

  /** The routes the persona can open, in the order they are checked. */
  public static List<String> of(Persona persona) {
    return ROUTES.get(persona);
  }

  /** Every route checked for at least one persona. */
  public static Set<String> all() {
    Set<String> all = new TreeSet<>();
    ROUTES.values().forEach(all::addAll);
    return all;
  }

  @SafeVarargs
  private static List<String> join(List<String>... parts) {
    return Stream.of(parts).flatMap(List::stream).toList();
  }
}
