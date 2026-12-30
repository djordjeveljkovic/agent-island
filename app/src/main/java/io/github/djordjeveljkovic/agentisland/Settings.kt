package io.github.djordjeveljkovic.agentisland

import android.animation.ValueAnimator
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.PathInterpolator
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

private object Palette {
    const val BG = 0xFF0B0D12.toInt()
    const val SURFACE = 0xFF131720.toInt()
    const val SURFACE_BORDER = 0xFF222836.toInt()
    const val WELL = 0xFF1A202D.toInt()
    const val WELL_DARK = 0xFF0E121A.toInt()
    const val WELL_BORDER = 0xFF293244.toInt()
    const val DIVIDER = 0xFF1E2432.toInt()

    const val MINT = 0xFF58E8C8.toInt()
    const val MINT_SOFT = 0x1F58E8C8
    const val MINT_BORDER = 0x4D58E8C8
    const val MINT_RIPPLE = 0x3858E8C8

    const val LAVENDER = 0xFFB8A4FF.toInt()
    const val LAVENDER_SOFT = 0x1FB8A4FF
    const val LAVENDER_BORDER = 0x47B8A4FF

    const val AMBER = 0xFFFFC269.toInt()
    const val AMBER_SOFT = 0x1FFFC269
    const val ROSE = 0xFFFF818D.toInt()
    const val ROSE_SOFT = 0x1FFF818D
    const val STATUS_BLUE = 0xFF5B8DFF.toInt()

    const val TEXT_PRIMARY = 0xFFF3F6FB.toInt()
    const val TEXT_SECONDARY = 0xFF9BA6B8.toInt()
    const val TEXT_MUTED = 0xFF6E7A8F.toInt()
    const val RIPPLE = 0x24FFFFFF
}

private enum class IconKind {
    RING,
    PLAY,
    LAYERS,
    EXPAND,
    SPARK,
    OVERLAY,
    LISTEN,
    BELL,
    SHIELD,
    RESET,
    CHEVRON_RIGHT,
    ARROW_LEFT,
    ARROW_UP,
    ARROW_DOWN,
    ARROW_RIGHT,
}

private fun Context.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

