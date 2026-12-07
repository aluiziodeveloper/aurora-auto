#!/usr/bin/env bash
# Builds the image of a module of the Aurora (lesson 18-02) from the jar the dev container built:
#   docker compose exec dev ./mvnw -q -ntp -pl assistance -am package -DskipTests
#   scripts/build-image.sh assistance [options of docker build, such as --no-cache]
# The image is aurora/<module>:<version>. SOURCE_DATE_EPOCH is the time of the last commit: with it, BuildKit writes
# that time in the image instead of the time of the build, and the same commit gives the same image id.
set -euo pipefail
MODULE="${1:?usage: scripts/build-image.sh <module>}"
NAME="$(basename "$MODULE")"
shopt -s nullglob
# The executable jar: the -exec one where the plain jar stays a library (the assistance), or the only one.
JARS=("$MODULE"/target/"$NAME"-*-exec.jar)
if [ ${#JARS[@]} -eq 0 ]; then
  JARS=("$MODULE"/target/"$NAME"-*.jar)
fi
if [ ${#JARS[@]} -ne 1 ]; then
  echo "expected one jar in $MODULE/target, found ${#JARS[@]}: run ./mvnw package first" >&2
  exit 1
fi
JAR="${JARS[0]}"
VERSION="${JAR##*/"$NAME"-}"
VERSION="${VERSION%-exec.jar}"
VERSION="${VERSION%.jar}"
docker build -f docker/app.Dockerfile \
  --build-arg JAR="$JAR" \
  --build-arg SOURCE_DATE_EPOCH="$(git log -1 --format=%ct)" \
  -t "aurora/$NAME:$VERSION" "${@:2}" .
