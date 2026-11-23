package com.lumora.wallpapers.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.lumora.wallpapers.data.model.Wallpaper
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val id: String,
    val imageUrl: String,
    val thumbUrl: String,
    val width: Int,
    val height: Int,
    val resolution: String,
    val category: String,
    val addedAt: Long,
)

fun FavoriteEntity.toDomain() = Wallpaper(
    id = id,
    imageUrl = imageUrl,
    // Favourites saved by older builds stored the cropped `lg` thumb; upgrade them to `orig`.
    thumbUrl = thumbUrl.replace("/lg/", "/orig/"),
    width = width,
    height = height,
    resolution = resolution,
    category = category,
)

fun Wallpaper.toFavoriteEntity(now: Long = System.currentTimeMillis()) = FavoriteEntity(
    id = id,
    imageUrl = imageUrl,
    thumbUrl = thumbUrl,
    width = width,
    height = height,
    resolution = resolution,
    category = category,
    addedAt = now,
)

@Dao
interface FavoritesDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT id FROM favorites")
    fun observeIds(): Flow<List<String>>

    @Query("SELECT * FROM favorites ORDER BY RANDOM() LIMIT 1")
    suspend fun random(): FavoriteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [FavoriteEntity::class], version = 1, exportSchema = true)
abstract class LumoraDatabase : RoomDatabase() {
    abstract fun favoritesDao(): FavoritesDao
}