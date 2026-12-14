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

// Read only the public redirect. No document data or device identifier is sent.
private fun latestVersion(): String? {
  val request = URL("$RELEASES/latest").openConnection() as HttpURLConnection
  return try {
    request.instanceFollowRedirects = false
    request.requestMethod = "HEAD"
    request.useCaches = false
    request.connectTimeout = 5000
    request.readTimeout = 5000
    if (request.responseCode !in 300..399) return null
    val prefix = "$RELEASES/tag/v"
    request.getHeaderField("Location")?.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.takeIf(stable::matches)
  } finally { request.disconnect() }
}

@Composable
internal fun ReleaseNotice() {
  val scope = rememberCoroutineScope()
  val prefs = remember { appContext.getSharedPreferences("release-notice", Context.MODE_PRIVATE) }
  var online by remember { mutableStateOf(false) }
  var offer by remember { mutableStateOf<String?>(null) }
  LifecycleResumeEffect(Unit) {
    val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    var active = true
    fun refresh() = scope.launch {
      if (active) online = runCatching {
        manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
      }.getOrDefault(false)
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) { refresh() }
      override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { refresh() }
      override fun onLost(network: Network) { refresh() }
    }
    runCatching { manager.registerDefaultNetworkCallback(callback) }
    refresh()
    onPauseOrDispose {
      active = false
      online = false
      runCatching { manager.unregisterNetworkCallback(callback) }
    }
  }
  LaunchedEffect(online) {
    if (!online) return@LaunchedEffect
    val installed = appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: return@LaunchedEffect
    while (true) {
      val now = System.currentTimeMillis()
      val elapsed = now - prefs.getLong("checked", 0L)
      val cached = prefs.getString("latest", null)
      val latest = if (elapsed in 0L until 3_600_000L && cached != null) cached else {
        withContext(Dispatchers.IO) { runCatching { latestVersion() }.getOrNull() }?.also {
          prefs.edit().putString("latest", it).putLong("checked", now).apply()
        }
      }
      offer = latest?.takeIf { isNewerRelease(installed, it) && shouldRemind(it, prefs.getString("dismissed", null), prefs.getLong("at", 0L), now) }
      delay(if (latest == null) 300_000L else 3_600_000L)
    }
  }
  val version = offer ?: return
  if (!online) return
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
