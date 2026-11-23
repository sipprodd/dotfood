package dev.dotfood

import dev.dotfood.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FavoritesRepositoryTest {
    private class Rows : FavoritesDao {
        val rows = MutableStateFlow(emptyList<FavoriteRecipe>())
        override fun observe() = rows
        override suspend fun find(id: String) = rows.value.find { it.id == id }
        override suspend fun insert(recipe: FavoriteRecipe) { rows.value += recipe }
        override suspend fun delete(id: String) { rows.value = rows.value.filterNot { it.id == id } }
    }

    private fun row(id: String) = FavoriteRecipe(id,
        """{"id":"$id","name":"Soup","photo":null,"category":null,"area":null,"extra":1}""", 0)

    @Test fun oneBrokenAmongOneHundred() = runBlocking {
        val dao = Rows()
        dao.rows.value = (1..100).map { if (it == 50) row("50").copy(snapshot = "{") else row(it.toString()) }
        val repository = FavoritesRepository(dao)
        val result = repository.recipes.first()
        assertEquals(setOf("50"), result.unreadableIds)
        assertEquals(99, result.recipes.size)
        result.recipes.forEach { (id, recipe) -> assertEquals(recipe, repository.find(id)) }
        assertNull(repository.find("50"))
        assertEquals(100, dao.rows.value.size)
    }

    @Test fun emptyThenMultipleUnreadableSurviveReopeningUntilRemoved() = runBlocking {
        val dao = Rows()
        val repository = FavoritesRepository(dao)
        val empty = repository.recipes.first()
        assertTrue(empty.recipes.isEmpty() && empty.unreadableIds.isEmpty())
        val rows = listOf(row("a").copy(snapshot = "{}"), row("b").copy(snapshot = row("a").snapshot))
        dao.rows.value = rows
        val result = repository.recipes.first()
        assertEquals(setOf("a", "b"), result.unreadableIds)
        val reopened = FavoritesRepository(dao)
        assertEquals(result, reopened.recipes.first())
        assertEquals(rows, dao.rows.value)
        reopened.remove("a")
        assertEquals(setOf("b"), reopened.recipes.first().unreadableIds)
    }
}
