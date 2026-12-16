import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "../api/client";
import {
  cancelBooking,
  endRide,
  loadDashboard,
  startBooking,
  type Booking,
  type DashboardBooking,
  type TouristDashboard,
} from "../api/bookings";
import { listHubs, type Hub } from "../api/fleet";
import { loadSession, saveSession } from "../auth/session";
import { renderApp } from "../test/renderApp";
import i18n from "../i18n";

vi.mock("../api/bookings", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/bookings")>()),
  cancelBooking: vi.fn(),
  endRide: vi.fn(),
  loadDashboard: vi.fn(),
  startBooking: vi.fn(),
}));
vi.mock("../api/fleet");

const TOKEN = "token-for-ana";
const USER_ID = "4b1d6f2e-8a3c-4e5b-9d7f-1a2b3c4d5e6f";
const MINUTE = 60_000;

/** An instant this many minutes from now, as the API sends it. */
function inMinutes(minutes: number): string {
  return new Date(Date.now() + minutes * MINUTE).toISOString();
}

const HUB_03 = { id: "id-hub-03", code: "hub-03", name: "Canal Central" };
const HUB_05 = { id: "id-hub-05", code: "hub-05", name: "Hotel Ria Azul" };

/** A reservation starting in `startsIn` minutes, with a 15-minute start window (BR7). */
function reserved(
  id: string,
  startsIn: number,
  overrides: Partial<DashboardBooking> = {},
): DashboardBooking {
  return {
    id,
    state: "RESERVED",
    vehicle: { id: `vehicle-${id}`, code: "bike-0001", type: "E_BIKE" },
    startHub: HUB_03,
    endHub: null,
    plannedStart: inMinutes(startsIn),
    plannedEnd: inMinutes(startsIn + 60),
    startWindowEndsAt: inMinutes(startsIn + 15),
    startedAt: null,
    endedAt: null,
    elapsedSeconds: null,
    lateMinutes: null,
    overtimeCharge: null,
    cancelReason: null,
    deposit: { status: "HELD", amount: "30.00", captured: "0.00", released: "0.00" },
    total: "0.00",
    currency: "EUR",
    ...overrides,
  };
}

/** A ride that started `minutesAgo` minutes ago and is planned to end in `endsIn` minutes. */
function riding(
  id: string,
  minutesAgo = 12,
  endsIn = 18,
  overrides: Partial<DashboardBooking> = {},
): DashboardBooking {
  return reserved(id, -minutesAgo, {
    state: "ACTIVE",
    startWindowEndsAt: null,
    startedAt: inMinutes(-minutesAgo),
    plannedEnd: inMinutes(endsIn),
    elapsedSeconds: minutesAgo * 60,
    ...overrides,
  });
}

/** US06 values: 5 minutes planned, ended at hub-05 26 minutes late; 4.00 taken from 30.00. */
function completed(id: string, overrides: Partial<DashboardBooking> = {}): DashboardBooking {
  return reserved(id, -120, {
    state: "COMPLETED",
    startWindowEndsAt: null,
    endHub: HUB_05,
    plannedEnd: inMinutes(-115),
    startedAt: inMinutes(-120),
    endedAt: inMinutes(-89),
    lateMinutes: 26,
    overtimeCharge: "4.00",
    deposit: { status: "CAPTURED", amount: "30.00", captured: "4.00", released: "26.00" },
    total: "4.00",
    ...overrides,
  });
}

/** BR18: a reservation cancelled because its vehicle reported a fault. */
function cancelledByAFault(id: string): DashboardBooking {
  return reserved(id, -60, {
    state: "CANCELLED",
    startWindowEndsAt: null,
    cancelReason: "VEHICLE_FAULT",
    deposit: { status: "RELEASED", amount: "30.00", captured: "0.00", released: "30.00" },
  });
}

function dashboard(
  ongoing: DashboardBooking[],
  past: DashboardBooking[] = [],
  page = { page: 0, totalItems: past.length, totalPages: past.length === 0 ? 0 : 1 },
): TouristDashboard {
  return { ongoing, past: { items: past, size: 10, ...page } };
}

function hub(code: string, name: string): Hub {
  return {
    id: `id-${code}`,
    code,
    name,
    latitude: 40.64,
    longitude: -8.65,
    capacity: 10,
    vehiclesHeld: 0,
    vehiclesAvailable: 0,
  };
}

