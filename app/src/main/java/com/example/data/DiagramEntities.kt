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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "diagram_records")
data class DiagramRecord(
    @PrimaryKey val id: String,
    val title: String,
    val category: String = "Diagram",
    val safUri: String? = null,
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
    entities = [DiagramRecord::class, CustomLibraryRecord::class],
    version = 1,
    exportSchema = false,
)
abstract class GraphDeskDatabase : RoomDatabase() {
    abstract fun diagramDao(): DiagramDao
    abstract fun customLibraryDao(): CustomLibraryDao

    companion object {
        @Volatile
        private var INSTANCE: GraphDeskDatabase? = null

        fun getInstance(context: Context): GraphDeskDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GraphDeskDatabase::class.java,
                    "graphdesk_offline.db",
                ).build().also { INSTANCE = it }
            }
    }
}
