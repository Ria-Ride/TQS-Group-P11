# Grafana of one environment (D6, KAN-2269): the official image with the Prometheus data source and
# the dashboards provisioned as code, so a deployed environment shows exactly the dashboards of its
# commit. Settings (anonymous viewers, admin password) come from Docker Compose.
# Like proj/broker, the Alpine security fixes published after the image's release are installed,
# then the image's own user (grafana) is restored.
# The bundled Tempo data source plugin is removed: we have no Tempo, and its binary carries a Tempo
# library with fixed HIGH CVEs (CVE-2026-21728, CVE-2026-28377) that no Grafana release has picked
# up yet. Without it, Tempo data sources are simply not available.
# The stage is named runtime like in our other images (see proj/broker/Dockerfile).
FROM grafana/grafana:13.4.0 AS runtime
USER root
RUN apk upgrade --no-cache \
  && rm -rf /usr/share/grafana/data/plugins-bundled/tempo
USER grafana
COPY provisioning/ /etc/grafana/provisioning/
COPY dashboards/ /etc/grafana/dashboards/
