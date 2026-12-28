package com.ashraf.sendphoto

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class PendingAsk(val uris: List<Uri>, val recipient: Recipient?, val isPdf: Boolean)

class MainActivity : ComponentActivity() {
    private val pendingAction = mutableStateOf<String?>(null)
    private val pendingRecipient = mutableStateOf<String?>(null)
    private val pendingShare = mutableStateOf<List<Uri>>(emptyList())
    private val pendingSeq = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        handleIncoming(intent)
        setContent {
            App(pendingAction, pendingRecipient, pendingSeq, pendingShare)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncoming(intent)
    }

    private fun handleIncoming(i: Intent?) {
        if (i == null) return
        // 1.4: «شارك مع ابعتي صورة» من استوديو الموبايل
        val shared = extractSharedImages(i)
        if (shared.isNotEmpty()) {
            pendingAction.value = "share"
            pendingRecipient.value = null
            pendingShare.value = shared
            pendingSeq.value = pendingSeq.value + 1
            return
        }
        val a = i.getStringExtra("action") ?: return
        pendingAction.value = a
        pendingRecipient.value = i.getStringExtra("recipient")
        pendingSeq.value = pendingSeq.value + 1
    }

    /** 1.4 / 1.7: صور جاية من ACTION_SEND أو ACTION_SEND_MULTIPLE (صورة واحدة أو أكتر) */
    private fun extractSharedImages(i: Intent): List<Uri> {
        val action = i.action ?: return emptyList()
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return emptyList()
        val out = ArrayList<Uri>()
        fun add(u: Uri?) {
            if (u == null) return
            val s = u.toString()
            for (e in out) if (e.toString() == s) return
            out.add(u)
        }
        try {
            if (action == Intent.ACTION_SEND) {
                @Suppress("DEPRECATION")
                val one: Uri? = i.getParcelableExtra(Intent.EXTRA_STREAM)
                add(one)
            } else {
                @Suppress("DEPRECATION")
                val many: ArrayList<Uri>? = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                if (many != null) for (u in many) add(u)
            }
            val clip = i.clipData
            if (clip != null) {
                for (k in 0 until clip.itemCount) add(clip.getItemAt(k).uri)
            }
        } catch (_: Exception) {
        }
        return out
    }
}