private fun Context.dpf(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

private fun Context.roundedDrawable(
    fill: Int,
    radiusDp: Float,
    strokeColor: Int = Color.TRANSPARENT,
    strokeDp: Float = 0f,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    setColor(fill)
    cornerRadius = dpf(radiusDp)
    if (strokeDp > 0f && strokeColor != Color.TRANSPARENT) {
        setStroke(dp(strokeDp).coerceAtLeast(1), strokeColor)
    }
}

private fun Context.rippleDrawable(
    fill: Int,
    radiusDp: Float,
    strokeColor: Int = Color.TRANSPARENT,
    strokeDp: Float = 0f,
    rippleColor: Int = Palette.RIPPLE,
): RippleDrawable {
    val content = roundedDrawable(fill, radiusDp, strokeColor, strokeDp)
    val mask = roundedDrawable(Color.WHITE, radiusDp)
    return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
}

internal fun Home.renderSettings() {
    window.setBackgroundDrawable(ColorDrawable(Palette.BG))
    window.insetsController?.setSystemBarsAppearance(
        0,
        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
    )

    val config = getSharedPreferences(prefs, 0)
    val island = Island.get(this)
    val nm = getSystemService(NotificationManager::class.java)
    val mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val boldTypeface = Typeface.create("sans-serif", Typeface.BOLD)

    val rootScroll = ScrollView(this).apply {
        setBackgroundColor(Palette.BG)
        isFillViewport = true
        overScrollMode = View.OVER_SCROLL_ALWAYS
        isVerticalScrollBarEnabled = false
    }

    val content = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        clipToPadding = false
    }

    val baseHorizontal = dp(18f)
    val baseBottom = dp(28f)
    val minCalibrationTop = dp(100f)
    content.setPadding(baseHorizontal, minCalibrationTop, baseHorizontal, baseBottom)

    rootScroll.setOnApplyWindowInsetsListener { _, insets ->
        val bars = insets.getInsets(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
        )
        val topSpace = maxOf(bars.top + dp(62f), minCalibrationTop)
        rootScroll.setPadding(0, bars.top, 0, bars.bottom)
        content.setPadding(
            baseHorizontal + bars.left,
            topSpace - bars.top,
            baseHorizontal + bars.right,
            baseBottom,
        )
        insets
    }

    fun divider(): View = View(this).apply {
        setBackgroundColor(Palette.DIVIDER)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(1f).coerceAtLeast(1),
        ).apply {
            topMargin = dp(2f)
            bottomMargin = dp(2f)
        }
    }

    fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedDrawable(
            fill = Palette.SURFACE,
            radiusDp = 22f,
            strokeColor = Palette.SURFACE_BORDER,
            strokeDp = 1f,
        )
        setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
    }

    fun iconBadge(kind: IconKind, tint: Int, fill: Int, border: Int = Color.TRANSPARENT): FrameLayout =
        FrameLayout(this).apply {
            background = roundedDrawable(
                fill = fill,
                radiusDp = 11f,
                strokeColor = border,
                strokeDp = if (border != Color.TRANSPARENT) 1f else 0f,
            )
            addView(
                GlyphView(this@renderSettings, kind, tint),
                FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER),
            )
        }

    fun sectionHeader(
        title: String,
        accent: Int,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4f), dp(18f), dp(2f), dp(8f))

        addView(
            View(this@renderSettings).apply {
                background = roundedDrawable(accent, 3f)
            },
            LinearLayout.LayoutParams(dp(5f), dp(5f)).apply {
                marginEnd = dp(8f)
            },
        )

        addView(
            TextView(this@renderSettings).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = boldTypeface
                letterSpacing = 0.12f
                setTextColor(Palette.TEXT_MUTED)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )

        if (actionLabel != null && onAction != null) {
            val pill = LinearLayout(this@renderSettings).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rippleDrawable(
                    fill = Palette.WELL,
                    radiusDp = 999f,
                    strokeColor = Palette.WELL_BORDER,
                    strokeDp = 1f,
                )
                setPadding(dp(11f), dp(6f), dp(12f), dp(6f))
                minimumHeight = dp(32f)
                isClickable = true
                isFocusable = true
                setOnClickListener { onAction() }
            }
            pill.addView(
                GlyphView(this@renderSettings, IconKind.RESET, Palette.TEXT_SECONDARY),
                LinearLayout.LayoutParams(dp(13f), dp(13f)).apply {
                    marginEnd = dp(5f)
                },
            )
            pill.addView(
                TextView(this@renderSettings).apply {
                    text = actionLabel
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = mediumTypeface
                    setTextColor(Palette.TEXT_SECONDARY)
                },
            )
            addView(pill)
        }
    }

    fun toggleRow(
        icon: IconKind,
        iconTint: Int,
        iconFill: Int,
        title: String,
        subtitle: String? = null,
        checked: Boolean,
        onToggle: (Boolean) -> Unit,
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52f)
            setPadding(dp(2f), dp(8f), dp(2f), dp(8f))
            background = rippleDrawable(Color.TRANSPARENT, 14f)
            isClickable = true
            isFocusable = true
        }

        row.addView(
            iconBadge(icon, iconTint, iconFill),
            LinearLayout.LayoutParams(dp(36f), dp(36f)).apply {
                marginEnd = dp(13f)
            },
        )

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        textCol.addView(
            TextView(this).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = mediumTypeface
                setTextColor(Palette.TEXT_PRIMARY)
            },
        )
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(
                TextView(this).apply {
                    text = subtitle
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTextColor(Palette.TEXT_SECONDARY)
                    setLineSpacing(dpf(2f), 1f)
                    setPadding(0, dp(3f), 0, 0)
                },
            )
        }
        row.addView(
            textCol,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12f)
            },
        )

        val toggle = PillSwitch(this).apply {
            contentDescription = title
            isChecked = checked
            setOnCheckedChangeListener { _, on -> onToggle(on) }
        }
        row.addView(toggle)
        row.setOnClickListener { toggle.toggle() }
        return row
    }

    fun helperCaption(textValue: String, topDp: Float = 4f, bottomDp: Float = 8f): TextView =
        TextView(this).apply {
            text = textValue
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Palette.TEXT_SECONDARY)
            setLineSpacing(dpf(2.5f), 1f)
            setPadding(dp(4f), dp(topDp), dp(4f), dp(bottomDp))
        }

    // ── Calibration stage cue (sits cleanly beneath the real camera cutout overlay) ──
    val stageCue = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(0, 0, 0, dp(14f))
    }
    stageCue.addView(
        View(this).apply { setBackgroundColor(Palette.SURFACE_BORDER) },
        LinearLayout.LayoutParams(dp(22f), dp(1f).coerceAtLeast(1)).apply {
            marginEnd = dp(10f)
        },
    )
    stageCue.addView(
        TextView(this).apply {
            text = "LIVE CALIBRATION ZONE"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = boldTypeface
            letterSpacing = 0.16f
            setTextColor(Palette.TEXT_MUTED)
        },
    )
    stageCue.addView(
        View(this).apply { setBackgroundColor(Palette.SURFACE_BORDER) },
        LinearLayout.LayoutParams(dp(22f), dp(1f).coerceAtLeast(1)).apply {
            marginStart = dp(10f)
        },
    )
    content.addView(stageCue)

    // ── Brand Header & Live Connection Status ──
    val header = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(2f), dp(2f), dp(2f), dp(16f))
    }

    header.addView(
        RingEmblemView(this),
        LinearLayout.LayoutParams(dp(46f), dp(46f)).apply {
            marginEnd = dp(14f)
        },
    )

    val titleBlock = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }
    titleBlock.addView(
        TextView(this).apply {
            text = "AGENT  /  ISLAND"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = boldTypeface
            letterSpacing = 0.18f
            setTextColor(Palette.MINT)
        },
    )
    titleBlock.addView(
        TextView(this).apply {
            text = "Agent Island Settings"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = boldTypeface
            letterSpacing = -0.02f
            setTextColor(Palette.TEXT_PRIMARY)
            setPadding(0, dp(2f), 0, dp(6f))
        },
    )

    val statusPill = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10f), dp(5f), dp(12f), dp(5f))
    }
    val statusDot = View(this)
    statusPill.addView(
        statusDot,
        LinearLayout.LayoutParams(dp(7f), dp(7f)).apply {
            marginEnd = dp(8f)
        },
    )
    val connection = TextView(this).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = mediumTypeface
        setLineSpacing(dpf(1.5f), 1f)
    }
    statusPill.addView(connection)

    val refreshAlerts=mutableListOf<()->Unit>()
    fun LinearLayout.option(title:String,key:String,initial:Boolean=true,icon:IconKind=IconKind.BELL) {
        addView(toggleRow(icon,Palette.MINT,Palette.MINT_SOFT,title,null,config.getBoolean(key,initial)) {
            config.edit().putBoolean(key,it).apply()
            refreshAlerts.forEach { it() }
            if(key=="tray" && !it) nm?.cancel(43)
            if(key=="mirror" && !it) island.remote(emptyList(),0)
            island.calibrate(true)
        })
    }
    fun control(label:String,action:(TextView)->Unit)=TextView(this).apply {
        text=label
        gravity=Gravity.CENTER
        minimumHeight=dp(46f)
        setTextColor(Palette.MINT)
        typeface=mediumTypeface
        setTextSize(TypedValue.COMPLEX_UNIT_SP,14f)
        background=rippleDrawable(Palette.MINT_SOFT,14f)
        setOnClickListener { action(this) }
    }
    var refreshCamera:()->Unit={}
    fun LinearLayout.choice(title:String,key:String,items:List<String>,initial:Int) {
        fun label()=title+"   ·   "+items[config.getInt(key,initial)]
        addView(control(label()) { button ->
            android.app.AlertDialog.Builder(this@renderSettings).setTitle(title)
                .setSingleChoiceItems(items.toTypedArray(),config.getInt(key,initial)) { dialog,index ->
                    config.edit().putInt(key,index).apply()
                    refreshAlerts.forEach { it() }
                    button.text=label()
                    island.calibrate(true)
                    refreshCamera()
                    dialog.dismiss()
                }.show()
        },LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(6f); bottomMargin=dp(6f) })
    }
    val links=card()
    val endpoints=getSharedPreferences("pairing",0)
    if(endpoints.getString("address",null).isNullOrEmpty() && endpoints.getString("homeIP",null).isNullOrEmpty()) {
        links.addView(helperCaption("For live updates, pair a computer using the setup guide. You can also use notification mirroring on its own."))
        links.addView(control("Open setup guide") {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/djordjeveljkovic/agent-island#setup"))) }
        })
    }
    if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
        links.addView(control("Allow notifications") {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),431)
        })
    }
    if(!endpoints.getString("homeIP",null).isNullOrEmpty()) {
    links.addView(toggleRow(IconKind.OVERLAY,Palette.MINT,Palette.MINT_SOFT,
        "Home Wi-Fi","Connect directly to your paired laptop on this network",homeEnabled()) { on ->
        config.edit().putBoolean("home",on).apply()
        if(on && !lanAllowed()) requestPermissions(arrayOf(lanPermission),431)
        NetworkFeed.current?.reconnect()
    })
    links.addView(divider())
    }
    if(!endpoints.getString("address",null).isNullOrEmpty()) links.addView(toggleRow(IconKind.SHIELD,Palette.LAVENDER,Palette.LAVENDER_SOFT,
        "Private link","Use Tailscale inside Agent Island when away from home",
        config.getBoolean("mobile",false)) { on ->
        config.edit().putBoolean("mobile",on).apply()
        NetworkFeed.current?.apply { reconnect(); setup() }
    })
    val mobileAction=TextView(this).apply {
        gravity=Gravity.CENTER
        minimumHeight=dp(48f)
        setTextColor(Palette.MINT)
        typeface=mediumTypeface
        background=rippleDrawable(Palette.MINT_SOFT,14f)
        setOnClickListener {
            if(NetworkFeed.current==null) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                return@setOnClickListener
            }
            val url=NetworkFeed.login
            if(url!=null) {
                NetworkFeed.current?.setup()
                runCatching { startActivity(Intent(Intent.ACTION_VIEW,url)) }
                    .onFailure { android.widget.Toast.makeText(this@renderSettings,"Open a browser to sign in",android.widget.Toast.LENGTH_SHORT).show() }
            } else NetworkFeed.current?.setup()
        }
    }
    links.addView(mobileAction)

    fun updateMobile() {
        mobileAction.visibility=if(config.getBoolean("mobile",false) && !endpoints.getString("address",null).isNullOrEmpty()) View.VISIBLE else View.GONE
        mobileAction.text=when {
            NetworkFeed.current==null -> "Enable notification access below"
            NetworkFeed.privateState=="Ready" -> "Private link ready  ·  Check again"
            else -> NetworkFeed.privateState
        }
    }
    updateMobile()
    fun renderConnectionStatus() {
        updateMobile()
        val statusText = NetworkFeed.status
        connection.text = statusText
        val lower = statusText.lowercase()
        val (accent, fill, border) = when {
            lower.startsWith("connected") -> Triple(Palette.MINT, Palette.MINT_SOFT, Palette.MINT_BORDER)
            "connecting" in lower || "tailscale" in lower -> Triple(Palette.AMBER, Palette.AMBER_SOFT, 0x45FFC269)
            else -> Triple(Palette.LAVENDER, Palette.LAVENDER_SOFT, Palette.LAVENDER_BORDER)
        }
        statusDot.background = roundedDrawable(accent, 999f)
        connection.setTextColor(accent)
        statusPill.background = roundedDrawable(fill, 16f, border, 1f)
    }
    renderConnectionStatus()
    connection.post(object : Runnable {
        override fun run() {
            if (!connection.isAttachedToWindow) return
            renderConnectionStatus()
            connection.postDelayed(this, 1500)
        }
    })

    titleBlock.addView(
        statusPill,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
    )
    header.addView(
        titleBlock,
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
    )
    content.addView(header)
    content.addView(links)
    val quick=LinearLayout(this)
    content.addView(quick,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(10f) })
    fun jump(label:String,target:View) {
        quick.addView(control(label) { rootScroll.smoothScrollTo(0,target.top) },
            LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(3f); marginStart=dp(3f) })
    }


    content.addView(sectionHeader("CAMERA", Palette.MINT))

    // ── Hero Card: Island Master Toggle & 12-Second Preview ──
    val heroCard = card()
    heroCard.addView(
        toggleRow(
            icon = IconKind.RING,
            iconTint = Palette.MINT,
            iconFill = Palette.MINT_SOFT,
            title = "Show camera island",
            subtitle = "Show an indicator at the top of the screen",
            checked = config.getBoolean("island", true),
        ) { on ->
            config.edit().putBoolean("island", on).apply()
            island.calibrate(true)
        },
    )

    val previewStatus = TextView(this).apply {
        text = "12s"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = boldTypeface
        setTextColor(Palette.MINT)
        background = roundedDrawable(Palette.MINT_SOFT, 999f, Palette.MINT_BORDER, 1f)
        setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
    }
    val resetPreviewBadge = Runnable {
        if (previewStatus.isAttachedToWindow) previewStatus.text = "12s"
    }

    val previewButton = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = rippleDrawable(
            fill = Palette.MINT_SOFT,
            radiusDp = 15f,
            strokeColor = Palette.MINT_BORDER,
            strokeDp = 1f,
            rippleColor = Palette.MINT_RIPPLE,
        )
        minimumHeight = dp(52f)
        setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
        isClickable = true
        isFocusable = true
        setOnClickListener {
            startForegroundService(Intent(this@renderSettings, Live::class.java).putExtra("demo", true))
            previewStatus.text = "Active"
            previewStatus.removeCallbacks(resetPreviewBadge)
            previewStatus.postDelayed(resetPreviewBadge, 12000L)
        }
    }
    previewButton.addView(
        GlyphView(this, IconKind.PLAY, Palette.MINT),
        LinearLayout.LayoutParams(dp(18f), dp(18f)).apply {
            marginEnd = dp(12f)
        },
    )
    previewButton.addView(
        TextView(this).apply {
            text = "Preview for 12 seconds"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = boldTypeface
            setTextColor(Palette.TEXT_PRIMARY)
        },
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(10f)
        },
    )
    previewButton.addView(previewStatus)

    heroCard.addView(
        previewButton,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10f)
        },
    )
    content.addView(heroCard)
    jump("Camera",heroCard)

    // ── Shared Live Reticle Preview (updated by both Diameter slider & Alignment buttons) ──
    val reticle = ReticleView(this)

    val cameraCard=card()
    val cameraSummary=helperCaption("")
    cameraCard.choice("Shape","shape",Shape.entries.map { it.label },0)
    cameraCard.choice("Position","anchor",Anchor.entries.map { it.label },0)
    cameraCard.option("Black background","fill",true,IconKind.RING)
    cameraCard.addView(cameraSummary)
    cameraCard.addView(helperCaption("Automatic uses the opening reported by Android. For hidden cameras or an uninterrupted screen, choose the slim bar. Choose a manual shape to set its dimensions."))
    content.addView(cameraCard)
    val rows=mutableMapOf<SizeSetting,View>()
    // ── Section: Size and Touch ──
    lateinit var sliders: Map<SizeSetting, SeekBar>
    content.addView(
        sectionHeader(
            title = "SIZE AND TOUCH",
            accent = Palette.MINT,
            actionLabel = "Reset sizes",
        ) {
            sliders.forEach { (setting, slider) -> slider.progress = setting.initial }
        },
    )

    val sizeCard = card()
    sizeCard.addView(
        toggleRow(
            icon = IconKind.LAYERS,
            iconTint = Palette.MINT,
            iconFill = Palette.MINT_SOFT,
            title = "Show area background",
            checked = config.getBoolean("previewArea", true),
        ) { on ->
            config.edit().putBoolean("previewArea", on).apply()
            island.calibrate(true)
        },
    )

    // Compact legend swatches + original clear explanation
    val legendBar = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4f), dp(2f), dp(4f), dp(6f))
    }
    fun swatch(color: Int, textValue: String) {
        legendBar.addView(
            View(this).apply { background = roundedDrawable(color, 999f) },
            LinearLayout.LayoutParams(dp(8f), dp(8f)).apply { marginEnd = dp(6f) },
        )
        legendBar.addView(
            TextView(this).apply {
                text = textValue
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = mediumTypeface
                setTextColor(Palette.TEXT_SECONDARY)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(14f)
            },
        )
    }
    swatch(Palette.MINT, "Tap area")
    swatch(Palette.STATUS_BLUE, "Status bar")
    sizeCard.addView(legendBar)
    sizeCard.addView(
        helperCaption(
            "Green marks the tap area. Blue marks the space above it. Colors appear only here.",
            topDp = 0f,
            bottomDp = 12f,
        ),
    )
    sizeCard.addView(divider())

    sliders = SizeSetting.entries.associateWith { setting ->
        val current = setting.read(config)
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2f), dp(12f), dp(2f), dp(4f))
        }

        val labelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        labelRow.addView(
            TextView(this).apply {
                text = setting.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = mediumTypeface
                setTextColor(Palette.TEXT_PRIMARY)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10f)
            },
        )
        val valueBadge = TextView(this).apply {
            text = "$current px"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = boldTypeface
            fontFeatureSettings = "tnum"
            setTextColor(Palette.MINT)
            background = roundedDrawable(Palette.WELL, 999f, Palette.WELL_BORDER, 1f)
            setPadding(dp(10f), dp(3f), dp(10f), dp(3f))
        }
        labelRow.addView(valueBadge)
        block.addView(labelRow)

        val slider = SeekBar(this).apply {
            contentDescription = setting.label
            max = setting.high
            min = setting.low
            progress = current
            splitTrack = false
            progressDrawable = buildSliderTrack()
            thumb = buildSliderThumb()
            setPadding(dp(11f), dp(6f), dp(11f), dp(6f))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, px: Int, user: Boolean) {
                    valueBadge.text = "$px px"
                    config.edit().putInt(setting.name, px).apply()
                    island.calibrate(true)
                    refreshCamera()
                }

                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        block.addView(
            slider,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42f)).apply {
                topMargin = dp(4f)
            },
        )
        rows[setting]=block
        sizeCard.addView(block)
        slider
    }
    content.addView(sizeCard)
    refreshCamera={
        val current=island.camera
        val auto=config.getInt("shape",0)==0
        val fitted=auto && current.shape!=Shape.BAR
        rows.getValue(SizeSetting.Diameter).visibility=if(fitted) View.GONE else View.VISIBLE
        rows.getValue(SizeSetting.Span).visibility=if(fitted || current.shape==Shape.CIRCLE) View.GONE else View.VISIBLE
        cameraSummary.text="•  "+current.shape.label+"   ·   "+current.width+" × "+current.height+" px"
        cameraSummary.setTextColor(Palette.MINT)
        reticle.invalidate()
    }

    // ── Section: Ring Alignment ──
    val offsetReadout = TextView(this).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = boldTypeface
        fontFeatureSettings = "tnum"
        setTextColor(Palette.MINT)
        setLineSpacing(dpf(2f), 1f)
    }

    val horizontal=SeekBar(this).apply {
        contentDescription="Horizontal offset"
        val range=resources.displayMetrics.widthPixels/2
        max=range
        min=-range
    }
    val vertical=SeekBar(this).apply {
        contentDescription="Vertical offset"
        max=180
        min=-100
    }
    fun adjust(dx: Int, dy: Int, reset: Boolean = false) {
        val x = if (reset) 0 else (config.getInt("ringX", 0) + dx).coerceIn(horizontal.min,horizontal.max)
        val y = if (reset) 0 else (config.getInt("ringY", 0) + dy).coerceIn(vertical.min,vertical.max)
        config.edit().putInt("ringX", x).putInt("ringY", y).apply()
        offsetReadout.text = "Horizontal  $x px   ·   Vertical  $y px"
        horizontal.progress=x
        vertical.progress=y
        island.calibrate(true)
        refreshCamera()
    }

    content.addView(
        sectionHeader(
            title = "RING ALIGNMENT",
            accent = Palette.LAVENDER,
            actionLabel = "Reset alignment",
        ) {
            adjust(0, 0, true)
        },
    )

    val alignCard = card()
    val alignTop = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(2f), dp(2f), dp(2f), dp(14f))
    }

    alignTop.addView(
        reticle,
        LinearLayout.LayoutParams(dp(58f), dp(58f)).apply {
            marginEnd = dp(14f)
        },
    )
    val alignInfo = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }
    alignInfo.addView(
        TextView(this).apply {
            text = "Camera cutout offset"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = mediumTypeface
            setTextColor(Palette.TEXT_PRIMARY)
        },
    )
    alignInfo.addView(
        offsetReadout,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4f)
        },
    )
    alignInfo.addView(
        TextView(this).apply {
            text = "Nudge 1 px per tap to center around the lens"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Palette.TEXT_MUTED)
            setPadding(0, dp(3f), 0, 0)
        },
    )
    alignTop.addView(
        alignInfo,
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
    )
    alignCard.addView(alignTop)

    val nudgeStrip = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        background = roundedDrawable(Palette.WELL_DARK, 15f, Palette.SURFACE_BORDER, 1f)
        setPadding(dp(5f), dp(5f), dp(5f), dp(5f))
    }

    fun stepButton(kind: IconKind, desc: String, dx: Int, dy: Int, last: Boolean = false) {
        val btn = FrameLayout(this).apply {
            contentDescription = desc
            background = rippleDrawable(
                fill = Palette.WELL,
                radiusDp = 11f,
                strokeColor = Palette.WELL_BORDER,
                strokeDp = 1f,
                rippleColor = Palette.MINT_RIPPLE,
            )
            minimumHeight = dp(48f)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if(config.getBoolean("touchFeedback",true)) it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                adjust(dx, dy)
            }
        }
        btn.addView(
            GlyphView(this, kind, Palette.TEXT_PRIMARY),
            FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER),
        )
        nudgeStrip.addView(
            btn,
            LinearLayout.LayoutParams(0, dp(48f), 1f).apply {
                if (!last) marginEnd = dp(6f)
            },
        )
    }
    stepButton(IconKind.ARROW_LEFT, "Left one pixel", -1, 0)
    stepButton(IconKind.ARROW_UP, "Up one pixel", 0, -1)
    stepButton(IconKind.ARROW_DOWN, "Down one pixel", 0, 1)
    stepButton(IconKind.ARROW_RIGHT, "Right one pixel", 1, 0, last = true)
    for((axis,key) in listOf(horizontal to "ringX",vertical to "ringY")) {
        alignCard.addView(helperCaption(axis.contentDescription.toString()))
        axis.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(view:SeekBar,value:Int,user:Boolean) {
                if(user) {
                    val change=value-config.getInt(key,0)
                    if(axis===horizontal) adjust(change,0) else adjust(0,change)
                }
            }
            override fun onStartTrackingTouch(view:SeekBar) {}
            override fun onStopTrackingTouch(view:SeekBar) {}
        })
        alignCard.addView(axis,-1,dp(44f))
    }
    alignCard.addView(nudgeStrip)
    content.addView(alignCard)

    // Initialize alignment readout, reticle, and live camera ring calibration immediately.
    adjust(0, 0)

    // ── Section: Notification Tray ──
    content.addView(sectionHeader("NOTIFICATION TRAY", Palette.LAVENDER))

    val trayCard = card()
    trayCard.addView(
        toggleRow(
            icon = IconKind.EXPAND,
            iconTint = Palette.LAVENDER,
            iconFill = Palette.LAVENDER_SOFT,
            title = "Expandable notification",
            checked = config.getBoolean("expandInTray", true),
        ) { on ->
            config.edit().putBoolean("expandInTray", on).apply()
        },
    )
    trayCard.addView(
        helperCaption(
            "Pull down on the card for details. Turn off to request Samsung Live Updates instead. Applies on the next update. The camera ring stays available in both modes.",
            topDp = 2f,
            bottomDp = 10f,
        ),
    )
    trayCard.addView(divider())
    trayCard.addView(
        toggleRow(
            icon = IconKind.SPARK,
            iconTint = Palette.LAVENDER,
            iconFill = Palette.LAVENDER_SOFT,
            title = "Session results",
            checked = config.getBoolean("sessionResults", true),
        ) { on ->
            config.edit().putBoolean("sessionResults", on).apply()
            refreshAlerts.forEach { it() }
        },
    )
    trayCard.addView(
        helperCaption(
            "Get a separate alert when a task finishes or fails. A dot on the ring stays until you open the task list.",
            topDp = 2f,
            bottomDp = 4f,
        ),
    )
    content.addView(trayCard)
    val alertHeading=sectionHeader("SOUND & VIBRATION",Palette.MINT)
    content.addView(alertHeading)
    val alerts=card()
    alerts.option("Alert vibration","vibrate")
    alerts.option("Alert sound","sound")
    alerts.option("Touch feedback","touchFeedback",true,IconKind.RING)
    content.addView(alerts)
    val categories=sectionHeader("ALERT TYPES",Palette.LAVENDER)
    content.addView(categories)
    val types=card()
    var expandedEvent:String?=null
    for((event,label) in events) {
        if(types.childCount>0) types.addView(divider())
        val accent=when(event) {
            "Approval" -> Palette.AMBER
            "Input" -> Palette.LAVENDER
            "Failed" -> Palette.ROSE
            else -> Palette.MINT
        }
        val glyph=when(event) {
            "Approval" -> IconKind.SHIELD
            "Input" -> IconKind.LISTEN
            "Failed" -> IconKind.BELL
            else -> IconKind.SPARK
        }
        val row=LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            setPadding(0,dp(12f),0,dp(12f))
            background=rippleDrawable(Color.TRANSPARENT,14f)
        }
        row.addView(iconBadge(glyph,accent,(accent and 0xffffff) or 0x20000000),LinearLayout.LayoutParams(dp(38f),dp(38f)))
        val copy=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        copy.addView(TextView(this).apply {
            text=label
            textSize=16f
            typeface=mediumTypeface
            setTextColor(Palette.TEXT_PRIMARY)
        })
        val summary=helperCaption("",0f,0f).apply { setPadding(0,dp(3f),0,0) }
        copy.addView(summary)
        row.addView(copy,LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=dp(12f); marginEnd=dp(6f) })
        val arrow=GlyphView(this,IconKind.CHEVRON_RIGHT,Palette.TEXT_SECONDARY)
        row.addView(arrow,LinearLayout.LayoutParams(dp(20f),dp(20f)))
        types.addView(row)
        val group=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; visibility=View.GONE }
        refreshAlerts.add {
            val enabled=config.getBoolean("alert$event",true)
            val allowed=event in listOf("Input","Approval") || config.getBoolean("sessionResults",true)
            val sound=config.getBoolean("sound",true) && config.getBoolean("sound$event",true)
            val mode=if(config.getBoolean("vibrate",true)) config.getInt("pattern$event",defaultPattern(event)) else 0
            summary.text=when {
                !allowed -> "Session results off"
                !enabled -> "Off"
                !sound && mode==0 -> "Silent"
                else -> listOfNotNull(if(sound) "Sound" else null, if(mode>0) patterns[mode]+" vibration" else null).joinToString("  ·  ")
            }
            val expanded=expandedEvent==event
            group.visibility=if(expanded) View.VISIBLE else View.GONE
            arrow.rotation=if(expanded) 90f else 0f
            row.stateDescription=if(expanded) "Expanded" else "Collapsed"
        }
        row.setOnClickListener {
            expandedEvent=if(expandedEvent==event) null else event
            refreshAlerts.forEach { it() }
            if(expandedEvent!=null) row.post { rootScroll.smoothScrollTo(0,types.top+row.top-dp(10f)) }
        }
        group.option("Send alert","alert$event")
        group.option("Play sound","sound$event")
        group.choice("Vibration","pattern$event",patterns,defaultPattern(event))
        val actions=LinearLayout(this)
        actions.addView(control("Test") { previewAlert(event) },LinearLayout.LayoutParams(0,-2,1f))
        actions.addView(control("Android settings") { channelSettings(event) },LinearLayout.LayoutParams(0,-2,1.6f).apply { marginStart=dp(8f) })
        group.addView(actions)
        group.addView(helperCaption("Tests use the master sound and vibration switches."))
        types.addView(group)
    }
    refreshAlerts.forEach { it() }
    content.addView(types)
    jump("Alerts",alertHeading)
    jump("Tray",trayCard)
    content.addView(sectionHeader("RING & TASK LIST",Palette.LAVENDER))
    val behavior=card()
    behavior.option("Animate ring","motion",true,IconKind.RING)
    behavior.option("Animate panel","animatePanel",true,IconKind.EXPAND)
    behavior.option("Keep ring after completion","idleRing",true,IconKind.RING)
    behavior.option("Unread dot","dot",true,IconKind.SPARK)
    behavior.option("Show recent results","showRecent",true,IconKind.LAYERS)
    behavior.choice("Recent rows","rows",listOf("1","3","5","10","All"),1)
    behavior.choice("Ring speed","speed",listOf("Slow","Normal","Fast"),1)
    content.addView(behavior)
    jump("Ring",behavior)
    trayCard.option("Show live notification","tray")
    trayCard.option("Mirror T3 notifications","mirror")


    // ── Section: Permissions & System Access ──
    content.addView(sectionHeader("PERMISSIONS & ACCESS", Palette.MINT))

    val overlayAllowed = Settings.canDrawOverlays(this)
    val listenerAllowed = runCatching {
        nm?.isNotificationListenerAccessGranted(ComponentName(this, Mirror::class.java)) == true
    }.getOrDefault(false)
    val notificationsAllowed = runCatching {
        nm?.areNotificationsEnabled() == true
    }.getOrDefault(true)

    fun actionRow(
        icon: IconKind,
        iconTint: Int,
        iconFill: Int,
        title: String,
        statusLabel: String,
        statusColor: Int,
        onClick: () -> Unit,
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56f)
            setPadding(dp(2f), dp(10f), dp(4f), dp(10f))
            background = rippleDrawable(Color.TRANSPARENT, 14f)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        row.addView(
            iconBadge(icon, iconTint, iconFill),
            LinearLayout.LayoutParams(dp(36f), dp(36f)).apply {
                marginEnd = dp(13f)
            },
        )
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        col.addView(
            TextView(this).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = mediumTypeface
                setTextColor(Palette.TEXT_PRIMARY)
            },
        )
        col.addView(
            TextView(this).apply {
                text = statusLabel
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = mediumTypeface
                setTextColor(statusColor)
                setPadding(0, dp(2f), 0, 0)
            },
        )
        row.addView(
            col,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10f)
            },
        )
        row.addView(
            GlyphView(this, IconKind.CHEVRON_RIGHT, Palette.TEXT_MUTED),
            LinearLayout.LayoutParams(dp(16f), dp(16f)),
        )
        return row
    }

    val accessCard = card()
    accessCard.addView(
        actionRow(
            icon = IconKind.OVERLAY,
            iconTint = if (overlayAllowed) Palette.MINT else Palette.AMBER,
            iconFill = if (overlayAllowed) Palette.MINT_SOFT else Palette.AMBER_SOFT,
            title = if (overlayAllowed) "Camera island permission" else "Allow camera island",
            statusLabel = if (overlayAllowed) "Allowed · display over other apps" else "Permission needed to draw the ring",
            statusColor = if (overlayAllowed) Palette.MINT else Palette.AMBER,
        ) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            )
        },
    )
    accessCard.addView(divider())
    accessCard.addView(
        actionRow(
            icon = IconKind.LISTEN,
            iconTint = if (listenerAllowed) Palette.MINT else Palette.AMBER,
            iconFill = if (listenerAllowed) Palette.MINT_SOFT else Palette.AMBER_SOFT,
            title = "T3 notification access",
            statusLabel = if (listenerAllowed) "Enabled · reading T3 updates locally" else "Required to mirror T3 Code status",
            statusColor = if (listenerAllowed) Palette.MINT else Palette.AMBER,
        ) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },
    )
    accessCard.addView(divider())
    accessCard.addView(
        actionRow(
            icon = IconKind.BELL,
            iconTint = if (notificationsAllowed) Palette.LAVENDER else Palette.ROSE,
            iconFill = if (notificationsAllowed) Palette.LAVENDER_SOFT else Palette.ROSE_SOFT,
            title = "Notification settings",
            statusLabel = if (notificationsAllowed) "Channels and Live Updates preferences" else "Notifications are currently disabled",
            statusColor = if (notificationsAllowed) Palette.TEXT_SECONDARY else Palette.ROSE,
        ) {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            )
        },
    )
    content.addView(accessCard)

    // ── Footer Privacy & Tailscale Note ──
    val footer = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.TOP
        background = roundedDrawable(Palette.WELL_DARK, 16f, Palette.DIVIDER, 1f)
        setPadding(dp(14f), dp(13f), dp(14f), dp(13f))
    }
    footer.addView(
        GlyphView(this, IconKind.SHIELD, Palette.TEXT_MUTED),
        LinearLayout.LayoutParams(dp(16f), dp(16f)).apply {
            topMargin = dp(2f)
            marginEnd = dp(10f)
        },
    )
    footer.addView(
        TextView(this).apply {
            text = "Home Wi-Fi connects directly. Away from home, use a device VPN or sign in once to Private link. If the laptop is offline, only notifications from T3 Code are available."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Palette.TEXT_MUTED)
            setLineSpacing(dpf(2.5f), 1f)
        },
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
    )
    content.addView(
        footer,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(14f)
        },
    )

    rootScroll.addView(
        content,
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
    )
    setContentView(rootScroll)
    rootScroll.requestApplyInsets()
    if(intent.getBooleanExtra("alerts",false)) {
        intent.removeExtra("alerts")
        rootScroll.post { rootScroll.scrollTo(0,alertHeading.top) }
    }
}

