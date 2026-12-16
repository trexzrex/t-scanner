package com.tscanner

// The tool catalog's own words, in Indonesian and English.
//
// The catalog in Tools.kt keeps its English title and description; this file holds the Indonesian side of the same
// tools, so switching the language in Settings switches the catalog too.

/** Tool id to (Indonesian title, English title). */
internal val TOOL_TITLES: Map<String, Pair<String, String>> = mapOf(
  "scan" to Pair("Pindai Dokumen", "Scan Document"),
  "idPhoto" to Pair("Foto KTP", "ID Photo"),
  "collage" to Pair("Kolase Foto", "Photo Collage"),
  "barcode" to Pair("QR & Barcode", "QR & Barcode"),
  "tableExcel" to Pair("Tabel ke Excel", "Scan Table to Excel"),
  "translate" to Pair("Terjemahkan Teks", "Translate Text"),
  "pdfToPpt" to Pair("PDF ke PowerPoint", "PDF to PowerPoint"),
  "pdfLong" to Pair("PDF ke Gambar Panjang", "PDF to Long Image"),
  "imageToText" to Pair("Gambar ke Teks", "Image to Text"),
  "imageToWord" to Pair("Gambar ke Word", "Image to Word"),
  "imageToExcel" to Pair("Gambar ke Excel", "Image to Excel"),
  "imagesToPpt" to Pair("Gambar ke PowerPoint", "Images to PowerPoint"),
  "officeToPdf" to Pair("Office ke PDF", "Word, Excel & PPT to PDF"),
  "mdToPdf" to Pair("Markdown ke PDF", "Markdown to PDF"),
  "workflow" to Pair("Pembangun Alur PDF", "PDF Workflow Builder"),
  "merge" to Pair("Gabung PDF", "Merge PDFs"),
  "alternate" to Pair("Selang-seling PDF", "Alternate & Mix PDF"),
  "compress" to Pair("Kompres PDF", "Compress PDF"),
  "split" to Pair("Pisah PDF", "Split PDF"),
  "splitText" to Pair("Pisah per Teks", "Split PDF by Text"),
  "splitBookmarks" to Pair("Pisah per Bookmark", "Split PDF by Bookmarks"),
  "splitHalf" to Pair("Pisah Jadi Dua", "Split PDF in Half"),
  "splitSize" to Pair("Pisah per Ukuran", "Split PDF by Size"),
  "organize" to Pair("Atur Halaman", "Organize Pages"),
  "rotate" to Pair("Putar PDF", "Rotate PDF"),
  "flip" to Pair("Cermin PDF", "Flip PDF"),
  "nup" to Pair("Halaman per Lembar", "Multiple Pages Per Sheet"),
  "crop" to Pair("Potong & Ubah Ukuran", "Crop & Resize"),
  "zip" to Pair("PDF ke ZIP", "PDF to ZIP"),
  "fillSign" to Pair("Isi & Tanda Tangan", "Fill & Sign"),
  "watermark" to Pair("Watermark", "Add Watermark"),
  "pageNumbers" to Pair("Nomor Halaman", "Add Page Numbers"),
  "redact" to Pair("Sensor PDF", "Redact PDF"),
  "ocr" to Pair("OCR PDF", "OCR Scanned PDF"),
  "batchOcr" to Pair("OCR Massal", "Batch OCR"),
  "unlock" to Pair("Buka Sandi", "Remove Password"),
  "metadata" to Pair("Detail PDF", "Edit PDF Details"),
  "password" to Pair("Proteksi PDF", "Set Password"),
)

/** The section names, in Indonesian and English, in the same order as [SECTIONS]. */
internal val SECTION_WORDS: List<Pair<String, String>> = listOf(
  Pair("Ambil", "Capture"),
  Pair("Gabung & Pisah", "Combine & split"),
  Pair("Atur Halaman", "Arrange pages"),
  Pair("Isi & Tandai", "Fill & mark up"),
  Pair("Lindungi & Perkecil", "Protect & shrink"),
  Pair("Konversi", "Convert"),
  Pair("Otomatis", "Automate"),
)

