package com.tscanner

import org.junit.Assert.*
import org.junit.Test

class PaperTest {
  @Test fun wordKeepsPaperMarginsParagraphStyleAndPageBreak() {
    val xml = """<w:document xmlns:w="word"><w:body>
      <w:p><w:pPr><w:jc w:val="center"/><w:rPr><w:b/></w:rPr></w:pPr>
        <w:r><w:t>Panitia</w:t><w:br w:type="page"/><w:t>Nama</w:t></w:r></w:p>
      <w:sectPr><w:pgSz w:w="12000" w:h="16000"/><w:pgMar w:left="1000" w:right="1000" w:top="720" w:bottom="720"/></w:sectPr>
    </w:body></w:document>"""
    val pages = paperWord(xml, emptyMap(), emptyMap(), PaperMetrics())
    assertEquals(2, pages.size)
    assertEquals(600f, pages.first().width)
    assertEquals(800f, pages.first().height)
    assertTrue(pages.first().words.single().x > 200f)
    assertTrue(pages.first().words.single().style.bold)
    assertEquals("Nama", pages.last().words.single().text)
  }

  @Test fun excelPreservesMergedCellsColumnWidthsAndRowGrid() {
    val xml = """<worksheet><cols><col min="1" max="1" width="10"/><col min="2" max="2" width="30"/></cols>
      <sheetData><row r="1"><c r="A1"><v>Title</v></c></row>
      <row r="2" ht="36"><c r="A2"><v>1</v></c><c r="B2"><v>2</v></c></row></sheetData>
      <mergeCells><mergeCell ref="A1:B1"/></mergeCells></worksheet>"""
    val page = paperSheet("HUMAS", xml, emptyList(), emptyList(), PaperMetrics()).single()
    val title = page.boxes[0]
    val a = page.boxes[1]
    val b = page.boxes[2]
    assertEquals(a.w+b.w, title.w, .01f)
    assertTrue(b.w > a.w*2)
    assertEquals(a.y,b.y)
    assertEquals(36f,a.h)
    assertEquals(a.h,b.h)
  }
}
