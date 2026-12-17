#!/bin/sh
# Builds AAtoKombi.jar — the HMI-side mod that reads the navigation data the shim writes to
# /dev/shmem/aa_nav and renders it on the instrument cluster via native navigation or the media widget.
#
# Requirements:
#   * JDK 8 javac  — it must support "-source 1.3 -target 1.3" (newer JDKs dropped 1.3).
#                    Point JAVAC/JAR at a JDK 8 if your default java is newer.
#   * MIBHMI.jar   — the HMI framework jar. It is NOT shipped
#                    here. Put it at jar/lib/MIBHMI.jar, or set
#                    MIBHMI=/path/to/MIBHMI.jar. Used as the compile classpath and for API inspection.
#
# Profiles: HMI_PROFILE=auto (default), standard, legacy, native02 or media. See docs/FIRMWARE.md.
# Usage:   ./build.sh
#          MIBHMI=/path/to/MIBHMI.jar JAVAC=/path/to/jdk8/bin/javac ./build.sh
#
set -e
cd "$(dirname "$0")"
echo "!!! UNTESTED ON MIB HARDWARE - DO NOT INSTALL WITHOUT VERIFIED RECOVERY. See WARNING-UNTESTED.txt" >&2

MIBHMI="${MIBHMI:-lib/MIBHMI.jar}"
JAVAC="${JAVAC:-javac}"
JAR="${JAR:-jar}"

if [ ! -f "$MIBHMI" ]; then
  echo "ERROR: compile classpath not found: $MIBHMI"
  echo "       Extract MIBHMI.jar and place it at jar/lib/MIBHMI.jar"
  echo "       (or run: MIBHMI=/path/to/MIBHMI.jar ./build.sh)"
  exit 1
fi

PROFILE="${HMI_PROFILE:-auto}"
case "$PROFILE" in
  auto|standard|legacy|native02|media) ;;
  *) echo "ERROR: HMI_PROFILE must be auto, standard, legacy, native02 or media" >&2; exit 1 ;;
esac
echo "[1/3] compiling (javac -source/target 1.3, classpath = $MIBHMI, profile = $PROFILE)"
mkdir -p build
rm -f build/AAtoKombi.jar build/profile build/standard.log
cp src/de/aatokombi/Config.java build/Config.java
compile() {
  rm -rf build/classes
  mkdir -p build/classes
  "$JAVAC" -source 1.3 -target 1.3 -encoding UTF-8 -nowarn -cp "$MIBHMI" \
      -d build/classes "$@" @build/sources.txt
}

"$JAR" tf "$MIBHMI" > build/firmware.txt
if [ "$PROFILE" = auto ] && grep -Fxq org/dsi/ifc/androidauto/DSIAndroidAuto.class build/firmware.txt &&
    ! grep -Fxq org/dsi/ifc/androidauto2/DSIAndroidAuto2.class build/firmware.txt; then
  PROFILE=native02
fi
find src -name '*.java' > build/sources.txt
if [ "$PROFILE" = auto ]; then
  # Only retry for API mismatches in shadows that the legacy profile actually replaces.
  # -XDrawDiagnostics gives stable JDK 8 error codes independent of the host locale.
  if compile -XDrawDiagnostics 2>build/standard.log; then
    PROFILE=standard
  elif awk '/compiler\.err\./ {
      if ($0 !~ /^(AndroidAutoTarget|CurrentStationInfo|CurrentStationHandle)\.java:/ ||
          $0 !~ /compiler\.err\.(cant\.resolve|cant\.apply|doesnt\.exist|not\.def\.access|report\.access|prob\.found\.req|does\.not\.override\.abstract)/) exit 1
      found=1
    } END { if (!found) exit 1 }' build/standard.log; then
    echo "HMI API mismatch (see jar/build/standard.log). Trying stock AA target and audio stages:"
    head -n 5 build/standard.log
    PROFILE=legacy
  else
    cat build/standard.log >&2
    exit 1
  fi
elif [ "$PROFILE" = standard ]; then
  compile
fi

if [ "$PROFILE" = legacy ] || [ "$PROFILE" = media ] || [ "$PROFILE" = native02 ]; then
  # Use only the unit's own factory bindings. Keep the build tool out of the shipped JAR.
  rm -rf build/generated build/tools
  mkdir -p build/generated build/tools
  "$JAVAC" -XDignore.symbol.file -d build/tools compat/GenerateFactories.java
  JAVA="${JAVA:-$(dirname "$(command -v "$JAVAC")")/java}"
  AUDIO=$PROFILE
  if [ "$PROFILE" = native02 ]; then
    AUDIO=media
    # Keep partial NavSD bindings out of the media fallback. Only a recognized firmware
    # shape mismatch (exit 2) is recoverable. Compilation and tool failures stay fatal.
    rm -rf build/native02
    if "$JAVA" -cp build/tools GenerateFactories "$MIBHMI" build/native02 native02; then
      echo "  UNTESTED early NavSD adapter for native MQB and PQ arrows"
    else
      status=$?
      if [ "$status" -ne 2 ] || [ "${HMI_PROFILE:-auto}" != auto ]; then exit "$status"; fi
      echo "  Unknown early NavSD layout. Falling back to media only." >&2
      PROFILE=media
    fi
  fi
  echo "EXPERIMENTAL $PROFILE HMI: stock AndroidAutoTarget, no AA cover art"
  "$JAVA" -cp build/tools GenerateFactories "$MIBHMI" build/generated "$AUDIO"
  # Adjust a build-local copy only. Both launchers report these effective values.
  DISABLED=SHOW_COVER_ART
  if [ "$PROFILE" = media ]; then
    echo "  Original DSIAndroidAuto: stock navigation placeholder"
    DISABLED="$DISABLED|SUPPRESS_NAV_ACTIVE_PLACEHOLDER"
  fi
  sed -E "s/(public static final boolean ($DISABLED) *= *)true;/\1false;/" \
      src/de/aatokombi/Config.java > build/Config.java
  find src -name '*.java' ! -name Constants.java ! -name AndroidAutoTarget.java ! -name CurrentStationInfo.java \
      ! -name CurrentStationHandle.java ! -name Config.java > build/shared.txt
  if [ "$AUDIO" = media ]; then
    awk '!/\/navsd\/|AndroidAutoASLDataAdapter.java/ || /\/(AANavReader|NavState)\.java$/' \
        build/shared.txt > build/sources.txt
    echo "compat/$PROFILE/NavOutput.java" >> build/sources.txt
    if [ "$PROFILE" = native02 ]; then
      find build/native02 -name '*.java' >> build/sources.txt
    fi
  else
    cp build/shared.txt build/sources.txt
  fi
  echo build/Config.java >> build/sources.txt
  find compat/src build/generated -name '*.java' >> build/sources.txt
  compile
fi
echo "HMI profile: $PROFILE"

echo "[2/3] dropping compile-only stub (org/dsi/ifc/androidauto2/Constants)"
# Constants is a stub used ONLY so the sources compile; the real values are ROM-inlined on the
# device, so we must NOT ship our stub or it would shadow them.
rm -f build/classes/org/dsi/ifc/androidauto2/Constants.class

echo "[3/3] packaging build/AAtoKombi.jar"
"$JAR" cf build/AAtoKombi.jar -C build/classes .

echo "$PROFILE" > build/profile
echo "OK -> $(cd build && pwd)/AAtoKombi.jar"
