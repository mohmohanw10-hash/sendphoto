package com.ashraf.sendphoto

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class Country(val name: String, val code: String, val flag: String)

val COUNTRIES: List<Country> = listOf(
    Country("مصر", "20", "🇪🇬"),
    Country("الكاميرون", "237", "🇨🇲"),
    Country("السعودية", "966", "🇸🇦"),
    Country("الإمارات", "971", "🇦🇪"),
    Country("الكويت", "965", "🇰🇼"),
    Country("قطر", "974", "🇶🇦"),
    Country("البحرين", "973", "🇧🇭"),
    Country("عُمان", "968", "🇴🇲"),
    Country("الأردن", "962", "🇯🇴"),
    Country("لبنان", "961", "🇱🇧"),
    Country("سوريا", "963", "🇸🇾"),
    Country("العراق", "964", "🇮🇶"),
    Country("فلسطين", "970", "🇵🇸"),
    Country("اليمن", "967", "🇾🇪"),
    Country("السودان", "249", "🇸🇩"),
    Country("ليبيا", "218", "🇱🇾"),
    Country("تونس", "216", "🇹🇳"),
    Country("الجزائر", "213", "🇩🇿"),
    Country("المغرب", "212", "🇲🇦"),
    Country("نيجيريا", "234", "🇳🇬"),
    Country("غانا", "233", "🇬🇭"),
    Country("السنغال", "221", "🇸🇳"),
    Country("تشاد", "235", "🇹🇩"),
    Country("الجابون", "241", "🇬🇦"),
    Country("كينيا", "254", "🇰🇪"),
    Country("إثيوبيا", "251", "🇪🇹"),
    Country("تركيا", "90", "🇹🇷"),
    Country("فرنسا", "33", "🇫🇷"),
    Country("ألمانيا", "49", "🇩🇪"),
    Country("بريطانيا", "44", "🇬🇧"),
    Country("أمريكا/كندا", "1", "🇺🇸")
)

fun countryByCode(code: String): Country = COUNTRIES.firstOrNull { it.code == code } ?: COUNTRIES.first()

fun countryLabel(code: String): String {
    val c = countryByCode(code)
    return c.flag + " " + c.name + "  +" + c.code
}

fun exampleNumber(cc: String): String = when (cc) {
    "20" -> "01012345678"
    "237" -> "6XXXXXXXX"
    "966" -> "5XXXXXXXX"
    "971" -> "5XXXXXXXX"
    "1" -> "5551234567"
    else -> "رقم الموبايل"
}

data class Recipient(
    val id: String,
    val name: String,
    val target: String = "",
    val emoji: String = "",
    val cc: String = "20"
)

