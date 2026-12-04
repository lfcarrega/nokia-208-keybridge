#!/bin/bash
set -e
LIBS=libs/cldcapi11.jar:libs/midpapi20.jar:libs/microemu-jsr-82.jar

rm -rf build out && mkdir -p build out

#javac -source 1.3 -target 1.3 -bootclasspath "$LIBS" -d build src/KeyBridge.java
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$LIBS" -d build src/KeyBridge.java

jar cfm out/raw.jar manifest.mf -C build .

#proguard -injars out/raw.jar -outjars out/KeyBridge.jar \
#  -libraryjars libs/cldcapi11.jar -libraryjars libs/midpapi20.jar -libraryjars libs/microemu-jsr-82.jar \
#  -microedition -dontobfuscate -dontoptimize -dontshrink \
#  -keep public class KeyBridge

proguard -injars out/raw.jar -outjars out/KeyBridge.jar \
  -libraryjars libs/cldcapi11.jar -libraryjars libs/midpapi20.jar -libraryjars libs/microemu-jsr-82.jar \
  -microedition -target 1.3 -dontobfuscate -dontoptimize -dontshrink \
  -keep public class KeyBridge

SIZE=$(stat -c%s out/KeyBridge.jar)
cat manifest.mf > out/KeyBridge.jad
echo "MIDlet-Jar-URL: KeyBridge.jar" >> out/KeyBridge.jad
echo "MIDlet-Jar-Size: $SIZE" >> out/KeyBridge.jad
echo "Pronto: out/KeyBridge.jar"
