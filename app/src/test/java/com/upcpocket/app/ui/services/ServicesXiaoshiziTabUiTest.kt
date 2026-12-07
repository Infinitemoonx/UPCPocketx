package com.upcpocket.app.ui.services

import android.app.Application
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.upcpocket.app.foodreview.FoodReviewService
import com.upcpocket.app.lostfound.LostFoundCampus
import com.upcpocket.app.lostfound.LostFoundPost
import com.upcpocket.app.lostfound.LostFoundService
import com.upcpocket.app.lostfound.LostFoundStatus
import com.upcpocket.app.lostfound.LostFoundStore
import com.upcpocket.app.lostfound.LostFoundType
import com.upcpocket.app.lostfound.NewLostFoundPostInput
import com.upcpocket.app.plugin.ui.LocalDockClearance
import com.upcpocket.app.designsystem.UiStyle
import com.upcpocket.app.ui.theme.UpcPocketTheme
import com.upcpocket.app.xiaoshizi.auth.InMemoryXiaoshiziAuthRepository
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziRegisterRequest
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziUser
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], qualifiers = "w360dp-h800dp", application = Application::class)
class ServicesXiaoshiziTabUiTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `services screen switches between official services and xiaoshizi modules with global auth`() {
        val authRepo = InMemoryXiaoshiziAuthRepository()
        val fakeLostFoundStore = FakeLostFoundStore(
            authRepo = authRepo,
            initialPosts = listOf(
                LostFoundPost(
                    id = "post-1",
                    type = LostFoundType.FOUND,
                    title = "南堂 203 捡到校园卡",
                    description = "白色卡套",
                    campus = LostFoundCampus.TANGDAOWAN,
                    location = "南堂 203",
                    authorUserId = "u1",
                    authorNickname = "热心同学",
                    images = emptyList(),
                    status = LostFoundStatus.OPEN,
                    likeCount = 3,
                    isLiked = false,
                    createdAtMillis = 1_700_000_000_000L,
                ),
            ),
        )
        val fakeFoodStore = FoodReviewService(authRepository = authRepo)
        var openedDetailId: String? = null
        var openedCompose = false
        var openedAuthCount = 0
        var openedFoodStallId: String? = null
        var openedFoodComposeId: String? = null

        rule.setContent {
            UpcPocketTheme {
                CompositionLocalProvider(LocalDockClearance provides 0.dp) {
                    ServicesScreen(
                        entries = emptyList(),
                        pinnedServiceIds = emptySet(),
                        onTogglePin = {},
                        onOpenRoute = {},
                        onOpenOfficialWeb = {},
                        xiaoshiziAuth = authRepo,
                        onOpenXiaoshiziAuth = { openedAuthCount++ },
                        lostFoundStore = fakeLostFoundStore,
                        onOpenLostFoundDetail = { openedDetailId = it },
                        onOpenLostFoundCompose = { openedCompose = true },
                        foodReviewStore = fakeFoodStore,
                        onOpenFoodStallDetail = { openedFoodStallId = it },
                        onOpenFoodReviewCompose = { openedFoodComposeId = it },
                    )
                }
            }
        }

        // 默认选中「校园官方服务」
        rule.onNodeWithText("校园官方服务").assertIsDisplayed()
        rule.onNodeWithText("小石子").assertIsDisplayed()
        rule.onNodeWithText("学习平台").assertIsDisplayed()

        // 切换到「小石子」栏目，展示全局账号入口 + 双模块入口 + 失物招领
        rule.onNodeWithTag("services_tab_xiaoshizi").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("xiaoshizi_auth_entry").assertIsDisplayed()
        rule.onNodeWithText("失物招领").assertIsDisplayed()
        rule.onNodeWithText("美食评价").assertIsDisplayed()
        rule.onNodeWithText("南堂 203 捡到校园卡").assertIsDisplayed()
        rule.onNodeWithText("热心同学").assertIsDisplayed()

        // 未登录点击全局账号入口或失物招领发布按钮应引导至全局登录页
        rule.onNodeWithTag("xiaoshizi_auth_entry").performClick()
        rule.runOnIdle { assertEquals(1, openedAuthCount) }

        rule.onNodeWithTag("lostfound_compose_button").performClick()
        rule.runOnIdle {
            assertEquals(2, openedAuthCount)
            assertFalse(openedCompose)
        }

