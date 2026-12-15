#!/usr/bin/env bash
# Sends tests and test results to Xray Cloud (REST API v2), so Jira shows which tests cover each
# story and how the last run went (PM5). Used by CI and by hand.
#
# Usage:
#   scripts/xray-import.sh features <dir>   create or update the Xray Tests from the .feature files
#   scripts/xray-import.sh results <dir>    import the results of a Maven build (<dir> = target/)
#
# Environment:
#   XRAY_CLIENT_ID, XRAY_CLIENT_SECRET  API key from Xray global settings (required, never printed)
#   XRAY_PROJECT_KEY                    Jira project key (default KAN)
#   XRAY_TEST_PLAN_KEY                  Test Plan that the executions are added to (optional)
#   XRAY_EXECUTION_SUMMARY              title of the Test Execution issues (optional)
#   XRAY_JUNIT_LABEL                    what the JUnit tests are, added to that title
#                                       (default "unit and integration"; "E2E" for proj/e2e)
#
# Each "results" run creates up to two Test Executions: one for the Cucumber scenarios and one
# for the JUnit unit and integration tests. RunCucumberIT is left out of the JUnit import,
# otherwise every scenario would be imported twice.
set -euo pipefail

readonly XRAY_API="https://xray.cloud.getxray.app/api/v2"
readonly CUCUMBER_SUITE="RunCucumberIT"

project_key="${XRAY_PROJECT_KEY:-KAN}"
test_plan_key="${XRAY_TEST_PLAN_KEY:-}"
summary="${XRAY_EXECUTION_SUMMARY:-Manual import}"
junit_label="${XRAY_JUNIT_LABEL:-unit and integration}"
tmp=""

usage() {
  sed -n '5,7p' "$0" >&2
  exit 2
}

# Exchanges the API key for a token (valid 24 h). The credentials go through stdin, not the
# command line, so other processes on the machine cannot read them.
authenticate() {
  : "${XRAY_CLIENT_ID:?XRAY_CLIENT_ID is not set}"
  : "${XRAY_CLIENT_SECRET:?XRAY_CLIENT_SECRET is not set}"
  printf '{"client_id":"%s","client_secret":"%s"}' "$XRAY_CLIENT_ID" "$XRAY_CLIENT_SECRET" |
    curl -sS --fail-with-body -H "Content-Type: application/json" --data @- \
      "$XRAY_API/authenticate" | tr -d '"'
}

# Issue fields of a new Test Execution: project, title and, when given, the Test Plan.
execution_info() {
  local title="$1" plan=""
  if [[ -n "$test_plan_key" ]]; then
    plan=$(printf ',"xrayFields":{"testPlanKey":"%s"}' "$test_plan_key")
  fi
  printf '{"fields":{"project":{"key":"%s"},"summary":"%s","issuetype":{"name":"Test Execution"}}%s}' \
    "$project_key" "$title" "$plan"
}

import_features() {
  local dir="$1" token feature
  token=$(authenticate)
  shopt -s nullglob
  local features=("$dir"/*.feature)
  if ((${#features[@]} == 0)); then
    echo "No .feature files in $dir" >&2
    exit 1
  fi
  for feature in "${features[@]}"; do
    echo "Importing $feature"
    curl -sS --fail-with-body -H "Authorization: Bearer $token" -F "file=@$feature" \
      "$XRAY_API/import/feature?projectKey=$project_key"
    echo
  done
}

import_results() {
  local dir="$1" token
  token=$(authenticate)
  tmp=$(mktemp -d) # global, because the EXIT trap runs after this function has returned
  trap 'rm -rf "$tmp"' EXIT

  local cucumber="$dir/cucumber-reports/cucumber.json"
  if [[ -s "$cucumber" ]]; then
    echo "Importing Cucumber results"
    execution_info "$summary (acceptance)" >"$tmp/cucumber-info.json"
    curl -sS --fail-with-body -H "Authorization: Bearer $token" \
      -F "info=@$tmp/cucumber-info.json;type=application/json" \
      -F "results=@$cucumber;type=application/json" \
      "$XRAY_API/import/execution/cucumber/multipart"
    echo
  else
    echo "No Cucumber report at $cucumber, skipped"
  fi

  # Surefire and Failsafe write one XML file per test class; Xray takes one file per request,
  # so the suites are wrapped in a single <testsuites> element. The captured logs (system-out,
  # system-err) and the JVM properties are dropped: Xray only needs the test cases and their
  # failures, and with the logs the request is about 17 times larger and times out (HTTP 504).
  shopt -s nullglob
  local reports=() report
  for report in "$dir"/surefire-reports/TEST-*.xml "$dir"/failsafe-reports/TEST-*.xml; do
    [[ "$report" == *".$CUCUMBER_SUITE.xml" ]] || reports+=("$report")
  done
  if ((${#reports[@]} == 0)); then
    echo "No JUnit reports in $dir, skipped"
    return
  fi
  echo "Importing JUnit results (${#reports[@]} test classes)"
  {
    echo '<?xml version="1.0" encoding="UTF-8"?>'
    echo '<testsuites>'
    for report in "${reports[@]}"; do
      perl -0pe 's/\A<\?xml[^>]*\?>\s*//; s#<system-(out|err)>.*?</system-\1>##gs;
        s#<properties>.*?</properties>##gs' "$report"
    done
    echo '</testsuites>'
  } >"$tmp/junit.xml"
  execution_info "$summary ($junit_label)" >"$tmp/junit-info.json"
  curl -sS --fail-with-body -H "Authorization: Bearer $token" \
    -F "info=@$tmp/junit-info.json;type=application/json" \
    -F "results=@$tmp/junit.xml;type=application/xml" \
    "$XRAY_API/import/execution/junit/multipart"
  echo
}

(($# == 2)) || usage
case "$1" in
  features) import_features "$2" ;;
  results) import_results "$2" ;;
  *) usage ;;
esac
