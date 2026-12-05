# Stage 1: build the React app with Vite.
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Stage 2: nginx serves the build and forwards /api to the backend, as the non-root user nginx.
# Official image, made non-root here: nginx-unprivileged lagged behind on nginx security fixes.
# - apk upgrade: latest Alpine security fixes (nginx itself is only fixed by a newer base image)
# - no "user" directive (only meaningful when the master process starts as root)
# - pid file in /tmp, and the cache directory (temporary files) owned by nginx
# A non-root user cannot listen on ports below 1024, so nginx.conf listens on 8080.
# CI rebuilds this stage on every run (no-cache-filters: runtime), so the apk upgrade never comes
# from an old layer cache.
FROM nginx:1.31-alpine AS runtime
RUN apk upgrade --no-cache \
  && sed -i -e '/^user /d' -e 's,^pid .*;,pid /tmp/nginx.pid;,' /etc/nginx/nginx.conf \
  && chown -R nginx:nginx /var/cache/nginx
USER nginx
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 8080