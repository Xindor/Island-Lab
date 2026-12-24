package studio.evk.islandlab.windowui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PresetStrip(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    dark: Boolean
) {
    if (labels.isEmpty()) return

    val listState = rememberLazyListState()

    LaunchedEffect(selected, labels.size) {
        if (selected !in labels.indices) return@LaunchedEffect
        val info = listState.layoutInfo
        val target = info.visibleItemsInfo.firstOrNull { it.index == selected }
        val viewportWidth = info.viewportEndOffset - info.viewportStartOffset
        if (target != null && viewportWidth > 0) {
            val fullyVisible = target.offset >= info.viewportStartOffset &&
                target.offset + target.size <= info.viewportEndOffset
            if (!fullyVisible) {
                val targetCenter = target.offset + target.size * 0.5f
                val viewportCenter = info.viewportStartOffset + viewportWidth * 0.5f
                listState.animateScrollBy(targetCenter - viewportCenter)
            }
        } else {
            listState.animateScrollToItem(index = selected)
        }
    }

    val chipShape = RoundedCornerShape(percent = 50)
    val unselectedBg = if (dark) Color(0xFF242424) else Color(0xFFF0F3F8)
    val selectedBg = if (dark) Color(0x1A4788FE) else Color(0xFFE6F0FF)
    val unselectedBorder = if (dark) Color(0x14FFFFFF) else Color(0x12102448)
    val selectedBorder = if (dark) Color(0x884788FE) else Color(0x733482FF)
    val unselectedText = if (dark) Color(0xFFF4F4F4) else Color(0xFF2B313C)
    val selectedText = if (dark) Color(0xFF4788FE) else Color(0xFF1A62DE)
    val pressedOverlay = if (dark) Color(0x1FFFFFFF) else Color(0x10102448)

    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(items = labels) { index, label ->
            val isSelected = index == selected
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()

            val selectionProgress by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
            val pressScale by animateFloatAsState(
                targetValue = if (isPressed) 0.96f else 1f,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
            )

            val baseBg = lerp(unselectedBg, selectedBg, selectionProgress)
            val chipBg = if (isPressed) pressedOverlay.compositeOver(baseBg) else baseBg
            val chipBorder = lerp(unselectedBorder, selectedBorder, selectionProgress)
            val chipTextColor = lerp(unselectedText, selectedText, selectionProgress)

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .heightIn(min = 34.dp)
                    .clip(chipShape)
                    .background(color = chipBg, shape = chipShape)
                    .border(width = 1.dp, color = chipBorder, shape = chipShape)
                    .selectable(
                        selected = isSelected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) }
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = label,
                    style = TextStyle(
                        color = chipTextColor,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
