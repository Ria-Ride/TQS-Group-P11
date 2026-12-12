/*
 * Soak test (KAN-2276, T10): the reference load of 50 tourists for a long time (SOAK_MINUTES, 30
 * by default), while telemetry arrives at 100 readings/s (soak-scenario.yml), ten times the rate of
 * SLO2. A slow leak (memory, database connections, a table that grows) shows up only over time, as
 * answers that get slower or errors that start late.
 *
 * The SLOs must hold over the whole run. The first and the last WINDOW_MINUTES are also measured on
 * their own (phase:early, phase:late), so the summary shows whether the end is slower than the
 * start. sample-stack.sh records the memory of the containers and the database connections
 * meanwhile. How to run it and read it: README.md.
 */
import { LAG_MEASURED, prepare, rideOnce, secondsIntoScenario, tagRequests } from "./lib/flow.js";

export { watchDashboards } from "./lib/flow.js";

const TOURISTS = 50;
const LATENCY_SLO = "p(95)<500";
const ERROR_SLO = "rate<0.01";
const LAG_SLO = "max<5000";

// Must match soak-scenario.yml.
const VEHICLES = 100;

const RAMP_SECONDS = 30;
const HOLD_SECONDS = Number(__ENV.SOAK_MINUTES || 30) * 60;
const WINDOW_SECONDS = Number(__ENV.WINDOW_MINUTES || 5) * 60;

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
        { duration: "10s", target: 0 },
      ],
    },
    back_office: {
      executor: "constant-vus",
      exec: "watchDashboards",
      vus: 1,
      startTime: `${RAMP_SECONDS}s`,
      duration: `${HOLD_SECONDS}s`,
      tags: { soak: "yes" },
    },
  },
  thresholds: {
    // Over the whole hold: phase early, hold and late together.
    "http_req_duration{name:POST /bookings,soak:yes}": [LATENCY_SLO],
    "http_req_failed{soak:yes}": [ERROR_SLO],
    "checks{soak:yes}": ["rate>0.99"],
    telemetry_lag_p95: [LAG_SLO],
    [`checks{check:${LAG_MEASURED}}`]: ["rate==1"],
    // The start and the end, side by side. Each must meet SLO1 too.
    "http_req_duration{phase:early,name:POST /bookings}": [LATENCY_SLO],
    "http_req_duration{phase:late,name:POST /bookings}": [LATENCY_SLO],
    "http_req_failed{phase:early}": [],
    "http_req_failed{phase:late}": [],
  },
};

/** One tourist per user, plus one for the back office. */
export function setup() {
  return prepare(TOURISTS + 1, VEHICLES);
}

/**
 * One ride, tagged with its part of the run. soak:yes marks the whole hold, so the SLOs are judged
 * without the ramp; phase says if it is the first or the last window.
 */
export function ride(data) {
  const seconds = secondsIntoScenario() - RAMP_SECONDS;
  const holding = seconds >= 0 && seconds < HOLD_SECONDS;
  tagRequests("soak", holding ? "yes" : "no");
  tagRequests("phase", phaseAt(seconds, holding));
  rideOnce(data);
}

function phaseAt(seconds, holding) {
  if (!holding) {
    return "ramp";
  }
  if (seconds < WINDOW_SECONDS) {
    return "early";
  }
  return seconds >= HOLD_SECONDS - WINDOW_SECONDS ? "late" : "hold";
}
