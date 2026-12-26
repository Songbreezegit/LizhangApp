package com.yangsong.lizhang.flow

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.yangsong.lizhang.domain.model.Contact
import com.yangsong.lizhang.domain.model.ContactLedgerSummary
import com.yangsong.lizhang.ui.component.BottomNavBar
import com.yangsong.lizhang.ui.navigation.AppDestination
import com.yangsong.lizhang.ui.screen.ContactsContent
import com.yangsong.lizhang.ui.screen.ReminderAdvanceDialog
import com.yangsong.lizhang.ui.theme.LiZhangTheme
import com.yangsong.lizhang.ui.viewmodel.ContactsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassUiInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val state = mutableStateOf(ContactsUiState(isLoading = false))
    private var manual = 0
    private var imported = 0
    private var contactClicks = 0
    private var backCalls = 0

    private fun start() {
        compose.setChineseContent {
            BackHandler { backCalls++ }
            LiZhangTheme {
                ContactsContent(state.value, {}, {}, { contactClicks++ }, { manual++ },
                    onImportContacts = { imported++ },
                    onEnterSelection = { state.value = state.value.copy(isSelectionMode = true) })
            }
        }
    }
    private fun toggle() = compose.onNodeWithTag("联系人添加菜单").performClick()
    private fun closed() {
        compose.onNodeWithText("手动添加").assertDoesNotExist()
        compose.onNodeWithText("通讯录导入").assertDoesNotExist()
    }

    @Test fun 初始收起再次点击收起() {
        start(); closed(); toggle()
        compose.onNodeWithText("手动添加").assertIsDisplayed()
        compose.onNodeWithText("通讯录导入").assertIsDisplayed()
        toggle(); closed()
    }

    @Test fun 菜单退场立即撤掉旧操作且可以中途重新展开() {
        start()
        toggle()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            toggle()
            compose.mainClock.advanceTimeBy(48)
            closed()
            toggle()
            compose.mainClock.advanceTimeBy(320)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("手动添加").assertIsDisplayed().performClick()
        closed()
        compose.runOnIdle { assertEquals(1, manual); assertEquals(0, imported + contactClicks) }
    }

    @Test fun 外部点击关闭且不触发页面操作() {
        start(); toggle()
        compose.onNodeWithTag("关闭联系人菜单遮罩").performTouchInput { click(Offset(10f, 100f)) }
        closed()
        compose.runOnIdle { assertEquals(0, manual + imported) }
    }

    @Test fun 返回键优先收起菜单() {
        start(); toggle()
        compose.onNodeWithText("手动添加").assertIsDisplayed()
        compose.waitForIdle()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        closed()
        compose.onNodeWithTag("联系人添加菜单").assertIsDisplayed()
        compose.runOnIdle { assertEquals("第一次返回只关闭菜单", 0, backCalls) }
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        compose.runOnIdle { assertEquals("收起后返回交给页面", 1, backCalls) }
    }

    @Test fun 独立窗口菜单保持按钮锚点且真实点击不穿透联系人() {
        state.value = state.value.copy(contacts = (1L..30L).map {
            ContactLedgerSummary(Contact(it, "虚构联系人$it"), 0, 0)
        })
        start()
        val collapsed = compose.onNodeWithTag("联系人添加菜单").fetchSemanticsNode().clippedBoundsOnScreen()
        toggle()
        compose.onNodeWithTag("联系人添加菜单").assert(hasAnyAncestor(isPopup()))
        compose.onNodeWithText("手动添加").assert(hasAnyAncestor(isPopup()))
        val expanded = compose.onNodeWithTag("联系人添加菜单").fetchSemanticsNode().clippedBoundsOnScreen()
        assertEquals("展开后右侧锚点保持", collapsed.right, expanded.right, 1f)
        assertEquals("展开后底部锚点保持", collapsed.bottom, expanded.bottom, 1f)
        val action = compose.onNodeWithText("手动添加").fetchSemanticsNode().clippedBoundsOnScreen()
        assertTrue("操作位于关闭按钮上方", action.bottom <= expanded.top + 1f)
        compose.onNodeWithText("手动添加").performTouchInput { click() }
        closed()
        compose.runOnIdle {
            assertEquals("只执行一次手动添加", 1, manual)
            assertEquals("未触发通讯录导入", 0, imported)
            assertEquals("未穿透到背景联系人", 0, contactClicks)
        }
    }

    @Test fun 两个操作分别回调并自动收起() {
        start(); toggle()
        compose.onNodeWithText("手动添加").performClick(); closed()
        compose.runOnIdle { assertEquals(1, manual); assertEquals(0, imported) }
        toggle(); compose.onNodeWithText("通讯录导入").performClick(); closed()
        compose.runOnIdle { assertEquals(1, manual); assertEquals(1, imported) }
    }

    @Test fun 进入管理隐藏菜单退出不恢复展开() {
        start(); toggle()
        compose.runOnIdle { state.value = state.value.copy(isSelectionMode = true) }
        closed(); compose.onNodeWithTag("联系人添加菜单").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(isSelectionMode = false) }
        closed(); compose.onNodeWithTag("联系人添加菜单").assertIsDisplayed()
    }

    @Test fun 千条联系人懒加载且最后一条可见可点击() {
        var clicked = 0L
        val contacts = (1L..1000L).map { ContactLedgerSummary(Contact(it, "虚构测试$it"), 0, 0) }
        compose.setChineseContent { LiZhangTheme {
            ContactsContent(ContactsUiState(contacts = contacts, isLoading = false), {}, {}, { clicked = it }, {})
        } }
        compose.onNodeWithText("虚构测试1000").assertDoesNotExist()
        compose.onNodeWithTag("联系人列表").performScrollToKey(1000L)
        compose.onNodeWithText("虚构测试1000").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1000L, clicked) }
    }

    @Test fun 提醒日期四项仍返回原天数() {
        val selected = mutableStateOf(0)
        compose.setChineseContent { LiZhangTheme {
            ReminderAdvanceDialog(selected.value, {}, { selected.value = it })
        } }
        listOf("当天提醒" to 0, "提前 1 天" to 1, "提前 3 天" to 3, "提前 7 天" to 7).forEach { (label, days) ->
            compose.onNodeWithText(label).performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(days, selected.value) }
        }
    }

    @Test fun 底部四个入口选中状态及重复点击不重复导航() {
        val destination = mutableStateOf<AppDestination>(AppDestination.Home)
        var clicks = 0
        compose.setChineseContent { LiZhangTheme { BottomNavBar(destination.value, { destination.value = it; clicks++ }, hazeState = dev.chrisbanes.haze.rememberHazeState(blurEnabled = false)) } }
        listOf("联系人" to AppDestination.Contacts, "记一笔" to AppDestination.AddGift,
            "我的" to AppDestination.Settings, "首页" to AppDestination.Home).forEach { (label, route) ->
            compose.onNodeWithContentDescription(label).performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(route, destination.value) }
        }
        compose.onNodeWithContentDescription("首页").performClick()
        compose.runOnIdle { assertEquals(4, clicks) }
    }
}
