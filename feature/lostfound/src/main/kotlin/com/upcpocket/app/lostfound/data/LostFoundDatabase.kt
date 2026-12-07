package com.upcpocket.app.lostfound.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "lost_found_posts")
data class LostFoundPostEntity(
    @PrimaryKey
    val id: String,
    val type: String,
    val title: String,
    val description: String,
    val campus: String,
    val location: String,
    @ColumnInfo(name = "author_user_id")
    val authorUserId: String? = null,
    @ColumnInfo(name = "author_nickname")
    val authorNickname: String,
    @ColumnInfo(name = "images_json")
    val imagesJson: String,
    val status: String,
    @ColumnInfo(name = "like_count")
    val likeCount: Int,
    @ColumnInfo(name = "is_liked")
    val isLiked: Boolean,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long,
)

@Dao
interface LostFoundDao {
    @Query("SELECT * FROM lost_found_posts ORDER BY created_at_millis DESC")
    fun observeAll(): Flow<List<LostFoundPostEntity>>

    @Query("SELECT * FROM lost_found_posts WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<LostFoundPostEntity?>

    @Query("SELECT * FROM lost_found_posts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LostFoundPostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LostFoundPostEntity)

    @Query("UPDATE lost_found_posts SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE lost_found_posts SET is_liked = :liked, like_count = :likeCount WHERE id = :id")
    suspend fun updateLike(id: String, liked: Boolean, likeCount: Int)

    @Query("UPDATE lost_found_posts SET author_nickname = :nickname WHERE author_user_id = :authorUserId")
    suspend fun updateAuthorNickname(authorUserId: String, nickname: String)

    @Query("DELETE FROM lost_found_posts WHERE id = :id")
    suspend fun deleteById(id: String)
}

/**
 * 小石子失物招领本机数据库，独立于学校账号数据，换号或删号不会清除。
 */
@Database(
    entities = [LostFoundPostEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class LostFoundDatabase : RoomDatabase() {

    abstract fun postDao(): LostFoundDao

    companion object {
        const val DB_NAME = "upcpocket-lostfound.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lost_found_posts_new` (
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
                    INSERT INTO `lost_found_posts_new` (
                        `id`, `type`, `title`, `description`, `campus`, `location`,
                        `author_user_id`, `author_nickname`, `images_json`, `status`,
                        `like_count`, `is_liked`, `created_at_millis`
                    )
                    SELECT
                        `id`, `type`, `title`, `description`, `campus`, `location`,
                        NULL, `author_nickname`, `images_json`, `status`,
                        `like_count`, `is_liked`, `created_at_millis`
                    FROM `lost_found_posts`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `lost_found_posts`")
                db.execSQL("ALTER TABLE `lost_found_posts_new` RENAME TO `lost_found_posts`")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_lost_found_users_username`")
                db.execSQL("DROP TABLE IF EXISTS `lost_found_users`")

                val columns = buildSet {
                    db.query("PRAGMA table_info(`lost_found_posts`)").use { cursor ->
                        val nameIdx = cursor.getColumnIndex("name")
                        while (cursor.moveToNext()) {
                            if (nameIdx >= 0) {
                                add(cursor.getString(nameIdx))
                            }
                        }
                    }
                }
                if ("author_user_id" !in columns ||
                    "contact_type" in columns ||
                    "contact_value" in columns ||
                    "contact_note" in columns
                ) {
                    val authorExpr = if ("author_user_id" in columns) "`author_user_id`" else "NULL"
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `lost_found_posts_new` (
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
                        INSERT INTO `lost_found_posts_new` (
                            `id`, `type`, `title`, `description`, `campus`, `location`,
                            `author_user_id`, `author_nickname`, `images_json`, `status`,
                            `like_count`, `is_liked`, `created_at_millis`
                        )
                        SELECT
                            `id`, `type`, `title`, `description`, `campus`, `location`,
                            $authorExpr, `author_nickname`, `images_json`, `status`,
                            `like_count`, `is_liked`, `created_at_millis`
                        FROM `lost_found_posts`
                        """.trimIndent(),
                    )
                    db.execSQL("DROP TABLE `lost_found_posts`")
                    db.execSQL("ALTER TABLE `lost_found_posts_new` RENAME TO `lost_found_posts`")
                }
            }
        }

        @Volatile
        private var instance: LostFoundDatabase? = null

        fun get(context: Context): LostFoundDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                LostFoundDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                .also { instance = it }
        }
    }
}
