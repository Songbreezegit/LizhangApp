package com.yangsong.lizhang.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yangsong.lizhang.domain.model.GiftRecordWithContact

/** 同一笔记录的内容、边框与分隔线一同移动，首尾圆角随实际位置变化。 */
@Composable
internal fun LazyItemScope.LedgerRecordRow(
    item: GiftRecordWithContact,
    index: Int,
    count: Int,
    onRecordClick: (Long) -> Unit,
    hasHeader: Boolean = false,
    insideCard: Boolean = false,
) {
    val offset = if (hasHeader) 1 else 0
    val row = Modifier.ledgerItemMotion(this).fillMaxWidth()
    Column(
        if (insideCard) row
        else row.continuousGlassCardRow(index + offset, count + offset).padding(horizontal = 16.dp),
    ) {
        GiftRecordListItem(item) { onRecordClick(item.record.id) }
        if (index < count - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
