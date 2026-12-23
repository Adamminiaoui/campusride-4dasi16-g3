# syntax=docker/dockerfile:1
# Construit depuis la racine du depot :
#   docker build -f Backend/eureka-server/Dockerfile -t campusride-eureka-server .

# 1. Compilation (Maven n'est pas dans l'image finale)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml ./
COPY Backend/pom.xml Backend/
COPY Backend/eureka-server Backend/eureka-server
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -q -B -N install && mvn -q -B -N -f Backend/pom.xml install && \
    mvn -q -B -f Backend/eureka-server/pom.xml package -DskipTests && \
    cp Backend/eureka-server/target/eureka-server-*.jar /app.jar

# 2. Execution : Java seul, utilisateur sans droits
FROM eclipse-temurin:17-jre
RUN useradd --system --uid 10001 campusride && mkdir /logs /uploads && chown campusride /logs /uploads
USER campusride
COPY --from=build /app.jar /app.jar
VOLUME /logs
EXPOSE 8761
ENTRYPOINT ["java", "-jar", "/app.jar"]