/** The tool's description in Indonesian. The English one stays in the catalog, in Tools.kt. */
internal val TOOL_DESCS: Map<String, String> = mapOf(
  "scan" to "Gunakan kamera untuk memindai dokumen apa pun dan ekspor jadi PDF, diproses di perangkat ini.",
  "idPhoto" to "Potong foto potret ke ukuran foto KTP atau paspor dan simpan sebagai JPEG di perangkat ini.",
  "collage" to "Susun hingga enam foto dan simpan sebagai JPEG di perangkat ini.",
  "barcode" to "Baca kode dari kamera langsung atau dari gambar, secara offline.",
  "tableExcel" to "Ambil satu tabel lurus bergaris penuh dari halaman pertama PDF ke spreadsheet yang bisa diedit.",
  "translate" to "Baca teks PDF atau foto secara offline, lalu bandingkan dengan terjemahan yang Anda tempel balik dari aplikasi terjemahan.",
  "pdfToPpt" to "Jadikan setiap halaman PDF sebagai gambar di slide sendiri, menjaga bentuk halaman. Elemen slide tidak bisa diedit satu per satu.",
  "pdfLong" to "Gabungkan semua halaman PDF menjadi satu JPEG panjang, dari atas ke bawah, dengan lebar yang sama.",
  "imageToText" to "Baca teks dari hingga 40 foto dengan OCR di perangkat dan simpan sebagai berkas .txt.",
  "imageToWord" to "Baca foto dengan OCR di perangkat dan simpan teksnya sebagai .docx yang bisa diedit.",
  "imageToExcel" to "Ambil satu tabel lurus bergaris penuh dari foto ke spreadsheet yang bisa diedit.",
  "imagesToPpt" to "Taruh hingga 40 foto di slide, satu gambar per slide, lalu bagikan berkas .pptx-nya.",
  "officeToPdf" to "Ubah .docx, .xlsx atau .pptx menjadi PDF di perangkat ini. Tata letak sederhana ikut terbawa: teks dokumen dan pergantian halaman, nilai lembar, kotak teks dan gambar slide. Format, sel gabungan dan bentuk disederhanakan.",
  "mdToPdf" to "Ubah berkas Markdown (.md) jadi PDF ber halaman: judul, daftar, kutipan dan kode, secara offline.",
  "workflow" to "Pilih satu atau beberapa PDF, lalu rangkai alat apa pun berurutan — gabung, watermark, kompres, pisah dan lainnya sekaligus.",
  "merge" to "Gabungkan beberapa PDF jadi satu dokumen. Atur urutan file sebelum digabung.",
  "alternate" to "Selipkan halaman dari dua atau lebih PDF secara bergantian, satu halaman dari masing-masing.",
  "compress" to "Perkecil foto dan hasil pindai di dalam PDF supaya berkasnya jauh lebih kecil. Teks tetap tajam.",
  "split" to "Pisahkan PDF menjadi halaman-halaman individual atau ambil rentang tertentu.",
  "splitText" to "Mulai berkas baru di setiap halaman yang memuat frasa pilihan Anda.",
  "splitBookmarks" to "Jadikan tiap bab atau bagian bertanda bookmark sebagai berkas PDF tersendiri.",
  "splitHalf" to "Potong PDF jadi dua berkas, atau belah setiap halaman di tengah untuk pindai buku.",
  "splitSize" to "Pecah PDF besar jadi bagian-bagian yang masing-masing tetap di bawah batas ukuran berkas.",
  "organize" to "Putar, hapus, susun ulang, atau atur ulang halaman PDF dengan mudah.",
  "rotate" to "Putar halaman tertentu atau seluruh PDF — 90°, 180°, 270°.",
  "flip" to "Cerminkan setiap halaman PDF secara horizontal, vertikal, atau keduanya.",
  "nup" to "Tempatkan 2, 4, 6, 9 atau 16 halaman PDF di satu lembar untuk menghemat kertas.",
  "crop" to "Pangkas margin otomatis atau tarik sudutnya untuk menyimpan bagian yang Anda mau, atau ubah semua halaman ke ukuran standar (A4, Letter).",
  "zip" to "Kumpulkan beberapa PDF ke dalam satu arsip ZIP terkompresi.",
  "fillSign" to "Ketik langsung di formulir dan taruh gambar tanda tangan Anda di halaman mana pun — formulir asli atau hasil pindai.",
  "watermark" to "Bubuhkan teks miring seperti CONFIDENTIAL atau DRAFT di setiap halaman.",
  "pageNumbers" to "Beri nomor di setiap halaman, di bawah, kiri, tengah atau kanan.",
  "redact" to "Gelapkan nama, nomor, atau apa pun yang bersifat pribadi untuk selamanya, sehingga tidak bisa disalin, dicari, atau dibuka lagi.",
  "ocr" to "Baca teks dalam PDF hasil pindai dan taruh secara tak kasat mata di atas halamannya, sehingga bisa dicari, dipilih dan disalin. Berjalan di perangkat Anda.",
  "batchOcr" to "Jadikan beberapa PDF hasil pindai bisa dicari di perangkat ini. Setiap hasil disimpan terpisah.",
  "unlock" to "Simpan salinan PDF terkunci yang bisa dibuka tanpa sandi dan tanpa batasan.",
  "metadata" to "Ubah judul, penulis, subjek, dan kata kunci yang ditampilkan aplikasi lain dan Drive untuk sebuah PDF.",
  "password" to "Kunci PDF agar meminta kata sandi sebelum dibuka.",
)

