/*
 * Load test of the critical flow against the SLOs (KAN-753, T5): 50 tourists at the same time search
 * a vehicle, start a ride and end it, while telemetry arrives at 20 readings/s (scenario.yml).
 * Then two shorter phases, one after the other (KAN-2391): 100 users searching vehicles (SLO3) and
 * 20 users buying passes (SLO4). Each phase runs alone, so each SLO is measured with its own load.
 * k6 exits with an error when a threshold is missed. How to run it: README.md.
 */
import { check, fail, sleep } from "k6";
import exec from "k6/execution";
import http from "k6/http";
import { Trend } from "k6/metrics";

// SLO1: p95 of POST /bookings under 500 ms with 50 concurrent users, errors under 1 %.
// SLO2: telemetry lag under 5 s at 10 readings/s. Same values as app.slo.* in the backend.
const TOURISTS = 50;
const LATENCY_SLO = "p(95)<500";
const ERROR_SLO = "rate<0.01";
const LAG_SLO = "max<5000";

// SLO3: p95 of the vehicle search under 300 ms with 100 concurrent users. A peak above the
// reference load of 50 tourists (Product Spec 4.2).
// SLO4: p95 of POST /passes under 1 s with 20 concurrent users.
const SEARCHERS = 100;
const SEARCH_SLO = "p(95)<300";
const BUYERS = 20;
const PURCHASE_SLO = "p(95)<1000";

// Must match scenario.yml: the simulator only answers for the vehicles it knows.
const HUB_CODE = "load-hub";
const VEHICLES = 100;

const RAMP_SECONDS = 30;
const HOLD_SECONDS = Number(__ENV.HOLD_SECONDS || 180);
const RAMP_DOWN_SECONDS = 10;
// Length of each of the search and purchase phases.
const PEAK_SECONDS = Number(__ENV.PEAK_SECONDS || 60);
const SEARCH_START = RAMP_SECONDS + HOLD_SECONDS + RAMP_DOWN_SECONDS;
const PURCHASE_START = SEARCH_START + PEAK_SECONDS;
const RIDE_MINUTES = 30;
const TELEMETRY_PATIENCE_SECONDS = 60;

const BASE_URL = __ENV.BASE_URL;

// A tourist who pauses 1 to 3 s twice per ride books at least once every 10 s. Fewer bookings mean
// the load was not really applied; without this, a run with no bookings could pass.
const MIN_BOOKINGS = Math.floor((TOURISTS * HOLD_SECONDS) / 10);
// The same for the searchers and buyers: one request and one pause of at most 3 s per turn, so at
// least one request every 5 s, with room for slow answers.
const MIN_SEARCHES = Math.floor((SEARCHERS * PEAK_SECONDS) / 5);
const MIN_PURCHASES = Math.floor((BUYERS * PEAK_SECONDS) / 5);

/** The p95 lag the backend measures (GET /kpis/technical), read again and again during the run. */
const telemetryLag = new Trend("telemetry_lag_p95", true);
const LAG_MEASURED = "telemetry lag is measured";

export const options = {
  setupTimeout: "3m",
  scenarios: {
    tourists: {
      executor: "ramping-vus",
      exec: "ride",
      startVUs: 0,
      stages: [
        { duration: `${RAMP_SECONDS}s`, target: TOURISTS },
        { duration: `${HOLD_SECONDS}s`, target: TOURISTS },
        { duration: `${RAMP_DOWN_SECONDS}s`, target: 0 },
      ],
    },
    // The back office stays open meanwhile: one user refreshing the dashboards every 2 s.
    back_office: {
      executor: "constant-vus",
      exec: "watchDashboards",
      vus: 1,
      startTime: `${RAMP_SECONDS}s`,
      duration: `${HOLD_SECONDS}s`,
      tags: { phase: "hold" },
    },
    // After the tourists: 100 users searching (SLO3), then 20 buying passes (SLO4). Both start at
    // full load, so all their requests are phase:hold.
    searchers: {
      executor: "constant-vus",
      exec: "searchVehicles",
      vus: SEARCHERS,
      startTime: `${SEARCH_START}s`,
      duration: `${PEAK_SECONDS}s`,
      tags: { phase: "hold" },
    },
    buyers: {
      executor: "constant-vus",
      exec: "buyPass",
      vus: BUYERS,
      startTime: `${PURCHASE_START}s`,
      duration: `${PEAK_SECONDS}s`,
      tags: { phase: "hold" },
    },
  },
  // Only requests tagged phase:hold count: those sent while all 50 tourists are there, and those of
  // the search and purchase phases. The ramp also warms up the JVM, and its few users would make the
  // p95 look better than it is.
  thresholds: {
    // SLO3 and SLO4 are judged on their own phase only, with the load the SLO names.
    "http_req_duration{scenario:searchers}": [SEARCH_SLO],
    "http_reqs{scenario:searchers}": [`count>=${MIN_SEARCHES}`],
    "http_req_duration{scenario:buyers}": [PURCHASE_SLO],
    "http_reqs{scenario:buyers}": [`count>=${MIN_PURCHASES}`],
    "http_req_duration{phase:hold,name:POST /bookings}": [LATENCY_SLO],
    "http_reqs{phase:hold,name:POST /bookings}": [`count>=${MIN_BOOKINGS}`],
    "http_req_failed{phase:hold}": [ERROR_SLO],
    "checks{phase:hold}": ["rate>0.99"],
    telemetry_lag_p95: [LAG_SLO],
    // A lag that could not be read must fail the run, not leave the limit above without data.
    [`checks{check:${LAG_MEASURED}}`]: ["rate==1"],
    // Not in SLO1, but both count in memory and their Javadoc asks this test whether that is fine.
    "http_req_duration{phase:hold,name:GET /fleet/overview}": [LATENCY_SLO],
    "http_req_duration{phase:hold,name:GET /kpis}": [LATENCY_SLO],
    // No limit: listed so the summary shows the rest of the flow too.
    "http_req_duration{phase:hold,name:GET /hubs/{id}/vehicles}": [],
    "http_req_duration{phase:hold,name:POST /bookings/{id}/end}": [],
  },
};

