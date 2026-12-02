FROM node:24-alpine AS build
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
RUN adduser -D -u 1001 frontend \
  && chown -R frontend /var/cache/nginx /var/run /var/log/nginx /etc/nginx/conf.d \
  && touch /var/run/nginx.pid && chown frontend /var/run/nginx.pid
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/dist /usr/share/nginx/html
USER frontend
EXPOSE 8080
CMD ["nginx", "-g", "daemon off;"]
