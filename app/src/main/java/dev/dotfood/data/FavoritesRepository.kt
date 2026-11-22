package dev.dotfood.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@Entity(tableName = "favorites")
internal data class FavoriteRecipe(
    @PrimaryKey val id: String,
    val snapshot: String,
    val savedAt: Long
)

@Dao
internal interface FavoritesDao {
    @Query("SELECT * FROM favorites ORDER BY savedAt DESC, id")
    fun observe(): Flow<List<FavoriteRecipe>>

    @Query("SELECT * FROM favorites WHERE id = :id")
    suspend fun find(id: String): FavoriteRecipe?

    @Insert
    suspend fun insert(recipe: FavoriteRecipe)

    @Query("DELETE FROM favorites WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [FavoriteRecipe::class], version = 1, exportSchema = false)
internal abstract class FavoritesDatabase : RoomDatabase() {
    abstract fun favorites(): FavoritesDao
}

internal class FavoritesRepository(context: Context) {
    private val dao = database(context).favorites()
    private val json = Json { ignoreUnknownKeys = true }

    val recipes: Flow<List<Recipe>> = dao.observe().map { rows ->
        rows.map { json.decodeFromString<Recipe>(it.snapshot) }
    }.flowOn(Dispatchers.IO)

    suspend fun find(id: String): Recipe? = withContext(Dispatchers.IO) {
        dao.find(id)?.let { json.decodeFromString<Recipe>(it.snapshot) }
    }

    suspend fun save(recipe: Recipe) = withContext(Dispatchers.IO) {
        dao.insert(FavoriteRecipe(recipe.id, json.encodeToString(recipe), System.currentTimeMillis()))
    }

    suspend fun remove(id: String) = dao.delete(id)

    private companion object {
        private var instance: FavoritesDatabase? = null

        @Synchronized
        fun database(context: Context): FavoritesDatabase =
            instance ?: Room.databaseBuilder(
                context.applicationContext, FavoritesDatabase::class.java, "dotfood-favorites.db"
            ).build().also { instance = it }
    }
}