/** 1.4: صورة في قائمة الإرسال — مع زاوية الدوران اللي اختارتها قبل الإرسال */
data class PhotoItem(val uri: Uri, val rot: Int = 0)

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("sendphoto", Context.MODE_PRIVATE)

    var tutorialSeen: Boolean
        get() = sp.getBoolean("tutorial_seen", false)
        set(v) { sp.edit().putBoolean("tutorial_seen", v).apply() }

    var tutorialOn: Boolean
        get() = sp.getBoolean("tutorial_on", true)
        set(v) { sp.edit().putBoolean("tutorial_on", v).apply() }

    var fontScale: String
        get() = sp.getString("font_scale", "xl") ?: "xl"
        set(v) { sp.edit().putString("font_scale", v).apply() }

    var theme: String
        get() = sp.getString("theme", "green") ?: "green"
        set(v) { sp.edit().putString("theme", v).apply() }

    var vibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) { sp.edit().putBoolean("vibrate", v).apply() }

    var sound: Boolean
        get() = sp.getBoolean("sound", true)
        set(v) { sp.edit().putBoolean("sound", v).apply() }

    var sendAsPdf: Boolean
        get() = sp.getBoolean("send_pdf", true)
        set(v) { sp.edit().putBoolean("send_pdf", v).apply() }

    /** direct = واتساب مباشرة على شات الشخص (jid)، chooser = قايمة المشاركة، ask = اسألني في كل مرة */
    var shareMode: String
        get() = sp.getString("share_mode", "direct") ?: "direct"
        set(v) { sp.edit().putString("share_mode", v).apply() }

    /** 1.7: أقصى ضلع للصورة بعد التصغير (3100 افتراضي — أعلى دقة للصور والورق) */
    var maxDim: Int
        get() = sp.getInt("max_dim", 3100)
        set(v) { sp.edit().putInt("max_dim", v).apply() }

    /** 1.7: جودة JPEG (95 افتراضي) */
    var jpegQuality: Int
        get() = sp.getInt("jpeg_quality", 95)
        set(v) { sp.edit().putInt("jpeg_quality", v).apply() }

    /** 1.4: الافتراضي «على قد الصورة» — كل صفحة بمقاس صورتها من غير فراغ أبيض */
    var pageSize: String
        get() = sp.getString("page_size", "auto") ?: "auto"
        set(v) { sp.edit().putString("page_size", v).apply() }

    /** الهامش بالنقط (8 افتراضي — خفيف) */
    var margin: Int
        get() = sp.getInt("margin", 8)
        set(v) { sp.edit().putInt("margin", v).apply() }

    var namePrefix: String
        get() = sp.getString("name_prefix", "صور") ?: "صور"
        set(v) { sp.edit().putString("name_prefix", v).apply() }

    var galleryMax: Int
        get() = sp.getInt("gallery_max", 10)
        set(v) { sp.edit().putInt("gallery_max", v.coerceAtLeast(2)).apply() }

    var autoCamMore: Boolean
        get() = sp.getBoolean("auto_cam_more", true)
        set(v) { sp.edit().putBoolean("auto_cam_more", v).apply() }

    var keepScreenOn: Boolean
        get() = sp.getBoolean("keep_screen_on", true)
        set(v) { sp.edit().putBoolean("keep_screen_on", v).apply() }

    var pinEnabled: Boolean
        get() = sp.getBoolean("pin_enabled", false)
        set(v) { sp.edit().putBoolean("pin_enabled", v).apply() }

    var pin: String
        get() = sp.getString("pin", "1234") ?: "1234"
        set(v) { sp.edit().putString("pin", v).apply() }

    /** 1.2: كود البلد الافتراضي للأسماء الجديدة — مصر +20 */
    var defaultCc: String
        get() = sp.getString("default_cc", "20") ?: "20"
        set(v) { sp.edit().putString("default_cc", v).apply() }

    /** 1.2: «ابعتي دايمًا لـ» — الاسم اللي يتحدد لوحده كل مرة */
    var defaultRecipientId: String?
        get() = sp.getString("default_recipient", null)
        set(v) {
            if (v == null) sp.edit().remove("default_recipient").apply()
            else sp.edit().putString("default_recipient", v).apply()
        }

    /** 1.2: آخر واحد اتبعتلها — يتحدد لوحده لو مفيش «ابعتي دايمًا لـ» */
    var lastRecipientId: String?
        get() = sp.getString("last_recipient", null)
        set(v) {
            if (v == null) sp.edit().remove("last_recipient").apply()
            else sp.edit().putString("last_recipient", v).apply()
        }

    /** 1.2: كاميرا سريعة جوه التطبيق (CameraX) */
    var useFastCamera: Boolean
        get() = sp.getBoolean("use_fast_camera", true)
        set(v) { sp.edit().putBoolean("use_fast_camera", v).apply() }

    /** 1.2: تحسين الصور تلقائيًا (إضاءة وألوان لطيفة للورق) */
    var enhance: Boolean
        get() = sp.getBoolean("enhance", true)
        set(v) { sp.edit().putBoolean("enhance", v).apply() }

    /** 1.2: ضغط تلقائي — حوالي 300 كيلو للصورة */
    var pdfCompress: Boolean
        get() = sp.getBoolean("pdf_compress", true)
        set(v) { sp.edit().putBoolean("pdf_compress", v).apply() }

    /** 1.2: قص/ملء الإطار (center-crop لكل الصور بنفس المقاس) — 1.4: مقفول افتراضيًا */
    var cropFill: Boolean
        get() = sp.getBoolean("crop_fill", false)
        set(v) { sp.edit().putBoolean("crop_fill", v).apply() }

    /** 1.4: رسالة تتبعت مع الملف في واتساب — تتكتب مرة من الإعدادات */
    var caption: String
        get() = sp.getString("caption", "") ?: ""
        set(v) { sp.edit().putString("caption", v).apply() }

    /** 1.4: الرسالة تتكتب تلقائيًا مع الصور لو مكتوبة */
    var captionAuto: Boolean
        get() = sp.getBoolean("caption_auto", true)
        set(v) { sp.edit().putBoolean("caption_auto", v).apply() }

    /** 1.4: شيل الحواف السودة/الفاضية اللي بتطلع من الكاميرا */
    var trimEdges: Boolean
        get() = sp.getBoolean("trim_edges", true)
        set(v) { sp.edit().putBoolean("trim_edges", v).apply() }

    /** ترحيل 1.1.1: أول تشغيل يبدأ فاضي (مفيش أسماء افتراضية)، وطريقة الإرسال الافتراضية «واتساب مباشرة». */
    fun migrateTo111() {
        if (sp.getBoolean("migrated_111", false)) return
        val raw = sp.getString("recipients", null)
        val cur = if (raw.isNullOrBlank()) emptyList() else try {
            val arr = JSONArray(raw)
            val out = ArrayList<Recipient>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val target = o.optString("target")
                out.add(
                    Recipient(
                        o.optString("id"),
                        o.optString("name"),
                        target,
                        o.optString("emoji"),
                        o.optString("cc").ifBlank { guessCc(target) }
                    )
                )
            }
            out
        } catch (e: Exception) { emptyList() }
        // نشيل الأسماء الافتراضية القديمة اللي كانت من غير أرقام (r1/r2/r3)
        val legacy = setOf("r1" to "زوجي", "r2" to "أمي", "r3" to "أختي")
        val cleaned = cur.filterNot { r -> r.target.trim().isEmpty() && legacy.contains(r.id to r.name) }
        if (cleaned.size != cur.size || raw == null) saveRecipients(cleaned)
        sp.edit().putBoolean("migrated_111", true).putString("share_mode", "direct").apply()
    }

    /** ترحيل 1.4: «على قد الصورة» وهامش خفيف افتراضيًا للقديم كمان */
    fun migrateTo140() {
        if (sp.getBoolean("migrated_140", false)) return
        val ps = sp.getString("page_size", null)
        if (ps == null || ps == "a4") sp.edit().putString("page_size", "auto").apply()
        if (sp.contains("margin")) {
            val m = sp.getInt("margin", 8)
            val mapped = when (m) {
                18 -> 8
                36 -> 24
                54 -> 48
                else -> m
            }
            if (mapped != m) sp.edit().putInt("margin", mapped).apply()
        }
        sp.edit().putBoolean("migrated_140", true).apply()
    }

    /** ترحيل 1.6: رفع الدقة والجودة للصور القديمة (1400/82 → 2500/94) عشان الـ PDF يبقى أوضح */
    fun migrateTo160() {
        if (sp.getBoolean("migrated_160", false)) return
        if (sp.contains("max_dim")) {
            val m = sp.getInt("max_dim", 2500)
            val mapped = when (m) {
                1400 -> 2500
                1100 -> 2000
                800 -> 1000
                else -> m
            }
            if (mapped != m) sp.edit().putInt("max_dim", mapped).apply()
        }
        if (sp.contains("jpeg_quality")) {
            val q = sp.getInt("jpeg_quality", 94)
            val mapped = when (q) {
                92 -> 94
                82 -> 88
                70 -> 80
                else -> q
            }
            if (mapped != q) sp.edit().putInt("jpeg_quality", mapped).apply()
        }
        sp.edit().putBoolean("migrated_160", true).apply()
    }

    /** ترحيل 1.7: دقة 3100 وجودة 95 للقديم (2500/94 → 3100/95) */
    fun migrateTo170() {
        if (sp.getBoolean("migrated_170", false)) return
        if (sp.contains("max_dim")) {
            val m = sp.getInt("max_dim", 3100)
            val mapped = when (m) {
                2500 -> 3100
                1400 -> 3100
                2000 -> 2500
                1100 -> 2500
                else -> m
            }
            if (mapped != m) sp.edit().putInt("max_dim", mapped).apply()
        }
        if (sp.contains("jpeg_quality")) {
            val q = sp.getInt("jpeg_quality", 95)
            val mapped = when (q) {
                94 -> 95
                92 -> 95
                82 -> 88
                else -> q
            }
            if (mapped != q) sp.edit().putInt("jpeg_quality", mapped).apply()
        }
        sp.edit().putBoolean("migrated_170", true).apply()
    }

    fun recipients(): List<Recipient> {
        val raw = sp.getString("recipients", null)
        if (raw.isNullOrBlank()) {
            saveRecipients(emptyList())
            return emptyList()
        }
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Recipient>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val target = o.optString("target")
                out.add(
                    Recipient(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        target = target,
                        emoji = o.optString("emoji"),
                        cc = o.optString("cc").ifBlank { guessCc(target) }
                    )
                )
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveRecipients(list: List<Recipient>) {
        val arr = JSONArray()
        for (r in list) {
            val o = JSONObject()
            o.put("id", r.id)
            o.put("name", r.name)
            o.put("target", r.target)
            o.put("emoji", r.emoji)
            o.put("cc", r.cc)
            arr.put(o)
        }
        sp.edit().putString("recipients", arr.toString()).apply()
    }

    fun recipientById(id: String?): Recipient? {
        if (id == null) return null
        return recipients().firstOrNull { it.id == id }
    }

    fun widgetRecipient(widgetId: Int): String? = sp.getString("widget_recipient_$widgetId", null)

    fun setWidgetRecipient(widgetId: Int, recipientId: String) {
        sp.edit().putString("widget_recipient_$widgetId", recipientId).apply()
    }

    fun removeWidgetRecipient(widgetId: Int) {
        sp.edit().remove("widget_recipient_$widgetId").apply()
    }

    fun setPendingPin(recipientId: String) {
        sp.edit()
            .putString("pending_pin_recipient", recipientId)
            .putLong("pending_pin_at", System.currentTimeMillis())
            .apply()
    }

    fun clearPendingPin() {
        sp.edit().remove("pending_pin_recipient").remove("pending_pin_at").apply()
    }

    /** Recipient waiting to be attached to the next recipient widget, if still fresh */
    fun pendingPin(maxAgeMs: Long = 180000L): String? {
        val id = sp.getString("pending_pin_recipient", null) ?: return null
        val at = sp.getLong("pending_pin_at", 0L)
        if (System.currentTimeMillis() - at > maxAgeMs) return null
        return id
    }

    /** The recipient chosen in «أضف ويدجتها», valid for a few minutes after the pin request */
    fun consumePendingPin(maxAgeMs: Long = 180000L): String? {
        val id = pendingPin(maxAgeMs)
        clearPendingPin()
        return id
    }

    companion object {
        fun defaultRecipients(): List<Recipient> = emptyList()
    }
}

