package com.poohkids.calcime

import androidx.compose.foundation.Canvas
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SymbolPage { NONE, PAGE_1, PAGE_2 }

enum class ShiftMode { OFF, AUTO_CAPS, LOCKED }

private val longPressMap: Map<String, List<String>> = mapOf(
    "q" to listOf("1"),
    "w" to listOf("2"),
    "e" to listOf("3", "€"),
    "r" to listOf("4"),
    "t" to listOf("5"),
    "y" to listOf("6"),
    "u" to listOf("7"),
    "i" to listOf("8"),
    "o" to listOf("9"),
    "p" to listOf("0"),
    "a" to listOf("@", "á", "à", "ả", "ã", "ạ"),
    "s" to listOf("#", "ß"),
    "d" to listOf("$", "đ"),
    "f" to listOf("%"),
    "g" to listOf("&"),
    "h" to listOf("-"),
    "j" to listOf("+"),
    "k" to listOf("("),
    "l" to listOf(")"),
    "z" to listOf("*"),
    "x" to listOf("\""),
    "c" to listOf("'"),
    "v" to listOf(":"),
    "b" to listOf(";"),
    "n" to listOf("/"),
    "m" to listOf("?"),
    "1" to listOf("¹", "½"),
    "2" to listOf("²"),
    "3" to listOf("³"),
    "0" to listOf("°", "₫"),
    "+" to listOf("=", "×", "÷"),
    "," to listOf(";", "<"),
    "." to listOf("…", ">", ":")
)

private val cornerHintMap: Map<String, String> = mapOf(
    "a" to "@",
    "s" to "#",
    "d" to "$",
    "f" to "%",
    "g" to "&",
    "h" to "-",
    "j" to "+",
    "k" to "(",
    "l" to ")",
    "z" to "*",
    "x" to "\"",
    "c" to "'",
    "v" to ":",
    "b" to ";",
    "n" to "/",
    "m" to "?"
)

