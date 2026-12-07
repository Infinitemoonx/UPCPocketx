package com.upcpocket.app.lostfound

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.upcpocket.app.lostfound.data.LostFoundDatabase
import com.upcpocket.app.lostfound.data.LostFoundImageStore
import com.upcpocket.app.xiaoshizi.auth.InMemoryXiaoshiziAuthRepository
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziLoginRequest
import com.upcpocket.app.xiaoshizi.auth.XiaoshiziRegisterRequest
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31], application = Application::class)
class LostFoundServiceTest {

    private lateinit var db: LostFoundDatabase
    private lateinit var tempDir: File
    private lateinit var imageStore: LostFoundImageStore
    private lateinit var authRepo: InMemoryXiaoshiziAuthRepository
    private lateinit var service: LostFoundService

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        db = Room.inMemoryDatabaseBuilder(context, LostFoundDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "lostfound-test-${System.nanoTime()}").apply { mkdirs() }
        imageStore = LostFoundImageStore(
            directory = tempDir,
            contentResolver = context.contentResolver,
        )
        authRepo = InMemoryXiaoshiziAuthRepository(nowMillis = { 1_700_000_000_000L })
        val repository = LocalLostFoundRepository(
            daoProvider = { db.postDao() },
            imageStoreProvider = { imageStore },
            nowMillis = { 1_700_000_000_000L },
        )
        service = LostFoundService(
            repository = repository,
            authRepository = authRepo,
        )
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun `global auth nickname update syncs historical posts`() = runTest {
        val user = authRepo.register(
            XiaoshiziRegisterRequest(
                username = "Alice_01",
                password = "secret123",
                nickname = "小石子测试",
            ),
        ).getOrThrow().user

        val post = service.createPost(
            input = NewLostFoundPostInput(
                type = LostFoundType.LOST,
                title = "丢失蓝色耳机盒",
                description = "昨晚在图书馆三楼自习室遗失",
                campus = LostFoundCampus.TANGDAOWAN,
                location = "图书馆三楼",
            ),
            imageUris = emptyList(),
        ).getOrThrow()
        assertEquals("小石子测试", post.authorNickname)

        val renamed = authRepo.updateNickname("新昵称同学")
        assertTrue(renamed.isSuccess)
        assertEquals("新昵称同学", service.currentUser.value?.nickname)
        assertEquals("新昵称同学", service.observePost(post.id).first()?.authorNickname)

        authRepo.logout()
        assertNull(service.currentUser.value)

        authRepo.login(XiaoshiziLoginRequest("alice_01", "secret123")).getOrThrow()
        assertEquals(user.id, service.currentUser.value?.id)
    }

    @Test
    fun `createPost requires login, binds author, supports guest like, and restricts manage to author`() = runTest {
        // 未登录发布被拒绝
        val guestCreate = service.createPost(
            input = NewLostFoundPostInput(
                type = LostFoundType.LOST,
                title = "未登录帖子",
                description = "",
                campus = LostFoundCampus.TANGDAOWAN,
                location = "",
            ),
            imageUris = emptyList(),
        )
        assertTrue(guestCreate.isFailure)

        // 作者 A 登录并发布
        val authorA = authRepo.register(
            XiaoshiziRegisterRequest("author_a", "pass1234", "作者A"),
        ).getOrThrow().user
        val created = service.createPost(
            input = NewLostFoundPostInput(
                type = LostFoundType.LOST,
                title = "丢失蓝色耳机盒",
                description = "昨晚在图书馆三楼自习室遗失",
                campus = LostFoundCampus.TANGDAOWAN,
                location = "图书馆三楼",
            ),
            imageUris = emptyList(),
        ).getOrThrow()
        assertEquals(authorA.id, created.authorUserId)
        assertEquals("作者A", created.authorNickname)
        assertTrue(service.canManagePost(created))

        // 退出登录（游客态）：不可管理，但可点赞
        authRepo.logout()
        assertFalse(service.canManagePost(created))
        assertTrue(service.setStatus(created.id, LostFoundStatus.RESOLVED).isFailure)
        assertTrue(service.deletePost(created.id).isFailure)

        service.toggleLike(created.id)
        val liked = service.observePost(created.id).first()!!
        assertTrue(liked.isLiked)
        assertEquals(1, liked.likeCount)

        // 作者 B 登录：不可管理作者 A 的帖子
        authRepo.register(XiaoshiziRegisterRequest("author_b", "pass1234", "作者B")).getOrThrow()
        assertFalse(service.canManagePost(liked))
        assertTrue(service.setStatus(created.id, LostFoundStatus.RESOLVED).isFailure)
        assertTrue(service.deletePost(created.id).isFailure)

        // 切回作者 A：可正常标记找到并删除
        authRepo.login(XiaoshiziLoginRequest("author_a", "pass1234")).getOrThrow()
        assertTrue(service.canManagePost(liked))
        assertTrue(service.setStatus(created.id, LostFoundStatus.RESOLVED).isSuccess)
        assertEquals(LostFoundStatus.RESOLVED, service.observePost(created.id).first()!!.status)

        assertTrue(service.deletePost(created.id).isSuccess)
        assertNull(service.observePost(created.id).first())
        assertTrue(service.posts.first().isEmpty())
    }