/** يظبط الرقم القديم (1.1) لكود 237 لو رقم محلي 9 أرقام يبدأ بـ 6 */
fun normalizePhone(raw: String): String {
    var d = raw.trim().filter { it.isDigit() }
    if (d.startsWith("00")) d = d.substring(2)
    if (d.length == 10 && d.startsWith("0")) d = d.substring(1)
    if (d.length == 9 && d.startsWith("6")) d = "237$d"
    return d
}

/** 1.2: تحويل الرقم لكود البلد بتاع صاحبه (رقم محلي أو بكود البلد) */
fun normalizeForCountry(raw: String, cc: String): String {
    var d = raw.trim().filter { it.isDigit() }
    if (d.startsWith("00")) d = d.substring(2)
    if (d.isEmpty()) return ""
    val c = cc.trim().filter { it.isDigit() }.ifBlank { "20" }
    if (d.startsWith(c) && d.length >= c.length + 6) return d
    d = d.trimStart('0')
    if (d.startsWith(c) && d.length >= c.length + 6) return d
    if (d.length <= 10 && !d.startsWith(c)) return c + d
    return d
}

/** يخمّن كود البلد من الرقم المحفوظ قبل 1.2 */
fun guessCc(target: String): String {
    val d = target.trim().filter { it.isDigit() }.removePrefix("00")
    if (d.isEmpty()) return "20"
    val sorted = COUNTRIES.sortedByDescending { it.code.length }
    for (c in sorted) {
        if (d.startsWith(c.code) && d.length >= c.code.length + 6) return c.code
    }
    return "20"
}

