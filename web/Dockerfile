FROM node:24-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.31-alpine AS runtime
COPY nginx.conf /etc/nginx/conf.d/default.conf

# scripts/check.sh already built the app. compose.prebuilt.yaml builds this target and hands
# it web/dist/web/browser as the "artifact" context, so CI downloads nothing twice.
FROM runtime AS prebuilt
COPY --from=artifact / /usr/share/nginx/html

# The default target: a fresh clone builds the app here.
FROM runtime AS image
COPY --from=build /src/dist/web/browser /usr/share/nginx/html
