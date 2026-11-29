# Stage 1: build the React app with Vite.
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Stage 2: nginx serves the build and forwards /api to the backend, as the non-root user nginx.
# The unprivileged image listens on 8080 (ports below 1024 need root) and keeps its pid and
# temporary files in /tmp.
FROM nginxinc/nginx-unprivileged:1.30-alpine
# Install the latest Alpine security fixes, not only those in the last nginx image release (Q6).
# Package installs need root; the image runs as nginx again right after.
USER root
RUN apk upgrade --no-cache
USER nginx
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 8080