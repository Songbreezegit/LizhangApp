package com.yangsong.lizhang.performance

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yangsong.lizhang.data.local.LiZhangDatabase
import com.yangsong.lizhang.data.local.entity.ContactEntity
import com.yangsong.lizhang.data.local.entity.GiftRecordEntity
import com.yangsong.lizhang.data.repository.RoomContactRepository
import com.yangsong.lizhang.data.repository.RoomGiftRecordRepository
import com.yangsong.lizhang.domain.model.EventType
import com.yangsong.lizhang.domain.model.GiftDirection
import com.yangsong.lizhang.domain.repository.GiftRecordRepository
import com.yangsong.lizhang.flow.setChineseContent
import com.yangsong.lizhang.ui.screen.ContactDetailScreen
import com.yangsong.lizhang.ui.theme.LiZhangTheme
import com.yangsong.lizhang.ui.viewmodel.ContactDetailViewModel
import com.yangsong.lizhang.ui.viewmodel.SearchViewModel
import com.yangsong.lizhang.ui.viewmodel.StatisticsViewModel
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 对照测试只用合成数据。耗时包含测试框架同步，日志仅输出数量和毫秒。 */
@RunWith(AndroidJUnit4::class)
class LedgerInteractionBenchmark {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), LiZhangDatabase::class.java,
    ).build()
    private val gifts = RoomGiftRecordRepository(db.giftRecordDao())

    @After fun close() = db.close()

    @Test fun 联系人往来首屏() = runBlocking {
        seed(300)
        val detail = ContactDetailViewModel(1L, RoomContactRepository(db.contactDao()), gifts)
        val subscription = launch { detail.uiState.collect {} }
        val ready = detail.uiState.first { !it.isLoading }
        assertEquals(300, ready.records.size)
        val generation = mutableIntStateOf(0)
        compose.setChineseContent {
            LiZhangTheme {
                key(generation.intValue) {
                    ContactDetailScreen(detail, {}, {}, {}, {})
                }
            }
        }
        compose.waitForIdle()
        val samples = List(6) {
            val start = SystemClock.elapsedRealtimeNanos()
            compose.runOnUiThread { generation.intValue++ }
            compose.waitForIdle()
            (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
        }.drop(1)
        val matches = compose.onAllNodesWithText(NAME, useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(matches > 2)
        Log.i(TAG, "详情首屏同名文本数=$matches，重建耗时毫秒=$samples")
        subscription.cancel()
        detail.viewModelScope.cancel()
    }

    @Test fun 跨年统计与空搜索() = runBlocking {
        seed(5000)
        val samples = List(6) {
            val start = SystemClock.elapsedRealtimeNanos()
            val stats = StatisticsViewModel(gifts, now = { date(2026) })
            val result = stats.uiState.first { !it.isLoading }
            val millis = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
            assertEquals(listOf(2026, 2025, 2024, 2023, 2022), result.years)
            assertEquals(1000L, result.received + result.given)
            stats.viewModelScope.cancel()
            millis
        }.drop(1)
        val rows = AtomicInteger()
        val search = SearchViewModel(object : GiftRecordRepository by gifts {
            override fun observeSearch(query: String) =
                gifts.observeSearch(query).onEach { rows.addAndGet(it.size) }
        })
        val subscription = launch { search.uiState.collect {} }
        delay(1500)
        Log.i(TAG, "统计首个有效结果耗时毫秒=$samples，空搜索读取行数=$rows")
        subscription.cancel()
        search.viewModelScope.cancel()
    }

    private suspend fun seed(count: Int) {
        db.contactDao().insert(ContactEntity(id = 1, name = NAME))
        db.giftRecordDao().insertAll(List(count) { index ->
            GiftRecordEntity(
                contactId = 1, amountInCents = 1, eventType = EventType.OTHER,
                eventDate = date(2026 - index % 5) + index * 1000L,
                direction = GiftDirection.entries[index % 2], createdTime = index.toLong(),
            )
        })
    }

    private fun date(year: Int) = LocalDate.of(year, 6, 1)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private companion object {
        const val NAME = "虚拟样本"
        const val TAG = "LedgerBenchmark"
    }
}
