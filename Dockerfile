# Built only by Render when it deploys MoneyGuard; you do not need Docker on your own PC.
# One image holds both parts: the website is built first and served by the Java server,
# so the website and its /api share one address (the login cookie needs that).

# 1. The website (React) → static files
FROM node:24-alpine AS website
WORKDIR /website
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# 2. The server (Spring Boot) with the website inside it
FROM eclipse-temurin:21-jdk AS server
WORKDIR /server
COPY backend/mvnw backend/pom.xml ./
COPY backend/.mvn .mvn
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY backend/src src
COPY --from=website /website/dist src/main/resources/static
RUN ./mvnw -q -B -DskipTests package && cp target/*.jar app.jar

# 3. What runs: only the Java runtime and the app, as a non-root user
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home moneyguard
COPY --from=server /server/app.jar app.jar
USER moneyguard
# Render's free plan has 512 MB of memory and a small share of one CPU: keep the heap inside
# the memory limit and start quickly rather than optimise for long runs.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
EXPOSE 8090
CMD ["java", "-jar", "app.jar"]
