.PHONY: ci test build install run release devices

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
