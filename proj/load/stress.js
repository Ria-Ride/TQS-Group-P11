/*
 * Stress test (KAN-2276, T10): more and more rides per second, in steps, to find where the platform
 * stops meeting SLO1. A ride is the tourists' flow without pauses: search, start, end. k6 starts
 * rides at a fixed rate whatever the answers take (an open model), so the step is a number of rides
 * per second, and a platform that slows down shows it as slower answers, errors, or rides k6 could
 * not start in time (dropped_iterations).
 *
 * Why not more users with the pauses of the load test: a first run reached 300 users, about 74
 * bookings/s, with p95 under 20 ms, and many more users need more memory than a laptop has. Why not
 * users without pauses: they send as fast as the platform answers, k6 then keeps millions of
 * timings in memory and runs out of it.
 *
 * Each step first ramps up, then holds its rate for STEP_SECONDS; only the hold counts, and its
 * requests are tagged with the step (stage:10, stage:25, ...). The run fails only if the first,
 * smallest step misses SLO1 or has errors: then something is wrong at any load. The other steps are
 * expected to break at some point: that point is what this test is for. README.md: how to run it and
 * read it.
 */
import { prepare, rideOnce, secondsIntoScenario, tagRequests } from "./lib/flow.js";

export { watchDashboards } from "./lib/flow.js";

const LATENCY_SLO = "p(95)<500";
const ERROR_SLO = "rate<0.01";

// Rides started per second, per step.
const STEPS = (__ENV.STRESS_STEPS || "10,25,50,100,200,400").split(",").map(Number);
const RAMP_STEP_SECONDS = 20;
const STEP_SECONDS = Number(__ENV.STEP_SECONDS || 60);

// Rides at the same time, at most: each needs a tourist and a vehicle of their own. At 400 rides/s,
// 200 are enough while a ride takes under half a second; when rides get slower than that, k6 drops
// the rides it has no tourist for, and the summary counts them.
const MAX_RIDERS = 200;
// Must match stress-scenario.yml. Some vehicles start with too little battery to be booked, so
// the fleet is larger than MAX_RIDERS.
const VEHICLES = 300;

const stages = STEPS.flatMap((rate) => [
  { duration: `${RAMP_STEP_SECONDS}s`, target: rate },
  { duration: `${STEP_SECONDS}s`, target: rate },
]);
const totalSeconds = STEPS.length * (RAMP_STEP_SECONDS + STEP_SECONDS);

/** One line per step in the summary, so the steps can be compared side by side. */
function perStep() {
  const shown = {};
  for (const rate of STEPS.slice(1)) {
    shown[`http_req_duration{stage:${rate},name:POST /bookings}`] = [];
    shown[`http_reqs{stage:${rate},name:POST /bookings}`] = [];
    shown[`http_req_failed{stage:${rate}}`] = [];
  }
  return shown;
}

const first = STEPS[0];

export const options = {
  setupTimeout: "10m",
  scenarios: {
    rides: {
      executor: "ramping-arrival-rate",
      exec: "ride",
      startRate: 0,
      timeUnit: "1s",
      preAllocatedVUs: MAX_RIDERS,
      maxVUs: MAX_RIDERS,
      stages: [...stages, { duration: "10s", target: 0 }],
    },
    // The back office stays open, with its pauses, so the telemetry lag is also seen under stress.
    back_office: {
      executor: "constant-vus",
      exec: "watchDashboards",
      vus: 1,
      duration: `${totalSeconds}s`,
    },
  },
  thresholds: {
    [`http_req_duration{stage:${first},name:POST /bookings}`]: [LATENCY_SLO],
    [`http_reqs{stage:${first},name:POST /bookings}`]: ["count>0"],
    [`http_req_failed{stage:${first}}`]: [ERROR_SLO],
    [`checks{stage:${first}}`]: ["rate>0.99"],
    ...perStep(),
    // No limit: rides k6 could not start for lack of a free tourist, and the lag, for the record.
    dropped_iterations: [],
    telemetry_lag_p95: [],
  },
};

/** One tourist per possible rider, plus one for the back office. */
export function setup() {
  return prepare(MAX_RIDERS + 1, VEHICLES);
}

/** One ride without pauses, tagged with the step it falls in, or "ramp" between steps. */
export function ride(data) {
  tagRequests("stage", stageAt(secondsIntoScenario()));
  rideOnce(data, false);
}

function stageAt(seconds) {
  let stepStart = 0;
  for (const rate of STEPS) {
    const holdStart = stepStart + RAMP_STEP_SECONDS;
    const holdEnd = holdStart + STEP_SECONDS;
    if (seconds >= holdStart && seconds < holdEnd) {
      return String(rate);
    }
    stepStart = holdEnd;
  }
  return "ramp";
}
