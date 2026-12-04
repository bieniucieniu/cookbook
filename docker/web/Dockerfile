# syntax=docker/dockerfile:1
# Multi-arch: linux/amd64 + linux/arm64.
# Build on $BUILDPLATFORM. The SSR server bundles every dependency (`ssr.noExternal`), so the
# runtime image only needs Node and apps/web/dist.

ARG NODE_IMAGE=node:24-bookworm-slim

FROM --platform=$BUILDPLATFORM ${NODE_IMAGE} AS build
WORKDIR /workspace

ENV CI=true

RUN npm install -g pnpm@11

COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
COPY patches ./patches
COPY apps/web/package.json apps/web/package.json
RUN pnpm install --frozen-lockfile --filter web...

COPY apps/web ./apps/web
RUN pnpm --filter web build

FROM ${NODE_IMAGE} AS runtime

ENV NODE_ENV=production \
    HOST=0.0.0.0 \
    PORT=3000 \
    API_ORIGIN=http://127.0.0.1:8080

WORKDIR /app
COPY --from=build --chown=1000:1000 /workspace/apps/web/dist ./dist

USER 1000:1000

EXPOSE 3000

CMD ["node", "dist/server/node.js"]
