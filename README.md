# Cuplik

Open source Android app: tap a control center tile, circle part of the screen, then copy or share it without saving a screenshot to your gallery.

**Status:** working towards 1.0 beta 1. Tapping an image to select it and copying text are still prototype-only.

- Android 11 or newer
- No internet permission, no analytics
- Uses an accessibility service to take the screenshot, only when you tap the tile
- Keeps the last crop in private cache for about an hour, so you can paste it

## Build

Needs JDK 21 and the Android SDK.

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## License

[GPL-3.0](LICENSE). Text recognition uses [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) and [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast), both Apache-2.0.
