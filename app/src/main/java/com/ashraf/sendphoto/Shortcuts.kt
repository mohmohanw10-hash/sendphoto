package com.ashraf.sendphoto

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * 1.2: اختصارات الضغط الطويل على أيقونة التطبيق —
 * «📷 صورة لـ <اسم>» (لحد ٣ أسماء: الافتراضي ثم آخر واحد ثم الباقي) و«🖼 صور من الاستوديو».
 */
object Shortcuts {
    fun update(context: Context) {
        try {
            val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context)
            if (max <= 0) return
            val p = Prefs(context)
            val list = p.recipients().filter { jidFor(it.target) != null }
            val picks = ArrayList<Recipient>()
            fun add(id: String?) {
                if (id == null) return
                val r = list.firstOrNull { it.id == id } ?: return
                if (picks.none { it.id == r.id }) picks.add(r)
            }
            add(p.defaultRecipientId)
            add(p.lastRecipientId)
            for (r in list) {
                if (picks.size >= 3) break
                if (picks.none { it.id == r.id }) picks.add(r)
            }
            val out = ArrayList<ShortcutInfoCompat>()
            for (r in picks.take(3)) {
                val intent = Intent(context, MainActivity::class.java).apply {
                    putExtra("action", "camera")
                    putExtra("recipient", r.id)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
                val label = "📷 صورة لـ " + r.name
                out.add(
                    ShortcutInfoCompat.Builder(context, "rec_" + r.id)
                        .setShortLabel(label)
                        .setLongLabel(label)
                        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_camera))
                        .setIntent(intent)
                        .build()
                )
            }
            if (out.size < max) {
                val gallery = Intent(context, MainActivity::class.java).apply {
                    putExtra("action", "gallery")
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
                out.add(
                    ShortcutInfoCompat.Builder(context, "gallery")
                        .setShortLabel("🖼 صور من الاستوديو")
                        .setLongLabel("🖼 صور من الاستوديو")
                        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_gallery))
                        .setIntent(gallery)
                        .build()
                )
            }
            val trimmed = if (out.size > max) ArrayList(out.subList(0, max)) else out
            ShortcutManagerCompat.setDynamicShortcuts(context, trimmed)
        } catch (_: Exception) {
        }
    }
}
