/*
 * Load test of the critical flow against the SLOs (KAN-753, T5): 50 tourists at the same time search
 * a vehicle, start a ride and end it, while telemetry arrives at 20 readings/s (scenario.yml).
 * Then two shorter phases, one after the other (KAN-2391): 100 users searching vehicles (SLO3) and
 * 20 users buying passes (SLO4). Each phase runs alone, so each SLO is measured with its own load.
 * k6 exits with an error when a threshold is missed. How to run it: README.md.
 */
import {
  LAG_MEASURED,
  prepare,
  rideOnce,
  secondsIntoScenario,
  tagRequests,
} from "./lib/flow.js";

export { buyPass, searchVehicles, watchDashboards } from "./lib/flow.js";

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

// Must match scenario.yml.
const VEHICLES = 100;

const RAMP_SECONDS = 30;
const HOLD_SECONDS = Number(__ENV.HOLD_SECONDS || 180);
const RAMP_DOWN_SECONDS = 10;
// Length of each of the search and purchase phases.
const PEAK_SECONDS = Number(__ENV.PEAK_SECONDS || 60);
const SEARCH_START = RAMP_SECONDS + HOLD_SECONDS + RAMP_DOWN_SECONDS;
const PURCHASE_START = SEARCH_START + PEAK_SECONDS;

// A tourist who pauses 1 to 3 s twice per ride books at least once every 10 s. Fewer bookings mean
// the load was not really applied; without this, a run with no bookings could pass.
const MIN_BOOKINGS = Math.floor((TOURISTS * HOLD_SECONDS) / 10);
// The same for the searchers and buyers: one request and one pause of at most 3 s per turn, so at
// least one request every 5 s, with room for slow answers.
const MIN_SEARCHES = Math.floor((SEARCHERS * PEAK_SECONDS) / 5);
const MIN_PURCHASES = Math.floor((BUYERS * PEAK_SECONDS) / 5);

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

/** One tourist per user, plus one: the back office also takes a user number. */
export function setup() {
  return prepare(TOURISTS + 1, VEHICLES);
}

/** One ride, marked as phase:hold or phase:ramp (see thresholds). */
export function ride(data) {
  const seconds = secondsIntoScenario();
  const holding = seconds >= RAMP_SECONDS && seconds < RAMP_SECONDS + HOLD_SECONDS;
  tagRequests("phase", holding ? "hold" : "ramp");
  rideOnce(data);
}
