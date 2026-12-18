import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getProfile } from "../api/auth";
import { listVehicleTypes, loadDashboard, type DashboardBooking } from "../api/bookings";
import {
  getFleetOverview,
  listHubs,
  searchHubVehicles,
  type FleetOverview,
  type Hub,
} from "../api/fleet";
import { getBusinessKpis } from "../api/kpis";
import { listMyTickets, listOpenTickets, type Ticket } from "../api/maintenance";
import { listPasses, listPassTypes, type Pass, type PassType } from "../api/passes";
import { saveSession } from "../auth/session";
import { renderApp } from "../test/renderApp";

vi.mock("../api/auth");
vi.mock("../api/bookings");
vi.mock("../api/fleet");
vi.mock("../api/kpis");
vi.mock("../api/maintenance");
vi.mock("../api/passes");

const HOUR = 3_600_000;

function inHours(hours: number): string {
  return new Date(Date.now() + hours * HOUR).toISOString();
}

function logInAs(role: string, fieldTechnician = false) {
  saveSession({ userId: "user-1", accessToken: "token-1" });
  vi.mocked(getProfile).mockResolvedValue({
    id: "user-1",
    name: "Ana Sousa",
    email: "ana.sousa@example.com",
    role,
    fieldTechnician,
  });
}

const HUBS: Hub[] = [
  {
    id: "id-hub-01",
    code: "hub-01",
    name: "Canal Central",
    latitude: 40.6405,
    longitude: -8.6538,
    capacity: 20,
    vehiclesHeld: 3,
    vehiclesAvailable: 2,
  },
  {
    id: "id-hub-02",
    code: "hub-02",
    name: "Universidade",
    latitude: 40.6304,
    longitude: -8.6577,
    capacity: 20,
    vehiclesHeld: 1,
    vehiclesAvailable: 1,
  },
];

const RIDE: DashboardBooking = {
  id: "booking-1",
  state: "ACTIVE",
  vehicle: { id: "vehicle-1", code: "bike-0001", type: "E_BIKE" },
  startHub: { id: "id-hub-01", code: "hub-01", name: "Canal Central" },
  endHub: null,
  plannedStart: inHours(-1),
  plannedEnd: inHours(1),
  startWindowEndsAt: null,
  startedAt: inHours(-1),
  endedAt: null,
  elapsedSeconds: 3600,
  lateMinutes: null,
  overtimeCharge: null,
  cancelReason: null,
  deposit: { status: "HELD", amount: "20.00", captured: "0.00", released: "0.00" },
  total: "0.00",
  currency: "EUR",
};

function pass(id: string, from: number, to: number): Pass {
  return {
    id,
    passTypeId: "type-1",
    passTypeCode: id,
    price: "10.00",
    currency: "EUR",
    validFrom: inHours(from),
    validTo: inHours(to),
  };
}

function ticket(id: string, overrides: Partial<Ticket> = {}): Ticket {
  return {
    id,
    vehicleId: "vehicle-1",
    faultCode: "FLAT_TIRE",
    description: null,
    state: "OPEN",
    openedAt: inHours(-1),
    slaDeadline: inHours(5),
    openedBy: null,
    technicianId: null,
    automatic: true,
    closedAt: null,
    workDone: null,
    timeToRepairMinutes: null,
    breached: false,
    ...overrides,
  };
}

function valueOf(term: string) {
  return screen.getByText(term).nextElementSibling;
}

