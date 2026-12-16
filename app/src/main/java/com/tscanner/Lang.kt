package com.tscanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

// The app speaks Indonesian or English. The choice is remembered on the phone.
//
// Every string the user reads goes through `tr`, so switching the language changes the whole app at once. The tool
// catalog keeps its own titles in ToolText.kt, in both languages.

enum class AppLang(val code: String) { ID("id"), EN("en") }

object Lang {
  private val file get() = File(appContext.filesDir, "lang.txt")

  var pref by mutableStateOf(read())
    private set

  // A fresh install starts in Indonesian; the choice is remembered after that.
  private fun read(): AppLang = try {
    when (file.takeIf { it.exists() }?.readText()?.trim()) {
      "en" -> AppLang.EN
      else -> AppLang.ID
    }
  } catch (_: Exception) {
    AppLang.ID
  }

  fun set(lang: AppLang) {
    pref = lang
    try { file.writeText(lang.code) } catch (_: Exception) {}
  }
}

// The two languages' words, side by side: Indonesian first, English second. The key is what the code asks for.
internal val WORDS: Map<String, Pair<String, String>> = mapOf(
  // Navigation
  "nav.home" to Pair("Beranda", "Home"),
  "nav.tools" to Pair("Tools", "Tools"),
  "nav.camera" to Pair("Kamera", "Camera"),
  "nav.files" to Pair("File", "Files"),
  "nav.settings" to Pair("Setting", "Settings"),

  // Home
  "home.search" to Pair("Cari dokumen", "Search documents"),
  "home.shortcuts" to Pair("Pintasan", "Shortcuts"),
  "home.recent" to Pair("Dokumen terbaru", "Recent documents"),
  "home.seeAll" to Pair("Lihat semua", "See all"),
  "home.noMatch" to Pair("Tidak ada alat yang cocok dengan \"%s\".", "No tool matches \"%s\"."),
  "home.onPhone" to Pair("Di perangkat ini", "On this phone"),
  "home.openFile" to Pair("Buka %s", "Open %s"),
  "home.greeting.morning" to Pair("Selamat pagi!", "Good morning!"),
  "home.greeting.afternoon" to Pair("Selamat siang!", "Good afternoon!"),
  "home.greeting.evening" to Pair("Selamat malam!", "Good evening!"),

  // Tools
  "tools.subtitle" to Pair("%d alat PDF dan gambar", "%d PDF and image tools"),
  "tools.search" to Pair("Cari alat...", "Search tools..."),
  "tools.all" to Pair("Semua", "All"),
  "tools.files" to Pair("Alat berkas", "File tools"),
  "tools.allFiles" to Pair("Lihat semua", "See all"),
  "tools.pinned" to Pair("Disematkan · %d", "Pinned · %d"),
  "tools.noMatch" to Pair("Tidak ada alat yang cocok dengan \"%s\".", "No tool matches \"%s\"."),

  // Files
  "files.title" to Pair("File", "Files"),
  "files.saved" to Pair("Tersimpan", "Saved"),
  "files.phone" to Pair("Perangkat", "Phone"),
  "files.drive" to Pair("Drive", "Drive"),
  "files.trash" to Pair("Sampah", "Trash"),
  "files.search" to Pair("Cari file...", "Search files..."),
  "files.searchPhone" to Pair("Cari PDF di perangkat ini...", "Search PDFs on this phone..."),
  "files.all" to Pair("Semua file", "All files"),
  "files.folders" to Pair("Folder", "Folders"),
  "files.folderName" to Pair("Nama folder", "Folder name"),
  "files.newFolder" to Pair("Folder baru", "New folder"),
  "files.create" to Pair("Buat", "Create"),
  "files.createFolder" to Pair("Buat folder", "Create a folder"),
  "files.rename" to Pair("Ganti nama", "Rename"),
  "files.renameFile" to Pair("Ganti Nama File", "Rename File"),
  "files.renameFolder" to Pair("Ganti Nama Folder", "Rename Folder"),
  "files.fileName" to Pair("Nama file", "File name"),
  "files.save" to Pair("Simpan", "Save"),
  "files.delete" to Pair("Hapus", "Delete"),
  "files.share" to Pair("Bagikan", "Share"),
  "files.move" to Pair("Pindahkan ke folder", "Move to folder"),
  "files.moveFile" to Pair("Pindahkan File", "Move File"),
  "files.allRoot" to Pair("Semua File (Akar)", "All Files (Root)"),
  "files.moveOut" to Pair("Pindahkan keluar dari folder ini", "Move out of this folder"),
  "files.versionHistory" to Pair("Riwayat versi", "Version history"),
  "files.saveWord" to Pair("Simpan sebagai Word", "Save as Word doc"),
  "files.saveJpeg" to Pair("Simpan sebagai JPEG", "Save as JPEG"),
  "files.editScan" to Pair("Edit hasil pindai", "Edit scan"),
  "files.inDrive" to Pair("Di Google Drive", "In Google Drive"),
  "files.driveSync" to Pair("Tersinkron dengan Google Drive", "Synced with Google Drive"),
  "files.pdfsOnPhone" to Pair("Semua PDF di perangkat ini", "Every PDF on this phone"),
  "files.trashHint" to Pair("Pulihkan file dan folder yang dihapus", "Restore deleted files and folders"),
  "files.emptyFolder" to Pair("Folder ini kosong", "This folder is empty"),
  "files.noFiles" to Pair("Belum ada file", "No files yet"),
  "files.outsideFolder" to Pair("File yang disimpan di luar folder akan muncul di sini.", "Files you save outside a folder appear here."),
  "files.scanDoc" to Pair("Pindai dokumen", "Scan a document"),
  "files.browseTools" to Pair("Lihat alat", "Browse tools"),
  "files.noFolders" to Pair("Belum ada folder. Buat folder dulu untuk menata file.", "No folders exist yet. Create a folder first to organize files."),
  "files.cancel" to Pair("Batal", "Cancel"),
  "files.filter.all" to Pair("Semua", "All"),
  "files.filter.recent" to Pair("Terbaru", "Recent"),
  "files.filter.large" to Pair("5 MB+", "5 MB+"),
  "files.filter.onPhone" to Pair("Di perangkat ini", "On this phone"),
  "files.filter.driveOnly" to Pair("Hanya di Drive", "Only in Drive"),
  "files.emptyFolderBody" to Pair("Pindahkan file ke folder ini atau buat PDF baru di dalamnya.", "Move files into this folder or generate new PDFs."),
  "files.noFilesBody" to Pair("PDF yang kamu gabung, pisah, kompres, atau pindai tersimpan di sini, supaya bisa kamu bagikan lagi nanti.", "PDFs you merge, split, compress or scan are saved here, so you can share them again later."),
  "files.backAll" to Pair("Kembali ke Semua File", "Back to All Files"),

  // Phone
  "phone.title" to Pair("PDF di perangkat ini", "PDFs on this phone"),
  "phone.subtitle" to Pair("Semua PDF di perangkat ini", "Every PDF on this phone"),
  "phone.allowTitle" to Pair("Izinkan akses file", "Allow access to files"),
  "phone.allowBody" to Pair("Izinkan akses sekali, lalu semua PDF di perangkat ini (Downloads, WhatsApp, Documents) muncul di sini dan bisa dicari. Tidak ada yang keluar dari perangkat.", "Allow access to your files once, and every PDF on this phone (Downloads, WhatsApp, Documents) shows up here, searchable. Nothing leaves your phone."),
  "phone.allowCta" to Pair("Izinkan akses", "Allow access"),
  "phone.browseCta" to Pair("Cari PDF", "Browse for a PDF"),
  "phone.legacyBody" to Pair("Pilih PDF dari file perangkat dan langsung terbuka di sini.", "Pick a PDF from your phone's files and it opens right here."),
  "phone.looking" to Pair("Mencari PDF.", "Looking for PDFs."),
  "phone.none" to Pair("Tidak ada PDF di perangkat ini.", "No PDFs found on this phone."),
  "phone.noMatch" to Pair("Tidak ada PDF yang cocok dengan \"%s\".", "No PDFs match \"%s\"."),
  "phone.rescan" to Pair("Pindai ulang", "Rescan"),
  "phone.scanning" to Pair("Memindai…", "Scanning…"),

  // Settings
  "read.error" to Pair("Dokumen tidak dapat dibuka. Periksa izin akses dan format file.", "Cannot open this document. Check file access and format."),
  "read.large" to Pair("Dokumen terlalu besar untuk pratinjau.", "Document too large to preview."),
  "read.empty" to Pair("File kosong", "Empty file"),
  "read.blankSlide" to Pair("Tidak ada teks atau gambar pada slide ini.", "No readable text or images on this slide."),
  "settings.language" to Pair("Bahasa", "Language"),
  "settings.title" to Pair("Pengaturan", "Settings"),
  "settings.files" to Pair("File dan cadangan", "Files and backup"),
  "settings.app" to Pair("Aplikasi", "App"),
  "settings.reader" to Pair("Pembaca PDF", "PDF reader"),
  "settings.chooseReader" to Pair("Pilih aplikasi", "Choose app"),
  "settings.readerUs" to Pair("PDF dari aplikasi lain dibuka di T-Scanner.", "PDFs from other apps open in T-Scanner."),
  "settings.readerChoose" to Pair("Ketuk di sini, pilih T-Scanner, lalu pilih Selalu.", "Tap here, choose T-Scanner, then select Always."),
  "settings.readerOther" to Pair("PDF dibuka di %s. Ketuk untuk beralih ke T-Scanner.", "PDFs open in %s. Tap to switch to T-Scanner."),
  "settings.readerSwitch" to Pair("Beralih dari %s", "Switch from %s"),
  "settings.readerHelp" to Pair("Di pengaturan %s, pilih Buka secara default, lalu Hapus default. Kembali dan ketuk Pembaca PDF lagi.", "In %s settings, choose Open by default, then Clear defaults. Come back and tap PDF reader again."),
  "settings.readerSettings" to Pair("Buka pengaturan %s", "Open %s settings"),
  "settings.connected" to Pair("Terhubung", "Connected"),
  "settings.disconnected" to Pair("Belum terhubung", "Not connected"),
  "settings.appearance" to Pair("Tampilan", "Appearance"),
  "settings.storage" to Pair("Penyimpanan", "Storage"),
  "settings.scanning" to Pair("Pemindaian", "Scanning"),
  "settings.drive" to Pair("Google Drive", "Google Drive"),
  "settings.privacy" to Pair("Privasi", "Privacy"),
  "settings.feedback" to Pair("Bantu kembangkan T-Scanner", "Help improve T-Scanner"),
  "settings.bug" to Pair("Laporkan bug", "Report a bug"),
  "settings.idea" to Pair("Kirim saran", "Suggest a feature"),
  "settings.publicIssue" to Pair("Publik di GitHub", "Public on GitHub"),
  "settings.creator" to Pair("Pengembang di Instagram", "Developer on Instagram"),
  "settings.about" to Pair("Tentang T-Scanner", "About T-Scanner"),
  "settings.theme.system" to Pair("Sistem", "System"),
  "settings.theme.light" to Pair("Terang", "Light"),
  "settings.theme.dark" to Pair("Gelap", "Dark"),
  "settings.savedFiles" to Pair("File tersimpan", "Saved files"),
  "settings.spaceUsed" to Pair("Ruang terpakai", "Space used"),
  "settings.deleteAll" to Pair("Hapus semua file tersimpan", "Delete all saved files"),
  "settings.scanSearchable" to Pair("Pindai hasil scan dapat dicari", "Make scans searchable"),
  "update.check" to Pair("Periksa pembaruan", "Check for updates"),
  "update.checking" to Pair("Memeriksa versi terbaru…", "Checking for updates…"),
  "update.current" to Pair("Kamu sudah memakai versi terbaru.", "You're up to date."),
  "update.failed" to Pair("Versi terbaru belum bisa diperiksa. Periksa koneksi lalu ketuk untuk mencoba lagi.", "Couldn't check for updates. Check your connection and tap to retry."),
  "update.title" to Pair("Pembaruan tersedia", "Update available"),
  "update.body" to Pair("T-Scanner %s sudah tersedia. Unduh APK, lalu buka file untuk memasang pembaruan.", "T-Scanner %s is available. Download the APK and open the file to install the update."),
  "update.download" to Pair("Unduh pembaruan", "Download update"),
  "update.later" to Pair("Ingatkan besok", "Remind me tomorrow"),
  "settings.version" to Pair("Versi", "Version"),
  "settings.engine" to Pair("Mesin PDF", "PDF engine"),
  "settings.terms" to Pair("Kebijakan Privasi & Ketentuan", "Privacy Policy & Terms"),
  "settings.onPhone" to Pair("Diproses di perangkat ini", "Processed on this phone"),
  "settings.offline" to Pair("Bekerja offline", "Works offline"),
  "settings.offlineBody" to Pair("Tidak perlu akun untuk memakai alat PDF. Sinkronisasi Drive butuh koneksi.", "No account needed to use the PDF tools. Drive sync needs a connection."),
  "settings.onPhoneBody" to Pair("PDF hanya disinkronkan bila Google Drive diaktifkan. Sampah lokal dan riwayat versi tidak disinkronkan.", "PDFs sync only if you enable Google Drive. Local Trash and version history are not synced."),

  // Trash
  "trash.expire" to Pair("Item lokal kedaluwarsa setelah 30 hari.", "Local items expire after 30 days."),
  "trash.empty" to Pair("Sampah kosong.", "Nothing in Trash."),
  "trash.deleted" to Pair("Dihapus %s · Ketuk untuk memulihkan", "Deleted %s · Tap to restore"),
  "trash.latest" to Pair("Versi sebelumnya terbaru", "Latest previous version"),
  "trash.previous" to Pair("Versi sebelumnya %d", "Previous version %d"),
  "trash.noVersions" to Pair("Belum ada versi sebelumnya. Menyimpan perubahan pada hasil pindai atau anotasinya menyimpan PDF sebelumnya.", "No previous versions. Saving changes to this scan or its markup keeps the previous PDF."),
  "trash.restore" to Pair("Pulihkan", "Restore"),
  "trash.restoreTitle" to Pair("Pulihkan versi ini?", "Restore this version?"),
  "trash.restoreBody" to Pair("PDF saat ini tetap ada di riwayat versi.", "The current PDF will be kept in version history."),

  // Files
  "files.opFailed" to Pair("Operasi file gagal.", "File operation failed."),
  "files.noMatchFiles" to Pair("Tidak ada file yang cocok", "No matching files"),
  "files.summaryAcross" to Pair("%1\$d file di %2\$d folder · %3\$s di perangkat ini", "%1\$d files across %2\$d folders · %3\$s on this phone"),
  "files.summaryFiles" to Pair("%1\$d file · %2\$s di perangkat ini", "%1\$d files · %2\$s on this phone"),
  "files.folderHint" to Pair("Masukkan nama folder ini", "Enter a name for this folder"),
  "files.deleteFileTitle" to Pair("Hapus file ini?", "Delete this file?"),
  "files.toTrashTitle" to Pair("Pindahkan ke Sampah?", "Move to Trash?"),
  "files.toTrashBody" to Pair("\"%s\" bisa dipulihkan dari Sampah lokal selama 30 hari.", "\"%s\" can be restored from local Trash for 30 days."),
  "files.deleteFolderTitle" to Pair("Hapus folder?", "Delete folder?"),
  "files.deleteFolderBody" to Pair("\"%1\$s\" dan %2\$s di dalamnya", "\"%1\$s\" and %2\$s inside"),
  "files.trashFolderTitle" to Pair("Pindahkan folder ke Sampah?", "Move folder to Trash?"),
  "files.trashFolderBody" to Pair("\"%s\" dan isinya bisa dipulihkan selama 30 hari.", "\"%s\" and its contents can be restored for 30 days."),
  "files.noMatchNamed" to Pair("Tidak ada file yang cocok dengan \"%s\".", "No files match \"%s\"."),
  "files.more" to Pair("Lainnya", "More"),
  "files.renameBody" to Pair("Ganti nama \"%s\"", "Rename \"%s\""),
  "files.alsoInDrive" to Pair("%s juga ada di Google Drive kamu.", "%s is also in your Google Drive."),
  "files.trashLocal" to Pair("Hapus dari perangkat", "Delete from device"),
  "files.trashBoth" to Pair("Hapus dari keduanya", "Delete from both"),
  "files.keepRemote" to Pair("File masuk Sampah lokal. Salinan Drive tetap bisa diunduh.", "Move to local Trash. The Drive copy remains available to download."),
  "files.removeBoth" to Pair("File masuk Sampah perangkat dan Sampah Google Drive.", "Move both copies to their respective Trash folders."),
  "files.remoteDelete" to Pair("Hapus dari Drive", "Delete from Drive"),
  "files.remoteBody" to Pair("Pindahkan %s ke Sampah Drive? Salinan di perangkat ini tetap ada.", "Move %s to Drive Trash? Copies on this device will be kept."),
  "files.localBody" to Pair("Hapus permanen file asli dari perangkat? Tindakan ini tidak dapat dibatalkan.\n%s", "Permanently delete this original file from the device? This cannot be undone.\n%s"),
  "files.localError" to Pair("File berubah atau tidak dapat dihapus. Pindai ulang daftar file.", "File changed or could not be deleted. Rescan the file list."),
  "files.noRemoteOnly" to Pair("Semua file di daftar ini sudah ada di perangkat. File tanpa salinan lokal akan muncul di sini.", "All files in this list are already on your device. Files without a local copy appear here."),
  "files.downloadSaved" to Pair("Unduh ke Tersimpan", "Download to Saved"),
  "files.driveEdit" to Pair("Edit PDF di Drive", "Edit PDF in Drive"),
  "files.driveSave" to Pair("Simpan ke Drive", "Save to Drive"),
  "files.copyTitle" to Pair("File sudah ada di perangkat", "File already on device"),
  "files.copyNew" to Pair("Simpan sebagai salinan", "Save as a copy"),
  "files.copyHint" to Pair("Pertahankan file lama dan simpan versi Drive dengan nama baru.", "Keep the original and save the Drive version under a new name."),
  "files.replaceOld" to Pair("Ganti file lama", "Replace existing file"),
  "files.replaceHint" to Pair("Timpa file lokal dengan versi Drive dan hubungkan kembali sinkronisasinya.", "Overwrite the local file with the Drive version and reconnect sync."),
  "files.separate" to Pair("Versi terpisah", "Separate versions"),
  "files.invalidTarget" to Pair("Nama tidak valid atau sudah dipakai di folder tujuan.", "The name is invalid or already in use in this folder."),
  "files.changed" to Pair("File atau akun berubah. Sinkronkan dan buka ulang file.", "File or account changed. Sync and reopen the file."),
  "files.trashBothBody" to Pair("Ponsel hanya menyimpan salinan Drive; kamu bisa mengunduhnya lagi dari Files → Google Drive. Pindahkan ke Sampah di ponsel dan Drive akan memindahkan salinan Drive ke Sampah Drive selama 30 hari.", "Phone only keeps the Drive copy; you can download it again from Files → Google Drive. Phone and Drive moves the Drive copy to Drive's Trash for 30 days."),
  "files.openFolder" to Pair("Buka %s", "Open %s"),
  "files.toTrashAction" to Pair("Pindahkan ke Sampah", "Move to Trash"),
  "files.convertFail" to Pair("Tidak bisa mengubah PDF ini", "Couldn’t convert this PDF"),
  "files.convertFailBody" to Pair(" mungkin terlindungi kata sandi atau rusak.", "It may be password-protected or damaged."),
  "files.savingWord" to Pair("Menyimpan sebagai Word…", "Saving as Word doc…"),
  "files.savingJpeg" to Pair("Menyimpan sebagai JPEG…", "Saving as JPEG…"),
  "files.savingBody" to Pair("Setiap halaman dikonversi di perangkat ini.", "Every page is converted on this phone."),
  "files.somethingWrong" to Pair("Terjadi kesalahan.", "Something went wrong."),
  "files.savedWord" to Pair("Dokumen Word tersimpan", "Word doc saved"),
  "files.savedJpegs" to Pair("JPEG tersimpan", "JPEGs saved"),
  "files.savedJpeg" to Pair("JPEG tersimpan", "JPEG saved"),
  "files.savedBody" to Pair("%1\$s · %2\$s · di Files", "%1\$s · %2\$s · in Files"),
  "files.open" to Pair("Buka", "Open"),
  "files.openInApp" to Pair("Di aplikasi Word atau dokumen kamu", "In your Word or docs app"),
  "files.openZip" to Pair("ZIP dengan satu JPEG per halaman", "A ZIP with one JPEG per page"),
  "files.openGallery" to Pair("Di galeri atau aplikasi foto kamu", "In your gallery or photo app"),
  "files.saveToDevice" to Pair("Simpan ke Dokumen Android", "Save to Android Documents"),
  "files.pickFolder" to Pair("Langsung ke Documents/T-Scanner", "Directly to Documents/T-Scanner"),
  "documents.auto" to Pair("Hasil baru otomatis disalin ke Documents/T-Scanner", "New results are automatically copied to Documents/T-Scanner"),
  "documents.busy" to Pair("Menyalin ke Documents/T-Scanner…", "Copying to Documents/T-Scanner…"),
  "documents.retry" to Pair("Coba salin lagi", "Retry document copy"),
  "documents.saved" to Pair("Tersimpan di Documents/T-Scanner: %s", "Saved in Documents/T-Scanner: %s"),
  "documents.failed" to Pair("Salinan Android belum tersimpan. File tetap aman di T-Scanner. Coba lagi di tab File.", "Android copy wasn't saved. Your file is safe in T-Scanner. Retry in the Files tab."),
  "documents.permission" to Pair("Izinkan penyimpanan agar file muncul di Documents/T-Scanner.", "Allow storage access so files appear in Documents/T-Scanner."),
  "documents.unavailable" to Pair("Tidak dapat menulis ke Documents/T-Scanner. Periksa ruang penyimpanan dan coba lagi.", "Couldn't write to Documents/T-Scanner. Check storage space and try again."),
  "files.savedTo" to Pair("Tersimpan ke %s", "Saved to %s"),
  "files.saveToDrive" to Pair("Simpan ke Google Drive", "Save to Google Drive"),
  "files.driveFolder" to Pair("Folder T-Scanner · %s", "T-Scanner folder · %s"),
  "files.driveOff" to Pair("Nyalakan sinkronisasi Drive di Setting dulu", "Turn on Drive sync in Settings first"),
  "files.uploaded" to Pair("Unggah ke T-Scanner di Drive kamu", "Uploaded to T-Scanner in your Drive"),
  "files.shareBody" to Pair("Kirim ke aplikasi atau kontak", "Send to an app or contact"),
  "files.driveOffTitle" to Pair("Sinkronisasi Google Drive mati", "Google Drive sync is off"),
  "files.driveOffBody" to Pair("Nyalakan supaya PDF dan folder kamu sama di perangkat ini dan di Google Drive milikmu sendiri.", "Turn it on to keep your PDFs and folders the same on this phone and in your own Google Drive."),
  "files.turnOnSettings" to Pair("Nyalakan di Setting", "Turn on in Settings"),
  "files.downloading" to Pair("Mengunduh %1\$d dari %2\$d.", "Downloading %1\$d of %2\$d."),
  "files.downloadingShort" to Pair("Mengunduh…", "Downloading…"),
  "files.cancelSelection" to Pair("Batalkan pilihan", "Cancel selection"),
  "files.selected" to Pair("%s dipilih", "%s selected"),
  "files.toDownload" to Pair("%1\$s untuk diunduh%2\$s", "%1\$s to download%2\$s"),
  "files.alreadyHere" to Pair(" · %d sudah ada di sini", " · %d already here"),
  "files.onPhoneHere" to Pair("Sudah ada di perangkat ini", "Already on this phone"),
  "files.download" to Pair("Unduh", "Download"),
  "files.syncing" to Pair("Menyinkron…", "Syncing…"),
  "files.syncNow" to Pair("Sinkron sekarang", "Sync now"),
  "files.noneHere" to Pair("Tidak ada file %s di sini.", "No %s files here."),
  "files.deselect" to Pair("Batalkan semua", "Deselect"),
  "files.selectAll" to Pair("Pilih semua", "Select all"),
  "files.onPhoneTag" to Pair(" · Di perangkat ini", " · On this phone"),
  "files.driveNoMatch" to Pair("Tidak ada file Drive yang cocok dengan \"%s\".", "No Drive files match \"%s\"."),
  "files.driveFolderEmpty" to Pair("Folder ini belum punya PDF di Drive.", "This folder has no PDFs in Drive yet."),
  "files.driveEmpty" to Pair("Belum ada PDF di folder Drive kamu.", "No PDFs in your Drive folder yet."),
  "files.downloadAll" to Pair("Unduh semua", "Download all"),
  "files.renamedBody" to Pair("Diganti nama di Drive dan di perangkat ini.", "Renamed in Drive and on this phone."),
  "files.deleteFolderDrive" to Pair("\"%1\$s\" dan %2\$s di dalamnya masuk ke Sampah Drive selama 30 hari, dan dihapus dari perangkat ini.", "\"%1\$s\" and %2\$s inside go to Drive's Trash for 30 days, and are deleted from this phone."),
  "files.pickHint" to Pair("Ketuk file untuk menambah atau menghapus.", "Tap files to add or remove them."),
  "files.holdHint" to Pair("Tekan lama file untuk memilih beberapa.", "Hold a file to pick several."),
  "files.driveLabel" to Pair("Google Drive", "Google Drive"),

  // Settings
  "settings.deleting" to Pair("Menghapus…", "Deleting…"),
  "settings.opening" to Pair("Membuka PDF", "Opening PDFs"),
  "settings.scanSearchableBody" to Pair("Membaca teks saat kamu menyimpan hasil pindai, supaya bisa dicari dan disalin. Berjalan di perangkat ini; menyimpan sedikit lebih lama.", "Reads the text when you save a scan, so you can search and copy it. Runs on this phone; saving takes a little longer."),
  "settings.driveTitle" to Pair("Sinkronkan PDF dengan Google Drive", "Sync PDFs with Google Drive"),
  "settings.driveSubtitle" to Pair("Sinkron dua arah opsional untuk PDF tersimpan", "Optional two-way sync for saved PDFs"),
  "settings.deleteAllTitle" to Pair("Hapus semua file tersimpan?", "Delete all saved files?"),
  "settings.deleteAllBody" to Pair("File tersimpan, Sampah lokal, dan riwayat versi akan dihapus permanen dari perangkat ini. Salinan di Google Drive dan PDF yang kamu pakai sebagai masukan tetap disimpan.", "Saved files, local Trash and version history will be permanently removed from this phone. Copies in Google Drive and the PDFs you picked as input are kept."),
  "settings.deleteAllAction" to Pair("Hapus semua", "Delete all"),
  "settings.driveConfirmTitle" to Pair("Sinkronkan dengan Google Drive?", "Sync with Google Drive?"),
  "settings.driveConfirmBody" to Pair("PDF tersimpan dan nama foldernya disinkronkan dengan akun yang kamu pilih. Perubahan, termasuk penghapusan, bisa tersinkron dua arah. Sampah lokal dan riwayat versi tetap di perangkat ini.", "Saved PDFs and their folder names sync with the account you choose. Changes, including deletions, can sync both ways. Local Trash and version history stay on this phone."),
  "settings.chooseAccount" to Pair("Pilih akun", "Choose account"),
  "settings.driveOffTitle" to Pair("Matikan sinkronisasi Drive?", "Turn off Drive sync?"),
  "settings.driveOffBody" to Pair("File yang ada tetap di perangkat ini dan di Google Drive.", "Existing files stay on this phone and in Google Drive."),
  "settings.turnOff" to Pair("Matikan", "Turn off"),
  "settings.driveStatus" to Pair("Status", "Status"),
  "settings.driveSyncing" to Pair("Menyinkron…", "Syncing…"),
  "settings.driveAttention" to Pair("Perlu perhatian", "Needs attention"),
  "settings.driveSynced" to Pair("Tersinkron · %s", "Synced · %s"),
  "settings.driveNotYet" to Pair("Belum pernah disinkron", "Not synced yet"),
  "settings.syncNow" to Pair("Sinkron sekarang", "Sync now"),
  "settings.changeAccount" to Pair("Ganti akun", "Change account"),

  // Tools
  "tools.discardTitle" to Pair("Buang %s?", "Discard %s?"),
  "tools.discardBody" to Pair("%s yang kamu pilih dan setelan yang kamu ubah akan dihapus. File aslinya tidak disentuh.", "The %s you picked and the options you set will be cleared. Your files themselves aren't touched."),
  "tools.discard" to Pair("Buang", "Discard"),
  "tools.continue" to Pair("Lanjutkan %s", "Continue %s"),
  "tools.stillOpen" to Pair("Masih terbuka · %s", "Still open · %s"),
  "tools.open" to Pair("Buka", "Open"),
  "tools.unpin" to Pair("Lepas %s", "Unpin %s"),
  "tools.pin" to Pair("Sematkan %s ke atas", "Pin %s to the top"),

  // Scanner
  "onboarding.scan.title" to Pair("Pindai dengan mudah", "Scan in a moment"),
  "onboarding.scan.body" to Pair("Ubah dokumen, buku, dan kartu menjadi salinan digital langsung dari kamera.", "Turn documents, books, and cards into digital copies right from your camera."),
  "onboarding.edit.title" to Pair("Hasil pindai lebih rapi", "Cleaner scans, ready to use"),
  "onboarding.edit.body" to Pair("Potong halaman otomatis, sesuaikan warna, dan tandai bagian penting.", "Crop pages automatically, adjust color, and mark important details."),
  "onboarding.share.title" to Pair("Simpan dan bagikan", "Save and share"),
  "onboarding.share.body" to Pair("Simpan sebagai PDF atau ekspor teks, Word, Excel, dan PowerPoint.", "Save as PDF or export text, Word, Excel, and PowerPoint."),
  "onboarding.skip" to Pair("Lewati", "Skip"),
  "onboarding.continue" to Pair("Lanjutkan", "Continue"),
  "onboarding.finish" to Pair("Mulai memindai", "Start scanning"),
  "onboarding.noAccount" to Pair("Mulai tanpa membuat akun.", "Get started without creating an account."),
  "onboarding.back" to Pair("Kembali", "Back"),
  "onboarding.progress" to Pair("Halaman %1\$d dari %2\$d", "Page %1\$d of %2\$d"),
  "scan.mode.whiteboard" to Pair("Papan tulis", "Whiteboard"),
  "scan.mode.book" to Pair("Buku", "Book"),
  "scan.mode.doc" to Pair("Dokumen", "Document"),
  "scan.mode.slide" to Pair("Slide", "Slides"),
  "scan.mode.text" to Pair("Teks", "Text"),
  "scan.mode.table" to Pair("Tabel", "Table"),
  "scan.mode.id" to Pair("KTP", "ID card"),
  "scan.mode.card" to Pair("Kartu nama", "Business card"),
  "scan.cameraControls" to Pair("Kontrol kamera", "Camera controls"),
  "scan.zoom" to Pair("Zoom", "Zoom"),
  "scan.exposure" to Pair("Eksposur", "Exposure"),
  "scan.hintText" to Pair("Jaga agar seluruh halaman teks tetap di dalam bingkai", "Keep the page of text fully in frame"),
  "scan.hintTable" to Pair("Arahkan seluruh tabel ke dalam bingkai", "Fit the whole table in the frame"),
  "scan.hintSlide" to Pair("Sejajarkan slide agar keempat sudut terlihat", "Align the slide so all four corners are visible"),
  "scan.hintCard" to Pair("Letakkan kartu nama di tengah bingkai", "Center the business card in the frame"),
  "scan.quality.blurry" to Pair("Hasil pindai mungkin buram. Tinjau halaman dan ambil ulang jika teks sulit dibaca.", "This scan may be blurry. Review the page and retake it if text looks unclear."),
  "scan.quality.overexposed" to Pair("Pencahayaan terlalu terang. Turunkan eksposur lalu pindai ulang.", "Too much light. Lower exposure and scan again."),
  "scan.quality.underexposed" to Pair("Pencahayaan terlalu gelap. Tambahkan cahaya atau naikkan eksposur lalu pindai ulang.", "Too little light. Add light or raise exposure, then scan again."),
  "scan.quality.blurryAndBright" to Pair("Hasil pindai mungkin buram atau terlalu terang. Tinjau halaman dan ambil ulang jika sulit dibaca.", "The scan may be blurry or overexposed. Review the page and retake it if it's hard to read."),
  "scan.somethingWrong" to Pair("Terjadi kesalahan.", "Something went wrong."),
  "scan.saveTitle" to Pair("Simpan hasil pindai ini?", "Save this scan?"),
  "scan.saveTitleEdited" to Pair("Simpan perubahanmu?", "Save your changes?"),
  "scan.saveBody" to Pair("%d halaman, belum disimpan sebagai PDF.", "%d pages, not saved as a PDF yet."),
  "scan.saveBodyEdited" to Pair("Kamu mengubah hasil pindai ini setelah PDF-nya disimpan.", "You edited this scan after saving the PDF."),
  "scan.updatePdf" to Pair("Perbarui PDF", "Update PDF"),
  "scan.savePdf" to Pair("Simpan PDF", "Save PDF"),
  "scan.keepDraft" to Pair("Simpan sebagai draf", "Keep as draft"),
  "scan.discardChanges" to Pair("Buang perubahan", "Discard changes"),
  "scan.discardScan" to Pair("Buang hasil pindai", "Discard scan"),
  "scan.draftHint" to Pair("Draf tersimpan di Pindai → Pindai terbaru, bahkan setelah aplikasi ditutup.", "Drafts stay in Scan → Recent scans, even after closing the app."),
  "scan.unsavedTitle" to Pair("Lanjutkan hasil pindai yang belum disimpan?", "Continue your unsaved scan?"),
  "scan.continueEditing" to Pair("Lanjutkan penyuntingan", "Continue editing"),
  "scan.startNew" to Pair("Mulai pindai baru", "Start a new scan"),
  "scan.discardItsChanges" to Pair("Buang perubahannya", "Discard its changes"),
  "scan.discardIt" to Pair("Buang", "Discard it"),
  "scan.spreadImage" to Pair("Spread buku yang tertangkap", "Captured book spread"),
  "scan.saveFail" to Pair("Tidak bisa menyimpan PDF", "Couldn’t save the PDF"),
  "scan.captureFail" to Pair("Tidak bisa mengambil foto. Coba lagi.", "Couldn’t take photo. Try again."),
  "scan.addPagesFail" to Pair("Tidak bisa menambah halaman. Coba lagi atau ambil ulang spread-nya.", "Couldn’t add pages. Try again or retake the spread."),
  "scan.busy" to Pair("Mengambil foto…", "Capturing…"),
  "scan.hintBook" to Pair("Pegang ponsel mendatar. Foto kedua halaman, lalu periksa potongannya.", "Hold your phone sideways. Capture both pages, then review the split."),
  "scan.pagePreview" to Pair("Pratinjau dua halaman", "Two-page preview"),
  "scan.hintWhiteboard" to Pair("Masukkan seluruh papan tulis ke dalam bingkai", "Fit the whole whiteboard in the frame"),
  "scan.hintIdFront" to Pair("Ambil sisi depan kartu", "Capture the front of the card"),
  "scan.hintIdBack" to Pair("Balik kartu dan ambil sisi belakangnya", "Turn the card over and capture the back"),
  "scan.hintDoc" to Pair("Pastikan keempat sudut dokumen terlihat", "Keep all four document corners in view"),
  "scan.steady" to Pair("Tahan sebentar", "Hold steady"),
  "scan.capturingSteady" to Pair("Mengambil foto… tahan stabil", "Capturing… hold steady"),
  "scan.notFound" to Pair("Dokumen tidak ditemukan. Ambil manual.", "No document found. Capture manually."),
  "scan.looking" to Pair("Mencari dokumen", "Looking for document"),
  "scan.close" to Pair("Tutup", "Close"),
  "scan.retakePage" to Pair("Ambil ulang halaman", "Retake page"),
  "scan.recentScans" to Pair("Pindai terbaru", "Recent scans"),
  "scan.noFrontFlash" to Pair("Tidak ada lampu pada kamera depan", "No flash on the front camera"),
  "scan.flash" to Pair("Lampu %s", "Flash %s"),
  "scan.toBack" to Pair("Ganti ke kamera belakang", "Switch to back camera"),
  "scan.toFront" to Pair("Ganti ke kamera depan", "Switch to front camera"),
  "scan.auto" to Pair("Otomatis", "Auto"),
  "scan.manual" to Pair("Manual", "Manual"),
  "scan.allowCamera" to Pair("Izinkan akses kamera untuk memindai dokumen.", "Allow camera access to scan documents."),
  "scan.openSettings" to Pair("Buka Setting", "Open Settings"),
  "scan.allowCta" to Pair("Izinkan kamera", "Allow camera"),
  "scan.frontCaptured" to Pair("Sisi depan tertangkap", "Front captured"),
  "scan.nowBack" to Pair("Sekarang ambil sisi belakang", "Now capture the back"),
  "scan.retake" to Pair("Ambil ulang", "Retake"),
  "scan.single" to Pair("Tunggal", "Single"),
  "scan.batch" to Pair("Batch", "Batch"),
  "scan.modes" to Pair("Mode", "Modes"),
  "scan.allModes" to Pair("Semua mode", "All modes"),
  "scan.gallery" to Pair("Galeri", "Gallery"),
  "scan.importGallery" to Pair("Impor dari galeri", "Import from gallery"),
  "scan.capture" to Pair("Ambil", "Capture"),
  "scan.reviewPages" to Pair("Tinjau %d halaman", "Review %d pages"),
  "scan.splitSpread" to Pair("Pisah spread buku", "Split book spread"),
  "scan.rotateSpread" to Pair("Putar 90°", "Rotate 90°"),
  "scan.spreadFail" to Pair("Putar ke lanskap atau ambil ulang dengan kedua halaman terlihat.", "Rotate to landscape or retake with both pages in view."),
  "scan.dividerHint" to Pair("Geser sudut, tepi, atau garis tengah buku.", "Drag the corners, edges or spine."),
  "scan.pageDivider" to Pair("Pembatas halaman", "Page divider"),
  "scan.fitToPage" to Pair("Pas ke halaman", "Fit to page"),
  "scan.retakeSpread" to Pair("Ambil ulang", "Retake"),
  "scan.addPages" to Pair("Tambah %d halaman", "Add %d pages"),
  "scan.dismissBarcode" to Pair("Tutup hasil barcode", "Dismiss barcode result"),
  "scan.copy" to Pair("Salin", "Copy"),
  "scan.copyBarcode" to Pair("Salin hasil barcode", "Copy barcode result"),
  "scan.recentTitle" to Pair("Pindai terbaru", "Recent scans"),
  "scan.recentEmpty" to Pair("Pindai yang kamu buat muncul di sini, supaya bisa kamu sunting lagi nanti.", "Scans you make appear here, so you can edit them again later."),
  "scan.draft" to Pair("Draf", "Draft"),
  "scan.unsavedChanges" to Pair("Perubahan belum disimpan", "Unsaved changes"),
  "scan.saved" to Pair("Tersimpan", "Saved"),
  "scan.openPdf" to Pair("Buka PDF", "Open PDF"),
  "scan.deleteScan" to Pair("Hapus hasil pindai", "Delete scan"),
  "scan.deleteTitle" to Pair("Hapus hasil pindai ini?", "Delete this scan?"),
  "scan.deleteBody" to Pair("Foto dan suntingan dihapus. PDF yang sudah kamu simpan tetap ada di Files.", "The photos and edits are removed. A PDF you already saved stays in Files."),

  // Words that follow a number
  "word.file.one" to Pair("file", "file"),
  "word.file.many" to Pair("file", "files"),
  "word.folder.one" to Pair("folder", "folder"),
  "word.folder.many" to Pair("folder", "folders"),
  "word.page.one" to Pair("halaman", "page"),
  "word.page.many" to Pair("halaman", "pages"),
)

/** The word for [key] in the current language. */
fun tr(key: String): String {
  val words = WORDS[key] ?: return key
  return if (Lang.pref == AppLang.ID) words.first else words.second
}

/** The word for [key] in the current language, with a number in it. */
fun tr(key: String, count: Int): String = tr(key).replace("%d", count.toString())

/** The word for [key] in the current language, with text in it. */
fun tr(key: String, text: String): String = tr(key).replace("%s", text)

/** The word for [key] in the current language, with %1, %2, ... filled in. */
fun tr(key: String, vararg args: Any): String {
  var words = tr(key)
  args.forEachIndexed { index, arg ->
    val value = arg.toString()
    val hole = index + 1
    words = words
      .replace("%$hole\$s", value)
      .replace("%$hole\$d", value)
      .replace("%$hole", value)
  }
  if (args.size == 1) {
    val value = args[0].toString()
    words = words.replace("%s", value).replace("%d", value)
  }
  return words
}

/** A count and its noun, in the app's language: "3 file" in Indonesian, "3 files" in English. */
fun pluralTr(count: Int, oneKey: String, manyKey: String): String =
  "$count ${tr(if (count == 1) oneKey else manyKey)}"
