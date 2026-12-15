FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -ntp dependency:go-offline
COPY src src
RUN ./mvnw -B -ntp package -DskipTests

FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S spotter && adduser -S spotter -G spotter
USER spotter
COPY --from=build /src/target/spotter-api-*.jar /app/spotter-api.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/spotter-api.jar"]
