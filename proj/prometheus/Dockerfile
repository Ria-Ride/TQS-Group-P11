# Prometheus of one environment (D6, KAN-2269): the official image with our configuration and SLO
# alert rules inside, so a deployed environment runs exactly the rules of its commit (the Deploy
# workflow pushes this image like the others). The official image already runs as nobody, and it
# has no package manager, so there is no apk upgrade step as in proj/broker.
# The stage is named runtime like in our other images (see proj/broker/Dockerfile).
FROM prom/prometheus:v3.13.7 AS runtime
COPY prometheus.yml /etc/prometheus/prometheus.yml
COPY rules/ /etc/prometheus/rules/
