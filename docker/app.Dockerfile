# The image of an application of the Aurora (lesson 18-02): one file for every module with an executable jar.
# The jar is built first, in the dev container (./mvnw package); the image only takes the executable one (the
# assistance names it -exec, as its plain jar is a library the architecture-tests read):
#   docker build -f docker/app.Dockerfile --build-arg JAR=assistance/target/assistance-0.0.1-SNAPSHOT-exec.jar \
#     -t aurora/assistance:0.0.1-SNAPSHOT .
# The runtime is a JRE (no compiler, no jshell), pinned by its digest: 25-jre on 2026-12-07. A new digest is a change
# of the runtime, made on purpose, in a pull request.

# Stage 1: the jar split in layers, from the one that changes least to the one that changes most.
FROM eclipse-temurin:25-jre@sha256:9d77fb5aea608a432ba5d27f56955e785b8f7f2f646672f702d1c662d4de556c AS layers
WORKDIR /layers
ARG JAR
COPY ${JAR} application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# Stage 2: the application. A new commit of the Aurora changes the last layer; the libraries stay in the cache.
FROM eclipse-temurin:25-jre@sha256:9d77fb5aea608a432ba5d27f56955e785b8f7f2f646672f702d1c662d4de556c
WORKDIR /application
# Copied with no --chown: the files belong to root, and the user of the application can read them, not change them.
COPY --from=layers /layers/extracted/dependencies/ ./
COPY --from=layers /layers/extracted/spring-boot-loader/ ./
COPY --from=layers /layers/extracted/snapshot-dependencies/ ./
COPY --from=layers /layers/extracted/application/ ./
# A user by number, with no account in the image: not root, and checkable by runAsNonRoot.
USER 10001:10001
ENTRYPOINT ["java", "-jar", "application.jar"]
