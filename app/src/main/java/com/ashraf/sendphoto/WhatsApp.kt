package com.ashraf.sendphoto

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WaShare {
    const val PKG = "com.whatsapp"

    fun buildPayload(uris: List<Uri>, recipient: Recipient?, isPdf: Boolean = false, caption: String = ""): Intent {
        val single = isPdf || uris.size == 1
        val intent = Intent(if (single) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
        intent.type = if (isPdf) "application/pdf" else "image/*"
        if (single) {
            intent.putExtra(Intent.EXTRA_STREAM, uris[0])
            // 1.4: الرسالة الافتراضية تتكتب مع الملف في واتساب
            if (caption.isNotBlank()) intent.putExtra(Intent.EXTRA_TEXT, caption)
        } else {
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            if (caption.isNotBlank()) intent.putExtra(Intent.EXTRA_TEXT, caption)
        }
        val clip = ClipData.newRawUri("photo", uris[0])
        for (i in 1 until uris.size) {
            clip.addItem(ClipData.Item(uris[i]))
        }
        intent.clipData = clip
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val jid = recipient?.let { jidFor(it.target) }
        if (jid != null) {
            intent.putExtra("jid", jid)
            if (jid.endsWith("@g.us")) {
                intent.putExtra("chat_id", jid)
            }
        }
        return intent
    }

    /**
     * mode: "direct" = واتساب مباشرة على شات الشخص بالـjid (ومفيش قايمة مشاركة إلا لو واتساب نفسه مش موجود)،
     * "whatsapp_any" = واتساب نفسه يفتح ويختار أي شات/شخص من جوه واتساب (من غير jid) — للزرار الصريح «فتح واتساب» بس،
     * "chooser" = قايمة المشاركة (اختيار صريح من الإعدادات).
     * Returns "whatsapp", "whatsapp_any", "chooser", "failed" or "norecipient".
     */
    fun share(context: Context, uris: List<Uri>, recipient: Recipient?, isPdf: Boolean = false, mode: String = "direct", caption: String = ""): String {
        if (uris.isEmpty()) return "failed"
        val payload = buildPayload(uris, recipient, isPdf, caption)
        val jid = recipient?.let { jidFor(it.target) }
        if (mode == "whatsapp_any") {
            val any = Intent(payload).setPackage(PKG)
            try {
                context.startActivity(any)
                return "whatsapp_any"
            } catch (e: ActivityNotFoundException) {
                // واتساب مش متسطّب: نوريه قايمة المشاركة
            } catch (e: Exception) {
            }
        }
        if (mode != "chooser") {
            // مفيش رقم/جي دي صحيح: ما نفتحش القايمة بالغلط
            if (jid == null) return "norecipient"
            val direct = Intent(payload).setPackage(PKG)
            try {
                context.startActivity(direct)
                return "whatsapp"
            } catch (e: ActivityNotFoundException) {
                // واتساب مش متسطّب: ده الحالة الوحيدة اللي نرجع فيها للقايمة
            } catch (e: Exception) {
                // نجرب القايمة كحل أخير
            }
        }
        val chooser = Intent.createChooser(payload, "ابعتي عن طريق")
        return try {
            context.startActivity(chooser)
            "chooser"
        } catch (e: Exception) {
            "failed"
        }
    }
}

/** 1.4: مفتاح كاش لآخر PDF — نفس الصور (مع الدوران) ونفس الإعدادات = نفس الملف */
fun pdfCacheKey(items: List<PhotoItem>, prefs: Prefs, small: Boolean = false, filter: String = FILTER_NONE): String {
    val opts = listOf(
        prefs.maxDim, prefs.jpegQuality, prefs.pageSize, prefs.margin,
        prefs.namePrefix, prefs.pdfCompress, prefs.cropFill, prefs.enhance,
        prefs.trimEdges, small, filter
    ).joinToString(",")
    return items.joinToString("|") { it.uri.toString() + ":" + it.rot } + "#" + opts
}

/** صفحة واحدة جاهزة في الـ PDF: الصورة + مقاس الصفحة + مكان الرسم */
data class PdfPage(
    val bytes: ByteArray,
    val w: Int,
    val h: Int,
    val pageW: Int,
    val pageH: Int,
    val x: Float,
    val y: Float,
    val dw: Float,
    val dh: Float
)

/**
 * 1.4: بناء PDF — الصورة كاملة بدون قص وبأكبر حجم ممكن:
 * - «على قد الصورة» (الافتراضي): كل صفحة بمقاس صورتها بالظبط — مفيش فراغ أبيض.
 * - صفحة ثابتة (A4/Letter/A5): الصورة تتكبر لأكبر حجم يدخل الإطار بهامش خفيف ومتوسطة،
 *   و«قص الصورة لملء الإطار» لو اتفعّل بيقص ويملا الصفحة.
 * - «أصغر حجماً» (small): جودة ودقة أقل وحجم أصغر.
 */
fun buildPdfFile(
    context: Context,
    items: List<PhotoItem>,
    prefs: Prefs,
    small: Boolean = false,
    filter: String = FILTER_NONE,
    onProgress: (Int, Int) -> Unit = { _, _ -> }
): File? {
    var target: File? = null
    var stream: java.io.BufferedOutputStream? = null
    try {
        val dir = File(context.cacheDir, "images")
        if (!dir.exists()) dir.mkdirs()
        val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
        val rawPrefix = prefs.namePrefix.trim().ifEmpty { "صور" }
        val prefix = rawPrefix.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "").ifEmpty { "صور" }
        val file = File(dir, "$prefix-$stamp.pdf")
        target = file
        val auto = prefs.pageSize != "a4" && prefs.pageSize != "letter" && prefs.pageSize != "a5"
        val (fixedW, fixedH) = when (prefs.pageSize) {
            "letter" -> 612 to 792
            "a5" -> 420 to 595
            else -> 595 to 842
        }
        val margin = if (auto) 0f else prefs.margin.coerceAtLeast(0).toFloat()
        val maxDim = if (small) minOf(prefs.maxDim.coerceAtLeast(400), 1000) else prefs.maxDim.coerceAtLeast(400)
        val jpegQ = if (small) minOf(prefs.jpegQuality.coerceIn(40, 100), 60) else prefs.jpegQuality.coerceIn(40, 100)
        // 1.7: الجودة الأعلى (3100/95) — هدف الضغط التلقائي اتوسّع شوية عشان الصورة ما تتدهورش
        val targetBytes = when {
            small -> 170 * 1024
            prefs.pdfCompress -> 1600 * 1024
            else -> 0
        }
        val total = items.size
        onProgress(0, total)

        // 1.7: كتابة الـ PDF على الملف مباشرة — مش بنجمّع كل الصور في الرام قبل الكتابة (أسرع وأخف)
        val outStream = java.io.BufferedOutputStream(FileOutputStream(file), 128 * 1024)
        stream = outStream
        val w = PdfOut(outStream)
        w.raw("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        w.raw(byteArrayOf(0x25, 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 0x0A))
        val offsets = HashMap<Int, Long>()
        var nextObj = 3
        val pageRefs = ArrayList<Int>()
        for ((i, item) in items.withIndex()) {
            var bmp: Bitmap? = loadScaledBitmap(context, item.uri, maxDim, prefs.enhance, item.rot)
            if (bmp != null) {
                try {
                    if (prefs.trimEdges) bmp = trimDarkBorders(bmp)
                    // 1.5: فلتر النص (مستند / خط يد / تلقائي) — «بدون» = مفيش تغيير
                    if (filter != FILTER_NONE) bmp = applyPageFilter(bmp, filter)
                    val w0 = bmp.width
                    val h0 = bmp.height
                    var pageW = fixedW
                    var pageH = fixedH
                    var x = 0f
                    var y = 0f
                    var dw = 0f
                    var dh = 0f
                    if (auto) {
                        // الصفحة على قد الصورة بالظبط — مفيش أي فراغ
                        if (w0 >= h0) {
                            pageW = 842
                            pageH = maxOf(1, Math.round(842f * h0.toFloat() / w0.toFloat()))
                        } else {
                            pageH = 842
                            pageW = maxOf(1, Math.round(842f * w0.toFloat() / h0.toFloat()))
                        }
                        x = 0f
                        y = 0f
                        dw = pageW.toFloat()
                        dh = pageH.toFloat()
                    } else {
                        val boxW = (pageW - margin * 2f).coerceAtLeast(1f)
                        val boxH = (pageH - margin * 2f).coerceAtLeast(1f)
                        if (prefs.cropFill) {
                            bmp = cropCenterToRatio(bmp, boxW / boxH)
                            x = margin
                            y = margin
                            dw = boxW
                            dh = boxH
                        } else {
                            val bw = bmp.width.toFloat()
                            val bh = bmp.height.toFloat()
                            val scale = minOf(boxW / bw, boxH / bh)
                            dw = bw * scale
                            dh = bh * scale
                            x = (pageW - dw) / 2f
                            y = (pageH - dh) / 2f
                        }
                    }
                    val iw = bmp.width
                    val ih = bmp.height
                    val bytes = encodeJpeg(bmp, jpegQ, targetBytes, if (small) 42 else 80)
                    bmp.recycle()
                    bmp = null

                    val content = "q " + fmt2(dw) + " 0 0 " + fmt2(dh) + " " + fmt2(x) + " " + fmt2(y) + " cm /Im0 Do Q"
                    val contentLen = content.toByteArray(Charsets.US_ASCII).size
                    val contentNum = nextObj++
                    offsets[contentNum] = w.pos
                    w.ascii("$contentNum 0 obj\n<< /Length $contentLen >>\nstream\n$content\nendstream\nendobj\n")

                    // 1.6: الـ JPEG نفسه بيتكتب جوّه الـ PDF زي ما هو (DCTDecode) — مفيش ضغط تاني
                    val imgNum = nextObj++
                    offsets[imgNum] = w.pos
                    w.ascii("$imgNum 0 obj\n<< /Type /XObject /Subtype /Image /Width $iw /Height $ih /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${bytes.size} >>\nstream\n")
                    w.raw(bytes)
                    w.ascii("\nendstream\nendobj\n")

                    val pageNum = nextObj++
                    offsets[pageNum] = w.pos
                    w.ascii("$pageNum 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageW $pageH] /Resources << /XObject << /Im0 $imgNum 0 R >> >> /Contents $contentNum 0 R >>\nendobj\n")
                    pageRefs.add(pageNum)
                } finally {
                    try {
                        bmp?.let { if (!it.isRecycled) it.recycle() }
                    } catch (_: Throwable) {
                    }
                }
            }
            onProgress(i + 1, total)
        }
        if (pageRefs.isEmpty()) {
            try {
                stream?.close()
            } catch (_: Throwable) {
            }
            stream = null
            file.delete()
            return null
        }
        offsets[1] = w.pos
        w.ascii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        offsets[2] = w.pos
        w.ascii("2 0 obj\n<< /Type /Pages /Kids [" + pageRefs.joinToString(" ") { "$it 0 R" } + "] /Count " + pageRefs.size + " >>\nendobj\n")
        val xrefPos = w.pos
        val size = nextObj
        val sb = StringBuilder()
        sb.append("xref\n0 ").append(size).append("\n")
        sb.append("0000000000 65535 f \n")
        for (i in 1 until size) {
            val off = offsets[i] ?: 0L
            sb.append(String.format(Locale.US, "%010d", off)).append(" 00000 n \n")
        }
        sb.append("trailer\n<< /Size ").append(size).append(" /Root 1 0 R >>\nstartxref\n")
            .append(xrefPos).append("\n%%EOF")
        w.ascii(sb.toString())
        w.flush()
        try {
            stream?.close()
        } catch (_: Throwable) {
        }
        stream = null
        return file
    } catch (t: Throwable) {
        try {
            stream?.close()
        } catch (_: Throwable) {
        }
        try {
            target?.delete()
        } catch (_: Throwable) {
        }
        return null
    }
}

/** 1.7: كاتب بسيط للـ PDF يحسب مكان كل كائن على الملف أول بأول */
private class PdfOut(private val out: java.io.OutputStream) {
    var pos: Long = 0L
        private set
    fun raw(b: ByteArray) {
        out.write(b)
        pos += b.size.toLong()
    }
    fun ascii(s: String) {
        raw(s.toByteArray(Charsets.US_ASCII))
    }
    fun flush() {
        out.flush()
    }
}

fun buildPdfFromImages(context: Context, items: List<PhotoItem>, prefs: Prefs): Uri? {
    val file = buildPdfFile(context, items, prefs) ?: return null
    return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
}

/**
 * 1.6: يضغط الصورة من نفس الـbitmap مرة واحدة (من غير إعادة فك ضغط)، وبعدين نفس الـJPEG
 * بيتحط جوّه الـPDF زي ما هو (DCTDecode) من غير أي ضغط تاني.
 * minQuality = أقل جودة نقبل نوصل لها في الضغط التلقائي عشان الصورة ما تبكسّلش.
 */
private fun encodeJpeg(bmp: Bitmap, quality: Int, targetBytes: Int, minQuality: Int = 74): ByteArray {
    val floor = minQuality.coerceIn(30, 100)
    val bos = ByteArrayOutputStream()
    var q = quality.coerceIn(floor, 100)
    bmp.compress(Bitmap.CompressFormat.JPEG, q, bos)
    if (targetBytes <= 0) return bos.toByteArray()
    var guard = 0
    while (bos.size() > targetBytes && q > floor && guard < 8) {
        q = (q - 8).coerceAtLeast(floor)
        bos.reset()
        bmp.compress(Bitmap.CompressFormat.JPEG, q, bos)
        guard++
    }
    return bos.toByteArray()
}

/** قص مركزي لنفس نسبة الإطار (قص/ملء) */
private fun cropCenterToRatio(bmp: Bitmap, ratio: Float): Bitmap {
    if (ratio <= 0f) return bmp
    val w = bmp.width
    val h = bmp.height
    if (w <= 0 || h <= 0) return bmp
    val cur = w.toFloat() / h.toFloat()
    if (Math.abs(cur - ratio) < 0.01f) return bmp
    val nw: Int
    val nh: Int
    if (cur > ratio) {
        nh = h
        nw = Math.round(h * ratio).coerceAtLeast(1).coerceAtMost(w)
    } else {
        nw = w
        nh = Math.round(w / ratio).coerceAtLeast(1).coerceAtMost(h)
    }
    return try {
        val out = Bitmap.createBitmap(bmp, (w - nw) / 2, (h - nh) / 2, nw, nh)
        if (out !== bmp) bmp.recycle()
        out
    } catch (e: Exception) {
        bmp
    }
}

/** 1.2: تحسين لطيف للمستندات — يوازن الإضاءة والألوان ويخلي الورق أبيض من غير مبالغة */
private fun enhanceDocument(bmp: Bitmap): Bitmap {
    try {
        val w = bmp.width
        val h = bmp.height
        if (w < 16 || h < 16) return bmp
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val hist = IntArray(256)
        val step = maxOf(1, (w * h) / 80000)
        var count = 0
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val lum = (r * 299 + g * 587 + b * 114) / 1000
            hist[lum.coerceIn(0, 255)]++
            count++
            i += step
        }
        if (count == 0) return bmp
        val lowCut = (count * 0.02).toInt().coerceAtLeast(1)
        val highCut = (count * 0.98).toInt().coerceAtLeast(1)
        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (v in 0 until 256) {
            acc += hist[v]
            if (acc >= lowCut) { pLow = v; break }
        }
        acc = 0
        for (v in 0 until 256) {
            acc += hist[v]
            if (acc >= highCut) { pHigh = v; break }
        }
        if (pHigh - pLow < 35) return bmp
        // متوسط ألوان الجزء الفاتح (الورق) عشان نعدّل الميل اللوني بهدوء
        var sr = 0L; var sg = 0L; var sb = 0L; var sn = 0L
        i = 0
        val brightFrom = (pHigh * 0.72).toInt()
        while (i < pixels.size) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val lum = (r * 299 + g * 587 + b * 114) / 1000
            if (lum >= brightFrom) { sr += r; sg += g; sb += b; sn++ }
            i += step
        }
        var gr = 1f; var gg = 1f; var gb = 1f
        if (sn > 50) {
            val ar = sr.toFloat() / sn
            val ag = sg.toFloat() / sn
            val ab = sb.toFloat() / sn
            val avg = (ar + ag + ab) / 3f
            gr = (avg / maxOf(ar, 1f)).coerceIn(0.92f, 1.08f)
            gg = (avg / maxOf(ag, 1f)).coerceIn(0.92f, 1.08f)
            gb = (avg / maxOf(ab, 1f)).coerceIn(0.92f, 1.08f)
        }
        val strength = 0.45f
        val range = (pHigh - pLow).toFloat()
        val lutR = IntArray(256)
        val lutG = IntArray(256)
        val lutB = IntArray(256)
        for (v in 0 until 256) {
            val stretched = ((v - pLow) * 255f / range).coerceIn(0f, 255f)
            val base = v * (1f - strength) + stretched * strength
            lutR[v] = (base * (1f + (gr - 1f) * 0.7f)).toInt().coerceIn(0, 255)
            lutG[v] = (base * (1f + (gg - 1f) * 0.7f)).toInt().coerceIn(0, 255)
            lutB[v] = (base * (1f + (gb - 1f) * 0.7f)).toInt().coerceIn(0, 255)
        }
        for (k in pixels.indices) {
            val p = pixels[k]
            val a = (p ushr 24) and 0xFF
            val r = lutR[(p shr 16) and 0xFF]
            val g = lutG[(p shr 8) and 0xFF]
            val b = lutB[p and 0xFF]
            pixels[k] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        // 1.7: الكتابة على نفس الصورة بدل عمل نسخة جديدة — رام أقل وأسرع
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    } catch (e: Exception) {
        return bmp
    }
}

