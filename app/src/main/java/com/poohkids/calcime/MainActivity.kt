package com.poohkids.calcime

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.widget.Toast
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ShortcutManagerScreen(context = this)
            }
        }
    }
}

@Composable
private fun ShortcutManagerScreen(context: ComponentActivity) {
    var customEntries by remember { mutableStateOf(ShortcutStore.loadCustomEntries(context)) }
    var keyInput by remember { mutableStateOf("") }
    var valueInput by remember { mutableStateOf("") }
    var selectedImagePath by remember { mutableStateOf<String?>(null) }
    var selectedColorHex by remember { mutableStateOf("#1A73E8") }
    val uiScope = rememberCoroutineScope()
    var repoInput by remember { mutableStateOf(AppUpdater.getSavedRepo(context)) }
    var updateStatus by remember { mutableStateOf("Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (Build #${BuildConfig.VERSION_CODE})") }
    var latestDownloadUrl by remember { mutableStateOf<String?>(null) }
    var backupStatus by remember { mutableStateOf("") }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val json = ShortcutStore.exportBackupJson(context)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                backupStatus = "Đã sao lưu phím tắt thành công!"
                Toast.makeText(context, "Đã sao lưu phím tắt!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                backupStatus = "Lỗi sao lưu: ${e.message ?: "Không xác định"}"
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val (count, updatedMap) = ShortcutStore.importBackupJson(context, json)
                customEntries = updatedMap
                backupStatus = "Đã khôi phục $count phím tắt!"
                Toast.makeText(context, "Đã khôi phục $count phím tắt!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                backupStatus = "Lỗi khôi phục: ${e.message ?: "File không hợp lệ"}"
            }
        }
    }
    var searchQuery by remember { mutableStateOf("") }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedPath = ShortcutStore.importImageToLocal(context, uri, keyInput)
            if (savedPath != null) {
                selectedImagePath = savedPath
            }
        }
    }

    val colorChoices = listOf("#1A73E8", "#2E7D32", "#EF6C00", "#C62828", "#6A1B9A", "#37474F")
    val specialChars = listOf("★", "♥", "✓", "→", "₫", "℃", "【", "】", "※", "™")
    val mergedList = remember(customEntries, searchQuery) {
        ShortcutStore.getAllMergedEntries(context).entries
            .filter { (k, entry) ->
                val q = searchQuery.trim().lowercase()
                q.isEmpty() || k.contains(q) || entry.text.lowercase().contains(q)
            }
            .sortedBy { it.key }
    }

    val systemInsets = WindowInsets.safeDrawing.asPaddingValues()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = systemInsets.calculateTopPadding() + 38.dp,
                bottom = systemInsets.calculateBottomPadding() + 16.dp
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Keyboard Tan - Phím tắt",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            label = { Text("Từ tắt (vd: ck2, img1)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = valueInput,
            onValueChange = { valueInput = it },
            label = { Text("Nội dung chữ / ký tự đặc biệt (có thể để trống nếu chỉ dùng ảnh)") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LocalImageThumbnail(
                imagePath = selectedImagePath,
                modifier = Modifier.size(64.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (selectedImagePath == null) "Chọn hình ảnh trên máy" else "Đổi hình ảnh khác")
                }
                if (selectedImagePath != null) {
                    TextButton(
                        onClick = { selectedImagePath = null },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Bỏ ảnh đã chọn")
                    }
                }
            }
        }

        Button(
            onClick = {
                val hasText = valueInput.isNotBlank()
                val hasImage = !selectedImagePath.isNullOrBlank()
                if (keyInput.isNotBlank() && (hasText || hasImage)) {
                    customEntries = ShortcutStore.upsertEntry(
                        context = context,
                        key = keyInput,
                        text = valueInput,
                        imageUri = selectedImagePath,
                        colorHex = selectedColorHex
                    )
                    keyInput = ""
                    valueInput = ""
                    selectedImagePath = null
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Lưu / Cập nhật phím tắt")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            colorChoices.forEach { hex ->
                val parsed = try { Color(android.graphics.Color.parseColor(hex)) } catch (_: Exception) { Color(0xFF1A73E8) }
                OutlinedButton(
                    onClick = { selectedColorHex = hex },
                    modifier = Modifier.weight(1f).height(36.dp)
                ) {
                    Box(modifier = Modifier.size(14.dp).background(parsed, RoundedCornerShape(4.dp)))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            specialChars.take(6).forEach { sym ->
                TextButton(onClick = { valueInput += sym }) { Text(sym) }
            }
        }

        // --- Sao lưu & Khôi phục phím tắt ---
        Text(
            text = "Sao lưu & Khôi phục phím tắt",
            style = MaterialTheme.typography.titleSmall,
            color = Color(0xFF1A73E8)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { exportBackupLauncher.launch("keyboard-tan-shortcuts-backup.json") },
                modifier = Modifier.weight(1f)
            ) {
                Text("Sao lưu (.json)")
            }
            OutlinedButton(
                onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Khôi phục")
            }
        }
        if (backupStatus.isNotEmpty()) {
            Text(
                text = backupStatus,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF2E7D32)
            )
        }

        // --- Cập nhật tự động từ GitHub Releases ---
        Text(
            text = "Cập nhật ứng dụng",
            style = MaterialTheme.typography.titleSmall,
            color = Color(0xFF1A73E8)
        )
        OutlinedTextField(
            value = repoInput,
            onValueChange = { repoInput = it },
            label = { Text("Repo GitHub (vd: ten_ban/banphim2)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val saved = AppUpdater.saveRepo(context, repoInput)
                    repoInput = saved
                    updateStatus = "Đang kiểm tra bản mới..."
                    uiScope.launch {
                        val res = AppUpdater.checkLatestRelease(context, saved)
                        updateStatus = res.message
                        latestDownloadUrl = if (res.hasUpdate) res.downloadUrl else null
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Kiểm tra cập nhật")
            }
            if (latestDownloadUrl != null) {
                Button(
                    onClick = {
                        val url = latestDownloadUrl ?: return@Button
                        uiScope.launch {
                            AppUpdater.downloadAndInstallApk(context, url) { st ->
                                updateStatus = st
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Tải & cài đặt")
                }
            }
        }
        Text(
            text = updateStatus,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF45484E)
        )
        HorizontalDivider()
        HorizontalDivider()

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Tìm nhanh phím tắt") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        val shortcutListState = rememberLazyListState()
        val canScrollUp = shortcutListState.canScrollBackward
        val canScrollDown = shortcutListState.canScrollForward

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Danh sách phím tắt (${mergedList.size})",
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFF45484E)
            )
            Text(
                text = when {
                    canScrollUp && canScrollDown -> "↕ Vuốt lên/xuống để xem"
                    canScrollDown -> "↓ Vuốt xuống để xem thêm"
                    canScrollUp -> "↑ Đã tới cuối danh sách"
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF6A6F76)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 460.dp)
        ) {
            LazyColumn(
                state = shortcutListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 10.dp)
                    .drawWithContent {
                        drawContent()
                        val totalItems = shortcutListState.layoutInfo.totalItemsCount
                        val visibleItems = shortcutListState.layoutInfo.visibleItemsInfo
                        if (totalItems > visibleItems.size && visibleItems.isNotEmpty()) {
                            val trackHeight = size.height
                            val thumbFraction = (visibleItems.size.toFloat() / totalItems.toFloat()).coerceIn(0.14f, 1f)
                            val thumbHeight = trackHeight * thumbFraction
                            val maxScroll = (totalItems - visibleItems.size).coerceAtLeast(1)
                            val scrollFraction = (shortcutListState.firstVisibleItemIndex.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
                            val thumbY = scrollFraction * (trackHeight - thumbHeight)
                            val barWidth = 4.dp.toPx()
                            val xPos = size.width + 4.dp.toPx()
                            drawRoundRect(
                                color = Color(0x3345484E),
                                topLeft = Offset(xPos, 0f),
                                size = Size(barWidth, trackHeight),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                            )
                            drawRoundRect(
                                color = Color(0xCC5C4B9E),
                                topLeft = Offset(xPos, thumbY),
                                size = Size(barWidth, thumbHeight),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                            )
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            items(mergedList, key = { it.key }) { (k, entry) ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (entry.imageUri != null) {
                            LocalImageThumbnail(
                                imagePath = entry.imageUri,
                                modifier = Modifier.size(52.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = k,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (entry.text.isNotBlank()) {
                                Text(text = entry.text, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (entry.imageUri != null) {
                                Text(
                                    text = "Ảnh phím tắt (tự chèn khi nhấn cách)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF2E7D32)
                                )
                            }
                        }
                        Row {
                            TextButton(onClick = {
                                keyInput = entry.key
                                valueInput = entry.text
                                selectedImagePath = entry.imageUri
                                    selectedColorHex = entry.colorHex ?: "#1A73E8"
                            }) {
                                Text("Sửa")
                            }
                            TextButton(onClick = {
                                customEntries = ShortcutStore.delete(context, k)
                            }) {
                                Text("Xóa")
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun LocalImageThumbnail(imagePath: String?, modifier: Modifier = Modifier) {
    val bitmap = remember(imagePath) {
        if (imagePath.isNullOrBlank()) null
        else {
            val file = File(imagePath)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFF1F3F4))
            .border(1.dp, Color(0xFFDADCE0), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = "Ảnh",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF5F6368)
            )
        }
    }
}