fun jidFor(target: String): String? {
    val t = target.trim()
    if (t.isEmpty()) return null
    if (t.startsWith("http", ignoreCase = true)) return null
    if (t.contains("@")) return t
    val digits = normalizePhone(t)
    if (digits.length < 8 || digits.length > 15) return null
    return digits + "@s.whatsapp.net"
}

/** 1.3.3: أي رقم يتبعت له مباشرة — بكود البلد الافتراضي من الإعدادات */
fun recipientForNumber(raw: String, cc: String): Recipient? {
    val digits = normalizeForCountry(raw, cc)
    if (digits.length !in 8..15) return null
    return Recipient("", "+" + digits, "+" + digits, "", cc)
}

fun missingPhoneMessage(r: Recipient): String = "ضيف رقم ${r.name} بكود البلد"

fun targetLabel(target: String): String {
    val t = target.trim()
    return when {
        jidFor(t) != null -> t
        t.startsWith("http", ignoreCase = true) -> "لينك جروب — لازم رقم بكود البلد"
        t.isEmpty() -> "لسه مفيش رقم — ضيف رقم بكود البلد"
        else -> "الرقم ناقص — ضيفه بكود البلد"
    }
}

fun shareModeLabel(mode: String): String = when (mode) {
    "chooser" -> "قايمة المشاركة"
    "ask" -> "اسألني كل مرة"
    else -> "واتساب مباشرة"
}

