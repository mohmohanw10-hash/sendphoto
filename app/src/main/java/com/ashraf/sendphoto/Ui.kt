package com.ashraf.sendphoto

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class Palette(
    val accent: Color,
    val onAccent: Color,
    val bg: Color,
    val card: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val darkBtn: Color
)

private val WA_BG = Color(0xFF0B141A)
private val WA_CARD = Color(0xFF111B21)
private val WA_BORDER = Color(0xFF2B3B44)
private val WA_TEXT = Color(0xFFE9EDEF)
private val WA_MUTED = Color(0xFF97A8B2)
private val WA_DARKBTN = Color(0xFF1F2C33)
private val WA_ON_ACCENT = Color(0xFF04140B)

fun paletteFor(name: String): Palette {
    val accent = when (name) {
        "blue" -> Color(0xFF53BDEB)
        "purple" -> Color(0xFFB39DDB)
        "orange" -> Color(0xFFFFB74D)
        "pink" -> Color(0xFFF48FB1)
        else -> Color(0xFF00A884)
    }
    return Palette(
        accent = accent,
        onAccent = WA_ON_ACCENT,
        bg = WA_BG,
        card = WA_CARD,
        border = WA_BORDER,
        text = WA_TEXT,
        muted = WA_MUTED,
        darkBtn = WA_DARKBTN
    )
}

fun scaleFor(key: String): Float = when (key) {
    "l" -> 1.1f
    "m" -> 1.0f
    else -> 1.25f
}

@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "press")
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (pressed) 0.92f else 1f
        }
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = onClick
        )
}

@Composable
fun SendPhotoTheme(pal: Palette, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = pal.accent,
            onPrimary = pal.onAccent,
            secondary = pal.accent,
            onSecondary = pal.onAccent,
            background = pal.bg,
            onBackground = pal.text,
            surface = pal.card,
            onSurface = pal.text,
            surfaceVariant = pal.darkBtn,
            onSurfaceVariant = pal.muted,
            outline = pal.border
        ),
        content = content
    )
}

@Composable
fun StepCard(pal: Palette, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(8.dp, shape)
            .clip(shape)
            .background(pal.card)
            .border(1.dp, pal.border, shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun StepTitle(pal: Palette, scale: Float, num: String, title: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size((28 * scale).dp)
                .clip(CircleShape)
                .background(pal.accent),
            contentAlignment = Alignment.Center
        ) {
            Text(num, color = pal.onAccent, fontSize = (15 * scale).sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(title, color = pal.text, fontSize = (17 * scale).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun BigBtn(
    text: String,
    pal: Palette,
    scale: Float,
    modifier: Modifier = Modifier,
    fontSize: Int = 19,
    minHeight: Int = 64,
    green: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = (minHeight * scale).dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (green) pal.accent else pal.darkBtn,
            contentColor = if (green) pal.onAccent else pal.text,
            disabledContainerColor = if (green) pal.accent.copy(alpha = 0.4f) else pal.darkBtn.copy(alpha = 0.5f),
            disabledContentColor = if (green) pal.onAccent.copy(alpha = 0.6f) else pal.muted
        ),
        border = if (green) null else BorderStroke(1.dp, pal.border),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text,
            fontSize = (fontSize * scale).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = (fontSize * scale * 1.25f).sp
        )
    }
}

@Composable
fun HelpButton(pal: Palette, scale: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.size((46 * scale).dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = pal.darkBtn, contentColor = pal.accent),
        border = BorderStroke(1.dp, pal.border),
        contentPadding = PaddingValues(0.dp)
    ) {
        Text("؟", fontSize = (18 * scale).sp, fontWeight = FontWeight.Bold)
    }
}

// 1.3.3: زرار الإعدادات gear ظاهر دايمًا في الصفحة الرئيسية
@Composable
fun GearButton(pal: Palette, scale: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.size((46 * scale).dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = pal.darkBtn, contentColor = pal.accent),
        border = BorderStroke(1.dp, pal.border),
        contentPadding = PaddingValues(0.dp)
    ) {
        Text("⚙️", fontSize = (20 * scale).sp)
    }
}

