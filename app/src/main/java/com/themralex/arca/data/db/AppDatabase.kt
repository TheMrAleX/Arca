package com.themralex.arca.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.themralex.arca.data.parse.FolderKind

class Converters {
    @TypeConverter fun kindToString(k: FolderKind): String = k.name
    @TypeConverter fun stringToKind(s: String): FolderKind = FolderKind.valueOf(s)
    @TypeConverter fun statusToString(k: FileStatus): String = k.name
    @TypeConverter fun stringToStatus(s: String): FileStatus = FileStatus.valueOf(s)
    @TypeConverter fun fileKindToString(k: FileKind?): String? = k?.name
    @TypeConverter fun stringToFileKind(s: String?): FileKind? = s?.let { FileKind.valueOf(it) }
}

@Database(
    entities = [
        FolderEntity::class, FileEntity::class, MovieEntity::class, ShowEntity::class,
        EpisodeEntity::class, ProgressEntity::class, ProfileEntity::class, FolderRuleEntity::class,
        SearchHistoryEntity::class, MetaEntity::class,
    ],
    version = 6,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6),
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun folders(): FolderDao
    abstract fun files(): FileDao
    abstract fun library(): LibraryDao
    abstract fun progress(): ProgressDao
    abstract fun profiles(): ProfileDao
    abstract fun rules(): RuleDao
    abstract fun search(): SearchDao
    abstract fun meta(): MetaDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "arca.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
