FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY insurance-*.jar app.jar
ENTRYPOINT ["java","-jar","app.jar"]
