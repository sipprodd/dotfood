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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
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

internal data class FavoriteSnapshots(
    val recipes: Map<String, Recipe>,
    val unreadableIds: Set<String>
)

internal class FavoritesRepository(private val dao: FavoritesDao) {
    constructor(context: Context) : this(database(context).favorites())

    private val json = Json { ignoreUnknownKeys = true }

    private data class DecodedSnapshot(val json: String, val recipe: Recipe?)

    val recipes: Flow<FavoriteSnapshots> = flow {
        // Cache belongs to this collector, and only contains rows from its latest emission.
        var previous = emptyMap<String, DecodedSnapshot>()
        dao.observe().collect { rows ->
            val current = HashMap<String, DecodedSnapshot>(rows.size)
            val recipes = linkedMapOf<String, Recipe>()
            val unreadable = linkedSetOf<String>()
            for (row in rows) {
                coroutineContext.ensureActive()
                val decoded = previous[row.id]?.takeIf { it.json == row.snapshot }
                    ?: DecodedSnapshot(row.snapshot, decode(row))
                current[row.id] = decoded
                val recipe = decoded.recipe
                if (recipe == null) unreadable.add(row.id) else recipes[row.id] = recipe
            }
            previous = current
            emit(FavoriteSnapshots(recipes, unreadable))
        }
    }.flowOn(Dispatchers.IO)

    private fun decode(row: FavoriteRecipe): Recipe? = try {
        json.decodeFromString<Recipe>(row.snapshot).takeIf { it.id == row.id }
    } catch (_: SerializationException) {
        null
    }

    suspend fun find(id: String): Recipe? = withContext(Dispatchers.IO) {
        dao.find(id)?.let(::decode)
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
