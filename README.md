<p align="center">
  <img src="store-screenshots/play/feature-graphic.png" alt="T-Scanner: 38 PDF tools and a document scanner in one app" width="100%">
</p>

<h1 align="center">T-Scanner</h1>

<p align="center">
  A document scanner and 38 PDF tools in one Android app.<br>
  Everything runs on the phone. No ads, no account, nothing to upload.
</p>

<p align="center">
  <a href="https://github.com/trexzrex/t-scanner/releases/latest"><b>Download the APK</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/trexzrex/t-scanner/releases">All releases</a>
  &nbsp;·&nbsp;
  <a href="https://trexzrex.github.io/t-scanner/">Privacy policy</a>
</p>

<p align="center">
  <a href="https://github.com/trexzrex/t-scanner/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/trexzrex/t-scanner?label=release&color=254FC3"></a>
  <img alt="Android 7 and newer" src="https://img.shields.io/badge/Android-7%2B-7EA6FF?logo=android&logoColor=white">
  <img alt="Kotlin 2.2" src="https://img.shields.io/badge/Kotlin-2.2-254FC3?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose, Material 3" src="https://img.shields.io/badge/Compose-Material%203-1C2839">
  <img alt="MIT licence" src="https://img.shields.io/badge/licence-MIT-254FC3">
  <img alt="No ads, no tracking" src="https://img.shields.io/badge/ads-none-7EA6FF">
  <a href="https://github.com/trexzrex/t-scanner/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/trexzrex/t-scanner/total?label=downloads&color=4C5B70"></a>
</p>

## Install

Take one file from the [latest release](https://github.com/trexzrex/t-scanner/releases/latest):

| APK | Use it when |
|---|---|
| `app-universal-release.apk` | You are not sure. Works on any phone, biggest download. |
| `app-arm64-v8a-release.apk` | A phone from the last few years. Smallest download. |
| `app-armeabi-v7a-release.apk` | An older 32-bit phone. |

Android 7.0 or newer. Current builds are signed with the app's debug key; a copy from Google Play carries a different
signature, so remove one before installing the other.

## A look inside

| Beranda | Kamera | Tools |
|:-:|:-:|:-:|
| <img src="store-screenshots/play/01-home.png" width="240" alt="Beranda: greeting, search, pinned tools and recent documents"> | <img src="store-screenshots/play/02-scanner.png" width="240" alt="Kamera: document, book, ID card, business card and whiteboard modes"> | <img src="store-screenshots/play/03-tool-merge.png" width="240" alt="Merge PDFs with a picker for device storage and app files"> |

| File | PDF viewer | Setting |
|:-:|:-:|:-:|
| <img src="store-screenshots/play/05-files.png" width="240" alt="File: saved scans, phone storage and Google Drive"> | <img src="store-screenshots/play/04-viewer.png" width="240" alt="In-app PDF viewer with text selection"> | <img src="store-screenshots/play/06-settings.png" width="240" alt="Setting: language, theme and storage"> |

## What it does

### Scan
- Live edge detection while you point the camera, with auto or manual capture, torch and camera flip.
- Five modes: document, book (two pages per shot), ID card (front and back on one sheet), business card, whiteboard.
- Crop, rotate, five filters, brightness and contrast, plus cleanup and markup brushes in any colour.
- OCR writes an invisible text layer into every saved scan, so it can be searched and copied later.

### 38 tools
Each tool has a hand-drawn icon of its own and can preview the result before anything is saved.

| Group | Tools |
|---|---|
| Capture | Scan Document · ID Photo · Photo Collage · QR & Barcode |
| Combine and split | Merge · Alternate & Mix · Split · Split by Text · Split by Bookmarks · Split in Half · Split by Size · PDF to ZIP |
| Arrange pages | Organize Pages · Rotate · Flip · Multiple Pages per Sheet · Crop & Resize |
| Fill and mark up | Fill & Sign · Watermark · Page Numbers · Redact · Edit PDF Details |
| Protect and shrink | Compress · Scan Table to Excel · Translate Text · OCR · Batch OCR · Remove Password · Set Password |
| Convert | PDF to PowerPoint · PDF to Long Image · Image to Text · Image to Word · Image to Excel · Images to PowerPoint · Word, Excel and PPT to PDF · Markdown to PDF |
| Automate | PDF Workflow Builder — chain tools and run them across many files in one go |

Pin the tools you reach for most and they wait at the top of Beranda.

### Read and keep
- In-app viewer with smooth zoom, text selection and copy, search with highlights, links, thumbnails, page jump and a
  fast scroller. Encrypted PDFs open with their password.
- Files tab with three sources: Saved, Phone and Google Drive, plus Trash for anything you delete by accident.
- Optional two-way sync with your own Drive (the `drive.file` scope — the app only sees files it created).

### Language and look
- Indonesian and English, switchable in Pengaturan → Bahasa.
- Light and dark Cobalt themes, frosted tab bar, grain-tinted surfaces.

## Privacy

Every tool, the scanner and the text recognition run on the device. A file leaves the phone only when you switch on
Google Drive sync, and then only to your own Drive. There is no analytics, no advertising and no account.

The full text is published at **https://trexzrex.github.io/t-scanner/**. Questions go to the
[issue tracker](https://github.com/trexzrex/t-scanner/issues).

## Build it

Needs JDK 17 and the Android SDK with compile SDK 36 and SDK extension 19. Android Studio works too.

```bash
./gradlew :app:assembleDebug      # debug APK in app/build/outputs/apk/debug
./gradlew :app:installRelease     # release build on a connected phone
./gradlew :app:assembleRelease -PallAbis   # one APK per ABI plus a universal one
```

The upload key is read from `~/.gradle/gradle.properties` and never lives in the repo:

```properties
PDF_TOOLS_UPLOAD_STORE_FILE=/path/to/upload.jks
PDF_TOOLS_UPLOAD_STORE_PASSWORD=…
PDF_TOOLS_UPLOAD_KEY_ALIAS=…
PDF_TOOLS_UPLOAD_KEY_PASSWORD=…
```

Without those, release builds fall back to the debug key. Google Drive sync also needs an Android OAuth client for the
app's package name and signing SHA-1 in Google Cloud.

## Test it

```bash
./gradlew :app:testReleaseUnitTest                     # page geometry and text, on the JVM
./gradlew :app:connectedDebugAndroidTest -PsideBySide  # every tool and the viewer, on a phone
```

`-PsideBySide` installs the test copy as `com.tscanner.test`, so a test run never touches your real files.

## Inside the repo

```
app/src/main/java/com/tscanner/
  Theme.kt, Kit.kt         colours, type, shared components
  Lang.kt                  every string in Indonesian and English
  Tools.kt                 the tool catalogue
  ToolIcons.kt             38 icons, one path each
  HomeScreen.kt            Beranda
  Home.kt                  the Tools catalogue
  Scanner.kt, Review.kt, ScanModel.kt, DocCamera.kt, DocVision.kt
  Pdf.kt, PdfRender.kt     the PDF engine
  ToolScreen.kt, PageEditors.kt
  Viewer.kt                in-app viewer
  Storage.kt, Files.kt, Backup.kt
tools/                     icon sources and build scripts
site/, docs/               landing page and privacy policy
store-screenshots/         Play Store artwork
```

## Credits

Built with Jetpack Compose, Jetpack PDF, CameraX, PdfBox-Android, OpenCV, ML Kit and the DocAligner page-detection
model. [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) lists every project and its licence.

## Licence

[MIT](LICENSE) © 2026 T-Scanner
