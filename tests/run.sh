#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
if [ -d tools/amazon-corretto-17.jdk/Contents/Home/bin ]; then
  export PATH="$PWD/tools/amazon-corretto-17.jdk/Contents/Home/bin:$PATH"
fi
mkdir -p out/tests
javac --release 8 -encoding UTF-8 -d out/tests src/{Battle,Instances,LearnedButton,TouchTargets}.java tests/*Test.java
for suite in Battle Instances LearnedButton TouchTargets; do
  java -cp out/tests dev.y700.duallab.${suite}Test
done
