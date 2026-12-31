#!/usr/bin/env bash
# Records the expected values of VanillaParityTest by running all scenarios on the real vanilla server.
# Needs JDK 25+, curl, unzip and python3. Usage: ./run.sh [minecraft version]
set -euo pipefail
cd "$(dirname "$0")"
VERSION="${1:-26.2}"
WORK="${ORACLE_WORK:-build/$VERSION}"
OUT="$PWD/../src/test/resources/vanilla"
mkdir -p "$WORK"

if [ ! -f "$WORK/server.jar" ]; then
	META=$(curl -fsSL https://piston-meta.mojang.com/mc/game/version_manifest_v2.json |
		python3 -c "import json,sys; print(next(v['url'] for v in json.load(sys.stdin)['versions'] if v['id'] == '$VERSION'))")
	read -r URL SHA1 < <(curl -fsSL "$META" |
		python3 -c "import json,sys; d = json.load(sys.stdin)['downloads']['server']; print(d['url'], d['sha1'])")
	curl -fsSL "$URL" -o "$WORK/server.jar.part"
	echo "$SHA1  $WORK/server.jar.part" | sha1sum -c -
	mv "$WORK/server.jar.part" "$WORK/server.jar"
fi

# The server jar is a bundle, the actual server and its libraries are inside
unzip -qo "$WORK/server.jar" 'META-INF/libraries/*' 'META-INF/versions/*' -d "$WORK/bundle"
CLASSPATH=$(find "$PWD/$WORK/bundle" -name '*.jar' | tr '\n' ':')

JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}"
"${JAVA}javac" -nowarn -cp "$CLASSPATH" -d "$WORK/classes" VanillaOracle.java
(cd "$WORK" && "${JAVA}java" -cp "$PWD/classes:$CLASSPATH" VanillaOracle "$OUT") | grep ORACLE