private fun Context.buildSliderTrack(): LayerDrawable {
    val trackHeight = dp(6f)
    val trackBg = roundedDrawable(Palette.WELL, 999f, Palette.WELL_BORDER, 1f)
    val trackFill = ClipDrawable(
        roundedDrawable(Palette.MINT, 999f),
        Gravity.START,
        ClipDrawable.HORIZONTAL,
    )
    return LayerDrawable(arrayOf(trackBg, trackFill)).apply {
        setId(0, android.R.id.background)
        setId(1, android.R.id.progress)
        setLayerGravity(0, Gravity.CENTER_VERTICAL)
        setLayerGravity(1, Gravity.CENTER_VERTICAL)
        setLayerHeight(0, trackHeight)
        setLayerHeight(1, trackHeight)
    }
}

private fun Context.buildSliderThumb(): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    val size = dp(21f)
    setSize(size, size)
    setColor(Palette.TEXT_PRIMARY)
    setStroke(dp(2.5f), Palette.MINT)
}

private class PillSwitch(ctx: Context) : CompoundButton(ctx) {
    private val density = resources.displayMetrics.density
    private val trackW = (50f * density).toInt()
    private val trackH = (29f * density).toInt()
    private val trackRect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fraction = 0f
    private var animator: ValueAnimator? = null
    private var initialized = false

