package com.dsh.mdwriter.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GroupEntity::class,
        DocumentEntity::class,
        ChatMessageEntity::class,
        VersionEntity::class,
        ReasoningEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun documentDao(): DocumentDao
    abstract fun groupDao(): GroupDao
    abstract fun chatDao(): ChatDao
    abstract fun versionDao(): VersionDao
    abstract fun reasoningDao(): ReasoningDao

    companion object {
        /** v1 → v2：新增思考内容表，不动已有数据 */
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `message_reasoning` (" +
                        "`messageId` INTEGER NOT NULL, " +
                        "`reasoning` TEXT NOT NULL, " +
                        "`seconds` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`messageId`))"
                )
            }
        }

        /** v2 → v3：分组增加颜色列，不动已有数据 */
        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `groups` ADD COLUMN `color` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v3 → v4：聊天消息记录附带图片路径 */
        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `imagePath` TEXT")
            }
        }

        /** v4 → v5：消息记录附件描述（给模型看，不显示） */
        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `attachmentInfo` TEXT")
            }
        }

        /** v5 → v6：记录每条回复的 token 用量 */
        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `usageInfo` TEXT")
            }
        }

        /** v6 → v7：消息附带文件/图片/PDF 的展示信息 */
        private val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `attachmentsJson` TEXT")
            }
        }

        /** v7 → v8：消息附带的联网搜索结果 */
        private val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `webJson` TEXT")
            }
        }

        /** v8 → v9：工具调用痕迹 */
        private val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_messages` ADD COLUMN `toolEventsJson` TEXT")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "markdown_writer.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .fallbackToDestructiveMigration()
                .build()
                .also { INSTANCE = it }
        }
    }
}
