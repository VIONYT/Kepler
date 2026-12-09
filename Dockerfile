###############
# BUILD STAGE #
###############

FROM alpine:3.23 AS build

RUN apk add --no-cache openjdk25 unzip

WORKDIR /kepler

# Copy only build configuration first for better layer caching
COPY gradlew settings.gradle ./
COPY gradle/ gradle/
COPY Kepler-Server/build.gradle Kepler-Server/build.gradle
COPY Kepler-Web/build.gradle Kepler-Web/build.gradle

# Fix line endings, make executable, and cache Gradle dependencies
RUN sed -i 's/\r$//' gradlew && \
    chmod +x gradlew && \
    ./gradlew --no-daemon dependencies

# Copy the rest of the source code
COPY . .

# Build and prepare the distributions: game server in /kepler, Kepler-Web (CMS) in /kepler/web
RUN sed -i 's/\r$//' tools/scripts/run.sh tools/scripts/run-web.sh && \
    ./gradlew --no-daemon :Kepler-Server:distZip :Kepler-Web:distZip && \
    unzip -qq ./Kepler-Server/build/distributions/Kepler-Server.zip -d ./release && \
    rm -rf ./release/Kepler-Server/bin && \
    mkdir -p ./build/lib && \
    mv ./release/Kepler-Server/lib/Kepler-Server.jar ./build/kepler.jar && \
    mv ./release/Kepler-Server/lib/* ./build/lib && \
    cp tools/scripts/run.sh ./build/ && \
    unzip -qq ./Kepler-Web/build/distributions/Kepler-Web.zip -d ./release && \
    rm -rf ./release/Kepler-Web/bin && \
    mv ./release/Kepler-Web ./build/web && \
    cp tools/scripts/run-web.sh ./build/web/

####################
# PRODUCTION STAGE #
####################

FROM alpine:3.23

# Fonts: Kepler-Web draws the registration captcha with AWT
RUN apk add --no-cache openjdk25-jre-headless fontconfig font-dejavu && \
    addgroup -S kepler && adduser -S kepler -G kepler && \
    mkdir /kepler && chown kepler:kepler /kepler

WORKDIR /kepler

COPY --from=build --chown=kepler:kepler /kepler/build ./

USER kepler

# Game server port; the kepler-web service in compose.yml overrides this check and the command (sh run-web.sh)
HEALTHCHECK --interval=10s --timeout=5s --start-period=15s --retries=3 \
  CMD cat /proc/net/tcp /proc/net/tcp6 2>/dev/null | grep -q ":$(printf '%04X' ${SERVER_PORT:-12321}) "

CMD ["sh", "run.sh"]