    init {
        buttonDrawable = null
        background = null
        isClickable = true
        isFocusable = true
        minimumWidth = trackW
        minimumHeight = (44f * density).toInt()
    }

    override fun getAccessibilityClassName(): CharSequence = Switch::class.java.name

    override fun setChecked(checked: Boolean) {
        val changed = isChecked != checked
        super.setChecked(checked)
        val target = if (checked) 1f else 0f
        if (!initialized || !isAttachedToWindow || !changed || !ValueAnimator.areAnimatorsEnabled()) {
            animator?.cancel()
            fraction = target
            initialized = true
            invalidate()
            return
        }
        animator?.cancel()
        animator = ValueAnimator.ofFloat(fraction, target).apply {
            duration = 175L
            interpolator = PathInterpolator(0.22f, 0.8f, 0.22f, 1f)
            addUpdateListener {
                fraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(trackW, widthMeasureSpec),
            resolveSize((40f * density).toInt(), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val cy = height / 2f
        val left = (width - trackW) / 2f
        val top = cy - trackH / 2f
        val radius = trackH / 2f

        trackRect.set(left, top, left + trackW, top + trackH)
        paint.style = Paint.Style.FILL
        paint.color = blendColor(Palette.WELL, Palette.MINT, fraction)
        canvas.drawRoundRect(trackRect, radius, radius, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * density
        paint.color = blendColor(Palette.WELL_BORDER, Palette.MINT, fraction)
        canvas.drawRoundRect(trackRect, radius, radius, paint)

        val inset = 3.5f * density
        val thumbR = (trackH - inset * 2f) / 2f
        val thumbX = left + inset + thumbR + fraction * (trackW - inset * 2f - thumbR * 2f)

        paint.style = Paint.Style.FILL
        paint.color = blendColor(0xFFB3BDCE.toInt(), 0xFF071915.toInt(), fraction)
        canvas.drawCircle(thumbX, cy, thumbR, paint)
    }

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val f = ratio.coerceIn(0f, 1f)
        val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * f).toInt()
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).toInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).toInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).toInt()
        return Color.argb(a, r, g, b)
    }
}

