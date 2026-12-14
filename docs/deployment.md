# Deployment

Continuous delivery of `main` to the deployment VM (KAN-730, D4), through a staging environment
to production (KAN-2277, D5). A merge to `main` that passes CI reaches **staging** with no manual
step. **Production** gets the exact same images only after a reviewer approves the promotion, and
only when they passed the smoke check on staging.

## Environments

Both run on the same VM, each as a Docker Compose project of its own: their own containers,
network, database volume, MQTT broker and simulator.

| | Staging | Production |
| --- | --- | --- |
| Compose project | `riaride-staging` | `riaride-prod` |
| Web app | http://deti-tqs-01.ua.pt:8081 | http://deti-tqs-01.ua.pt |
| Grafana (D6) | http://deti-tqs-01.ua.pt:3001 | http://deti-tqs-01.ua.pt:3000 |
| Reaches it | every merge to `main` that passes CI, automatically | the same image tag, after approval |
| Database | emptied on every deploy, then seeded again | kept across deploys |
| Secrets | GitHub environment `staging` | GitHub environment `production` |
| Used by | the team, the extended tests | the teaching staff, the demo |

Both are reachable only from the UA network or the UA VPN.

## How it works

1. The **CI** workflow passes on a push to `main`.
2. The **Deploy** workflow (`.github/workflows/deploy.yml`) starts:
   - `images` builds the backend, frontend, payment-gateway, broker, prometheus and grafana images
     and pushes them to GHCR as `ghcr.io/<owner>/ria-ride-<service>:<commit SHA>`. Images are never tagged `latest`,
     so each environment names the exact build it runs.
   - `staging` deploys that tag to staging, checks it with `deploy/smoke.sh` and creates the demo
     accounts (`deploy/seed-demo-users.sh`).
   - `production` waits for a reviewer of the GitHub environment `production` to approve, then
     does the same with the **same tag** on production. When staging failed, it does not start.
   - `notify` opens an issue when a job failed (a rejected promotion counts as failed too).
3. Both deploy jobs run `.github/workflows/deploy-environment.yml` on the VM's own GitHub runner.
   The VM is reachable only from the UA network (or the UA VPN), so GitHub cannot connect to it;
   the runner connects out instead. The job writes the environment's secrets to a temporary env
   file (`deploy/write-env.sh`, mode 600), runs `deploy/deploy.sh` (pull the images,
   `docker compose up -d --wait`; on staging, `down --volumes` first), and deletes the file at the
   end. The running containers keep the values they started with.
4. `docker-compose.deploy.yml` replaces the local builds of `docker-compose.yml` with the pushed
   images, so the running stack is exactly the build that passed CI.

The run page shows which tag each job deployed (job name `Deploy <SHA>`), so it is visible that
production runs what passed on staging. Each GitHub environment also lists its deployments
(repository page, Environments).

The smoke check fails the job when the web page does not answer 200, or when
`/api/actuator/health` (the backend, through the proxy) is not `UP`, after two minutes of trying.
It also fails when `/api/actuator/prometheus` answers through the proxy (the metrics must not be
public), when Grafana does not answer, or when a viewer without an account can save a dashboard.

## Observability (D6)

Each environment has its own Prometheus and Grafana (KAN-2269), in the same Compose project.

- **Metrics.** The backend's actuator listens on port 8081, which only the Compose network reaches;
  nginx forwards the API port (8080) and never 8081, and Spring Security also refuses
  `/actuator/prometheus` on 8080. `/actuator/health` stays on 8080 for the health checks.
- **Prometheus** (`proj/prometheus`) scrapes `backend:8081/actuator/prometheus` every 15 s, keeps
  15 days (at most 1 GB) and evaluates the alert rules of `rules/slo-alerts.yml`, one per SLO, plus
  one for a backend it cannot scrape. Its UI is not published. CI runs the rules' unit tests
  (`promtool test rules`), as in the `observability` job of `ci.yml`.
- **Grafana** (`proj/grafana`) has two dashboards in the folder *Ria Ride*: **SLOs** (the home
  page: p95 of `POST /bookings` and of the API, error rate, telemetry lag, each with its target as
  a red line, and the alerts firing or pending) and **Service** (requests per endpoint, readings per
  second, JVM heap, database pool). Anyone who reaches the port sees them as a viewer, with no
  account; nothing can be changed without the admin login (`admin` and `GRAFANA_ADMIN_PASSWORD`).
  Dashboards are files: change the JSON in `proj/grafana/dashboards`, not the UI.
- **Alerts** have no Alertmanager: they show in the SLOs dashboard and nobody is notified outside
  it.

Memory: Prometheus and Grafana are limited to 256 MiB each per environment. Measure the VM after the
first deploy (`sudo docker stats --no-stream`) and record it under Capacity below.

To see an alert fire, run the k6 test against a local stack with a longer hold
(`HOLD_SECONDS=300`, see `proj/load/README.md`) and watch the SLOs dashboard at
http://localhost:3000: a breach must last 3 minutes before the alert fires.

Data (the same in both environments): the migrations create the pass types, the partner hotel and demo stay codes; the backend
registers the simulator's 20 vehicles and hubs on start (`APP_DEMO_SEED_FLEET`); the admin comes
from `ADMIN_EMAIL` and `ADMIN_PASSWORD`; `deploy/seed-demo-users.sh` adds the four personas of the
Product Specs, at `*@demo.example`: Rui Carvalho (operator), Inês Duarte (field technician), Helena
Sousa (client manager) and Martha Keller (tourist). All of it is synthetic. There is no real
personal data.

The personas also work on their own (KAN-2351, `APP_DEMO_ACTIVITY_ENABLED`, set only in
`docker-compose.deploy.yml`), so the fleet does not end stuck in maintenance:

