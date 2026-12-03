#!/bin/sh
# Builds the program when needed and starts it. Options: --db=FILE --today=YYYY-MM-DD
cd "$(dirname "$0")" || exit 1
if [ ! -f target/ats.jar ] || [ -n "$(find src/main pom.xml -newer target/ats.jar)" ]; then
    sh ./mvnw -q -B -DskipTests package || exit 1
fi
exec java -jar target/ats.jar "$@"
