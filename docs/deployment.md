# Deployment

Continuous delivery of `main` to the deployment VM (KAN-730, D4). A merge to `main` that passes CI
builds the images, deploys them and checks the result, with no manual step.

## How it works

1. The **CI** workflow passes on a push to `main`.
2. The **Deploy** workflow (`.github/workflows/deploy.yml`) starts:
   - `images` builds the backend, frontend and payment-gateway images and pushes them to GHCR as
     `ghcr.io/<owner>/ria-ride-<service>:<commit SHA>`.
   - `deploy` runs on the VM's own GitHub runner. The VM is reachable only from the UA network
     (or the UA VPN), so GitHub cannot connect to it; the runner connects out instead. It runs
     `deploy/deploy.sh` (pull the images, `docker compose up -d --wait`), then
     `deploy/smoke.sh`, then `deploy/seed-demo-users.sh`.
   - `notify` opens an issue when a job failed.
3. `docker-compose.deploy.yml` replaces the local builds of `docker-compose.yml` with the pushed
   images, so the running stack is exactly the build that passed CI.

The smoke check fails the job when the web page does not answer 200, or when
`/api/actuator/health` (the backend, through the proxy) is not `UP`, after two minutes of trying.

Data: the migrations create the pass types, the partner hotel and demo stay codes; the backend
registers the simulator's 20 vehicles and hubs on start (`APP_DEMO_SEED_FLEET`); the admin comes
from `ADMIN_EMAIL` and `ADMIN_PASSWORD`; `deploy/seed-demo-users.sh` adds one demo account for each
other role (operator, field technician, client manager, tourist), at `*@demo.example`. All of it is
synthetic. There is no real personal data.

## The VM (`deti-tqs-01`)

| Item | Value |
| --- | --- |
| Access | `ssh <user>@deti-tqs-01.ua.pt`, only from the UA network or the UA VPN |
| System | Ubuntu 24.04, Docker Engine and Docker Compose from Docker's apt repository |
| Runner user | `gha-runner` (system user, member of the `docker` group), home `/opt/actions-runner` |
| Secrets | `/opt/ria-ride/.env`, mode 600, owner `gha-runner`. Never in git |
| Stack | Compose project `ria-ride`; the web app is published on `FRONTEND_PORT` (80) |

`/opt/ria-ride/.env` has the variables of `.env.example`, plus `DEMO_USERS_PASSWORD`. Write plain
`KEY=value` lines (quote a value that has a space, and avoid `$`): Docker Compose and the shell
both read the file. To read a value: `sudo grep ADMIN_PASSWORD /opt/ria-ride/.env`.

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

- Only the `deploy` job uses the runner, and the Deploy workflow starts only from a finished CI run
  of a **push to `main` of this repository** (`workflow_run` with `event == push`, the same
  repository, `head_branch == main`), or a manual run on `main`. Pull requests never reach it.
- Set Settings, Actions, General, "Fork pull request workflows" to **Require approval for all
  outside collaborators**, so that no workflow of a fork runs without a member's approval.
- The runner user is not an administrator. It is in the `docker` group, which is equivalent to root
  on this VM, so keep the VM free of anything that is not part of this project.

## Rolling back

Revert the change on `main`: the pipeline then deploys the reverted version. In an emergency, on
the VM, from a checkout of an earlier commit:
`IMAGE_OWNER=<owner> IMAGE_TAG=<earlier SHA> ENV_FILE=/opt/ria-ride/.env deploy/deploy.sh`.
