# KADHA store image: Java backend, Angular storefront and the HTML site (under /classic) with admin.
# Build from the root of this repository:  docker build -t kadha-store .
# The Angular storefront is cloned from its GitHub repository during the build.

FROM node:24-alpine AS web
RUN apk add --no-cache git
ARG FRONTEND_REPO=https://github.com/arunmnair404/kadha-frontend.git
WORKDIR /web
RUN git clone --depth 1 "$FRONTEND_REPO" .
RUN npm ci && npx ng build

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY backend/pom.xml ./pom.xml
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/kadha-store-1.0.0.jar /app/app.jar
COPY --from=web /web/dist/kadha-web/browser /app/web
COPY site /app/site

ENV SITE_ROOT=/app/site \
    WEB_ROOT=/app/web \
    SEED_FILE=/app/site/data/products-seed.json \
    SPRING_PROFILES_ACTIVE=prod

# Cloud Run sets PORT; the backend reads it.
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
