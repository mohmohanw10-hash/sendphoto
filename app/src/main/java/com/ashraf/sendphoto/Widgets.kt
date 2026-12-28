package com.ashraf.sendphoto

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OPEN_FLAGS =
    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
private val PI_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

private fun openIntent(context: Context, action: String, recipientId: String? = null): Intent {
    val intent = Intent(context, MainActivity::class.java).apply {
        putExtra("action", action)
        if (recipientId != null) putExtra("recipient", recipientId)
        addFlags(OPEN_FLAGS)
    }
    return intent
}

private fun firstLetter(rec: Recipient?): String {
    if (rec == null) return "؟"
    val emoji = rec.emoji.trim()
    val source = if (emoji.isNotEmpty()) emoji else rec.name.trim()
    if (source.isEmpty()) return "؟"
    return try {
        val cp = source.codePointAt(0)
        String(Character.toChars(cp))
    } catch (_: Exception) {
        "؟"
    }
}

/**
 * 1.6: يحدّث ويدجت شخص بالشكل الصح بتاعه فقط — ٢×١ (كاميرا + استوديو) أو ١×١ المختصر.
 * قبل كده كنا بننادي updateOne للاتنين على نفس الـ id، فالأخير (المختصر) كان بيكتب فوق
 * ويدجت الـ٢×١ ويسيبها بأيقونة كاميرا واسم بس من غير الشق التاني (الاستوديو).
 */
private fun isMiniRecipientWidget(context: Context, m: AppWidgetManager, id: Int): Boolean {
    val cls = try {
        m.getAppWidgetInfo(id)?.provider?.className
    } catch (_: Exception) {
        null
    }
    if (cls == MiniRecipientWidgetProvider::class.java.name) return true
    if (cls == RecipientWidgetProvider::class.java.name) return false
    val miniIds = m.getAppWidgetIds(ComponentName(context, MiniRecipientWidgetProvider::class.java))
    return miniIds.contains(id)
}

fun updateRecipientWidget(context: Context, m: AppWidgetManager, id: Int) {
    if (isMiniRecipientWidget(context, m, id)) {
        MiniRecipientWidgetProvider.updateOne(context, m, id)
    } else {
        RecipientWidgetProvider.updateOne(context, m, id)
    }
}

// Big photo widget (4x1): two equal halves — camera / studio
class PhotoWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, PhotoWidgetProvider::class.java))
            for (id in ids) updateOne(context, m, id)
        }

        fun updateOne(context: Context, m: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_photo)
            views.setOnClickPendingIntent(
                R.id.w_photo_cam,
                PendingIntent.getActivity(context, 1001, openIntent(context, "camera"), PI_FLAGS)
            )
            views.setOnClickPendingIntent(
                R.id.w_photo_gal,
                PendingIntent.getActivity(context, 1002, openIntent(context, "gallery"), PI_FLAGS)
            )
            views.setContentDescription(R.id.w_photo_cam, "كاميرا")
            views.setContentDescription(R.id.w_photo_gal, "استوديو")
            m.updateAppWidget(id, views)
        }
    }
}

// Big per-recipient widget (3x1): header + two equal halves, both auto-targeted at the recipient
class RecipientWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val p = Prefs(context)
        for (id in appWidgetIds) p.removeWidgetRecipient(id)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, RecipientWidgetProvider::class.java))
            for (id in ids) updateOne(context, m, id)
        }

        fun updateOne(context: Context, m: AppWidgetManager, id: Int) {
            val p = Prefs(context)
            val rec = p.recipientById(p.widgetRecipient(id))
            val name = rec?.name ?: "اختاري اسم"
            val views = RemoteViews(context.packageName, R.layout.widget_recipient)
            views.setTextViewText(R.id.w_rec_title, "صورة لـ $name")
            views.setContentDescription(R.id.w_rec_root, "صورة لـ $name")
            if (rec == null) {
                val pick = Intent(context, RecipientWidgetConfigureActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    addFlags(OPEN_FLAGS)
                }
                views.setOnClickPendingIntent(
                    R.id.w_rec_root,
                    PendingIntent.getActivity(context, 400000 + id, pick, PI_FLAGS)
                )
                views.setOnClickPendingIntent(
                    R.id.w_rec_cam,
                    PendingIntent.getActivity(context, 400001 + id, pick, PI_FLAGS)
                )
                views.setOnClickPendingIntent(
                    R.id.w_rec_gal,
                    PendingIntent.getActivity(context, 400002 + id, pick, PI_FLAGS)
                )
            } else {
                views.setOnClickPendingIntent(
                    R.id.w_rec_cam,
                    PendingIntent.getActivity(context, 100000 + id, openIntent(context, "camera", rec.id), PI_FLAGS)
                )
                views.setOnClickPendingIntent(
                    R.id.w_rec_gal,
                    PendingIntent.getActivity(context, 200000 + id, openIntent(context, "gallery", rec.id), PI_FLAGS)
                )
            }
            m.updateAppWidget(id, views)
        }
    }
}

