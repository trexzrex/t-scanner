"""Write Lang.kt from the word list in apply-i18n.py.

The file is generated so that every key sits in the map exactly once, in one place,
with the Indonesian words first and the English words second.
"""

import importlib.util
import io
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location("apply_i18n", os.path.join(HERE, "apply-i18n.py"))
_apply = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_apply)
KEYS = _apply.KEYS

APP = os.path.join(os.path.dirname(HERE), "app", "src", "main", "java", "com", "tscanner")
PATH = os.path.join(APP, "Lang.kt")

HEAD = '''package com.tscanner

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
'''

TAIL = ''')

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
      .replace("%$hole\\$s", value)
      .replace("%$hole\\$d", value)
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
'''

SECTIONS = [
    ("nav", "Navigation"),
    ("home", "Home"),
    ("tools", "Tools"),
    ("files", "Files"),
    ("phone", "Phone"),
    ("settings", "Settings"),
    ("trash", "Trash"),
    ("scan", "Scanner"),
    ("word", "Words that follow a number"),
]


def esc(value):
    # $ is a template start in Kotlin, so it has to be escaped too
    return value.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")


def group(key):
    prefix = key.split(".")[0]
    for name, _ in SECTIONS:
        if prefix == name:
            return name
    return "other"


def main():
    seen = set()
    lines = []
    last = None
    for key, ind, eng in KEYS:
        if key in seen:
            print("PROBLEM duplicate key: " + key)
            sys.exit(1)
        seen.add(key)
        now = group(key)
        if now != last:
            if last is not None:
                lines.append("")
            lines.append("  // " + dict(SECTIONS)[now] if now != "other" else "  // Other")
            last = now
        lines.append('  "%s" to Pair("%s", "%s"),' % (key, esc(ind), esc(eng)))

    text = HEAD + "\n".join(lines) + "\n" + TAIL
    io.open(PATH, "w", encoding="utf-8", newline="\n").write(text)

    # the map must hold every key once
    check = io.open(PATH, encoding="utf-8", newline="").read()
    body = check[check.index("mapOf("):check.index("\n)\n\n/** The word for")]
    found = re.findall(r'"([a-zA-Z0-9_.]+)" to Pair\(', body)
    dupes = sorted(k for k in set(found) if found.count(k) > 1)
    if dupes:
        print("PROBLEM duplicate keys: " + ", ".join(dupes))
        sys.exit(1)
    if len(found) != len(KEYS):
        print("PROBLEM map holds %d keys, list has %d" % (len(found), len(KEYS)))
        sys.exit(1)
    print("ok: %d words written" % len(KEYS))


if __name__ == "__main__":
    main()
