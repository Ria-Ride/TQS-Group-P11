# Prometheus of one environment (D6, KAN-2269): the official image with our configuration and SLO
# alert rules inside, so a deployed environment runs exactly the rules of its commit (the Deploy
# workflow pushes this image like the others). The image has no package manager, so there is no
# apk upgrade step as in proj/broker. v3.17.0, not the 3.13 LTS line: 3.13.7 ships a go-openapi
# library with a fixed HIGH CVE (CVE-2026-85280), 3.17.0 none.
# The stage is named runtime like in our other images (see proj/broker/Dockerfile).
FROM prom/prometheus:v3.17.0 AS runtime
COPY prometheus.yml /etc/prometheus/prometheus.yml
COPY rules/ /etc/prometheus/rules/
# The official image already runs as nobody; said here too, for Trivy's "image runs as root" check.
USER nobody
