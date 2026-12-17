# ---------- build stage ----------
FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY src/ChatServer.java .
RUN mkdir -p /out && javac -d /out ChatServer.java

# ---------- runtime stage ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /out /app
EXPOSE 5050
ENTRYPOINT ["java", "-cp", "/app", "ChatServer", "5050"]
