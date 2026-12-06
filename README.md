# 甜蜜女友2 Android

Android companion app for the Vela quick app `cn.amakanotwo.qihe`. It uses Glasmio for the liquid-glass Compose interface and Xiaomi's wearable SDK for phone-to-band communication.

AstroBox is not required. Pair the wearable in Xiaomi Wear / Mi Fitness first, then open this app to connect, launch the Vela app, transfer chapter image packs, manage saves, and view reading statistics.

## Features

- Connects to a paired Xiaomi wearable through Xiaomi's Android SDK and the Vela `system.interconnect` channel.
- Launches the companion Vela app and transfers imported chapter packs with resumable, acknowledged chunks.
- Reads and exports game saves. The current Vela app version disables remote save writes.
- Reads the Vela app's reading statistics.
- Uses Glasmio 0.1.6 components for translucent liquid-glass surfaces.

Chapter resources are not bundled in the Android app. Use the **Import ZIP** button on the chapter screen to select a ZIP containing a root-level `index.json` and the referenced `pNN.pack` files. Cloud-save account linking from the AstroBox plugin is not part of this Android app.

## Build

Install JDK 21 and Android SDK platform 37.1. Then run:

```sh
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. For wearable communication, the APK and Vela quick app must use the same package name and signing certificate. This project sets both debug and release builds to use the shared certificate when release signing credentials are configured.

## Release signing

The Vela interconnect documentation requires the phone app and quick app to have the same package name and signature. This project uses `cn.amakanotwo.qihe`, matching the Vela app. Keep the signing private key outside this repository.

Build a signed release APK with the same PEM key pair used by the Vela quick app:

```sh
AMAKANO_SIGNING_PEM_DIR="../甜蜜女友/sign/release" ./scripts/build-release.sh
```

The script creates a local PKCS#12 keystore and a random keystore password under the Git-ignored `.signing/` directory, runs the unit tests and lint, builds the release APK, and verifies that its signer certificate matches the provided PEM certificate. These local signing files are created with owner-only permissions. The APK is copied to `apk/` for installation and testing.

The release APK is also written to `app/build/outputs/apk/release/app-release.apk`. Gradle refuses to package a release build when signing settings are missing.

## Verification

```sh
./gradlew :app:testDebugUnitTest :app:lint :app:assembleRelease
```

Device pairing, app launch, interconnect messaging, and a full chapter transfer still need to be verified with a Xiaomi phone and paired wearable.

## Dependencies

- [Glasmio](https://github.com/NEORUAA/Glasmio) 0.1.6, Apache-2.0.
- Xiaomi Wearable Android SDK 1.4, supplied as `app/libs/xms-wearable-lib_1.4_release.aar`.
- [Xiaomi Vela interconnect documentation](https://iot.mi.com/vela/quickapp/zh/features/network/interconnect.html).