        // 切换到「美食评价」，未登录点击快捷评价也引导至全局登录页
        rule.onNodeWithTag("xiaoshizi_module_foodreview").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("荟萃苑餐厅").assertIsDisplayed()
        rule.onNodeWithText("查看详情 · 写评价", substring = true)
        rule.onNodeWithTag("foodreview_stall_tdw_hcy_f1_w01").performClick()
        rule.runOnIdle { assertEquals("tdw_hcy_f1_w01", openedFoodStallId) }

        // 全局登录后，两个模块均放行发布与评价
        runBlocking {
            authRepo.register(XiaoshiziRegisterRequest("helper", "pass1234", "热心同学")).getOrThrow()
        }
        rule.waitForIdle()
        rule.onNodeWithText("小石子社区 · 热心同学").assertIsDisplayed()

        // 切回失物招领并点击发布
        rule.onNodeWithTag("xiaoshizi_module_lostfound").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("lostfound_compose_button").performClick()
        rule.runOnIdle { assertTrue(openedCompose) }

        rule.onNodeWithTag("lostfound_card_post-1").performClick()
        rule.runOnIdle { assertEquals("post-1", openedDetailId) }

        // 切回「校园官方服务」
        rule.onNodeWithTag("services_tab_official").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("学习平台").assertIsDisplayed()
    }

    @Test
    fun `opening xiaoshizi tab with real LostFoundService under lody glass renders without crash`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val authRepo = InMemoryXiaoshiziAuthRepository()
        val realLostFoundStore = LostFoundService(context = context, authRepository = authRepo)
        val foodReviewStore = FoodReviewService(authRepository = authRepo)

        rule.setContent {
            UpcPocketTheme(uiStyle = UiStyle.LODY_GLASS) {
                CompositionLocalProvider(LocalDockClearance provides 0.dp) {
                    ServicesScreen(
                        entries = emptyList(),
                        pinnedServiceIds = emptySet(),
                        onTogglePin = {},
                        onOpenRoute = {},
                        onOpenOfficialWeb = {},
                        xiaoshiziAuth = authRepo,
                        onOpenXiaoshiziAuth = {},
                        lostFoundStore = realLostFoundStore,
                        onOpenLostFoundDetail = {},
                        onOpenLostFoundCompose = {},
                        foodReviewStore = foodReviewStore,
                        onOpenFoodStallDetail = {},
                        onOpenFoodReviewCompose = {},
                    )
                }
            }
        }

        rule.onNodeWithTag("services_tab_xiaoshizi").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("失物招领").assertIsDisplayed()
        rule.onNodeWithText("美食评价").assertIsDisplayed()

        rule.onNodeWithTag("xiaoshizi_module_foodreview").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("荟萃苑餐厅").assertIsDisplayed()

        rule.onNodeWithTag("xiaoshizi_module_lostfound").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("失物招领").assertIsDisplayed()
    }

    private class FakeLostFoundStore(
        private val authRepo: InMemoryXiaoshiziAuthRepository,
        initialPosts: List<LostFoundPost>,
    ) : LostFoundStore {
        private val postsFlow = MutableStateFlow(initialPosts)
        private val selectedFlow = MutableStateFlow<String?>(null)

        override val posts: Flow<List<LostFoundPost>> = postsFlow
        override val selectedPostId: StateFlow<String?> = selectedFlow
        override val currentUser: StateFlow<XiaoshiziUser?> = authRepo.currentUser

        override fun selectPost(postId: String?) {
            selectedFlow.value = postId
        }

        override fun observePost(postId: String): Flow<LostFoundPost?> =
            postsFlow.map { list -> list.firstOrNull { it.id == postId } }

        override suspend fun createPost(
            input: NewLostFoundPostInput,
            imageUris: List<Uri>,
        ): Result<LostFoundPost> = Result.failure(UnsupportedOperationException())

        override suspend fun toggleLike(postId: String) = Unit
        override suspend fun setStatus(postId: String, status: LostFoundStatus): Result<Unit> = Result.success(Unit)
        override suspend fun deletePost(postId: String): Result<Unit> = Result.success(Unit)
        override fun canManagePost(post: LostFoundPost): Boolean = false
        override fun resolveImageFile(fileName: String): File? = null
    }
}
