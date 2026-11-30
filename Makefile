.PHONY: ci test build install run release devices spec-sync spec-check

# Everything that must be green before a step is done.
ci:
	./gradlew --no-configuration-cache testDebugUnitTest lintDebug assembleDebug

test:
	./gradlew testDebugUnitTest

build:
	./gradlew assembleDebug

# Build and install the debug app on the connected phone (adb devices).
install:
	./gradlew installDebug

run: install
	adb shell am start -n com.corelearnly.brain.debug/com.corelearnly.brain.MainActivity

# Signed release APK (needs keystore.properties); install with adb install -r.
release:
	./gradlew assembleRelease

devices:
	adb devices -l

# Copy the server's spec in, then rebuild to regenerate the client.
spec-sync:
	cp ../Server/Sources/API/openapi.yaml api/spec/openapi.yaml

# Fails when the vendored spec is behind the server's.
spec-check:
	diff -q ../Server/Sources/API/openapi.yaml api/spec/openapi.yaml
