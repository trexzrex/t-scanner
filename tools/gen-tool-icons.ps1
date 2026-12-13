# Turns the FigCraft tool icons (24x24 SVG) into a Kotlin map the app can draw.
# Each SVG path keeps its own offset so the drawing matches the design pixel for pixel.

$ErrorActionPreference = 'Stop'
$src = 'C:\dev\proyekpdf\tools\icons'
$dst = 'C:\dev\proyekpdf\app\src\main\java\com\sammyi57\pdftools\ToolIcons.kt'

$order = @(
  'scan','idPhoto','collage','barcode','tableExcel','translate','pdfToPpt','pdfLong',
  'imageToText','imageToWord','imageToExcel','imagesToPpt','officeToPdf','mdToPdf',
  'workflow','merge','alternate','compress','split','splitText','splitBookmarks',
  'splitHalf','splitSize','organize','rotate','flip','nup','crop','zip','fillSign',
  'watermark','pageNumbers','redact','ocr','batchOcr','unlock','metadata','password'
)

$header = @'
package com.sammyi57.pdftools

// One drawing icon per tool: the same artwork as the T-Scanner design, as stroked paths on a 24x24 grid.
// Kept as path data so the app draws them itself: no icon library, no bundled bitmaps.

/** One path of a tool icon. x and y move the path inside the 24x24 grid. */
class IconPath(val d: String, val x: Float, val y: Float, val filled: Boolean)

/** Every path of one tool icon, in draw order: strokes first, filled shapes on top. */
class ToolIcon(val paths: List<IconPath>)

/** Tool id to icon. A missing id means no icon; the catalog falls back to the generic picture. */
val TOOL_ICONS: Map<String, ToolIcon> = mapOf(
'@

$footer = @'
)

/** The icon for a tool id, or null when the tool has none. */
fun toolIcon(id: String): ToolIcon? = TOOL_ICONS[id]
'@

$sb = New-Object System.Text.StringBuilder
[void]$sb.Append($header)
foreach ($id in $order) {
  $file = Join-Path $src ($id + '.svg')
  if (-not (Test-Path $file)) { throw "missing $file" }
  $svg = Get-Content $file -Raw
  $svg = $svg -replace '(?s)<defs>.*?</defs>', '' # the clip rectangle is not part of the icon
  $entries = New-Object System.Collections.Generic.List[string]
  foreach ($m in [regex]::Matches($svg, '<path\s+([^>]*?)/>')) {
    $attrs = $m.Groups[1].Value
    $d = [regex]::Match($attrs, 'd="([^"]+)"').Groups[1].Value
    if (-not $d) { continue }
    $tx = 0.0
    $ty = 0.0
    $tm = [regex]::Match($attrs, 'matrix\(1 0 0 1 ([-\d.]+) ([-\d.]+)\)')
    if ($tm.Success) {
      $tx = [double]$tm.Groups[1].Value
      $ty = [double]$tm.Groups[2].Value
    }
    $filled = -not ($attrs -match 'stroke="')
    $cx = $tx.ToString([System.Globalization.CultureInfo]::InvariantCulture)
    $cy = $ty.ToString([System.Globalization.CultureInfo]::InvariantCulture)
    $fl = $filled.ToString().ToLower()
    $entries.Add("    IconPath(`"$d`", ${cx}f, ${cy}f, $fl)")
  }
  [void]$sb.AppendLine("")
  [void]$sb.AppendLine("  `"$id`" to ToolIcon(listOf(")
  [void]$sb.AppendLine(($entries -join ",`r`n"))
  [void]$sb.AppendLine("  )),")
}
[void]$sb.Append($footer)

Set-Content -Path $dst -Value $sb.ToString() -Encoding UTF8
Write-Output ("wrote " + $dst + " (" + (Get-Item $dst).Length + " bytes)")
