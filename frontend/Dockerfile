# syntax=docker/dockerfile:1
# ---- Compilación ----------------------------------------------------------
FROM node:26-alpine AS compilacion
WORKDIR /src
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
RUN npm run build

# ---- Ejecución: Nginx sin privilegios -------------------------------------
FROM nginxinc/nginx-unprivileged:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=compilacion /src/dist /usr/share/nginx/html
EXPOSE 8080
