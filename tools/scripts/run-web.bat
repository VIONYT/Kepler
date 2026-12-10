@echo off
title Kepler Web - Habbo CMS

java --enable-native-access=ALL-UNNAMED -classpath "lib\*" org.alexdev.http.kepler.KeplerWeb %*

pause
