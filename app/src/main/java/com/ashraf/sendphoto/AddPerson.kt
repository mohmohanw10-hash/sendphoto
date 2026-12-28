package com.ashraf.sendphoto

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

// Opened straight from the «ضيف شخص» widget
class AddPersonActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A fresh «ضيف شخص» screen never continues an old pin request.
        Prefs(this).clearPendingPin()
        setContent {
            val p = Prefs(this)
            val scale = scaleFor(p.fontScale)
            val pal = paletteFor(p.theme)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SendPhotoTheme(pal) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        QuickAddPersonScreen(
                            prefs = p,
                            pal = pal,
                            scale = scale,
                            onBack = { finish() },
                            onChanged = { }
                        )
                    }
                }
            }
        }
    }
}
