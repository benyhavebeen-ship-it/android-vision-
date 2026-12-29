package dev.kurucan.vision

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import rikka.shizuku.Shizuku

/** Regular app screen: setup status, selection method and entry into VR. */
class StartActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private lateinit var list: LinearLayout

    private var pendingStereo = true
    private val roomPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            prefs.room = false
            Toast.makeText(this, "لا يمكن مسح الغرفة دون إذن الكاميرا", Toast.LENGTH_SHORT).show()
        }
        launch(pendingStereo)
    }

    private val binderReady = Shizuku.OnBinderReceivedListener { runOnUiThread(::render) }
    private val binderDead = Shizuku.OnBinderDeadListener { runOnUiThread(::render) }
    private val permission = Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread(::render) }
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        prefs.hands = granted
        if (!granted) Toast.makeText(this, "لن يعمل تتبع اليد دون إذن الكاميرا", Toast.LENGTH_SHORT).show()
        render()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        prefs = Prefs(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        setContentView(ScrollView(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF26324A.toInt(), 0xFF54506B.toInt(), 0xFF8C6A6C.toInt()))
            isFillViewport = true
            addView(list, MATCH_PARENT, WRAP_CONTENT)
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                list.setPadding(dp(20), bars.top + dp(28), dp(20), bars.bottom + dp(20))
                insets
            }
        })
        Shizuku.addBinderReceivedListenerSticky(binderReady)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permission)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReady)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permission)
        super.onDestroy()
    }

    private fun render() {
        list.removeAllViews()
        list.addView(label("Vision", 38f, 700))
        list.addView(label("ضع هاتفك داخل نظارة الواقع الافتراضي وستظهر تطبيقاتك حولك.", 16f, 400, 0.75f).apply { setPadding(0, dp(6), 0, dp(24)) })

        card {
            val state = ShellClient.state(this@StartActivity)
            addView(label("نوافذ التطبيقات", 18f, 650))
            val (message, action) = when (state) {
                ShellClient.State.NOT_INSTALLED -> "يتطلب تشغيل التطبيقات داخل الواقع الافتراضي تطبيق Shizuku المجاني. لا يحتاج إلى صلاحيات الروت." to "تثبيت Shizuku"
                ShellClient.State.NOT_RUNNING -> "تم تثبيت Shizuku لكنه غير مُشغّل. افتحه وأكمل «البدء عبر تصحيح الأخطاء اللاسلكي». كرر ذلك بعد كل إعادة تشغيل." to "فتح Shizuku"
                ShellClient.State.NO_PERMISSION -> "Shizuku يعمل. الخطوة الأخيرة: امنح هذا التطبيق الإذن." to "منح الإذن"
                ShellClient.State.READY -> "جاهز. ستُفتح تطبيقاتك كنوافذ داخل الواقع الافتراضي." to null
            }
            addView(label(message, 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, 0) })
            if (action != null) addView(button(action, false) { resolve(state) }, params(top = 14))
        }

        card {
            addView(label("كيف تريد التحديد؟", 18f, 650))
            addView(label("يمكنك دائماً استخدام زر رفع الصوت أو وحدة تحكم Bluetooth أو الفأرة أو زر النظارة.", 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(toggle("التحديد بالنظر", prefs.dwell) { prefs.dwell = it })
            addView(toggle("تتبع اليد (اترك الكاميرا الخلفية مكشوفة)", prefs.hands) {
                if (it && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
                    cameraPermission.launch(Manifest.permission.CAMERA)
                else prefs.hands = it
            })
        }

        card {
            addView(label("الغرفة", 18f, 650))
            addView(label("يتم مسح الغرفة عند الدخول لتثبيت النوافذ على الجدران أو إبعادها. لا تغادر صور الكاميرا الهاتف.", 15f, 400, 0.8f).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(toggle("امسح الغرفة عند الدخول", prefs.room) { prefs.room = it })
        }

        card {
            addView(label("فيديو تجريبي", 18f, 650))
            addView(label(
                "When on, the headset view is recorded as a flat, sharp 1080p video for the whole VR session (no audio). " +
                    "It is saved to Movies/Vision in your gallery when you leave VR. The phone runs a little warmer while recording.",
                15f, 400, 0.8f,
            ).apply { setPadding(0, dp(6), 0, dp(6)) })
            addView(toggle("تسجيل فيديو تجريبي", prefs.demo) { prefs.demo = it })
        }

        list.addView(button("ابدأ الواقع الافتراضي", true) { enter(true) }, params(top = 10))
        list.addView(button("جرّب دون نظارة", false) { enter(false) }, params(top = 10))
        list.addView(label("للخروج، اختر أيقونة الخروج على اليسار أو استخدم إيماءة الرجوع في الشاشة الرئيسية.", 13f, 400, 0.7f).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        })
    }

    private fun enter(stereo: Boolean) {
        if (prefs.room && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingStereo = stereo
            roomPermission.launch(Manifest.permission.CAMERA)
        } else launch(stereo)
    }

    private fun launch(stereo: Boolean) {
        prefs.stereo = stereo
        startActivity(Intent(this, VrActivity::class.java))
    }

    private fun resolve(state: ShellClient.State) {
        val opened = runCatching {
            when (state) {
                ShellClient.State.NOT_INSTALLED ->
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${ShellClient.SHIZUKU}")))
                ShellClient.State.NOT_RUNNING ->
                    startActivity(packageManager.getLaunchIntentForPackage(ShellClient.SHIZUKU)!!)
                ShellClient.State.NO_PERMISSION ->
                    if (Shizuku.shouldShowRequestPermissionRationale()) startActivity(packageManager.getLaunchIntentForPackage(ShellClient.SHIZUKU)!!)
                    else Shizuku.requestPermission(1)
                ShellClient.State.READY -> Unit
            }
        }
        if (opened.isFailure) Toast.makeText(this, "تعذر فتح Shizuku", Toast.LENGTH_SHORT).show()
    }

    private fun card(build: LinearLayout.() -> Unit) {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(0x26FFFFFF)
                setStroke(dp(1), 0x33FFFFFF)
            }
            build()
        }
        list.addView(view, params(bottom = 14))
    }

    private fun label(value: String, size: Float, weight: Int, alpha: Float = 1f) = TextView(this).apply {
        text = value
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_RTL
        textSize = size
        typeface = resources.getFont(R.font.inter)
        fontVariationSettings = "'wght' $weight"
        setTextColor(Color.argb((alpha * 255).toInt(), 255, 255, 255))
        setLineSpacing(0f, 1.1f)
    }

    private fun button(value: String, primary: Boolean, action: () -> Unit): View = label(value, 17f, 600).apply {
        gravity = Gravity.CENTER
        minHeight = dp(54)
        if (primary) setTextColor(0xFF1C2433.toInt())
        val shape = GradientDrawable().apply {
            cornerRadius = dp(27).toFloat()
            setColor(if (primary) Color.WHITE else 0x33FFFFFF)
        }
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), shape, null)
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun toggle(title: String, value: Boolean, change: (Boolean) -> Unit): View = Switch(this).apply {
        text = title
        textSize = 16f
        typeface = resources.getFont(R.font.inter)
        setTextColor(Color.WHITE)
        minHeight = dp(52)
        isChecked = value
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(0xFF34C759.toInt(), 0x88FFFFFF.toInt()))
        setOnCheckedChangeListener { _, checked -> change(checked) }
    }

    private fun params(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(0, dp(top), 0, dp(bottom)) }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