private class RingEmblemView(ctx: Context) : View(ctx) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val corner = 14f * density

        // Subtle obsidian tile
        rect.set(0.5f * density, 0.5f * density, w - 0.5f * density, h - 0.5f * density)
        paint.style = Paint.Style.FILL
        paint.color = Palette.SURFACE
        canvas.drawRoundRect(rect, corner, corner, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * density
        paint.color = Palette.WELL_BORDER
        canvas.drawRoundRect(rect, corner, corner, paint)

        // Camera punch-hole core
        val outerR = minOf(w, h) * 0.30f
        paint.style = Paint.Style.FILL
        paint.color = 0xFF05070B.toInt()
        canvas.drawCircle(cx, cy, outerR, paint)

        // Recessed ring track
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.6f * density
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = 0xFF202E30.toInt()
        canvas.drawCircle(cx, cy, outerR, paint)

        // Primary mint arc + complementary lavender accent arc
        rect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        paint.color = Palette.MINT
        canvas.drawArc(rect, -110f, 228f, false, paint)

        paint.color = Palette.LAVENDER
        paint.strokeWidth = 2.2f * density
        canvas.drawArc(rect, 144f, 68f, false, paint)

        // Subtle lens glint inside core
        paint.style = Paint.Style.FILL
        paint.color = 0xFF1A2233.toInt()
        canvas.drawCircle(cx - outerR * 0.28f, cy - outerR * 0.28f, 1.8f * density, paint)
    }
}