@Composable
fun OptionGrid(
    pal: Palette,
    scale: Float,
    options: List<Pair<String, String>>,
    selected: String,
    columns: Int = 3,
    onPick: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in options.chunked(columns)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((key, label) in row) {
                    val sel = key == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) pal.accent else pal.darkBtn)
                            .border(1.dp, if (sel) pal.accent else pal.border, RoundedCornerShape(14.dp))
                            .pressable { onPick(key) }
                            .padding(horizontal = 4.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            color = if (sel) pal.onAccent else pal.text,
                            fontSize = (14 * scale).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                for (i in row.size until columns) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun ToggleRow(pal: Palette, scale: Float, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = pal.text, fontSize = (16 * scale).sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SectionTitle(pal: Palette, scale: Float, text: String) {
    Text(
        text,
        color = pal.accent,
        fontSize = (18 * scale).sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
    )
}

private val thumbCache = android.util.LruCache<String, android.graphics.Bitmap>(80)
// 1.7: نحمّل المصغرات ٣ في المرة بس عشان الشاشة ما تتلخبطش والتطبيق ما يتجمّدش
private val thumbSem = kotlinx.coroutines.sync.Semaphore(3)

@Composable
fun Thumb(
    ctx: Context,
    uri: Uri,
    pal: Palette,
    modifier: Modifier = Modifier,
    rot: Int = 0,
    onTap: (() -> Unit)? = null,
    onRemove: () -> Unit
) {
    val key = "t:" + uri.toString() + ":" + rot + ":260"
    var bmp by remember(uri, rot) { mutableStateOf(thumbCache.get(key)) }
    LaunchedEffect(uri, rot) {
        if (bmp == null) {
            val b = withContext(Dispatchers.IO) {
                thumbSem.withLock { loadPreviewBitmap(ctx, uri, 260, rot) }
            }
            if (b != null) thumbCache.put(key, b)
            bmp = b
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1B262D))
            .then(if (onTap != null) Modifier.pressable { onTap() } else Modifier)
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = "صورة — اضغطي لترتيبها أو تدويرها",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text("…", color = pal.muted, fontSize = 16.sp, modifier = Modifier.align(Alignment.Center))
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(Color(0xCC000000))
                .pressable { onRemove() },
            contentAlignment = Alignment.Center
        ) {
            Text("✕", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun RecipientButton(r: Recipient, pal: Palette, scale: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = ((if (r.emoji.isNotBlank()) r.emoji + " " else "") + r.name).trim()
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = (72 * scale).dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = pal.darkBtn, contentColor = pal.text),
        border = BorderStroke(1.dp, pal.border),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                label,
                color = pal.text,
                fontSize = (19 * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                targetLabel(r.target),
                color = pal.muted,
                fontSize = (13 * scale).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TutorialScreen(pal: Palette, scale: Float, onDone: () -> Unit) {
    var step by remember { mutableStateOf(0) }
    val cards = listOf(
        Triple("🖼️", "١", "في الخطوة ١ اضغطي «من الاستوديو» أو «صورة بالكاميرا»"),
        Triple("📷", "٢", "عايزة صورة كمان؟ اضغطي «صورة كمان» — ولإزالة صورة اضغطي ✕ عليها"),
        Triple("📄", "٣", "دوسي الزر الأخضر «اعمل PDF وابعتي على واتساب»"),
        Triple("👩", "٤", "اختاري اللي هتبعتي لها — واتساب يفتح على شاتها على طول")
    )
    val (emoji, num, text) = cards[step]
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("صور → PDF", fontSize = (30 * scale).sp, fontWeight = FontWeight.ExtraBold, color = pal.text)
        Spacer(Modifier.height(18.dp))
        StepCard(pal = pal) {
            Text(
                emoji,
                fontSize = (64 * scale).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
            Text(
                "الخطوة $num من ٤",
                color = pal.accent,
                fontSize = (16 * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text,
                color = pal.text,
                fontSize = (20 * scale).sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "وبعدين لو عايزة تغيّري أي حاجة: اضغطي طويل على العنوان «صور → PDF»",
            color = pal.muted,
            fontSize = (14 * scale).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (step > 0) {
                BigBtn(
                    "رجوع",
                    pal,
                    scale,
                    modifier = Modifier.weight(1f),
                    fontSize = 19,
                    minHeight = 64
                ) { step -= 1 }
            }
            BigBtn(
                if (step < cards.size - 1) "التالي" else "ابدأي ✓",
                pal,
                scale,
                modifier = Modifier.weight(1f),
                fontSize = 19,
                minHeight = 64,
                green = true
            ) {
                if (step < cards.size - 1) step += 1 else onDone()
            }
        }
    }
}

@Composable
fun HomeScreen(
    prefs: Prefs,
    pal: Palette,
    scale: Float,
    version: Int,
    photos: List<PhotoItem>,
    lastFromCamera: Boolean,
    statusNote: String,
    preparing: Boolean,
    pdfBuilding: Boolean = false,
    pdfDone: Int = 0,
    pdfTotal: Int = 0,
    recipientStep: Boolean,
    chosenRecipientId: String?,
    lastSentMsg: String?,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onRemovePhoto: (Int) -> Unit,
    onSendPress: () -> Unit,
    onPickRecipient: (Recipient) -> Unit,
    onSendToNumber: (String) -> Unit,
    onOpenWhatsApp: () -> Unit,
    onCancelRecipients: () -> Unit,
    onToggleChip: (Recipient) -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit,
    onOpenPre: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val recipients = remember(version) { prefs.recipients() }
    val usingPdf = prefs.sendAsPdf
    // 1.3.3: إرسال لأي رقم/شخص تاني (رقم مكتوب أو من جهات الاتصال) أو فتح واتساب واختيار أي شات من جواه
    var showOther by remember { mutableStateOf(false) }
    var otherNumber by remember { mutableStateOf("") }
    var otherError by remember { mutableStateOf("") }
    val otherContactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            val picked = readContactNameAndPhone(ctx, uri)
            if (picked != null && picked.second.isNotBlank()) {
                otherNumber = picked.second
                otherError = ""
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                "صور → PDF",
                fontSize = (24 * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                color = pal.text,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 52.dp)
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { onSettings() }) }
            )
            HelpButton(pal, scale, modifier = Modifier.align(Alignment.CenterEnd), onClick = onHelp)
            GearButton(pal, scale, modifier = Modifier.align(Alignment.CenterStart), onClick = onSettings)
        }
        Text(
            if (usingPdf) "اختاري الصور، ودوسي الزرار الأخضر — يطلع PDF يتبعت على واتساب على طول"
            else "اختاري الصور، ودوسي الزرار الأخضر — الصور تتبعت على واتساب على طول",
            color = pal.muted,
            fontSize = (14 * scale).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "طريقة الإرسال: ${shareModeLabel(prefs.shareMode)}",
            color = pal.muted,
            fontSize = (13 * scale).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        val defRec = remember(version) { prefs.recipientById(prefs.defaultRecipientId) }
        if (defRec != null && jidFor(defRec.target) != null) {
            Text(
                "⭐ ${defRec.name} أول واحد في شريط الأسماء — مش متحدد لوحده",
                color = pal.accent,
                fontSize = (13 * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        val sent = lastSentMsg
        if (sent != null) {
            StepCard(pal = pal) {
                Text(
                    "✅ $sent",
                    color = pal.text,
                    fontSize = (16 * scale).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Step 1: choose photos
        StepCard(pal = pal) {
            StepTitle(pal, scale, "١", "اختاري الصور")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BigBtn(
                    "🖼️ من الاستوديو",
                    pal,
                    scale,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    fontSize = 16,
                    minHeight = 62
                ) { onGallery() }
                BigBtn(
                    "📷 صورة بالكاميرا",
                    pal,
                    scale,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    fontSize = 16,
                    minHeight = 62
                ) { onCamera() }
            }
            if (photos.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val rows = photos.chunked(4)
                    for ((ri, row) in rows.withIndex()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for ((ci, item) in row.withIndex()) {
                                val idx = ri * 4 + ci
                                Thumb(
                                    ctx,
                                    item.uri,
                                    pal,
                                    modifier = Modifier.weight(1f),
                                    rot = item.rot,
                                    onTap = { onOpenPre() }
                                ) { onRemovePhoto(idx) }
                            }
                            for (i in row.size until 4) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (prefs.autoCamMore && lastFromCamera && photos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                BigBtn("📷 صورة كمان", pal, scale, fontSize = 19, minHeight = 62, green = true) { onCamera() }
            }
            if (photos.isEmpty()) {
                Text(
                    "لسه مفيش صور — اضغطي «من الاستوديو» أو «صورة بالكاميرا»",
                    color = pal.muted,
                    fontSize = (14 * scale).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp)
                )
            }
        }

        // Step 2: build + send
        if (photos.isNotEmpty()) {
            StepCard(pal = pal) {
                StepTitle(pal, scale, "٢", if (usingPdf) "ابعتيها PDF" else "ابعتيها صور")
                BigBtn(
                    if (usingPdf) "📄 اعمل PDF وابعتي على واتساب" else "🖼️ ابعتي الصور على واتساب",
                    pal,
                    scale,
                    fontSize = 19,
                    minHeight = 68,
                    green = true,
                    enabled = !preparing
                ) { onSendPress() }
                if (statusNote.isNotBlank()) {
                    Text(
                        statusNote,
                        color = pal.muted,
                        fontSize = (13 * scale).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
                // 1.7: تقدّم حقيقي لتجهيز الـ PDF في الخلفية (مش مستنيين رسالة تحميل)
                if (usingPdf && pdfBuilding) {
                    val ptxt = if (pdfTotal > 0) {
                        "بنجهّز الـ PDF… ${toArabicDigits(pdfDone.coerceIn(0, pdfTotal).toString())} من ${toArabicDigits(pdfTotal.toString())}"
                    } else "بنجهّز الـ PDF…"
                    Text(
                        ptxt,
                        color = pal.accent,
                        fontSize = (13 * scale).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                }
                if (!recipientStep && recipients.isNotEmpty()) {
                    Text(
                        "أو حددي اللي هتبعتي لها من الأول:",
                        color = pal.muted,
                        fontSize = (13 * scale).sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)
                    )
                    // 1.5: الأسماء بتنزل في صفوف متعددة — كل الاسم ظاهر بالكامل، ومفيش سحب أفقي يقطع آخر اسم
                    // ⭐ المميز أول واحد، وبعده آخر واحد اتبعتت له، وباقي الأسماء بترتيبها المحفوظ
                    val ordered = remember(version, prefs.defaultRecipientId, prefs.lastRecipientId) {
                        val def = prefs.defaultRecipientId
                        val last = prefs.lastRecipientId
                        recipients.sortedWith(compareBy<Recipient> { r ->
                            if (r.id == def) 0 else if (r.id == last) 1 else 2
                        })
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (r in ordered) {
                            val sel = r.id == chosenRecipientId
                            val star = if (r.id == prefs.defaultRecipientId) "⭐ " else ""
                            val label = star + ((if (r.emoji.isNotBlank()) r.emoji + " " else "") + r.name).trim()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) pal.accent else pal.darkBtn)
                                    .border(1.dp, if (sel) pal.accent else pal.border, RoundedCornerShape(50))
                                    .pressable { onToggleChip(r) }
                                    .padding(horizontal = 16.dp, vertical = 11.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (sel) pal.onAccent else pal.text,
                                    fontSize = (15 * scale).sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                // 1.3.3: إرسال لأي رقم/شخص تاني غير المحفوظين
                TextButton(
                    onClick = { otherError = ""; showOther = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    Text("✍️ رقم/شخص تاني", color = pal.accent, fontSize = (15 * scale).sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Step 3: pick recipient (after PDF is ready)
        if (recipientStep) {
            StepCard(pal = pal) {
                StepTitle(pal, scale, "٣", "ابعتي لمين؟")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in recipients) {
                        RecipientButton(r, pal, scale) { onPickRecipient(r) }
                    }
                    if (recipients.isEmpty()) {
                        Text(
                            "مفيش أرقام محفوظة — اكتبي رقم أو افتحي واتساب واختاري الشخص من جواه",
                            color = pal.muted,
                            fontSize = (13 * scale).sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    BigBtn(
                        "✍️ رقم/شخص تاني",
                        pal,
                        scale,
                        fontSize = 18,
                        minHeight = 62
                    ) {
                        otherError = ""
                        showOther = true
                    }
                    BigBtn(
                        "💬 فتح واتساب",
                        pal,
                        scale,
                        fontSize = 18,
                        minHeight = 62
                    ) { onOpenWhatsApp() }
                    TextButton(onClick = onCancelRecipients, modifier = Modifier.fillMaxWidth()) {
                        Text("رجوع", color = pal.muted, fontSize = (16 * scale).sp)
                    }
                }
            }
        }

        if (showOther) {
            val cc = prefs.defaultCc
            AlertDialog(
                onDismissRequest = { showOther = false },
                title = { Text("ابعتي لرقم تاني", color = pal.text, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "اكتبي الرقم — كود البلد الافتراضي +$cc، أو اختاري من جهات الاتصال",
                            color = pal.muted,
                            fontSize = (13 * scale).sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = otherNumber,
                            onValueChange = { otherNumber = it; otherError = "" },
                            label = { Text("الرقم — مثال ${exampleNumber(cc)}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (otherError.isNotBlank()) {
                            Text(
                                otherError,
                                color = pal.accent,
                                fontSize = (13 * scale).sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        TextButton(
                            onClick = { otherContactPicker.launch(null) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("📇 اختار من جهات الاتصال", color = pal.accent, fontSize = (15 * scale).sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val r = recipientForNumber(otherNumber, cc)
                        if (r == null) {
                            otherError = "الرقم مش كامل — اكتبيه بكود البلد أو زوّدي الأرقام"
                        } else {
                            val typed = otherNumber
                            showOther = false
                            otherNumber = ""
                            otherError = ""
                            onSendToNumber(typed)
                        }
                    }) {
                        Text("ابعتي على واتساب", color = pal.accent, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showOther = false }) {
                        Text("إلغاء", color = pal.muted)
                    }
                }
            )
        }

        Text(
            "الملف بيتعمل على تليفونك — مفيش حاجة بتتبعت على النت",
            color = pal.muted,
            fontSize = (13 * scale).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
        )
    }
}

@Composable
private fun EditThumb(
    ctx: Context,
    item: PhotoItem,
    number: String,
    pal: Palette,
    modifier: Modifier = Modifier,
    filter: String = FILTER_NONE,
    onRemove: () -> Unit,
    onRotate: () -> Unit
) {
    val key = "e:" + item.uri.toString() + ":" + item.rot + ":" + filter + ":200"
    var bmp by remember(item.uri, item.rot, filter) { mutableStateOf(thumbCache.get(key)) }
    LaunchedEffect(item.uri, item.rot, filter) {
        if (bmp == null) {
            val b = withContext(Dispatchers.IO) {
                // 1.5: المعاينة الحية بتوريك نتيجة فلتر النص على طول
                thumbSem.withLock {
                    var loaded = loadPreviewBitmap(ctx, item.uri, 200, item.rot)
                    if (loaded != null && filter != FILTER_NONE) loaded = applyPageFilter(loaded, filter)
                    loaded
                }
            }
            if (b != null) thumbCache.put(key, b)
            bmp = b
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1B262D))
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = "صورة",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text("…", color = pal.muted, fontSize = 16.sp, modifier = Modifier.align(Alignment.Center))
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(pal.accent),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = pal.onAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(Color(0xCC000000))
                .pressable { onRemove() },
            contentAlignment = Alignment.Center
        ) {
            Text("✕", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0xCC000000))
                .pressable { onRotate() },
            contentAlignment = Alignment.Center
        ) {
            Text("🔄", fontSize = 14.sp)
        }
    }
}

/**
 * 1.4: شاشة اختيارية «قبل الإرسال» — ترتيب الصور بالسحب، تدوير، حذف، إضافة،
 * وحجم الملف قبل الإرسال مع زر «أصغر حجماً». مش في وش الصفحة الرئيسية.
 */
@Composable
fun PreSendScreen(
    prefs: Prefs,
    pal: Palette,
    scale: Float,
    photos: List<PhotoItem>,
    smallPdf: Boolean,
    pageFilter: String,
    onPickFilter: (String) -> Unit,
    pdfSize: Long?,
    pdfBuilding: Boolean,
    onBack: () -> Unit,
    onRotate: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onToggleSmall: () -> Unit,
    onHelp: () -> Unit
) {
    val ctx = LocalContext.current
    var dragIndex by remember { mutableStateOf(-1) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val centers = remember { mutableStateMapOf<Int, Offset>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("رجوع", color = pal.accent, fontSize = (16 * scale).sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "قبل الإرسال",
                color = pal.text,
                fontSize = (24 * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            HelpButton(pal, scale, onClick = onHelp)
        }

        StepCard(pal = pal) {
            StepTitle(pal, scale, "١", "ترتيب الصور (${toArabicDigits(photos.size.toString())})")
            Text(
                "اضغطي مطوّل على الصورة وحرّكيها لترتيبها • 🔄 لتدويرها • ✕ لحذفها",
                color = pal.muted,
                fontSize = (13 * scale).sp
            )
            Spacer(Modifier.height(8.dp))
            val rows = photos.chunked(3)
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((ri, row) in rows.withIndex()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for ((ci, item) in row.withIndex()) {
                            val idx = ri * 3 + ci
                            val dragging = dragIndex == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .zIndex(if (dragging) 3f else 0f)
                                    .onGloballyPositioned { coords ->
                                        centers[idx] = coords.boundsInRoot().center
                                    }
                                    .then(
                                        if (dragging) Modifier.graphicsLayer {
                                            translationX = dragOffset.x
                                            translationY = dragOffset.y
                                            scaleX = 1.06f
                                            scaleY = 1.06f
                                            alpha = 0.9f
                                        } else Modifier
                                    )
                                    .pointerInput(idx, photos.size) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                dragIndex = idx
                                                dragOffset = Offset.Zero
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffset += amount
                                            },
                                            onDragEnd = {
                                                val from = dragIndex
                                                val base = centers[from]
                                                if (from >= 0 && base != null) {
                                                    val drop = base + dragOffset
                                                    var best = from
                                                    var bestD = Float.MAX_VALUE
                                                    for ((i, c) in centers) {
                                                        if (i !in photos.indices) continue
                                                        val dx = c.x - drop.x
                                                        val dy = c.y - drop.y
                                                        val d = dx * dx + dy * dy
                                                        if (d < bestD) {
                                                            bestD = d
                                                            best = i
                                                        }
                                                    }
                                                    if (best != from) onMove(from, best)
                                                }
                                                dragIndex = -1
                                                dragOffset = Offset.Zero
                                            },
                                            onDragCancel = {
                                                dragIndex = -1
                                                dragOffset = Offset.Zero
                                            }
                                        )
                                    }
                            ) {
                                EditThumb(
                                    ctx = ctx,
                                    item = item,
                                    number = toArabicDigits((idx + 1).toString()),
                                    pal = pal,
                                    modifier = Modifier.fillMaxSize(),
                                    filter = pageFilter,
                                    onRemove = { onRemove(idx) },
                                    onRotate = { onRotate(idx) }
                                )
                            }
                        }
                        for (i in row.size until 3) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            if (photos.isEmpty()) {
                Text(
                    "مفيش صور — ضيفي من الاستوديو أو الكاميرا",
                    color = pal.muted,
                    fontSize = (14 * scale).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BigBtn(
                    "🖼️ ضيف من الاستوديو",
                    pal, scale,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    fontSize = 15, minHeight = 56
                ) { onGallery() }
                BigBtn(
                    "📷 صورة كاميرا",
                    pal, scale,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    fontSize = 15, minHeight = 56
                ) { onCamera() }
            }
        }

        // 1.5: فلتر النص — اختياري، «بدون» افتراضيًا، والمعاينة فوق بتتغير على طول
        StepCard(pal = pal) {
            StepTitle(pal, scale, "٢", "فلتر النص (اختياري)")
            Text(
                "لصور الورق: «مستند» للنص المطبوع، «خط يد» للكتابة بالقلم، «تلقائي» يختار الأنسب. الأصل مش بيتغيّر.",
                color = pal.muted,
                fontSize = (13 * scale).sp
            )
            Spacer(Modifier.height(8.dp))
            val filters = listOf(FILTER_NONE, FILTER_DOC, FILTER_HAND, FILTER_AUTO)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (f in filters) {
                    val sel = pageFilter == f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) pal.accent else pal.darkBtn)
                            .border(1.dp, if (sel) pal.accent else pal.border, RoundedCornerShape(50))
                            .pressable { onPickFilter(f) }
                            .padding(horizontal = 4.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            filterLabel(f),
                            color = if (sel) pal.onAccent else pal.text,
                            fontSize = (14 * scale).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            if (pageFilter != FILTER_NONE) {
                Text(
                    "الفلتر شغّال: المعاينة فوق والـ PDF الجاي بالفلاتر. الصور في الخطوة ١ فوق بتوريك النتيجة.",
                    color = pal.accent,
                    fontSize = (13 * scale).sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        StepCard(pal = pal) {
            StepTitle(pal, scale, "٣", "حجم الملف")
            val count = toArabicDigits(photos.size.toString())
            val sizeText = when {
                !prefs.sendAsPdf -> "$count صور — هتتبعت صور عادية"
                pdfBuilding -> "بنجهّز الـ PDF…"
                pdfSize != null && pdfSize > 0 -> "$count صور • ${formatSizeArabic(pdfSize)}"
                else -> "$count صور"
            }
            Text(
                sizeText,
                color = pal.text,
                fontSize = (19 * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            if (prefs.sendAsPdf) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "صفحة PDF: ${pageSizeLabel(prefs.pageSize)}",
                    color = pal.muted,
                    fontSize = (13 * scale).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                if (!smallPdf) {
                    BigBtn(
                        "أصغر حجماً — جودة أقل وحجم أقل",
                        pal, scale,
                        fontSize = 16, minHeight = 54
                    ) { if (!pdfBuilding) onToggleSmall() }
                } else {
                    Text(
                        "الوضع الحالي: أصغر حجماً ✓",
                        color = pal.accent,
                        fontSize = (14 * scale).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    )
                    BigBtn(
                        "رجّع الجودة العادية",
                        pal, scale,
                        fontSize = 16, minHeight = 54
                    ) { if (!pdfBuilding) onToggleSmall() }
                }
            }
        }

        BigBtn("تم ✓", pal, scale, fontSize = 19, minHeight = 64, green = true) { onBack() }
        Text(
            "الـ PDF جاهز — ارجعي للصفحة الرئيسية ودوسي الزرار الأخضر للإرسال",
            color = pal.muted,
            fontSize = (13 * scale).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun PinGate(prefs: Prefs, pal: Palette, scale: Float, onOk: () -> Unit, onBack: () -> Unit) {
    var entry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🔒 الإعدادات", color = pal.text, fontSize = (27 * scale).sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text("اكتب كود الحماية", color = pal.muted, fontSize = (16 * scale).sp)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = entry,
            onValueChange = { v ->
                if (v.length <= 4 && v.all { it.isDigit() }) {
                    entry = v
                    error = false
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(fontSize = (24 * scale).sp, textAlign = TextAlign.Center, color = pal.text)
        )
        if (error) {
            Text(
                "الكود غلط، جرّب تاني",
                color = Color(0xFFFF6B6B),
                fontSize = (15 * scale).sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        BigBtn("دخول", pal, scale, fontSize = 21, minHeight = 64, green = true) {
            if (entry == prefs.pin) onOk() else error = true
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack) {
            Text("رجوع", color = pal.muted, fontSize = (16 * scale).sp)
        }
    }
}

@Composable
fun SettingsScreen(
    prefs: Prefs,
    pal: Palette,
    scale: Float,
    version: Int,
    onBack: () -> Unit,
    onRepeatTutorial: () -> Unit,
    onDemo: () -> Unit,
    onChange: () -> Unit,
    onHelp: () -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showForm by remember { mutableStateOf(false) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var nameField by remember { mutableStateOf("") }
    var targetField by remember { mutableStateOf("") }
    var emojiField by remember { mutableStateOf("") }
    var showExport by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var pinField by remember { mutableStateOf(prefs.pin) }
    var ccField by remember { mutableStateOf(prefs.defaultCc) }
    var captionField by remember { mutableStateOf(prefs.caption) }
    val recipients = remember(version) { prefs.recipients() }

    if (showQuickAdd) {
        QuickAddPersonScreen(prefs, pal, scale, onBack = { showQuickAdd = false }, onChanged = onChange)
        return
    }

    val pinWidget: (Class<*>, String?) -> Unit = { cls, recipientId ->
        val mgr = ctx.getSystemService(Context.APPWIDGET_SERVICE) as AppWidgetManager
        if (mgr.isRequestPinAppWidgetSupported) {
            var callback: PendingIntent? = null
            if (recipientId != null) {
                prefs.setPendingPin(recipientId)
                val cbIntent = Intent(ctx, PinRecipientReceiver::class.java).apply {
                    action = "com.ashraf.sendphoto.PIN_RECIPIENT_$recipientId"
                    putExtra("pin_recipient", recipientId)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                callback = PendingIntent.getBroadcast(
                    ctx,
                    9000 + recipientId.hashCode(),
                    cbIntent,
                    flags
                )
            }
            mgr.requestPinAppWidget(ComponentName(ctx, cls), null, callback)
            Toast.makeText(ctx, "اختار مكان الويدجت على الشاشة الرئيسية", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(ctx, "ضيف الويدجت من قائمة الويدجتس في الشاشة الرئيسية", Toast.LENGTH_LONG).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("رجوع", color = pal.accent, fontSize = (16 * scale).sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "الإعدادات",
                color = pal.text,
                fontSize = (24 * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            HelpButton(pal, scale, onClick = onHelp)
        }

        // Recipients
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "الأسماء اللي بتبعتي لها")
            if (recipients.isEmpty()) {
                Text(
                    "لسه مفيش أسماء — اضغطي «إضافة اسم» وحطّي أي اسم تحبيه ورقم (كود البلد الافتراضي +20)",
                    color = pal.muted,
                    fontSize = (13 * scale).sp,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            for (r in recipients) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            ((if (r.emoji.isNotBlank()) r.emoji + " " else "") + r.name).trim(),
                            color = pal.text,
                            fontSize = (17 * scale).sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            editingId = r.id
                            nameField = r.name
                            targetField = r.target
                            emojiField = r.emoji
                            ccField = r.cc
                            showForm = true
                        }) {
                            Text("تعديل", color = pal.accent, fontSize = (13 * scale).sp)
                        }
                        TextButton(onClick = {
                            val left = prefs.recipients().filter { it.id != r.id }
                            prefs.saveRecipients(left)
                            if (prefs.defaultRecipientId == r.id) prefs.defaultRecipientId = null
                            if (prefs.lastRecipientId == r.id) prefs.lastRecipientId = null
                            PhotoWidgetProvider.updateAll(ctx)
                            RecipientWidgetProvider.updateAll(ctx)
                            MiniWidgetProvider.updateAll(ctx)
                            GalleryWidgetProvider.updateAll(ctx)
                            MiniRecipientWidgetProvider.updateAll(ctx)
                            Shortcuts.update(ctx)
                            onChange()
                        }) {
                            Text("حذف", color = Color(0xFFFF6B6B), fontSize = (13 * scale).sp)
                        }
                    }
                    Text(targetLabel(r.target), color = pal.muted, fontSize = (13 * scale).sp)
                    if (jidFor(r.target) == null) {
                        Text(
                            missingPhoneMessage(r),
                            color = Color(0xFFFF6B6B),
                            fontSize = (13 * scale).sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { pinWidget(RecipientWidgetProvider::class.java, r.id) }) {
                            Text("🧩 ويدجت ٢×١ لـ ${r.name}", color = pal.accent, fontSize = (13 * scale).sp)
                        }
                        TextButton(onClick = { pinWidget(MiniRecipientWidgetProvider::class.java, r.id) }) {
                            Text("📷 ١×١", color = pal.accent, fontSize = (13 * scale).sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            BigBtn("➕ ضيف شخص", pal, scale, fontSize = 16, minHeight = 52) {
                showQuickAdd = true
            }
            if (showForm) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (editingId != null) "تعديل الاسم" else "اسم جديد",
                        color = pal.text,
                        fontSize = (16 * scale).sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { nameField = it },
                        label = { Text("الاسم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CountrySelector("كود البلد بتاع الرقم ده", ccField, pal, scale) { ccField = it }
                    OutlinedTextField(
                        value = targetField,
                        onValueChange = { targetField = it },
                        label = { Text("الرقم — مثال ${exampleNumber(ccField)}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emojiField,
                        onValueChange = { emojiField = it },
                        label = { Text("رمز تعبيري (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val name = nameField.trim()
                                if (name.isEmpty()) {
                                    Toast.makeText(ctx, "اكتب الاسم الأول", Toast.LENGTH_SHORT).show()
                                } else {
                                    val normalized = normalizeForCountry(targetField, ccField)
                                    if (normalized.length < 8 || normalized.length > 15) {
                                        Toast.makeText(ctx, "ضيف رقم صحيح — مثال ${exampleNumber(ccField)}", Toast.LENGTH_LONG).show()
                                    } else {
                                        val savedTarget = "+" + normalized
                                        val current = prefs.recipients().toMutableList()
                                        val edId = editingId
                                        if (edId != null) {
                                            val idx = current.indexOfFirst { it.id == edId }
                                            if (idx >= 0) {
                                                current[idx] = current[idx].copy(
                                                    name = name,
                                                    target = savedTarget,
                                                    emoji = emojiField.trim(),
                                                    cc = ccField
                                                )
                                            }
                                        } else {
                                            current.add(
                                                Recipient(
                                                    "r" + System.currentTimeMillis(),
                                                    name,
                                                    savedTarget,
                                                    emojiField.trim(),
                                                    ccField
                                                )
                                            )
                                        }
                                        prefs.saveRecipients(current)
                                        PhotoWidgetProvider.updateAll(ctx)
                                        RecipientWidgetProvider.updateAll(ctx)
                                        MiniWidgetProvider.updateAll(ctx)
                                        GalleryWidgetProvider.updateAll(ctx)
                                        MiniRecipientWidgetProvider.updateAll(ctx)
                                        Shortcuts.update(ctx)
                                        showForm = false
                                        editingId = null
                                        onChange()
                                        Toast.makeText(ctx, "اتحفظ ✓", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = pal.onAccent)
                        ) {
                            Text("حفظ", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { showForm = false; editingId = null },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = pal.darkBtn, contentColor = pal.text)
                        ) {
                            Text("إلغاء")
                        }
                    }
                }
            }
        }

        // 1.2: default country code for new recipients
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "كود البلد الافتراضي للجديد")
            Text(
                "افتراضيًا مصر +20 — غيّريه لو أغلب اللي بتبعتي لهم في بلد تاني. وكل اسم محفوظ بكود بلده لوحده.",
                color = pal.muted,
                fontSize = (13 * scale).sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            CountrySelector("كود البلد", prefs.defaultCc, pal, scale) { code ->
                prefs.defaultCc = code
                onChange()
            }
        }

        // 1.2: default recipient «ابعتي دايمًا لـ» + remember last recipient
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "⭐ الاسم المميز (أول واحد في الشريط)")
            Text(
                "الاسم ده بيظهر أول واحد في شريط الأسماء — ومش بيتحدد لوحده. تقدري تدوسي عليه قبل الإرسال، ولو ما اخترتيش حد الزر الأخضر يفتح واتساب وتختاري من جواه.",
                color = pal.muted,
                fontSize = (13 * scale).sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            val valid = recipients.filter { jidFor(it.target) != null }
            val opts = ArrayList<Pair<String?, String>>()
            opts.add(Pair<String?, String>(null, "مش محدد (آخر واحد يظهر الأول)"))
            for (r in valid) {
                opts.add(r.id to ((if (r.emoji.isNotBlank()) r.emoji + " " else "") + r.name).trim())
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((id, label) in opts) {
                    val sel = prefs.defaultRecipientId == id
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) pal.accent else pal.darkBtn)
                            .border(1.dp, if (sel) pal.accent else pal.border, RoundedCornerShape(12.dp))
                            .pressable {
                                prefs.defaultRecipientId = id
                                onChange()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            label,
                            color = if (sel) pal.onAccent else pal.text,
                            fontSize = (15 * scale).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Share mode
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "طريقة الإرسال")
            Text(
                "«واتساب مباشرة» يفتح شات الشخص على طول — أقل ضغطات، والقايمة ما تفتحش إلا لو اخترتيها",
                color = pal.muted,
                fontSize = (13 * scale).sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            OptionGrid(
                pal, scale,
                options = listOf(
                    "direct" to "واتساب مباشرة",
                    "chooser" to "قايمة المشاركة",
                    "ask" to "اسألني كل مرة"
                ),
                selected = prefs.shareMode,
                columns = 3
            ) { key -> prefs.shareMode = key; onChange() }
        }

        // 1.4: الرسالة الافتراضية مع الصور (إعدادات فقط — تتكتب لوحدها لو مكتوبة)
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "رسالة مع الصور")
            Text(
                "تكتبيها مرة واحدة — تتكتب لوحدها مع الملف في واتساب. مثال: صور الحاجة",
                color = pal.muted,
                fontSize = (13 * scale).sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            OutlinedTextField(
                value = captionField,
                onValueChange = { v ->
                    captionField = v.take(120)
                    prefs.caption = captionField
                    onChange()
                },
                label = { Text("الرسالة (اختياري)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            ToggleRow(pal, scale, "تتكتب تلقائيًا مع الصور", prefs.captionAuto) { prefs.captionAuto = it; onChange() }
            Text(
                "مقفولة = مش هتتبعت، والرسالة تفضل محفوظة",
                color = pal.muted,
                fontSize = (12 * scale).sp
            )
        }

        // Format + quality
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "شكل الإرسال")
            OptionGrid(
                pal, scale,
                options = listOf("pdf" to "📄 ملف PDF", "img" to "🖼 صور عادية"),
                selected = if (prefs.sendAsPdf) "pdf" else "img",
                columns = 2
            ) { key -> prefs.sendAsPdf = (key == "pdf"); onChange() }

            SectionTitle(pal, scale, "دقة الصور")
            OptionGrid(
                pal, scale,
                options = listOf(
                    "3100" to "أعلى دقة 3100",
                    "2500" to "متوسطة 2500",
                    "1000" to "أصغر 1000"
                ),
                selected = prefs.maxDim.toString(),
                columns = 3
            ) { key -> prefs.maxDim = key.toIntOrNull() ?: 3100; onChange() }
            Text(
                "الأعلى = أوضح حاجة لما تكبّري الصورة في الـ PDF",
                color = pal.muted,
                fontSize = (12 * scale).sp,
                modifier = Modifier.padding(top = 4.dp)
            )

            SectionTitle(pal, scale, "جودة ضغط الصورة (JPEG)")
            OptionGrid(
                pal, scale,
                options = listOf("95" to "عالية 95", "88" to "متوسطة 88", "80" to "أقل حجم 80"),
                selected = prefs.jpegQuality.toString(),
                columns = 3
            ) { key -> prefs.jpegQuality = key.toIntOrNull() ?: 95; onChange() }

            SectionTitle(pal, scale, "حجم صفحة PDF")
            OptionGrid(
                pal, scale,
                options = listOf("auto" to "على قد الصورة", "a4" to "A4", "letter" to "Letter", "a5" to "A5"),
                selected = prefs.pageSize,
                columns = 2
            ) { key -> prefs.pageSize = key; onChange() }
            Text(
                "«على قد الصورة» = كل صفحة بمقاس صورتها بالظبط — مفيش فراغ أبيض، والصورة كاملة",
                color = pal.muted,
                fontSize = (12 * scale).sp,
                modifier = Modifier.padding(top = 4.dp)
            )

            SectionTitle(pal, scale, "هامش الصفحة (في A4/Letter/A5)")
            OptionGrid(
                pal, scale,
                options = listOf("8" to "خفيف 8", "24" to "متوسط 24", "48" to "كبير 48", "0" to "بدون"),
                selected = prefs.margin.toString(),
                columns = 4
            ) { key -> prefs.margin = key.toIntOrNull() ?: 8; onChange() }

            SectionTitle(pal, scale, "اسم الملف")
            OutlinedTextField(
                value = prefs.namePrefix,
                onValueChange = { v ->
                    prefs.namePrefix = v.take(24)
                    onChange()
                },
                label = { Text("البداية قبل التاريخ (صور-)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val prefixPreview = prefs.namePrefix.trim().ifEmpty { "صور" }
            Text(
                "مثال: $prefixPreview-2026-12-18-0810.pdf",
                color = pal.muted,
                fontSize = (13 * scale).sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // Look
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "لون الأزرار")
            OptionGrid(
                pal, scale,
                options = listOf(
                    "green" to "أخضر",
                    "blue" to "أزرق",
                    "purple" to "بنفسجي",
                    "orange" to "برتقالي",
                    "pink" to "وردي"
                ),
                selected = prefs.theme,
                columns = 3
            ) { key -> prefs.theme = key; onChange() }

            SectionTitle(pal, scale, "حجم الخط")
            OptionGrid(
                pal, scale,
                options = listOf("xl" to "كبير جدًا", "l" to "كبير", "m" to "عادي"),
                selected = prefs.fontScale,
                columns = 3
            ) { key -> prefs.fontScale = key; onChange() }
        }

        // 1.2: smart image processing + PDF compression + crop + fast camera
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "الصور وملف PDF")
            ToggleRow(pal, scale, "تحسين الصور تلقائيًا (أوضح وأنقى)", prefs.enhance) { prefs.enhance = it; onChange() }
            Text("يوازن الإضاءة والألوان ويخلي الورق أبيض — لطيف مش مبالغ", color = pal.muted, fontSize = (13 * scale).sp)
            Spacer(Modifier.height(4.dp))
            ToggleRow(pal, scale, "ضغط تلقائي (ملف أخف مع الحفاظ على الوضوح)", prefs.pdfCompress) { prefs.pdfCompress = it; onChange() }
            Text("يقلل حجم الـ PDF لو الصورة تقيلة، وبيقف عند حد أدنى للجودة — الورق الواضح يفضل واضح", color = pal.muted, fontSize = (13 * scale).sp)
            Spacer(Modifier.height(4.dp))
            ToggleRow(pal, scale, "شيل الحواف السودة من الصور", prefs.trimEdges) { prefs.trimEdges = it; onChange() }
            Text("لو الصورة فيها حافة سودة أو فاضية من الكاميرا بتتشال لوحدها", color = pal.muted, fontSize = (13 * scale).sp)
            Spacer(Modifier.height(4.dp))
            ToggleRow(pal, scale, "قص الصورة لملء الإطار 🖼", prefs.cropFill) { prefs.cropFill = it; onChange() }
            Text("مقفول افتراضيًا — الصورة بتبان كاملة. لو فتحتيه بتتقص عشان تملا الإطار", color = pal.muted, fontSize = (13 * scale).sp)
            Spacer(Modifier.height(4.dp))
            ToggleRow(pal, scale, "كاميرا سريعة جوه التطبيق 📷", prefs.useFastCamera) { prefs.useFastCamera = it; onChange() }
            Text("الكاميرا تفتح في نفس الشاشة وترجعي على طول — لو مقفولة بتفتح كاميرا الموبايل", color = pal.muted, fontSize = (13 * scale).sp)
        }

        // Feedback & camera
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "الصوت والاهتزاز")
            ToggleRow(pal, scale, "اهتزاز عند الضغط", prefs.vibrate) { prefs.vibrate = it; onChange() }
            ToggleRow(pal, scale, "صوت خفيف عند الضغط", prefs.sound) { prefs.sound = it; onChange() }

            SectionTitle(pal, scale, "الكاميرا والاستوديو")
            Text("أقصى عدد صور من الاستوديو في المرة", color = pal.muted, fontSize = (13 * scale).sp)
            OptionGrid(
                pal, scale,
                options = listOf("10" to "10", "20" to "20", "30" to "30", "50" to "50"),
                selected = prefs.galleryMax.toString(),
                columns = 4
            ) { key -> prefs.galleryMax = key.toIntOrNull() ?: 10; onChange() }
            Spacer(Modifier.height(4.dp))
            ToggleRow(pal, scale, "زرار «صورة كمان» بعد الكاميرا", prefs.autoCamMore) { prefs.autoCamMore = it; onChange() }
            ToggleRow(pal, scale, "الشاشة تفضل مفتوحة", prefs.keepScreenOn) { prefs.keepScreenOn = it; onChange() }
        }

        // Tutorial & demo
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "الشرح")
            ToggleRow(pal, scale, "علّمي الشرح أول ما التطبيق يفتح", prefs.tutorialOn) {
                prefs.tutorialOn = it
                onChange()
            }
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigBtn(
                    "🔁 إعادة الشرح",
                    pal, scale,
                    modifier = Modifier.weight(1f),
                    fontSize = 15, minHeight = 52
                ) { onRepeatTutorial() }
                BigBtn(
                    "🧪 جرّب مع نفسك",
                    pal, scale,
                    modifier = Modifier.weight(1f),
                    fontSize = 15, minHeight = 52
                ) { onDemo() }
            }
        }

        // Widgets
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "الويدجتس")
            Text(
                "الويدجت ٢×١ فيه كاميرا واستوديو بنفس الحجم، وويدجت كل شخص نفس المقاس بالظبط — تقدر تضيفي ويدجت لكل شخص تحبيه. والويدجت الصغير ١×١ فيه زرار واحد كبير — كاميرا أو استوديو — عشان ما تتلغبطيش.",
                color = pal.muted,
                fontSize = (13 * scale).sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigBtn("🧩 ويدجت ٢×١ «ابعتي صورة»", pal, scale, fontSize = 16, minHeight = 56) {
                    pinWidget(PhotoWidgetProvider::class.java, null)
                }
                BigBtn("➕ ويدجت ضيف شخص", pal, scale, fontSize = 16, minHeight = 56) {
                    pinWidget(AddPersonWidgetProvider::class.java, null)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BigBtn(
                        "📷 ١×١ كاميرا",
                        pal, scale,
                        modifier = Modifier.weight(1f),
                        fontSize = 15, minHeight = 56
                    ) { pinWidget(MiniWidgetProvider::class.java, null) }
                    BigBtn(
                        "🖼 ١×١ استوديو",
                        pal, scale,
                        modifier = Modifier.weight(1f),
                        fontSize = 15, minHeight = 56
                    ) { pinWidget(GalleryWidgetProvider::class.java, null) }
                }
            }
        }

        // Backup
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "النسخة الاحتياطية")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigBtn("📋 نسخ الأسماء كنص", pal, scale, modifier = Modifier.weight(1f), fontSize = 14, minHeight = 52) {
                    showExport = true
                }
                BigBtn("📥 استرجاع من نص", pal, scale, modifier = Modifier.weight(1f), fontSize = 14, minHeight = 52) {
                    showImport = true
                }
            }
        }

        // PIN
        StepCard(pal = pal) {
            SectionTitle(pal, scale, "كود حماية الإعدادات")
            ToggleRow(pal, scale, "تفعيل الكود", prefs.pinEnabled) { prefs.pinEnabled = it; onChange() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = pinField,
                    onValueChange = { v -> if (v.length <= 4 && v.all { it.isDigit() }) pinField = v },
                    label = { Text("٤ أرقام") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (pinField.length == 4) {
                            prefs.pin = pinField
                            onChange()
                            Toast.makeText(ctx, "اتحفظ الكود ✓", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(ctx, "الكود ٤ أرقام", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = pal.onAccent)
                ) {
                    Text("حفظ", fontWeight = FontWeight.Bold)
                }
            }
        }

        Text(
            "ابعتي صورة — النسخة 1.5",
            color = pal.muted,
            fontSize = (13 * scale).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )
    }

    if (showExport) {
        val text = exportRecipientsText(prefs.recipients())
        AlertDialog(
            onDismissRequest = { showExport = false },
            title = { Text("نسخة احتياطية", color = pal.text) },
            text = {
                Column {
                    Text("انسخ النص ده واحتفظ بيه:", color = pal.text, fontSize = (15 * scale).sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        textStyle = TextStyle(fontSize = 13.sp, color = pal.text)
                    )
                    Spacer(Modifier.height(8.dp))
                    BigBtn("📋 انسخ النص", pal, scale, fontSize = 15, minHeight = 50, green = true) {
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(ctx, "اتنسخ ✓", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExport = false }) { Text("تمام", color = pal.accent) }
            }
        )
    }

    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("استرجاع الأسماء", color = pal.text) },
            text = {
                Column {
                    Text("الصق النص اللي نسخته قبل كده:", color = pal.text, fontSize = (15 * scale).sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp),
                        textStyle = TextStyle(fontSize = 13.sp, color = pal.text)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = parseRecipientsText(importText)
                    if (parsed.isNotEmpty()) {
                        prefs.saveRecipients(parsed)
                        PhotoWidgetProvider.updateAll(ctx)
                        RecipientWidgetProvider.updateAll(ctx)
                        MiniWidgetProvider.updateAll(ctx)
                        GalleryWidgetProvider.updateAll(ctx)
                        MiniRecipientWidgetProvider.updateAll(ctx)
                        Shortcuts.update(ctx)
                        importText = ""
                        showImport = false
                        onChange()
                        Toast.makeText(ctx, "اترجع ${parsed.size} أسماء ✓", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(ctx, "النص مش فيه أسماء", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("استرجاع", color = pal.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showImport = false }) { Text("إلغاء", color = pal.muted) }
            }
        )
    }
}

private fun readContactNameAndPhone(ctx: Context, uri: Uri): Pair<String, String>? {
    var name = ""
    var number = ""
    try {
        ctx.contentResolver.query(
            uri,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.HAS_PHONE_NUMBER),
            null, null, null
        )?.use { c ->
            if (c.moveToFirst()) {
                name = c.getString(0) ?: ""
                val has = if (c.columnCount > 1) c.getInt(1) else 0
                if (has > 0) {
                    val contactId = uri.lastPathSegment ?: ""
                    ctx.contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        ContactsContract.CommonDataKinds.Phone.CONTACT_ID + "=?",
                        arrayOf(contactId),
                        null
                    )?.use { pc ->
                        if (pc.moveToFirst()) number = pc.getString(0) ?: ""
                    }
                }
            }
        }
    } catch (_: Exception) {
    }
    if (name.isBlank() && number.isBlank()) return null
    return name to number
}

@Composable
fun QuickAddPersonScreen(
    prefs: Prefs,
    pal: Palette,
    scale: Float,
    onBack: () -> Unit,
    onChanged: () -> Unit
) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var savedId by remember { mutableStateOf<String?>(null) }
    var numberFocused by remember { mutableStateOf(false) }
    var fromContacts by remember { mutableStateOf(false) }
    val cc = prefs.defaultCc

    val refreshWidgets: () -> Unit = {
        PhotoWidgetProvider.updateAll(ctx)
        RecipientWidgetProvider.updateAll(ctx)
        MiniWidgetProvider.updateAll(ctx)
        GalleryWidgetProvider.updateAll(ctx)
        MiniRecipientWidgetProvider.updateAll(ctx)
        AddPersonWidgetProvider.updateAll(ctx)
        Shortcuts.update(ctx)
    }

    val saveNow: () -> Unit = {
        val n = name.trim()
        val normalized = normalizeForCountry(number, cc)
        if (n.isNotEmpty() && normalized.length in 8..15) {
            val target = "+" + normalized
            val current = prefs.recipients().toMutableList()
            val existing = savedId?.let { id -> current.indexOfFirst { it.id == id } } ?: -1
            if (existing >= 0) {
                val old = current[existing]
                if (old.name != n || old.target != target || old.cc != cc) {
                    current[existing] = old.copy(name = n, target = target, cc = cc)
                    prefs.saveRecipients(current)
                    refreshWidgets()
                    onChanged()
                }
            } else if (savedId == null) {
                val recipient = Recipient("r" + System.currentTimeMillis(), n, target, "", cc)
                current.add(recipient)
                prefs.saveRecipients(current)
                refreshWidgets()
                onChanged()
                savedId = recipient.id
            }
        }
    }

    val addWidget: () -> Unit = {
        val rid = savedId
        if (rid != null) {
            saveNow()
            prefs.setPendingPin(rid)
            val mgr = ctx.getSystemService(Context.APPWIDGET_SERVICE) as AppWidgetManager
            if (mgr.isRequestPinAppWidgetSupported) {
                val cbIntent = Intent(ctx, PinRecipientReceiver::class.java).apply {
                    action = "com.ashraf.sendphoto.PIN_RECIPIENT_$rid"
                    putExtra("pin_recipient", rid)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val cb = PendingIntent.getBroadcast(ctx, 9500 + rid.hashCode(), cbIntent, flags)
                try {
                    mgr.requestPinAppWidget(ComponentName(ctx, RecipientWidgetProvider::class.java), null, cb)
                } catch (_: Exception) {
                }
                Toast.makeText(ctx, "حدّدي مكان الويدجت على الشاشة الرئيسية", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(ctx, "ضيفي ويدجت «${name.trim()}» من قائمة الويدجتس", Toast.LENGTH_LONG).show()
            }
            onBack()
        }
    }

    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            val picked = readContactNameAndPhone(ctx, uri)
            if (picked != null) {
                if (picked.first.isNotBlank()) name = picked.first
                if (picked.second.isNotBlank()) number = picked.second
                fromContacts = true
            }
        }
    }

    LaunchedEffect(name, number, fromContacts) {
        if (fromContacts && name.isNotBlank() && number.isNotBlank()) {
            fromContacts = false
            saveNow()
        } else if (savedId != null) {
            saveNow()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("رجوع", color = pal.accent, fontSize = (16 * scale).sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "ضيف شخص",
                color = pal.text,
                fontSize = (24 * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
        }
        StepCard(pal = pal) {
            Text(
                "اكتبي الاسم والرقم بس — أول ما تخلّصي الرقم يتحفظ لوحده.",
                color = pal.muted,
                fontSize = (14 * scale).sp
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("الاسم") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = number,
                onValueChange = { number = it },
                label = { Text("الرقم — مثال ${exampleNumber(cc)}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { saveNow() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        if (numberFocused && !state.isFocused) saveNow()
                        numberFocused = state.isFocused
                    }
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((64 * scale).dp),
                contentAlignment = Alignment.Center
            ) {
                if (savedId != null) {
                    BigBtn("أضف ويدجتها", pal, scale, fontSize = 18, minHeight = 56, green = true) {
                        addWidget()
                    }
                } else {
                    Text(
                        "هيتحفظ لوحده أول ما تخلّصي الرقم",
                        color = pal.muted,
                        fontSize = (13 * scale).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text(
                "لو الرقم بكود بلد تاني اكتبيه بـ + قدامه (كود البلد الافتراضي +$cc)",
                color = pal.muted,
                fontSize = (12 * scale).sp,
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { contactPicker.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                Text("📇 اختار من جهات الاتصال (اختياري)", color = pal.accent, fontSize = (15 * scale).sp)
            }
        }
        Text(
            "✍️ الحفظ تلقائي — مش محتاجة تضغطي أي زرار للحفظ",
            color = pal.muted,
            fontSize = (13 * scale).sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun HelpDialog(screen: String, pal: Palette, scale: Float, onClose: () -> Unit) {
    val msg = when (screen) {
        "tutorial" -> "الشرح ٤ خطوات: اختاري الصور، وبعدين دوسي الزر الأخضر، وبعدين اختاري اللي هتبعتي لها — وواتساب هيفتح على شاتها والملف جاهز."
        "home" -> "١) في الخطوة ١ اضغطي «🖼️ من الاستوديو» أو «📷 صورة بالكاميرا».\n٢) عايزة صور تانية؟ اضغطي «📷 صورة كمان» أو «من الاستوديو» تاني — ولإزالة صورة اضغطي ✕.\n٣) دوسي الزر الأخضر «📄 اعمل PDF وابعتي على واتساب».\n٤) اختاري اللي هتبعتي لها من الأزرار الكبيرة — أو حددي الاسم من الشريط قبل الزرار الأخضر.\n٥) واتساب يفتح على شات الشخص والملف جواه على طول — دوسي الزر الأخضر ✓ للإرسال.\nعايزة ترتبي الصور أو تدوّريها أو تشوفي الحجم؟ اضغطي على أي صورة في الخطوة ١.\nومن استوديو الموبايل: اختاري الصور ← مشاركة ← «ابعتي صورة» — التطبيق يجهّز الـ PDF لوحده.\nمفيش اسم متحدد لوحده — آخر واحد (أو ⭐) بيظهر أول واحد في شريط الأسماء، ودوسي عليه لو هتبعتي لها؛ ولو ما اخترتيش حد الزر الأخضر يفتح واتساب وتختاري من جواه.\nاضغطي طويل على أيقونة التطبيق تلاقي «📷 صورة لـ الاسم» و«🖼 صور من الاستوديو».\nالأسماء والأرقام بتتضاف وتتعدل وتتشال من الإعدادات، وكل رقم بيتسجّل بكود بلده (افتراضي +20)."
        "settings" -> "الإعدادات: الأسماء والأرقام (إضافة/تعديل/حذف — ولكل اسم كود بلده)، كود البلد الافتراضي للجديد، «⭐ الاسم المميز»، طريقة الإرسال، رسالة مع الصور (تتكتب لوحدها في واتساب)، شكل الإرسال، الجودة وحجم الصفحة («على قد الصورة» = مفيش فراغ أبيض)، تحسين الصور والضغط وشيل الحواف السودة والقص، كاميرا سريعة جوه التطبيق، الألوان، الشرح، الويدجتس (كبير، و١×١ كاميرا، و١×١ استوديو، وويدجت لكل شخص كبير و١×١ «صورة وابعتي لـ»)، النسخة الاحتياطية، وكود الحماية."
        "pre" -> "قبل الإرسال: اضغطي مطوّل على الصورة وحرّكيها لترتيبها، و🔄 تدوير ٩٠ درجة، و✕ حذف. فلتر النص (مستند / خط يد / تلقائي) للصور المكتوبة — المعاينة بتتغير على طول، و«بدون» هو الافتراضي. تحت بتشوفي حجم الـ PDF («٣ صور • ٨٥٠ كيلو») وزر «أصغر حجماً» لو عايزة ملف أخف."
        "pin" -> "اكتبي كود الحماية المكوّن من ٤ أرقام عشان تفتحي الإعدادات."
        else -> "اضغطي الزر الأخضر."
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("مساعدة", color = pal.text, fontWeight = FontWeight.Bold) },
        text = { Text(msg, color = pal.text, fontSize = (16 * scale).sp) },
        confirmButton = {
            TextButton(onClick = onClose) { Text("تمام", color = pal.accent, fontSize = (16 * scale).sp) }
        }
    )
}


@Composable
fun CountrySelector(label: String, code: String, pal: Palette, scale: Float, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val cur = countryByCode(code)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = pal.muted, fontSize = (13 * scale).sp)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(pal.darkBtn)
                .border(1.dp, pal.border, RoundedCornerShape(12.dp))
                .pressable { open = true }
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            Text(
                cur.flag + " " + cur.name + "  +" + cur.code + "  ▾",
                color = pal.text,
                fontSize = (16 * scale).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("اختار كود البلد", color = pal.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (ct in COUNTRIES) {
                        val sel = ct.code == code
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) pal.accent else pal.darkBtn)
                                .pressable {
                                    onPick(ct.code)
                                    open = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                ct.flag + " " + ct.name + "  +" + ct.code,
                                color = if (sel) pal.onAccent else pal.text,
                                fontSize = (15 * scale).sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text("إغلاق", color = pal.accent)
                }
            }
        )
    }
}
