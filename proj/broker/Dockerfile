# MQTT broker between the simulator and the backend (US09): the official Mosquitto image plus the
# Alpine security fixes published after its last release (Q6, KAN-2347). The official image is not
# rebuilt as often as Alpine publishes fixes (in December 2026: OpenSSL and zlib), so without this
# step code scanning reports them until upstream rebuilds. Same Mosquitto version as the
# simulator's own tests.
# The stage is named runtime like in our other images, so CI rebuilds it on every run
# (no-cache-filters: runtime) and the apk upgrade never comes from an old layer cache.
FROM eclipse-mosquitto:2.0.23 AS runtime
RUN apk upgrade --no-cache
# The official image starts as root and Mosquitto then switches to this user itself. Starting as
# this user directly works the same for our configuration (no files to write, port 1883 is above
# 1024) and passes Trivy's "image runs as root" check.
USER mosquitto
