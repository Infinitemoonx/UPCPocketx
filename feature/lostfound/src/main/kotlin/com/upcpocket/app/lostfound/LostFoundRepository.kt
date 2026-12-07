package com.upcpocket.app.lostfound

import android.content.Context
import android.net.Uri
import com.upcpocket.app.lostfound.data.LostFoundDao
import com.upcpocket.app.lostfound.data.LostFoundDatabase
import com.upcpocket.app.lostfound.data.LostFoundImageStore
import com.upcpocket.app.lostfound.data.LostFoundPostEntity
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziUser
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 失物招领数据仓库契约，与美食评价 `FoodReviewRepository` 保持对称设计。
 *
 * 当前由本机 Room + 私有图片存储实现；后端就绪后可直接替换为远端 HTTP 实现。
 */
interface LostFoundRepository {
    val posts: Flow<List<LostFoundPost>>

    fun observePost(postId: String): Flow<LostFoundPost?>
    suspend fun createPost(author: XiaoshiziUser, input: NewLostFoundPostInput, imageUris: List<Uri>): Result<LostFoundPost>
    suspend fun toggleLike(postId: String)
    suspend fun setStatus(postId: String, requesterUserId: String, status: LostFoundStatus): Result<Unit>
    suspend fun deletePost(postId: String, requesterUserId: String): Result<Unit>
    suspend fun updateAuthorNickname(userId: String, nickname: String)
    fun resolveImageFile(fileName: String): File?
}

class LocalLostFoundRepository internal constructor(
    private val daoProvider: () -> LostFoundDao,
    private val imageStoreProvider: () -> LostFoundImageStore,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) : LostFoundRepository {

    constructor(context: Context) : this(
        daoProvider = { LostFoundDatabase.get(context.applicationContext).postDao() },
        imageStoreProvider = { LostFoundImageStore(context.applicationContext) },
    )

    private val dao: LostFoundDao by lazy(daoProvider)
    private val imageStore: LostFoundImageStore by lazy(imageStoreProvider)

    override val posts: Flow<List<LostFoundPost>>
        get() = dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observePost(postId: String): Flow<LostFoundPost?> =
        dao.observeById(postId).map { it?.toDomain() }

    override suspend fun createPost(
        author: XiaoshiziUser,
        input: NewLostFoundPostInput,
        imageUris: List<Uri>,
    ): Result<LostFoundPost> = runCatching {
        val title = input.title.trim()
        require(title.isNotBlank()) { "请填写标题" }

        val limitedUris = imageUris.take(LostFoundService.MAX_IMAGES)
        val savedImages = mutableListOf<LostFoundImage>()
        for (uri in limitedUris) {
            val saved = imageStore.importFromUri(uri)
            if (saved != null) {
                savedImages += saved
            }
        }
        if (limitedUris.isNotEmpty() && savedImages.isEmpty()) {
            error("图片读取失败，请重新选择图片")
        }

        val id = UUID.randomUUID().toString()
        val createdAt = nowMillis()
        val post = LostFoundPost(
            id = id,
            type = input.type,
            title = title,
            description = input.description.trim(),
            campus = input.campus,
            location = input.location.trim(),
            authorUserId = author.id,
            authorNickname = author.nickname,
            images = savedImages,
            status = LostFoundStatus.OPEN,
            likeCount = 0,
            isLiked = false,
            createdAtMillis = createdAt,
        )
        try {
            dao.insert(post.toEntity())
        } catch (t: Throwable) {
            imageStore.deleteFiles(savedImages.map { it.fileName })
            throw t
        }
        post
    }

    override suspend fun toggleLike(postId: String) {
        val current = dao.getById(postId) ?: return
        val nextLiked = !current.isLiked
        val nextCount = if (nextLiked) current.likeCount + 1 else (current.likeCount - 1).coerceAtLeast(0)
        dao.updateLike(id = postId, liked = nextLiked, likeCount = nextCount)
    }

    override suspend fun setStatus(
        postId: String,
        requesterUserId: String,
        status: LostFoundStatus,
    ): Result<Unit> = runCatching {
        val current = dao.getById(postId)
            ?: throw IllegalStateException("推文不存在或已删除")
        check(current.authorUserId == null || current.authorUserId == requesterUserId) {
            "仅发布者可操作此推文"
        }
        dao.updateStatus(id = postId, status = status.name)
    }

    override suspend fun deletePost(
        postId: String,
        requesterUserId: String,
    ): Result<Unit> = runCatching {
        val current = dao.getById(postId)
            ?: throw IllegalStateException("推文不存在或已删除")
        check(current.authorUserId == null || current.authorUserId == requesterUserId) {
            "仅发布者可操作此推文"
        }
        val images = decodeImages(current.imagesJson)
        dao.deleteById(postId)
        imageStore.deleteFiles(images.map { it.fileName })
    }

    override suspend fun updateAuthorNickname(userId: String, nickname: String) {
        dao.updateAuthorNickname(userId, nickname)
    }

    override fun resolveImageFile(fileName: String): File? = imageStore.resolveFile(fileName)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        private fun encodeImages(images: List<LostFoundImage>): String =
            json.encodeToString(images)

        private fun decodeImages(raw: String): List<LostFoundImage> =
            runCatching { json.decodeFromString<List<LostFoundImage>>(raw) }.getOrDefault(emptyList())

        private fun LostFoundPost.toEntity(): LostFoundPostEntity = LostFoundPostEntity(
            id = id,
            type = type.name,
            title = title,
            description = description,
            campus = campus.name,
            location = location,
            authorUserId = authorUserId,
            authorNickname = authorNickname,
            imagesJson = encodeImages(images),
            status = status.name,
            likeCount = likeCount,
            isLiked = isLiked,
            createdAtMillis = createdAtMillis,
        )

        private fun LostFoundPostEntity.toDomain(): LostFoundPost = LostFoundPost(
            id = id,
            type = enumValueOrDefault(type, LostFoundType.LOST),
            title = title,
            description = description,
            campus = enumValueOrDefault(campus, LostFoundCampus.TANGDAOWAN),
            location = location,
            authorUserId = authorUserId,
            authorNickname = authorNickname,
            images = decodeImages(imagesJson),
            status = enumValueOrDefault(status, LostFoundStatus.OPEN),
            likeCount = likeCount.coerceAtLeast(0),
            isLiked = isLiked,
            createdAtMillis = createdAtMillis,
        )

        private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String, default: T): T =
            enumValues<T>().firstOrNull { it.name == raw } ?: default
    }
}
