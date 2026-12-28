package com.sttar.starfloat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

private val Page = Color(0xFF08090E)
private val Panel = Color(0xFF121521)
private val PanelSoft = Color(0xFF191E2C)
private val Accent = Color(0xFFB7A4FF)
private val AccentBlue = Color(0xFF8DAAFF)
private val MainText = Color(0xFFF4F2FF)
private val Muted = Color(0xFF9299AD)
private val Border = Color(0xFF282E40)

data class AppEntry(val packageName: String, val label: String)

class MainActivity : ComponentActivity() {
    private var overlayAllowed by mutableStateOf(false)
    private var serviceEnabled by mutableStateOf(false)
    private var shizukuRunning by mutableStateOf(false)
    private var shizukuGranted by mutableStateOf(false)
    private var selectedPackages by mutableStateOf<Set<String>>(emptySet())
    private lateinit var launchableApps: List<AppEntry>

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_REQUEST_CODE) {
                refreshState()
                val message = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    "Shizuku access granted."
                } else {
                    "Shizuku access was not granted."
                }
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        selectedPackages = StarPrefs.selected(this)
        launchableApps = loadLaunchableApps()

        runCatching {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        }
        refreshState()

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    onPrimary = Color(0xFF171322),
                    secondary = AccentBlue,
                    background = Page,
                    surface = Panel,
                    onSurface = MainText
                )
            ) {
                StarFloatScreen(
                    apps = launchableApps,
                    selectedPackages = selectedPackages,
                    overlayAllowed = overlayAllowed,
                    serviceEnabled = serviceEnabled,
                    shizukuRunning = shizukuRunning,
                    shizukuGranted = shizukuGranted,
                    onSelectionChange = { updated ->
                        selectedPackages = updated
                        StarPrefs.saveSelected(this, updated)
                    },
                    onToggleService = { toggleFloatingService() },
                    onRequestShizuku = { requestShizukuAccess() },
                    onOpenShizukuGuide = {
                        startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://shizuku.rikka.app/download/")
                            )
                        )
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    override fun onDestroy() {
        runCatching {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        }
        super.onDestroy()
    }

    private fun refreshState() {
        overlayAllowed = Settings.canDrawOverlays(this)
        serviceEnabled = StarPrefs.serviceEnabled(this)
        selectedPackages = StarPrefs.selected(this)
        shizukuRunning = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        shizukuGranted = if (shizukuRunning) {
            runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
    }

    private fun toggleFloatingService() {
        if (serviceEnabled) {
            stopService(Intent(this, FloatingService::class.java))
            serviceEnabled = false
            StarPrefs.setServiceEnabled(this, false)
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }

        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, FloatingService::class.java)
            )
            serviceEnabled = true
        }.onFailure {
            Toast.makeText(
                this,
                "Couldn't start the floating service. Check notification and overlay access.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun requestShizukuAccess() {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            Toast.makeText(
                this,
                "Start Shizuku first, then return here.",
                Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://shizuku.rikka.app/download/")
                )
            )
            return
        }

        if (runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        ) {
            Toast.makeText(this, "Shizuku is already connected.", Toast.LENGTH_SHORT).show()
            refreshState()
            return
        }

        runCatching {
            Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
        }.onFailure {
            Toast.makeText(this, "Couldn't request Shizuku permission.", Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun loadLaunchableApps(): List<AppEntry> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { resolved ->
                val appPackage = resolved.activityInfo?.packageName ?: return@mapNotNull null
                if (appPackage == this.packageName) return@mapNotNull null
                val label = runCatching {
                    resolved.loadLabel(packageManager).toString()
                }.getOrDefault(appPackage)
                AppEntry(appPackage, label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    companion object {
        private const val SHIZUKU_REQUEST_CODE = 7712
    }
}

@Composable
private fun StarFloatScreen(
    apps: List<AppEntry>,
    selectedPackages: Set<String>,
    overlayAllowed: Boolean,
    serviceEnabled: Boolean,
    shizukuRunning: Boolean,
    shizukuGranted: Boolean,
    onSelectionChange: (Set<String>) -> Unit,
    onToggleService: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizukuGuide: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filteredApps = remember(apps, search) {
        apps.filter {
            it.label.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Page)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF9C89FF), Color(0xFF586FD0)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("✦", color = Color.White, fontSize = 25.sp)
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "STARFLOAT",
                    color = MainText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Text(
                    "FLOATING WORKSPACE",
                    color = Muted,
                    fontSize = 9.sp,
                    letterSpacing = 2.sp
                )
            }
            StatusChip(
                label = if (serviceEnabled) "ACTIVE" else "READY",
                active = serviceEnabled
            )
        }

        Spacer(Modifier.height(25.dp))

        Text(
            "YOUR SPACE.\nONE TAP AWAY.",
            color = MainText,
            fontSize = 31.sp,
            lineHeight = 35.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.7).sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "A small floating shelf for the apps you use most.",
            color = Muted,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(22.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Panel,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, Border)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "FLOATING BUBBLE",
                            color = Accent,
                            fontSize = 10.sp,
                            letterSpacing = 1.7.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            if (serviceEnabled) "Your shelf is on" else "Keep your favorites close",
                            color = MainText,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (overlayAllowed) "Display permission is enabled."
                            else "Allow display-over-other-apps access to continue.",
                            color = Muted,
                            fontSize = 11.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF24213A)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✦", color = Accent, fontSize = 31.sp)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = onToggleService,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (serviceEnabled) Color(0xFF34394B) else Accent,
                        contentColor = if (serviceEnabled) MainText else Color(0xFF171322)
                    )
                ) {
                    Text(
                        when {
                            serviceEnabled -> "STOP FLOATING BUBBLE"
                            !overlayAllowed -> "GRANT DISPLAY ACCESS"
                            else -> "ACTIVATE FLOATING BUBBLE"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "The bubble stays above other apps while the foreground service is allowed to run.",
                    color = Muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Spacer(Modifier.height(15.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Panel,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Border)
        ) {
            Column(modifier = Modifier.padding(17.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "SHIZUKU CONNECTION",
                            color = AccentBlue,
                            fontSize = 10.sp,
                            letterSpacing = 1.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            when {
                                shizukuGranted -> "Connected and authorized"
                                shizukuRunning -> "Shizuku is running"
                                else -> "Optional freeform mode"
                            },
                            color = MainText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Used to request Android freeform window mode when your firmware supports it.",
                            color = Muted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                    StatusChip(
                        label = if (shizukuGranted) "GRANTED" else if (shizukuRunning) "RUNNING" else "OPTIONAL",
                        active = shizukuGranted
                    )
                }

                Spacer(Modifier.height(13.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Button(
                        onClick = onRequestShizuku,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelSoft)
                    ) {
                        Text(
                            if (shizukuRunning) "REQUEST ACCESS" else "CONNECT SHIZUKU",
                            color = MainText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onOpenShizukuGuide,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF29243D)
                        )
                    ) {
                        Text(
                            "SETUP GUIDE ↗",
                            color = Accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "YOUR APP SHELF",
                    color = MainText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${selectedPackages.size} selected · choose what appears in the bubble",
                    color = Muted,
                    fontSize = 11.sp
                )
            }
            Text(
                "SELECT APPS",
                color = Accent,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Panel,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Border)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(PanelSoft)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⌕", color = Accent, fontSize = 22.sp)
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (search.isEmpty()) {
                            Text("Search installed apps", color = Muted, fontSize = 13.sp)
                        }
                        BasicTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            textStyle = TextStyle(color = MainText, fontSize = 13.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (filteredApps.isEmpty()) {
                    Text(
                        "No matching launchable apps found.",
                        color = Muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                } else {
                    filteredApps.take(80).forEach { app ->
                        AppSelectionRow(
                            app = app,
                            checked = selectedPackages.contains(app.packageName),
                            onCheckedChange = { checked ->
                                val next = selectedPackages.toMutableSet()
                                if (checked) next.add(app.packageName) else next.remove(app.packageName)
                                onSelectionChange(next)
                            }
                        )
                    }
                    if (filteredApps.size > 80) {
                        Text(
                            "Showing the first 80 matches. Search to narrow the list.",
                            color = Muted,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "StarFloat • Local app list stays on this device",
            color = Color(0xFF6F7689),
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StatusChip(label: String, active: Boolean) {
    Surface(
        color = if (active) Color(0xFF1F3A32) else Color(0xFF25293A),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            label,
            color = if (active) Color(0xFF9BE4C4) else Color(0xFFB9BED0),
            fontSize = 8.sp,
            letterSpacing = 0.7.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun AppSelectionRow(
    app: AppEntry,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AndroidView(
            factory = { context ->
                ImageView(context).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(
                        runCatching {
                            context.packageManager.getApplicationIcon(app.packageName)
                        }.getOrNull()
                    )
                }
            },
            modifier = Modifier.size(38.dp)
        )
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                app.label,
                color = MainText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                app.packageName,
                color = Muted,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = Accent,
                uncheckedColor = Muted,
                checkmarkColor = Color(0xFF171322)
            )
        )
    }
}
