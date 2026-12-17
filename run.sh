#!/bin/sh
# Compiles SkyNet and runs it with the MySQL JDBC driver on the classpath.
rm -rf out
javac -encoding UTF-8 -d out $(find src -name "*.java") || exit 1
java -cp "out:lib/*" com.skynet.Main
