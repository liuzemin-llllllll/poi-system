FROM maven:3.8.8-eclipse-temurin-8 AS build
WORKDIR /build
COPY pom.xml .
COPY maven-settings.xml .
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -s maven-settings.xml package

FROM eclipse-temurin:8-jre-jammy
WORKDIR /app
COPY --from=build /build/target/poi-system.jar /app/poi-system.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-jar", "/app/poi-system.jar"]

