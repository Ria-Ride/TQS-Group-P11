# Load, stress and soak tests (k6)

Three tests of the same critical flow. The **load test** checks the SLOs; the **stress test** and
the **soak test** (T10, KAN-2276) look beyond them: how much load breaks the platform, and whether
it stays healthy over time.

## Load test

Checks the SLOs on the critical flow (T5, KAN-753). 50 tourists at the same time search a vehicle,
start a ride and end it, with pauses of 1 to 3 s, while the simulator sends 20 readings/s. Then,
one after the other, 100 users search vehicles for 60 s and 20 users buy passes for 60 s (KAN-2391),
also with pauses of 1 to 3 s. The run fails when a limit is missed.

| SLO | Limit in `booking-flow.js` |
| --- | --- |
| SLO1, booking is fast with 50 concurrent users | p95 of `POST /bookings` under 500 ms |
| Error rate | under 1 % of requests |
| SLO2, telemetry is processed promptly at 10 readings/s | p95 lag measured by the backend (`GET /kpis/technical`) under 5 s |
| SLO3, search is fast with 100 concurrent users | p95 of `GET /hubs/{id}/vehicles` in the search phase under 300 ms |
| SLO4, pass purchase is fast with 20 concurrent users | p95 of `POST /passes` in the purchase phase under 1 s |

`GET /fleet/overview` and `GET /kpis` are also held to 500 ms, because they count in memory. Only the
3 minutes with all 50 tourists are judged, not the 30 s in which they arrive. The error rate also
covers the search and purchase phases. Each phase must also send a minimum number of requests, so a
run in which the load was not really applied cannot pass.

SLO3 asks for 100 users, twice the reference load of 50 tourists (Product Spec 4.2): it is a peak
test. Each phase runs alone, so each SLO is measured with the load it names.

## Run it

You need only Docker. From the repository root, in Bash (Git Bash on Windows):

```bash
scripts/ci-env.sh   # only if you have no .env; otherwise set ADMIN_EMAIL and ADMIN_PASSWORD in it
docker compose -f docker-compose.yml -f proj/load/compose.yml run --build --rm k6
docker compose -f docker-compose.yml -f proj/load/compose.yml down --volumes
```

It uses its own containers and database (`ria-ride-load`), so your development stack is not touched.
Always finish with the last command: the backend's lag covers the last 5 minutes, so a second run on
the same stack would still count the first one. `HOLD_SECONDS=20 PEAK_SECONDS=10` before the second
command gives a quick try-out; use the defaults for results.

In GitHub it runs every night (Extended tests, 03:00 UTC), and on demand: Actions, Extended tests,
Run workflow, test `load`. It is not run on every push: shared runners are slow and noisy, and a run
takes about 8 minutes.

## Read the result

k6 prints each limit with ✓ or ✗ and exits with 99 when one is missed. `results/report.html` has the
charts and `results/summary.json` the numbers; in GitHub they are the `load-report` artifact of the
run. A missed limit needs an explanation or a follow-up issue in Jira.

## Stress test

Where does the platform stop meeting SLO1? `stress.js` starts **rides at a fixed rate**, in steps of
10, 25, 50, 100, 200 and 400 rides per second. A ride is the tourists' flow without pauses: search,
start, end. k6 keeps the rate whatever the answers take, so a platform that cannot keep up shows it
as slower answers, errors, or rides k6 could not start for lack of a free tourist
(`dropped_iterations`; up to 200 rides run at the same time). Each step ramps up for 20 s, then holds
for 60 s; only the hold counts. A fleet of 300 vehicles (`stress-scenario.yml`) gives every rider a
vehicle of their own, and the telemetry grows with it, to 60 readings/s.

Two other designs were tried first. With the pauses of the load test, 300 users made only about 74
bookings/s, with p95 under 20 ms and no errors, and many more users need more memory than a laptop
has. With users who do not pause, the requests come as fast as the platform answers, and k6, which
keeps every timing in memory, ran the machine out of memory within 4 minutes.

The run fails only if the first step misses SLO1 or has errors: then something is wrong at any
load. The higher steps are expected to break: the **breaking point** is the first step whose p95 of
`POST /bookings` passes 500 ms, whose error rate passes 1 %, or that drops rides. The summary shows
each step on its own line (`stage:25`, `stage:50`, ...); the bookings per second of a step are its
`http_reqs` count divided by 60. `results/stack.csv` (see the soak test) shows where the CPU went.

```bash
LOAD_SCRIPT=stress.js LOAD_SCENARIO=stress-scenario.yml \
  docker compose -f docker-compose.yml -f proj/load/compose.yml run --build --rm k6
```

`STRESS_STEPS` (rides per second, e.g. `10,100,800`) and `STEP_SECONDS` change the steps. The run
needs a few GB of memory for k6 alone at the higher steps: on a shared laptop, prefer GitHub. A laptop
is likely to break before a server: say where the run was made when you quote its breaking point.

## Soak test

Does the platform stay healthy over time? `soak.js` holds the reference load of 50 tourists for 30
minutes while the simulator sends 100 readings/s (`soak-scenario.yml`), ten times the rate of SLO2.
A slow leak (memory, database connections, a table that grows) shows up only over time.

The run fails when SLO1, SLO2, the error limit or the checks are missed over the whole hold. The
first and the last 5 minutes are also measured on their own (`phase:early` and `phase:late`): a
late p95 clearly above the early one means the platform slows down over time, even if both are
under the SLO.

```bash
proj/load/sample-stack.sh &   # memory, CPU and database connections, once a minute
LOAD_SCRIPT=soak.js LOAD_SCENARIO=soak-scenario.yml \
  docker compose -f docker-compose.yml -f proj/load/compose.yml run --build --rm k6
```

`results/stack.csv` then has one line per minute. Memory that only goes up, or database connections
that keep growing, point to a leak, even when every limit passed. `SOAK_MINUTES` and
`WINDOW_MINUTES` change the length of the run and of the two windows.

In GitHub: Actions, Extended tests, Run workflow, test `stress` or `soak`. The artifact is
`stress-report` or `soak-report`, with `stack.csv` in it. Finish every local run with the
`down --volumes` command above.

## Files

- `booking-flow.js`, `stress.js`, `soak.js`: the three tests. Each registers its own hub, vehicles
  and tourists before the load.
- `lib/flow.js`: what the three share: the set-up, the tourists' ride, the back office.
- `scenario.yml`, `stress-scenario.yml`, `soak-scenario.yml`: the simulated fleet of each test.
- `compose.yml`: adds k6 and the fleet to the normal stack. `LOAD_SCRIPT` and `LOAD_SCENARIO` pick
  the test.
- `sample-stack.sh`: records the memory of the containers and the database connections.
