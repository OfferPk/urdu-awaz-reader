package pk.offer.urduawaz

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import pk.offer.urduawaz.core.GuidanceLogic
import pk.offer.urduawaz.core.UiLogic
import pk.offer.urduawaz.core.QuietHours

/**
 * Urdu main screen: big on/off, permission status + guidance, speech
 * rate, chat name, Urdu-only toggle, floating button toggle, voice test.
 */
class MainActivity : Activity() {

    private lateinit var masterButton: Button
    private lateinit var statusText: TextView
    private lateinit var voiceStatusText: TextView
    private lateinit var chatNameInput: EditText
    private lateinit var urduOnlySwitch: Switch
    private lateinit var floatingSwitch: Switch
    private lateinit var rateLabel: TextView
    private lateinit var quietLabel: TextView
    private lateinit var quietSwitch: Switch
    private lateinit var dndSwitch: Switch
    private lateinit var pitchLabel: TextView
    private lateinit var voiceLabel: TextView
    private lateinit var batteryText: TextView
    private lateinit var nextStepText: TextView
    private lateinit var checklistText: TextView
    private lateinit var speakingText: TextView
    private lateinit var repeatButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SpeechEngine.init(this)
        buildUi()
        SpeechEngine.setStatusListener { runOnUiThread { refresh() } }
        SpeechEngine.setSpeakingListener { _, _ -> runOnUiThread { refreshSpeaking() } }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        SpeechEngine.setStatusListener(null)
        SpeechEngine.setSpeakingListener(null)
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float = 17f, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(0f, 1.3f)
            setPadding(0, dp(10), 0, dp(4))
        }

    private fun actionButton(text: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 18f
            minHeight = dp(UiLogic.MIN_TOUCH_DP)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }

    private fun bigSwitch(text: String, checked: Boolean, onChange: (Boolean) -> Unit): Switch =
        Switch(this).apply {
            this.text = text
            textSize = 18f
            minHeight = dp(UiLogic.MIN_TOUCH_DP)
            setLineSpacing(0f, 1.3f)
            isChecked = checked
            setPadding(0, dp(12), 0, dp(12))
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }

        root.addView(label("اردو آواز", 30f, bold = true))
        root.addView(
            label(
                "یہ ایپ واٹس ایپ پر صرف Muse کے پیغام اردو آواز میں پڑھ کر سناتی ہے۔ " +
                    "آپ کے اپنے پیغام کبھی نہیں پڑھے جاتے، اور کوئی اور چیٹ نہیں کھولی جاتی۔ " +
                    "اس ایپ میں انٹرنیٹ کی اجازت ہی نہیں، اس لیے کوئی بات فون سے باہر نہیں جاتی۔",
                16f
            )
        )

        masterButton = Button(this).apply {
            textSize = 24f
            setPadding(dp(16), dp(20), dp(16), dp(20))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
            setOnClickListener {
                val nowEnabled = !Settings.isEnabled(this@MainActivity)
                Settings.setEnabled(this@MainActivity, nowEnabled)
                refresh()
            }
        }
        root.addView(masterButton)
        speakingText = label("", 17f, bold = true)
        root.addView(speakingText)

        root.addView(actionButton("آواز بند کرو (ابھی چپ)") { SpeechEngine.stop() })
        root.addView(
            actionButton("روکو / پھر سناؤ (لمبی رپورٹ)") {
                if (SpeechEngine.isPaused()) {
                    SpeechEngine.resume(this)
                } else if (!SpeechEngine.pause()) {
                    Toast.makeText(this, "ابھی کچھ نہیں بول رہی", Toast.LENGTH_SHORT).show()
                }
                refreshSpeaking()
            }
        )
        root.addView(
            actionButton("یہ حصہ چھوڑ دو، اگلا سناؤ") {
                if (!SpeechEngine.skipCurrent(this)) {
                    Toast.makeText(this, "ابھی کچھ نہیں بول رہی", Toast.LENGTH_SHORT).show()
                }
                refreshSpeaking()
            }
        )
        root.addView(
            actionButton("آواز ٹیسٹ کرو") {
                SpeechEngine.speakTest(
                    this,
                    "السلام علیکم۔ یہ اردو آواز کا امتحان ہے۔ اب Muse کی رپورٹ آپ کو سنائی دے گی۔"
                )
            }
        )

        repeatButton = actionButton("آخری پیغام دوبارہ سناؤ") {
            if (!SpeechEngine.repeatLast(this)) {
                Toast.makeText(this, "ابھی کوئی پیغام نہیں سنایا گیا", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(repeatButton)

        root.addView(label("تیاری کی فہرست", 20f, bold = true))
        checklistText = label("", 18f)
        root.addView(checklistText)
        root.addView(label("اجازتیں اور حالت", 20f, bold = true))
        statusText = label("", 16f)
        root.addView(statusText)
        voiceStatusText = label("", 16f)
        root.addView(voiceStatusText)

        root.addView(
            actionButton("۱۔ نوٹیفکیشن تک رسائی دو") {
                startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        )
        root.addView(
            label(
                "فہرست میں «اردو آواز» چن کر اجازت دیں۔ اس سے Muse کا نیا پیغام آتے ہی سنائی دے گا۔",
                14f
            )
        )
        root.addView(
            actionButton("۲۔ چیٹ پڑھنے کی اجازت دو (Accessibility)") {
                startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        )
        root.addView(
            label(
                "Installed apps / ڈاؤن لوڈ شدہ ایپس میں «اردو آواز» کھول کر آن کریں۔ " +
                    "یہ صرف واٹس ایپ کی Muse چیٹ کھلی ہو تو نیا پیغام پڑھتی ہے؛ " +
                    "آپ کی طرف والا (عام طور پر دائیں) یا ٹک والا ببل آپ کا ہوتا ہے اور کبھی نہیں پڑھا جاتا؛ سمت ٹک والے ببل سے خود سیکھی جاتی ہے۔",
                14f
            )
        )
        root.addView(
            actionButton("۳۔ اردو آواز کی سیٹنگ کھولو") {
                openTtsSettings()
            }
        )
        root.addView(
            label(
                "اگر اردو آواز نہ ہو تو یہاں سے اردو (پاکستان) آواز ڈاؤن لوڈ کریں، پھر واپس آ کر آواز ٹیسٹ کرو دبائیں۔",
                14f
            )
        )

        root.addView(
            actionButton("۴۔ بیٹری کی پابندی ختم کرو") {
                openBatterySettings()
            }
        )
        batteryText = label("", 16f)
        root.addView(batteryText)
        root.addView(
            label(
                "کچھ فون بیٹری بچانے کے لیے پیچھے چلتی ایپ بند کر دیتے ہیں، پھر پیغام آئے تو آواز نہیں آتی۔ " +
                    "فہرست میں «اردو آواز» چن کر «پابندی نہ لگاؤ / Unrestricted» کر دیں۔",
                14f
            )
        )
        nextStepText = label("", 17f, bold = true)
        root.addView(nextStepText)

        root.addView(label("چیٹ کا نام", 20f, bold = true))
        root.addView(
            label(
                "واٹس ایپ میں Muse والی چیٹ کا جو نام نظر آتا ہے وہی یہاں لکھیں۔ عام طور پر یہ Muse ہوتا ہے۔",
                14f
            )
        )
        chatNameInput = EditText(this).apply {
            setText(Settings.chatName(this@MainActivity))
            textSize = 20f
            minHeight = dp(UiLogic.MIN_TOUCH_DP)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            gravity = Gravity.START
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        root.addView(chatNameInput)
        root.addView(
            actionButton("چیٹ کا نام محفوظ کرو") {
                Settings.setChatName(this, chatNameInput.text.toString())
                Toast.makeText(this, "محفوظ ہو گیا", Toast.LENGTH_SHORT).show()
                refresh()
            }
        )

        root.addView(label("آواز کی رفتار", 20f, bold = true))
        rateLabel = label("", 16f)
        root.addView(rateLabel)
        val rateBar = SeekBar(this).apply {
            max = 100
            minHeight = dp(UiLogic.MIN_SLIDER_DP)
            setPadding(dp(12), dp(18), dp(12), dp(18))
            progress = rateToProgress(Settings.speechRate(this@MainActivity))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val rate = progressToRate(progress)
                    Settings.setSpeechRate(this@MainActivity, rate)
                    rateLabel.text = rateText(rate)
                }

                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        root.addView(rateBar)

        root.addView(label("آواز کا اتار چڑھاؤ", 20f, bold = true))
        pitchLabel = label("", 16f)
        root.addView(pitchLabel)
        val pitchBar = SeekBar(this).apply {
            max = 100
            minHeight = dp(UiLogic.MIN_SLIDER_DP)
            setPadding(dp(12), dp(18), dp(12), dp(18))
            progress = ((Settings.speechPitch(this@MainActivity) - 0.8f) / 0.4f * 100)
                .toInt().coerceIn(0, 100)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val pitch = 0.8f + progress / 100f * 0.4f
                    Settings.setSpeechPitch(this@MainActivity, pitch)
                    pitchLabel.text = pitchText(Settings.speechPitch(this@MainActivity))
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        root.addView(pitchBar)

        root.addView(label("اردو آواز کا انتخاب", 20f, bold = true))
        voiceLabel = label("", 16f)
        root.addView(voiceLabel)
        root.addView(
            actionButton("دوسری اردو آواز لگاؤ") {
                val name = SpeechEngine.cycleVoice(this)
                if (name == null) {
                    Toast.makeText(
                        this, "اس فون میں ایک ہی اردو آواز ہے یا آواز تیار نہیں",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    SpeechEngine.speakTest(this, "یہ نئی اردو آواز ہے۔")
                }
                refresh()
            }
        )

        urduOnlySwitch = bigSwitch(
            "صرف اردو حروف والے پیغام پڑھو", Settings.urduOnly(this)
        ) { checked -> Settings.setUrduOnly(this, checked) }
        root.addView(urduOnlySwitch)
        root.addView(
            label(
                "آن رکھیں تو رومن اردو یا انگریزی پیغام نہیں بولا جائے گا، کیونکہ اردو آواز میں وہ عجیب لگتا ہے۔ رپورٹ اردو حروف میں آتی ہے۔",
                14f
            )
        )

        floatingSwitch = bigSwitch(
            "تیرتا ہوا آن/بند بٹن دکھاؤ", Settings.floatingButton(this)
        ) { checked ->
            Settings.setFloatingButton(this, checked)
            updateFloatingButton(checked)
        }
        root.addView(floatingSwitch)
        root.addView(
            label(
                "چھوٹا بٹن واٹس ایپ کے اوپر رہے گا؛ دبانے سے آواز آن/بند ہوگی اور کھینچ کر جگہ بدل سکتے ہیں۔ اس کے لیے «دوسری ایپس کے اوپر دکھانے» کی اجازت مانگی جائے گی۔",
                14f
            )
        )

        root.addView(label("خاموشی کے اوقات (رات کو آواز بند)", 20f, bold = true))
        quietSwitch = bigSwitch(
            "خاموشی کے اوقات آن کرو", Settings.quietEnabled(this)
        ) { checked ->
            Settings.setQuietEnabled(this, checked)
            refresh()
        }
        root.addView(quietSwitch)
        quietLabel = label("", 16f)
        root.addView(quietLabel)
        root.addView(actionButton("شروع کا وقت ایک گھنٹہ آگے کرو") {
            Settings.setQuietStartHour(this, Settings.quietStartHour(this) + 1)
            refresh()
        })
        root.addView(actionButton("ختم کا وقت ایک گھنٹہ آگے کرو") {
            Settings.setQuietEndHour(this, Settings.quietEndHour(this) + 1)
            refresh()
        })
        root.addView(
            label(
                "مثال: شروع 23:00 اور ختم 07:00 ہو تو رات بھر آواز نہیں آئے گی۔ " +
                    "اس دوران آنے والا پیغام بعد میں اکٹھا نہیں بولا جائے گا۔ " +
                    "یہ پہلے سے بند ہے؛ آپ خود آن کریں تو ہی خاموشی ہوگی۔",
                14f
            )
        )
        dndSwitch = bigSwitch(
            "فون کے «پریشان نہ کرو» (Do Not Disturb) کا احترام کرو",
            Settings.respectDnd(this)
        ) { checked -> Settings.setRespectDnd(this, checked) }
        root.addView(dndSwitch)

        root.addView(
            label(
                "نوٹ: پیغام کا متن نہ محفوظ ہوتا ہے نہ کہیں بھیجا جاتا ہے۔ " +
                    "ایک پیغام بولتے ہوئے دوسرا آ جائے تو وہ قطار میں لگ جاتا ہے، کٹتا نہیں۔",
                14f
            )
        )

        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: Exception) { "?" }
        root.addView(label("ورژن: " + versionName, 14f))

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun rateToProgress(rate: Float): Int =
        ((rate - 0.6f) / 1.0f * 100).toInt().coerceIn(0, 100)

    private fun progressToRate(progress: Int): Float = 0.6f + progress / 100f

    private fun rateText(rate: Float): String =
        "رفتار: " + String.format("%.2f", rate) + " گنا"

    private fun pitchText(pitch: Float): String =
        "اتار چڑھاؤ: " + String.format("%.2f", pitch) + " گنا (1.00 عام ہے)"

    private fun isBatteryUnrestricted(): Boolean {
        return try {
            val pm = getSystemService(PowerManager::class.java)
            pm?.isIgnoringBatteryOptimizations(packageName) == true
        } catch (_: Exception) {
            false
        }
    }

    private fun openBatterySettings() {
        // Settings-list intent: no new manifest permission needed.
        try {
            startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(AndroidSettings.ACTION_BATTERY_SAVER_SETTINGS))
            } catch (_: Exception) {
                startActivity(Intent(AndroidSettings.ACTION_SETTINGS))
            }
        }
    }

    private fun openTtsSettings() {
        val install = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
        val settings = Intent("com.android.settings.TTS_SETTINGS")
        try {
            startActivity(settings)
        } catch (_: Exception) {
            try {
                startActivity(install)
            } catch (_: Exception) {
                startActivity(Intent(AndroidSettings.ACTION_SETTINGS))
            }
        }
    }

    private fun updateFloatingButton(show: Boolean) {
        if (!show) {
            stopService(Intent(this, FloatingButtonService::class.java))
            return
        }
        if (!AndroidSettings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "پہلے «دوسری ایپس کے اوپر دکھانے» کی اجازت دیں، پھر واپس آئیں",
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(
                    Intent(
                        AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (_: Exception) {
                startActivity(Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }
            return
        }
        startService(Intent(this, FloatingButtonService::class.java))
    }

    private fun isNotificationAccessGranted(): Boolean {
        val enabled = AndroidSettings.Secure.getString(
            contentResolver, "enabled_notification_listeners"
        ) ?: return false
        return enabled.split(":").any { it.startsWith(packageName) }
    }

    private fun isAccessibilityGranted(): Boolean {
        val enabled = AndroidSettings.Secure.getString(
            contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(":").any { it.startsWith(packageName) }
    }

    private fun refreshSpeaking() {
        if (::repeatButton.isInitialized) {
            val hasLast = SpeechEngine.hasLastSpoken()
            repeatButton.isEnabled = hasLast
            repeatButton.alpha = if (hasLast) 1f else 0.45f
        }
        if (!::speakingText.isInitialized) return
        speakingText.text = when {
            SpeechEngine.isPaused() ->
                "رکی ہوئی ہے — «پھر سناؤ» دبائیں (باقی حصے: " + SpeechEngine.queuedParts() + ")"
            SpeechEngine.isSpeaking() || SpeechEngine.queuedParts() > 0 ->
                "ابھی بول رہی ہے… (باقی حصے: " + SpeechEngine.queuedParts() + ")"
            else -> "ابھی خاموش ہے"
        }
    }

    private fun refresh() {
        refreshSpeaking()
        if (!::masterButton.isInitialized) return
        val enabled = Settings.isEnabled(this)
        masterButton.text = if (enabled) "آواز آن ہے — بند کرنے کے لیے دبائیں" else "آواز بند ہے — آن کرنے کے لیے دبائیں"
        masterButton.setBackgroundColor(if (enabled) Color.rgb(27, 94, 32) else Color.rgb(90, 90, 90))
        masterButton.setTextColor(Color.WHITE)

        val notif = isNotificationAccessGranted()
        val access = isAccessibilityGranted()
        statusText.text =
            "نوٹیفکیشن رسائی: " + if (notif) "مل گئی ✓" else "ابھی نہیں ملی ✗" +
                "\nچیٹ پڑھنے کی اجازت: " + if (access) "مل گئی ✓" else "ابھی نہیں ملی ✗" +
                "\nچیٹ کا نام: " + Settings.chatName(this)
        if (::batteryText.isInitialized) {
            val battery = isBatteryUnrestricted()
            batteryText.text = "بیٹری پابندی: " +
                if (battery) "ختم ہے ✓ ایپ پیچھے چلتی رہے گی"
                else "لگی ہوئی ہے ✗ فون ایپ بند کر سکتا ہے"
            if (::nextStepText.isInitialized) {
                val voiceReady =
                    SpeechEngine.urduVoiceStatus == UrduVoiceStatus.READY
                val done = GuidanceLogic.completedCount(notif, access, voiceReady, battery)
                nextStepText.text = "تیاری: " + done + "/۴ مکمل (" +
                    UiLogic.progressPercent(notif, access, voiceReady, battery) +
                    "٪) — " + when (
                    GuidanceLogic.nextStep(notif, access, voiceReady, battery)
                ) {
                    GuidanceLogic.Step.NOTIFICATION_ACCESS -> "اگلا قدم: بٹن ۱ سے نوٹیفکیشن رسائی دیں"
                    GuidanceLogic.Step.ACCESSIBILITY -> "اگلا قدم: بٹن ۲ سے چیٹ پڑھنے کی اجازت دیں"
                    GuidanceLogic.Step.URDU_VOICE -> "اگلا قدم: بٹن ۳ سے اردو آواز لگائیں"
                    GuidanceLogic.Step.BATTERY -> "اگلا قدم: بٹن ۴ سے بیٹری پابندی ختم کریں"
                    GuidanceLogic.Step.DONE -> "سب تیار ہے ✓ اب Muse کا پیغام سنائی دے گا"
                }
            }
        }

        if (::checklistText.isInitialized) {
            val voiceReady = SpeechEngine.urduVoiceStatus == UrduVoiceStatus.READY
            val rows = UiLogic.checklist(
                notif, access, voiceReady, isBatteryUnrestricted()
            )
            val names = mapOf(
                GuidanceLogic.Step.NOTIFICATION_ACCESS to "۱۔ نوٹیفکیشن رسائی",
                GuidanceLogic.Step.ACCESSIBILITY to "۲۔ چیٹ پڑھنے کی اجازت",
                GuidanceLogic.Step.URDU_VOICE to "۳۔ اردو آواز",
                GuidanceLogic.Step.BATTERY to "۴۔ بیٹری پابندی ختم"
            )
            checklistText.text = rows.joinToString("\n") { row ->
                (if (row.done) "✓ " else "✗ ") + names[row.step] +
                    if (row.isNext) "  ← اگلا قدم" else ""
            }
        }

        voiceStatusText.text = when (SpeechEngine.urduVoiceStatus) {
            UrduVoiceStatus.READY -> "اردو آواز: موجود ہے ✓"
            UrduVoiceStatus.MISSING_DATA ->
                "اردو آواز: اس فون میں اردو آواز کا ڈیٹا نہیں ہے ✗\nنیچے والے بٹن ۳ سے اردو آواز ڈاؤن لوڈ کریں۔"
            UrduVoiceStatus.NOT_SUPPORTED ->
                "اردو آواز: یہ آواز انجن اردو نہیں بول سکتا ✗\nبٹن ۳ سے اردو آواز والی سیٹنگ دیکھیں۔"
            UrduVoiceStatus.ENGINE_FAILED ->
                "اردو آواز: آواز انجن شروع نہیں ہوا ✗\nبٹن ۳ سے سیٹنگ دیکھیں۔"
            UrduVoiceStatus.UNKNOWN -> "اردو آواز: جانچ ہو رہی ہے…"
        }

        rateLabel.text = rateText(Settings.speechRate(this))
        if (::pitchLabel.isInitialized) {
            pitchLabel.text = pitchText(Settings.speechPitch(this))
        }
        if (::voiceLabel.isInitialized) {
            val names = SpeechEngine.urduVoiceNames()
            val chosen = Settings.voiceName(this)
            voiceLabel.text = when {
                names.isEmpty() -> "اردو آوازیں: جانچ ہو رہی ہے یا کوئی نہیں ملی"
                chosen != null && chosen in names ->
                    "منتخب آواز: " + chosen + " (کل " + names.size + " اردو آوازیں)"
                else -> "منتخب آواز: فون کی عام اردو آواز (کل " + names.size + " اردو آوازیں)"
            }
        }
        if (::quietLabel.isInitialized) {
            quietLabel.text = "خاموشی: " +
                QuietHours.hourLabel(Settings.quietStartHour(this)) + " سے " +
                QuietHours.hourLabel(Settings.quietEndHour(this)) + " تک" +
                if (Settings.quietEnabled(this)) " (آن)" else " (بند)"
            if (::quietSwitch.isInitialized &&
                quietSwitch.isChecked != Settings.quietEnabled(this)
            ) quietSwitch.isChecked = Settings.quietEnabled(this)
            if (::dndSwitch.isInitialized &&
                dndSwitch.isChecked != Settings.respectDnd(this)
            ) dndSwitch.isChecked = Settings.respectDnd(this)
        }
        if (::urduOnlySwitch.isInitialized) urduOnlySwitch.isChecked = Settings.urduOnly(this)
        if (::floatingSwitch.isInitialized) {
            val floatingOn = Settings.floatingButton(this) && AndroidSettings.canDrawOverlays(this)
            if (floatingSwitch.isChecked != floatingOn) {
                floatingSwitch.isChecked = floatingOn
            }
            if (floatingOn) {
                try {
                    startService(Intent(this, FloatingButtonService::class.java))
                } catch (_: Exception) {
                    // Will start next time the user toggles it.
                }
            }
        }
    }
}
