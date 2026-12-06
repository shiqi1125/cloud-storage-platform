# Builds any service: docker build --build-arg MODULE=upload-service -t cloudstore/upload-service .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY common/pom.xml common/
COPY gateway-service/pom.xml gateway-service/
COPY auth-service/pom.xml auth-service/
COPY metadata-service/pom.xml metadata-service/
COPY upload-service/pom.xml upload-service/
COPY share-service/pom.xml share-service/
COPY search-service/pom.xml search-service/
COPY indexer-service/pom.xml indexer-service/
ARG MODULE
# dependencies first so they are cached between source changes.
RUN mvn -B -q -pl ${MODULE} -am dependency:go-offline
COPY . .
RUN mvn -B -q -pl ${MODULE} -am package -DskipTests \
 && java -Djarmode=tools -jar ${MODULE}/target/${MODULE}-*.jar extract --layers --launcher --destination /app

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /app/dependencies/ ./
COPY --from=build /app/spring-boot-loader/ ./
COPY --from=build /app/snapshot-dependencies/ ./
COPY --from=build /app/application/ ./
USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
