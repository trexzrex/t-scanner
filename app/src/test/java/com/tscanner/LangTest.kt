package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app speaks Indonesian or English, and the choice is remembered. */
class LangTest {
  @Test fun storageSummaryUsesTheCurrentLanguageAndFileCount() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("2 file · 284 KB", storageSummary(2, "284 KB"))
      Lang.set(AppLang.EN)
      assertEquals("1 file · 284 KB", storageSummary(1, "284 KB"))
      assertEquals("0 files · 0 B", storageSummary(0, "0 B"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun everyKeyHasBothLanguages() {
    val keys = WORDS.keys
    assertTrue("no words", keys.isNotEmpty())
  }

  @Test
  fun anUnknownKeyFallsBackToItself() {
    assertEquals("nothing.here", tr("nothing.here"))
  }

  @Test
  fun theTwoLanguagesDiffer() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      val id = tr("nav.home")
      Lang.set(AppLang.EN)
      val en = tr("nav.home")
      assertEquals("Beranda", id)
      assertEquals("Home", en)
      assertNotEquals(id, en)
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun noLanguageLeavesAnEmptyWord() {
    for ((key, words) in WORDS) {
      assertTrue("blank key", key.isNotBlank())
      assertTrue("empty Indonesian text: $key", words.first.isNotBlank())
      assertTrue("empty English text: $key", words.second.isNotBlank())
    }
  }

  @Test
  fun invalidPageRangesReportErrorsInTheChosenLanguage() {
    val previous = Lang.pref
    try {
      for ((language, expected) in listOf(
        AppLang.ID to "\"9\" berada di luar halaman 1–3",
        AppLang.EN to "\"9\" is outside pages 1–3"
      )) {
        Lang.set(language)
        try {
          parseRanges("9", 3)
          throw AssertionError("out-of-range page accepted")
        } catch (e: UserError) {
          assertEquals(expected, e.message)
        }
      }
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun aCountFillsTheNumber() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Disematkan · 3", tr("tools.pinned", 3))
      Lang.set(AppLang.EN)
      assertEquals("Pinned · 3", tr("tools.pinned", 3))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun aTextFillsTheQuery() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertTrue(tr("home.noMatch", "gabung").contains("gabung"))
      assertTrue(!tr("home.noMatch", "gabung").contains("%s"))
      Lang.set(AppLang.EN)
      assertTrue(tr("home.noMatch", "merge").contains("merge"))
      assertTrue(!tr("home.noMatch", "merge").contains("%s"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun toolScreenLabelsFollowTheChosenLanguage() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Pilih satu PDF", tr("tool.choosePdf"))
      assertEquals("Pilih PDF", tr("tool.choosePdfs"))
      assertEquals("Penyimpanan Perangkat", tr("tool.deviceStorage"))
      assertEquals("File Aplikasi", tr("tool.appFiles"))
      assertEquals("Pratinjau hasil", tr("tool.previewResult"))
      assertEquals("Gabung PDF", toolTitle(toolById("merge")!!))

      Lang.set(AppLang.EN)
      assertEquals("Choose a PDF", tr("tool.choosePdf"))
      assertEquals("Choose PDFs", tr("tool.choosePdfs"))
      assertEquals("Device Storage", tr("tool.deviceStorage"))
      assertEquals("App Files", tr("tool.appFiles"))
      assertEquals("Preview result", tr("tool.previewResult"))
      assertEquals("Merge PDFs", toolTitle(toolById("merge")!!))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun toolActionsAndOptionsFollowTheChosenLanguage() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Gabungkan PDF", toolAction(toolById("merge")!!))
      assertEquals("Menggabungkan…", tr("tool.doing.merge"))
      TOOLS.forEach { tool ->
        assertTrue("missing Indonesian action for ${tool.id}", toolAction(tool) != tool.cta)
        assertTrue("missing Indonesian progress label for ${tool.id}", toolDoing(tool) != tool.doing)
      }
      assertEquals("Tingkat kompresi", toolOptionText("Compression level"))
      assertEquals("Seimbang", toolOptionText("Balanced"))
      assertEquals("Tambah langkah", tr("tool.editor.workflow"))
      assertEquals("Langkah berjalan dari atas ke bawah. Gabung dan Campur menggabungkan semua file; langkah lain berjalan pada setiap file. Seret gagangnya untuk mengubah urutan. Tambahkan langkah lain:", tr("tool.workflowHelp"))

      Lang.set(AppLang.EN)
      assertEquals("Merge PDFs", toolAction(toolById("merge")!!))
      assertEquals("Merging…", tr("tool.doing.merge"))
      TOOLS.forEach { tool ->
        assertEquals("English action changed for ${tool.id}", tool.cta, toolAction(tool))
        assertEquals("English progress label changed for ${tool.id}", "${tool.doing}…", toolDoing(tool))
      }
      assertEquals("Compression level", toolOptionText("Compression level"))
      assertEquals("Balanced", toolOptionText("Balanced"))
      assertEquals("Add steps", tr("tool.editor.workflow"))
      assertEquals("Steps run top to bottom. Merge and Mix combine all files; other steps run on each file. Drag the handles to reorder. Add another:", tr("tool.workflowHelp"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun onboardingIntroducesTheScannerInBothLanguages() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Pindai dengan mudah", tr("onboarding.scan.title"))
      assertEquals("Ubah dokumen, buku, dan kartu menjadi salinan digital langsung dari kamera.", tr("onboarding.scan.body"))
      assertEquals("Hasil pindai lebih rapi", tr("onboarding.edit.title"))
      assertEquals("Potong halaman otomatis, sesuaikan warna, dan tandai bagian penting.", tr("onboarding.edit.body"))
      assertEquals("Simpan dan bagikan", tr("onboarding.share.title"))
      assertEquals("Simpan sebagai PDF atau ekspor teks, Word, Excel, dan PowerPoint.", tr("onboarding.share.body"))
      assertEquals("Lewati", tr("onboarding.skip"))
      assertEquals("Lanjutkan", tr("onboarding.continue"))
      assertEquals("Mulai memindai", tr("onboarding.finish"))

      Lang.set(AppLang.EN)
      assertEquals("Scan in a moment", tr("onboarding.scan.title"))
      assertEquals("Turn documents, books, and cards into digital copies right from your camera.", tr("onboarding.scan.body"))
      assertEquals("Cleaner scans, ready to use", tr("onboarding.edit.title"))
      assertEquals("Crop pages automatically, adjust color, and mark important details.", tr("onboarding.edit.body"))
      assertEquals("Save and share", tr("onboarding.share.title"))
      assertEquals("Save as PDF or export text, Word, Excel, and PowerPoint.", tr("onboarding.share.body"))
      assertEquals("Skip", tr("onboarding.skip"))
      assertEquals("Continue", tr("onboarding.continue"))
      assertEquals("Start scanning", tr("onboarding.finish"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun scannerModesAndCameraFeedbackFollowTheSelectedLanguage() {
    val previous = Lang.pref
    val modeKeys = listOf("whiteboard", "book", "doc", "slide", "text", "table", "id", "card")
    try {
      Lang.set(AppLang.ID)
      assertEquals(listOf("Papan tulis", "Buku", "Dokumen", "Slide", "Teks", "Tabel", "KTP", "Kartu nama"), modeKeys.map { tr("scan.mode.$it") })
      assertEquals("Kontrol kamera", tr("scan.cameraControls"))
      assertEquals("Zoom", tr("scan.zoom"))
      assertEquals("Eksposur", tr("scan.exposure"))
      assertEquals("Jaga agar seluruh halaman teks tetap di dalam bingkai", tr("scan.hintText"))
      assertEquals("Arahkan seluruh tabel ke dalam bingkai", tr("scan.hintTable"))
      assertEquals("Hasil pindai mungkin buram. Tinjau halaman dan ambil ulang jika teks sulit dibaca.", tr("scan.quality.blurry"))
      assertEquals("Pencahayaan terlalu terang. Turunkan eksposur lalu pindai ulang.", tr("scan.quality.overexposed"))

      Lang.set(AppLang.EN)
      assertEquals(listOf("Whiteboard", "Book", "Document", "Slides", "Text", "Table", "ID card", "Business card"), modeKeys.map { tr("scan.mode.$it") })
      assertEquals("Camera controls", tr("scan.cameraControls"))
      assertEquals("Zoom", tr("scan.zoom"))
      assertEquals("Exposure", tr("scan.exposure"))
      assertEquals("Keep the page of text fully in frame", tr("scan.hintText"))
      assertEquals("Fit the whole table in the frame", tr("scan.hintTable"))
      assertEquals("This scan may be blurry. Review the page and retake it if text looks unclear.", tr("scan.quality.blurry"))
      assertEquals("Too much light. Lower exposure and scan again.", tr("scan.quality.overexposed"))
    } finally {
      Lang.set(previous)
    }
  }

  @Test
  fun everyWordThatTakesAPlaceholderHasOne() {
    for ((key, words) in WORDS) {
      for (text in listOf(words.first, words.second)) {
        if (text.contains("%d")) assertTrue("$key has no %d", text.count { it == '%' } == 1)
        if (text.contains("%s")) assertTrue("$key has no %s", text.count { it == '%' } == 1)
      }
    }
  }

  @Test
  fun viewerEditorAndSupportingScreensUseBothLanguages() {
    val previous = Lang.pref
    try {
      Lang.set(AppLang.ID)
      assertEquals("Halaman 2 dari 8", tr("viewer.page", 2, 8))
      assertEquals("Garis bawah", tr("markup.underline"))
      assertEquals("Ke halaman", tr("editor.goToPage"))
      assertEquals("Buka aplikasi terjemahan", tr("translate.open"))
      assertEquals("Baca tabel", tr("table.read"))
      assertEquals("Salin hasil", tr("common.copyResult"))
      assertEquals("Bersihkan tinta berwarna", tr("review.inkCleanup"))
      assertEquals("Kebijakan Privasi", tr("consent.privacy"))
      assertEquals("Masukkan kata sandi “dokumen” untuk menggunakannya di sini.", tr("tool.passwordPrompt", "dokumen"))
      assertEquals("Judul", toolOptionText("Title"))
      assertEquals("Nama kamu", toolOptionText("Your name"))
      assertEquals("Warna otomatis", toolOptionText("Auto-color"))
      assertEquals("A4 mendatar", toolOptionText("A4 Landscape"))
      assertEquals("2 perubahan", pluralTr(2, "word.change.one", "word.change.many"))
      assertEquals("Temukan Sorot 3 di halaman 2", tr("viewer.findMark", tr("markup.highlight"), 3, 2))

      Lang.set(AppLang.EN)
      assertEquals("Page 2 of 8", tr("viewer.page", 2, 8))
      assertEquals("Underline", tr("markup.underline"))
      assertEquals("Go to page", tr("editor.goToPage"))
      assertEquals("Open translation app", tr("translate.open"))
      assertEquals("Read table", tr("table.read"))
      assertEquals("Copy result", tr("common.copyResult"))
      assertEquals("Colored ink cleanup", tr("review.inkCleanup"))
      assertEquals("Privacy Policy", tr("consent.privacy"))
      assertEquals("Enter the password for “document” to use it here.", tr("tool.passwordPrompt", "document"))
      assertEquals("Title", toolOptionText("Title"))
      assertEquals("Your name", toolOptionText("Your name"))
      assertEquals("Auto-color", toolOptionText("Auto-color"))
      assertEquals("A4 Landscape", toolOptionText("A4 Landscape"))
      assertEquals("2 changes", pluralTr(2, "word.change.one", "word.change.many"))
      assertEquals("Find Highlight 3 on page 2", tr("viewer.findMark", tr("markup.highlight"), 3, 2))
    } finally {
      Lang.set(previous)
    }
  }
}
