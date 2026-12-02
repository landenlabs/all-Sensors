package com.landenlabs.all_sensors.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.landenlabs.all_sensors.BuildConfig
import com.landenlabs.all_sensors.R
import com.landenlabs.all_sensors.ui.theme.LocalSensorColors
import com.landenlabs.all_sensors.ui.theme.Mono

const val GITHUB_URL = "https://github.com/landenlabs/all-Sensors"
const val WEBSITE_URL = "https://landenlabs.com"
private const val PRIVACY_ASSET = "file:///android_asset/privacy.html"

private fun Context.openUrl(url: String) =
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

@Composable
fun AboutScreen(vm: AppViewModel) {
    var privacy by rememberSaveable { mutableStateOf(false) }
    if (privacy) { PrivacyPane { privacy = false }; return }

    val ctx = LocalContext.current
    val av by vm.availability.collectAsStateWithLifecycle()
    val pkg = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedLogo(Modifier.widthIn(max = 400.dp).fillMaxWidth().aspectRatio(400f / 210f))
        Text("all-Sensors", style = MaterialTheme.typography.headlineMedium)
        Text("Record pressure and your device's other sensors on a schedule, geotag every sample, and see them on linked charts and a map.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 560.dp))
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { privacy = true }, modifier = Modifier.fillMaxWidth()) { BtnContent(Icons.Default.Policy, "Privacy policy") }
            OutlinedButton(onClick = { ctx.openUrl(GITHUB_URL) }, modifier = Modifier.fillMaxWidth()) { BtnContent(Icons.Default.Code, "View source on GitHub") }
            OutlinedButton(onClick = { ctx.openUrl("$GITHUB_URL/issues") }, modifier = Modifier.fillMaxWidth()) { BtnContent(Icons.Default.BugReport, "Report a problem") }
            OutlinedButton(onClick = { ctx.openUrl(WEBSITE_URL) }, modifier = Modifier.fillMaxWidth()) { BtnContent(Icons.Default.Language, "landenlabs.com") }

            SectionLabel("Privacy")
            SCard(Modifier.fillMaxWidth()) {
                Text("Recordings stay on this device. No accounts, ads, analytics or crash reporting. The only network use is OpenStreetMap map images on the Map tab. Sound is kept as a loudness number only, never audio.",
                    Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
            }

            SectionLabel("Sensors on this device")
            SCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Line("Barometer", if (av.pressure) "yes" else "no — use demo data")
                    Line("Light", if (av.light) "yes" else "no")
                    Line("Microphone", if (!av.mic) "no" else if (av.micPermission) "yes" else "yes · not allowed")
                    Line("Location", if (!av.gps) "no" else if (av.locationPermission) "yes" else "yes · not allowed")
                    Line("Battery", "yes")
                }
            }

            SectionLabel("Build")
            SCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Line("Version", "${pkg.versionName} (${if (Build.VERSION.SDK_INT >= 28) pkg.longVersionCode else @Suppress("DEPRECATION") pkg.versionCode})")
                    Line("Build type", BuildConfig.BUILD_TYPE)
                    Line("Package", ctx.packageName)
                    Line("Target / min SDK", "${ctx.applicationInfo.targetSdkVersion} / ${ctx.applicationInfo.minSdkVersion}")
                    Line("Device", "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
                    Line("Installed", java.text.DateFormat.getDateInstance().format(java.util.Date(pkg.lastUpdateTime)))
                }
            }
            Text("Map data © OpenStreetMap contributors. Maps by osmdroid.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("© 2026 LanDen Labs — Dennis Lang", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BtnContent(icon: ImageVector, text: String) { Icon(icon, null); Spacer(Modifier.width(8.dp)); Text(text) }

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(0.4f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.6f), style = MaterialTheme.typography.bodyMedium, fontFamily = Mono)
    }
}

/** Animated LanDen Labs logo (res/raw/landenlabs_400.webp), same as all-DevPages. Tap to replay. */
@Composable
private fun AnimatedLogo(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { c ->
            ImageView(c).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "LanDen Labs logo"
                val d = if (Build.VERSION.SDK_INT >= 28)
                    runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(c.resources, R.raw.landenlabs_400)) }.getOrNull()
                else null
                setImageDrawable(d ?: BitmapFactory.decodeResource(c.resources, R.raw.landenlabs_400)?.toDrawable(c.resources))
                // Respect "Remove animations" in accessibility settings.
                if (Build.VERSION.SDK_INT >= 28 && ValueAnimator.areAnimatorsEnabled()) (drawable as? AnimatedImageDrawable)?.start()
                setOnClickListener { if (Build.VERSION.SDK_INT >= 28) (drawable as? AnimatedImageDrawable)?.let { it.stop(); it.start() } }
            }
        },
    )
}

/** Bundled docs/privacy.html in the app's theme; links open in the browser. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PrivacyPane(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val dark = LocalSensorColors.current.dark
    val bg = MaterialTheme.colorScheme.surface.toArgb()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Privacy policy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(bg)
                    // Local asset only; JS is used just to apply the app's light/dark theme.
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val url = request.url.toString()
                            if (url.startsWith("file:///android_asset/")) return false
                            c.openUrl(url); return true
                        }
                        override fun onPageFinished(view: WebView, url: String) {
                            val hex = String.format("#%06X", bg and 0xFFFFFF)
                            view.evaluateJavascript("document.documentElement.classList.add('${if (dark) "dark" else "light"}');" +
                                "document.documentElement.style.setProperty('--bg','$hex')", null)
                        }
                    }
                    loadUrl(PRIVACY_ASSET)
                }
            },
        )
    }
}
