#!/bin/sh
set -e
DIST=/tmp/gradle-8.11.1
if [ ! -d "$DIST" ]; then
  curl -fsSL "https://services.gradle.org/distributions/gradle-8.11.1-bin.zip" -o /tmp/gradle.zip
  unzip -q /tmp/gradle.zip -d /tmp
fi
exec "$DIST/bin/gradle" "$@"