describe("home page of a tourist", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    logInAs("END_USER");
    vi.mocked(listHubs).mockResolvedValue(HUBS);
    vi.mocked(searchHubVehicles).mockResolvedValue([]);
    vi.mocked(listPasses).mockResolvedValue([]);
    vi.mocked(listPassTypes).mockResolvedValue([
      { id: "type-1", name: "Multi-day pass" } as PassType,
    ]);
    vi.mocked(listVehicleTypes).mockResolvedValue([]);
    vi.mocked(loadDashboard).mockResolvedValue({
      ongoing: [],
      past: { items: [], page: 0, size: 10, totalItems: 0, totalPages: 0 },
    });
  });

  it("shows the ride in progress and leads to it", async () => {
    vi.mocked(loadDashboard).mockResolvedValue({
      ongoing: [RIDE],
      past: { items: [], page: 0, size: 10, totalItems: 0, totalPages: 0 },
    });
    renderApp("/");

    const now = await screen.findByRole("region", { name: "Now" });
    expect(within(now).getByRole("link", { name: "bike-0001 · E-bike" })).toHaveAttribute(
      "href",
      "/bookings",
    );
    expect(within(now).getByText("In progress")).toBeInTheDocument();
  });

  it("shows the pass that is valid now, not an expired or a later one", async () => {
    vi.mocked(listPasses).mockResolvedValue([
      { ...pass("PAST", -48, -24), passTypeId: "type-old" },
      pass("MULTI_DAY", -1, 71),
      { ...pass("NEXT", 80, 100), passTypeId: "type-next" },
    ]);
    renderApp("/");

    const region = await screen.findByRole("region", { name: "Your pass" });
    await within(region).findByText("Multi-day pass");
    expect(region).not.toHaveTextContent("PAST");
    expect(region).not.toHaveTextContent("NEXT");
  });

  it("has no ride and no pass section without them", async () => {
    renderApp("/");

    await screen.findByRole("region", { name: "Hubs" });
    expect(screen.queryByRole("region", { name: "Now" })).not.toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "Your pass" })).not.toBeInTheDocument();
  });

  it.each([
    ["link", "Universidade"],
    ["button", "Universidade, 1 vehicle available"],
  ])("opens the search at the hub chosen by its %s", async (role, name) => {
    renderApp("/");

    await userEvent.setup().click(await screen.findByRole(role, { name }));

    expect(await screen.findByRole("heading", { name: "Find a vehicle" })).toBeInTheDocument();
    expect(await screen.findByLabelText("Hub")).toHaveValue("id-hub-02");
  });

  it("counts at each hub only the vehicles a tourist can book (KAN-2400)", async () => {
    const laguna: Hub = {
      ...HUBS[1],
      id: "id-hub-03",
      code: "hub-03",
      name: "Hotel Laguna",
      vehiclesHeld: 4,
      vehiclesAvailable: 0,
    };
    vi.mocked(listHubs).mockResolvedValue([HUBS[0], laguna]);
    renderApp("/");

    const hubs = within(await screen.findByRole("region", { name: "Hubs" }));

    expect(hubs.getByRole("link", { name: "Canal Central" }).parentElement).toHaveTextContent(
      "Canal Central2 vehicles available",
    );
    expect(hubs.getByRole("link", { name: "Hotel Laguna" }).parentElement).toHaveTextContent(
      "Hotel LagunaNo vehicle available",
    );
    const mark = hubs.getByRole("button", { name: "Hotel Laguna, 0 vehicles available" });
    expect(mark).toHaveTextContent(/0$/);
  });

  it("still offers every task when the live data cannot be loaded", async () => {
    vi.mocked(listHubs).mockRejectedValue(new Error("offline"));
    vi.mocked(listPasses).mockRejectedValue(new Error("offline"));
    vi.mocked(loadDashboard).mockRejectedValue(new Error("offline"));
    renderApp("/");

    expect(await screen.findByRole("link", { name: "My rides" })).toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "Hubs" })).not.toBeInTheDocument();
  });
});

describe("home page of the staff", () => {
  const FLEET: FleetOverview = {
    vehiclesByState: {
      DEACTIVATED: 1,
      AVAILABLE: 4,
      RESERVED: 0,
      IN_USE: 2,
      MAINTENANCE: 3,
      IN_TRANSIT: 0,
      RETIRED: 7,
    },
    hubs: [true, false, true].map((nearlyEmpty, index) => ({
      id: `id-${index}`,
      code: `hub-0${index}`,
      name: `Hub ${index}`,
      capacity: 10,
      vehiclesHeld: 3,
      vehiclesByState: {},
      nearlyEmpty,
      full: false,
    })),
  };

  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(getFleetOverview).mockResolvedValue(FLEET);
    vi.mocked(listOpenTickets).mockResolvedValue([
      ticket("t-1", { breached: true }),
      ticket("t-2"),
      ticket("t-3"),
    ]);
    vi.mocked(listMyTickets).mockResolvedValue([]);
    vi.mocked(getBusinessKpis).mockResolvedValue({
      from: "2026-12-01",
      to: "2026-12-07",
      availabilityTarget: 80,
      fleet: { availability: 91.5, utilization: 12 },
      hubs: [],
      usesPerDay: [
        { day: "2026-12-06", uses: 4 },
        { day: "2026-12-07", uses: 5 },
      ],
      averageTimeToRepairHours: null,
    });
  });

  it("shows an operator the fleet, without the retired vehicles, and the tickets", async () => {
    logInAs("OPERATOR");
    renderApp("/");

    await screen.findByText("Vehicles available");
    expect(valueOf("Vehicles available")).toHaveTextContent("4 / 10");
    expect(valueOf("Nearly empty hubs")).toHaveTextContent("2");
    expect(valueOf("Open tickets")).toHaveTextContent("3");
    expect(valueOf("Late tickets")).toHaveTextContent("1");
    expect(getBusinessKpis).not.toHaveBeenCalled();
    expect(listMyTickets).not.toHaveBeenCalled();
  });

  it("shows a client manager the KPIs of the last 7 days", async () => {
    logInAs("CLIENT_MANAGER");
    renderApp("/");

    await screen.findByText("Availability, last 7 days");
    expect(valueOf("Availability, last 7 days")).toHaveTextContent("91.5 %");
    expect(valueOf("Rides, last 7 days")).toHaveTextContent("9");
    expect(getFleetOverview).not.toHaveBeenCalled();
  });

  it("shows a field technician how many tickets they have", async () => {
    logInAs("OPERATOR", true);
    vi.mocked(listMyTickets).mockResolvedValue([
      {
        ...ticket("t-1"),
        vehicleCode: "bike-0001",
        hubCode: null,
        hubName: null,
        latitude: null,
        longitude: null,
      },
    ]);
    renderApp("/");

    expect((await screen.findByText("Assigned to you")).nextElementSibling).toHaveTextContent("1");
  });
});