private fun fmt2(v: Float): String = String.format(Locale.US, "%.2f", v)

/** 1.4: تدوير الصورة بالدرجات (اللي المستخدمة عملتها قبل الإرسال) */
private fun rotateDegrees(bmp: Bitmap, degrees: Int): Bitmap {
    val d = ((degrees % 360) + 360) % 360
    if (d == 0) return bmp
    return try {
        val m = Matrix()
        m.postRotate(d.toFloat())
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (rotated !== bmp) bmp.recycle()
        rotated
    } catch (e: Exception) {
        bmp
    }
}

/** 1.4 (إضافة): شيل الحواف السودة/الفاضية اللي بتطلع من كاميرا الموبايل */
private fun trimDarkBorders(bmp: Bitmap): Bitmap {
    try {
        val w = bmp.width
        val h = bmp.height
        if (w < 32 || h < 32) return bmp
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        fun lumOf(p: Int): Int {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            return (r * 299 + g * 587 + b * 114) / 1000
        }
        fun rowDark(y: Int): Boolean {
            val step = maxOf(1, w / 60)
            var dark = 0
            var sum = 0
            var n = 0
            var x = 0
            while (x < w) {
                val l = lumOf(pixels[y * w + x])
                sum += l
                if (l < 55) dark++
                n++
                x += step
            }
            return n > 0 && dark * 100 / n >= 92 && sum / n < 50
        }
        fun colDark(x: Int): Boolean {
            val step = maxOf(1, h / 60)
            var dark = 0
            var sum = 0
            var n = 0
            var y = 0
            while (y < h) {
                val l = lumOf(pixels[y * w + x])
                sum += l
                if (l < 55) dark++
                n++
                y += step
            }
            return n > 0 && dark * 100 / n >= 92 && sum / n < 50
        }
        var top = 0
        var bottom = h - 1
        var left = 0
        var right = w - 1
        val maxTrimY = (h * 0.25f).toInt()
        val maxTrimX = (w * 0.25f).toInt()
        while (top < maxTrimY && rowDark(top)) top++
        while (h - 1 - bottom < maxTrimY && rowDark(bottom)) bottom--
        while (left < maxTrimX && colDark(left)) left++
        while (w - 1 - right < maxTrimX && colDark(right)) right--
        if (top == 0 && bottom == h - 1 && left == 0 && right == w - 1) return bmp
        val nw = right - left + 1
        val nh = bottom - top + 1
        if (nw < 32 || nh < 32) return bmp
        val out = Bitmap.createBitmap(bmp, left, top, nw, nh)
        if (out !== bmp) bmp.recycle()
        return out
    } catch (e: Exception) {
        return bmp
    }
}

