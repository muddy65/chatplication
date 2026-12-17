# ---------- build stage ----------
FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY src/main/java/com/chatplication/common /src/com/chatplication/common
COPY src/main/java/com/chatplication/server /src/com/chatplication/server
RUN mkdir -p /out && javac -encoding UTF-8 -d /out $(find /src -name "*.java")

# ---------- runtime stage ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /out /app
EXPOSE 5050
ENTRYPOINT ["java", "-cp", "/app", "com.chatplication.server.ChatServer", "5050"]
