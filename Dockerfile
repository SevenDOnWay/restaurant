# -----------------------------------------------------------
# Stage 1: Build the React frontend
# -----------------------------------------------------------
FROM node:22-alpine AS frontend-builder
WORKDIR /app/frontend

# Install dependencies (cached if package files don't change)
COPY frontend/package.json frontend/package-lock.json* ./
RUN npm ci

# Copy frontend source and build static bundle into backend/src/main/resources/static
COPY frontend/ ./
RUN npm run build

# -----------------------------------------------------------
# Stage 2: Build the Spring Boot application
# -----------------------------------------------------------
FROM maven:3.9-eclipse-temurin-25-alpine AS backend-builder
WORKDIR /app/backend

# Download dependencies for layer caching
COPY backend/pom.xml ./
RUN mvn dependency:go-offline -B || true

# Copy backend source
COPY backend/src ./src

# Inject built frontend assets into Spring Boot static directory
COPY --from=frontend-builder /app/backend/src/main/resources/static ./src/main/resources/static

# Package application executable JAR (skipping tests since DB is not available at image build time)
RUN mvn clean package -DskipTests -B

# -----------------------------------------------------------
# Stage 3: Minimal production runtime
# -----------------------------------------------------------
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

# Run as non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Copy the built jar from the builder stage
COPY --from=backend-builder /app/backend/target/*.jar app.jar
RUN chown -R appuser:appgroup /app

USER appuser

# Render injects PORT dynamically (defaults to 8080)
ENV PORT=8080
EXPOSE 8080

# Memory-aware container flags (fits comfortably in Render's 512MB RAM tier)
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Djava.security.egd=file:/dev/./urandom -jar app.jar"]