/**
 * 1.4 / 1.7: نسخ الصور الجاية من «مشاركة» في الاستوديو جوه التطبيق عشان تفضل متاحة للترتيب والتدوير.
 * - القراءة من اللينك المؤقت بتتم في أول لحظة (والإذن لسه ساري) وبعدين بنشتغل على ملفاتنا.
 * - نسخ بايتات خام ببفر كبير وسرعة عالية (مفيش فك ضغط/bitmap هنا).
 */
fun importSharedImages(context: Context, uris: List<Uri>, maxCount: Int = 50): List<PhotoItem> {
    val out = ArrayList<PhotoItem>()
    val dir = File(context.cacheDir, "images")
    if (!dir.exists()) dir.mkdirs()
    try {
        // ننضف نسخ المشاركة القديمة عشان الكاش ما يكبرش
        val old = dir.listFiles { f -> f.name.startsWith("share_") }
        if (old != null && old.size > 60) {
            old.sortBy { it.lastModified() }
            for (i in 0 until old.size - 40) {
                try {
                    old[i].delete()
                } catch (_: Exception) {
                }
            }
        }
    } catch (_: Exception) {
    }
    val stamp = System.currentTimeMillis()
    var i = 0
    for (u in uris) {
        if (i >= maxCount) break
        val file = File(dir, "share_${stamp}_$i.jpg")
        try {
            if (copyUriToFile(context, u, file) && file.length() > 0) {
                val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                out.add(PhotoItem(uri, 0))
                i++
            } else {
                try {
                    file.delete()
                } catch (_: Exception) {
                }
            }
        } catch (_: Throwable) {
            try {
                file.delete()
            } catch (_: Exception) {
            }
        }
    }
    return out
}

