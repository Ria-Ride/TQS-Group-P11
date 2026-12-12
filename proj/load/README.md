# Load test (k6)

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

In GitHub: Actions, Extended tests, Run workflow. It is not run on every push, because shared runners
are slow and noisy.

## Read the result

k6 prints each limit with ✓ or ✗ and exits with 99 when one is missed. `results/report.html` has the
charts and `results/summary.json` the numbers; in GitHub they are the `load-report` artifact of the
run. A missed limit needs an explanation or a follow-up issue in Jira.

## Files

- `booking-flow.js`: the test. It registers its own hub, vehicles and tourists before the load.
- `scenario.yml`: the simulated fleet, one hub and 100 vehicles.
- `compose.yml`: adds k6 and that fleet to the normal stack.
