package com.poohkids.calcime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class EmojiCategory(
    val title: String,
    val emojis: List<String>
)

private val emojiCategories = listOf(
    EmojiCategory(
        "Mặt cười",
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇",
            "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘", "😗", "😙", "😚",
            "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐", "🤓", "😎", "🤩",
            "🥳", "😏", "😒", "😞", "😔", "worried".replace("worried", "😟"), "😕", "🙁", "☹️", "😣",
            "😖", "😫", "😩", "🥺", "😢", "😭", "😤", "😠", "😡", "🤬",
            "🤯", "😳", "🥵", "🥶", "😱", "😨", "😰", "😥", "😓", "🤗",
            "🤔", "🤭", "🤫", "🤥", "😶", "😐", "😑", "😬", "🙄", "😯"
        )
    ),
    EmojiCategory(
        "Cử chỉ",
        listOf(
            "👍", "👎", "👌", "✌️", "🤞", "🤟", "🤘", "🤙", "👈", "👉",
            "👆", "👇", "☝️", "✋", "🤚", "🖐️", "🖖", "👋", "🤝", "🙏",
            "💪", "👏", "🙌", "🫶", "❤️", "🧡", "💛", "💚", "💙", "💜",
            "🖤", "🤍", "🤎", "💔", "❤️‍🔥", "💕", "💞", "💓", "💗", "💖"
        )
    ),
    EmojiCategory(
        "Mua sắm",
        listOf(
            "📦", "🛍️", "🛒", "🏷️", "💰", "💵", "💴", "💶", "💷", "💳",
            "🧾", "📊", "📈", "📉", "🚚", "🚛", "✈️", "🚢", "🏠", "🏢",
            "🔥", "⭐", "✨", "⚡", "✅", "❌", "❗", "❓", "💯", "🎉"
        )
    ),
    EmojiCategory(
        "Đồ vật",
        listOf(
            "📱", "💻", "⌚", "📷", "🎧", "🔑", "🎁", "🎈", "🎀", "☕",
            "🍵", "🧋", "🍜", "🍲", "🍱", "🍚", "🍰", "🍎", "🍓", "🍉"
        )
    )
)

@Composable
fun EmojiPickerPanel(
    recentEmojis: List<String>,
    onSelectEmoji: (String) -> Unit,
    onBackspace: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategoryIdx by remember { mutableStateOf(0) }
    val tabs = remember(recentEmojis) {
        buildList {
            if (recentEmojis.isNotEmpty()) add("Gần đây" to recentEmojis)
            emojiCategories.forEach { add(it.title to it.emojis) }
        }
    }
    val activeIdx = selectedCategoryIdx.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val activeEmojis = tabs.getOrNull(activeIdx)?.second ?: emojiCategories.first().emojis

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(258.dp)
            .background(Color(0xFFE7E8EA))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(tabs.indices.toList()) { idx ->
                val title = tabs[idx].first
                val selected = idx == activeIdx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) Color(0xFFFFFFFF) else Color(0xFFD2D4D8))
                        .clickable { selectedCategoryIdx = idx }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = Color(0xFF2B2E33),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(activeEmojis) { emoji ->
                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectEmoji(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emoji,
                        fontSize = 24.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFFD2D4D8))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ABC",
                    fontSize = 14.sp,
                    color = Color(0xFF2B2E33),
                    maxLines = 1,
                    softWrap = false
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFFD2D4D8))
                    .clickable(onClick = onBackspace),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "⌫",
                    fontSize = 20.sp,
                    color = Color(0xFF2B2E33),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
