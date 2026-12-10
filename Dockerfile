FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src src
# Tests run in CI before the image is built.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/similar-products-*.jar app.jar
USER 1000
EXPOSE 5000
ENTRYPOINT ["java", "-jar", "app.jar"]
