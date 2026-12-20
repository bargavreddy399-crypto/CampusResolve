#!/usr/bin/env sh
# CampusResolve Maven Wrapper Launcher (POSIX / macOS / Linux / Git Bash)
set -e

BASE_DIR="$(cd "$(dirname "$0")" && pwd)"

if command -v mvn >/dev/null 2>&1; then
    exec mvn -f "$BASE_DIR/pom.xml" "$@"
fi

MVN_VERSION="3.9.9"
DIST_ROOT="${HOME}/.m2/wrapper/dists"
CACHED_MVN="$(find "$DIST_ROOT" -type f -name mvn 2>/dev/null | head -n 1 || true)"

if [ -n "$CACHED_MVN" ]; then
    exec "$CACHED_MVN" -f "$BASE_DIR/pom.xml" "$@"
fi

TARGET_DIR="${DIST_ROOT}/apache-maven-${MVN_VERSION}"
ZIP_FILE="${TARGET_DIR}/apache-maven-${MVN_VERSION}-bin.zip"
URL="https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/${MVN_VERSION}/apache-maven-${MVN_VERSION}-bin.zip"

mkdir -p "$TARGET_DIR"
echo "Downloading Apache Maven ${MVN_VERSION}..."
if command -v curl >/dev/null 2>&1; then
    curl -fsSL "$URL" -o "$ZIP_FILE"
elif command -v wget >/dev/null 2>&1; then
    wget -q "$URL" -O "$ZIP_FILE"
else
    echo "Neither curl nor wget found. Please install Maven manually." >&2
    exit 1
fi
unzip -q -o "$ZIP_FILE" -d "$TARGET_DIR"
exec "${TARGET_DIR}/apache-maven-${MVN_VERSION}/bin/mvn" -f "$BASE_DIR/pom.xml" "$@"
