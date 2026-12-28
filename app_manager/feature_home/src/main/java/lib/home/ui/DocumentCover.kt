package lib.home.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lib.compose.ui.theme.Accent
import lib.home.DocumentKind
import lib.home.R
import lib.home.engine.CoverPictures

internal val DocumentKind.icon: Int
    get() = when (this) {
        DocumentKind.CELLS -> R.drawable.ic_home_cells
        DocumentKind.SLIDES -> R.drawable.ic_home_slides
        DocumentKind.PDF -> R.drawable.ic_home_pdf
        else -> R.drawable.ic_home_docs
    }

/** Null for what no editor of its own opens. */
val DocumentKind.accent: Accent?
    get() = when (this) {
        DocumentKind.DOCS -> Accent.DOCS
        DocumentKind.CELLS -> Accent.CELLS
        DocumentKind.SLIDES -> Accent.SLIDES
        DocumentKind.PDF -> Accent.PDF
        DocumentKind.OTHER -> null
    }

@Composable
internal fun DocumentKind.color(): Color = accent?.color(MaterialTheme.colors.isLight) ?: MaterialTheme.colors.onSurface

/**
 * The first page of a document, or its kind while there is no picture of it. [version]: when it
 * was opened or changed, to look for a newer picture.
 */
@Composable
internal fun DocumentCover(address: String, name: String, kind: DocumentKind, version: Any, modifier: Modifier = Modifier, isSmall: Boolean = false) {
    val context = LocalContext.current
    val picture by produceState<Bitmap?>(initialValue = null, address, version) {
        value = CoverPictures.get(context).of(address, name) ?: value
    }
    val shape = RoundedCornerShape(if (isSmall) 5.dp else 8.dp)
    val accent = kind.color()
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (picture != null) Color.White else accent.copy(alpha = 0.10f))
            .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.14f), shape),
        contentAlignment = Alignment.Center
    ) {
        picture?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter
            )
        } ?: Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(kind.icon), contentDescription = null, modifier = Modifier.size(if (isSmall) 24.dp else 36.dp), tint = accent)
            val extension = name.substringAfterLast('.', "").uppercase()
            if (extension.length in 1..5 && !isSmall) {
                Text(text = extension, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.height(16.dp))
            }
        }
    }
}
