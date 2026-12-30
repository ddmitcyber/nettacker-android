package com.nettacker.android.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import kotlin.random.Random

private const val CHARS = "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン0123456789<>[]{}/\\|=+-*#$%&@!?"

private class RainColumn(
    var x: Float,
    var y: Float,
    var speed: Float,
    var length: Int,
    var seed: Int
)

/**
 * Splash screen gaya Matrix: hujan karakter digambar dengan Canvas Compose
 * (bukan gambar/video), judul "NETTACKER" efek ketik, subtitle, dan
 * progress bar tipis. Ketuk untuk melewati. Jika animasi sistem dikurangi,
 * tampilkan versi statis.
 */
@Composable
fun MatrixSplashScreen(
    progress: Float,
    ready: Boolean,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val density = LocalDensity.current

    val title = "NETTACKER"
    var typed by remember { mutableIntStateOf(if (reduceMotion) title.length else 0) }

    // Efek ketik satu per satu
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            typed = title.length
            return@LaunchedEffect
        }
        typed = 0
        for (i in title.indices) {
            typed = i + 1
            kotlinx.coroutines.delay(85)
        }
    }

    // Kolom hujan
    val columns = remember { mutableStateOf(emptyList<RainColumn>()) }
    val frame = remember { mutableStateOf(0L) }
    var lastFrame by remember { mutableStateOf(0L) }

    // Animasi frame: update posisi tiap frame (~60fps), digambar via Canvas
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            // Versi statis: buat kolom sekali, tanpa gerakan
            val w = context.resources.displayMetrics.widthPixels.toFloat()
            val h = context.resources.displayMetrics.heightPixels.toFloat()
            val cell = 22f * density.density
            val count = (w / cell).toInt().coerceAtLeast(1)
            columns.value = List(count) { i ->
                val rnd = Random(i * 7919 + 13)
                RainColumn(
                    x = i * cell,
                    y = rnd.nextFloat() * h,
                    speed = 0f,
                    length = 6 + rnd.nextInt(14),
                    seed = rnd.nextInt(100000)
                )
            }
            return@LaunchedEffect
        }
        var prev = 0L
        while (true) {
            withFrameNanos { now ->
                if (prev == 0L) prev = now
                val dt = ((now - prev) / 1_000_000_000f).coerceAtMost(0.05f)
                prev = now
                frame.value = now

                val w = context.resources.displayMetrics.widthPixels.toFloat()
                val h = context.resources.displayMetrics.heightPixels.toFloat()
                val cell = 22f * density.density
                val count = (w / cell).toInt().coerceAtLeast(1)

                if (columns.value.size != count) {
                    columns.value = List(count) { i ->
                        val rnd = Random(i * 7919 + 13)
                        RainColumn(
                            x = i * cell,
                            y = rnd.nextFloat() * h,
                            speed = (140f + rnd.nextFloat() * 420f) * density.density,
                            length = 6 + rnd.nextInt(16),
                            seed = rnd.nextInt(100000)
                        )
                    }
                } else {
                    val list = columns.value
                    for (c in list) {
                        c.y += c.speed * dt
                        if (c.y - c.length * cell > h) {
                            c.y = -Random(c.seed + (now / 1_000_000).toInt()).nextFloat() * 300f * density.density
                            c.speed = (140f + Random(c.seed + (now / 1_000_000).toInt()).nextFloat() * 420f) * density.density
                            c.length = 6 + Random(c.seed + (now / 1_000_000).toInt()).nextInt(16)
                        }
                    }
                }
            }
        }
    }

    // Progress bar animasi tipis (indeterminate-like) bila belum ready
    val infinite = rememberInfiniteTransition(label = "splash")
    val shimmer by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onSkip() }
    ) {
        // Lapisan hujan karakter
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = 22f * density.density
            val paint = android.graphics.Paint().apply {
                typeface = android.graphics.Typeface.MONOSPACE
                textSize = cell * 0.82f
                isAntiAlias = true
            }
            val cols = columns.value
            val headColor = Color(0xFFB8FFC8)
            val midColor = Color(0xFF00FF41)
            val tailColor = Color(0xFF003B0F)

            for (c in cols) {
                val headRow = floor(c.y / cell).toInt()
                for (k in 0 until c.length) {
                    val row = headRow - k
                    val py = row * cell
                    if (py < -cell || py > size.height) continue
                    val ch = CHARS[((c.seed + row * 7 + (c.seed / 3)) % CHARS.length + CHARS.length) % CHARS.length]
                    val t = k.toFloat() / c.length
                    val color = when {
                        k == 0 -> headColor
                        t < 0.35f -> midColor
                        else -> lerpColor(midColor, tailColor, ((t - 0.35f) / 0.65f).coerceIn(0f, 1f))
                    }
                    paint.color = android.graphics.Color.argb(
                        (255 * (1f - t * 0.75f)).toInt().coerceIn(20, 255),
                        (color.red * 255).toInt(),
                        (color.green * 255).toInt(),
                        (color.blue * 255).toInt()
                    )
                    drawContext.canvas.nativeCanvas.drawText(ch.toString(), c.x, py, paint)
                }
            }
        }

        // Konten tengah
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = title.take(typed) + if (typed < title.length) "█" else "",
                        color = Color(0xFF00FF41),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 38.sp,
                        letterSpacing = 4.sp
                    )
                    Text(
                        text = "OWASP Nettacker for Android",
                        color = Color(0xFF8FB596),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }

        // Loading tipis di bawah
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val p = if (ready) 1f else progress.coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { p },
                modifier = Modifier
                    .width(220.dp)
                    .height(2.dp),
                color = Color(0xFF00FF41),
                trackColor = Color(0xFF0A2A12),
                drawStopIndicator = {}
            )
            Text(
                text = if (ready) "siap • ketuk untuk mulai" else "menyiapkan engine…",
                color = Color(0xFF5A8A63),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    return Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = 1f
    )
}
