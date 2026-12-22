# Build context: the repository root (the Gradle wrapper is there).
FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY gradlew ./
COPY gradle gradle
COPY backend backend
RUN ./gradlew -p backend installDist --no-daemon --console=plain

FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 server
COPY --from=build /src/backend/build/install/video-diary-server /app
USER server
ENTRYPOINT ["/app/bin/video-diary-server"]
