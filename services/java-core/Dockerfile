FROM eclipse-temurin:21-jre-alpine

WORKDIR /app
COPY services/java-core/target/copilot-java-core-*.jar /app/app.jar
COPY sql/03_seed_data.sql /app/sql/03_seed_data.sql

ENV JAVA_TOOL_OPTIONS="-Xms128m -Xmx256m -Xss512k -XX:+UseSerialGC"
EXPOSE 18095

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
