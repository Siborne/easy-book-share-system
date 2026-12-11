FROM maven:3.8.8-eclipse-temurin-11
WORKDIR /app
ENV TZ=Asia/Shanghai
COPY target/book-share-1.0.0.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-Dfile.encoding=UTF-8", "-jar", "/app/app.jar"]
