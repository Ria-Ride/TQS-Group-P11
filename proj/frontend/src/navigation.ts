import type { UserProfile } from "./api/auth";
import type { IconName } from "./components/Icon";

interface Destination {
  path: string;
  icon: IconName;
  /** The key of its short name in the menu (nav.*). */
  id:
    | "dashboard"
    | "fleet"
    | "tickets"
    | "assigned"
    | "service"
    | "kpis"
    | "accounts"
    | "search"
    | "passes"
    | "rides";
  /** The key of its full name, the link on the home page. */
  title:
    | "home.operatorDashboard"
    | "home.manageFleet"
    | "home.maintenanceTickets"
    | "home.myTickets"
    | "home.manageService"
    | "home.serviceKpis"
    | "home.manageAccounts"
    | "common.findVehicle"
    | "common.buyPass"
    | "common.myRides";
  isFor: (profile: UserProfile) => boolean;
}

const hasRole =
  (...roles: string[]) =>
  (profile: UserProfile) =>
    roles.includes(profile.role);

const DESTINATIONS: Destination[] = [
  {
    path: "/operator/dashboard",
    icon: "dashboard",
    id: "dashboard",
    title: "home.operatorDashboard",
    isFor: hasRole("OPERATOR", "ADMIN"),
  },
  {
    path: "/operator/fleet",
    icon: "bike",
    id: "fleet",
    title: "home.manageFleet",
    isFor: hasRole("OPERATOR", "ADMIN"),
  },
  {
    path: "/operator/tickets",
    icon: "wrench",
    id: "tickets",
    title: "home.maintenanceTickets",
    isFor: hasRole("OPERATOR", "ADMIN"),
  },
  {
    path: "/technician/tickets",
    icon: "clipboard",
    id: "assigned",
    title: "home.myTickets",
    isFor: (profile) => profile.role === "OPERATOR" && profile.fieldTechnician === true,
  },
  {
    path: "/client",
    icon: "sliders",
    id: "service",
    title: "home.manageService",
    isFor: hasRole("CLIENT_MANAGER", "ADMIN"),
  },
  {
    path: "/client/kpis",
    icon: "chart",
    id: "kpis",
    title: "home.serviceKpis",
    isFor: hasRole("CLIENT_MANAGER", "ADMIN"),
  },
  {
    path: "/admin/users",
    icon: "people",
    id: "accounts",
    title: "home.manageAccounts",
    isFor: hasRole("ADMIN"),
  },
  {
    path: "/vehicles/search",
    icon: "search",
    id: "search",
    title: "common.findVehicle",
    isFor: () => true,
  },
  {
    path: "/passes/buy",
    icon: "pass",
    id: "passes",
    title: "common.buyPass",
    isFor: hasRole("END_USER"),
  },
  {
    path: "/bookings",
    icon: "route",
    id: "rides",
    title: "common.myRides",
    isFor: hasRole("END_USER"),
  },
];

/**
 * The pages a user is offered, in the menu and on the home page alike. Leaving out the others is
 * only for the user: every page checks the role again, and the API refuses the rest (BR23).
 */
export function destinationsOf(profile: UserProfile | null): Destination[] {
  return profile === null ? [] : DESTINATIONS.filter((destination) => destination.isFor(profile));
}

/** The pages of the staff, whose look differs from the tourist pages. */
export function isStaffPath(path: string): boolean {
  return /^\/(operator|technician|client|admin)(\/|$)/.test(path);
}

/**
 * The client manager's and admin's pages are still in English only, so they offer no language
 * choice. The operator and field technician pages are translated (KAN-2432).
 */
export function isEnglishOnlyPath(path: string): boolean {
  return /^\/(client|admin)(\/|$)/.test(path);
}
