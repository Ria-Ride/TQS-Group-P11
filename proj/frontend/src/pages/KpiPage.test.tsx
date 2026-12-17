import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { listHubs, type Hub } from "../api/fleet";
import {
  changeServiceLevel,
  getBusinessKpis,
  getTechnicalKpis,
  type BusinessKpis,
  type TechnicalKpis,
} from "../api/kpis";
import { saveSession } from "../auth/session";
import { renderApp } from "../test/renderApp";

vi.mock("../api/auth");
vi.mock("../api/fleet");
vi.mock("../api/kpis");

const TOKEN = "token-for-mara";
const USER_ID = "4b1d6f2e-8a3c-4e5b-9d7f-1a2b3c4d5e6f";
const PATH = "/client/kpis";

const canal: Hub = {
  id: "hub-id-01",
  code: "hub-01",
  name: "Canal Central",
  latitude: 40.64,
  longitude: -8.65,
  capacity: 10,
  vehiclesHeld: 4,
  vehiclesAvailable: 0,
};
const cais: Hub = {
  ...canal,
  id: "hub-id-02",
  code: "hub-02",
  name: "Cais Norte",
};

const business: BusinessKpis = {
  from: "2026-11-10",
  to: "2026-11-12",
  availabilityTarget: 90.0,
  fleet: { availability: 85.0, utilization: 30.0 },
  hubs: [
    {
      hubId: canal.id,
      code: "hub-01",
      name: "Canal Central",
      availability: 95.5,
      utilization: 40.0,
      belowSla: false,
    },
    {
      hubId: cais.id,
      code: "hub-02",
      name: "Cais Norte",
      availability: 89.9,
      utilization: 20.0,
      belowSla: true,
    },
  ],
  usesPerDay: [
    { day: "2026-11-10", uses: 2 },
    { day: "2026-11-11", uses: 1 },
    { day: "2026-11-12", uses: 0 },
  ],
  averageTimeToRepairHours: 6.0,
};

const technical: TechnicalKpis = {
  since: "2026-11-14T08:00:00Z",
  apiLatencyP95: { value: 120, slo: 500, unit: "ms", met: true },
  errorRate: { value: 1.5, slo: 1.0, unit: "%", met: false },
  telemetryLag: { value: null, slo: 5000, unit: "ms", met: null },
};

function openAs(role: string, kpis: BusinessKpis = business) {
  saveSession({ userId: USER_ID, accessToken: TOKEN });
  vi.mocked(getProfile).mockResolvedValue({
    id: USER_ID,
    name: "Mara Silva",
    email: "mara.silva@example.com",
    role,
  });
  vi.mocked(listHubs).mockResolvedValue([canal, cais]);
  vi.mocked(getBusinessKpis).mockResolvedValue(kpis);
  vi.mocked(getTechnicalKpis).mockResolvedValue(technical);
  renderApp(PATH);
}

async function bodyRows(name: string) {
  const table = within(await screen.findByRole("table", { name }));
  return table
    .getAllByRole("row")
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole("cell")
        .map((cell) => cell.textContent),
    );
}

