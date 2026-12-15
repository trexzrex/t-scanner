package com.tscanner

import org.junit.Assert.*
import org.junit.Test

class IncomingDocumentTest {
  @Test fun roundTripRealOfficeArchives() {
    val file = java.io.File.createTempFile("reader", ".zip")
    try {
      file.writeBytes(textToDocx(listOf("Tugas", "Bab 1")))
      val doc = officeContent(file.path, "Materi.docx") as OfficeContent.Paper
      assertEquals(listOf("Tugas", "Bab 1"), doc.pages.flatMap { page -> page.words.map { it.text } })
      file.writeBytes(slidesToPptx(listOf(PptxSlide(400f, 400f, byteArrayOf(1, 2)))))
      val slides = officeContent(file.path, "Materi.pptx") as OfficeContent.Slides
      assertArrayEquals(byteArrayOf(1, 2), (slides.pages.single().single() as OfficeItem.Picture).bytes)
      java.util.zip.ZipOutputStream(file.outputStream()).use { zip ->
        fun part(key: String, xml: String) {
          zip.putNextEntry(java.util.zip.ZipEntry(key))
          zip.write(xml.toByteArray())
          zip.closeEntry()
        }
        part("xl/workbook.xml", """<workbook xmlns:r="rels"><sheets><sheet name="Biaya" r:id="r2"/></sheets></workbook>""")
        part("xl/_rels/workbook.xml.rels", """<Relationships><Relationship Target="/xl/worksheets/sheet2.xml" Id="r2"/></Relationships>""")
        part("xl/worksheets/sheet2.xml", """<worksheet><sheetData><row r="1"><c r="B1"><v>500</v></c></row></sheetData></worksheet>""")
      }
      val sheet = (officeContent(file.path, "Nilai.xlsx") as OfficeContent.Paper).pages.single()
      assertEquals("Biaya", sheet.title)
      assertEquals("500", sheet.words.single().text)
      assertTrue(sheet.words.single().x >= sheet.boxes[1].x)
    } finally { file.delete() }
  }

  @Test fun providerNamesAndMimeTypes() {
    assertEquals("Laporan.xlsx", incomingName("Laporan", mimeOf("x.xlsx"), null))
    assertEquals("document.docx", incomingName(null, null, mimeOf("x.docx")))
    assertEquals("A.PPTX", incomingName("A.PPTX", "application/octet-stream", null))
    assertNull(incomingName("old.xls", "application/vnd.ms-excel", null))
  }

  @Test fun pictureDoesNotHideWordsOrTables() {
    val xml = """<w:body xmlns:w="word" xmlns:r="rels" xmlns:a="drawing">
      <w:p><w:t>Logo &amp; teks</w:t><a:blip r:embed="p1"/></w:p>
      <w:tbl><w:tr><w:tc><w:p><w:t>A</w:t></w:p></w:tc><w:tc><w:p><w:t>B</w:t></w:p></w:tc></w:tr></w:tbl></w:body>"""
    val items = documentBlocks(xml, mapOf("p1" to "logo"), mapOf("logo" to byteArrayOf(1)))
    assertEquals("Logo & teks", (items[0] as OfficeItem.Text).text)
    assertTrue(items[1] is OfficeItem.Picture)
    assertEquals(listOf(listOf("A", "B")), (items[2] as OfficeItem.Table).rows)
  }

  @Test fun slideWithoutImage() {
    val items = documentBlocks("""<a:p xmlns:a="drawing"><a:r><a:t>Anggaran</a:t></a:r></a:p>""", emptyMap(), emptyMap())
    assertEquals("Anggaran", (items.single() as OfficeItem.Text).text)
  }

  @Test(expected = UserError::class) fun excessiveRowIndexIsRejected() {
    xlsxSheetRows("<row r=\"99999999\"><c><v>1</v></c></row>", emptyList())
  }
}