// 1x1 camera widget: one big clear icon, whole tile is the tap target
class MiniWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, MiniWidgetProvider::class.java))
            for (id in ids) updateOne(context, m, id)
        }

        fun updateOne(context: Context, m: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_mini)
            views.setOnClickPendingIntent(
                R.id.w_mini_root,
                PendingIntent.getActivity(context, 3001, openIntent(context, "camera"), PI_FLAGS)
            )
            views.setContentDescription(R.id.w_mini_root, "كاميرا")
            m.updateAppWidget(id, views)
        }
    }
}

// 1x1 studio widget: one big clear icon, opens the gallery directly
class GalleryWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, GalleryWidgetProvider::class.java))
            for (id in ids) updateOne(context, m, id)
        }

        fun updateOne(context: Context, m: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_gallery)
            views.setOnClickPendingIntent(
                R.id.w_gal_root,
                PendingIntent.getActivity(context, 3002, openIntent(context, "gallery"), PI_FLAGS)
            )
            views.setContentDescription(R.id.w_gal_root, "استوديو")
            m.updateAppWidget(id, views)
        }
    }
}

// 1x1 per-recipient widget: camera icon + recipient initial badge, auto-targeted
class MiniRecipientWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val p = Prefs(context)
        for (id in appWidgetIds) p.removeWidgetRecipient(id)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, MiniRecipientWidgetProvider::class.java))
            for (id in ids) updateOne(context, m, id)
        }

        fun updateOne(context: Context, m: AppWidgetManager, id: Int) {
            val p = Prefs(context)
            val rec = p.recipientById(p.widgetRecipient(id))
            val name = rec?.name ?: "اختاري اسم"
            val views = RemoteViews(context.packageName, R.layout.widget_mini_recipient)
            views.setTextViewText(R.id.w_mini_rec_name, if (rec != null) rec.name else "اختار اسم")
            views.setContentDescription(R.id.w_mini_rec_root, "صورة وابعتي لـ $name")
            if (rec == null) {
                val pick = Intent(context, RecipientWidgetConfigureActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    addFlags(OPEN_FLAGS)
                }
                views.setOnClickPendingIntent(
                    R.id.w_mini_rec_root,
                    PendingIntent.getActivity(context, 400010 + id, pick, PI_FLAGS)
                )
            } else {
                views.setOnClickPendingIntent(
                    R.id.w_mini_rec_root,
                    PendingIntent.getActivity(context, 300000 + id, openIntent(context, "camera", rec.id), PI_FLAGS)
                )
            }
            m.updateAppWidget(id, views)
        }
    }
}

// 2x1 add-person widget: opens the two-field screen right away
class AddPersonWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateOne(context, appWidgetManager, id)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, AddPersonWidgetProvider::class.java))
            for (id in ids) updateOne(context, m, id)
        }

        fun updateOne(context: Context, m: AppWidgetManager, id: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_addperson)
            val intent = Intent(context, AddPersonActivity::class.java).apply {
                action = "com.ashraf.sendphoto.ADD_PERSON"
                addFlags(OPEN_FLAGS)
            }
            views.setOnClickPendingIntent(
                R.id.w_add_root,
                PendingIntent.getActivity(context, 500000 + id, intent, PI_FLAGS)
            )
            views.setContentDescription(R.id.w_add_root, "ضيف شخص")
            m.updateAppWidget(id, views)
        }
    }
}