describe("client manager KPIs (US15)", () => {
  // ------------------------------------------------------------- access (BR23)

  it("sends a visitor without a session to the login", () => {
    renderApp(PATH);

    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
  });

  it.each(["END_USER", "OPERATOR"])(
    "tells a %s they have no access and loads nothing",
    async (role) => {
      openAs(role);

      expect(await screen.findByRole("alert")).toHaveTextContent(
        "You do not have access to this page.",
      );
      expect(getBusinessKpis).not.toHaveBeenCalled();
    },
  );

  // ------------------------------------------------------------- BR22

  it("shows each hub's availability and utilization, hubs below the SLA marked in words", async () => {
    openAs("CLIENT_MANAGER");

    expect(await bodyRows("Hubs")).toEqual([
      ["hub-01", "Canal Central", "95.5 %", "40.0 %", "Compliant"],
      ["hub-02", "Cais Norte", "89.9 %", "20.0 %", "Below the SLA"],
    ]);
    expect(screen.getByText(/Availability target: 90.0 %/)).toBeInTheDocument();
  });

  it("shows a hub with no counted time as no data, not as 0 %", async () => {
    openAs("CLIENT_MANAGER", {
      ...business,
      hubs: [
        {
          ...business.hubs[0],
          availability: null,
          utilization: null,
          belowSla: false,
        },
      ],
    });

    expect(await bodyRows("Hubs")).toEqual([
      ["hub-01", "Canal Central", "No data", "No data", "Compliant"],
    ]);
  });

  // ------------------------------------------------------------- uses and repairs

  it("shows the uses per day and the average time to repair", async () => {
    openAs("CLIENT_MANAGER");

    expect(await bodyRows("Uses per day")).toEqual([
      ["2026-11-10", "2"],
      ["2026-11-11", "1"],
      ["2026-11-12", "0"],
    ]);
    expect(screen.getByText("Average time to repair").nextElementSibling).toHaveTextContent(
      "6.0 hours",
    );
    expect(screen.getByText("Total uses").nextElementSibling).toHaveTextContent("3");
  });

  it("asks again for the chosen period and hub", async () => {
    const user = userEvent.setup();
    openAs("CLIENT_MANAGER");
    await screen.findByRole("table", { name: "Hubs" });

    await user.type(screen.getByLabelText("From"), "2026-11-10");
    await user.type(screen.getByLabelText("To"), "2026-11-12");
    await user.selectOptions(screen.getByLabelText("Hub"), canal.id);
    await user.click(screen.getByRole("button", { name: "Show" }));

    await waitFor(() =>
      expect(getBusinessKpis).toHaveBeenLastCalledWith(
        { from: "2026-11-10", to: "2026-11-12", hubId: canal.id },
        TOKEN,
      ),
    );
  });

  it("shows the server's message when the period is refused", async () => {
    const user = userEvent.setup();
    openAs("CLIENT_MANAGER");
    await screen.findByRole("table", { name: "Hubs" });
    vi.mocked(getBusinessKpis).mockRejectedValueOnce(
      new ApiError(400, {
        period: "The first day 2026-11-12 is after the last 2026-11-10",
      }),
    );

    await user.type(screen.getByLabelText("From"), "2026-11-12");
    await user.type(screen.getByLabelText("To"), "2026-11-10");
    await user.click(screen.getByRole("button", { name: "Show" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("is after the last");
  });

  // ------------------------------------------------------------- service level

  it("changes the availability target and reloads the KPIs", async () => {
    const user = userEvent.setup();
    openAs("CLIENT_MANAGER");
    await screen.findByRole("table", { name: "Hubs" });
    vi.mocked(changeServiceLevel).mockResolvedValue({
      availabilityTarget: 95.0,
    });

    const target = screen.getByLabelText("New availability target (%)");
    await user.clear(target);
    await user.type(target, "95.0");
    await user.click(screen.getByRole("button", { name: "Save target" }));

    expect(changeServiceLevel).toHaveBeenCalledWith("95.0", TOKEN);
    await waitFor(() => expect(getBusinessKpis).toHaveBeenCalledTimes(2));
  });

  it("shows why a target is refused", async () => {
    const user = userEvent.setup();
    openAs("CLIENT_MANAGER");
    await screen.findByRole("table", { name: "Hubs" });
    vi.mocked(changeServiceLevel).mockRejectedValue(
      new ApiError(400, {
        availabilityTarget: "The availability target must be from 0.0 to 100.0: 100.1",
      }),
    );

    const target = screen.getByLabelText("New availability target (%)");
    await user.clear(target);
    await user.type(target, "100.1");
    await user.click(screen.getByRole("button", { name: "Save target" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("from 0.0 to 100.0");
  });

  // ------------------------------------------------------------- technical metrics

  it("shows each technical metric against its SLO, in words", async () => {
    openAs("CLIENT_MANAGER");

    expect(await bodyRows("Technical metrics")).toEqual([
      ["API latency (p95)", "120 ms", "500 ms", "Met"],
      ["Error rate (5xx)", "1.5 %", "1 %", "Not met"],
      ["Telemetry lag (p95)", "No data", "5000 ms", "No data"],
    ]);
  });
});
