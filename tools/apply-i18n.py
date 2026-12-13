"""Apply the Indonesian/English words to the app's five main tabs.

Every pair here replaces one English literal with a call to `tr`, so switching the
language in Settings changes the whole tab at once. The script fails loudly when a
literal is missing or appears more often than expected, so it never edits blindly.
"""

import io
import os
import re
import sys

APP = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "app", "src", "main", "java", "com", "tscanner")

# --------------------------------------------------------------------------------------
# The words that are missing from Lang.kt
#
# A key with one hole uses %s (text) or %d (number), because `tr` fills those directly.
# A key with more than one hole uses %1, %2, ... and is read with `tr(key, a, b)`.
# --------------------------------------------------------------------------------------

KEYS = [
    # The words the app used before this batch
    ("nav.home", "Beranda", "Home"),
    ("nav.tools", "Tools", "Tools"),
    ("nav.camera", "Kamera", "Camera"),
    ("nav.files", "File", "Files"),
    ("nav.settings", "Setting", "Settings"),
    ("home.search", "Cari dokumen", "Search documents"),
    ("home.shortcuts", "Pintasan", "Shortcuts"),
    ("home.recent", "Dokumen terbaru", "Recent documents"),
    ("home.seeAll", "Lihat semua", "See all"),
    ("home.noMatch", "Tidak ada alat yang cocok dengan \"%s\".", "No tool matches \"%s\"."),
    ("home.onPhone", "Di perangkat ini", "On this phone"),
    ("home.openFile", "Buka %s", "Open %s"),
    ("home.greeting.morning", "Selamat pagi!", "Good morning!"),
    ("home.greeting.afternoon", "Selamat siang!", "Good afternoon!"),
    ("home.greeting.evening", "Selamat malam!", "Good evening!"),
    ("tools.subtitle", "%d alat PDF dan gambar", "%d PDF and image tools"),
    ("tools.search", "Cari alat...", "Search tools..."),
    ("tools.all", "Semua", "All"),
    ("tools.files", "Alat berkas", "File tools"),
    ("tools.allFiles", "Lihat semua", "See all"),
    ("tools.pinned", "Disematkan · %d", "Pinned · %d"),
    ("tools.noMatch", "Tidak ada alat yang cocok dengan \"%s\".", "No tool matches \"%s\"."),
    ("files.title", "File", "Files"),
    ("files.saved", "Tersimpan", "Saved"),
    ("files.phone", "Perangkat", "Phone"),
    ("files.drive", "Drive", "Drive"),
    ("files.trash", "Sampah", "Trash"),
    ("files.search", "Cari file...", "Search files..."),
    ("files.searchPhone", "Cari PDF di perangkat ini...", "Search PDFs on this phone..."),
    ("files.all", "Semua file", "All files"),
    ("files.folders", "Folder", "Folders"),
    ("files.folderName", "Nama folder", "Folder name"),
    ("files.newFolder", "Folder baru", "New folder"),
    ("files.create", "Buat", "Create"),
    ("files.createFolder", "Buat folder", "Create a folder"),
    ("files.rename", "Ganti nama", "Rename"),
    ("files.renameFile", "Ganti Nama File", "Rename File"),
    ("files.renameFolder", "Ganti Nama Folder", "Rename Folder"),
    ("files.fileName", "Nama file", "File name"),
    ("files.save", "Simpan", "Save"),
    ("files.delete", "Hapus", "Delete"),
    ("files.share", "Bagikan", "Share"),
    ("files.move", "Pindahkan ke folder", "Move to folder"),
    ("files.moveFile", "Pindahkan File", "Move File"),
    ("files.allRoot", "Semua File (Akar)", "All Files (Root)"),
    ("files.moveOut", "Pindahkan keluar dari folder ini", "Move out of this folder"),
    ("files.versionHistory", "Riwayat versi", "Version history"),
    ("files.saveWord", "Simpan sebagai Word", "Save as Word doc"),
    ("files.saveJpeg", "Simpan sebagai JPEG", "Save as JPEG"),
    ("files.editScan", "Edit hasil pindai", "Edit scan"),
    ("files.inDrive", "Di Google Drive", "In Google Drive"),
    ("files.driveSync", "Tersinkron dengan Google Drive", "Synced with Google Drive"),
    ("files.pdfsOnPhone", "Semua PDF di perangkat ini", "Every PDF on this phone"),
    ("files.trashHint", "Pulihkan file dan folder yang dihapus",
     "Restore deleted files and folders"),
    ("files.emptyFolder", "Folder ini kosong", "This folder is empty"),
    ("files.noFiles", "Belum ada file", "No files yet"),
    ("files.outsideFolder",
     "File yang disimpan di luar folder akan muncul di sini.",
     "Files you save outside a folder appear here."),
    ("files.scanDoc", "Pindai dokumen", "Scan a document"),
    ("files.browseTools", "Lihat alat", "Browse tools"),
    ("files.noFolders",
     "Belum ada folder. Buat folder dulu untuk menata file.",
     "No folders exist yet. Create a folder first to organize files."),
    ("files.cancel", "Batal", "Cancel"),
    ("files.filter.all", "Semua", "All"),
    ("files.filter.recent", "Terbaru", "Recent"),
    ("files.filter.large", "5 MB+", "5 MB+"),
    ("files.filter.onPhone", "Di perangkat ini", "On this phone"),
    ("files.filter.driveOnly", "Hanya di Drive", "Only in Drive"),
    ("files.emptyFolderBody",
     "Pindahkan file ke folder ini atau buat PDF baru di dalamnya.",
     "Move files into this folder or generate new PDFs."),
    ("files.noFilesBody",
     "PDF yang kamu gabung, pisah, kompres, atau pindai tersimpan di sini, supaya bisa "
     "kamu bagikan lagi nanti.",
     "PDFs you merge, split, compress or scan are saved here, so you can share them again "
     "later."),
    ("files.backAll", "Kembali ke Semua File", "Back to All Files"),
    ("phone.title", "PDF di perangkat ini", "PDFs on this phone"),
    ("phone.subtitle", "Semua PDF di perangkat ini", "Every PDF on this phone"),
    ("phone.allowTitle", "Izinkan akses file", "Allow access to files"),
    ("phone.allowBody",
     "Izinkan akses sekali, lalu semua PDF di perangkat ini (Downloads, WhatsApp, "
     "Documents) muncul di sini dan bisa dicari. Tidak ada yang keluar dari perangkat.",
     "Allow access to your files once, and every PDF on this phone (Downloads, WhatsApp, "
     "Documents) shows up here, searchable. Nothing leaves your phone."),
    ("phone.allowCta", "Izinkan akses", "Allow access"),
    ("phone.browseCta", "Cari PDF", "Browse for a PDF"),
    ("phone.legacyBody",
     "Pilih PDF dari file perangkat dan langsung terbuka di sini.",
     "Pick a PDF from your phone's files and it opens right here."),
    ("phone.looking", "Mencari PDF.", "Looking for PDFs."),
    ("phone.none", "Tidak ada PDF di perangkat ini.", "No PDFs found on this phone."),
    ("phone.noMatch", "Tidak ada PDF yang cocok dengan \"%s\".", "No PDFs match \"%s\"."),
    ("phone.rescan", "Pindai ulang", "Rescan"),
    ("phone.scanning", "Memindai…", "Scanning…"),
    ("settings.language", "Bahasa aplikasi", "App language"),
    ("settings.title", "Setting", "Settings"),
    ("settings.appearance", "Tampilan", "Appearance"),
    ("settings.storage", "Penyimpanan", "Storage"),
    ("settings.scanning", "Pemindaian", "Scanning"),
    ("settings.drive", "Google Drive", "Google Drive"),
    ("settings.privacy", "Privasi", "Privacy"),
    ("settings.about", "Tentang", "About"),
    ("settings.theme.system", "Sistem", "System"),
    ("settings.theme.light", "Terang", "Light"),
    ("settings.theme.dark", "Gelap", "Dark"),
    ("settings.savedFiles", "File tersimpan", "Saved files"),
    ("settings.spaceUsed", "Ruang terpakai", "Space used"),
    ("settings.deleteAll", "Hapus semua file tersimpan", "Delete all saved files"),
    ("settings.scanSearchable", "Pindai hasil scan dapat dicari", "Make scans searchable"),
    ("settings.version", "Versi", "Version"),
    ("settings.engine", "Mesin PDF", "PDF engine"),
    ("settings.terms", "Kebijakan Privasi & Ketentuan", "Privacy Policy & Terms"),
    ("settings.onPhone", "Diproses di perangkat ini", "Processed on this phone"),
    ("settings.offline", "Bekerja offline", "Works offline"),
    ("settings.offlineBody",
     "Tidak perlu akun untuk memakai alat PDF. Sinkronisasi Drive butuh koneksi.",
     "No account needed to use the PDF tools. Drive sync needs a connection."),
    ("settings.onPhoneBody",
     "PDF hanya disinkronkan bila Google Drive diaktifkan. Sampah lokal dan riwayat versi "
     "tidak disinkronkan.",
     "PDFs sync only if you enable Google Drive. Local Trash and version history are not "
     "synced."),
    ("trash.expire", "Item lokal kedaluwarsa setelah 30 hari.",
     "Local items expire after 30 days."),
    ("trash.empty", "Sampah kosong.", "Nothing in Trash."),
    ("trash.deleted", "Dihapus %s · Ketuk untuk memulihkan", "Deleted %s · Tap to restore"),
    ("trash.latest", "Versi sebelumnya terbaru", "Latest previous version"),
    ("trash.previous", "Versi sebelumnya %d", "Previous version %d"),
    ("trash.noVersions",
     "Belum ada versi sebelumnya. Menyimpan perubahan pada hasil pindai atau anotasinya "
     "menyimpan PDF sebelumnya.",
     "No previous versions. Saving changes to this scan or its markup keeps the previous "
     "PDF."),
    ("trash.restore", "Pulihkan", "Restore"),
    ("trash.restoreTitle", "Pulihkan versi ini?", "Restore this version?"),
    ("trash.restoreBody", "PDF saat ini tetap ada di riwayat versi.",
     "The current PDF will be kept in version history."),

    # Files
    ("files.opFailed", "Operasi file gagal.", "File operation failed."),
    ("files.noMatchFiles", "Tidak ada file yang cocok", "No matching files"),
    ("files.summaryAcross", "%1$d file di %2$d folder · %3$s di perangkat ini",
     "%1$d files across %2$d folders · %3$s on this phone"),
    ("files.summaryFiles", "%1$d file · %2$s di perangkat ini",
     "%1$d files · %2$s on this phone"),
    ("files.folderHint", "Masukkan nama folder ini", "Enter a name for this folder"),
    ("files.deleteFileTitle", "Hapus file ini?", "Delete this file?"),
    ("files.toTrashTitle", "Pindahkan ke Sampah?", "Move to Trash?"),
    ("files.toTrashBody", "\"%s\" bisa dipulihkan dari Sampah lokal selama 30 hari.",
     "\"%s\" can be restored from local Trash for 30 days."),
    ("files.deleteFolderTitle", "Hapus folder?", "Delete folder?"),
    ("files.deleteFolderBody", "\"%1$s\" dan %2$s di dalamnya", "\"%1$s\" and %2$s inside"),
    ("files.trashFolderTitle", "Pindahkan folder ke Sampah?", "Move folder to Trash?"),
    ("files.trashFolderBody", "\"%s\" dan isinya bisa dipulihkan selama 30 hari.",
     "\"%s\" and its contents can be restored for 30 days."),
    ("files.noMatchNamed", "Tidak ada file yang cocok dengan \"%s\".", "No files match \"%s\"."),
    ("files.more", "Lainnya", "More"),
    ("files.renameBody", "Ganti nama \"%s\"", "Rename \"%s\""),
    ("files.alsoInDrive", "%s juga ada di Google Drive kamu.",
     "%s is also in your Google Drive."),
    ("files.trashLocal", "Pindahkan ke Sampah lokal saja", "Move to local Trash only"),
    ("files.trashBoth", "Pindahkan ke Sampah di ponsel dan Drive",
     "Move to Trash on phone and Drive"),
    ("files.trashBothBody",
     "Ponsel hanya menyimpan salinan Drive; kamu bisa mengunduhnya lagi dari Files → "
     "Google Drive. Pindahkan ke Sampah di ponsel dan Drive akan memindahkan salinan "
     "Drive ke Sampah Drive selama 30 hari.",
     "Phone only keeps the Drive copy; you can download it again from Files → Google "
     "Drive. Phone and Drive moves the Drive copy to Drive's Trash for 30 days."),
    ("files.openFolder", "Buka %s", "Open %s"),
    ("files.toTrashAction", "Pindahkan ke Sampah", "Move to Trash"),
    ("files.convertFail", "Tidak bisa mengubah PDF ini", "Couldn’t convert this PDF"),
    ("files.convertFailBody", " mungkin terlindungi kata sandi atau rusak.",
     "It may be password-protected or damaged."),
    ("files.savingWord", "Menyimpan sebagai Word…", "Saving as Word doc…"),
    ("files.savingJpeg", "Menyimpan sebagai JPEG…", "Saving as JPEG…"),
    ("files.savingBody", "Setiap halaman dikonversi di perangkat ini.",
     "Every page is converted on this phone."),
    ("files.somethingWrong", "Terjadi kesalahan.", "Something went wrong."),
    ("files.savedWord", "Dokumen Word tersimpan", "Word doc saved"),
    ("files.savedJpegs", "JPEG tersimpan", "JPEGs saved"),
    ("files.savedJpeg", "JPEG tersimpan", "JPEG saved"),
    ("files.savedBody", "%1$s · %2$s · di Files", "%1$s · %2$s · in Files"),
    ("files.open", "Buka", "Open"),
    ("files.openInApp", "Di aplikasi Word atau dokumen kamu", "In your Word or docs app"),
    ("files.openZip", "ZIP dengan satu JPEG per halaman", "A ZIP with one JPEG per page"),
    ("files.openGallery", "Di galeri atau aplikasi foto kamu", "In your gallery or photo app"),
    ("files.saveToDevice", "Simpan ke perangkat", "Save to device"),
    ("files.pickFolder", "Pilih folder, seperti Downloads", "Pick a folder, like Downloads"),
    ("files.savedTo", "Tersimpan ke %s", "Saved to %s"),
    ("files.saveToDrive", "Simpan ke Google Drive", "Save to Google Drive"),
    ("files.driveFolder", "Folder PDF Tools · %s", "PDF Tools folder · %s"),
    ("files.driveOff", "Nyalakan sinkronisasi Drive di Setting dulu",
     "Turn on Drive sync in Settings first"),
    ("files.uploaded", "Unggah ke PDF Tools di Drive kamu", "Uploaded to PDF Tools in your Drive"),
    ("files.shareBody", "Kirim ke aplikasi atau kontak", "Send to an app or contact"),
    ("files.driveOffTitle", "Sinkronisasi Google Drive mati", "Google Drive sync is off"),
    ("files.driveOffBody",
     "Nyalakan supaya PDF dan folder kamu sama di perangkat ini dan di Google Drive "
     "milikmu sendiri.",
     "Turn it on to keep your PDFs and folders the same on this phone and in your own "
     "Google Drive."),
    ("files.turnOnSettings", "Nyalakan di Setting", "Turn on in Settings"),
    ("files.downloading", "Mengunduh %1$d dari %2$d.", "Downloading %1$d of %2$d."),
    ("files.downloadingShort", "Mengunduh…", "Downloading…"),
    ("files.cancelSelection", "Batalkan pilihan", "Cancel selection"),
    ("files.selected", "%s dipilih", "%s selected"),
    ("files.toDownload", "%1$s untuk diunduh%2$s", "%1$s to download%2$s"),
    ("files.alreadyHere", " · %d sudah ada di sini", " · %d already here"),
    ("files.onPhoneHere", "Sudah ada di perangkat ini", "Already on this phone"),
    ("files.download", "Unduh", "Download"),
    ("files.syncing", "Menyinkron…", "Syncing…"),
    ("files.syncNow", "Sinkron sekarang", "Sync now"),
    ("files.noneHere", "Tidak ada file %s di sini.", "No %s files here."),
    ("files.deselect", "Batalkan semua", "Deselect"),
    ("files.selectAll", "Pilih semua", "Select all"),
    ("files.onPhoneTag", " · Di perangkat ini", " · On this phone"),
    ("files.driveNoMatch", "Tidak ada file Drive yang cocok dengan \"%s\".",
     "No Drive files match \"%s\"."),
    ("files.driveFolderEmpty", "Folder ini belum punya PDF di Drive.",
     "This folder has no PDFs in Drive yet."),
    ("files.driveEmpty", "Belum ada PDF di folder Drive kamu.",
     "No PDFs in your Drive folder yet."),
    ("files.downloadAll", "Unduh semua", "Download all"),
    ("files.renamedBody", "Diganti nama di Drive dan di perangkat ini.",
     "Renamed in Drive and on this phone."),
    ("files.deleteFolderDrive",
     "\"%1$s\" dan %2$s di dalamnya masuk ke Sampah Drive selama 30 hari, dan dihapus "
     "dari perangkat ini.",
     "\"%1$s\" and %2$s inside go to Drive's Trash for 30 days, and are deleted from "
     "this phone."),
    ("files.pickHint", "Ketuk file untuk menambah atau menghapus.",
     "Tap files to add or remove them."),
    ("files.holdHint", "Tekan lama file untuk memilih beberapa.",
     "Hold a file to pick several."),
    ("files.driveLabel", "Google Drive", "Google Drive"),
    # Settings
    ("settings.deleting", "Menghapus…", "Deleting…"),
    ("settings.opening", "Membuka PDF", "Opening PDFs"),
    ("settings.scanSearchableBody",
     "Membaca teks saat kamu menyimpan hasil pindai, supaya bisa dicari dan disalin. "
     "Berjalan di perangkat ini; menyimpan sedikit lebih lama.",
     "Reads the text when you save a scan, so you can search and copy it. Runs on this "
     "phone; saving takes a little longer."),
    ("settings.driveTitle", "Sinkronkan PDF dengan Google Drive",
     "Sync PDFs with Google Drive"),
    ("settings.driveSubtitle", "Sinkron dua arah opsional untuk PDF tersimpan",
     "Optional two-way sync for saved PDFs"),
    ("settings.deleteAllTitle", "Hapus semua file tersimpan?", "Delete all saved files?"),
    ("settings.deleteAllBody",
     "File tersimpan, Sampah lokal, dan riwayat versi akan dihapus permanen dari "
     "perangkat ini. Salinan di Google Drive dan PDF yang kamu pakai sebagai masukan "
     "tetap disimpan.",
     "Saved files, local Trash and version history will be permanently removed from "
     "this phone. Copies in Google Drive and the PDFs you picked as input are kept."),
    ("settings.deleteAllAction", "Hapus semua", "Delete all"),
    ("settings.driveConfirmTitle", "Sinkronkan dengan Google Drive?",
     "Sync with Google Drive?"),
    ("settings.driveConfirmBody",
     "PDF tersimpan dan nama foldernya disinkronkan dengan akun yang kamu pilih. "
     "Perubahan, termasuk penghapusan, bisa tersinkron dua arah. Sampah lokal dan "
     "riwayat versi tetap di perangkat ini.",
     "Saved PDFs and their folder names sync with the account you choose. Changes, "
     "including deletions, can sync both ways. Local Trash and version history stay on "
     "this phone."),
    ("settings.chooseAccount", "Pilih akun", "Choose account"),
    ("settings.driveOffTitle", "Matikan sinkronisasi Drive?", "Turn off Drive sync?"),
    ("settings.driveOffBody",
     "File yang ada tetap di perangkat ini dan di Google Drive.",
     "Existing files stay on this phone and in Google Drive."),
    ("settings.turnOff", "Matikan", "Turn off"),
    ("settings.driveStatus", "Status", "Status"),
    ("settings.driveSyncing", "Menyinkron…", "Syncing…"),
    ("settings.driveAttention", "Perlu perhatian", "Needs attention"),
    ("settings.driveSynced", "Tersinkron · %s", "Synced · %s"),
    ("settings.driveNotYet", "Belum pernah disinkron", "Not synced yet"),
    ("settings.syncNow", "Sinkron sekarang", "Sync now"),
    ("settings.changeAccount", "Ganti akun", "Change account"),
    # Tools
    ("tools.discardTitle", "Buang %s?", "Discard %s?"),
    ("tools.discardBody",
     "%s yang kamu pilih dan setelan yang kamu ubah akan dihapus. File aslinya tidak "
     "disentuh.",
     "The %s you picked and the options you set will be cleared. Your files "
     "themselves aren't touched."),
    ("tools.discard", "Buang", "Discard"),
    ("tools.continue", "Lanjutkan %s", "Continue %s"),
    ("tools.stillOpen", "Masih terbuka · %s", "Still open · %s"),
    ("tools.open", "Buka", "Open"),
    ("tools.unpin", "Lepas %s", "Unpin %s"),
    ("tools.pin", "Sematkan %s ke atas", "Pin %s to the top"),
    # Scanner
    ("scan.somethingWrong", "Terjadi kesalahan.", "Something went wrong."),
    ("scan.saveTitle", "Simpan hasil pindai ini?", "Save this scan?"),
    ("scan.saveTitleEdited", "Simpan perubahanmu?", "Save your changes?"),
    ("scan.saveBody", "%d halaman, belum disimpan sebagai PDF.",
     "%d pages, not saved as a PDF yet."),
    ("scan.saveBodyEdited", "Kamu mengubah hasil pindai ini setelah PDF-nya disimpan.",
     "You edited this scan after saving the PDF."),
    ("scan.updatePdf", "Perbarui PDF", "Update PDF"),
    ("scan.savePdf", "Simpan PDF", "Save PDF"),
    ("scan.keepDraft", "Simpan sebagai draf", "Keep as draft"),
    ("scan.discardChanges", "Buang perubahan", "Discard changes"),
    ("scan.discardScan", "Buang hasil pindai", "Discard scan"),
    ("scan.draftHint",
     "Draf tersimpan di Pindai → Pindai terbaru, bahkan setelah aplikasi ditutup.",
     "Drafts stay in Scan → Recent scans, even after closing the app."),
    ("scan.unsavedTitle", "Lanjutkan hasil pindai yang belum disimpan?",
     "Continue your unsaved scan?"),
    ("scan.continueEditing", "Lanjutkan penyuntingan", "Continue editing"),
    ("scan.startNew", "Mulai pindai baru", "Start a new scan"),
    ("scan.discardItsChanges", "Buang perubahannya", "Discard its changes"),
    ("scan.discardIt", "Buang", "Discard it"),
    ("scan.spreadImage", "Spread buku yang tertangkap", "Captured book spread"),
    ("scan.saveFail", "Tidak bisa menyimpan PDF", "Couldn’t save the PDF"),
    ("scan.captureFail", "Tidak bisa mengambil foto. Coba lagi.",
     "Couldn’t take photo. Try again."),
    ("scan.addPagesFail",
     "Tidak bisa menambah halaman. Coba lagi atau ambil ulang spread-nya.",
     "Couldn’t add pages. Try again or retake the spread."),
    ("scan.busy", "Mengambil foto…", "Capturing…"),
    ("scan.hintBook", "Putar ponsel ke samping dan masukkan kedua halaman",
     "Turn your phone sideways and fit both pages"),
    ("scan.hintWhiteboard", "Masukkan seluruh papan tulis ke dalam bingkai",
     "Fit the whole whiteboard in the frame"),
    ("scan.hintIdFront", "Ambil sisi depan kartu", "Capture the front of the card"),
    ("scan.hintIdBack", "Balik kartu dan ambil sisi belakangnya",
     "Turn the card over and capture the back"),
    ("scan.hintLine", "Sejajarkan halaman lalu ketuk tombol rana",
     "Line up the page and tap the shutter"),
    ("scan.steady", "Tahan sebentar", "Hold steady"),
    ("scan.capturingSteady", "Mengambil foto… tahan stabil", "Capturing… hold steady"),
    ("scan.notFound", "Dokumen tidak ditemukan. Ambil manual.",
     "No document found. Capture manually."),
    ("scan.looking", "Mencari dokumen", "Looking for document"),
    ("scan.close", "Tutup", "Close"),
    ("scan.retakePage", "Ambil ulang halaman", "Retake page"),
    ("scan.recentScans", "Pindai terbaru", "Recent scans"),
    ("scan.noFrontFlash", "Tidak ada lampu pada kamera depan",
     "No flash on the front camera"),
    ("scan.flash", "Lampu %s", "Flash %s"),
    ("scan.toBack", "Ganti ke kamera belakang", "Switch to back camera"),
    ("scan.toFront", "Ganti ke kamera depan", "Switch to front camera"),
    ("scan.auto", "Otomatis", "Auto"),
    ("scan.manual", "Manual", "Manual"),
    ("scan.allowCamera", "Izinkan akses kamera untuk memindai dokumen.",
     "Allow camera access to scan documents."),
    ("scan.openSettings", "Buka Setting", "Open Settings"),
    ("scan.allowCta", "Izinkan kamera", "Allow camera"),
    ("scan.frontCaptured", "Sisi depan tertangkap", "Front captured"),
    ("scan.nowBack", "Sekarang ambil sisi belakang", "Now capture the back"),
    ("scan.retake", "Ambil ulang", "Retake"),
    ("scan.single", "Tunggal", "Single"),
    ("scan.batch", "Batch", "Batch"),
    ("scan.importGallery", "Impor dari galeri", "Import from gallery"),
    ("scan.capture", "Ambil", "Capture"),
    ("scan.reviewPages", "Tinjau %d halaman", "Review %d pages"),
    ("scan.splitSpread", "Pisah spread buku", "Split book spread"),
    ("scan.rotateSpread", "Putar spread", "Rotate spread"),
    ("scan.spreadFail",
     "Putar ke lanskap atau ambil ulang dengan kedua halaman terlihat.",
     "Rotate to landscape or retake with both pages in view."),
    ("scan.dividerHint",
     "Geser pembatas ke tengah buku. Halaman kiri ditambahkan lebih dulu.",
     "Move the divider to the spine. Left page is added first."),
    ("scan.pageDivider", "Pembatas halaman", "Page divider"),
    ("scan.fitToPage", "Pas ke halaman", "Fit to page"),
    ("scan.retakeSpread", "Ambil ulang spread", "Retake spread"),
    ("scan.addPages", "Tambah %d halaman", "Add %d pages"),
    ("scan.dismissBarcode", "Tutup hasil barcode", "Dismiss barcode result"),
    ("scan.copy", "Salin", "Copy"),
    ("scan.copyBarcode", "Salin hasil barcode", "Copy barcode result"),
    ("scan.recentTitle", "Pindai terbaru", "Recent scans"),
    ("scan.recentEmpty",
     "Pindai yang kamu buat muncul di sini, supaya bisa kamu sunting lagi nanti.",
     "Scans you make appear here, so you can edit them again later."),
    ("scan.draft", "Draf", "Draft"),
    ("scan.unsavedChanges", "Perubahan belum disimpan", "Unsaved changes"),
    ("scan.saved", "Tersimpan", "Saved"),
    ("scan.openPdf", "Buka PDF", "Open PDF"),
    ("scan.deleteScan", "Hapus hasil pindai", "Delete scan"),
    ("scan.deleteTitle", "Hapus hasil pindai ini?", "Delete this scan?"),
    ("scan.deleteBody",
     "Foto dan suntingan dihapus. PDF yang sudah kamu simpan tetap ada di Files.",
     "The photos and edits are removed. A PDF you already saved stays in Files."),
    # Words that follow a number
    ("word.file.one", "file", "file"),
    ("word.file.many", "file", "files"),
    ("word.folder.one", "folder", "folder"),
    ("word.folder.many", "folder", "folders"),
    ("word.page.one", "halaman", "page"),
    ("word.page.many", "halaman", "pages"),
]

