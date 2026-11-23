#!/bin/sh
set -eu
component_dir=$(CDPATH='' cd -- "$(dirname -- "$0")" && pwd)
sdk_jar=${ANDROID_JAR:-/Users/minthanhtut/Library/Android/sdk/platforms/android-36/android.jar}
test -f "$sdk_jar"
mkdir -p "$component_dir/out/classes" "$component_dir/out/tests"
javac -Xlint:all -classpath "$sdk_jar" -d "$component_dir/out/classes" \
  "$component_dir"/src/dev/nx1/status/*.java
javac -Xlint:all -d "$component_dir/out/tests" \
  "$component_dir/src/dev/nx1/status/NxStatusState.java" \
  "$component_dir/tests/dev/nx1/status/NxStatusStateTest.java" \
  "$component_dir/src/dev/nx1/status/NxTunerPlan.java" \
  "$component_dir/tests/dev/nx1/status/NxTunerPlanTest.java"
java -cp "$component_dir/out/tests" dev.nx1.status.NxStatusStateTest
java -cp "$component_dir/out/tests" dev.nx1.status.NxTunerPlanTest
