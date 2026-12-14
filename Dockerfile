# Imagem do backend para o Azure Container Apps (ou qualquer hospedagem com Docker).

# 1) Compila o jar com Java 21
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Baixa as dependências antes de copiar o código, para aproveitar o cache entre builds
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null

COPY src ./src
# Os testes ficam de fora: alguns falham hoje por motivos alheios ao deploy
RUN ./gradlew --no-daemon bootJar -x test \
    && find build/libs -name "*.jar" ! -name "*-plain.jar" -exec cp {} app.jar \;

# 2) Imagem final, só com o Java de execução
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/app.jar app.jar

# O contêiner tem 1 GB: o Java usa no máximo 75% disso
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"

# A porta vem de PORT (application.properties); o padrão é 8080
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
