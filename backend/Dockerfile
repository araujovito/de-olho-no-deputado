# Compila em uma imagem com Maven e roda em outra so com o JRE: a imagem final nao leva
# compilador, codigo-fonte nem cache de dependencias.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# As dependencias mudam pouco; copiar o pom antes deixa essa camada em cache entre builds.
COPY pom.xml .
RUN mvn -B -ntp -q dependency:go-offline
COPY src src
RUN mvn -B -ntp -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/de-olho-no-deputado-*.jar app.jar
# Processo sem privilegio de root dentro do container.
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