/** 1.7: نسخ لينك الصورة اللي جاية من الاستوديو/الكاميرا لملف عندنا — بأمان (try/finally) وبفر 64 كيلو */
private fun copyUriToFile(context: Context, u: Uri, file: File): Boolean {
    var ins: java.io.InputStream? = null
    var outs: java.io.OutputStream? = null
    return try {
        ins = context.contentResolver.openInputStream(u) ?: return false
        outs = java.io.BufferedOutputStream(FileOutputStream(file), 64 * 1024)
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = ins.read(buf)
            if (n < 0) break
            if (n > 0) {
                outs.write(buf, 0, n)
                total += n
            }
            if (total > 80L * 1024 * 1024) break // حماية من ملف ضخم غير متوقع
        }
        outs.flush()
        total > 0
    } catch (_: Throwable) {
        false
    } finally {
        try {
            ins?.close()
        } catch (_: Exception) {
        }
        try {
            outs?.close()
        } catch (_: Exception) {
        }
    }
}

/** 1.4: الرسالة الافتراضية لو مكتوبة ومفعّلة */
fun captionFor(prefs: Prefs): String {
    if (!prefs.captionAuto) return ""
    return prefs.caption.trim()
}

private fun applyRotation(bmp: Bitmap, orientation: Int): Bitmap {
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }
    if (degrees == 0) return bmp
    return try {
        val m = Matrix()
        m.postRotate(degrees.toFloat())
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (rotated !== bmp) bmp.recycle()
        rotated
    } catch (e: Exception) {
        bmp
    }
}