private class ReticleView(ctx: Context) : View(ctx) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val corner = 15f * density

        // Viewport background
        rect.set(0.5f * density, 0.5f * density, w - 0.5f * density, h - 0.5f * density)
        paint.style = Paint.Style.FILL
        paint.color = Palette.WELL_DARK
        canvas.drawRoundRect(rect, corner, corner, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * density
        paint.color = Palette.WELL_BORDER
        canvas.drawRoundRect(rect, corner, corner, paint)

        // Crosshair guides
        val pad = 8f * density
        paint.color = 0xFF232C3D.toInt()
        paint.strokeWidth = 1f * density
        canvas.drawLine(pad, cy, w - pad, cy, paint)
        canvas.drawLine(cx, pad, cx, h - pad, paint)

        // Center lavender anchor tick
        val tick = 3.5f * density
        paint.color = Palette.LAVENDER
        paint.strokeWidth = 1.2f * density
        canvas.drawLine(cx - tick, cy, cx + tick, cy, paint)
        canvas.drawLine(cx, cy - tick, cx, cy + tick, paint)

        val g=Island.get(context).camera
        val scale=minOf(w*.68f/g.width,h*.55f/g.height)
        val rx=cx+(g.x+g.width/2f-g.screen/2f)/g.screen*w*.22f
        rect.set(rx-g.width*scale/2,cy-g.height*scale/2,rx+g.width*scale/2,cy+g.height*scale/2)
        paint.strokeWidth=maxOf(2f,g.stroke*scale)
        paint.color=Palette.MINT
        canvas.drawRoundRect(rect,g.radius*scale,g.radius*scale,paint)
    }
}

