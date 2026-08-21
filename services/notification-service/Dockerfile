FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

# ── Copy only what this service needs ──────────────────────────────────────
COPY common-lib/pom.xml    ./common-lib/pom.xml
COPY common-lib/src        ./common-lib/src
COPY services/notification-service/pom.xml     ./services/notification-service/pom.xml
COPY services/notification-service/src         ./services/notification-service/src

# ── Minimal parent pom — only declares common-lib + this service ───────────
RUN printf '<?xml version="1.0" encoding="UTF-8"?>\n<project xmlns="http://maven.apache.org/POM/4.0.0"\n         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"\n         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">\n  <modelVersion>4.0.0</modelVersion>\n  <groupId>com.fooddelivery</groupId>\n  <artifactId>food-delivery-system</artifactId>\n  <version>1.0.0</version>\n  <packaging>pom</packaging>\n  <modules>\n    <module>common-lib</module>\n    <module>services/notification-service</module>\n  </modules>\n  <properties>\n    <java.version>21</java.version>\n    <spring.boot.version>3.2.5</spring.boot.version>\n    <spring.cloud.version>2023.0.1</spring.cloud.version>\n    <maven.compiler.source>21</maven.compiler.source>\n    <maven.compiler.target>21</maven.compiler.target>\n    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>\n  </properties>\n  <dependencyManagement>\n    <dependencies>\n      <dependency>\n        <groupId>org.springframework.boot</groupId>\n        <artifactId>spring-boot-dependencies</artifactId>\n        <version>${spring.boot.version}</version>\n        <type>pom</type>\n        <scope>import</scope>\n      </dependency>\n      <dependency>\n        <groupId>org.springframework.cloud</groupId>\n        <artifactId>spring-cloud-dependencies</artifactId>\n        <version>${spring.cloud.version}</version>\n        <type>pom</type>\n        <scope>import</scope>\n      </dependency>\n      <dependency>\n        <groupId>com.fooddelivery</groupId>\n        <artifactId>common-lib</artifactId>\n        <version>1.0.0</version>\n      </dependency>\n    </dependencies>\n  </dependencyManagement>\n  <build>\n    <pluginManagement>\n      <plugins>\n        <plugin>\n          <groupId>org.springframework.boot</groupId>\n          <artifactId>spring-boot-maven-plugin</artifactId>\n          <version>${spring.boot.version}</version>\n        </plugin>\n        <plugin>\n          <groupId>org.apache.maven.plugins</groupId>\n          <artifactId>maven-compiler-plugin</artifactId>\n          <version>3.12.1</version>\n          <configuration>\n            <source>21</source>\n            <target>21</target>\n            <compilerArgs><arg>-parameters</arg></compilerArgs>\n          </configuration>\n        </plugin>\n      </plugins>\n    </pluginManagement>\n  </build>\n</project>\n' > pom.xml

# ── Build ──────────────────────────────────────────────────────────────────
RUN mvn -pl services/notification-service -am package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/services/notification-service/target/*.jar app.jar
EXPOSE 8088
ENTRYPOINT ["java", "-jar", "app.jar"]
