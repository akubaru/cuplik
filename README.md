# Cuplik

Open source Android app: tap a control center tile, circle part of the screen, then copy or share it without saving a screenshot to your gallery.

**Status:** working towards 1.0 beta 1. Tapping an image to select it and copying text are still prototype-only.

- Android 11 or newer
- No internet permission, no analytics
- Uses an accessibility service to take the screenshot, only when you tap the tile
- Keeps the last crop in private cache for about an hour, so you can paste it

## Banking apps

Some banking apps refuse to run while any accessibility service is on. Cuplik can keep its service off and switch it on only during a capture. Grant this once per install, from a computer with [adb](https://developer.android.com/tools/releases/platform-tools):

```
adb shell pm grant io.github.akubaru.cuplik android.permission.WRITE_SECURE_SETTINGS
```

The permission lets an app change protected system settings. Cuplik uses it only to switch its own accessibility service on and off.

## Build

Needs JDK 21 and the Android SDK.

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## License

[GPL-3.0](LICENSE). Text recognition uses [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) and [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast), both Apache-2.0.
