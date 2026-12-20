# Multi-stage Dockerfile for CampusResolve Spring Boot API + Python analyzer
# Works on Render Free Web Service, Koyeb Free, or local Docker Compose.

FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY backend-api/pom.xml backend-api/pom.xml
COPY backend-api/src backend-api/src
RUN mvn -f backend-api/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends python3 python3-pip \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app

COPY --from=build /app/backend-api/target/campus-resolve-api.jar /app/campus-resolve-api.jar
COPY python /app/python
COPY data/synthetic_complaints.json /app/data/synthetic_complaints.json
RUN pip3 install --no-cache-dir --break-system-packages scikit-learn>=1.5.0

ENV CAMPUSRESOLVE_PYTHON_PATH=python3
ENV CAMPUSRESOLVE_PYTHON_CLI=/app/python/cli.py
ENV CAMPUSRESOLVE_STORAGE_MODE=disabled
ENV PORT=8080

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/campus-resolve-api.jar"]