/** 1.7: تحديد خفيف (unsharp mask على الإضاءة) بعد تصغير الصورة — من غير رام زيادة */
private fun sharpenMild(bmp: Bitmap, strength: Float = 0.45f) {
    val w = bmp.width
    val h = bmp.height
    if (w < 3 || h < 3) return
    val prev = IntArray(w)
    val cur = IntArray(w)
    val next = IntArray(w)
    val outRow = IntArray(w)
    bmp.getPixels(cur, 0, w, 0, 0, w, 1)
    System.arraycopy(cur, 0, prev, 0, w)
    for (y in 0 until h) {
        if (y + 1 < h) {
            bmp.getPixels(next, 0, w, 0, y + 1, w, 1)
        } else {
            System.arraycopy(cur, 0, next, 0, w)
        }
        for (x in 0 until w) {
            val c = cur[x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lc = r * 299 + g * 587 + b * 114
            val left = if (x > 0) cur[x - 1] else c
            val right = if (x + 1 < w) cur[x + 1] else c
            val up = prev[x]
            val dn = next[x]
            val ln = (((left shr 16) and 0xFF) * 299 + ((left shr 8) and 0xFF) * 587 + (left and 0xFF) * 114 +
                    ((right shr 16) and 0xFF) * 299 + ((right shr 8) and 0xFF) * 587 + (right and 0xFF) * 114 +
                    ((up shr 16) and 0xFF) * 299 + ((up shr 8) and 0xFF) * 587 + (up and 0xFF) * 114 +
                    ((dn shr 16) and 0xFF) * 299 + ((dn shr 8) and 0xFF) * 587 + (dn and 0xFF) * 114) / 4
            val d = ((lc - ln) * strength / 1000f).toInt()
            val nr = (r + d).coerceIn(0, 255)
            val ng = (g + d).coerceIn(0, 255)
            val nb = (b + d).coerceIn(0, 255)
            outRow[x] = (c and -16777216) or (nr shl 16) or (ng shl 8) or nb
        }
        bmp.setPixels(outRow, 0, w, 0, y, w, 1)
        System.arraycopy(cur, 0, prev, 0, w)
        System.arraycopy(next, 0, cur, 0, w)
    }
}

private fun loadScaledBitmap(context: Context, uri: Uri, maxDim: Int, enhance: Boolean = false, rotDeg: Int = 0): Bitmap? {
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // 1.6: نختار sample بحيث الصورة المفكوكة تفضل أكبر من أو تساوي maxDim
        // (قبل كده كانت قسمة الـ sample بتبلّغ لحد maxDim/2 — سبب البكسلة)
        var sample = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        bmp = applyRotation(bmp, orientation)
        if (rotDeg % 360 != 0) bmp = rotateDegrees(bmp, rotDeg)
        val w = bmp.width
        val h = bmp.height
        val m = maxOf(w, h)
        val downscaled = m > maxDim
        if (downscaled) {
            val s = maxDim.toFloat() / m.toFloat()
            val nw = maxOf(1, Math.round(w * s))
            val nh = maxOf(1, Math.round(h * s))
            val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        if (enhance) bmp = enhanceDocument(bmp)
        // 1.7: تحديد خفيف بعد التصغير عشان صور الكاميرا تبان أحدّ
        if (downscaled) {
            try {
                sharpenMild(bmp, 0.45f)
            } catch (_: Throwable) {
            }
        }
        return bmp
    } catch (e: Exception) {
        return null
    }
}

fun doBuzz(context: Context) {
    try {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            val old = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            old
        }
        v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) {
    }
}

