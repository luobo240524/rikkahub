package me.rerere.rikkahub.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import me.rerere.ai.core.TokenUsage
import me.rerere.rikkahub.data.db.dao.AffectDAO
import me.rerere.rikkahub.data.db.dao.ConversationDAO
import me.rerere.rikkahub.data.db.dao.FavoriteDAO
import me.rerere.rikkahub.data.db.dao.FolderDAO
import me.rerere.rikkahub.data.db.dao.GenMediaDAO
import me.rerere.rikkahub.data.db.dao.ManagedFileDAO
import me.rerere.rikkahub.data.db.dao.MemoryDAO
import me.rerere.rikkahub.data.db.dao.MemoryFolderDAO
import me.rerere.rikkahub.data.db.dao.MessageNodeDAO
import me.rerere.rikkahub.data.db.dao.MomentsPostDAO
import me.rerere.rikkahub.data.db.dao.MoodCheckinDAO
import me.rerere.rikkahub.data.db.dao.SecretDAO
import me.rerere.rikkahub.data.db.dao.SocialInteractionDAO
import me.rerere.rikkahub.data.db.dao.AnniversaryDAO
import me.rerere.rikkahub.data.db.dao.TimelineEventDAO
import me.rerere.rikkahub.data.db.dao.VitalsDAO
import me.rerere.rikkahub.data.db.dao.WorkspaceDAO
import me.rerere.rikkahub.data.db.dao.WorldLightDAO
import me.rerere.rikkahub.data.db.dao.WorldLetterDAO
import me.rerere.rikkahub.data.db.dao.WorldPetDAO
import me.rerere.rikkahub.data.db.dao.WorldPetEventDAO
import me.rerere.rikkahub.data.db.dao.WorldPlantDAO
import me.rerere.rikkahub.data.db.dao.WorldFlowerDAO
import me.rerere.rikkahub.data.db.dao.WorldStateDAO
import me.rerere.rikkahub.data.db.dao.WorldThoughtDAO
import me.rerere.rikkahub.data.db.dao.GardenLogDAO
import me.rerere.rikkahub.data.db.dao.InnerWorldDAO
import me.rerere.rikkahub.data.db.entity.AffectEventEntity
import me.rerere.rikkahub.data.db.entity.AffectRelationshipEntity
import me.rerere.rikkahub.data.db.entity.AffectStateEntity
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import me.rerere.rikkahub.data.db.entity.FavoriteEntity
import me.rerere.rikkahub.data.db.entity.FolderEntity
import me.rerere.rikkahub.data.db.entity.GenMediaEntity
import me.rerere.rikkahub.data.db.entity.ManagedFileEntity
import me.rerere.rikkahub.data.db.entity.MemoryFileEntity
import me.rerere.rikkahub.data.db.entity.MemoryFolderEntity
import me.rerere.rikkahub.data.db.entity.MessageNodeEntity
import me.rerere.rikkahub.data.db.entity.MomentsPostEntity
import me.rerere.rikkahub.data.db.entity.MoodCheckinEntity
import me.rerere.rikkahub.data.db.entity.SecretEntity
import me.rerere.rikkahub.data.db.entity.SocialInteractionEntity
import me.rerere.rikkahub.data.db.entity.AnniversaryEntity
import me.rerere.rikkahub.data.db.entity.TimelineEventEntity
import me.rerere.rikkahub.data.db.entity.VitalPulseEntity
import me.rerere.rikkahub.data.db.entity.VitalsStateEntity
import me.rerere.rikkahub.data.db.entity.WorkspaceEntity
import me.rerere.rikkahub.data.db.entity.WorldLightEntity
import me.rerere.rikkahub.data.db.entity.WorldLetterEntity
import me.rerere.rikkahub.data.db.entity.WorldPetEntity
import me.rerere.rikkahub.data.db.entity.WorldPetEventEntity
import me.rerere.rikkahub.data.db.entity.WorldPlantEntity
import me.rerere.rikkahub.data.db.entity.WorldFlowerEntity
import me.rerere.rikkahub.data.db.entity.WorldStateEntity
import me.rerere.rikkahub.data.db.entity.WorldThoughtEntity
import me.rerere.rikkahub.data.db.entity.GardenLogEntity
import me.rerere.rikkahub.data.db.entity.InnerDreamEntity
import me.rerere.rikkahub.data.db.entity.InnerDriveEntity
import me.rerere.rikkahub.data.db.entity.InnerThoughtEntity
import me.rerere.rikkahub.data.db.migrations.Migration_16_17
import me.rerere.rikkahub.data.db.migrations.Migration_22_23
import me.rerere.rikkahub.data.db.migrations.Migration_8_9
import me.rerere.rikkahub.utils.JsonInstant

