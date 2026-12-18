#!/bin/sh
# Compiles SkyNet and runs it with the jars in lib (MySQL driver, JLine) on the classpath.
rm -rf out
javac --release 11 -encoding UTF-8 -cp "lib/*" -d out $(find src -name "*.java") || exit 1
java -cp "out:lib/*" com.skynet.Main
