package com.tscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

// Clean-room Office builders and parsers: minimal OOXML written and read with plain XML, no Android.
// `./gradlew :app:testDebugUnitTest`
class OfficeTest {
  private fun entries(zip: ByteArray): Map<String, String> {
    val out = HashMap<String, String>()
    ZipInputStream(ByteArrayInputStream(zip)).use { s ->
      while (true) {
        val e = s.nextEntry ?: break
        if (!e.isDirectory) out[e.name] = s.readBytes().toString(Charsets.UTF_8)
        s.closeEntry()
      }
    }
    return out
  }

  // ── PPTX: one picture per slide ────────────────────────────────────────────

  @Test
  fun pptxHasPresentationSlidesAndPictureRels() {
    val zip = entries(slidesToPptx(listOf(PptxSlide(612f, 792f, byteArrayOf(1, 2, 3)), PptxSlide(400f, 400f, byteArrayOf(4)))))
    for (name in listOf(
      "[Content_Types].xml", "_rels/.rels", "ppt/presentation.xml", "ppt/_rels/presentation.xml.rels",
      "ppt/slides/slide1.xml", "ppt/slides/slide2.xml", "ppt/slides/_rels/slide1.xml.rels", "ppt/slideMasters/slideMaster1.xml",
      "ppt/slideLayouts/slideLayout1.xml", "ppt/theme/theme1.xml",
    )) assertNotNull("missing $name", zip[name])
    val pres = zip.getValue("ppt/presentation.xml")
    assertTrue(pres.contains("""cx="${(612f * 12700).toLong()}""""))
    assertTrue(pres.contains("""cy="${(792f * 12700).toLong()}""""))
    assertTrue(pres.contains("<p:sldIdLst>"))
    // Slide 2: whole-slide picture at the presentation's slide size, 612x792 for every slide.
    val s2 = zip.getValue("ppt/slides/slide2.xml")
    assertTrue(s2.contains("""cx="${(612f * 12700).toLong()}""""))
    assertTrue(s2.contains("r:embed=\"rId1\""))
    assertTrue(zip.getValue("ppt/slides/_rels/slide2.xml.rels").contains("Target=\"../media/image2.jpeg\""))
  }

  @Test
  fun pptxFailsWithoutSlides() {
    try {
      slidesToPptx(emptyList())
      throw AssertionError("expected UserError")
    } catch (e: UserError) { assertNotNull(e.message) }
  }

  // ── DOCX text: read paragraphs back out ────────────────────────────────────

  @Test
  fun textToDocxHoldsEscapedParagraphs() {
    val zip = entries(textToDocx(listOf("First & <line>", "Second")))
    val doc = zip.getValue("word/document.xml")
    assertTrue(doc.contains("First &amp; &lt;line&gt;"))
    assertTrue(doc.contains("Second"))
    assertTrue(zip.getValue("[Content_Types].xml").contains("wordprocessingml.document.main"))
  }

  @Test
  fun docxParagraphsReadTextPageBreaksAndTabs() {
    val xml = """<w:document><w:body>
      <w:p><w:r><w:t>Alpha</w:t></w:r><w:r><w:t xml:space="preserve"> Beta</w:t></w:r></w:p>
      <w:p><w:r><w:br w:type="page"/></w:r><w:r><w:t>After&apos; break</w:t></w:r></w:p>
      <w:p><w:r><w:t>L</w:t><w:tab/><w:r>?<w:t>R</w:t></w:r></w:p>
      <w:p/>
      <w:tbl><w:tr><w:tc><w:p><w:r><w:t>Cell</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
      </w:body></w:document>"""
    val paras = docxParagraphs(xml)
    assertEquals(listOf("Alpha Beta", "After' break", "L R", "", "Cell"), paras.map { it.text })
    assertEquals(listOf(false, true, false, false, false), paras.map { it.pageBreak })
  }

  // ── XLSX: read rows back out ───────────────────────────────────────────────

  @Test
  fun xlsxReadsSharedInlineAndNumberCells() {
    val sheet = """<worksheet><sheetData>
      <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="inlineStr"><is><t>inline</t></is></c><c r="D1"><v>12.5</v></c></row>
      <row r="3"><c r="B3" t="s"><v>1</v></c></row>
      </sheetData></worksheet>"""
    val shared = xlsxSharedStrings("""<sst><si><t>zero</t></si><si><r><t>rich</t></r><r><t> text</t></r></si></sst>""")
    assertEquals(listOf("zero", "rich text"), shared)
    val rows = xlsxSheetRows(sheet, shared)
    assertEquals(3, rows.size)
    assertEquals(listOf("zero", "", "inline", "12.5"), rows[0])
    assertEquals(emptyList<String>(), rows[1])
    assertEquals(listOf("", "rich text"), rows[2])
  }

  // ── PPTX: read slides back out ─────────────────────────────────────────────

  @Test
  fun pptxSlideSizeComesFromPresentation() {
    val (w, h) = pptxSlideSize("""<p:presentation><p:sldSz cx="9144000" cy="6858000"/></p:presentation>""")
    assertEquals(9144000f / 12700f, w, 0.01f)
    assertEquals(6858000f / 12700f, h, 0.01f)
  }

  @Test
  fun pptxSlideShapesReadTextAndPictures() {
    val slide = """<p:sld><p:cSld><p:spTree>
      <p:sp><p:spPr><a:xfrm><a:off x="914400" y="1828800"/><a:ext cx="7315200" cy="1143000"/></a:xfrm></p:spPr>
        <p:txBody><a:p><a:r><a:t>Title &amp; more</a:t></a:r></a:p><a:p><a:r><a:t>Second line</a:t></a:r></a:p></p:txBody></p:sp>
      <p:pic><p:blipFill><a:blip r:embed="rId2"/></p:blipFill><p:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="4572000" cy="2743200"/></a:xfrm></p:spPr></p:pic>
      </p:spTree></p:cSld></p:sld>"""
    val shapes = pptxSlideShapes(slide)
    assertEquals(2, shapes.size)
    val text = shapes[0]
    assertEquals("Title & more\nSecond line", text.text)
    assertEquals(914400f / 12700f, text.x, 0.01f)
    assertEquals(1143000f / 12700f, text.h, 0.01f)
    val pic = shapes[1]
    assertEquals("rId2", pic.imageRel)
    assertEquals(4572000f / 12700f, pic.w, 0.01f)
  }

  @Test
  fun relsTargetFindsRelationship() {
    val rels = """<Relationships>
      <Relationship Id="rId1" Target="../media/image1.jpeg"/>
      <Relationship Id="rId2" Target="../media/pic2.png"/></Relationships>"""
    assertEquals("../media/image1.jpeg", relsTarget(rels, "rId1"))
    assertEquals("../media/pic2.png", relsTarget(rels, "rId2"))
    assertEquals(null, relsTarget(rels, "rId9"))
  }

  // ── Long image layout ──────────────────────────────────────────────────────

  @Test
  fun longImageScalesEveryPageToOneWidth() {
    // Narrower page scales up, oversized pages scale down, ratios survive.
    val plan = longImageLayout(listOf(800 to 1000, 1600 to 800, 4000 to 2000), cap = 1600)
    assertEquals(listOf(1600 to 2000, 1600 to 800, 1600 to 800), plan)
  }

  @Test
  fun longImageKeepsSmallPagesAtTheirOwnWidthWhenWidestIsUnderTheCap() {
    assertEquals(listOf(600 to 800, 600 to 300), longImageLayout(listOf(600 to 800, 600 to 300), cap = 1600))
  }
}
