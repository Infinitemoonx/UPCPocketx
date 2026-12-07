package com.upcpocket.app.lostfound

import android.content.Context
import com.upcpocket.app.lostfound.ui.LostFoundComposeScreen
import com.upcpocket.app.lostfound.ui.LostFoundDetailScreen
import com.upcpocket.app.plugin.api.Plugin
import com.upcpocket.app.plugin.api.PluginCapability
import com.upcpocket.app.plugin.api.PluginDescriptor
import com.upcpocket.app.plugin.api.PluginId
import com.upcpocket.app.plugin.api.capabilityKey
import com.upcpocket.app.plugin.ui.PluginPage
import com.upcpocket.app.plugin.ui.PluginRouteId
import com.upcpocket.app.plugin.ui.PluginUiContributor
import com.upcpocket.app.plugin.ui.PluginUiRegistry
import com.upcpocket.app.xiaoshizi.auth.InMemoryXiaoshiziAuthRepository
import com.upcpocket.app.xiaoshizi.auth.XIAOSHIZI_AUTH_ROUTE
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziAuthRepository

/** 失物招领插件公开能力的稳定键。 */
object LostFoundCapabilities {
    val store = capabilityKey<LostFoundStore>("lostfound.store")
}

val LOST_FOUND_PLUGIN_ID: PluginId = PluginId.parse("lostfound")
val LOST_FOUND_COMPOSE_ROUTE: PluginRouteId = PluginRouteId.parse("lostfound.compose")
val LOST_FOUND_DETAIL_ROUTE: PluginRouteId = PluginRouteId.parse("lostfound.detail")

/**
 * 小石子失物招领插件：提供图文推文仓库、瀑布流内容组件与发布/详情二级页。
 *
 * 严格不包含评论功能；登录注册由全局 `core:xiaoshizi-auth` 承接。
 */
class LostFoundPlugin(
    context: Context,
    authRepository: XiaoshiziAuthRepository = InMemoryXiaoshiziAuthRepository(),
    private val defaultCampus: suspend () -> LostFoundCampus = { LostFoundCampus.TANGDAOWAN },
    repository: LostFoundRepository = LocalLostFoundRepository(context.applicationContext),
) : Plugin, PluginUiContributor {

    override val descriptor: PluginDescriptor = DESCRIPTOR

    val service: LostFoundService = LostFoundService(
        repository = repository,
        authRepository = authRepository,
    )

    override fun capabilities(): List<PluginCapability> = listOf(
        PluginCapability(LostFoundCapabilities.store, service),
    )

    override val pluginId: PluginId get() = descriptor.id

    override fun contribute(registry: PluginUiRegistry) {
        registry.addPage(
            PluginPage(LOST_FOUND_COMPOSE_ROUTE, LOST_FOUND_PLUGIN_ID) { host ->
                LostFoundComposeScreen(
                    store = service,
                    defaultCampus = defaultCampus,
                    onBack = host::back,
                    onOpenAuth = { host.open(XIAOSHIZI_AUTH_ROUTE) },
                )
            },
        )
        registry.addPage(
            PluginPage(LOST_FOUND_DETAIL_ROUTE, LOST_FOUND_PLUGIN_ID) { host ->
                LostFoundDetailScreen(
                    store = service,
                    onBack = host::back,
                )
            },
        )
    }

    companion object {
        val DESCRIPTOR: PluginDescriptor = PluginDescriptor(
            id = LOST_FOUND_PLUGIN_ID,
            version = "1.0.0",
            capabilities = setOf(LostFoundCapabilities.store.id),
        )
    }
}
