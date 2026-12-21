package com.example.data

import android.content.Context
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

@Entity(tableName = "folders")
data class FolderRecord(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "diagram_records")
data class DiagramRecord(
    @PrimaryKey val id: String,
    val title: String,
    val category: String = "Diagram",
    val folderId: String? = null,
    val safUri: String? = null,
    val sourceExtension: String = "gdesk",
    val driveFileId: String? = null,
    val driveModifiedTime: String? = null,
    val syncState: String = "LOCAL_ONLY",
    val pageCount: Int = 1,
    val nodeCount: Int = 0,
    val isFavorite: Boolean = false,
    val isTemplate: Boolean = false,
    val modifiedAt: Long = System.currentTimeMillis(),
    val autosaveXml: String,
)

@Entity(tableName = "custom_libraries")
data class CustomLibraryRecord(
    @PrimaryKey val id: String,
    val name: String,
    val itemCount: Int,
    val rawXml: String,
    val importedAt: Long = System.currentTimeMillis(),
)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeAll(): Flow<List<FolderRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderRecord)

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface DiagramDao {
    @Query("SELECT * FROM diagram_records ORDER BY isTemplate ASC, modifiedAt DESC")
    fun observeAll(): Flow<List<DiagramRecord>>

    @Query("SELECT * FROM diagram_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DiagramRecord?

    @Query("SELECT * FROM diagram_records WHERE driveFileId = :driveId LIMIT 1")
    suspend fun getByDriveId(driveId: String): DiagramRecord?

    @Query("SELECT COUNT(*) FROM diagram_records WHERE isTemplate = 1")
    suspend fun countTemplates(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DiagramRecord)

    @Query("UPDATE diagram_records SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE diagram_records SET folderId = :folderId WHERE id = :id")
    suspend fun setFolder(id: String, folderId: String?)

    @Query("UPDATE diagram_records SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: String)

    @Query("DELETE FROM diagram_records WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CustomLibraryDao {
    @Query("SELECT * FROM custom_libraries ORDER BY importedAt DESC")
    fun observeAll(): Flow<List<CustomLibraryRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: CustomLibraryRecord)

    @Query("DELETE FROM custom_libraries WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [DiagramRecord::class, CustomLibraryRecord::class, FolderRecord::class],
    version = 3,
    exportSchema = false,
)
abstract class GraphDeskDatabase : RoomDatabase() {
    abstract fun diagramDao(): DiagramDao
    abstract fun customLibraryDao(): CustomLibraryDao
    abstract fun folderDao(): FolderDao

    companion object {
        @Volatile
        private var INSTANCE: GraphDeskDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE diagram_records ADD COLUMN folderId TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS folders (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE diagram_records ADD COLUMN sourceExtension TEXT NOT NULL DEFAULT 'gdesk'")
            }
        }

        fun getInstance(context: Context): GraphDeskDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GraphDeskDatabase::class.java,
                    "graphdesk_offline.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
