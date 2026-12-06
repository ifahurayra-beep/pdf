package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.NormPoint
import com.example.model.SavedSignature
import kotlin.math.hypot

@Composable
fun SignatureStudioDialog(
    savedSignatures: List<SavedSignature>,
    onDismiss: () -> Unit,
    onSelectSaved: (SavedSignature) -> Unit,
    onDeleteSaved: (String) -> Unit,
    onCreateNew: (name: String, strokes: List<List<NormPoint>>, colorArgb: Long) -> Unit,
) {
    val strokes = remember { mutableStateListOf<List<NormPoint>>() }
    val currentStroke = remember { mutableStateListOf<NormPoint>() }
    var signatureName by remember { mutableStateOf("My Signature") }
    var selectedColorArgb by remember { mutableLongStateOf(0xFF1A1C1EL) }

    val sigColors = listOf(0xFF1A1C1EL, 0xFF235789L, 0xFFD9381EL)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Signature Studio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (savedSignatures.isNotEmpty()) {
                    Text(
                        text = "Saved Signatures (tap to stamp)",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(savedSignatures, key = { it.id }) { sig ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .width(128.dp)
                                    .height(66.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectSaved(sig) },
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp),
                                    ) {
                                        val color = Color(sig.colorArgb.toInt())
                                        for (s in sig.strokes) {
                                            if (s.size < 2) continue
                                            val path = Path().apply {
                                                moveTo(s.first().x * size.width, s.first().y * size.height)
                                                for (i in 1 until s.size) {
                                                    lineTo(s[i].x * size.width, s[i].y * size.height)
                                                }
                                            }
                                            drawPath(
                                                path,
                                                color = color,
                                                style = Stroke(3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteSaved(sig.id) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(24.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete signature",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Draw New Signature",
                    style = MaterialTheme.typography.labelLarge,
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp),
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val density = LocalDensity.current
                        val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val hPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("signature_draw_pad")
                                .pointerInput(wPx, hPx) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            currentStroke.clear()
                                            currentStroke.add(
                                                NormPoint(
                                                    (offset.x / wPx).coerceIn(0f, 1f),
                                                    (offset.y / hPx).coerceIn(0f, 1f),
                                                ),
                                            )
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val pt = NormPoint(
                                                (change.position.x / wPx).coerceIn(0f, 1f),
                                                (change.position.y / hPx).coerceIn(0f, 1f),
                                            )
                                            val prev = currentStroke.lastOrNull()
                                            if (prev == null || hypot(pt.x - prev.x, pt.y - prev.y) > 0.005f) {
                                                currentStroke.add(pt)
                                            }
                                        },
                                        onDragEnd = {
                                            if (currentStroke.size >= 2) {
                                                strokes.add(currentStroke.toList())
                                            }
                                            currentStroke.clear()
                                        },
                                        onDragCancel = { currentStroke.clear() },
                                    )
                                },
                        ) {
                            // Subtle baseline guide
                            val guideY = size.height * 0.78f
                            drawLine(
                                color = Color(0xFFD6D0C4),
                                start = Offset(size.width * 0.08f, guideY),
                                end = Offset(size.width * 0.92f, guideY),
                                strokeWidth = 2f,
                            )

                            val inkColor = Color(selectedColorArgb.toInt())
                            for (s in strokes + listOf(currentStroke.toList())) {
                                if (s.size < 2) continue
                                val path = Path().apply {
                                    moveTo(s.first().x * size.width, s.first().y * size.height)
                                    for (i in 1 until s.size) {
                                        lineTo(s[i].x * size.width, s[i].y * size.height)
                                    }
                                }
                                drawPath(
                                    path,
                                    color = inkColor,
                                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                        }

                        if (strokes.isEmpty() && currentStroke.isEmpty()) {
                            Text(
                                text = "Sign here with your finger",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9E9A90),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(bottom = 16.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        sigColors.forEach { argb ->
                            val selected = selectedColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb.toInt()))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.LightGray,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedColorArgb = argb },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            strokes.clear()
                            currentStroke.clear()
                        },
                    ) {
                        Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }

                OutlinedTextField(
                    value = signatureName,
                    onValueChange = { signatureName = it },
                    label = { Text("Signature Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreateNew(signatureName, strokes.toList(), selectedColorArgb) },
                enabled = strokes.isNotEmpty(),
                modifier = Modifier.testTag("save_signature_button"),
            ) {
                Text("Save & Place")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
