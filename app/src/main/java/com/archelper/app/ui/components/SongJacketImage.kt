package com.archelper.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.archelper.app.core.model.ChartRecord

private val DimmedJacketColorFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0.35f) }
)

@Composable
fun SongJacketImage(
    chart: ChartRecord,
    size: Dp? = null,
    borderColor: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    borderWidth: Dp = 1.5.dp,
    dimmed: Boolean = false
) {
    var useFallback by remember(chart.key) { mutableStateOf(false) }
    var failed by remember(chart.key) { mutableStateOf(false) }
    val url = if (useFallback) chart.jacketFallbackUrl else chart.jacketUrl
    val context = LocalContext.current
    val sizedModifier = if (size != null) modifier.size(size) else modifier

    Surface(
        modifier = sizedModifier,
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (borderWidth > 0.dp) BorderStroke(borderWidth, borderColor.copy(alpha = 0.85f)) else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (!failed) {
                AsyncImage(
                    model = remember(url) {
                        ImageRequest.Builder(context)
                            .data(url)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = chart.displayTitle,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (dimmed) DimmedJacketColorFilter else null,
                    onError = {
                        if (!useFallback) {
                            useFallback = true
                        } else {
                            failed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                if (dimmed) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.34f))
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size((size ?: 64.dp) * 0.45f)
                )
            }
        }
    }
}
