package com.tscanner

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RELEASES = "https://github.com/trexzrex/t-scanner/releases"
private val stable = Regex("[0-9]{1,8}\\.[0-9]{1,8}\\.[0-9]{1,8}")

internal fun isNewerRelease(current: String, latest: String): Boolean {
  if (!stable.matches(current) || !stable.matches(latest)) return false
  for ((old, new) in current.split('.').zip(latest.split('.'))) {
    val diff = new.toInt() - old.toInt()
    if (diff != 0) return diff > 0
  }
  return false
}

internal fun shouldRemind(latest: String, dismissed: String?, at: Long, now: Long) =
  latest != dismissed || now - at !in 0L until 86_400_000L

internal fun releaseTag(location: String?): String? {
  val path = location?.removePrefix("https://github.com") ?: return null
  val prefix = "/trexzrex/t-scanner/releases/tag/v"
  return path.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.takeIf(stable::matches)
}

internal fun resolveRelease(primary: () -> String?, fallback: () -> String?): String? {
  for (lookup in listOf(primary, fallback)) {
    try {
      lookup()?.trim()?.takeIf(stable::matches)?.let { return it }
    } catch (_: java.io.IOException) { /* Try the other host. */ }
  }
  return null
}

internal enum class UpdateResult { Available, Deferred, Current, Failed }

internal fun updateResult(installed: String, latest: String?, manual: Boolean, remind: Boolean) = when {
  latest == null || !stable.matches(installed) || !stable.matches(latest) -> UpdateResult.Failed
  !isNewerRelease(installed, latest) -> UpdateResult.Current
  manual || remind -> UpdateResult.Available
  else -> UpdateResult.Deferred
}

private fun checkHost(url: String, redirect: Boolean): String? {
  val request = URL(url).openConnection() as HttpURLConnection
  return try {
    request.instanceFollowRedirects = false
    request.setRequestProperty("User-Agent", "T-Scanner-Update")
    request.setRequestProperty("Cache-Control", "no-cache")
    request.useCaches = false
    request.connectTimeout = 5000
    request.readTimeout = 5000
    when {
      redirect && request.responseCode in 300..399 -> releaseTag(request.getHeaderField("Location"))
      !redirect && request.responseCode == 200 -> request.inputStream.bufferedReader().use { it.readLine() }
      else -> null
    }
  } finally { request.disconnect() }
}

internal class UpdateCheck {
  var request by mutableStateOf(0)
    private set
  var manual by mutableStateOf(false)
  var message by mutableStateOf<String?>(null)
  fun start() {
    manual = true
    request++
  }
}

@Composable
internal fun ReleaseNotice(check: UpdateCheck) {
  val scope = rememberCoroutineScope()
  val prefs = remember { appContext.getSharedPreferences("release-notice", Context.MODE_PRIVATE) }
  var resumed by remember { mutableStateOf(false) }
  var networkChange by remember { mutableStateOf(0) }
  var offer by remember { mutableStateOf<String?>(null) }
  LifecycleResumeEffect(Unit) {
    val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    var active = true
    resumed = true
    var validated = false
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        validated = false
        scope.launch { if (active) networkChange++ }
      }
      override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
        val now = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (now && !validated) scope.launch { if (active) networkChange++ }
        validated = now
      }
    }
    runCatching { manager.registerDefaultNetworkCallback(callback) }
    onPauseOrDispose {
      active = false
      resumed = false
      runCatching { manager.unregisterNetworkCallback(callback) }
    }
  }
  LaunchedEffect(resumed, check.request, networkChange) {
    if (!resumed) return@LaunchedEffect
    val installed = appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()
    if (!check.manual) delay(600)
    while (true) {
      val manual = check.manual
      if (offer != null && !manual) {
        delay(900_000L)
        continue
      }
      val latest = withContext(Dispatchers.IO) {
        try {
          resolveRelease({ checkHost("$RELEASES/latest", true) }, { checkHost("https://tscanner.vercel.app/latest.txt", false) })
        } catch (_: SecurityException) { null }
      }
      val remind = latest != null && shouldRemind(latest, prefs.getString("dismissed", null), prefs.getLong("at", 0L), System.currentTimeMillis())
      val result = updateResult(installed, latest, manual, remind)
      if (result == UpdateResult.Available) offer = latest
      if (manual) {
        check.message = when (result) {
          UpdateResult.Failed -> "update.failed"
          UpdateResult.Current -> "update.current"
          else -> null
        }
        check.manual = false
      }
      delay(if (latest == null) 60_000L else 900_000L)
    }
  }
  val version = offer ?: return
  if (!resumed) return
  val later = {
    prefs.edit().putString("dismissed", version).putLong("at", System.currentTimeMillis()).apply()
    offer = null
  }
  AppDialog(later, tr("update.title"), tr("update.body", version)) {
    Btn(tr("update.download"), Modifier.fillMaxWidth()) {
      val abi = Build.SUPPORTED_ABIS.firstOrNull()?.takeIf { it == "arm64-v8a" || it == "armeabi-v7a" } ?: "universal"
      later()
      openUrl("$RELEASES/download/v$version/app-$abi-release.apk")
    }
    Btn(tr("update.later"), Modifier.fillMaxWidth().padding(top = 8.dp), kind = BtnKind.Secondary, onClick = later)
  }
}
