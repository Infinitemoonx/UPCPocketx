package com.upcpocket.app.lostfound

import android.net.Uri
import kotlinx.serialization.Serializable

enum class LostFoundType(val shortLabel: String, val fullLabel: String) {
    LOST("寻物", "寻物启事"),
    FOUND("招领", "失物招领"),
}

enum class LostFoundCampus(val label: String) {
    TANGDAOWAN("唐岛湾"),
    GUZHENKOU("古镇口"),
}

enum class LostFoundStatus(val label: String) {
    OPEN("进行中"),
    RESOLVED("已找到"),
}

@Serializable
data class LostFoundImage(
    val fileName: String,
    val width: Int,
    val height: Int,
) {
    /**
     * 瀑布流封面宽高比，限制在 0.72f..1.35f 之间以兼顾错落感与视觉稳定。
     */
    val aspectRatio: Float
        get() {
            if (width <= 0 || height <= 0) return 0.85f
            return (width.toFloat() / height.toFloat()).coerceIn(0.72f, 1.35f)
        }
}

data class LostFoundPost(
    val id: String,
    val type: LostFoundType,
    val title: String,
    val description: String,
    val campus: LostFoundCampus,
    val location: String,
    val authorUserId: String? = null,
    val authorNickname: String,
    val images: List<LostFoundImage>,
    val status: LostFoundStatus,
    val likeCount: Int,
    val isLiked: Boolean,
    val createdAtMillis: Long,
)

data class NewLostFoundPostInput(
    val type: LostFoundType,
    val title: String,
    val description: String,
    val campus: LostFoundCampus,
    val location: String,
)

data class LostFoundDraftImage(
    val uri: Uri,
)
