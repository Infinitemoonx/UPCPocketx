package com.upcpocket.app.lostfound

import android.content.Context
import android.net.Uri
import com.upcpocket.app.xiaoshizi.auth.InMemoryXiaoshiziAuthRepository
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziAuthRepository
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziUser
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 小石子失物招领公开能力接口。
 *
 * 严格不包含评论相关方法或字段；认证状态由全局 [XiaoshiziAuthRepository] 提供。
 */
interface LostFoundStore {
    val posts: Flow<List<LostFoundPost>>
    val selectedPostId: StateFlow<String?>
    val currentUser: StateFlow<XiaoshiziUser?>

    fun selectPost(postId: String?)
    fun observePost(postId: String): Flow<LostFoundPost?>
    suspend fun createPost(input: NewLostFoundPostInput, imageUris: List<Uri>): Result<LostFoundPost>
    suspend fun toggleLike(postId: String)
    suspend fun setStatus(postId: String, status: LostFoundStatus): Result<Unit>
    suspend fun deletePost(postId: String): Result<Unit>
    fun canManagePost(post: LostFoundPost): Boolean

    fun resolveImageFile(fileName: String): File?
}

class LostFoundService(
    private val repository: LostFoundRepository,
    private val authRepository: XiaoshiziAuthRepository = InMemoryXiaoshiziAuthRepository(),
) : LostFoundStore {

    constructor(
        context: Context,
        authRepository: XiaoshiziAuthRepository = InMemoryXiaoshiziAuthRepository(),
    ) : this(
        repository = LocalLostFoundRepository(context.applicationContext),
        authRepository = authRepository,
    )

    init {
        authRepository.addNicknameListener { userId, nickname ->
            repository.updateAuthorNickname(userId, nickname)
        }
    }

    private val _selectedPostId = MutableStateFlow<String?>(null)
    override val selectedPostId: StateFlow<String?> = _selectedPostId.asStateFlow()

    override val currentUser: StateFlow<XiaoshiziUser?>
        get() = authRepository.currentUser

    override val posts: Flow<List<LostFoundPost>>
        get() = repository.posts

    override fun selectPost(postId: String?) {
        _selectedPostId.value = postId
    }

    override fun observePost(postId: String): Flow<LostFoundPost?> =
        repository.observePost(postId)

    override suspend fun createPost(
        input: NewLostFoundPostInput,
        imageUris: List<Uri>,
    ): Result<LostFoundPost> {
        val user = currentUser.value
            ?: return Result.failure(IllegalStateException("请先登录后再发布"))
        return repository.createPost(user, input, imageUris)
    }

    override suspend fun toggleLike(postId: String) {
        repository.toggleLike(postId)
    }

    override suspend fun setStatus(postId: String, status: LostFoundStatus): Result<Unit> {
        val user = currentUser.value
            ?: return Result.failure(IllegalStateException("请先登录"))
        return repository.setStatus(postId, user.id, status)
    }

    override suspend fun deletePost(postId: String): Result<Unit> {
        val user = currentUser.value
            ?: return Result.failure(IllegalStateException("请先登录"))
        return repository.deletePost(postId, user.id).also { result ->
            if (result.isSuccess && _selectedPostId.value == postId) {
                _selectedPostId.value = null
            }
        }
    }

    override fun canManagePost(post: LostFoundPost): Boolean {
        val user = currentUser.value ?: return false
        return post.authorUserId == null || post.authorUserId == user.id
    }

    override fun resolveImageFile(fileName: String): File? = repository.resolveImageFile(fileName)

    companion object {
        const val MAX_IMAGES = 6
    }
}
