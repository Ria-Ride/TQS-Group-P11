/*
 * What the load, stress and soak tests share (KAN-2276): the set-up of the fleet and the tourists,
 * the tourists' ride, the back office, and the HTTP helpers. Each test script only says how many
 * users come, when, and which limits apply.
 */
import { check, fail, sleep } from "k6";
import exec from "k6/execution";
import http from "k6/http";
import { Trend } from "k6/metrics";

// Must match the simulator scenario: the simulator only answers for the vehicles it knows.
const HUB_CODE = "load-hub";
export const RIDE_MINUTES = 30;
const TELEMETRY_PATIENCE_SECONDS = 60;

const BASE_URL = __ENV.BASE_URL;

/** The p95 lag the backend measures (GET /kpis/technical), read again and again during the run. */
const telemetryLag = new Trend("telemetry_lag_p95", true);
export const LAG_MEASURED = "telemetry lag is measured";

// ---------------------------------------------------------------- before the load

/**
 * Registers the fleet of `vehicles` vehicles, waits for its telemetry and creates `users` tourists,
 * each with a pass and a vehicle of their own. Every user has their own vehicle, so any refusal is a
 * real error and not two users after the same one.
 */
export function prepare(users, vehicles) {
  const admin = must(
    post("/auth/login", null, { email: __ENV.ADMIN_EMAIL, password: __ENV.ADMIN_PASSWORD }),
  ).accessToken;
  const hubId = registerFleet(admin, vehicles);
  const bookable = bookableVehicles(admin, hubId, users);
  const dayPass = must(get("/pass-types", admin)).find((type) => type.code === "DAY");
  const run = Date.now().toString(36);
  const tourists = bookable.slice(0, users).map((vehicle, index) => {
    const token = must(
      post("/auth/guest", null, {
        name: "Load Tourist",
        email: `load-${run}-${index}@load.example`,
        password: `load-${run}-${Math.random().toString(36)}`,
      }),
    ).accessToken;
    must(post("/passes", token, { passTypeId: dayPass.id, paymentToken: "tok_approve" }));
    return { token, vehicleId: vehicle.id };
  });
  return { admin, hubId, tourists, passTypeId: dayPass.id };
}

/** The hub and vehicles of the scenario. Those left by an earlier run on the same stack are kept. */
function registerFleet(admin, vehicles) {
  const existing = must(get("/hubs", admin)).find((hub) => hub.code === HUB_CODE);
  const hub =
    existing ||
    must(
      post("/hubs", admin, {
        code: HUB_CODE,
        name: "Load Test Hub",
        latitude: 40.6405,
        longitude: -8.6538,
        capacity: vehicles,
      }),
    );
  const known = new Set(must(get("/vehicles", admin)).map((vehicle) => vehicle.code));
  for (let number = 1; number <= vehicles; number++) {
    const code = `load-${String(number).padStart(4, "0")}`;
    if (!known.has(code)) {
      const vehicle = must(post("/vehicles", admin, { code, type: "E_BIKE", hubId: hub.id }));
      must(post(`/vehicles/${vehicle.id}/transitions`, admin, { action: "ACTIVATE" }));
    }
  }
  return hub.id;
}

/** A vehicle is bookable only once its battery is known, so this also proves telemetry arrives. */
function bookableVehicles(admin, hubId, needed) {
  let bookable = [];
  for (let waited = 0; waited < TELEMETRY_PATIENCE_SECONDS; waited++) {
    bookable = must(get(`/hubs/${hubId}/vehicles?minutes=${RIDE_MINUTES}`, admin)).filter(
      (vehicle) => vehicle.bookable,
    );
    if (bookable.length >= needed) {
      return bookable;
    }
    sleep(1);
  }
  return fail(`Only ${bookable.length} of ${needed} vehicles are bookable: is telemetry on?`);
}

// ---------------------------------------------------------------- the load

/** The ride this user has not been able to end yet. Each k6 user has its own copy of this. */
let openRideId = null;

/**
 * One ride of one tourist: search, start, end. When the end fails, the next turn tries it again, as a
 * person would. Otherwise one failed end would also refuse every later booking of that tourist.
 * Without `pauses`, the tourist does not stop to read: the stress test uses this to push hard with
 * few users.
 */
