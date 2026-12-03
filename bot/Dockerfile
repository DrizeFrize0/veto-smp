# Build stage: compile TypeScript
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY tsconfig.json ./
COPY src ./src
RUN npm run build

# Run stage: only the compiled code and production dependencies
FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production
COPY package.json package-lock.json ./
RUN npm ci --omit=dev && npm cache clean --force
COPY --from=build /app/dist ./dist
# state.json (IDs from /setup) lives here; docker-compose mounts a volume so it survives rebuilds
RUN mkdir -p /app/data /app/content && chown node:node /app/data
USER node
CMD ["node", "dist/index.js"]
