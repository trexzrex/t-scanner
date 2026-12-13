package com.tscanner

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// CamScanner's extract-text step: the OCR result is shown here first, selectable and copyable, and
// saving to TXT or Word is offered below. Nothing is written until one of the buttons is pressed.

@Composable
fun TextResultView(pdf: PdfRef, onClose: () -> Unit) {
  val nav = LocalNav.current
  val scope = rememberCoroutineScope()
  var text by remember { mutableStateOf<String?>(null) }
  var failure by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf("") }
  LaunchedEffect(pdf.path) {
    try {
      text = pdfText(pdf.path)
    } catch (e: UserError) {
      failure = e.message ?: "No text could be read on these pages."
    } catch (_: Exception) {
      failure = "No text could be read on these pages."
    }
  }
  val save: (String) -> Unit = { kind ->
    scope.launch {
      busy = kind
      try {
        val s = exportScan(pdf, kind)
        nav.viewer(s.path, s.name)
      } catch (e: UserError) {
        Toast.makeText(appContext, e.message ?: "Saving failed.", Toast.LENGTH_LONG).show()
      } finally {
        busy = ""
      }
    }
  }

  Column(Modifier.fillMaxSize().background(ScanUi.bg).statusBarsPadding().navigationBarsPadding()) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      Tap(I.arrowLeft, "Back", onClick = onClose)
      T("Extracted Text", Type.bold.copy(fontSize = 16.sp), ScanUi.text, Modifier.weight(1f))
      T("${text?.length ?: 0} chars", Type.small, ScanUi.dim, Modifier.padding(end = 16.dp))
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      val read = text
      when {
        failure.isNotEmpty() -> T(failure, Type.med, ScanUi.dim, Modifier.align(Alignment.Center).padding(30.dp), align = TextAlign.Center)
        read == null -> Box(Modifier.align(Alignment.Center)) { Spinner(ScanUi.accent) }
        read.isBlank() -> T("No text could be read on these pages. Try a sharper photo.", Type.med, ScanUi.dim, Modifier.align(Alignment.Center).padding(30.dp), align = TextAlign.Center)
        else -> SelectionContainer(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp)) {
          T(read, Type.med.copy(fontSize = 15.sp), ScanUi.text)
        }
      }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Btn("Save as TXT", Modifier.weight(1f), I.fileDocumentOutline, BtnKind.Secondary, busy = busy == "text", enabled = text != null && busy.isEmpty(), height = 46.dp) { save("text") }
      Btn("Save as Word", Modifier.weight(1f), I.fileWordOutline, busy = busy == "word", enabled = text != null && busy.isEmpty(), height = 46.dp) { save("word") }
    }
    Spacer(Modifier.size(2.dp))
  }
}