fun exportRecipientsText(list: List<Recipient>): String {
    return list.joinToString("\n") { "${it.name}|${it.target}|${it.emoji}|${it.cc}" }
}

fun parseRecipientsText(text: String): List<Recipient> {
    val out = ArrayList<Recipient>()
    var n = 0
    for (line in text.lines()) {
        val t = line.trim()
        if (t.isEmpty()) continue
        val parts = t.split("|")
        val name = parts.getOrNull(0)?.trim().orEmpty()
        val target = parts.getOrNull(1)?.trim().orEmpty()
        val emoji = parts.getOrNull(2)?.trim().orEmpty()
        val cc = parts.getOrNull(3)?.trim().orEmpty().ifBlank { guessCc(target) }
        if (name.isNotEmpty()) {
            n += 1
            out.add(Recipient("r" + System.currentTimeMillis() + "_" + n, name, target, emoji, cc))
        }
    }
    return out
}


/** 1.4: أرقام عربية للعرض */
fun toArabicDigits(s: String): String {
    val sb = StringBuilder()
    for (ch in s) {
        sb.append(
            when (ch) {
                '0' -> '٠'
                '1' -> '١'
                '2' -> '٢'
                '3' -> '٣'
                '4' -> '٤'
                '5' -> '٥'
                '6' -> '٦'
                '7' -> '٧'
                '8' -> '٨'
                '9' -> '٩'
                '.' -> '٫'
                else -> ch
            }
        )
    }
    return sb.toString()
}

/** 1.4: «٨٥٠ كيلو» أو «١٫٢ ميجا» */
fun formatSizeArabic(bytes: Long): String {
    if (bytes <= 0) return ""
    if (bytes >= 1024L * 1024L) {
        val mb = bytes.toFloat() / (1024f * 1024f)
        val s = String.format(Locale.US, "%.1f", mb)
        return toArabicDigits(s) + " ميجا"
    }
    val kb = (bytes + 512) / 1024
    val rounded = if (kb >= 100) ((kb + 5) / 10) * 10 else kb
    return toArabicDigits(rounded.toString()) + " كيلو"
}

fun pageSizeLabel(key: String): String = when (key) {
    "auto" -> "على قد الصورة"
    "letter" -> "Letter"
    "a5" -> "A5"
    else -> "A4"
}