// Receives the id of a widget pinned straight from a recipient's button
class PinRecipientReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val p = Prefs(context)
        val rid = intent.getStringExtra("pin_recipient")?.takeIf { it.isNotBlank() } ?: p.pendingPin()
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID && !rid.isNullOrBlank() && p.recipientById(rid) != null) {
            p.setWidgetRecipient(id, rid)
            p.clearPendingPin()
            val m = AppWidgetManager.getInstance(context)
            updateRecipientWidget(context, m, id)
        }
    }
}

class RecipientWidgetConfigureActivity : ComponentActivity() {
    private var widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    /** 1.6: إعادة تحديث كل ويدجتس الأشخاص بعد ما اللانشر يثبّت الويدجت الجديد (احتياطي) */
    private fun scheduleRefresh() {
        val app = applicationContext
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                RecipientWidgetProvider.updateAll(app)
                MiniRecipientWidgetProvider.updateAll(app)
            } catch (_: Exception) {
            }
        }, 700)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        widgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        // Pinned straight from «أضف ويدجتها» (or the settings button): take that person
        // without asking again, and never fall back to the old recipient list.
        val pendingPrefs = Prefs(this)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val existing = pendingPrefs.widgetRecipient(widgetId)
            val target = if (existing != null) existing else pendingPrefs.consumePendingPin()
            if (target != null && pendingPrefs.recipientById(target) != null) {
                if (existing == null) pendingPrefs.setWidgetRecipient(widgetId, target)
                val m = AppWidgetManager.getInstance(this)
                updateRecipientWidget(this, m, widgetId)
                scheduleRefresh()
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
                return
            }
        }

        setContent {
            val p = Prefs(this)
            val scale = scaleFor(p.fontScale)
            val pal = paletteFor(p.theme)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SendPhotoTheme(pal) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(pal.bg)
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "اختار الاسم للويدجت",
                                color = pal.text,
                                fontSize = (24 * scale).sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "الويدجت ٢×١ بيبعت الكاميرا (أو الاستوديو) للي تختاره على طول — فيه الاتنين. والصغير ١×١ «صورة لشخص بضغطة»: ضغطة واحدة تفتح الكاميرا، تصور، والـ PDF يتبعت للشخص ده فورًا. تقدر تضيف ويدجت لكل شخص تحبه.",
                                color = pal.muted,
                                fontSize = (14 * scale).sp
                            )
                            Spacer(Modifier.height(4.dp))
                            val list = p.recipients().filter { jidFor(it.target) != null }
                            if (list.isEmpty()) {
                                Text(
                                    "لسه مفيش أرقام — ضيف اسم ورقم بكود البلد من الإعدادات الأول",
                                    color = pal.muted,
                                    fontSize = (15 * scale).sp
                                )
                            }
                            for (r in list) {
                                val label = ((if (r.emoji.isNotBlank()) r.emoji + " " else "") + r.name).trim()
                                BigBtn(label, pal, scale, fontSize = 18, minHeight = 58) {
                                    p.setWidgetRecipient(widgetId, r.id)
                                    val mgr = AppWidgetManager.getInstance(this@RecipientWidgetConfigureActivity)
                                    // 1.6: نحدّث ويدجت الشخص ده بالظبط بالشكل بتاعه (٢×١ أو ١×١)
                                    updateRecipientWidget(this@RecipientWidgetConfigureActivity, mgr, widgetId)
                                    RecipientWidgetProvider.updateAll(this@RecipientWidgetConfigureActivity)
                                    MiniRecipientWidgetProvider.updateAll(this@RecipientWidgetConfigureActivity)
                                    scheduleRefresh()
                                    val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                                    setResult(RESULT_OK, result)
                                    finish()
                                }
                            }
                            TextButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
                                Text("إلغاء", color = pal.muted, fontSize = (16 * scale).sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
