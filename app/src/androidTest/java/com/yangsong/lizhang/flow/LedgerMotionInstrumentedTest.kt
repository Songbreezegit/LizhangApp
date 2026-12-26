package com.yangsong.lizhang.flow

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yangsong.lizhang.data.local.LiZhangDatabase
import com.yangsong.lizhang.data.local.entity.ContactEntity
import com.yangsong.lizhang.data.local.entity.GiftRecordEntity
import com.yangsong.lizhang.data.repository.RoomContactRepository
import com.yangsong.lizhang.data.repository.RoomGiftRecordRepository
import com.yangsong.lizhang.domain.model.EventType
import com.yangsong.lizhang.domain.model.GiftDirection
import com.yangsong.lizhang.domain.model.GiftRecord
import com.yangsong.lizhang.domain.model.GiftRecordWithContact
import com.yangsong.lizhang.ui.screen.ContactDetailScreen
import com.yangsong.lizhang.ui.screen.HomeContent
import com.yangsong.lizhang.ui.screen.StatisticsScreen
import com.yangsong.lizhang.ui.theme.LiZhangTheme
import com.yangsong.lizhang.ui.viewmodel.ContactDetailViewModel
import com.yangsong.lizhang.ui.viewmodel.HomeUiState
import com.yangsong.lizhang.ui.viewmodel.StatisticsViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerMotionInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    // 显式要求时只截取本测试的合成内容，不捕获系统窗口。
    private fun snapshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("ledgerScreens") != "true") return
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        context.cacheDir.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun 月度图表读出每月收送且切年更新() {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), LiZhangDatabase::class.java,
        ).build()
        fun date(year: Int, month: Int) = LocalDate.of(year, month, 8)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val vm = StatisticsViewModel(RoomGiftRecordRepository(db.giftRecordDao()), now = { date(2026, 12) })
        val dark = mutableStateOf(false)
        try {
            runBlocking {
                db.contactDao().insert(ContactEntity(1, "虚拟样本"))
                db.giftRecordDao().insertAll(List(33) { index ->
                    GiftRecordEntity(
                        contactId = 1L, amountInCents = (index % 7 + 1) * 10000L,
                        eventType = EventType.entries[index % EventType.entries.size],
                        eventDate = date(if (index == 0) 2025 else 2026, (index * 7) % 11 + 1),
                        direction = GiftDirection.entries[index % 2],
                    )
                })
            }
            compose.setChineseContent { LiZhangTheme(darkTheme = dark.value) { StatisticsScreen(vm) {} } }
            compose.waitUntil(5000) { !vm.uiState.value.isLoading }
            compose.onNodeWithText("月度往来").assertIsDisplayed()
            compose.onAllNodes(hasContentDescription("收到", substring = true) and
                hasContentDescription("送出", substring = true)).assertCountEquals(12)
            snapshot("stats-light")
            compose.runOnIdle { dark.value = true }
            snapshot("stats-dark")
            compose.onNodeWithText("2025年").performClick()
            compose.waitUntil(5000) { vm.uiState.value.year == 2025 }
            assertEquals(1, vm.uiState.value.months.count { it.received + it.given > 0 })
        } finally {
            vm.viewModelScope.cancel()
            db.close()
        }
    }

    @Test fun 大量往来只组成首屏且末行可定位点击() {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), LiZhangDatabase::class.java,
        ).build()
        val viewModel = ContactDetailViewModel(1, RoomContactRepository(db.contactDao()), RoomGiftRecordRepository(db.giftRecordDao()))
        try {
            runBlocking {
                db.contactDao().insert(ContactEntity(1, "虚拟样本"))
                db.giftRecordDao().insertAll(List(300) { index ->
                    GiftRecordEntity(
                        id = index + 1L, contactId = 1L, amountInCents = 100,
                        eventType = EventType.OTHER, eventDate = 1700000000000L + index,
                        direction = GiftDirection.entries[index % 2],
                        customEventName = if (index == 0) "末行校验" else null,
                    )
                })
            }
            var clicked = 0L
            compose.setChineseContent { LiZhangTheme {
                ContactDetailScreen(viewModel, {}, {}, {}) { clicked = it }
            } }
            compose.waitUntil(5000) { viewModel.uiState.value.records.size == 300 }
            val count = compose.onAllNodesWithText("虚拟样本", useUnmergedTree = true).fetchSemanticsNodes().size
            assertTrue(count in 3..30)
            snapshot("detail")
            compose.onNodeWithText("末行校验", substring = true).assertDoesNotExist()
            compose.onNodeWithTag("联系人往来列表").performScrollToKey(1L)
            compose.onNodeWithText("末行校验", substring = true).assertIsDisplayed().performClick()
            assertEquals(1L, clicked)
        } finally {
            viewModel.viewModelScope.cancel()
            db.close()
        }
    }

    @Test fun 首页连续增删期间保留正确记录点击目标() {
        fun row(id: Long) = GiftRecordWithContact(
            GiftRecord(id, id, 100, EventType.OTHER, 1700000000000L, GiftDirection.GIVEN), "记录样本$id",
        )
        val first = row(1)
        val second = row(2)
        val state = mutableStateOf(HomeUiState(isLoading = false, recentRecords = listOf(first)))
        var clicked = 0L
        compose.setChineseContent { LiZhangTheme(darkTheme = true) {
            HomeContent(state.value, {}, { clicked = it })
        } }
        val list = compose.onNodeWithTag("首页列表")
        list.performScrollToKey(1L)
        snapshot("home-dark")
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { state.value = state.value.copy(recentRecords = listOf(second, first)) }
            compose.mainClock.advanceTimeBy(80)
            compose.runOnUiThread { state.value = state.value.copy(recentRecords = listOf(second)) }
            compose.mainClock.advanceTimeBy(300)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        list.performScrollToKey(2L)
        compose.onNodeWithText("记录样本1").assertDoesNotExist()
        compose.onNodeWithText("记录样本2").assertIsDisplayed().performClick()
        assertEquals(2L, clicked)
        compose.runOnIdle { state.value = state.value.copy(recentRecords = emptyList()) }
        compose.onNodeWithText("记录样本2").assertDoesNotExist()
    }
}