@Composable
fun OrderCalcKeyboard(
    selectedTranslation: String?,
    onApplyTranslation: (String) -> Unit,
    resultPreview: String?,
    shiftMode: ShiftMode,
    onToggleShift: () -> Unit,
    symbolPage: SymbolPage,
    onCycleSymbolPage: () -> Unit,
    onBackToQwerty: () -> Unit,
    onCommitResult: () -> Unit,
    onKeyPress: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspaceStep: () -> Unit,
    activeOtp: OtpEntry? = null,
    forceOtpKeypad: Boolean = false,
    onFillOtp: (String) -> Unit = {},
    onExitOtpKeypad: () -> Unit = {},
    onEnter: () -> Unit,
    showEmojiPicker: Boolean,
    recentEmojis: List<String>,
    onOpenEmojiPicker: () -> Unit,
    onCloseEmojiPicker: () -> Unit,
    onSelectEmoji: (String) -> Unit,
    onSwitchIme: () -> Unit
) {
    val bgGray = Color(0xFFE7E8EA)
    val keyWhite = Color(0xFFFFFFFF)
    val keyGray = Color(0xFFD2D4D8)
    val keyActive = Color(0xFF424242)
    val accentGreen = Color(0xFF2E7D32)
    val accentOrange = Color(0xFFEF6C00)
    val scope = rememberCoroutineScope()

    var popupAnchorKey by remember { mutableStateOf<String?>(null) }
    var popupOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var backspaceRepeatJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            backspaceRepeatJob?.cancel()
        }
    }

    val isUpper = shiftMode != ShiftMode.OFF
    val numberRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "+")
    val qwertyRows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m")
    )
    val page1Rows = listOf(
        listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "Δ"),
        listOf("@", "#", "$", "%", "&", "-", "+", "(", ")", "/"),
        listOf("*", "\"", "'", ":", ";", "!", "?")
    )
    val page2Rows = listOf(
        listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "Δ"),
        listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "…"),
        listOf("\\", "©", "®", "™", "<", ">", "[", "]")
    )

    fun formatKeyLabel(raw: String): String {
        if (raw.length != 1 || !raw[0].isLetter()) return raw
        return if (isUpper) raw.uppercase() else raw.lowercase()
    }

    fun openLongPressPopup(key: String) {
        val opts = longPressMap[key.lowercase()] ?: return
        popupAnchorKey = key
        popupOptions = opts
    }

    fun dismissPopup() {
        popupAnchorKey = null
        popupOptions = emptyList()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgGray)
    ) {
        if (showEmojiPicker) {
            EmojiPickerPanel(
                recentEmojis = recentEmojis,
                onSelectEmoji = onSelectEmoji,
                onBackspace = {
                    dismissPopup()
                    onBackspaceStep()
                },
                onClose = onCloseEmojiPicker
            )
            return@Box
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (selectedTranslation != null && selectedTranslation.length > 36) 56.dp else 38.dp)
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(8f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedTranslation != null) Color(0xFFE3F2FD) else Color(0xFFDADCE0))
                        .clickable(enabled = selectedTranslation != null) {
                            selectedTranslation?.let { onApplyTranslation(it) }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = selectedTranslation ?: "Bôi đen để dịch",
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = if (selectedTranslation != null) FontWeight.Normal else FontWeight.Light,
                        color = if (selectedTranslation != null) Color(0xFF0D47A1) else Color(0xFF4A4A4A),
                        maxLines = if (selectedTranslation != null) 3 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(3f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (resultPreview != null) accentGreen else keyGray)
                        .clickable(onClick = onCommitResult),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (resultPreview != null) "Tổng: $resultPreview" else "Tổng",
                        color = if (resultPreview != null) Color.White else Color(0xFF3A3D42),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                numberRow.forEach { key ->
                    val isPlus = key == "+"
                    ActionKeyBox(
                        label = key,
                        hint = null,
                        bg = if (isPlus) accentOrange else keyWhite,
                        fg = if (isPlus) Color.White else Color(0xFF3A3D42),
                        labelSize = 26.sp,
                        modifier = Modifier.weight(if (isPlus) 1.15f else 1f),
                        onTap = {
                            dismissPopup()
                            onKeyPress(key)
                        },
                        onLongPress = {
                            if (longPressMap.containsKey(key)) openLongPressPopup(key)
                        },
                        onCommitOption = { opt ->
                            dismissPopup()
                            onKeyPress(opt)
                        }
                    )
                }
            }

            val activeRows = when (symbolPage) {
                SymbolPage.NONE -> qwertyRows
                SymbolPage.PAGE_1 -> page1Rows
                SymbolPage.PAGE_2 -> page2Rows
            }

            activeRows.forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (symbolPage == SymbolPage.NONE && rowIndex == 1) {
                                Modifier.padding(horizontal = 10.dp)
                            } else {
                                Modifier
                            }
                        ),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (symbolPage == SymbolPage.NONE && rowIndex == 2) {
                        val shiftBg = when (shiftMode) {
                            ShiftMode.OFF -> keyGray
                            ShiftMode.AUTO_CAPS -> Color(0xFFB0BEC5)
                            ShiftMode.LOCKED -> keyActive
                        }
                        val shiftFg = when (shiftMode) {
                            ShiftMode.LOCKED -> Color.White
                            else -> Color(0xFF3A3D42)
                        }
                        val shiftGlyph = when (shiftMode) {
                            ShiftMode.OFF -> "⇧"
                            ShiftMode.AUTO_CAPS -> "⬆"
                            ShiftMode.LOCKED -> "⇪"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.5f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(shiftBg)
                                .clickable {
                                    dismissPopup()
                                    onToggleShift()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shiftGlyph,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Normal,
                                color = shiftFg,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.scale(scaleX = 3f, scaleY = 1f)
                            )
                        }
                    } else if (symbolPage == SymbolPage.PAGE_1 && rowIndex == 2) {
                        Box(
                            modifier = Modifier
                                .weight(1.5f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(keyGray)
                                .clickable {
                                    dismissPopup()
                                    onCycleSymbolPage()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "= \\ <",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF3A3D42),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    row.forEach { rawKey ->
                        val displayLabel = formatKeyLabel(rawKey)
                        val hint = if (symbolPage == SymbolPage.NONE) cornerHintMap[rawKey] else null
                        ActionKeyBox(
                            label = displayLabel,
                            hint = hint,
                            bg = keyWhite,
                            fg = Color(0xFF3A3D42),
                            labelSize = 26.sp,
                            modifier = Modifier.weight(1f),
                            onTap = {
                                dismissPopup()
                                onKeyPress(displayLabel)
                            },
                            onLongPress = {
                                if (longPressMap.containsKey(rawKey)) openLongPressPopup(rawKey)
                            },
                            onCommitOption = { opt ->
                                dismissPopup()
                                onKeyPress(opt)
                            }
                        )
                    }

                    if ((symbolPage == SymbolPage.NONE || symbolPage == SymbolPage.PAGE_1) && rowIndex == 2) {
                        Box(
                            modifier = Modifier
                                .weight(1.5f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(keyGray)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            dismissPopup()
                                            onBackspaceStep()
                                            val job = scope.launch {
                                                delay(360L)
                                                while (true) {
                                                    onBackspaceStep()
                                                    delay(55L)
                                                }
                                            }
                                            backspaceRepeatJob = job
                                            try {
                                                tryAwaitRelease()
                                            } finally {
                                                job.cancel()
                                                if (backspaceRepeatJob === job) {
                                                    backspaceRepeatJob = null
                                                }
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "⌫",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF3A3D42),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val leftLabel = when (symbolPage) {
                    SymbolPage.NONE -> "?123"
                    SymbolPage.PAGE_1 -> "?123"
                    SymbolPage.PAGE_2 -> "ABC"
                }
                Box(
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(keyGray)
                        .clickable {
                            dismissPopup()
                            if (symbolPage == SymbolPage.PAGE_1 || symbolPage == SymbolPage.PAGE_2) {
                                onBackToQwerty()
                            } else {
                                onCycleSymbolPage()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = leftLabel,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF3A3D42),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ActionKeyBox(
                    label = ",",
                    hint = null,
                    bg = keyGray,
                    fg = Color(0xFF3A3D42),
                    labelSize = 26.sp,
                    modifier = Modifier.weight(0.75f),
                    onTap = {
                        dismissPopup()
                        onKeyPress(",")
                    },
                    onLongPress = { openLongPressPopup(",") },
                    onCommitOption = { opt ->
                        dismissPopup()
                        onKeyPress(opt)
                    }
                )

                var spaceFlash by remember { mutableStateOf(false) }
                val spaceBg by animateColorAsState(
                    targetValue = if (spaceFlash) Color(0xFFDDE3EA) else keyGray,
                    animationSpec = tween(durationMillis = 90),
                    label = "space_flash"
                )
                Box(
                    modifier = Modifier
                        .weight(4.50f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(spaceBg)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    dismissPopup()
                                    spaceFlash = true
                                    onSpace()
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        scope.launch { delay(95L); spaceFlash = false }
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "space",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Light,
                        color = Color(0xFF45484E),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                ActionKeyBox(
                    label = ".",
                    hint = null,
                    bg = keyGray,
                    fg = Color(0xFF3A3D42),
                    labelSize = 26.sp,
                    modifier = Modifier.weight(0.75f),
                    onTap = {
                        dismissPopup()
                        onKeyPress(".")
                    },
                    onLongPress = { openLongPressPopup(".") },
                    onCommitOption = { opt ->
                        dismissPopup()
                        onKeyPress(opt)
                    }
                )

                Box(
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(keyGray)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    dismissPopup()
                                    onEnter()
                                },
                                onLongPress = {
                                    dismissPopup()
                                    onOpenEmojiPicker()
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "☺",
                        fontSize = 11.sp,
                        color = Color(0xFF5F6368),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 1.dp, end = 3.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "↵",
                        fontSize = 29.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF3A3D42),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (popupAnchorKey != null && popupOptions.isNotEmpty()) {
            Popup(
                alignment = Alignment.TopCenter,
                onDismissRequest = { dismissPopup() },
                properties = PopupProperties(focusable = false)
            ) {
                Row(
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF263238))
                        .border(1.dp, Color(0xFF546E7A), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    popupOptions.forEach { option ->
                        val outOption = if (isUpper && option.length == 1 && option[0].isLetter()) {
                            option.uppercase()
                        } else {
                            option
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 50.dp, height = 54.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF37474F))
                                .clickable {
                                    onKeyPress(outOption)
                                    dismissPopup()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = outOption,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionKeyBox(
    label: String,
    hint: String?,
    bg: Color,
    fg: Color,
    labelSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onCommitOption: (String) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var triggeredLongPress by remember { mutableStateOf(false) }
    var flashActive by remember { mutableStateOf(false) }
    val flashScope = rememberCoroutineScope()
    val effectiveBg by animateColorAsState(
        targetValue = when {
            flashActive || isPressed -> Color(0xFFDDE3EA)
            else -> bg
        },
        animationSpec = tween(durationMillis = 90),
        label = "key_flash"
    )

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(effectiveBg)
            .pointerInput(label, hint) {
                detectTapGestures(
                    onPress = {
                        triggeredLongPress = false
                        val primaryOption = longPressMap[label.lowercase()]?.firstOrNull()
                        val job = if (primaryOption != null) {
                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).launch {
                                delay(420L)
                                triggeredLongPress = true
                                onCommitOption(primaryOption)
                            }
                        } else null
                        try {
                            tryAwaitRelease()
                        } finally {
                            job?.cancel()
                        }
                    },
                    onTap = {
                        if (!triggeredLongPress) {
                            flashActive = true
                            flashScope.launch { delay(95L); flashActive = false }
                            onTap()
                        }
                    },
                    onLongPress = {
                        onLongPress()
                    }
                )
            }
            .padding(horizontal = 2.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        if (hint != null) {
            Text(
                text = hint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Light,
                color = Color(0xFF6E737B),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp, end = 2.dp),
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = label,
            fontSize = labelSize,
            fontWeight = FontWeight.Light,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(0.dp))
    }
}

@Composable
private fun BlackGlobeIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.085f
        val radius = (size.minDimension - strokeWidth) / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawCircle(
            color = color,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = strokeWidth)
        )
        drawOval(
            color = color,
            topLeft = Offset(cx - radius * 0.45f, cy - radius),
            size = Size(radius * 0.9f, radius * 2f),
            style = Stroke(width = strokeWidth)
        )
        drawLine(
            color = color,
            start = Offset(cx - radius, cy),
            end = Offset(cx + radius, cy),
            strokeWidth = strokeWidth
        )
        drawLine(
            color = color,
            start = Offset(cx - radius * 0.85f, cy - radius * 0.45f),
            end = Offset(cx + radius * 0.85f, cy - radius * 0.45f),
            strokeWidth = strokeWidth * 0.85f
        )
        drawLine(
            color = color,
            start = Offset(cx - radius * 0.85f, cy + radius * 0.45f),
            end = Offset(cx + radius * 0.85f, cy + radius * 0.45f),
            strokeWidth = strokeWidth * 0.85f
        )
    }
}


@Composable
private fun OtpNumericPadPanel(
    activeOtp: OtpEntry?,
    onKeyPress: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspaceStep: () -> Unit,
    onEnter: () -> Unit,
    onFillOtp: (String) -> Unit,
    onExitOtpKeypad: () -> Unit
) {
    val rows = listOf(
        listOf("7", "8", "9"),
        listOf("4", "5", "6"),
        listOf("1", "2", "3"),
        listOf("␣", "0", ",")
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFEAECEF))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (activeOtp != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFFF3E0))
                    .clickable { onFillOtp(activeOtp.code) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OTP SMS: ${activeOtp.code} (chạm để điền)",
                    color = Color(0xFFB35300),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "Chuyển ABC",
                    color = Color(0xFF45484E),
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { onExitOtpKeypad() }
                )
            }
        }

        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { label ->
                    ActionKeyBox(
                        label = label,
                        hint = null,
                        bg = Color(0xFFFFFFFF),
                        fg = Color(0xFF1F2329),
                        labelSize = if (label == "␣") 22.sp else 26.sp,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        onTap = {
                            if (label == "␣") onSpace() else onKeyPress(label)
                        },
                        onLongPress = {},
                        onCommitOption = {}
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ActionKeyBox(
                label = "ABC",
                hint = null,
                bg = Color(0xFFD6DAE0),
                fg = Color(0xFF2B2E33),
                labelSize = 15.sp,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                onTap = { onExitOtpKeypad() },
                onLongPress = {},
                onCommitOption = {}
            )
            ActionKeyBox(
                label = "⌫",
                hint = null,
                bg = Color(0xFFD6DAE0),
                fg = Color(0xFF2B2E33),
                labelSize = 20.sp,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                onTap = { onBackspaceStep() },
                onLongPress = {},
                onCommitOption = {}
            )
            ActionKeyBox(
                label = "↵",
                hint = null,
                bg = Color(0xFFDDE3EA),
                fg = Color(0xFF2B2E33),
                labelSize = 22.sp,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                onTap = { onEnter() },
                onLongPress = {},
                onCommitOption = {}
            )
        }
    }
}
