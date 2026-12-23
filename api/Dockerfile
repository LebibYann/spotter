FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -ntp dependency:go-offline
COPY src src
RUN ./mvnw -B -ntp package -DskipTests

FROM eclipse-temurin:25-jre-alpine AS runtime
RUN addgroup -S spotter && adduser -S spotter -G spotter
USER spotter
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/spotter-api.jar"]

# scripts/check.sh already built and tested the jar. compose.prebuilt.yaml builds this
# target and hands it that jar as the "artifact" context, so CI downloads nothing twice.
FROM runtime AS prebuilt
COPY --from=artifact spotter-api-*.jar /app/spotter-api.jar

# The default target: a fresh clone builds the jar here.
FROM runtime AS image
COPY --from=build /src/target/spotter-api-*.jar /app/spotter-api.jar