const HUBS = [
  hub("hub-03", "Canal Central"),
  hub("hub-05", "Hotel Ria Azul"),
  hub("hub-07", "Forum"),
];

/** What the actions return; the page reloads the dashboard after them, so only the id matters. */
const ANY_BOOKING = { id: "changed" } as Booking;

function openDashboard(...loads: TouristDashboard[]) {
  saveSession({ userId: USER_ID, accessToken: TOKEN });
  for (const load of loads) {
    vi.mocked(loadDashboard).mockResolvedValueOnce(load);
  }
  renderApp("/bookings");
}

async function bookingCard(id: string) {
  return within(await screen.findByRole("article", { name: `Booking ${id}` }));
}

beforeEach(() => {
  vi.mocked(loadDashboard).mockReset();
  vi.mocked(startBooking).mockReset().mockResolvedValue(ANY_BOOKING);
  vi.mocked(cancelBooking).mockReset().mockResolvedValue(ANY_BOOKING);
  vi.mocked(endRide).mockReset();
  vi.mocked(listHubs).mockReset().mockResolvedValue(HUBS);
  sessionStorage.clear();
});

afterEach(() => {
  vi.useRealTimers();
});

describe("my rides dashboard (US07)", () => {
  it("sends a visitor without a session to the login", () => {
    renderApp("/bookings");

    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(loadDashboard).not.toHaveBeenCalled();
  });

  it("asks to log in again when the token is refused", async () => {
    saveSession({ userId: USER_ID, accessToken: TOKEN });
    vi.mocked(loadDashboard).mockRejectedValue(new ApiError(401, {}));
    renderApp("/bookings");

    expect(await screen.findByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(loadSession()).toBeNull();
  });

  it("says something went wrong when the dashboard cannot be loaded", async () => {
    saveSession({ userId: USER_ID, accessToken: TOKEN });
    vi.mocked(loadDashboard).mockRejectedValue(new ApiError(500, {}));
    renderApp("/bookings");

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Something went wrong. Please try again.",
    );
  });

  it("loads the first page of the dashboard with the tourist's token", async () => {
    openDashboard(dashboard([]));

    expect(await screen.findByRole("heading", { name: "My rides" })).toBeInTheDocument();
    expect(loadDashboard).toHaveBeenCalledWith(TOKEN, 0);
  });

  it("shows an empty state, with a way to find a vehicle, when there are no rides", async () => {
    openDashboard(dashboard([]));

    expect(await screen.findByText("No rides yet.")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Find a vehicle" })).toHaveAttribute(
      "href",
      "/vehicles/search",
    );
    expect(screen.queryByRole("heading", { name: "History" })).not.toBeInTheDocument();
  });

  // ------------------------------------------------------------- now

  it("shows the active ride with its vehicle, start hub and deposit", async () => {
    openDashboard(dashboard([riding("b-1")]));

    const card = await bookingCard("b-1");
    expect(card.getByRole("heading", { name: "bike-0001 · E-bike" })).toBeInTheDocument();
    expect(card.getByText("In progress")).toBeInTheDocument();
    expect(card.getByText("hub-03 · Canal Central", { selector: "dd" })).toBeInTheDocument();
    expect(card.getByText("30.00 EUR", { selector: "dd.deposit" })).toBeInTheDocument();
  });

  /** The elapsed time comes from the API and goes on in the browser, second by second. */
  it("shows the elapsed time of the active ride and keeps it going", async () => {
    vi.useFakeTimers({ toFake: ["setInterval", "clearInterval", "Date"] });
    openDashboard(dashboard([riding("b-1", 12)]));

    const card = await bookingCard("b-1");
    expect(card.getByText("0:12:00", { selector: "dd.elapsed" })).toBeInTheDocument();

    act(() => {
      vi.advanceTimersByTime(5_000);
    });

    expect(card.getByText("0:12:05", { selector: "dd.elapsed" })).toBeInTheDocument();
  });

  it("warns that overtime may apply once the planned end has passed", async () => {
    openDashboard(dashboard([riding("b-1", 40, -2)]));

    const card = await bookingCard("b-1");
    expect(card.getByText("Past the planned end: overtime may apply.")).toBeInTheDocument();
  });

  it("does not warn about overtime before the planned end", async () => {
    openDashboard(dashboard([riding("b-1", 12, 18)]));

    const card = await bookingCard("b-1");
    expect(card.queryByText(/overtime may apply/)).not.toBeInTheDocument();
  });

  it("shows a reservation with its hub, deposit and when it can be started", async () => {
    openDashboard(dashboard([reserved("b-1", 60)]));

    const card = await bookingCard("b-1");
    expect(card.getByText("Reserved")).toBeInTheDocument();
    expect(card.getByText("hub-03 · Canal Central")).toBeInTheDocument();
    expect(card.getByText("30.00 EUR", { selector: "dd.deposit" })).toBeInTheDocument();
    expect(card.getByText(/Start it between/)).toBeInTheDocument();
  });

  // ------------------------------------------------------------- history

  /** BR12, BR13: the breakdown exactly as the API sends it, from the payments table. */
  it("shows a past ride with its hubs, overtime breakdown and total", async () => {
    openDashboard(dashboard([], [completed("b-2")]));

    const card = await bookingCard("b-2");
    expect(card.getByText("Ended")).toBeInTheDocument();
    expect(card.getByText("hub-03 → hub-05")).toBeInTheDocument();
    expect(card.getByText("26 min", { selector: "dd.late" })).toBeInTheDocument();
    expect(card.getByText("4.00 EUR", { selector: "dd.overtime" })).toBeInTheDocument();
    expect(card.getByText("4.00 EUR", { selector: "dd.captured" })).toBeInTheDocument();
    expect(card.getByText("26.00 EUR", { selector: "dd.released" })).toBeInTheDocument();
    expect(card.getByText("4.00 EUR", { selector: "dd.total" })).toBeInTheDocument();
    expect(card.queryByRole("button")).not.toBeInTheDocument();
  });

  it("shows a charge larger than the deposit as the API sends it", async () => {
    openDashboard(
      dashboard(
        [],
        [
          completed("b-2", {
            lateMinutes: 251,
            overtimeCharge: "34.00",
            deposit: { status: "CAPTURED", amount: "30.00", captured: "30.00", released: "0.00" },
            total: "30.00",
          }),
        ],
      ),
    );

    const card = await bookingCard("b-2");
    expect(card.getByText("34.00 EUR", { selector: "dd.overtime" })).toBeInTheDocument();
    expect(card.getByText("30.00 EUR", { selector: "dd.captured" })).toBeInTheDocument();
    expect(card.getByText("0.00 EUR", { selector: "dd.released" })).toBeInTheDocument();
    expect(card.getByText("30.00 EUR", { selector: "dd.total" })).toBeInTheDocument();
  });

  /** A settlement the gateway did not do: the deposit is still held, nothing is shown as paid. */
  it("says the settlement is pending when the deposit of an ended ride is still held", async () => {
    openDashboard(
      dashboard(
        [],
        [
          completed("b-2", {
            deposit: { status: "HELD", amount: "30.00", captured: "0.00", released: "0.00" },
            total: "0.00",
          }),
        ],
      ),
    );

    const card = await bookingCard("b-2");
    expect(
      card.getByText("Settlement pending: your deposit of 30.00 EUR is still held."),
    ).toBeInTheDocument();
    expect(card.getByText("4.00 EUR", { selector: "dd.overtime" })).toBeInTheDocument();
    expect(card.queryByText("26.00 EUR")).not.toBeInTheDocument();
    expect(
      screen.getByRole("article", { name: "Booking b-2" }).querySelector("dd.total"),
    ).toBeNull();
  });

  /** BR18: the reason and the whole deposit given back. */
  it("shows a booking cancelled by a vehicle fault, its reason and the deposit back", async () => {
    openDashboard(dashboard([], [cancelledByAFault("b-3")]));

    const card = await bookingCard("b-3");
    expect(card.getByText("Cancelled")).toBeInTheDocument();
    expect(card.getByText("The vehicle reported a fault.")).toBeInTheDocument();
    expect(card.getByText("Your deposit of 30.00 EUR was released in full.")).toBeInTheDocument();
    expect(card.getByText("0.00 EUR", { selector: "dd.total" })).toBeInTheDocument();
  });

  it("shows a booking the tourist cancelled", async () => {
    openDashboard(dashboard([], [{ ...cancelledByAFault("b-3"), cancelReason: "TOURIST" }]));

    const card = await bookingCard("b-3");
    expect(card.getByText("You cancelled it.")).toBeInTheDocument();
  });

  it("shows a reservation that expired because it was not started in time", async () => {
    openDashboard(
      dashboard(
        [],
        [
          reserved("b-4", -120, {
            state: "EXPIRED",
            startWindowEndsAt: null,
            deposit: { status: "RELEASED", amount: "30.00", captured: "0.00", released: "30.00" },
          }),
        ],
      ),
    );

    const card = await bookingCard("b-4");
    expect(card.getByText("Expired")).toBeInTheDocument();
    expect(card.getByText("Not started in time.")).toBeInTheDocument();
    expect(card.getByText("Your deposit of 30.00 EUR was released in full.")).toBeInTheDocument();
    expect(card.queryByRole("button")).not.toBeInTheDocument();
  });

  it("loads more of the history on request and adds it below", async () => {
    const user = userEvent.setup();
    openDashboard(
      dashboard([], [completed("b-2")], { page: 0, totalItems: 2, totalPages: 2 }),
      dashboard([], [cancelledByAFault("b-3")], { page: 1, totalItems: 2, totalPages: 2 }),
    );

    await bookingCard("b-2");
    await user.click(screen.getByRole("button", { name: "Show more" }));

    expect(loadDashboard).toHaveBeenLastCalledWith(TOKEN, 1);
    await bookingCard("b-3");
    expect(screen.getByRole("article", { name: "Booking b-2" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Show more" })).not.toBeInTheDocument();
  });

  it("offers no more history when all of it is shown", async () => {
    openDashboard(dashboard([], [completed("b-2")]));

    await bookingCard("b-2");
    expect(screen.queryByRole("button", { name: "Show more" })).not.toBeInTheDocument();
  });
});

describe("acting on a reservation from the dashboard (US05)", () => {
  /** BR7: the start action is only offered inside the window. */
  it("does not let the tourist start a reservation before its planned start", async () => {
    openDashboard(dashboard([reserved("b-1", 60)]));

    const card = await bookingCard("b-1");
    expect(card.getByRole("button", { name: "Start ride" })).toBeDisabled();
  });

  it("does not let the tourist start a reservation after its start window", async () => {
    openDashboard(dashboard([reserved("b-1", -16)]));

    const card = await bookingCard("b-1");
    expect(card.getByRole("button", { name: "Start ride" })).toBeDisabled();
  });

  it("starts a reservation inside its window and shows the dashboard again", async () => {
    const user = userEvent.setup();
    openDashboard(dashboard([reserved("b-1", -1)]), dashboard([riding("b-1", 0)]));

    const card = await bookingCard("b-1");
    await user.click(card.getByRole("button", { name: "Start ride" }));

    expect(startBooking).toHaveBeenCalledWith("b-1", TOKEN);
    expect(await card.findByText("In progress")).toBeInTheDocument();
    expect(loadDashboard).toHaveBeenCalledTimes(2);
  });

  it("cancels a reservation, which moves to the history with its deposit released", async () => {
    const user = userEvent.setup();
    openDashboard(
      dashboard([reserved("b-1", 60)]),
      dashboard([], [{ ...cancelledByAFault("b-1"), cancelReason: "TOURIST" }]),
    );

    const card = await bookingCard("b-1");
    await user.click(card.getByRole("button", { name: "Cancel booking" }));

    expect(cancelBooking).toHaveBeenCalledWith("b-1", TOKEN);
    expect(await screen.findByText("You cancelled it.")).toBeInTheDocument();
    expect(screen.getByText("Your deposit of 30.00 EUR was released in full.")).toBeInTheDocument();
  });

  it("explains a start the API refuses because the window has passed", async () => {
    const user = userEvent.setup();
    openDashboard(dashboard([reserved("b-1", -1)]));
    vi.mocked(startBooking).mockRejectedValue(
      new ApiError(409, { booking: "cannot be started after its start window" }),
    );

    const card = await bookingCard("b-1");
    await user.click(card.getByRole("button", { name: "Start ride" }));

    expect(await card.findByRole("alert")).toHaveTextContent(
      "This booking can no longer be started or cancelled. Refresh to see its state.",
    );
  });
});

describe("ending a ride from the dashboard (US06)", () => {
  it("offers to end an active ride at any hub", async () => {
    openDashboard(dashboard([riding("b-1")]));

    const card = await bookingCard("b-1");
    const where = await card.findByLabelText("End at hub");
    expect(
      within(where)
        .getAllByRole("option")
        .map((o) => o.textContent),
    ).toEqual(["hub-03 · Canal Central", "hub-05 · Hotel Ria Azul", "hub-07 · Forum"]);
    expect(card.getByRole("button", { name: "End ride" })).toBeEnabled();
  });

  it("ends the ride at the chosen hub and shows it in the history with its charge", async () => {
    const user = userEvent.setup();
    openDashboard(dashboard([riding("b-1")]), dashboard([], [completed("b-1")]));
    vi.mocked(endRide).mockResolvedValue(ANY_BOOKING);

    const card = await bookingCard("b-1");
    await user.selectOptions(await card.findByLabelText("End at hub"), "id-hub-05");
    await user.click(card.getByRole("button", { name: "End ride" }));

    expect(endRide).toHaveBeenCalledWith("b-1", "id-hub-05", TOKEN);
    const ended = await bookingCard("b-1");
    expect(await ended.findByText("Ended")).toBeInTheDocument();
    expect(ended.getByText("4.00 EUR", { selector: "dd.captured" })).toBeInTheDocument();
    expect(ended.getByText("26.00 EUR", { selector: "dd.released" })).toBeInTheDocument();
  });

  /** BR14, BR15: the full hub's suggestions can be used at once. */
  it("shows the hubs with room when the chosen hub is full, and ends at one of them", async () => {
    const user = userEvent.setup();
    openDashboard(dashboard([riding("b-1")]), dashboard([], [completed("b-1")]));
    vi.mocked(endRide)
      .mockRejectedValueOnce(
        new ApiError(
          409,
          { hubId: "is full" },
          {
            nearbyHubs: [
              {
                id: "id-hub-05",
                code: "hub-05",
                name: "Hotel Ria Azul",
                freeSlots: 6,
                distanceMeters: 245,
              },
            ],
          },
        ),
      )
      .mockResolvedValueOnce(ANY_BOOKING);

    const card = await bookingCard("b-1");
    await user.selectOptions(await card.findByLabelText("End at hub"), "id-hub-07");
    await user.click(card.getByRole("button", { name: "End ride" }));

    expect(await card.findByRole("alert")).toHaveTextContent(
      "This hub is full. End at a nearby hub with room",
    );
    await user.click(
      card.getByRole("button", { name: "End at hub-05 · Hotel Ria Azul (6 free, 245 m)" }),
    );

    expect(endRide).toHaveBeenLastCalledWith("b-1", "id-hub-05", TOKEN);
    expect(await screen.findByText("Ended")).toBeInTheDocument();
  });

  it("explains a vehicle that could not be locked, and the ride goes on", async () => {
    const user = userEvent.setup();
    openDashboard(dashboard([riding("b-1")]));
    vi.mocked(endRide).mockRejectedValue(
      new ApiError(409, { vehicleId: "could not be locked; check that it is parked in the hub" }),
    );

    const card = await bookingCard("b-1");
    await user.click(await card.findByRole("button", { name: "End ride" }));

    expect(await card.findByRole("alert")).toHaveTextContent(
      "The vehicle is still on its way between hubs, so it could not be locked. Try again once it is parked.",
    );
    expect(card.getByText("In progress")).toBeInTheDocument();
  });

  it("explains a vehicle that did not answer", async () => {
    const user = userEvent.setup();
    openDashboard(dashboard([riding("b-1")]));
    vi.mocked(endRide).mockRejectedValue(new ApiError(504, { vehicleId: "did not answer" }));

    const card = await bookingCard("b-1");
    await user.click(await card.findByRole("button", { name: "End ride" }));

    expect(await card.findByRole("alert")).toHaveTextContent(
      "The vehicle did not answer. Try again in a moment.",
    );
  });
});

/** US16: the tourist reads their rides in their own language. */
describe("my rides page in German", () => {
  it("shows the rides and their state in German", async () => {
    await i18n.changeLanguage("de");
    vi.mocked(listHubs).mockResolvedValue(HUBS);
    openDashboard(dashboard([reserved("r1", 30)]));

    expect(await screen.findByRole("heading", { name: "Meine Fahrten" })).toBeInTheDocument();
    const card = within(await screen.findByRole("article", { name: "Buchung r1" }));
    expect(card.getByText("Reserviert")).toBeInTheDocument();
    expect(card.getByRole("button", { name: "Buchung stornieren" })).toBeInTheDocument();
  });
});
