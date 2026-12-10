#!/bin/sh
exec java \
    --enable-native-access=ALL-UNNAMED \
    -classpath "lib/*" \
    org.alexdev.http.kepler.KeplerWeb
