package online.driveplayer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PlayerColors(val accent: Color, val header: Color)

internal fun coverColors(hue: Float, saturation: Float): PlayerColors {
    val chroma = if (saturation < .07f) 0f else saturation.coerceIn(.48f, .88f)
    // Keep selected icons legible on the dark surface, even for deep blues.
    var lightness = .67f
    var accent = Color.hsl(hue, chroma, lightness)
    while (accent.luminance() < .32f && lightness < .87f) {
        lightness += .04f
        accent = Color.hsl(hue, chroma, lightness)
    }
    return PlayerColors(accent, Color.hsl(hue, chroma * .66f, .21f))
}

@Composable
internal fun rememberPlayerColors(model: PlayerModel): PlayerColors {
    val fallback = model.theme
    val cover = if (model.dynamicTheme) model.song?.cover else null
    val artwork by produceState<PlayerColors?>(null, cover) {
        if (cover == null) {
            value = null
            return@produceState
        }
        val request = ImageRequest.Builder(model.app).data(cover).size(96)
            .allowHardware(false).build()
        val result = model.app.imageLoader.execute(request) as? SuccessResult
        value = withContext(Dispatchers.Default) {
            val bitmap = result?.image?.toBitmap() ?: return@withContext null
            val palette = Palette.from(bitmap).clearFilters().maximumColorCount(12).generate()
            val hsl = (palette.vibrantSwatch ?: palette.dominantSwatch)?.hsl ?: return@withContext null
            coverColors(hsl[0], hsl[1])
        }
    }
    val colors = if (cover != null) artwork else null
    val accent by animateColorAsState(colors?.accent ?: fallback.accent, tween(380), label = "Album accent")
    val header by animateColorAsState(colors?.header ?: fallback.header, tween(380), label = "Album background")
    return PlayerColors(accent, header)
}
