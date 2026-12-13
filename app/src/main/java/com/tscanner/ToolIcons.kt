package com.tscanner

// One drawing icon per tool: the same artwork as the T-Scanner design, as stroked paths on a 24x24 grid.
// Kept as path data so the app draws them itself: no icon library, no bundled bitmaps.

/** One path of a tool icon. x and y move the path inside the 24x24 grid. */
class IconPath(val d: String, val x: Float, val y: Float, val filled: Boolean)

/** Every path of one tool icon, in draw order: strokes first, filled shapes on top. */
class ToolIcon(val paths: List<IconPath>)

/** Tool id to icon. A missing id means no icon; the catalog falls back to the generic picture. */
val TOOL_ICONS: Map<String, ToolIcon> = mapOf(
  "scan" to ToolIcon(listOf(
    IconPath("M5 2L6 0L10 0L11 2M0 2L16 2L16 14L0 14L0 2ZM11.2 8C11.2 6.233 9.767 4.8 8 4.8C6.233 4.8 4.8 6.233 4.8 8C4.8 9.767 6.233 11.2 8 11.2C9.767 11.2 11.2 9.767 11.2 8Z", 4f, 5f, false)
  )),

  "idPhoto" to ToolIcon(listOf(
    IconPath("M5 17C6.8 14.2 8.4 13 10 13C11.6 13 13.2 14.2 15 17M0 0L20 0L20 20L0 20L0 0ZM13.2 8C13.2 6.233 11.767 4.8 10 4.8C8.233 4.8 6.8 6.233 6.8 8C6.8 9.767 8.233 11.2 10 11.2C11.767 11.2 13.2 9.767 13.2 8Z", 2f, 2f, false)
  )),

  "collage" to ToolIcon(listOf(
    IconPath("M0 0L11 0L11 11L0 11L0 0ZM9 5L20 5L20 16L9 16L9 5Z", 2f, 4f, false)
  )),

  "barcode" to ToolIcon(listOf(
    IconPath("M0 0L7 0L7 7L0 7L0 0ZM13 0L20 0L20 7L13 7L13 0ZM0 13L7 13L7 20L0 20L0 13ZM13 13L16 13L16 16L13 16L13 13ZM18 13L20 13L20 15L18 15L18 13ZM13 18L15 18L15 20L13 20L13 18ZM17 17L20 17L20 20L17 20L17 17Z", 2f, 2f, false)
  )),

  "tableExcel" to ToolIcon(listOf(
    IconPath("M0 6.7L20 6.7M0 13.3L20 13.3M6.7 0L6.7 20M13.3 0L13.3 20M0 0L20 0L20 20L0 20L0 0Z", 2f, 2f, false)
  )),

  "translate" to ToolIcon(listOf(
    IconPath("M0 16L5 0L10 16M1.8 10.5L8.2 10.5M12 8L20 8M17 4.5L20 8L17 11.5", 2f, 4f, false)
  )),

  "pdfToPpt" to ToolIcon(listOf(
    IconPath("M8.5 7L11.5 7M10 5.5L11.5 7L10 8.5M0 0L7 0L7 14L0 14L0 0ZM13 0L20 0L20 14L13 14L13 0ZM15 10.5L18 10.5L18 5.5L15 5.5L15 10.5Z", 2f, 5f, false)
  )),

  "pdfLong" to ToolIcon(listOf(
    IconPath("M4.5 9L4.5 11M0 0L10 0L10 9L0 9L0 0ZM0 11L10 11L10 20L0 20L0 11Z", 7f, 2f, false)
  )),

  "imageToText" to ToolIcon(listOf(
    IconPath("M2 10.5L4 7L5.5 9L7 6.5M11 2L20 2M11 6L20 6M11 10L17 10M0 0L8 0L8 14L0 14L0 0Z", 2f, 5f, false)
  )),

  "imageToWord" to ToolIcon(listOf(
    IconPath("M2 10.5L4 7L5.5 9L7 6.5M12.5 4L13.5 9L15 5.5L16.5 9L17.5 4M0 0L8 0L8 14L0 14L0 0ZM11 1L20 1L20 15L11 15L11 1Z", 2f, 4.5f, false)
  )),

  "imageToExcel" to ToolIcon(listOf(
    IconPath("M2 10.5L4 7L5.5 9L7 6.5M11 6L20 6M11 10L20 10M15.5 2L15.5 14M0 0L8 0L8 14L0 14L0 0ZM11 2L20 2L20 14L11 14L11 2Z", 2f, 5f, false)
  )),

  "imagesToPpt" to ToolIcon(listOf(
    IconPath("M8.5 8L11 8M9.5 6.5L11 8L9.5 9.5M0 0L7 0L7 7L0 7L0 0ZM0 9L7 9L7 16L0 16L0 9ZM12 1L20 1L20 15L12 15L12 1Z", 2f, 4f, false)
  )),

  "officeToPdf" to ToolIcon(listOf(
    IconPath("M2 4L5 4M2 7L5 7M2 10L4 10M8.5 7L11.5 7M10 5.5L11.5 7L10 8.5M15 4L18 4M15 7L18 7M15 10L17 10M0 0L7 0L7 14L0 14L0 0ZM13 0L20 0L20 14L13 14L13 0Z", 2f, 5f, false)
  )),

  "mdToPdf" to ToolIcon(listOf(
    IconPath("M4 4L4 11M8 4L8 11M1.5 6L10.5 6M1.5 9L10.5 9M7 16L7 20M5 18L7 20L9 18M0 0L14 0L14 15L0 15L0 0Z", 5f, 2f, false)
  )),

  "workflow" to ToolIcon(listOf(
    IconPath("M2.2 4.5L8.3 10.5M10.7 10.5L16.8 4.5M5 2.5C5 1.119 3.881 0 2.5 0C1.119 0 0 1.119 0 2.5C0 3.881 1.119 5 2.5 5C3.881 5 5 3.881 5 2.5ZM12 12.5C12 11.119 10.881 10 9.5 10C8.119 10 7 11.119 7 12.5C7 13.881 8.119 15 9.5 15C10.881 15 12 13.881 12 12.5ZM19 2.5C19 1.119 17.881 0 16.5 0C15.119 0 14 1.119 14 2.5C14 3.881 15.119 5 16.5 5C17.881 5 19 3.881 19 2.5Z", 2.5f, 4.5f, false)
  )),

  "merge" to ToolIcon(listOf(
    IconPath("M4 19.5L16 19.5L16 12.5M13 3.5L20 3.5M16.5 0L16.5 7M0 0.5L11 0.5L11 15.5L0 15.5L0 0.5Z", 2f, 1.5f, false)
  )),

  "alternate" to ToolIcon(listOf(
    IconPath("M10 2L10 5M10 7L10 10M10 12L10 15M10 17L10 19M0 0L6 0L6 8L0 8L0 0ZM0 12L6 12L6 20L0 20L0 12ZM14 0L20 0L20 8L14 8L14 0ZM14 12L20 12L20 20L14 20L14 12Z", 2f, 2f, false)
  )),

  "compress" to ToolIcon(listOf(
    IconPath("M0 3L20 3M0 19L20 19M10 0L10 8M6 5L10 9L14 5M10 22L10 14M6 17L10 13L14 17", 2f, 1f, false)
  )),

  "split" to ToolIcon(listOf(
    IconPath("M10 0L10 3M10 7L10 11M10 15L10 19M0 0L6 0L6 19L0 19L0 0ZM14 0L20 0L20 19L14 19L14 0Z", 2f, 2f, false)
  )),

  "splitText" to ToolIcon(listOf(
    IconPath("M3 4L9 4M3 7L9 7M15 1L15 4M15 6L15 9M15 11L15 14M15 16L15 19M0 0L12 0L12 20L0 20L0 0ZM3 10L10 10L10 13L3 13L3 10Z", 4.5f, 2f, false)
  )),

  "splitBookmarks" to ToolIcon(listOf(
    IconPath("M3 4L9 4M3 7L9 7M3 10L9 10M3 13L7 13M0 0L12 0L12 20L0 20L0 0ZM14 2L19 2L19 13L16.5 10.5L14 13L14 2Z", 2.5f, 2f, false)
  )),

  "splitHalf" to ToolIcon(listOf(
    IconPath("M2 6L5 6M2 10L5 10M2 14L5 14M9 6L12 6M9 10L12 10M9 14L12 14M7 1L7 4M7 6L7 9M7 11L7 14M7 16L7 19M0 0L14 0L14 20L0 20L0 0Z", 5f, 2f, false)
  )),

  "splitSize" to ToolIcon(listOf(
    IconPath("M3 4L8 4M3 7L8 7M15 6L18 6M15 12L18 12M0 0L11 0L11 14L0 14L0 0ZM15 2L18 2L18 16L15 16L15 2Z", 3f, 4f, false)
  )),

  "organize" to ToolIcon(listOf(
    IconPath("M13 16L20 16M17 13L20 16L17 19M0 0L7 0L7 7L0 7L0 0ZM13 0L20 0L20 7L13 7L13 0ZM0 13L7 13L7 20L0 20L0 13Z", 2f, 2f, false)
  )),

  "rotate" to ToolIcon(listOf(
    IconPath("M14.757 4C11.666 1.428 7.244 1.219 3.924 3.487C0.604 5.755 -0.809 9.95 0.463 13.765C1.734 17.579 5.381 20.088 9.398 19.91C13.415 19.732 16.827 16.912 17.757 13M14.757 0L14.757 5L9.757 5", 3.243f, 1f, false)
  )),

  "flip" to ToolIcon(listOf(
    IconPath("M9 0L9 3M9 5L9 8M9 10L9 13M9 15L9 18M0 1L7 1L7 17L0 17L0 1ZM11 1L18 1L18 17L11 17L11 1Z", 3f, 3f, false)
  )),

  "nup" to ToolIcon(listOf(
    IconPath("M0 0L20 0L20 20L0 20L0 0ZM3 3L9 3L9 9L3 9L3 3ZM11 3L17 3L17 9L11 9L11 3ZM3 11L9 11L9 17L3 17L3 11ZM11 11L17 11L17 17L11 17L11 11Z", 2f, 2f, false)
  )),

  "crop" to ToolIcon(listOf(
    IconPath("M4 0L4 16L20 16M0 4L16 4L16 20", 2f, 2f, false)
  )),

  "zip" to ToolIcon(listOf(
    IconPath("M12 0L12 5L17 5M6 2L6 4M8 5L8 7M6 8L6 10M8 11L8 13M0 0L12 0L17 5L17 20L0 20L0 0ZM5 14L9 14L9 18L5 18L5 14Z", 4f, 2f, false)
  )),

  "fillSign" to ToolIcon(listOf(
    IconPath("M0 19L20 19M11 3L15 7M2 15L3 11L14 0L18 4L7 15L2 15Z", 2f, 2f, false)
  )),

  "watermark" to ToolIcon(listOf(
    IconPath("M2 15L14 7M2 19L14 11M0 0L16 0L16 20L0 20L0 0Z", 4f, 2f, false)
  )),

  "pageNumbers" to ToolIcon(listOf(
    IconPath("M3 4L7 4M3 7L7 7M14 16L14 11M12.5 12.2L14 11L15.5 12.2M0 0L10 0L10 15L0 15L0 0ZM19 14C19 11.239 16.761 9 14 9C11.239 9 9 11.239 9 14C9 16.761 11.239 19 14 19C16.761 19 19 16.761 19 14Z", 2.5f, 2.5f, false)
  )),

  "redact" to ToolIcon(listOf(
    IconPath("M0 0L16 0M0 5L16 5M0 10L16 10M0 15L16 15", 4f, 4.5f, false),
    IconPath("M0 0L10 0L10 5L0 5L0 0Z", 7f, 12f, true)
  )),

  "ocr" to ToolIcon(listOf(
    IconPath("M0 5L0 0L5 0M15 0L20 0L20 5M20 15L20 20L15 20M5 20L0 20L0 15M6 6L14 6M10 6L10 14M7 14L13 14", 2f, 2f, false)
  )),

  "batchOcr" to ToolIcon(listOf(
    IconPath("M3 3L12 3L12 16L10 16M12.8 15L14.6 16.8L17.8 12.4M0 0L9 0L9 13L0 13L0 0ZM20 15C20 12.239 17.761 10 15 10C12.239 10 10 12.239 10 15C10 17.761 12.239 20 15 20C17.761 20 20 17.761 20 15Z", 2f, 2f, false)
  )),

  "unlock" to ToolIcon(listOf(
    IconPath("M4 5L4 4C4 1.791 5.791 0 8 0C10.209 0 12 1.791 12 4L12 6M5 12L5 14M0 8L10 8L10 18L0 18L0 8Z", 6f, 3f, false)
  )),

  "metadata" to ToolIcon(listOf(
    IconPath("M0 1.6L16 1.6M0 6.6L16 6.6M0 11.6L16 11.6M6.6 1.6C6.6 0.716 5.884 0 5 0C4.116 0 3.4 0.716 3.4 1.6C3.4 2.484 4.116 3.2 5 3.2C5.884 3.2 6.6 2.484 6.6 1.6ZM12.6 6.6C12.6 5.716 11.884 5 11 5C10.116 5 9.4 5.716 9.4 6.6C9.4 7.484 10.116 8.2 11 8.2C11.884 8.2 12.6 7.484 12.6 6.6ZM7.6 11.6C7.6 10.716 6.884 10 6 10C5.116 10 4.4 10.716 4.4 11.6C4.4 12.484 5.116 13.2 6 13.2C6.884 13.2 7.6 12.484 7.6 11.6Z", 4f, 5.4f, false)
  )),

  "password" to ToolIcon(listOf(
    IconPath("M3 8L3 4C3 1.791 4.791 0 7 0C9.209 0 11 1.791 11 4L11 8M7 12L7 15M0 8L14 8L14 19L0 19L0 8Z", 5f, 2f, false)
  )),
)

/** The icon for a tool id, or null when the tool has none. */
fun toolIcon(id: String): ToolIcon? = TOOL_ICONS[id]