    @Test
    fun `createPost saves local image file and deletePost cleans it up`() = runTest {
        authRepo.register(XiaoshiziRegisterRequest("finder_01", "pass1234", "热心同学")).getOrThrow()

        val sourceFile = File(tempDir, "source_sample.png")
        val bmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888)
        FileOutputStream(sourceFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        val result = service.createPost(
            input = NewLostFoundPostInput(
                type = LostFoundType.FOUND,
                title = "捡到一串钥匙",
                description = "已交至门卫处",
                campus = LostFoundCampus.GUZHENKOU,
                location = "古镇口东门",
            ),
            imageUris = listOf(Uri.fromFile(sourceFile)),
        )
        assertTrue(result.isSuccess)
        val post = result.getOrThrow()
        assertEquals(1, post.images.size)

        val savedFile = service.resolveImageFile(post.images.first().fileName)
        assertNotNull(savedFile)
        assertTrue(savedFile!!.exists())

        assertTrue(service.deletePost(post.id).isSuccess)
        assertFalse(savedFile.exists())
    }

    @Test
    fun `createPost rejects blank title`() = runTest {
        authRepo.register(XiaoshiziRegisterRequest("user_01", "pass1234", "同学")).getOrThrow()
        val noTitle = service.createPost(
            input = NewLostFoundPostInput(
                type = LostFoundType.LOST,
                title = "  ",
                description = "",
                campus = LostFoundCampus.TANGDAOWAN,
                location = "",
            ),
            imageUris = emptyList(),
        )
        assertTrue(noTitle.isFailure)
    }

    @Test
    fun `migration 1 to 2 drops contact columns and preserves posts`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lost_found_posts` (
                        `id` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `campus` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `author_nickname` TEXT NOT NULL,
                        `images_json` TEXT NOT NULL,
                        `contact_type` TEXT NOT NULL,
                        `contact_value` TEXT NOT NULL,
                        `contact_note` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `like_count` INTEGER NOT NULL,
                        `is_liked` INTEGER NOT NULL,
                        `created_at_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(callback)
                .build(),
        )
        try {
            val sqlDb = helper.writableDatabase
            sqlDb.execSQL(
                """
                INSERT INTO `lost_found_posts` VALUES (
                    'legacy-1', 'LOST', '旧版帖子', '描述内容', 'TANGDAOWAN', '南堂',
                    '旧同学', '[]', 'WECHAT', 'wx_old', '备注', 'OPEN', 2, 0, 1700000000000
                )
                """.trimIndent(),
            )
            LostFoundDatabase.MIGRATION_1_2.migrate(sqlDb)

            sqlDb.query("SELECT id, title, author_user_id FROM lost_found_posts").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("legacy-1", cursor.getString(0))
                assertEquals("旧版帖子", cursor.getString(1))
                assertTrue(cursor.isNull(2))
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun `migration 2 with legacy users table upgrades to 3 via Room`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "lostfound-v2-legacy.db"
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'legacy_two_entity_v2_hash_mismatch')")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lost_found_posts` (
                        `id` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `campus` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `author_user_id` TEXT,
                        `author_nickname` TEXT NOT NULL,
                        `images_json` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `like_count` INTEGER NOT NULL,
                        `is_liked` INTEGER NOT NULL,
                        `created_at_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lost_found_users` (
                        `id` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `password_hash` TEXT NOT NULL,
                        `nickname` TEXT NOT NULL,
                        `created_at_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_lost_found_users_username` ON `lost_found_users` (`username`)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build(),
        )
        helper.writableDatabase.use { sqlDb ->
            sqlDb.execSQL(
                """
                INSERT INTO `lost_found_posts` VALUES (
                    'legacy-v2-post', 'FOUND', '旧v2拾物帖子', '南堂拾到', 'TANGDAOWAN', '南堂',
                    'u-legacy', '旧v2用户', '[]', 'OPEN', 1, 0, 1700000000000
                )
                """.trimIndent(),
            )
            sqlDb.execSQL(
                """
                INSERT INTO `lost_found_users` VALUES (
                    'u-legacy', 'legacy_user', 'hash', '旧v2用户', 1700000000000
                )
                """.trimIndent(),
            )
        }
        helper.close()

        val migratedDb = Room.databaseBuilder(
            context,
            LostFoundDatabase::class.java,
            dbName,
        )
            .addMigrations(LostFoundDatabase.MIGRATION_1_2, LostFoundDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val posts = migratedDb.postDao().observeAll().first()
            assertEquals(1, posts.size)
            assertEquals("legacy-v2-post", posts.first().id)
            assertEquals("旧v2拾物帖子", posts.first().title)
            assertEquals("u-legacy", posts.first().authorUserId)

            migratedDb.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='lost_found_users'",
            ).use { cursor ->
                assertFalse(cursor.moveToFirst())
            }
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `migration 1 upgrades cleanly to 3 via Room databaseBuilder`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "lostfound-v1-legacy.db"
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lost_found_posts` (
                        `id` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `campus` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `author_nickname` TEXT NOT NULL,
                        `images_json` TEXT NOT NULL,
                        `contact_type` TEXT NOT NULL,
                        `contact_value` TEXT NOT NULL,
                        `contact_note` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `like_count` INTEGER NOT NULL,
                        `is_liked` INTEGER NOT NULL,
                        `created_at_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build(),
        )
        helper.writableDatabase.use { sqlDb ->
            sqlDb.execSQL(
                """
                INSERT INTO `lost_found_posts` VALUES (
                    'legacy-v1-post', 'LOST', '旧v1帖子', '描述内容', 'TANGDAOWAN', '南堂',
                    '旧同学', '[]', 'WECHAT', 'wx_old', '备注', 'OPEN', 2, 0, 1700000000000
                )
                """.trimIndent(),
            )
        }
        helper.close()

        val migratedDb = Room.databaseBuilder(
            context,
            LostFoundDatabase::class.java,
            dbName,
        )
            .addMigrations(LostFoundDatabase.MIGRATION_1_2, LostFoundDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val posts = migratedDb.postDao().observeAll().first()
            assertEquals(1, posts.size)
            assertEquals("legacy-v1-post", posts.first().id)
            assertNull(posts.first().authorUserId)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