export function rideOnce({ hubId, tourists }, pauses = true) {
  const { token, vehicleId } = tourists[exec.vu.idInTest - 1];
  if (openRideId === null) {
    search(hubId, vehicleId, token);
    if (pauses) {
      pause();
    }
    openRideId = start(vehicleId, token);
  }
  if (pauses) {
    pause();
  }
  if (openRideId !== null && end(openRideId, hubId, token)) {
    openRideId = null;
  }
}

function search(hubId, vehicleId, token) {
  const path = `/hubs/${hubId}/vehicles?minutes=${RIDE_MINUTES}`;
  check(get(path, token, "GET /hubs/{id}/vehicles"), {
    "search shows the vehicle as bookable": (response) =>
      response.status === 200 &&
      response.json().some((vehicle) => vehicle.id === vehicleId && vehicle.bookable),
  });
}

/** Returns the id of the ride, or null when it was refused. */
function start(vehicleId, token) {
  const plannedEnd = new Date(Date.now() + RIDE_MINUTES * 60 * 1000).toISOString();
  const body = { vehicleId, plannedEnd, paymentToken: "tok_approve" };
  const response = post("/bookings", token, body, "POST /bookings");
  const started = check(response, {
    "ride started": (answer) => answer.status === 201 && answer.json("state") === "ACTIVE",
  });
  return started ? response.json("id") : null;
}

function end(rideId, hubId, token) {
  const response = post(`/bookings/${rideId}/end`, token, { hubId }, "POST /bookings/{id}/end");
  return check(response, {
    "ride ended": (answer) => answer.status === 200 && answer.json("state") === "COMPLETED",
  });
}

/** The operator's and the client manager's dashboards, and the telemetry lag (SLO2). */
export function watchDashboards({ admin }) {
  get("/fleet/overview", admin, "GET /fleet/overview");
  get("/kpis", admin, "GET /kpis");
  const technical = get("/kpis/technical", admin, "GET /kpis/technical");
  const lag = technical.status === 200 ? technical.json("telemetryLag.value") : null;
  if (check(lag, { [LAG_MEASURED]: (value) => typeof value === "number" })) {
    telemetryLag.add(lag);
  }
  sleep(2);
}

/**
 * One search of one of the searchers (SLO3). Search is read-only and open to any signed-in user,
 * so they reuse the tourists' accounts; the tourists are done by then.
 */
export function searchVehicles({ hubId, tourists }) {
  const { token } = tourists[(exec.vu.idInTest - 1) % tourists.length];
  const path = `/hubs/${hubId}/vehicles?minutes=${RIDE_MINUTES}`;
  check(get(path, token, "GET /hubs/{id}/vehicles"), {
    "search answered": (response) => response.status === 200,
  });
  pause();
}

/** One purchase of one of the buyers (SLO4). An account may hold several passes. */
export function buyPass({ tourists, passTypeId }) {
  const { token } = tourists[(exec.vu.idInTest - 1) % tourists.length];
  const body = { passTypeId, paymentToken: "tok_approve" };
  check(post("/passes", token, body, "POST /passes"), {
    "pass bought": (response) => response.status === 201,
  });
  pause();
}

/** Seconds since this scenario started. The clock of the whole run also counts the setup. */
export function secondsIntoScenario() {
  return (Date.now() - exec.scenario.startTime) / 1000;
}

/** Tags everything this user sends from now on, e.g. with the phase the run is in. */
export function tagRequests(name, value) {
  exec.vu.metrics.tags[name] = value;
}

/** A person reading the screen: 1 to 3 s. */
function pause() {
  sleep(1 + Math.random() * 2);
}

// ---------------------------------------------------------------- HTTP

function get(path, token, name) {
  return http.get(BASE_URL + path, params(token, name));
}

function post(path, token, body, name) {
  return http.post(BASE_URL + path, JSON.stringify(body), params(token, name));
}

/** The name groups the requests of one endpoint, whatever the ids in its URL. */
function params(token, name) {
  return {
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    tags: { name: name || "setup" },
  };
}

/** For the setup: the JSON of a 2xx answer. Anything else stops the run before the load starts. */
function must(response) {
  if (response.status < 200 || response.status > 299) {
    fail(`${response.request.method} ${response.url}: HTTP ${response.status} ${response.body}`);
  }
  return response.json();
}
