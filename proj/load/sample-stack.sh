#!/usr/bin/env bash
# Records, once a minute, the memory and CPU of the backend and the database, and the number of open
# database connections, while a load, stress or soak test runs (KAN-2276). A leak shows up as a
# column that only goes up. From the repository root, next to the test:
#   proj/load/sample-stack.sh &
# It waits up to 10 minutes for the stack to start, and stops by itself when the backend is gone. Output: proj/load/results/stack.csv
set -euo pipefail

compose=(docker compose -f docker-compose.yml -f proj/load/compose.yml)
out=proj/load/results/stack.csv
interval=${SAMPLE_SECONDS:-60}

mkdir -p "$(dirname "$out")"
echo "time,backend_memory,backend_cpu,db_memory,db_cpu,db_connections" >"$out"

# "512MiB / 7.6GiB;3.20%" becomes "512MiB,3.20%".
stats() {
  local line
  line=$(docker stats --no-stream --format '{{.MemUsage}};{{.CPUPerc}}' "$1")
  echo "${line%% /*},${line##*;}"
}

# Started next to "docker compose run", it comes before the stack: wait for the backend.
first=""
for _ in $(seq 1 120); do
  first=$("${compose[@]}" ps -q backend 2>/dev/null || true)
  [ -n "$first" ] && break
  sleep 5
done

# Only this backend: a later run on a new stack is not part of this one.
while backend=$("${compose[@]}" ps -q backend 2>/dev/null) && [ -n "$backend" ] && [ "$backend" = "$first" ]; do
  db=$("${compose[@]}" ps -q db)
  connections=$("${compose[@]}" exec -T db sh -c \
    'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tAc "select count(*) from pg_stat_activity where datname = current_database()"' \
    2>/dev/null || echo "?")
  echo "$(date -u +%H:%M:%S),$(stats "$backend"),$(stats "$db"),$connections" >>"$out"
  sleep "$interval"
done