# --------------------------------------------------------------------------------------
# The literals that become `tr` calls
# --------------------------------------------------------------------------------------

REPLACEMENTS = {
    "Files.kt": [
        ('e.message ?: "File operation failed."', 'e.message ?: tr("files.opFailed")', 1),
        ('"${plural(filtered.size, "file")}',
         '"${pluralTr(filtered.size, "word.file.one", "word.file.many")}', 1),
        ('else "No matching files"', 'else tr("files.noMatchFiles")', 1),
        ('"${plural(files.size, "file")}',
         '"${pluralTr(files.size, "word.file.one", "word.file.many")}', 1),
        ('else "Empty folder"', 'else tr("files.emptyFolder")', 1),
        ('"${plural(all.size, "file")} across ${plural(folders.size, "folder")} · '
         '${fmtSize(all.sumOf { it.size })} on this phone"',
         'tr("files.summaryAcross", all.size, folders.size, fmtSize(all.sumOf { it.size }))', 1),
        ('"${plural(all.size, "file")} · ${fmtSize(all.sumOf { it.size })} on this phone"',
         'tr("files.summaryFiles", all.size, fmtSize(all.sumOf { it.size }))', 1),
        ('folders.isNotEmpty() -> plural(folders.size, "folder")',
         'folders.isNotEmpty() -> pluralTr(folders.size, "word.folder.one", "word.folder.many")', 1),
        ('"Enter a name for this folder"', 'tr("files.folderHint")', 1),
        ('DeleteChoice("Delete this file?"', 'DeleteChoice(tr("files.deleteFileTitle")', 1),
        ('ConfirmSpec("Move to Trash?", "\\"${f.name}\\" can be restored from local Trash for 30 days.")',
         'ConfirmSpec(tr("files.toTrashTitle"), tr("files.toTrashBody", f.name))', 1),
        ('DeleteChoice("Delete folder?", "\\"${f.name}\\" and ${plural(count, "file")} inside"',
         'DeleteChoice(tr("files.deleteFolderTitle"), tr("files.deleteFolderBody", f.name, '
         'pluralTr(count, "word.file.one", "word.file.many"))', 1),
        ('ConfirmSpec("Move folder to Trash?", "\\"${f.name}\\" and its contents can be restored for 30 days.")',
         'ConfirmSpec(tr("files.trashFolderTitle"), tr("files.trashFolderBody", f.name))', 1),
        ('T("No files match \\"${needle.ifEmpty { filterLabel(filter.label) }}\\".", Type.body',
         'T(tr("files.noMatchNamed", needle.ifEmpty { filterLabel(filter.label) }), Type.body', 1),
        ('label = "More")', 'label = tr("files.more"))', 2),
        ('c.sub, "More", onClick = onMore)', 'c.sub, tr("files.more"), onClick = onMore)', 1),
        ('PromptSpec(tr("files.renameFile"), "Rename \\"${f.name}\\"",',
         'PromptSpec(tr("files.renameFile"), tr("files.renameBody", f.name),', 1),
        ('PromptSpec(tr("files.renameFolder"), "Rename \\"${m.f.name}\\"",',
         'PromptSpec(tr("files.renameFolder"), tr("files.renameBody", m.f.name),', 1),
        ('"${d.what} ${if (d.paths.size > 1) "are" else "is"} also in your Google Drive."',
         'tr("files.alsoInDrive", d.what)', 1),
        ('Btn("Move to local Trash only"', 'Btn(tr("files.trashLocal")', 1),
        ('Btn("Move to Trash on phone and Drive"', 'Btn(tr("files.trashBoth")', 1),
        ('"Phone only keeps the Drive copy; you can download it again from Files → '
         'Google Drive. Phone and Drive moves the Drive copy to Drive\'s Trash for 30 days."',
         'tr("files.trashBothBody")', 1),
        ('T(plural(n, "file"), Type.small, c.sub)',
         'T(pluralTr(n, "word.file.one", "word.file.many"), Type.small, c.sub)', 1),
        ('label = "New folder"', 'label = tr("files.newFolder")', 1),
        ('label = "Open $name"', 'label = tr("files.openFolder", name)', 1),
        ('T(plural(count, "file"), Type.small, c.sub, maxLines = 1)',
         'T(pluralTr(count, "word.file.one", "word.file.many"), Type.small, c.sub, maxLines = 1)', 1),
        ('val action: String = "Move to Trash"', 'val action: String = tr("files.toTrashAction")', 1),
        ('AppDialog(onClose, "Couldn’t convert this PDF", "It may be password-protected or damaged.")',
         'AppDialog(onClose, tr("files.convertFail"), tr("files.convertFailBody"))', 1),
        ('if (word) "Saving as Word doc…" else "Saving as JPEG…", '
         '"Every page is converted on this phone."',
         'if (word) tr("files.savingWord") else tr("files.savingJpeg"), tr("files.savingBody")', 1),
        ('(e.message ?: "Something went wrong.")', '(e.message ?: tr("files.somethingWrong"))', 1),
        ('if (word) "Word doc saved" else if (many) "JPEGs saved" else "JPEG saved", '
         '"${f.name} · ${fmtSize(f.size)} · in Files"',
         'if (word) tr("files.savedWord") else if (many) tr("files.savedJpegs") '
         'else tr("files.savedJpeg"), tr("files.savedBody", f.name, fmtSize(f.size))', 1),
        ('option("open", I.openInNew, "Open", if (word) "In your Word or docs app" '
         'else if (many) "A ZIP with one JPEG per page" else "In your gallery or photo app")',
         'option("open", I.openInNew, tr("files.open"), if (word) tr("files.openInApp") '
         'else if (many) tr("files.openZip") else tr("files.openGallery"))', 1),
        ('option("device", I.cellphoneArrowDown, "Save to device", "Pick a folder, like Downloads") '
         '{ saveToDevice(f).takeIf { it.isNotEmpty() }?.let { "Saved to $it" } }',
         'option("device", I.cellphoneArrowDown, tr("files.saveToDevice"), tr("files.pickFolder")) '
         '{ saveToDevice(f).takeIf { it.isNotEmpty() }?.let { tr("files.savedTo", it) } }', 1),
        ('option("drive", I.googleDrive, "Save to Google Drive", if (drive.enabled) '
         '"PDF Tools folder · ${drive.email}" else "Turn on Drive sync in Settings first")',
         'option("drive", I.googleDrive, tr("files.saveToDrive"), if (drive.enabled) '
         'tr("files.driveFolder", drive.email ?: "") else tr("files.driveOff"))', 1),
        ('"Uploaded to PDF Tools in your Drive"', 'tr("files.uploaded")', 1),
        ('option("share", I.shareVariantOutline, "Share", "Send to an app or contact")',
         'option("share", I.shareVariantOutline, tr("files.share"), tr("files.shareBody"))', 1),
        ('Empty({ Icon(I.googleDrive, 56.dp, c.faint) }, "Google Drive sync is off", '
         '"Turn it on to keep your PDFs and folders the same on this phone and in your own Google Drive.")',
         'Empty({ Icon(I.googleDrive, 56.dp, c.faint) }, tr("files.driveOffTitle"), '
         'tr("files.driveOffBody"))', 1),
        ('Btn("Turn on in Settings"', 'Btn(tr("files.turnOnSettings")', 1),
        ('if (todo.size > 1) "Downloading ${minOf(done + 1, todo.size)} of ${todo.size}…" '
         'else "Downloading…"',
         'if (todo.size > 1) tr("files.downloading", minOf(done + 1, todo.size), todo.size) '
         'else tr("files.downloadingShort")', 1),
        ('label = "Cancel selection"', 'label = tr("files.cancelSelection")', 1),
        ('T("${plural(chosen.size, "file")} selected", Type.bold)',
         'T(tr("files.selected", pluralTr(chosen.size, "word.file.one", "word.file.many")), Type.bold)', 1),
        ('"${fmtSize(toFetch.sumOf { it.size })} to download${if (toFetch.size < chosen.size) '
         '" · ${chosen.size - toFetch.size} already here" else ""}"',
         '"${tr("files.toDownload", fmtSize(toFetch.sumOf { it.size }), '
         'if (toFetch.size < chosen.size) tr("files.alreadyHere", chosen.size - toFetch.size) else "")}"', 1),
        ('else "Already on this phone"', 'else tr("files.onPhoneHere")', 1),
        ('Btn("Download", icon = I.downloadOutline', 'Btn(tr("files.download"), icon = I.downloadOutline', 1),
        ('state.email ?: "Google Drive", if (Backup.syncing) "Syncing…" else "Sync now"',
         'state.email ?: tr("files.driveLabel"), if (Backup.syncing) tr("files.syncing") '
         'else tr("files.syncNow")', 1),
        ('"No ${filterLabel(filter.label).lowercase()} files here."',
         'tr("files.noneHere", filterLabel(filter.label).lowercase())', 1),
        ('subtitle = plural(all.count { it.folder == name }, "file")',
         'subtitle = pluralTr(all.count { it.folder == name }, "word.file.one", "word.file.many")', 1),
        ('if (allOn) "Deselect" else "Select all"',
         'if (allOn) tr("files.deselect") else tr("files.selectAll")', 1),
        ('if (here) " · On this phone" else ""', 'if (here) tr("files.onPhoneTag") else ""', 1),
        ('IconBtn(I.downloadOutline, label = "Download")',
         'IconBtn(I.downloadOutline, label = tr("files.download"))', 1),
        ('IconBtn(I.shareVariantOutline, label = "Share")',
         'IconBtn(I.shareVariantOutline, label = tr("files.share"))', 1),
        ('"No Drive files match \\"${query.trim()}\\"." else if (folder != null) '
         '"This folder has no PDFs in Drive yet." else "No PDFs in your Drive folder yet."',
         'tr("files.driveNoMatch", query.trim()) else if (folder != null) '
         'tr("files.driveFolderEmpty") else tr("files.driveEmpty")', 1),
        ('I.downloadOutline, "Download all",', 'I.downloadOutline, tr("files.downloadAll"),', 1),
        ('if (toGet.isEmpty()) "Already on this phone" else "${plural(toGet.size, "file")} · '
         '${fmtSize(toGet.sumOf { it.size })}"',
         'if (toGet.isEmpty()) tr("files.onPhoneHere") else '
         '"${pluralTr(toGet.size, "word.file.one", "word.file.many")} · '
         '${fmtSize(toGet.sumOf { it.size })}"', 1),
        ('MenuRow(I.pencilOutline, "Rename", onClick = pick { renaming = name })',
         'MenuRow(I.pencilOutline, tr("files.rename"), onClick = pick { renaming = name })', 1),
        ('MenuRow(I.deleteOutline, "Delete", color = c.accent, onClick = pick { deleting = name })',
         'MenuRow(I.deleteOutline, tr("files.delete"), color = c.accent, onClick = pick { deleting = name })', 1),
        ('PromptDialog("Rename Folder", name, "Renamed in Drive and on this phone.", '
         '"Folder name", "Save", onClose = { renaming = null })',
         'PromptDialog(tr("files.renameFolder"), name, tr("files.renamedBody"), '
         'tr("files.folderName"), tr("files.save"), onClose = { renaming = null })', 1),
        ('"Delete folder?", "\\"$name\\" and ${plural(all.count { it.folder == name }, "file")} '
         'inside go to Drive\'s Trash for 30 days, and are deleted from this phone."',
         'tr("files.deleteFolderTitle"), tr("files.deleteFolderDrive", name, '
         'pluralTr(all.count { it.folder == name }, "word.file.one", "word.file.many"))', 1),
        ('"Delete", danger = true, requireTyping = "confirm", onDismiss = { deleting = null },',
         'tr("files.delete"), danger = true, requireTyping = "confirm", onDismiss = { deleting = null },', 1),
        ('if (picked != null) "Tap files to add or remove them." else "Hold a file to pick several."',
         'if (picked != null) tr("files.pickHint") else tr("files.holdHint")', 1),
    ],
    "PhoneFiles.kt": [
        ('if (busy) "Scanning…" else tr("phone.rescan")',
         'if (busy) tr("phone.scanning") else tr("phone.rescan")', 1),
    ],
    "Settings.kt": [
        ('value = if (wiping) "Deleting…" else null',
         'value = if (wiping) tr("settings.deleting") else null', 1),
        ('GroupLabel("Opening PDFs")', 'GroupLabel(tr("settings.opening"))', 1),
        ('subtitle = "Reads the text when you save a scan, so you can search and copy it. '
         'Runs on this phone; saving takes a little longer.",',
         'subtitle = tr("settings.scanSearchableBody"),', 1),
        ('"Delete all saved files?", "Saved files, local Trash and version history will be '
         'permanently removed from this phone. Copies in Google Drive and the PDFs you picked '
         'as input are kept.",',
         'tr("settings.deleteAllTitle"), tr("settings.deleteAllBody"),', 1),
        ('"Delete all", danger = true, requireTyping = "confirm", onDismiss = { clearConfirm = false },',
         'tr("settings.deleteAllAction"), danger = true, requireTyping = "confirm", '
         'onDismiss = { clearConfirm = false },', 1),
        ('"Sync PDFs with Google Drive", first = true,', 'tr("settings.driveTitle"), first = true,', 1),
        ('subtitle = if (state.enabled) state.email else "Optional two-way sync for saved PDFs",',
         'subtitle = if (state.enabled) state.email else tr("settings.driveSubtitle"),', 1),
        ('syncing -> "Syncing…"', 'syncing -> tr("settings.driveSyncing")', 1),
        ('state.error != null -> "Needs attention"', 'state.error != null -> tr("settings.driveAttention")', 1),
        ('state.lastSync != null -> "Synced · ${fmtDate(state.lastSync)}"',
         'state.lastSync != null -> tr("settings.driveSynced", fmtDate(state.lastSync))', 1),
        ('else -> "Not synced yet"', 'else -> tr("settings.driveNotYet")', 1),
        ('ListRow("Status", lead = { Lead(I.cloudSyncOutline) }, value = status)',
         'ListRow(tr("settings.driveStatus"), lead = { Lead(I.cloudSyncOutline) }, value = status)', 1),
        ('ListRow("Sync now", lead = { Lead(I.sync) },',
         'ListRow(tr("settings.syncNow"), lead = { Lead(I.sync) },', 1),
        ('ListRow("Change account", lead = { Lead(I.accountSwitchOutline) },',
         'ListRow(tr("settings.changeAccount"), lead = { Lead(I.accountSwitchOutline) },', 1),
        ('"Sync with Google Drive?", "Saved PDFs and their folder names sync with the account '
         'you choose. Changes, including deletions, can sync both ways. Local Trash and version '
         'history stay on this phone.",',
         'tr("settings.driveConfirmTitle"), tr("settings.driveConfirmBody"),', 1),
        ('"Choose account", onDismiss = { confirmOn = false }, onConfirm = connect,',
         'tr("settings.chooseAccount"), onDismiss = { confirmOn = false }, onConfirm = connect,', 1),
        ('"Turn off Drive sync?", "Existing files stay on this phone and in Google Drive.",',
         'tr("settings.driveOffTitle"), tr("settings.driveOffBody"),', 1),
        ('"Turn off", onDismiss = { confirmOff = false },',
         'tr("settings.turnOff"), onDismiss = { confirmOff = false },', 1),
    ],
    "App.kt": [
        ('"Discard ${toolTitle(tool)}?", "The ${plural(files, "file")} you picked and the '
         'options you set will be cleared. Your files themselves aren\'t touched.",',
         'tr("tools.discardTitle", toolTitle(tool)), tr("tools.discardBody", '
         'pluralTr(files, "word.file.one", "word.file.many")),', 1),
        ('"Discard", danger = true, onDismiss = { confirming = false },',
         'tr("tools.discard"), danger = true, onDismiss = { confirming = false },', 1),
        ('label = "Continue ${toolTitle(tool)}"', 'label = tr("tools.continue", toolTitle(tool))', 1),
        ('T("Still open · ${plural(files, "file")}"',
         'T(tr("tools.stillOpen", pluralTr(files, "word.file.one", "word.file.many"))', 1),
        ('T("Discard", Type.label, c.sub,', 'T(tr("tools.discard"), Type.label, c.sub,', 1),
        ('T("Open", Type.label, c.onInk)', 'T(tr("tools.open"), Type.label, c.onInk)', 1),
    ],
    "Home.kt": [
        ('IconBtn(I.shareVariantOutline, 18.dp, c.sub, "Share")',
         'IconBtn(I.shareVariantOutline, 18.dp, c.sub, tr("files.share"))', 1),
        ('if (pinned) "Unpin ${toolTitle(t)}" else "Pin ${toolTitle(t)} to the top"',
         'if (pinned) tr("tools.unpin", toolTitle(t)) else tr("tools.pin", toolTitle(t))', 1),
    ],
    "Scanner.kt": [
        ('failure = e.message ?: "Something went wrong."', 'failure = e.message ?: tr("scan.somethingWrong")', 1),
        ('if (doc.saved != null) "Save your changes?" else "Save this scan?",',
         'if (doc.saved != null) tr("scan.saveTitleEdited") else tr("scan.saveTitle"),', 1),
        ('if (doc.saved != null) "You edited this scan after saving the PDF." '
         'else "${plural(doc.pages.size, "page")}, not saved as a PDF yet.",',
         'if (doc.saved != null) tr("scan.saveBodyEdited") else tr("scan.saveBody", doc.pages.size),', 1),
        ('Btn(if (doc.saved != null) "Update PDF" else "Save PDF",',
         'Btn(if (doc.saved != null) tr("scan.updatePdf") else tr("scan.savePdf"),', 1),
        ('Btn("Keep as draft",', 'Btn(tr("scan.keepDraft"),', 1),
        ('Btn(if (doc.saved != null) "Discard changes" else "Discard scan",',
         'Btn(if (doc.saved != null) tr("scan.discardChanges") else tr("scan.discardScan"),', 1),
        ('"Drafts stay in Scan → Recent scans, even after closing the app."',
         'tr("scan.draftHint")', 1),
        ('"${d.name} · ${plural(d.pages.size, "page")}"',
         '"${d.name} · ${pluralTr(d.pages.size, "word.page.one", "word.page.many")}"', 1),
        ('Btn("Continue editing",', 'Btn(tr("scan.continueEditing"),', 1),
        ('Btn("Start a new scan",', 'Btn(tr("scan.startNew"),', 1),
        ('Btn(if (d.saved != null) "Discard its changes" else "Discard it",',
         'Btn(if (d.saved != null) tr("scan.discardItsChanges") else tr("scan.discardIt"),', 1),
        ('AppDialog({ failure = "" }, "Couldn’t save the PDF", failure)',
         'AppDialog({ failure = "" }, tr("scan.saveFail"), failure)', 1),
        ('captureError = "Couldn’t take photo. Try again."', 'captureError = tr("scan.captureFail")', 1),
        ('captureError = "Couldn’t add pages. Try again or retake the spread."',
         'captureError = tr("scan.addPagesFail")', 1),
        ('busy -> "Capturing…"', 'busy -> tr("scan.busy")', 1),
        ('book -> "Turn your phone sideways and fit both pages"', 'book -> tr("scan.hintBook")', 1),
        ('!detecting -> "Fit the whole whiteboard in the frame"', '!detecting -> tr("scan.hintWhiteboard")', 1),
        ('if (front != null) "Turn the card over and capture the back" else "Capture the front of the card"',
         'if (front != null) tr("scan.hintIdBack") else tr("scan.hintIdFront")', 1),
        ('!auto -> "Line up the page and tap the shutter"', '!auto -> tr("scan.hintLine")', 1),
        ('steady -> "Capturing… hold steady"', 'steady -> tr("scan.capturingSteady")', 1),
        ('lost -> "No document found. Capture manually."', 'lost -> tr("scan.notFound")', 1),
        ('corners != null -> "Hold steady"', 'corners != null -> tr("scan.steady")', 1),
        ('else -> "Looking for document"', 'else -> tr("scan.looking")', 1),
        ('Tap(I.close, "Close")', 'Tap(I.close, tr("scan.close"))', 1),
        ('Tap(I.close, "Close", onClick = onClose)', 'Tap(I.close, tr("scan.close"), onClick = onClose)', 1),
        ('T("Retake page", Type.bold.copy(fontSize = 16.sp)',
         'T(tr("scan.retakePage"), Type.bold.copy(fontSize = 16.sp)', 1),
        ('Tap(I.history, "Recent scans")', 'Tap(I.history, tr("scan.recentScans"))', 1),
        ('if (selfie) "No flash on the front camera" else "Flash $flash"',
         'if (selfie) tr("scan.noFrontFlash") else tr("scan.flash", flash)', 1),
        ('if (selfie) "Switch to back camera" else "Switch to front camera"',
         'if (selfie) tr("scan.toBack") else tr("scan.toFront")', 1),
        ('T(if (auto) "Auto" else "Manual", Type.med, tint)',
         'T(if (auto) tr("scan.auto") else tr("scan.manual"), Type.med, tint)', 1),
        ('T("Allow camera access to scan documents.", Type.item,',
         'T(tr("scan.allowCamera"), Type.item,', 1),
        ('if (denied) "Open Settings" else "Allow camera", Type.bold, ScanUi.onAccent,',
         'if (denied) tr("scan.openSettings") else tr("scan.allowCta"), Type.bold, ScanUi.onAccent,', 1),
        ('T("Front captured", Type.bold, ScanUi.text)', 'T(tr("scan.frontCaptured"), Type.bold, ScanUi.text)', 1),
        ('T("Now capture the back", Type.small, ScanUi.dim)', 'T(tr("scan.nowBack"), Type.small, ScanUi.dim)', 1),
        ('T("Retake", Type.med, ScanUi.text)', 'T(tr("scan.retake"), Type.med, ScanUi.text)', 1),
        ('listOf(true to "Single", false to "Batch").forEach',
         'listOf(true to tr("scan.single"), false to tr("scan.batch")).forEach', 1),
        ('Tap(I.imageMultipleOutline, "Import from gallery", 28, onClick = importPhotos)',
         'Tap(I.imageMultipleOutline, tr("scan.importGallery"), 28, onClick = importPhotos)', 1),
        ('label = "Capture", onClick = shoot)', 'label = tr("scan.capture"), onClick = shoot)', 1),
        ('label = "Review ${doc.pages.size} pages"', 'label = tr("scan.reviewPages", doc.pages.size)', 1),
        ('T("Split book spread", Type.bold.copy(fontSize = 16.sp)',
         'T(tr("scan.splitSpread"), Type.bold.copy(fontSize = 16.sp)', 1),
        ('Tap(I.rotateRight, "Rotate spread")', 'Tap(I.rotateRight, tr("scan.rotateSpread"))', 1),
        ('if (split == null) "Rotate to landscape or retake with both pages in view." '
         'else "Move the divider to the spine. Left page is added first.",',
         'if (split == null) tr("scan.spreadFail") else tr("scan.dividerHint"),', 1),
        ('contentDescription = "Page divider"', 'contentDescription = tr("scan.pageDivider")', 1),
        ('T("Fit to page", Type.med.copy(fontSize = 13.sp)',
         'T(tr("scan.fitToPage"), Type.med.copy(fontSize = 13.sp)', 1),
        ('T("Retake spread", Type.button,', 'T(tr("scan.retakeSpread"), Type.button,', 1),
        ('Btn("Add 2 pages", Modifier.weight(1f),', 'Btn(tr("scan.addPages", 2), Modifier.weight(1f),', 1),
        ('Tap(I.close, "Dismiss barcode result", onClick = onDismiss)',
         'Tap(I.close, tr("scan.dismissBarcode"), onClick = onDismiss)', 1),
        ('T("Copy", Type.bold, ScanUi.accent, Modifier.tap(label = "Copy barcode result")',
         'T(tr("scan.copy"), Type.bold, ScanUi.accent, Modifier.tap(label = tr("scan.copyBarcode"))', 1),
        ('T("Recent scans", Type.bold.copy(fontSize = 16.sp)',
         'T(tr("scan.recentTitle"), Type.bold.copy(fontSize = 16.sp)', 1),
        ('T("Scans you make appear here, so you can edit them again later.", Type.body, ScanUi.dim,',
         'T(tr("scan.recentEmpty"), Type.body, ScanUi.dim,', 1),
        ('"${plural(d.pages.size, "page")} · ${if (d.saved == null) "Draft" '
         'else if (d.isDirty()) "Unsaved changes" else "Saved"} · ${fmtDate(d.modified)}"',
         '"${pluralTr(d.pages.size, "word.page.one", "word.page.many")} · '
         '${if (d.saved == null) tr("scan.draft") else if (d.isDirty()) tr("scan.unsavedChanges") '
         'else tr("scan.saved")} · ${fmtDate(d.modified)}"', 1),
        ('Tap(I.filePdfBox, "Open PDF", 22)', 'Tap(I.filePdfBox, tr("scan.openPdf"), 22)', 1),
        ('Tap(I.deleteOutline, "Delete scan", 22, ScanUi.dim)',
         'Tap(I.deleteOutline, tr("scan.deleteScan"), 22, ScanUi.dim)', 1),
        ('ConfirmDialog("Delete this scan?", "The photos and edits are removed. A PDF you '
         'already saved stays in Files.", "Delete", danger = true, onDismiss = { deleting = null })',
         'ConfirmDialog(tr("scan.deleteTitle"), tr("scan.deleteBody"), tr("files.delete"), '
         'danger = true, onDismiss = { deleting = null })', 1),
    ],
}

def read(path):
    return io.open(path, encoding="utf-8", newline="").read()


def write(path, text):
    io.open(path, "w", encoding="utf-8", newline="").write(text)


def main():
    problems = []

    # 1. the literals become tr calls
    edited = {}
    for name, pairs in REPLACEMENTS.items():
        path = os.path.join(APP, name)
        text = read(path)
        for old, new, count in pairs:
            found = text.count(old)
            if found == 0:
                # already applied by an earlier run
                if text.count(new) >= count:
                    continue
                problems.append("%s: missing %r" % (name, old[:70]))
                continue
            if found != count:
                problems.append("%s: expected %d of %r, found %d" % (name, count, old[:70], found))
                continue
            text = text.replace(old, new)
        edited[name] = text

    if problems:
        for p in problems:
            print("PROBLEM " + p)
        sys.exit(1)

    for name, text in edited.items():
        write(os.path.join(APP, name), text)
    print("ok: %d files" % len(edited))


if __name__ == "__main__":
    main()
