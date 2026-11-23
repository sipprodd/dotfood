package dev.dotfood.data

import android.content.Context
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import dev.dotfood.CraftingProductCatalog
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Entity(tableName = "translations", primaryKeys = ["id", "language"])
internal data class TranslationRow(
    val id: String,
    val language: String,
    val sourceVersion: String,
    val payload: String
)

@Dao
internal interface RecipeTranslationDao {
    @Query("SELECT payload FROM translations WHERE id = :id AND language = :language AND sourceVersion = :version")
    suspend fun read(id: String, language: String, version: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun write(row: TranslationRow)
}

@Database(entities = [TranslationRow::class], version = 1, exportSchema = false)
internal abstract class RecipeTranslationDatabase : RoomDatabase() {
    abstract fun translations(): RecipeTranslationDao
}

internal fun recipeTranslationRepository(context: Context): RecipeTranslationRepository =
    AndroidTranslationRepository.get(context.applicationContext)

@Suppress("DEPRECATION")
internal fun Context.hasTranslationInternet(): Boolean {
    val manager = getSystemService(ConnectivityManager::class.java)
    val active = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    if (!active.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
    if (!active.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true
    // A tunnel can outlive its physical connection and temporarily keep its validated flag.
    return manager.allNetworks.any { network ->
        val capabilities = manager.getNetworkCapabilities(network) ?: return@any false
        !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

private object AndroidTranslationRepository {
    private var instance: RecipeTranslationRepository? = null

    @Synchronized
    fun get(context: Context): RecipeTranslationRepository = instance ?: create(context).also { instance = it }

    private fun create(context: Context): RecipeTranslationRepository {
        val dao = Room.databaseBuilder(
            context, RecipeTranslationDatabase::class.java, "dotfood-translations.db"
        ).build().translations()
        val russian = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(TRANSLATION_LANGUAGE))
        })
        return RecipeTranslationRepository(MlKitRecipeTranslation(), object : RecipeTranslationCache {
            override suspend fun read(id: String, language: String, version: String) =
                dao.read(id, language, version)

            override suspend fun write(id: String, language: String, version: String, payload: String) =
                dao.write(TranslationRow(id, language, version, payload))
        }) { name ->
            CraftingProductCatalog.reliableProduct(name)?.let { russian.getString(it.label) }
        }
    }
}

private class MlKitRecipeTranslation : RecipeTranslationEngine {
    // English is built into ML Kit. Russian is the only remote model for this pair.
    private val russian = TranslateRemoteModel.Builder(TranslateLanguage.RUSSIAN).build()
    private val options = TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.ENGLISH)
        .setTargetLanguage(TranslateLanguage.RUSSIAN)
        .build()

    override suspend fun modelAvailable(): Boolean =
        RemoteModelManager.getInstance().isModelDownloaded(russian).awaitResult()

    override suspend fun downloadModel() {
        try {
            RemoteModelManager.getInstance().download(russian, DownloadConditions.Builder().build()).awaitResult()
        } catch (e: MlKitException) {
            if (e.errorCode == MlKitException.NETWORK_ISSUE) throw TranslationNetworkUnavailable()
            throw e
        }
    }

    override suspend fun <T> withTranslator(block: suspend (suspend (String) -> String) -> T): T {
        val client = Translation.getClient(options)
        try {
            return block { text ->
                if (text.isBlank()) text else client.translate(text).awaitResult().ifBlank { text }
            }
        } finally {
            client.close()
        }
    }
}

private val taskExecutor = Executor(Runnable::run)

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener(taskExecutor) { task ->
        when {
            task.isCanceled -> continuation.cancel()
            task.isSuccessful -> continuation.resume(task.result)
            else -> continuation.resumeWithException(requireNotNull(task.exception))
        }
    }
}
