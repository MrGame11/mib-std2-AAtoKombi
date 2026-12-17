#!/bin/sh
# Use JDK 8 and the same firmware classpath as the last successful jar build.
set -eu
cd "$(dirname "$0")/../.."
MIBHMI="${MIBHMI:-jar/lib/MIBHMI.jar}"
PROFILE=$(cat jar/build/profile)
OUT=jar/build/compat-test
mkdir -p "$OUT/runner" "$OUT/classes"
"${JAVAC:-javac}" -XDignore.symbol.file -d "$OUT/runner" tests/host/HostHmiRunner.java
"${JAVAC:-javac}" -cp "jar/build/classes:$MIBHMI" -d "$OUT/classes" tests/compat/*.java
"${JAVA:-java}" -cp "$OUT/classes" PackageTest "$PROFILE"
"${JAVA:-java}" -Xverify:all -Dprofile="$PROFILE" -cp "$OUT/runner" HostHmiRunner \
    "$MIBHMI" jar/build/classes "$OUT/classes" AudioProfileTest
if [ "$PROFILE" = native02 ]; then
    "${JAVAC:-javac}" -cp "jar/build/classes:$MIBHMI" -d "$OUT/classes" tests/compat/native02/*.java
    "${JAVA:-java}" -Xverify:all -cp "$OUT/runner" HostHmiRunner \
        "$MIBHMI" jar/build/classes "$OUT/classes" Native02Test
fi