/** The tool's title in the current language. */
fun toolTitle(tool: Tool): String {
  val words = TOOL_TITLES[tool.id] ?: return tool.title
  return if (Lang.pref == AppLang.ID) words.first else words.second
}

/** The tool's description in the current language. */
fun toolDesc(tool: Tool): String {
  if (Lang.pref != AppLang.ID) return tool.desc
  return TOOL_DESCS[tool.id] ?: tool.desc
}

/** Action and progress labels for a tool, localized independently from its description. */
fun toolAction(tool: Tool): String = localizedToolKey("tool.action.${tool.id}", tool.cta)
fun toolDoing(tool: Tool): String = localizedToolKey("tool.doing.${tool.id}", tool.doing)

private fun localizedToolKey(key: String, fallback: String): String = tr(key).takeUnless { it == key } ?: fallback

private val TOOL_OPTION_KEYS = mapOf(
  "Compress by" to "tool.option.compressBy", "Level" to "tool.option.level", "Fit under a size" to "tool.option.fitUnderSize",
  "Compression level" to "tool.option.compressionLevel", "Light" to "tool.option.light", "Balanced" to "tool.option.balanced",
  "Strong" to "tool.option.strong", "Fit under (MB)" to "tool.option.fitUnderMb", "Watermark text" to "tool.option.watermarkText",
  "Size" to "tool.option.size", "Small" to "tool.option.small", "Medium" to "tool.option.medium", "Large" to "tool.option.large",
  "Opacity" to "tool.option.opacity", "Position" to "tool.option.position", "Left" to "tool.option.left", "Center" to "tool.option.center",
  "Right" to "tool.option.right", "Format" to "tool.option.format", "Page 1 of N" to "tool.option.page1ofN",
  "Rotate clockwise by" to "tool.option.rotateClockwise", "Mirror" to "tool.option.mirror", "Horizontal" to "tool.option.horizontal",
  "Vertical" to "tool.option.vertical", "Both" to "tool.option.both", "Pages per sheet" to "tool.option.pagesPerSheet",
  "Mode" to "tool.option.mode", "Crop pages" to "tool.option.cropPages", "Resize pages" to "tool.option.resizePages",
  "Page size" to "tool.option.pageSize", "Reverse later files (back sides of a duplex scan)" to "tool.option.reverseLaterFiles",
  "Split into" to "tool.option.splitInto", "Every page" to "tool.option.everyPage", "Custom ranges" to "tool.option.customRanges",
  "Page ranges — one file per range" to "tool.option.pageRanges", "Start a new file at pages containing" to "tool.option.startFileAtPhrase",
  "How to split" to "tool.option.howSplit", "Two files" to "tool.option.twoFiles", "Left | Right" to "tool.option.leftRight", "Top / Bottom" to "tool.option.topBottom",
  "Max size per part (MB)" to "tool.option.maxSizePart", "Pages (leave blank for all)" to "tool.option.pagesAll",
  "Thin lines between pages" to "tool.option.thinLines", "Password" to "tool.option.password", "Type a password" to "tool.option.typePassword",
  "e.g. Invoice No." to "tool.option.exampleInvoice", "e.g. 1, 3-5" to "tool.option.examplePages",
  "Title" to "tool.option.title", "Untitled" to "tool.option.untitled", "Author" to "tool.option.author", "Your name" to "tool.option.yourName",
  "Subject" to "tool.option.subject", "What it's about" to "tool.option.about", "Keywords" to "tool.option.keywords", "invoice, 2026, tax" to "tool.option.keywordExample",
  "Add" to "editor.add", "Retake" to "scan.retake", "Crop" to "review.crop", "Rotate" to "editor.rotate",
  "Filters" to "review.filters", "Adjust" to "review.adjust", "Cleanup" to "review.cleanup", "Markup" to "review.markup",
  "Export" to "review.export", "Resize" to "review.resize", "Reorder" to "review.reorder", "Reset" to "review.reset", "Delete" to "files.delete",
  "Brush" to "review.brush", "Area" to "review.area", "Pen" to "review.pen", "Rectangle" to "review.rectangle", "Ellipse" to "review.ellipse",
  "Text (.txt)" to "review.textFormat", "Long image (.jpg)" to "review.longImage", "JPEG pages (.jpg)" to "review.jpegPages",
  "Original color" to "filter.original", "Auto-color" to "filter.auto", "Light text" to "filter.light", "Grayscale" to "filter.gray",
  "Whiteboard" to "scan.mode.whiteboard", "Even lighting" to "filter.even", "Black & white" to "filter.ink", "Crisp text" to "filter.crisp", "Low ink" to "filter.lowInk",
  "Original size" to "pageSize.original", "A4 Portrait" to "pageSize.a4Portrait", "A4 Landscape" to "pageSize.a4Landscape",
  "A5 Portrait" to "pageSize.a5Portrait", "A5 Landscape" to "pageSize.a5Landscape", "Letter Portrait" to "pageSize.letterPortrait", "Letter Landscape" to "pageSize.letterLandscape",
  "Legal Portrait" to "pageSize.legalPortrait", "Legal Landscape" to "pageSize.legalLandscape",
  "Grid" to "collage.grid", "Stack" to "collage.stack", "Spotlight" to "collage.spotlight", "Square" to "collage.square", "Portrait" to "collage.portrait", "Landscape" to "collage.landscape",
  "None" to "collage.none", "Thin" to "collage.thin", "Wide" to "collage.wide",
)

/** Translate labels supplied by the English tool catalog while preserving values and unknown labels. */
fun toolOptionText(text: String): String = TOOL_OPTION_KEYS[text]?.let(::tr) ?: text

/** The section's name in the current language. */
fun sectionName(index: Int): String {
  val words = SECTION_WORDS.getOrNull(index) ?: return SECTIONS.getOrElse(index) { "" }
  return if (Lang.pref == AppLang.ID) words.first else words.second
}
