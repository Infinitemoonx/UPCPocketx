package com.upcpocket.app.ui.services

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.upcpocket.app.data.prefs.PreferredCampus
import com.upcpocket.app.foodreview.FoodCampus
import com.upcpocket.app.foodreview.FoodReviewStore
import com.upcpocket.app.foodreview.ui.FoodReviewFeedContent
import com.upcpocket.app.lostfound.LostFoundStore
import com.upcpocket.app.lostfound.ui.LostFoundFeedContent
import com.upcpocket.app.ui.components.CampusOutlinedButton
import com.upcpocket.app.ui.components.EmptyStateCard
import com.upcpocket.app.ui.components.GlassCard
import com.upcpocket.app.ui.components.GlassNestedSurface
import com.upcpocket.app.ui.components.GlassSurface
import com.upcpocket.app.ui.components.IconBadge
import com.upcpocket.app.ui.components.LocalAdaptiveLayoutInfo
import com.upcpocket.app.ui.components.adaptiveMaxWidth
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziAuthRepository
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziUser
import kotlinx.coroutines.flow.flowOf

internal enum class XiaoshiziModule(val label: String) {
    LOST_FOUND("失物招领"),
    FOOD_REVIEW("美食评价"),
}

/**
 * 「小石子」社区工作区：顶部提供全局社区账号栏与「失物招领」「美食评价」双模块入口卡，
 * 下方承载当前选中模块的独立业务流。
 */
