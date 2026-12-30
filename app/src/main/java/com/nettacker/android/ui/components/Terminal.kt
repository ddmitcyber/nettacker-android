package com.nettacker.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nettacker.android.ui.theme.MatrixGreen
import com.nettacker.android.ui.theme.MatrixGreenDim
import com.nettacker.android.ui.theme.TerminalBg
import com.nettacker.android.ui.theme.TerminalBorder
import com.nettacker.android.ui.theme.TextSecondary

/** Kartu terminal: perintah monospace hijau di atas hitam + tombol Jalankan/Salin/Stop. */
@Composable
fun TerminalCard(
    command: String,
    running: Boolean,
    onRun: () -> Unit,
    onCopy: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TerminalBg)
            .border(1.dp, TerminalBorder, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$ ", color = MatrixGreenDim, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                text = command.ifBlank { "(belum ada perintah)" },
                color = MatrixGreen,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f)
            )
        }
        if (hint != null) {
            Text(hint, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TerminalActions(
                command = command,
                running = running,
                onRun = onRun,
                onCopy = onCopy,
                onStop = onStop
            )
        }
    }
}

/** Baris tombol Jalankan / Salin / Stop sejajar, dipakai kartu terminal dan tab AI. */
@Composable
fun TerminalActions(
    command: String,
    running: Boolean,
    onRun: () -> Unit,
    onCopy: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TermButton(
            label = if (running) "Berjalan…" else "Jalankan",
            icon = { Icon(Icons.Default.PlayArrow, null, tint = if (running) TextSecondary else Color.Black, modifier = Modifier.size(18.dp)) },
            enabled = !running && command.isNotBlank(),
            onClick = onRun
        )
        Spacer(Modifier.width(8.dp))
        TermButton(
            label = "Salin",
            icon = { Icon(Icons.Default.ContentCopy, null, tint = MatrixGreen, modifier = Modifier.size(16.dp)) },
            enabled = command.isNotBlank(),
            outlined = true,
            onClick = onCopy
        )
        if (running) {
            Spacer(Modifier.width(8.dp))
            TermButton(
                label = "Stop",
                icon = { Icon(Icons.Default.Stop, null, tint = Color.Black, modifier = Modifier.size(16.dp)) },
                enabled = true,
                danger = true,
                onClick = onStop
            )
        }
    }
}

@Composable
private fun TermButton(
    label: String,
    icon: @Composable () -> Unit,
    enabled: Boolean,
    onClick: () -> Unit,
    outlined: Boolean = false,
    danger: Boolean = false
) {
    val bg = when {
        !enabled -> Color(0xFF1A241B)
        danger -> Color(0xFFFF5C5C)
        outlined -> Color.Transparent
        else -> MatrixGreen
    }
    val fg = when {
        !enabled -> TextSecondary
        danger -> Color.Black
        outlined -> MatrixGreen
        else -> Color.Black
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .then(if (outlined) Modifier.border(1.dp, TerminalBorder, RoundedCornerShape(6.dp)) else Modifier)
            .clickableIf(enabled, onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(5.dp))
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Modifier.clickableIf(enabled: Boolean, onClick: () -> Unit): Modifier {
    if (!enabled) return this
    val interaction = androidx.compose.runtime.remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    return this.then(
        clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick
        )
    )
}


/** Header kartu log: judul status + ringkasan + tombol "Simpan .txt". */
@Composable
fun LogHeaderRow(
    title: String,
    running: Boolean,
    summary: String?,
    onSave: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = if (running) MatrixGreen else TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        if (!summary.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = summary,
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (onSave != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, TerminalBorder, RoundedCornerShape(6.dp))
                    .clickable(onClick = onSave)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Save, null,
                    tint = MatrixGreen,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Simpan .txt", color = MatrixGreen, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Terminal log tanpa scroll bersarang: seluruh baris ditampilkan, tinggi mengikuti isi. */
@Composable
fun TerminalLogFull(
    lines: List<String>,
    modifier: Modifier = Modifier
) {
    val text = androidx.compose.runtime.remember(lines) {
        buildAnnotatedString {
            lines.forEachIndexed { idx, line ->
                if (idx > 0) append("\n")
                val color = when {
                    line.contains("[X]") || line.startsWith("[error]") -> Color(0xFFFF8A80)
                    line.startsWith("$ ") -> MatrixGreen
                    line.startsWith("[trace]") -> TextSecondary
                    else -> Color(0xFF7CF89A)
                }
                withStyle(SpanStyle(color = color)) { append(line) }
            }
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black)
            .border(1.dp, TerminalBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
    }
}

/** Terminal log view: monospace hijau di atas hitam, auto-scroll ke bawah. */
@Composable
fun TerminalLog(
    lines: List<String>,
    modifier: Modifier = Modifier,
    maxHeight: Int = 320
) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            runCatching { listState.scrollToItem(lines.size - 1) }
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 90.dp, max = maxHeight.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black)
            .border(1.dp, TerminalBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        androidx.compose.foundation.lazy.LazyColumn(state = listState) {
            items(lines.size) { idx ->
                val line = lines[idx]
                val color = when {
                    line.contains("[X]") || line.startsWith("[error]") -> Color(0xFFFF8A80)
                    line.startsWith("$ ") -> MatrixGreen
                    line.startsWith("[trace]") -> TextSecondary
                    else -> Color(0xFF7CF89A)
                }
                Text(
                    text = line,
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}