fun playTick(context: Context) {
    try {
        val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
        tg.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                tg.release()
            } catch (_: Exception) {
            }
        }, 250)
    } catch (_: Exception) {
    }
}

fun createImageFile(context: Context): File {
    val dir = File(context.cacheDir, "images")
    if (!dir.exists()) dir.mkdirs()
    val file = File(dir, "IMG_" + System.currentTimeMillis() + ".jpg")
    try {
        file.createNewFile()
    } catch (_: Exception) {
    }
    return file
}

fun makeDemoImage(context: Context): Uri {
    val dir = File(context.cacheDir, "images")
    if (!dir.exists()) dir.mkdirs()
    val file = File(dir, "demo.png")
    val bmp = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.parseColor("#00A884"))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = Color.WHITE
    paint.textSize = 72f
    paint.textAlign = Paint.Align.CENTER
    canvas.drawText("صور → PDF", 400f, 320f, paint)
    FileOutputStream(file).use { out ->
        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
    }
    bmp.recycle()
    return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
}

fun loadPreviewBitmap(context: Context, uri: Uri, maxDim: Int = 900, rotDeg: Int = 0): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        var sample = 1
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var b = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
        if (b != null && rotDeg % 360 != 0) b = rotateDegrees(b, rotDeg)
        b
    } catch (e: Exception) {
        null
    }
}