@Composable
internal fun XiaoshiziSection(
    selectedModule: XiaoshiziModule,
    onSelectModule: (XiaoshiziModule) -> Unit,
    preferredCampus: PreferredCampus?,
    lostFoundQuery: String,
    foodReviewQuery: String,
    dockClearance: Dp,
    authRepository: XiaoshiziAuthRepository?,
    lostFoundStore: LostFoundStore?,
    foodReviewStore: FoodReviewStore?,
    onOpenXiaoshiziAuth: () -> Unit,
    onOpenLostFoundDetail: (String) -> Unit,
    onOpenLostFoundCompose: () -> Unit,
    onClearLostFoundSearch: () -> Unit,
    onOpenFoodStallDetail: (String) -> Unit,
    onOpenFoodReviewCompose: (String) -> Unit,
    onClearFoodReviewSearch: () -> Unit,
    onNavigateFrom: (String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val adaptive = LocalAdaptiveLayoutInfo.current
    val currentUser by (authRepository?.currentUser ?: flowOf(null))
        .collectAsStateWithLifecycle(initialValue = null)
    val posts by (lostFoundStore?.posts ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val reviewsMap by (foodReviewStore?.reviewsByStall ?: flowOf(emptyMap()))
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    val totalReviews = reviewsMap.values.sumOf { it.size }

    val defaultFoodCampus = when (preferredCampus) {
        PreferredCampus.GUZHENKOU -> FoodCampus.GUZHENKOU
        PreferredCampus.ALL, PreferredCampus.TANGDAOWAN, null -> FoodCampus.TANGDAOWAN
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        XiaoshiziAccountBar(
            currentUser = currentUser,
            onOpenAuth = {
                onNavigateFrom("services:xiaoshizi:auth", onOpenXiaoshiziAuth)
            },
            modifier = Modifier
                .adaptiveMaxWidth(adaptive.dashboardMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = adaptive.horizontalPadding, vertical = 2.dp),
        )

        Row(
            modifier = Modifier
                .adaptiveMaxWidth(adaptive.dashboardMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = adaptive.horizontalPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            XiaoshiziModuleCard(
                title = XiaoshiziModule.LOST_FOUND.label,
                subtitle = if (lostFoundStore != null) {
                    if (posts.isNotEmpty()) "共 ${posts.size} 条图文" else "校园图文互助"
                } else {
                    "模块未启用"
                },
                icon = Icons.Outlined.FindInPage,
                selected = selectedModule == XiaoshiziModule.LOST_FOUND,
                onClick = { onSelectModule(XiaoshiziModule.LOST_FOUND) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("xiaoshizi_module_lostfound"),
            )
            XiaoshiziModuleCard(
                title = XiaoshiziModule.FOOD_REVIEW.label,
                subtitle = if (foodReviewStore != null) {
                    if (totalReviews > 0) "已评 $totalReviews 条 · 210 窗口" else "5 餐厅 · 210 窗口"
                } else {
                    "模块未启用"
                },
                icon = Icons.Outlined.RestaurantMenu,
                selected = selectedModule == XiaoshiziModule.FOOD_REVIEW,
                onClick = { onSelectModule(XiaoshiziModule.FOOD_REVIEW) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("xiaoshizi_module_foodreview"),
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (selectedModule) {
                XiaoshiziModule.LOST_FOUND -> {
                    if (lostFoundStore != null) {
                        LostFoundFeedContent(
                            store = lostFoundStore,
                            searchQuery = lostFoundQuery,
                            dockClearance = dockClearance,
                            topPadding = 4.dp,
                            showModuleTitle = false,
                            onOpenDetail = { postId ->
                                onNavigateFrom("services:lostfound:$postId") {
                                    onOpenLostFoundDetail(postId)
                                }
                            },
                            onOpenCompose = {
                                onNavigateFrom("services:lostfound:compose", onOpenLostFoundCompose)
                            },
                            onOpenAuth = {
                                onNavigateFrom("services:xiaoshizi:auth", onOpenXiaoshiziAuth)
                            },
                            onClearSearch = onClearLostFoundSearch,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .adaptiveMaxWidth(adaptive.dashboardMaxWidth)
                                .padding(horizontal = adaptive.horizontalPadding, vertical = 16.dp),
                        ) {
                            EmptyStateCard(
                                title = "小石子失物招领暂不可用",
                                subtitle = "当前模块未启用，请稍后重试",
                                icon = Icons.Outlined.Search,
                            )
                        }
                    }
                }

                XiaoshiziModule.FOOD_REVIEW -> {
                    if (foodReviewStore != null) {
                        FoodReviewFeedContent(
                            store = foodReviewStore,
                            defaultCampus = defaultFoodCampus,
                            searchQuery = foodReviewQuery,
                            dockClearance = dockClearance,
                            topPadding = 4.dp,
                            onOpenStallDetail = { stallId ->
                                onNavigateFrom("services:foodreview:$stallId") {
                                    onOpenFoodStallDetail(stallId)
                                }
                            },
                            onOpenCompose = { stallId ->
                                onNavigateFrom("services:foodreview:compose:$stallId") {
                                    onOpenFoodReviewCompose(stallId)
                                }
                            },
                            onOpenAuth = {
                                onNavigateFrom("services:xiaoshizi:auth", onOpenXiaoshiziAuth)
                            },
                            onClearSearch = onClearFoodReviewSearch,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .adaptiveMaxWidth(adaptive.dashboardMaxWidth)
                                .padding(horizontal = adaptive.horizontalPadding, vertical = 16.dp),
                        ) {
                            EmptyStateCard(
                                title = "小石子美食评价暂不可用",
                                subtitle = "当前模块未启用，请稍后重试",
                                icon = Icons.Outlined.RestaurantMenu,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun XiaoshiziAccountBar(
    currentUser: XiaoshiziUser?,
    onOpenAuth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        GlassNestedSurface {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = if (currentUser != null) {
                                "小石子社区 · ${currentUser.nickname}"
                            } else {
                                "小石子社区账号"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (currentUser != null) {
                                "@${currentUser.username} · 已登录失物招领与美食评价"
                            } else {
                                "登录后可发布失物招领、发表美食评价"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    CampusOutlinedButton(
                        onClick = onOpenAuth,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("xiaoshizi_auth_entry"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (currentUser != null) "账号" else "登录 / 注册",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun XiaoshiziModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val border = if (selected) {
        BorderStroke(1.25.dp, primary.copy(alpha = 0.72f))
    } else {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }
    Box(modifier = modifier) {
        GlassNestedSurface {
            GlassSurface(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = border,
                color = if (selected) {
                    primary.copy(alpha = 0.08f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                optical = true,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    IconBadge(
                        icon = icon,
                        contentDescription = null,
                        size = 34.dp,
                        containerColor = if (selected) {
                            primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = if (selected) {
                            primary
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
