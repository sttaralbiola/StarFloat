package com.sttar.starfloat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class FloatingService : Service() {
    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bubbleView: TextView? = null
    private var panelView: View? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startAsForegroundService()
        addBubble()
        StarPrefs.setServiceEnabled(this, true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runCatching { panelView?.let { windowManager.removeView(it) } }
        runCatching { bubbleView?.let { windowManager.removeView(it) } }
        panelView = null
        bubbleView = null
        StarPrefs.setServiceEnabled(this, false)
        super.onDestroy()
    }

    private fun startAsForegroundService() {
        val openIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_starfloat)
            .setContentTitle("StarFloat is active")
            .setContentText("Tap the floating star to open your app shelf.")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "StarFloat overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the user-started floating launcher available."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun addBubble() {
        val bubble = TextView(this).apply {
            text = "✦"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(AndroidColor.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(AndroidColor.rgb(139, 119, 255), AndroidColor.rgb(81, 105, 207))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1), AndroidColor.rgb(204, 194, 255))
            }
            elevation = dp(9).toFloat()
            contentDescription = "Open StarFloat shelf"
        }

        val params = WindowManager.LayoutParams(
            dp(56),
            dp(56),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(210)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubble.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > dp(4) || kotlin.math.abs(dy) > dp(4)) {
                        moved = true
                    }
                    params.x = startX + dx
                    params.y = startY + dy
                    runCatching { windowManager.updateViewLayout(view, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> true
            }
        }

        bubbleView = bubble
        runCatching {
            windowManager.addView(bubble, params)
        }.onFailure {
            stopSelf()
        }
    }

    private fun togglePanel() {
        if (panelView != null) hidePanel() else showPanel()
    }

    private fun showPanel() {
        if (panelView != null) return

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(13))
            background = rounded("#EF111522", dp(24), "#3B4058")
            elevation = dp(18).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val brandColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        brandColumn.addView(label("STARFLOAT", 13f, "#F5F3FF", true, 1.7f))
        brandColumn.addView(label("YOUR QUICK APP SHELF", 8f, "#9299AE", true, 1.0f))
        header.addView(
            brandColumn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        val close = label("×", 25f, "#C5B9FF", true).apply {
            gravity = Gravity.CENTER
            background = rounded("#24283A", dp(12), "#343A52")
            setOnClickListener { hidePanel() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(38), dp(38)))
        root.addView(header)

        val hint = label(
            "Tap an app to open · drag the star to move",
            10f,
            "#9299AE",
            false
        ).apply {
            setPadding(0, dp(7), 0, dp(10))
        }
        root.addView(hint)

        val scroll = ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val appGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val selectedApps = StarPrefs.selected(this).toList().sortedBy { packageName ->
            runCatching {
                packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(packageName, 0)
                ).toString()
            }.getOrDefault(packageName).lowercase()
        }

        if (selectedApps.isEmpty()) {
            appGrid.addView(
                label(
                    "No apps selected yet. Open StarFloat and choose apps for this shelf.",
                    12f,
                    "#B4B9C9",
                    false
                ).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(28), dp(12), dp(28))
                }
            )
        } else {
            selectedApps.chunked(3).forEach { rowPackages ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                rowPackages.forEach { packageName ->
                    row.addView(
                        createAppTile(packageName),
                        LinearLayout.LayoutParams(0, dp(96), 1f).apply {
                            setMargins(dp(4), dp(4), dp(4), dp(4))
                        }
                    )
                }
                repeat(3 - rowPackages.size) {
                    row.addView(View(this), LinearLayout.LayoutParams(0, dp(96), 1f))
                }
                appGrid.addView(
                    row,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
        }

        scroll.addView(
            appGrid,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(292)
            )
        )

        val footer = label(
            "FREEFORM WINDOWS NEED DEVICE SUPPORT",
            8f,
            "#9CA5C0",
            true,
            1.0f
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(11), 0, 0)
        }
        root.addView(footer)

        val screenWidth = resources.displayMetrics.widthPixels
        val panelWidth = minOf(dp(350), screenWidth - dp(24))
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(78)
        }

        panelView = root
        runCatching {
            windowManager.addView(root, params)
        }.onFailure {
            panelView = null
            Toast.makeText(this, "Couldn't show the floating shelf.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createAppTile(packageName: String): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(8), dp(5), dp(7))
            background = rounded("#1B2030", dp(15), "#30364B")
        }

        val icon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val drawable = runCatching {
                packageManager.getApplicationIcon(packageName)
            }.getOrNull()
            setImageDrawable(drawable)
        }
        tile.addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)))

        val appLabel = runCatching {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(packageName, 0)
            ).toString()
        }.getOrDefault(packageName)

        tile.addView(
            label(appLabel, 10f, "#F2F1FA", true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(6), 0, 0)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        tile.setOnClickListener { launchApp(packageName) }
        return tile
    }

    private fun launchApp(packageName: String) {
        hidePanel()
        thread(name = "StarFloat-launch") {
            val launchedInFreeform = tryFreeform(packageName)
            if (!launchedInFreeform) {
                mainHandler.post {
                    val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                    if (launchIntent == null) {
                        Toast.makeText(
                            this,
                            "This app does not expose a launcher activity.",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        runCatching {
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launchIntent)
                        }.onFailure {
                            Toast.makeText(this, "Couldn't open this app.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    private val freeformUserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(packageName, FreeformUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("starfloat")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private fun tryFreeform(packageName: String): Boolean {
        return try {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return false

            val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
            val component = launchIntent.component ?: return false

            val latch = CountDownLatch(1)
            val remoteService = AtomicReference<IFreeformService?>(null)
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    remoteService.set(IFreeformService.Stub.asInterface(binder))
                    latch.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName) {
                    remoteService.set(null)
                }
            }

            try {
                Shizuku.bindUserService(freeformUserServiceArgs, connection)
                if (!latch.await(10, TimeUnit.SECONDS)) return false

                remoteService.get()?.launchInFreeform(component.flattenToShortString()) == true
            } finally {
                runCatching {
                    Shizuku.unbindUserService(freeformUserServiceArgs, connection, true)
                }
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    private fun hidePanel() {
        panelView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        panelView = null
    }

    private fun label(
        textValue: String,
        sizeSp: Float,
        color: String,
        bold: Boolean,
        letterSpacing: Float = 0f
    ): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = sizeSp
            setTextColor(AndroidColor.parseColor(color))
            typeface = if (bold) {
                android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            } else {
                android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
            }
            this.letterSpacing = letterSpacing / 10f
        }
    }

    private fun rounded(fill: String, radius: Int, stroke: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(AndroidColor.parseColor(fill))
            cornerRadius = radius.toFloat()
            setStroke(dp(1), AndroidColor.parseColor(stroke))
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "starfloat_overlay"
        private const val NOTIFICATION_ID = 731
    }
}