private class GlyphView(
    ctx: Context,
    private val kind: IconKind,
    private val tint: Int,
) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = minOf(w, h)
        if (s <= 0f) return
        val ox = (w - s) / 2f
        val oy = (h - s) / 2f

        fun x(v: Float) = ox + v * s
        fun y(v: Float) = oy + v * s

        paint.color = tint
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.105f
        path.reset()

        when (kind) {
            IconKind.RING -> {
                rect.set(x(0.16f), y(0.16f), x(0.84f), y(0.84f))
                canvas.drawArc(rect, -95f, 255f, false, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(x(0.50f), y(0.50f), s * 0.14f, paint)
            }

            IconKind.PLAY -> {
                path.moveTo(x(0.28f), y(0.18f))
                path.lineTo(x(0.82f), y(0.50f))
                path.lineTo(x(0.28f), y(0.82f))
                path.close()
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }

            IconKind.LAYERS -> {
                rect.set(x(0.14f), y(0.16f), x(0.86f), y(0.42f))
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, paint)
                rect.set(x(0.14f), y(0.56f), x(0.86f), y(0.86f))
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, paint)
            }

            IconKind.EXPAND -> {
                rect.set(x(0.14f), y(0.16f), x(0.86f), y(0.84f))
                canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, paint)
                canvas.drawLine(x(0.32f), y(0.38f), x(0.68f), y(0.38f), paint)
                path.moveTo(x(0.36f), y(0.56f))
                path.lineTo(x(0.50f), y(0.69f))
                path.lineTo(x(0.64f), y(0.56f))
                canvas.drawPath(path, paint)
            }

            IconKind.SPARK -> {
                rect.set(x(0.16f), y(0.22f), x(0.76f), y(0.82f))
                canvas.drawArc(rect, 20f, 290f, false, paint)
                path.moveTo(x(0.33f), y(0.53f))
                path.lineTo(x(0.45f), y(0.64f))
                path.lineTo(x(0.64f), y(0.43f))
                canvas.drawPath(path, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(x(0.80f), y(0.22f), s * 0.11f, paint)
            }

            IconKind.OVERLAY -> {
                rect.set(x(0.14f), y(0.26f), x(0.72f), y(0.84f))
                canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, paint)
                rect.set(x(0.38f), y(0.14f), x(0.86f), y(0.60f))
                canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, paint)
            }

            IconKind.LISTEN -> {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(x(0.50f), y(0.50f), s * 0.095f, paint)
                paint.style = Paint.Style.STROKE
                rect.set(x(0.28f), y(0.28f), x(0.72f), y(0.72f))
                canvas.drawArc(rect, -45f, 90f, false, paint)
                canvas.drawArc(rect, 135f, 90f, false, paint)
                rect.set(x(0.12f), y(0.12f), x(0.88f), y(0.88f))
                canvas.drawArc(rect, -45f, 90f, false, paint)
                canvas.drawArc(rect, 135f, 90f, false, paint)
            }

            IconKind.BELL -> {
                path.moveTo(x(0.24f), y(0.68f))
                path.lineTo(x(0.76f), y(0.68f))
                path.moveTo(x(0.30f), y(0.68f))
                path.lineTo(x(0.30f), y(0.44f))
                path.cubicTo(x(0.30f), y(0.24f), x(0.70f), y(0.24f), x(0.70f), y(0.44f))
                path.lineTo(x(0.70f), y(0.68f))
                canvas.drawPath(path, paint)
                canvas.drawLine(x(0.42f), y(0.82f), x(0.58f), y(0.82f), paint)
            }

            IconKind.SHIELD -> {
                path.moveTo(x(0.50f), y(0.14f))
                path.lineTo(x(0.80f), y(0.26f))
                path.lineTo(x(0.80f), y(0.52f))
                path.cubicTo(x(0.80f), y(0.70f), x(0.66f), y(0.81f), x(0.50f), y(0.88f))
                path.cubicTo(x(0.34f), y(0.81f), x(0.20f), y(0.70f), x(0.20f), y(0.52f))
                path.lineTo(x(0.20f), y(0.26f))
                path.close()
                canvas.drawPath(path, paint)
            }

            IconKind.RESET -> {
                rect.set(x(0.18f), y(0.18f), x(0.82f), y(0.82f))
                canvas.drawArc(rect, -140f, 285f, false, paint)
                path.moveTo(x(0.255f), y(0.14f))
                path.lineTo(x(0.255f), y(0.295f))
                path.lineTo(x(0.41f), y(0.295f))
                canvas.drawPath(path, paint)
            }

            IconKind.CHEVRON_RIGHT -> {
                path.moveTo(x(0.36f), y(0.22f))
                path.lineTo(x(0.66f), y(0.50f))
                path.lineTo(x(0.36f), y(0.78f))
                canvas.drawPath(path, paint)
            }

            IconKind.ARROW_LEFT -> {
                canvas.drawLine(x(0.76f), y(0.50f), x(0.26f), y(0.50f), paint)
                path.moveTo(x(0.46f), y(0.28f))
                path.lineTo(x(0.24f), y(0.50f))
                path.lineTo(x(0.46f), y(0.72f))
                canvas.drawPath(path, paint)
            }

            IconKind.ARROW_RIGHT -> {
                canvas.drawLine(x(0.24f), y(0.50f), x(0.74f), y(0.50f), paint)
                path.moveTo(x(0.54f), y(0.28f))
                path.lineTo(x(0.76f), y(0.50f))
                path.lineTo(x(0.54f), y(0.72f))
                canvas.drawPath(path, paint)
            }

            IconKind.ARROW_UP -> {
                canvas.drawLine(x(0.50f), y(0.76f), x(0.50f), y(0.26f), paint)
                path.moveTo(x(0.28f), y(0.46f))
                path.lineTo(x(0.50f), y(0.24f))
                path.lineTo(x(0.72f), y(0.46f))
                canvas.drawPath(path, paint)
            }

            IconKind.ARROW_DOWN -> {
                canvas.drawLine(x(0.50f), y(0.24f), x(0.50f), y(0.74f), paint)
                path.moveTo(x(0.28f), y(0.54f))
                path.lineTo(x(0.50f), y(0.76f))
                path.lineTo(x(0.72f), y(0.54f))
                canvas.drawPath(path, paint)
            }
        }
    }
}
