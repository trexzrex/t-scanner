package com.tscanner

import android.os.Build
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DocumentsExportTest {
  @Test fun publicDocumentHasCorrectFolderBytesAndIsNotPending() {
    assumeTrue(Build.VERSION.SDK_INT >= 29)
    appContext = InstrumentationRegistry.getInstrumentation().targetContext
    for (extension in listOf("pdf", "docx", "xlsx", "zip", "png", "jpg", "txt")) {
    val source = File(appContext.cacheDir,"public-export-${UUID.randomUUID()}.$extension").apply { writeText("test document contents") }
    val destination = MediaDocumentDestination()
    var location: String? = null
    try {
      val copy = publishDocument(source,source.name,destination,null)
      location = copy.location
      val resolver = appContext.contentResolver
      assertEquals("test document contents",resolver.openInputStream(Uri.parse(location))!!.bufferedReader().use { it.readText() })
      resolver.query(Uri.parse(location),arrayOf(MediaStore.MediaColumns.RELATIVE_PATH,MediaStore.MediaColumns.IS_PENDING),null,null,null)!!.use {
        assertTrue(it.moveToFirst())
        assertEquals("Documents/T-Scanner/",it.getString(0))
        assertEquals(0,it.getInt(1))
      }
      assertEquals(copy.location,publishDocument(source,source.name,destination,copy).location)
      assertEquals("test document contents",source.readText())
    } finally {
      location?.let(destination::remove)
      source.delete()
    }
    }
  }
}