| Persona | Every | Does |
| --- | --- | --- |
| Rui | 5 min | Assigns the new tickets to Inês, nearest deadline first |
| Inês | 1 min | Starts her tickets and closes each one 10 to 40 min later; closing the last ticket of a vehicle sends `repair` to the simulator (contract 1.1.0) |
| Martha | 1 min | Rides a vehicle for 5 to 20 min to another hub, 15 min after her last ride, buying a pass when she needs one |
| Helena | 15 min | Reads the KPIs of the last 7 days (logged); changes nothing |

The times are `app.demo.activity.*` properties. Their accounts come from the script, so they only
work when `DEMO_USERS_PASSWORD` is set.

## The VM (`deti-tqs-01`)

| Item | Value |
| --- | --- |
| Access | `ssh <user>@deti-tqs-01.ua.pt`, only from the UA network or the UA VPN |
| System | Ubuntu 24.04, Docker Engine and Docker Compose from Docker's apt repository |
| Runner user | `gha-runner` (system user, member of the `docker` group), home `/opt/actions-runner` |
| Secrets | GitHub environments `staging` and `production`, never on disk outside a deploy, never in git |
| Stacks | Compose projects `riaride-staging` (port 8081) and `riaride-prod` (port 80) |

Capacity, measured on 2026-12-08 with one idle stack: 2 CPUs, 3.7 GiB of memory (2.2 GiB
available) plus 1 GiB of swap, 51 GB of 63 GB of disk free. One stack uses about 680 MiB (backend
350 MiB, payment gateway 135 MiB, simulator 130 MiB, database 60 MiB, broker and frontend under
5 MiB each), so two stacks need about 1.4 GiB and leave about 0.8 GiB. That is enough for staging
and production, but not much more: Prometheus and Grafana (D6), or tests run on the VM, must be
measured before they are added. Old images take disk space; `sudo docker image prune -a` removes
those no container uses. ufw is inactive, so ports 80 and 8081 are open to the UA network.

To look at a stack on the VM: `sudo docker compose -p riaride-prod ps`, or
`sudo docker compose -p riaride-staging logs backend`.

## One-time setup of the GitHub environments

A member with admin rights does this once, in Settings, Environments.

1. Create `staging` and `production`. For both, under "Deployment branches and tags", allow only
   `main`.
2. In `production`, tick "Required reviewers" and add the members who may approve a promotion.
3. Add these secrets to **each** environment, with different values in each:

   | Secret | Value |
   | --- | --- |
   | `POSTGRES_PASSWORD` | database password, e.g. `openssl rand -hex 24` |
   | `APP_JWT_SECRET` | token signing key, e.g. `openssl rand -base64 48` |
   | `ADMIN_EMAIL`, `ADMIN_PASSWORD` | the platform admin account |
   | `DEMO_USERS_PASSWORD` | password of the demo accounts (optional; without it there are none) |
   | `GRAFANA_ADMIN_PASSWORD` | Grafana's admin password (D6); viewers need none |

   A value must not contain a single quote or a line break (`deploy/write-env.sh` refuses it).
   The database password is set when a database is first created: changing it later in
   `production` needs the database's password changed too, or a new volume.

## One-time setup of the runner

Members of the `Ria-Ride` organisation with admin rights do this once.

1. In the repository: Settings, Actions, Runners, New self-hosted runner (Linux x64). Copy the
   download commands and the registration token (valid for one hour; treat it as a secret).
2. On the VM, as the runner user (`sudo -iu gha-runner`), in `/opt/actions-runner`: run the download
   commands, then
   `./config.sh --url https://github.com/<owner>/<repo> --token <token> --labels deti-tqs-01 --unattended`
3. Install it as a service, so it starts with the VM: `sudo ./svc.sh install gha-runner`, then
   `sudo ./svc.sh start`.

### Why a runner on a public repository is safe enough here

GitHub warns against self-hosted runners on public repositories, because a pull request from a
fork could run its own code on the VM. Here:

- Only the `staging` and `production` jobs use the runner, and the Deploy workflow starts only from a finished CI run
  of a **push to `main` of this repository** (`workflow_run` with `event == push`, the same
  repository, `head_branch == main`), or a manual run on `main`. Pull requests never reach it.
- Set Settings, Actions, General, "Fork pull request workflows" to **Require approval for all
  outside collaborators**, so that no workflow of a fork runs without a member's approval.
- The runner user is not an administrator. It is in the `docker` group, which is equivalent to root
  on this VM, so keep the VM free of anything that is not part of this project.

## Rolling back

Promote the previous image tag: Actions, Deploy, "Run workflow" on `main`, with `image-tag` set to
the full SHA of the last good commit (the job name of its earlier run shows it). The build is
skipped; those images go to staging, are checked, and reach production after the approval, as
usual. Then revert or fix the change on `main`, so the next merge does not bring the problem back.

A rollback across a database migration is a risk: the older backend meets a schema that a newer
migration changed. Flyway ignores the newer migrations it does not know, but the older code may
not work with the changed tables. Check the migrations between both commits first.

## Migrating from the single stack of KAN-730 (once)

Before KAN-2277 the VM ran one Compose project, `ria-ride`, on port 80, with its secrets in
`/opt/ria-ride/.env`. After the GitHub environments exist (above), on the VM:

1. Merge to `main`. Staging starts on port 8081, next to the old stack, with no conflict.
2. While the promotion waits for approval, stop the old stack so production can take port 80:
   `sudo docker compose -p ria-ride down` (its volume stays, in case something is needed from it).
   The application is offline only until the promotion finishes.
3. Approve the promotion.
4. When production works, delete the old volume and secrets file:
   `sudo docker volume rm ria-ride_db-data` and `sudo rm /opt/ria-ride/.env`.