@Composable
fun App(
    pendingAction: MutableState<String?>,
    pendingRecipient: MutableState<String?>,
    pendingSeq: MutableState<Int> = remember { mutableStateOf(0) },
    pendingShare: MutableState<List<Uri>> = remember { mutableStateOf(emptyList()) }
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Prefs(ctx).also { it.migrateTo111(); it.migrateTo140(); it.migrateTo160(); it.migrateTo170() } }
    val pdfMutex = remember { Mutex() }
    var version by remember { mutableStateOf(0) }
    val bump: () -> Unit = { version = version + 1 }

    var screen by remember { mutableStateOf(if (prefs.tutorialOn && !prefs.tutorialSeen) "tutorial" else "home") }
    var photos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }
    var smallPdf by remember { mutableStateOf(false) }
    // 1.5: فلتر النص — «بدون» افتراضيًا، بيتغير بس من شاشة «قبل الإرسال»
    var pageFilter by remember { mutableStateOf(FILTER_NONE) }
    var pdfSize by remember { mutableStateOf<Long?>(null) }
    var pdfBuilding by remember { mutableStateOf(false) }
    var lastFromCamera by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf("") }
    var preparing by remember { mutableStateOf(false) }
    var recipientStep by remember { mutableStateOf(false) }
    // 1.5: مفيش أي اسم متحدد من الأول — لا آخر واحد ولا ⭐
    var chosenRecipientId by remember { mutableStateOf<String?>(null) }
    var lastSentMsg by remember { mutableStateOf<String?>(null) }
    var pinUnlocked by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var askSend by remember { mutableStateOf<PendingAsk?>(null) }
    var preparedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var preparedIsPdf by remember { mutableStateOf(false) }
    var autoTarget by remember { mutableStateOf<String?>(null) }
    var pdfDone by remember { mutableStateOf(0) }
    var pdfTotal by remember { mutableStateOf(0) }
    var cachedPdfKey by remember { mutableStateOf<String?>(null) }
    var cachedPdfFile by remember { mutableStateOf<File?>(null) }
    // 1.7: صور جاية من المشاركة — بنجهّز الـ PDF في الخلفية ونكتب الحالة لما يخلص
    var sharePdfPending by remember { mutableStateOf(false) }

    val scale = scaleFor(prefs.fontScale)
    val pal = paletteFor(prefs.theme)
    val cameraUriRef = remember { mutableStateOf<Uri?>(null) }

    // Keep the screen on while the app is open when the setting is on.
    val activity = ctx as? Activity
    DisposableEffect(prefs.keepScreenOn) {
        if (prefs.keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // 1.2: اختصارات الضغط الطويل على الأيقونة تتحدّث مع أي تغيير (برّه الخيط الرئيسي عشان الشاشة تفتح بسرعة)
    LaunchedEffect(version) {
        try {
            withContext(Dispatchers.IO) { Shortcuts.update(ctx) }
        } catch (_: Throwable) {
        }
    }

    val buzz: () -> Unit = {
        if (prefs.vibrate) doBuzz(ctx)
        if (prefs.sound) playTick(ctx)
    }

    val clearPrepared: () -> Unit = {
        preparedUris = emptyList()
        preparedIsPdf = false
        recipientStep = false
        pdfSize = null
    }

    val finishSend: (List<Uri>, Boolean, Recipient?, String) -> Unit = { uris, asPdf, r, mode ->
        val res = WaShare.share(ctx, uris, r, asPdf, mode, captionFor(prefs))
        if (res == "norecipient") {
            val msg = if (r != null) missingPhoneMessage(r) else "ضيف رقم بكود البلد من الإعدادات"
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            statusNote = msg
        } else if (res == "failed") {
            Toast.makeText(ctx, "معلش، واتساب مفتحش. جرّبي تاني", Toast.LENGTH_LONG).show()
            statusNote = "مقدرتش أفتح واتساب — جرّبي تاني"
        } else {
            buzz()
            lastSentMsg = when {
                res == "whatsapp_any" -> "واتساب فتح — اختاري الشخص من جوه واتساب ✓"
                r != null && res == "whatsapp" -> "واتساب فتح على شات ${r.name} — دوسي الزر الأخضر ✓"
                r != null -> "اختاري واتساب والشخص «${r.name}» من القايمة — وبعدين الزر الأخضر ✓"
                else -> "اختاري واتساب والشخص من القايمة — وبعدين الزر الأخضر ✓"
            }
            if (r != null && prefs.recipientById(r.id) != null) prefs.lastRecipientId = r.id
            photos = emptyList()
            lastFromCamera = false
            recipientStep = false
            chosenRecipientId = null
            pageFilter = FILTER_NONE
            preparedUris = emptyList()
            preparedIsPdf = false
            statusNote = ""
            autoTarget = null
            pendingRecipient.value = null
            smallPdf = false
            pdfSize = null
            sharePdfPending = false
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { Shortcuts.update(ctx) }
                } catch (_: Throwable) {
                }
            }
        }
    }

    val sendTo: (Recipient?, List<Uri>, Boolean) -> Unit = { r, uris, asPdf ->
        val mode = prefs.shareMode
        if (mode == "ask" && r != null) {
            askSend = PendingAsk(uris, r, asPdf)
        } else {
            finishSend(uris, asPdf, r, if (mode == "chooser") "chooser" else "direct")
        }
    }

    // 1.2: تجهيز PDF مع كاش لآخر ملف + تقدّم (الزرار مش بيتجمّد)
    val makePdf: suspend (List<PhotoItem>, Boolean, String) -> File? = { items, small, filter ->
        val key = pdfCacheKey(items, prefs, small, filter)
        val hit = cachedPdfFile?.takeIf { it.exists() }?.takeIf { key == cachedPdfKey }
        if (hit != null) {
            hit
        } else {
            pdfMutex.withLock {
                val again = cachedPdfFile?.takeIf { it.exists() }?.takeIf { key == cachedPdfKey }
                if (again != null) {
                    again
                } else {
                    pdfDone = 0
                    pdfTotal = items.size
                    val f = withContext(Dispatchers.IO) {
                        buildPdfFile(ctx, items, prefs, small, filter) { done, total ->
                            activity?.runOnUiThread {
                                pdfDone = done
                                pdfTotal = total
                            }
                        }
                    }
                    if (f != null) {
                        cachedPdfKey = key
                        cachedPdfFile = f
                    }
                    f
                }
            }
        }
    }

    val autoSendTo: (Recipient, List<PhotoItem>) -> Unit = { target, uris ->
        // من الويدجت/الاختصار: واتساب مباشرة على شات صاحب الويدجت دايمًا، من غير قايمة ولا سؤال
        if (jidFor(target.target) == null) {
            val msg = missingPhoneMessage(target)
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            statusNote = msg
            photos = emptyList()
            autoTarget = null
            pendingRecipient.value = null
        } else if (prefs.sendAsPdf) {
            preparing = true
            statusNote = "بجهّز الـ PDF…"
            scope.launch {
                try {
                    val pdf = makePdf(uris, false, FILTER_NONE)
                    preparing = false
                    if (pdf != null) {
                        statusNote = ""
                        val puri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", pdf)
                        finishSend(listOf(puri), true, target, "direct")
                    } else {
                        Toast.makeText(ctx, "مقدرتش أجهز PDF — هبعت الصور عادية", Toast.LENGTH_LONG).show()
                        finishSend(uris.map { it.uri }, false, target, "direct")
                    }
                } finally {
                    preparing = false
                }
            }
        } else {
            statusNote = ""
            finishSend(uris.map { it.uri }, false, target, "direct")
        }
    }

    val startSend: () -> Unit = {
        if (!preparing && photos.isNotEmpty()) {
            buzz()
            lastSentMsg = null
            val target = prefs.recipientById(chosenRecipientId)?.takeIf { jidFor(it.target) != null }
            if (prefs.sendAsPdf) {
                preparing = true
                statusNote = "بجهّز الـ PDF…"
                val snapshot = photos
                val useSmall = smallPdf
                val useFilter = pageFilter
                scope.launch {
                    try {
                        val pdf = makePdf(snapshot, useSmall, useFilter)
                        preparing = false
                        if (pdf != null) {
                            pdfSize = pdf.length()
                            val puri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", pdf)
                            preparedUris = listOf(puri)
                            preparedIsPdf = true
                            statusNote = ""
                            if (target != null) {
                                sendTo(target, listOf(puri), true)
                            } else {
                                // 1.3.3: مفيش حد متحدد — واتساب نفسه يفتح بالملف وتختار من جواه على طول
                                finishSend(listOf(puri), true, null, "whatsapp_any")
                            }
                        } else {
                            statusNote = ""
                            Toast.makeText(ctx, "مقدرتش أجهز PDF — جرّبي تاني", Toast.LENGTH_LONG).show()
                        }
                    } catch (e: Throwable) {
                        statusNote = ""
                        Toast.makeText(ctx, "مقدرتش أجهز PDF — جرّبي تاني", Toast.LENGTH_LONG).show()
                    } finally {
                        preparing = false
                    }
                }
            } else {
                preparedUris = photos.map { it.uri }
                preparedIsPdf = false
                if (target != null) {
                    statusNote = ""
                    sendTo(target, photos.map { it.uri }, false)
                } else {
                    statusNote = ""
                    finishSend(photos.map { it.uri }, false, null, "whatsapp_any")
                }
            }
        }
    }

    val pickRecipient: (Recipient) -> Unit = { r ->
        if (jidFor(r.target) == null) {
            val msg = missingPhoneMessage(r)
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            statusNote = msg
        } else if (preparedUris.isNotEmpty()) {
            buzz()
            recipientStep = false
            statusNote = ""
            sendTo(r, preparedUris, preparedIsPdf)
        }
    }

    // 1.3.3: إرسال لأي رقم/شخص تاني — رقم مكتوب أو من جهات الاتصال، واتساب يفتح مباشرة على شات الرقم
    val sendToNumber: (String) -> Unit = { raw ->
        val r = recipientForNumber(raw, prefs.defaultCc)
        if (r != null && photos.isNotEmpty()) {
            buzz()
            recipientStep = false
            statusNote = ""
            val alreadyPdf = preparedUris.isNotEmpty() && preparedIsPdf
            if (prefs.sendAsPdf && !alreadyPdf) {
                preparing = true
                statusNote = "بجهّز الـ PDF…"
                val snapshot = photos
                val useSmall = smallPdf
                val useFilter = pageFilter
                scope.launch {
                    try {
                        val pdf = makePdf(snapshot, useSmall, useFilter)
                        preparing = false
                        if (pdf != null) {
                            statusNote = ""
                            val puri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", pdf)
                            finishSend(listOf(puri), true, r, "direct")
                        } else {
                            statusNote = ""
                            Toast.makeText(ctx, "مقدرتش أجهز PDF — جرّبي تاني", Toast.LENGTH_LONG).show()
                        }
                    } catch (e: Throwable) {
                        statusNote = ""
                        Toast.makeText(ctx, "مقدرتش أجهز PDF — جرّبي تاني", Toast.LENGTH_LONG).show()
                    } finally {
                        preparing = false
                    }
                }
            } else {
                val uris = if (preparedUris.isNotEmpty()) preparedUris else photos.map { it.uri }
                val isPdf = preparedUris.isNotEmpty() && preparedIsPdf
                finishSend(uris, isPdf, r, "direct")
            }
        }
    }

    // 1.3.3: زرار صريح «فتح واتساب» — واتساب نفسه يفتح ويختار أي شات/شخص من جواه
    val openWhatsAppAny: () -> Unit = {
        if (preparedUris.isNotEmpty()) {
            buzz()
            recipientStep = false
            statusNote = ""
            finishSend(preparedUris, preparedIsPdf, null, "whatsapp_any")
        }
    }

    val toggleChip: (Recipient) -> Unit = { r ->
        if (chosenRecipientId != r.id && jidFor(r.target) == null) {
            val msg = missingPhoneMessage(r)
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            statusNote = msg
        } else {
            chosenRecipientId = if (chosenRecipientId == r.id) null else r.id
            recipientStep = false
            statusNote = ""
        }
    }

    val removePhoto: (Int) -> Unit = { idx ->
        if (idx in photos.indices) {
            val list = photos.toMutableList()
            list.removeAt(idx)
            photos = list
            clearPrepared()
            statusNote = ""
            lastSentMsg = null
            if (photos.isEmpty()) {
                lastFromCamera = false
                smallPdf = false
                pageFilter = FILTER_NONE
            }
        }
    }

    // 1.4: تدوير صورة ٩٠ درجة قبل الإرسال
    val rotatePhoto: (Int) -> Unit = { idx ->
        if (idx in photos.indices) {
            val list = photos.toMutableList()
            list[idx] = list[idx].copy(rot = (list[idx].rot + 90) % 360)
            photos = list
            clearPrepared()
            statusNote = ""
        }
    }

    // 1.4: ترتيب الصور بالسحب
    val movePhoto: (Int, Int) -> Unit = { from, to ->
        if (from in photos.indices && to in photos.indices && from != to) {
            val list = photos.toMutableList()
            val item = list.removeAt(from)
            list.add(to.coerceIn(0, list.size), item)
            photos = list
            clearPrepared()
            statusNote = ""
        }
    }

    val handleCameraUri: (Uri) -> Unit = { uri ->
        lastSentMsg = null
        statusNote = ""
        clearPrepared()
        val target = prefs.recipientById(autoTarget)
        if (target != null) {
            photos = listOf(PhotoItem(uri, 0))
            lastFromCamera = true
            autoTarget = null
            pendingRecipient.value = null
            autoSendTo(target, listOf(PhotoItem(uri, 0)))
        } else {
            photos = photos + PhotoItem(uri, 0)
            lastFromCamera = true
            statusNote = if (prefs.autoCamMore) "اتضافت ✓ عايزة صورة كمان؟ دوسي «صورة كمان» — ولما تخلصي دوسي الزرار الأخضر تحت" else "اتضافت ✓"
        }
        screen = "home"
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = cameraUriRef.value
        if (res.resultCode == Activity.RESULT_OK && uri != null) {
            handleCameraUri(uri)
        } else {
            autoTarget = null
            pendingRecipient.value = null
        }
    }

    val launchSystemCamera: () -> Unit = {
        try {
            val file = createImageFile(ctx)
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
            cameraUriRef.value = uri
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                clipData = ClipData.newRawUri("photo", uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            cameraLauncher.launch(intent)
        } catch (e: Exception) {
            autoTarget = null
            Toast.makeText(ctx, "مفيش كاميرا متاحة على الجهاز", Toast.LENGTH_LONG).show()
        }
    }

    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            screen = "camera"
        } else {
            Toast.makeText(ctx, "من غير إذن الكاميرا هفتحلك كاميرا الموبايل", Toast.LENGTH_LONG).show()
            launchSystemCamera()
        }
    }

    val launchCamera: () -> Unit = {
        buzz()
        if (prefs.useFastCamera) {
            val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (granted) screen = "camera" else camPermLauncher.launch(Manifest.permission.CAMERA)
        } else {
            launchSystemCamera()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(prefs.galleryMax.coerceAtLeast(2))
    ) { uris ->
        if (uris.isNotEmpty()) {
            lastSentMsg = null
            statusNote = ""
            clearPrepared()
            val target = prefs.recipientById(autoTarget)
            val picked = uris.take(prefs.galleryMax).map { PhotoItem(it, 0) }
            if (target != null) {
                photos = picked
                lastFromCamera = false
                autoTarget = null
                pendingRecipient.value = null
                autoSendTo(target, picked)
            } else {
                photos = photos + picked
                lastFromCamera = false
                statusNote = "اتضافت ✓"
            }
        } else {
            autoTarget = null
            pendingRecipient.value = null
        }
    }

    val launchGallery: () -> Unit = {
        buzz()
        try {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: Exception) {
            autoTarget = null
            Toast.makeText(ctx, "معلش، مقدرتش أفتح الصور", Toast.LENGTH_LONG).show()
        }
    }

    // 1.4 / 1.7: جهّز الـ PDF بشوي في الخلفية أول ما الصور تتغيّر — عشان الحجم يظهر قبل الإرسال والزرار يبعت على طول
    // (المفتاح مش فيه preparing عشان الضغط على الزرار ما يلغيش التجهيز اللي شغّال)
    LaunchedEffect(
        photos, smallPdf, prefs.sendAsPdf, prefs.maxDim, prefs.jpegQuality,
        prefs.pageSize, prefs.margin, prefs.pdfCompress, prefs.cropFill, prefs.enhance,
        prefs.trimEdges, pageFilter, version, screen
    ) {
        if (photos.isEmpty()) {
            pdfSize = null
            sharePdfPending = false
            return@LaunchedEffect
        }
        if (!prefs.sendAsPdf || (screen != "home" && screen != "pre") || autoTarget != null) return@LaunchedEffect
        val snapshot = photos
        val small = smallPdf
        val key = pdfCacheKey(snapshot, prefs, small, pageFilter)
        val cached = cachedPdfFile?.takeIf { it.exists() }?.takeIf { cachedPdfKey == key }
        if (cached != null) {
            pdfSize = cached.length()
            val puri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", cached)
            preparedUris = listOf(puri)
            preparedIsPdf = true
            if (sharePdfPending) {
                sharePdfPending = false
                statusNote = "الـ PDF جاهز ✓ — دوسي الزرار الأخضر"
            }
            return@LaunchedEffect
        }
        pdfBuilding = true
        var pdf: File? = null
        try {
            pdf = makePdf(snapshot, small, pageFilter)
        } finally {
            pdfBuilding = false
        }
        if (pdf != null && photos == snapshot && smallPdf == small) {
            pdfSize = pdf.length()
            val puri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", pdf)
            preparedUris = listOf(puri)
            preparedIsPdf = true
            if (sharePdfPending) {
                sharePdfPending = false
                statusNote = "الـ PDF جاهز ✓ — دوسي الزرار الأخضر"
            }
        } else if (pdf == null && photos == snapshot && smallPdf == small) {
            if (sharePdfPending) {
                sharePdfPending = false
                statusNote = "معلش، حصلت مشكلة في تجهيز الـ PDF — جرّبي الزرار الأخضر تاني"
            }
        }
    }

    // 1.4 / 1.7: صور جاية من «مشاركة» في الاستوديو — تتنسخ جوه التطبيق بسرعة ونرجع للرئيسية،
    // والـ PDF يتجهّز في الخلفية بتقدّم حقيقي (ولو فشل تظهر رسالة — مفيش شاشة تحميل بتعلّق للأبد).
    // ملاحظة 1.7: المفتاح على pendingSeq بس — قبل كده كان على pendingShare.value،
    // وتفريغ القائمة جوه الإفكت كان بيلغيها وهي شغالة فتفضل «بنجهّز ملف PDF...» معلّقة على طول.
    LaunchedEffect(pendingSeq.value) {
        val shared = pendingShare.value
        if (shared.isEmpty()) return@LaunchedEffect
        pendingShare.value = emptyList()
        pendingAction.value = null
        autoTarget = null
        pendingRecipient.value = null
        if (screen == "tutorial") {
            prefs.tutorialSeen = true
        }
        statusNote = "جاري تجهيز الصور…"
        val items = try {
            withContext(Dispatchers.IO) {
                importSharedImages(ctx, shared, prefs.galleryMax.coerceAtLeast(20))
            }
        } catch (e: Throwable) {
            emptyList<PhotoItem>()
        }
        if (items.isNotEmpty()) {
            photos = items
            lastFromCamera = false
            preparedUris = emptyList()
            preparedIsPdf = false
            recipientStep = false
            smallPdf = false
            pdfSize = null
            chosenRecipientId = null
            pageFilter = FILTER_NONE
            lastSentMsg = null
            screen = "home"
            if (prefs.sendAsPdf) {
                sharePdfPending = true
                statusNote = "جاري تجهيز الـ PDF…"
            } else {
                sharePdfPending = false
                statusNote = "الصور جاهزة ✓ — دوسي الزرار الأخضر"
            }
        } else {
            statusNote = ""
            Toast.makeText(ctx, "معلش، مقدرتش أقرا الصور", Toast.LENGTH_LONG).show()
        }
    }

    val action = pendingAction.value
    LaunchedEffect(action, screen, pendingSeq.value) {
        if (action != null && screen != "tutorial") {
            pendingAction.value = null
            if (action == "camera" || action == "gallery") {
                autoTarget = pendingRecipient.value
                pendingRecipient.value = null
                if (autoTarget != null) {
                    photos = emptyList()
                    lastFromCamera = false
                    preparedUris = emptyList()
                    preparedIsPdf = false
                    recipientStep = false
                    chosenRecipientId = null
                    lastSentMsg = null
                    statusNote = ""
                }
                if (action == "camera") launchCamera() else launchGallery()
            }
        }
    }

    BackHandler(enabled = screen == "settings" || screen == "tutorial" || screen == "camera" || screen == "pre") {
        when (screen) {
            "settings" -> {
                pinUnlocked = false
                chosenRecipientId = null
                screen = "home"
            }
            "tutorial" -> {
                prefs.tutorialSeen = true
                screen = "home"
            }
            "camera" -> {
                autoTarget = null
                pendingRecipient.value = null
                screen = "home"
            }
            "pre" -> {
                screen = "home"
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        SendPhotoTheme(pal) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when (screen) {
                    "tutorial" -> TutorialScreen(pal = pal, scale = scale, onDone = {
                        prefs.tutorialSeen = true
                        screen = "home"
                    })
                    "camera" -> CameraScreen(
                        pal = pal,
                        scale = scale,
                        onClose = {
                            autoTarget = null
                            pendingRecipient.value = null
                            screen = "home"
                        },
                        onCaptured = handleCameraUri
                    )
                    "home" -> HomeScreen(
                        prefs = prefs,
                        pal = pal,
                        scale = scale,
                        version = version,
                        photos = photos,
                        lastFromCamera = lastFromCamera,
                        statusNote = statusNote,
                        preparing = preparing,
                        pdfBuilding = pdfBuilding,
                        pdfDone = pdfDone,
                        pdfTotal = pdfTotal,
                        recipientStep = recipientStep,
                        chosenRecipientId = chosenRecipientId,
                        lastSentMsg = lastSentMsg,
                        onCamera = launchCamera,
                        onGallery = launchGallery,
                        onRemovePhoto = removePhoto,
                        onSendPress = startSend,
                        onPickRecipient = pickRecipient,
                        onSendToNumber = sendToNumber,
                        onOpenWhatsApp = openWhatsAppAny,
                        onCancelRecipients = { recipientStep = false; statusNote = "" },
                        onToggleChip = toggleChip,
                        onSettings = { pinUnlocked = false; screen = "settings" },
                        onHelp = { showHelp = true },
                        onOpenPre = { screen = "pre" }
                    )
                    "pre" -> PreSendScreen(
                        prefs = prefs,
                        pal = pal,
                        scale = scale,
                        photos = photos,
                        smallPdf = smallPdf,
                        pageFilter = pageFilter,
                        onPickFilter = { pageFilter = it },
                        pdfSize = pdfSize,
                        pdfBuilding = pdfBuilding,
                        onBack = { screen = "home" },
                        onRotate = rotatePhoto,
                        onMove = movePhoto,
                        onRemove = removePhoto,
                        onCamera = launchCamera,
                        onGallery = launchGallery,
                        onToggleSmall = { smallPdf = !smallPdf },
                        onHelp = { showHelp = true }
                    )
                    "settings" -> {
                        if (prefs.pinEnabled && !pinUnlocked) {
                            PinGate(
                                prefs = prefs,
                                pal = pal,
                                scale = scale,
                                onOk = { pinUnlocked = true },
                                onBack = { screen = "home" }
                            )
                        } else {
                            SettingsScreen(
                                prefs = prefs,
                                pal = pal,
                                scale = scale,
                                version = version,
                                onBack = {
                                    pinUnlocked = false
                                    chosenRecipientId = null
                                    screen = "home"
                                },
                                onRepeatTutorial = { screen = "tutorial" },
                                onDemo = {
                                    try {
                                        val uri = makeDemoImage(ctx)
                                        photos = listOf(PhotoItem(uri, 0))
                                        lastFromCamera = false
                                        preparedUris = emptyList()
                                        preparedIsPdf = false
                                        recipientStep = false
                                        lastSentMsg = null
                                        statusNote = "دي صورة تجريبية — كمّلي الخطوات عادي"
                                        screen = "home"
                                    } catch (e: Exception) {
                                        Toast.makeText(ctx, "مقدرتش أجهز التجربة", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onChange = bump,
                                onHelp = { showHelp = true }
                            )
                        }
                    }
                    else -> Box(modifier = Modifier.fillMaxSize())
                }
                if (showHelp) {
                    HelpDialog(screen = screen, pal = pal, scale = scale, onClose = { showHelp = false })
                }
                if (preparing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x99000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(pal.card)
                                .border(1.dp, pal.border, RoundedCornerShape(16.dp))
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("⏳", fontSize = 40.sp)
                            Text(
                                "بنجهز ملف PDF...",
                                color = pal.text,
                                fontSize = (19 * scale).sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (pdfTotal > 0) {
                                val frac = (pdfDone.toFloat() / pdfTotal.toFloat()).coerceIn(0f, 1f)
                                Box(
                                    modifier = Modifier
                                        .padding(top = 12.dp)
                                        .width(210.dp)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(pal.darkBtn)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(frac)
                                            .background(pal.accent)
                                    )
                                }
                                Text(
                                    "الصورة ${pdfDone.coerceAtMost(pdfTotal)} من $pdfTotal",
                                    color = pal.muted,
                                    fontSize = (13 * scale).sp,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                }
                val ask = askSend
                if (ask != null) {
                    AlertDialog(
                        onDismissRequest = { askSend = null },
                        title = {
                            Text("تبعتي إزاي؟", color = pal.text, fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "اختاري الطريقة المرة دي:",
                                    color = pal.muted,
                                    fontSize = (14 * scale).sp,
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )
                                BigBtn(
                                    "📲 واتساب مباشرة",
                                    pal, scale,
                                    fontSize = 16, minHeight = 52, green = true
                                ) {
                                    askSend = null
                                    finishSend(ask.uris, ask.isPdf, ask.recipient, "direct")
                                }
                                Column(modifier = Modifier.padding(top = 8.dp)) {
                                    BigBtn(
                                        "📋 قايمة المشاركة",
                                        pal, scale,
                                        fontSize = 16, minHeight = 52
                                    ) {
                                        askSend = null
                                        finishSend(ask.uris, ask.isPdf, ask.recipient, "chooser")
                                    }
                                }
                                Text(
                                    "تقدر تختار «مش هتسأل تاني» من الإعدادات",
                                    color = pal.muted,
                                    fontSize = (12 * scale).sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { askSend = null }) {
                                Text("إلغاء", color = pal.muted)
                            }
                        }
                    )
                }
            }
        }
    }
}