/** 1.5: فلاتر النص لصور الورق — بتشتغل بس من شاشة «قبل الإرسال»، والافتراضي «بدون» */
const val FILTER_NONE = "none"
const val FILTER_DOC = "doc"
const val FILTER_HAND = "hand"
const val FILTER_AUTO = "auto"

fun filterLabel(key: String): String = when (key) {
    FILTER_DOC -> "مستند"
    FILTER_HAND -> "خط يد"
    FILTER_AUTO -> "تلقائي"
    else -> "بدون"
}

private fun lumOfPixel(p: Int): Int {
    val r = (p shr 16) and 0xFF
    val g = (p shr 8) and 0xFF
    val b = p and 0xFF
    return (r * 299 + g * 587 + b * 114) / 1000
}

/** 1.6 / 1.7: «تلقائي» — نص مطبوع حبره غامق حاد → «مستند»، وكتابة بالقلم بدرجات → «خط يد» */
private fun autoFilterMode(bmp: Bitmap): String {
    try {
        val w = bmp.width
        val h = bmp.height
        if (w < 8 || h < 8) return FILTER_HAND
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val step = maxOf(1, pixels.size / 40000)
        var sum = 0.0
        var n = 0
        var ink = 0
        var mid = 0
        var bright = 0
        var i = 0
        while (i < pixels.size) {
            val l = lumOfPixel(pixels[i])
            sum += l
            n++
            if (l < 110) ink++ else if (l < 190) mid++ else bright++
            i += step
        }
        if (n == 0) return FILTER_HAND
        val mean = (sum / n).toFloat()
        if (mean < 120f) return FILTER_DOC
        if (ink == 0) return FILTER_HAND
        if (bright * 100 < n * 35) return FILTER_HAND
        // النص المطبوع حبره غامق/حاد ونسب الرمادي بينه قليلة؛ خط الإيد فيه تدرجات أكتر
        return if (mid > ink * 1.6) FILTER_HAND else FILTER_DOC
    } catch (e: Exception) {
        return FILTER_HAND
    }
}

/**
 * 1.6: يمشي على كل بكسل ويحسب متوسط وإضاءة (std) النافذة المربعة حواليه
 * بذاكرة صغيرة (صفوف متجمعة) بدل صورة تكاملية كاملة — عشان صور 2500 بكسل ما تستهلكش رام كتير.
 */
private fun forEachLocalBox(
    w: Int,
    h: Int,
    lum: ByteArray,
    radius: Int,
    action: (idx: Int, mean: Float, std: Float) -> Unit
) {
    val colSum = IntArray(w)
    val colSq = IntArray(w)
    val prefSum = IntArray(w + 1)
    val prefSq = LongArray(w + 1)

    fun addRow(yy: Int, sign: Int) {
        if (yy < 0 || yy >= h) return
        val base = yy * w
        for (x in 0 until w) {
            val v = lum[base + x].toInt() and 0xFF
            colSum[x] += sign * v
            colSq[x] += sign * v * v
        }
    }

    for (yy in 0..minOf(h - 1, radius)) addRow(yy, 1)
    for (y in 0 until h) {
        prefSum[0] = 0
        prefSq[0] = 0L
        for (x in 0 until w) {
            prefSum[x + 1] = prefSum[x] + colSum[x]
            prefSq[x + 1] = prefSq[x] + colSq[x].toLong()
        }
        val y1 = (y - radius).coerceAtLeast(0)
        val y2 = (y + radius).coerceAtMost(h - 1)
        val rows = y2 - y1 + 1
        val base = y * w
        for (x in 0 until w) {
            val x1 = (x - radius).coerceAtLeast(0)
            val x2 = (x + radius).coerceAtMost(w - 1)
            val cnt = (x2 - x1 + 1) * rows
            val sum = prefSum[x2 + 1] - prefSum[x1]
            val sq = prefSq[x2 + 1] - prefSq[x1]
            val mean = sum.toFloat() / cnt
            val variance = (sq.toDouble() / cnt - mean.toDouble() * mean.toDouble()).coerceAtLeast(0.0)
            action(base + x, mean, kotlin.math.sqrt(variance).toFloat())
        }
        addRow(y - radius, -1)
        addRow(y + radius + 1, 1)
    }
}

/**
 * 1.6 / 1.7: «مستند» — نص أسود ناصع على ورق أبيض (للنص المطبوع والفواتير):
 * عتبة محلية Sauvola خفيفة بتتكيف مع الإضاءة غير المتساوية + هامش ضيق جدًا + إزالة النقط/البقع الصغيرة.
 */