// ---------------------------------------------------------------- before the load

/** Registers the fleet, waits for its telemetry and creates one tourist with a pass per user. */
export function setup() {
  const admin = must(
    post("/auth/login", null, { email: __ENV.ADMIN_EMAIL, password: __ENV.ADMIN_PASSWORD }),
  ).accessToken;
  const hubId = registerFleet(admin);

  // Every user has their own vehicle, so any refusal is a real error and not two users after the
  // same one. One more than the tourists: the back office also takes a user number.
  const users = TOURISTS + 1;
  const vehicles = bookableVehicles(admin, hubId, users);
  const dayPass = must(get("/pass-types", admin)).find((type) => type.code === "DAY");
  const run = Date.now().toString(36);
  const tourists = vehicles.slice(0, users).map((vehicle, index) => {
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

/** The hub and vehicles of scenario.yml. Those left by an earlier run on the same stack are kept. */
function registerFleet(admin) {
  const existing = must(get("/hubs", admin)).find((hub) => hub.code === HUB_CODE);
  const hub =
    existing ||
    must(
      post("/hubs", admin, {
        code: HUB_CODE,
        name: "Load Test Hub",
        latitude: 40.6405,
        longitude: -8.6538,
        capacity: VEHICLES,
      }),
    );
  const known = new Set(must(get("/vehicles", admin)).map((vehicle) => vehicle.code));
  for (let number = 1; number <= VEHICLES; number++) {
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
 */
export function ride({ hubId, tourists }) {
  tagPhase();
  const { token, vehicleId } = tourists[exec.vu.idInTest - 1];
  if (openRideId === null) {
    search(hubId, vehicleId, token);
    pause();
    openRideId = start(vehicleId, token);
  }
  pause();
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
 * One search of one of the 100 searchers (SLO3). Search is read-only and open to any signed-in user,
 * so they reuse the tourists' accounts; the tourists are done by then.
 */
export function searchVehicles({ hubId, tourists }) {
  const { token } = tourists[(exec.vu.idInTest - 1) % TOURISTS];
  const path = `/hubs/${hubId}/vehicles?minutes=${RIDE_MINUTES}`;
  check(get(path, token, "GET /hubs/{id}/vehicles"), {
    "search answered": (response) => response.status === 200,
  });
  pause();
}

/** One purchase of one of the 20 buyers (SLO4). An account may hold several passes. */
export function buyPass({ tourists, passTypeId }) {
  const { token } = tourists[(exec.vu.idInTest - 1) % BUYERS];
  const body = { passTypeId, paymentToken: "tok_approve" };
  check(post("/passes", token, body, "POST /passes"), {
    "pass bought": (response) => response.status === 201,
  });
  pause();
}

/**
 * Marks what this ride measures as phase:hold or phase:ramp (see thresholds). Timed from the start of
 * the scenario: the clock of the whole run also counts the setup.
 */
function tagPhase() {
  const seconds = (Date.now() - exec.scenario.startTime) / 1000;
  const holding = seconds >= RAMP_SECONDS && seconds < RAMP_SECONDS + HOLD_SECONDS;
  exec.vu.metrics.tags.phase = holding ? "hold" : "ramp";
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