@Database(
    entities = [
        ConversationEntity::class,
        MemoryFileEntity::class,
        MemoryFolderEntity::class,
        GenMediaEntity::class,
        MessageNodeEntity::class,
        ManagedFileEntity::class,
        FavoriteEntity::class,
        WorkspaceEntity::class,
        FolderEntity::class,
        MoodCheckinEntity::class,
        MomentsPostEntity::class,
        SocialInteractionEntity::class,
        SecretEntity::class,
        TimelineEventEntity::class,
        AnniversaryEntity::class,
        VitalsStateEntity::class,
        VitalPulseEntity::class,
        WorldThoughtEntity::class,
        WorldLightEntity::class,
        WorldLetterEntity::class,
        WorldPlantEntity::class,
        WorldFlowerEntity::class,
        WorldPetEntity::class,
        WorldPetEventEntity::class,
        GardenLogEntity::class,
        WorldStateEntity::class,
        InnerDriveEntity::class,
        InnerThoughtEntity::class,
        InnerDreamEntity::class,
        AffectStateEntity::class,
        AffectEventEntity::class,
        AffectRelationshipEntity::class,
    ],
    version = 46,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9, spec = Migration_8_9::class),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 16, to = 17, spec = Migration_16_17::class),
        AutoMigration(from = 17, to = 18),
        AutoMigration(from = 18, to = 19),
        AutoMigration(from = 19, to = 20),
        AutoMigration(from = 20, to = 21),
        AutoMigration(from = 21, to = 22),
        AutoMigration(from = 22, to = 23, spec = Migration_22_23::class),
        AutoMigration(from = 23, to = 24),
        AutoMigration(from = 24, to = 25),
    ]
)
@TypeConverters(TokenUsageConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDAO

    abstract fun memoryDao(): MemoryDAO

    abstract fun memoryFolderDao(): MemoryFolderDAO

    abstract fun genMediaDao(): GenMediaDAO

    abstract fun messageNodeDao(): MessageNodeDAO

    abstract fun managedFileDao(): ManagedFileDAO

    abstract fun favoriteDao(): FavoriteDAO

    abstract fun workspaceDao(): WorkspaceDAO

    abstract fun folderDao(): FolderDAO

    abstract fun moodCheckinDao(): MoodCheckinDAO

    abstract fun momentsPostDao(): MomentsPostDAO

    abstract fun socialInteractionDao(): SocialInteractionDAO

    abstract fun secretDao(): SecretDAO

    abstract fun timelineEventDao(): TimelineEventDAO

    abstract fun anniversaryDao(): AnniversaryDAO

    abstract fun vitalsDao(): VitalsDAO

    abstract fun worldThoughtDao(): WorldThoughtDAO

    abstract fun worldLightDao(): WorldLightDAO

    abstract fun worldLetterDao(): WorldLetterDAO

    abstract fun worldPlantDao(): WorldPlantDAO

    abstract fun worldFlowerDao(): WorldFlowerDAO

    abstract fun worldPetDao(): WorldPetDAO

    abstract fun worldPetEventDao(): WorldPetEventDAO

    abstract fun gardenLogDao(): GardenLogDAO

    abstract fun worldStateDao(): WorldStateDAO

    abstract fun innerWorldDao(): InnerWorldDAO

    abstract fun affectDao(): AffectDAO
}

object TokenUsageConverter {
    @TypeConverter
    fun fromTokenUsage(usage: TokenUsage?): String {
        return JsonInstant.encodeToString(usage)
    }

    @TypeConverter
    fun toTokenUsage(usage: String): TokenUsage? {
        return JsonInstant.decodeFromString(usage)
    }
}
