import { screen, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import {
  getFleetOverview,
  listVehicles,
  type FleetOverview,
  type HubStatus,
  type Vehicle,
} from "../api/fleet";
import {
  listOpenTickets,
  listTechnicians,
  type Technician,
  type Ticket,
} from "../api/maintenance";
import { loadSession, saveSession } from "../auth/session";
import i18n from "../i18n";
import { formatWhen } from "../i18n/format";
import { renderApp } from "../test/renderApp";

vi.mock("../api/auth");
vi.mock("../api/fleet");
vi.mock("../api/maintenance");

const TOKEN = "token-for-rui";
const USER_ID = "4b1d6f2e-8a3c-4e5b-9d7f-1a2b3c4d5e6f";
const PATH = "/operator/dashboard";

function hub(
  code: string,
  name: string,
  capacity: number,
  counts: { deactivated: number; available: number; reserved: number; maintenance: number },
  flags: { nearlyEmpty: boolean; full: boolean },
): HubStatus {
  return {
    id: `id-${code}`,
    code,
    name,
    capacity,
    vehiclesHeld: counts.deactivated + counts.available + counts.reserved + counts.maintenance,
    vehiclesByState: {
      DEACTIVATED: counts.deactivated,
      AVAILABLE: counts.available,
      RESERVED: counts.reserved,
      MAINTENANCE: counts.maintenance,
    },
    ...flags,
  };
}

/** BR24: 2 Available of 10 is nearly empty. */
const canal = hub(
  "hub-01",
  "Canal Central",
  10,
  { deactivated: 0, available: 2, reserved: 1, maintenance: 1 },
  { nearlyEmpty: true, full: false },
);
/** BR14: 2 held of 2 is full. */
const cais = hub(
  "hub-02",
  "Cais Norte",
  2,
  { deactivated: 1, available: 1, reserved: 0, maintenance: 0 },
  { nearlyEmpty: false, full: true },
);
/** Full of vehicles nobody can rent: both flags. */
const largo = hub(
  "hub-03",
  "Largo Sul",
  5,
  { deactivated: 0, available: 1, reserved: 0, maintenance: 4 },
  { nearlyEmpty: true, full: true },
);
const ria = hub(
  "hub-04",
  "Hotel Ria Azul",
  10,
  { deactivated: 0, available: 3, reserved: 0, maintenance: 0 },
  { nearlyEmpty: false, full: false },
);

const overview: FleetOverview = {
  vehiclesByState: {
    DEACTIVATED: 1,
    AVAILABLE: 7,
    RESERVED: 1,
    IN_USE: 2,
    MAINTENANCE: 5,
    IN_TRANSIT: 0,
    RETIRED: 1,
  },
  hubs: [canal, cais, largo, ria],
};

const bike: Vehicle = {
  id: "id-bike-0009",
  code: "bike-0009",
  type: "E_BIKE",
  state: "MAINTENANCE",
  hubId: canal.id,
};
const scooter: Vehicle = {
  id: "id-scooter-0007",
  code: "scooter-0007",
  type: "E_SCOOTER",
  state: "AVAILABLE",
  hubId: cais.id,
};

const tiago: Technician = { id: "tech-tiago", name: "Tiago Lopes" };

/** Assigned and past its deadline (BR19); the server lists it first. */
const basket: Ticket = {
  id: "ticket-basket",
  vehicleId: scooter.id,
  faultCode: "BROKEN_BASKET",
  description: "Front basket cracked",
  state: "ASSIGNED",
  openedAt: "2026-11-09T08:00:00Z",
  slaDeadline: "2026-11-10T08:00:00Z",
  openedBy: USER_ID,
  technicianId: tiago.id,
  automatic: false,
  closedAt: null,
  workDone: null,
  timeToRepairMinutes: null,
  breached: true,
};

/** From a fault reading, not assigned yet, on time. */
const brakes: Ticket = {
  id: "ticket-brakes",
  vehicleId: bike.id,
  faultCode: "BRAKE_WEAR",
  description: null,
  state: "OPEN",
  openedAt: "2026-11-10T10:00:00Z",
  slaDeadline: "2026-11-11T10:00:00Z",
  openedBy: null,
  technicianId: null,
  automatic: true,
  closedAt: null,
  workDone: null,
  timeToRepairMinutes: null,
  breached: false,
};

function openAs(
  role: string,
  fleet: FleetOverview = overview,
  tickets: Ticket[] = [basket, brakes],
) {
  saveSession({ userId: USER_ID, accessToken: TOKEN });
  vi.mocked(getProfile).mockResolvedValue({
    id: USER_ID,
    name: "Rui Costa",
    email: "rui.costa@example.com",
    role,
  });
  vi.mocked(getFleetOverview).mockResolvedValue(fleet);
  vi.mocked(listOpenTickets).mockResolvedValue(tickets);
  vi.mocked(listVehicles).mockResolvedValue([bike, scooter]);
  vi.mocked(listTechnicians).mockResolvedValue([tiago]);
  renderApp(PATH);
}

async function table(name: string) {
  return within(await screen.findByRole("table", { name }));
}

/** The text of each cell of each body row (the first row is the header). */
async function bodyRows(name: string) {
  const rows = (await table(name)).getAllByRole("row").slice(1);
  return rows.map((row) =>
    within(row)
      .getAllByRole("cell")
      .map((cell) => cell.textContent),
  );
}

async function row(tableName: string, text: string) {
  return within(await (await table(tableName)).findByRole("row", { name: new RegExp(text) }));
}

describe("operator dashboard", () => {
  // ------------------------------------------------------------- access (BR23)

  it("sends a visitor without a session to the login", () => {
    renderApp(PATH);

    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
  });

  it.each(["END_USER", "CLIENT_MANAGER"])(
    "tells a %s they have no access and loads nothing",
    async (role) => {
      openAs(role);

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "You do not have access to this page.",
      );
      expect(getFleetOverview).not.toHaveBeenCalled();
      expect(listOpenTickets).not.toHaveBeenCalled();
    },
  );

  it("forgets an expired session and asks to log in again", async () => {
    openAs("OPERATOR");
    vi.mocked(getProfile).mockRejectedValue(new ApiError(401, {}));
    renderApp(PATH);

    expect(await screen.findByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(loadSession()).toBeNull();
  });

  it("tells the user they have no access when the API refuses", async () => {
    openAs("OPERATOR");
    vi.mocked(getFleetOverview).mockRejectedValue(new ApiError(403, {}));
    renderApp(PATH);

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "You do not have access to this page.",
    );
  });

  it("opens for an admin too", async () => {
    openAs("ADMIN");

    expect(await screen.findByRole("table", { name: "Vehicles per state" })).toBeInTheDocument();
  });

  // ------------------------------------------------------------- fleet status

  it("shows how many vehicles are in each state, in lifecycle order", async () => {
    openAs("OPERATOR");

    expect(await bodyRows("Vehicles per state")).toEqual([
      ["Deactivated", "1"],
      ["Available", "7"],
      ["Reserved", "1"],
      ["In use", "2"],
      ["Maintenance", "5"],
      ["In transit", "0"],
      ["Retired", "1"],
    ]);
  });

  it("shows each hub in the order of the server with its vehicles per state", async () => {
    openAs("OPERATOR");

    // Code, name, held of capacity, then Available, Reserved, Maintenance, Deactivated.
    const rows = await bodyRows("Hubs");
    expect(rows.map((cells) => cells.slice(0, 7))).toEqual([
      ["hub-01", "Canal Central", "4 / 10", "2", "1", "1", "0"],
      ["hub-02", "Cais Norte", "2 / 2", "1", "0", "0", "1"],
      ["hub-03", "Largo Sul", "5 / 5", "1", "0", "4", "0"],
      ["hub-04", "Hotel Ria Azul", "3 / 10", "3", "0", "0", "0"],
    ]);
  });

  it("marks nearly empty and full hubs in words, and only those", async () => {
    openAs("OPERATOR");

    const nearlyEmpty = await row("Hubs", "hub-01");
    expect(nearlyEmpty.getByText("Nearly empty")).toBeInTheDocument();
    expect(nearlyEmpty.queryByText("Full")).not.toBeInTheDocument();

    const full = await row("Hubs", "hub-02");
    expect(full.getByText("Full")).toBeInTheDocument();
    expect(full.queryByText("Nearly empty")).not.toBeInTheDocument();

    const both = await row("Hubs", "hub-03");
    expect(both.getByText("Nearly empty")).toBeInTheDocument();
    expect(both.getByText("Full")).toBeInTheDocument();

    const neither = await row("Hubs", "hub-04");
    expect(neither.queryByText("Nearly empty")).not.toBeInTheDocument();
    expect(neither.queryByText("Full")).not.toBeInTheDocument();
  });

  it("says when there are no hubs", async () => {
    openAs("OPERATOR", { vehiclesByState: overview.vehiclesByState, hubs: [] });

    expect(await screen.findByText("No hubs yet.")).toBeInTheDocument();
  });

  // ------------------------------------------------------------- open tickets

  it("lists the open tickets in the order of the server with deadline, state and technician", async () => {
    openAs("OPERATOR");

    // Vehicle, fault, state, deadline (a late ticket also says so), technician.
    const rows = await bodyRows("Open tickets");
    expect(rows).toHaveLength(2);
    expect(rows[0][0]).toBe("scooter-0007");
    expect(rows[0][1]).toBe("BROKEN_BASKET");
    expect(rows[0][2]).toBe("Assigned");
    expect(rows[0][3]).toContain(formatWhen(basket.slaDeadline, "en"));
    expect(rows[0][4]).toBe("Tiago Lopes");
    expect(rows[1][0]).toBe("bike-0009");
    expect(rows[1][1]).toBe("BRAKE_WEAR");
    expect(rows[1][2]).toBe("Open");
    expect(rows[1][3]).toContain(formatWhen(brakes.slaDeadline, "en"));
    expect(rows[1][4]).toBe("Not assigned");
  });

  it("marks a ticket past its deadline as late, and only that one", async () => {
    openAs("OPERATOR");

    expect((await row("Open tickets", "BROKEN_BASKET")).getByText("Late")).toBeInTheDocument();
    expect((await row("Open tickets", "BRAKE_WEAR")).queryByText("Late")).not.toBeInTheDocument();
  });

  it("says when there are no open tickets", async () => {
    openAs("OPERATOR", overview, []);

    expect(await screen.findByText("No open tickets.")).toBeInTheDocument();
  });

  it("links to the maintenance page, where tickets are assigned", async () => {
    openAs("OPERATOR");

    expect(await screen.findByRole("link", { name: "Manage tickets" })).toHaveAttribute(
      "href",
      "/operator/tickets",
    );
  });

  // ------------------------------------------------------------- language (KAN-2432)

  it("is all in the language of the user, dates included", async () => {
    await i18n.changeLanguage("pt");
    openAs("OPERATOR");

    expect(
      await screen.findByRole("heading", { level: 1, name: "Painel do operador" }),
    ).toBeInTheDocument();
    expect(await bodyRows("Veículos por estado")).toContainEqual(["Em manutenção", "5"]);
    const headline = (_: string, element: Element | null) =>
      element?.tagName === "P" && element.textContent === "7 de 16 disponíveis";
    expect(screen.getByText(headline)).toBeInTheDocument();
    const both = await row("Pontos", "hub-03");
    expect(both.getByText("Quase vazio")).toBeInTheDocument();
    expect(both.getByText("Cheio")).toBeInTheDocument();
    const late = await row("Pedidos abertos", "BROKEN_BASKET");
    expect(late.getByText("Atribuído")).toBeInTheDocument();
    expect(late.getByText("Atrasado")).toBeInTheDocument();
    expect(late.getByText(formatWhen(basket.slaDeadline, "pt"))).toBeInTheDocument();
    const open = await row("Pedidos abertos", "BRAKE_WEAR");
    expect(open.getByText("Não atribuído")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Gerir pedidos" })).toBeInTheDocument();
  });

  it("tells a tourist in their language that they have no access", async () => {
    await i18n.changeLanguage("de");
    openAs("END_USER");

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Du hast keinen Zugriff auf diese Seite.",
    );
  });
});
