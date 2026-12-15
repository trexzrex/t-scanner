# T-Scanner

<p align="center">
  <img src="store-screenshots/play/feature-graphic.png" alt="T-Scanner: 38 PDF tools and a document scanner in one app" width="100%">
</p>

T-Scanner is an Android app for people who deal with paperwork away from a desk.

Point the camera at a page, and it comes back as a clean, searchable PDF. When a PDF needs work — pages out of
order, a signature to add, a file too big to email — there is a tool for that, and 38 of them in total. The whole app
is one download, offline by default, and answerable to nobody: no account, no ads, no telemetry, no server standing
between you and your documents.

## Get the app

Every build is attached to [Releases](https://github.com/trexzrex/t-scanner/releases/latest). Download the file that
matches the phone:

| File | What it is |
|---|---|
| `app-arm64-v8a-release.apk` | 64-bit phones. Smallest file; start here. |
| `app-armeabi-v7a-release.apk` | Older 32-bit phones. |
| `app-universal-release.apk` | Every ABI in one file. Use it if the other two refuse to install. |

Android 7.0 and up. These builds carry the debug signing key for now — if a Play Store copy is on the phone, uninstall
one before installing the other, since the signatures differ.

## What you see

<p align="center">
  <img src="store-screenshots/play/01-home.png" width="24%" alt="Beranda: pinned tools and recent documents">
  <img src="store-screenshots/play/02-scanner.png" width="24%" alt="Kamera: document, book, ID card and whiteboard modes">
  <img src="store-screenshots/play/03-tool-merge.png" width="24%" alt="Merge PDFs">
</p>
<p align="center">
  <img src="store-screenshots/play/05-files.png" width="24%" alt="File: saved, phone and Drive">
  <img src="store-screenshots/play/04-viewer.png" width="24%" alt="In-app PDF viewer">
  <img src="store-screenshots/play/06-settings.png" width="24%" alt="Setting: language, theme, storage">
</p>

## From photo to document

The scanner is the reason the app exists, so it gets the most attention:

- Edge detection runs live in the viewfinder; the shutter fires by itself when the page is steady and square.
- Documents, books (two facing pages in one shot), ID cards (both sides on a single sheet), business cards and
  whiteboards each get their own framing and crop behaviour.
- After the shot: crop, rotate, five filters, brightness and contrast, plus cleanup and markup brushes that accept any
  colour, including one sampled from the page itself.
- Text recognition runs once per saved scan and leaves an invisible layer behind, so a page that was a photo becomes
  something you can search and copy.

## The toolkit

|  |  |
|---|---|
| **Capture** | Scan Document, ID Photo, Photo Collage, QR and Barcode |
| **Join and divide** | Merge, Alternate and Mix, Split, Split by Text, Split by Bookmarks, Split in Half, Split by Size, PDF to ZIP |
| **Page order** | Organize Pages, Rotate, Flip, Multiple Pages per Sheet, Crop and Resize |
| **Sign and mark** | Fill and Sign, Watermark, Page Numbers, Redact, Edit PDF Details |
| **Shrink and lock** | Compress, Scan Table to Excel, Translate Text, OCR, Batch OCR, Remove Password, Set Password |
| **Convert** | PDF to PowerPoint, PDF to Long Image, Image to Text, Image to Word, Image to Excel, Images to PowerPoint, Word/Excel/PPT to PDF, Markdown to PDF |
| **Automate** | Workflow Builder, for chaining tools across a batch of files |

Every tool previews its output before writing anything, and any tool can be pinned to the top of Beranda.

## Files

Saved work lives in three places, shown side by side in the File tab: what the app saved (Saved), every PDF on the
device (Phone), and your own Google Drive. Deleting puts a file in Trash for 30 days, and each document keeps up to
five earlier versions on the phone.

Drive sync is optional. The Drive tab lists PDFs in T-Scanner's folder using the `drive.file` scope.
When a Drive PDF changes, the phone keeps its current version. In the file menu choose **Unduh ke Tersimpan**
to save a separate local copy or replace the local PDF and resume syncing it. **Hanya di Drive** includes files
inside subfolders without a linked copy on this device. Turning sync off leaves files in Drive.

## Language and appearance

Indonesian and English, switched in Pengaturan. Light and dark themes built on a cobalt palette, a frosted bottom bar,
and one hand-drawn icon per tool.

## Privacy in one paragraph

Nothing leaves the phone unless you switch on Drive sync, and then only to your own Drive. There is no analytics SDK,
no crash reporter, no advertising ID and no account. The full policy, including the terms, is at
**https://trexzrex.github.io/t-scanner/**. Questions and bugs: [issues](https://github.com/trexzrex/t-scanner/issues).

## Working on it

JDK 17 plus Android SDK 36 with extension 19. Android Studio, or the command line:

```bash
./gradlew :app:assembleDebug            # APK for testing
./gradlew :app:testReleaseUnitTest      # geometry and text logic, JVM only
./gradlew :app:connectedDebugAndroidTest -PsideBySide   # the app on a phone, next to your real copy
./gradlew :app:assembleRelease -PallAbis                # one APK per ABI plus universal
```

Release builds look for an upload key in `~/.gradle/gradle.properties` (`PDF_TOOLS_UPLOAD_STORE_FILE`,
`PDF_TOOLS_UPLOAD_STORE_PASSWORD`, `PDF_TOOLS_UPLOAD_KEY_ALIAS`, `PDF_TOOLS_UPLOAD_KEY_PASSWORD`). With none, they are
signed by the debug key. Drive sync additionally needs an Android OAuth client registered for the package name and
signing SHA-1.

Source layout:

```
app/src/main/java/com/tscanner/     one flat package, named by what each file does
  Theme.kt  Kit.kt                   palette, type, shared widgets
  Lang.kt                            both languages, side by side
  Tools.kt  ToolIcons.kt  ToolText.kt
  HomeScreen.kt  Home.kt
  DocCamera.kt  DocVision.kt  Scanner.kt  Review.kt  ScanModel.kt
  Pdf.kt  PdfRender.kt  ToolScreen.kt  PageEditors.kt
  Viewer.kt
  Storage.kt  Files.kt  Backup.kt
tools/                               icon sources and the generator scripts
site/  docs/                         landing page and policy page
store-screenshots/                   artwork for listings
```

## Standing on

Jetpack Compose, Jetpack PDF, CameraX, PdfBox-Android, OpenCV with the DocAligner page model, and ML Kit text
recognition. Per-project licences are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Licence

MIT — see [LICENSE](LICENSE).
