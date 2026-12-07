# SQA tools (draft)

Tools chosen for the project's software quality assurance, and why. It feeds sections 3.3 (static analysis and quality gates), 5.1 and 5.2 of the QA Manual. Status: **adopted** means configured in the repository; **planned** means chosen, to be configured when the related story starts.

## Choices

| Area | Tool | Status | Why |
|------|------|--------|-----|
| Static analysis and dashboard | SonarCloud | adopted | The guidelines require a dashboard with a blocking quality gate (Q1, Q2). Hosted, so there is no server to run; analyses pull requests and `main`; free for public repositories |
| Code coverage | JaCoCo | adopted | Standard for Maven; one report covers unit and integration tests and feeds SonarCloud. A Maven check also fails the build below 90 % line and branch coverage of `domain` and `application` |
| Mutation testing | PIT (with the JUnit 5 plugin) | adopted | Coverage shows which lines ran, not whether the tests would notice a bug. PIT changes the code and checks that a test fails. It also exposes tautological tests. Slow, so it runs on request and on pull requests, with a minimum mutation score of 80 % on `domain` |
| Architecture tests | ArchUnit | adopted | Turns the hexagonal rules (domain knows no framework or adapter, modules form no cycles, application knows no adapter) into tests that fail the build when broken |
| Code formatting | Spotless with google-java-format | adopted | One style (Google Java Style) applied by a tool, so reviews are not about formatting. `spotless:check` runs in `verify` |
| Unit and integration tests | JUnit 5, AssertJ, Mockito (Spring Boot test starter), Surefire and Failsafe | adopted | Unit tests (`*Test`) and integration tests (`*IT`) run in separate Maven phases (T2, T3) |
| Integration with real services | Testcontainers | planned | Real PostgreSQL, MQTT broker and simulated payment gateway in tests (T3). Added with the first persistence story |
| Acceptance tests (BDD) | Cucumber | planned | Gherkin scenarios for core stories, tagged with business rule IDs (T1) |
| Test management | Jira with Xray | adopted | Required (PM5): tests linked to stories, CI results imported. Each feature carries its story as `@REQ_KAN-xx` and each scenario its Xray Test as `@TEST_KAN-xx`. CI imports the Cucumber and JUnit results on `main` and on manual runs (`scripts/xray-import.sh`) |
| Load testing | k6 | adopted | Thresholds on the critical flow (search, start, end a ride) with 50 concurrent tourists and simulated telemetry, checked against the SLOs (T5). Run on request, locally or by the Extended tests workflow, which keeps the report as an artifact. See `proj/load/README.md` |
| End-to-end tests | Playwright for Java, JUnit 5 | adopted | Core journeys through the real web UI (T4): scenarios S1, S3, S4, S5, plus US05 and US16. Java, the language the team learned Playwright in. A Maven module of its own (`proj/e2e`), run by the Extended tests workflow on `main` and on request, never on every build; the report and traces are kept as an artifact of every run |
| Dependency vulnerabilities | Dependabot and Dependency Review | adopted | Zero setup on GitHub (Q3). Dependency Review blocks pull requests that add a high or critical vulnerability; Dependabot alerts on `main` and proposes updates of Maven, npm, GitHub Actions and Docker base images |
| Container image scanning | Trivy | adopted | Q6. Scans our images before they can be pushed, the third-party images pinned in Compose, and the Dockerfiles' configuration; fails on fixable CRITICAL/HIGH; findings in the GitHub Security tab (SARIF). One reusable action, also used by the delivery pipeline. Pinned by commit SHA after the March 2026 compromise of the action's tags |
| Dynamic security testing (DAST) | ZAP | adopted | Q6. Tests the running stack from outside: passive scan of the web UI and active, authenticated scan of the API from its OpenAPI description; fails on High risk alerts. Finds what static tools cannot: missing security headers, server errors on hostile input, wrong error formats |

Not adopted for now: SpotBugs (SonarCloud already reports the same bug patterns, so it would add a plugin and build time without new findings), accessibility checks (axe or Lighthouse, valued practice).

## Quality gate

SonarCloud judges every pull request from this repository and every push to `main`. Dashboard: [SonarCloud project overview](https://sonarcloud.io/project/overview?id=Ad-Qualquer-Coisa_TQS-Group-P11). The README shows the gate and coverage of `main` as badges.

The project uses a custom gate:

| Scope | Condition |
|-------|-----------|
| New code | rating A for reliability (no new bugs), security (no new vulnerabilities) and maintainability (technical debt of new code at most 5 % of its development cost); coverage at least 80 %; duplicated lines at most 3 %; security hotspots 100 % reviewed |
| Overall | coverage at least 80 %; duplicated lines at most 3 %; security hotspots 100 % reviewed; ratings A for reliability, security and maintainability |

"New code" in a pull request is what the pull request changes; on `main` it is what changed since the previous analysis. The JaCoCo check in Maven (90 % on `domain` and `application`) is a second, stricter coverage gate that fails `verify` itself.

How the gate blocks a merge:

1. The CI `backend` job runs `./mvnw verify` (tests and JaCoCo report), then `./mvnw sonar:sonar -Dsonar.qualitygate.wait=true`. That step waits for SonarCloud's verdict and fails when the gate fails.
2. The `protect-main` ruleset requires the `backend`, `frontend`, `dependency-review` and `container-scan` checks to pass before a pull request can be merged, so a failed gate or a fixable CRITICAL/HIGH image vulnerability blocks the merge.
3. When the gate has to run but `SONAR_TOKEN` is missing, the job fails instead of skipping the analysis, so the gate cannot be switched off by losing the secret. Dependabot pull requests read the token from the Dependabot secrets, so both secrets must hold it. Pull requests from forks get no secrets: they skip the analysis with a notice and are judged again on `main` after the merge.

Failure notifications: GitHub e-mails the person who triggered a failed run (the pusher, or whoever merged into `main`). Each member enables it under GitHub *Settings → Notifications → Actions* ("Only notify for failed workflows"). SonarCloud also posts the gate result on each pull request.

Not covered yet:

- **Frontend analysis.** SonarCloud analyses only the backend (the Maven scanner sees `proj/backend`). CI already runs the frontend's `test:coverage` script once it exists. Planned: one SonarCloud project for both parts, with the generic scanner (`SonarSource/sonarqube-scan-action`) run from the repository root in place of the Maven scanner, reading the JaCoCo and the Vitest (lcov) reports.
- **E2E and load tests** are in `.github/workflows/extended-tests.yml`, outside the gate: Playwright for Java (`proj/e2e`) on `main` and manual runs, against a fresh stack with the single-hub simulator scenario, k6 (`proj/load`) on manual runs, against a fresh stack with a fleet of its own.
- **DAST** (`.github/workflows/dast.yml`) is outside the gate too: it needs the whole stack, so it runs on `main`, weekly, on request and on pull requests that change the DAST setup or `nginx.conf`.

## Running the tools

```bash
cd proj/backend
./mvnw verify                  # unit tests, integration tests, JaCoCo report and check, Spotless check
./mvnw spotless:apply          # fix formatting
./mvnw verify -Pmutation       # also run mutation testing (target/pit-reports/index.html)
```

The JaCoCo report is `target/site/jacoco/index.html`. In CI, `verify` runs on every push and pull request, mutation testing on pull requests, and the SonarCloud analysis on pull requests from this repository and on `main`. The E2E, load and DAST jobs start the whole stack with Docker Compose and a throwaway `.env` made by `scripts/ci-env.sh`. Container scanning and DAST are described in the README (section *Container image scanning and DAST*).