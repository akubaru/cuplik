# Cuplik

Open source Android app: tap a control center tile, circle part of the screen, then copy or share it without saving a screenshot to your gallery.

**Status:** early prototype, not ready for daily use.

- Android 11 or newer
- No internet permission, no analytics
- Uses an accessibility service to take the screenshot and find images on screen, only when you tap the tile

## Build

Needs JDK 21 and the Android SDK.

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## License

[GPL-3.0](LICENSE). Text recognition uses [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) and [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast), both Apache-2.0.
