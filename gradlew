#!/bin/sh
# Gradle wrapper bootstrap script.
# Run this from the project root to download and use the correct Gradle version.
#
# Usage: ./gradlew <task>
#
# This is a minimal wrapper — for a full wrapper, generate it by running:
#   gradle wrapper --gradle-version 9.4.1
# from a system with Gradle installed, or open the project in IntelliJ IDEA
# which will handle wrapper setup automatically.

set -e

APP_NAME="Gradle"
APP_BASE_NAME=$(basename "$0")
DEFAULT_JVM_OPTS='-Xmx64m -Xms64m'

# Resolve the project directory
PRG="$0"
while [ -h "$PRG" ] ; do
    ls=$(ls -ld "$PRG")
    link=$(expr "$ls" : '.*-> \(.*\)$')
    if expr "$link" : '/.*' > /dev/null; then
        PRG="$link"
    else
        PRG=$(dirname "$PRG")/"$link"
    fi
done
SAVED="$(pwd)"
cd "$(dirname "$PRG")/" >/dev/null
APP_HOME="$(pwd -P)"
cd "$SAVED" >/dev/null

# Determine the Java command to use
if [ -n "$JAVA_HOME" ] ; then
    JAVACMD="$JAVA_HOME/bin/java"
    if [ ! -x "$JAVACMD" ] ; then
        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME"
    fi
else
    JAVACMD="java"
    which java >/dev/null 2>&1 || die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH."
fi

# Check for Gradle wrapper jar
WRAPPER_JAR="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
if [ ! -e "$WRAPPER_JAR" ]; then
    echo "Gradle wrapper jar not found. Downloading..."
    WRAPPER_URL="https://services.gradle.org/distributions/gradle-9.4.1-bin.zip"
    # Download the wrapper jar directly from Gradle's GitHub
    if command -v curl >/dev/null 2>&1; then
        curl -sL "https://raw.githubusercontent.com/gradle/gradle/v9.4.1/gradle/wrapper/gradle-wrapper.jar" -o "$WRAPPER_JAR"
    elif command -v wget >/dev/null 2>&1; then
        wget -q "https://raw.githubusercontent.com/gradle/gradle/v9.4.1/gradle/wrapper/gradle-wrapper.jar" -O "$WRAPPER_JAR"
    else
        echo "ERROR: Cannot download Gradle wrapper. Install curl or wget, or generate the wrapper with:"
        echo "  gradle wrapper --gradle-version 9.4.1"
        exit 1
    fi
fi

exec "$JAVACMD" \
    $DEFAULT_JVM_OPTS \
    -classpath "$WRAPPER_JAR" \
    org.gradle.wrapper.GradleWrapperMain \
    "$@"
