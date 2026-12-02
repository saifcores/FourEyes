FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --uid 1001 kora
COPY --from=build /workspace/target/transfers-*.jar app.jar
USER kora
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
