# Northgate simple backend (Spring Boot, port 8081).
#
# Build:   docker build -t northgate-simple-backend prueba/src/simple-backend
# For AWS from an ARM Mac add: --platform linux/amd64
#
# Runtime environment (secrets marked *):
#   SIMPLE_PORT          default 8081
#   SIMPLE_DB_URL        jdbc:postgresql://host:5432/northgate?sslmode=require (same database)
#   DB_USERNAME          default northgate
#   DB_PASSWORD *
#   SIMPLE_JWT_SECRET *  HS256 key for this backend's tokens, >= 32 bytes (openssl rand -base64 48)
#   BFF_SERVICE_KEY *    shared with the BFF
#   RABBITMQ_HOST, RABBITMQ_PORT, RABBITMQ_USER, RABBITMQ_VHOST, RABBITMQ_SSL_ENABLED
#   RABBITMQ_PASSWORD *
#   AUTH_COOKIE_SECURE   default true; false only for plain-HTTP local use
#   SIMPLE_SYNC_ENABLED  default false: two-way sync with the main backend
# The full list with comments is in the repository's .env.example.

# --- 1. Build the jar ---
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
# Wrapper and build files first: dependencies stay cached while only src changes.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY src ./src
RUN ./gradlew --no-daemon bootJar -x test \
 && cp "$(ls build/libs/*.jar | grep -v -- -plain.jar)" /app.jar

# --- 2. Run it ---
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
WORKDIR /app
COPY --from=build /app.jar app.jar
# Use the container's memory limit (ECS task size), and restart rather than limp on OOM.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8081
USER app
HEALTHCHECK --interval=10s --timeout=4s --start-period=120s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8081/api/auth/csrf || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
