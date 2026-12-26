package com.yangsong.lizhang.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/** 由惰性列表根据稳定键识别增删和移位，滚动进入视口的普通行无需重播。 */
internal fun Modifier.ledgerItemMotion(scope: LazyItemScope): Modifier = with(scope) {
    this@ledgerItemMotion.animateItem(
        fadeInSpec = tween(150),
        placementSpec = tween(200),
        fadeOutSpec = tween(110),
    )
}

/** 原位展开短内容，收起期间不再接收点击或向读屏服务报告旧操作。 */
@Composable
fun LedgerVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = if (visible) modifier else modifier.clearAndSetSemantics {}.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        },
        enter = expandVertically(tween(180), expandFrom = Alignment.Top) + fadeIn(tween(150)),
        exit = shrinkVertically(tween(150), shrinkTowards = Alignment.Top) + fadeOut(tween(100)),
    ) { content() }
}
