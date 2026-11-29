# Stage 1: build the React app with Vite.
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Stage 2: nginx serves the build and forwards /api to the backend.
FROM nginx:1.30-alpine
# Install the latest Alpine security fixes, not only those in the last nginx image release (Q6).
RUN apk upgrade --no-cache
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80