#!/usr/bin/env sh

# Aegis Android Gradle Startup Script for macOS / Linux
DIRNAME=`dirname "$0"`
APP_HOME=`cd "$DIRNAME" && pwd`
CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"

# Determine the Java command to use
if [ -n "$JAVA_HOME" ] ; then
    JAVACMD="$JAVA_HOME/bin/java"
else
    JAVACMD="java"
fi

if [ -f "$CLASSPATH" ]; then
    exec "$JAVACMD" -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
else
    exec gradle "$@"
fi