private fun docFilter(bmp: Bitmap): Bitmap {
    try {
        val w = bmp.width
        val h = bmp.height
        if (w < 16 || h < 16) return bmp
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = ByteArray(w * h)
        for (i in pixels.indices) lum[i] = lumOfPixel(pixels[i]).toByte()
        val radius = maxOf(10, minOf(w, h) / 22).coerceAtMost(110)
        val out = ByteArray(w * h)
        forEachLocalBox(w, h, lum, radius) { idx, mean, std ->
            val l = lum[idx].toInt() and 0xFF
            if (std < 6f || mean > 240f) {
                out[idx] = 255.toByte()
            } else {
                // Sauvola: العتبة = المتوسط المحلي * (١ + k*(الانحراف/128 - ١))
                val th = mean * (1f + 0.32f * (std / 128f - 1f))
                val band = 8f
                val v = when {
                    l < th - band -> 0
                    l > th + band -> 255
                    else -> ((th + band - l) * 255f / (band * 2f)).toInt().coerceIn(0, 255)
                }
                out[idx] = v.toByte()
            }
        }
        // إزالة النقط المفردة (بكسل أسود لوحده) وسد الثقوب الصغيرة — من غير أكل الخطوط الرفيعة
        val cleaned = ByteArray(w * h)
        for (y in 0 until h) {
            val y0 = if (y > 0) y - 1 else 0
            val y1 = if (y < h - 1) y + 1 else h - 1
            val row = y * w
            for (x in 0 until w) {
                val x0 = if (x > 0) x - 1 else 0
                val x1 = if (x < w - 1) x + 1 else w - 1
                var dark = 0
                for (yy in y0..y1) {
                    val rbase = yy * w
                    for (xx in x0..x1) {
                        if ((out[rbase + xx].toInt() and 0xFF) < 128) dark++
                    }
                }
                val isDark = (out[row + x].toInt() and 0xFF) < 128
                val v = when {
                    isDark && dark <= 2 -> 255
                    !isDark && dark >= 7 -> 0
                    isDark -> 0
                    else -> 255
                }
                cleaned[row + x] = v.toByte()
            }
        }
        for (i in pixels.indices) {
            val v = cleaned[i].toInt() and 0xFF
            pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        // 1.7: الكتابة على نفس الصورة بدل نسخة جديدة
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    } catch (e: Exception) {
        return bmp
    }
}

/**
 * 1.6 / 1.7: «خط يد» — تبييض الورق بتحسين إضاءة محلي (كل بكسل بيتقارن بمتوسط الورق حواليه)،
 * مع الحفاظ على درجات القلم الرصاص والجاف (مفيش أبيض/أسود حاد) والحبر يفضل غامق وواضح.
 */
private fun handFilter(bmp: Bitmap): Bitmap {
    try {
        val w = bmp.width
        val h = bmp.height
        if (w < 16 || h < 16) return bmp
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = ByteArray(w * h)
        for (i in pixels.indices) lum[i] = lumOfPixel(pixels[i]).toByte()
        val radius = maxOf(12, minOf(w, h) / 20).coerceAtMost(130)
        // منحنى لطيف: الخلفية/الورق يبقى أبيض، الرمادي (قلم رصاص) يفضل واضح، الحبر يغمق
        val lut = IntArray(256)
        for (v in 0 until 256) {
            val t = v / 255f
            val g = (255f * Math.pow(t.toDouble(), 1.5).toFloat()).toInt().coerceIn(0, 255)
            lut[v] = if (v >= 240) 255 else g
        }
        forEachLocalBox(w, h, lum, radius) { idx, mean, _ ->
            val l = lum[idx].toInt() and 0xFF
            val bg = maxOf(mean, 40f)
            val norm = (l * 255f / bg).toInt().coerceIn(0, 255)
            val g = lut[norm]
            pixels[idx] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        // 1.7: الكتابة على نفس الصورة بدل نسخة جديدة
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    } catch (e: Exception) {
        return bmp
    }
}

/** 1.5: تطبيق الفلتر المختار على صورة (للمعاينة وكمان لبناء الـ PDF) */
fun applyPageFilter(bmp: Bitmap, filter: String): Bitmap {
    if (filter.isEmpty() || filter == FILTER_NONE) return bmp
    val mode = when (filter) {
        FILTER_AUTO -> autoFilterMode(bmp)
        FILTER_DOC -> FILTER_DOC
        FILTER_HAND -> FILTER_HAND
        else -> return bmp
    }
    return try {
        if (mode == FILTER_DOC) docFilter(bmp) else handFilter(bmp)
    } catch (e: Exception) {
        bmp
    }
}
