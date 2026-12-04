# SKAR_android_photo_categories

**Photo Catalogs** is an Android camera app that sorts photos into named
catalogs as you take them. Each catalog is a folder under `DCIM/`, so the
photos also show up in your normal gallery app.

## Features

- Create catalogs (for example "Receipts" or "Parts") and switch between them
  from the camera screen. Each photo is saved straight to `DCIM/<catalog>/`.
- Flash modes and a **macro** mode for close-ups. If the phone exposes a
  closer-focusing back camera, macro mode uses it. Otherwise it falls back to
  the main camera at 2× zoom, so you can hold the phone further back and still
  focus.
- Browse a catalog's photos in a grid, open them in a zoomable viewer, and
  delete them.
- Removing a catalog only removes it from the app's list. The photos stay in
  `DCIM/`.
- Only needs the camera permission. Photos are written through MediaStore, so
  no storage permission is needed.

Built with Jetpack Compose and CameraX. Requires Android 10 (API 29) or newer.

## Download

Get `SKAR_android_photo_categories.apk` from the [Releases](../../releases) page and open it on your
phone. You may need to allow installing apps from your browser or file
manager.

## Requirements to build

- Android Studio (Koala or newer), **or** command-line: JDK 17 and the
  Android SDK (compileSdk 34) with `ANDROID_HOME` set / `local.properties`
  pointing at it.
- This repository does not include `local.properties` (it's machine-specific
  and gitignored). Opening the project in Android Studio generates it
  automatically. For command-line builds, create it yourself:

  ```bash
  echo "sdk.dir=/path/to/Android/Sdk" > local.properties
  ```

## Build & install

```bash
./gradlew assembleDebug
./gradlew installDebug   # with a device/emulator connected
```

To build the release APK (`app/build/outputs/apk/release/SKAR_android_photo_categories.apk`):

```bash
./gradlew assembleRelease
```

The release APK is signed with the Android debug key, so it installs without
any extra setup. A copy built on a different computer is signed with that
computer's debug key and won't install as an update over this one.

## Using the app

1. Launch **Photo Catalogs** and allow camera access.
2. Tap **New catalog** and give it a name.
3. Take photos. They are saved to the catalog shown in the bar at the top.
   Tap the menu icon to see all catalogs, or tap the thumbnail to see the
   current catalog's photos.

## License

Licensed under the [GNU General Public License v3.0](LICENSE).
