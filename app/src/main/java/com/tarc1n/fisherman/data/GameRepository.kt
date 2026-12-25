package com.tarc1n.fisherman.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Local JSON-file repository for analyzed games in app-private storage.
 */
class GameRepository(context: Context) {

    private val appContext = context.applicationContext
    private val gamesDir by lazy { File(appContext.filesDir, "games").apply { mkdirs() } }
    private val json by lazy {
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    private val _games = MutableStateFlow<List<AnalyzedGame>>(emptyList())
    val games: StateFlow<List<AnalyzedGame>> = _games.asStateFlow()

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        val files = gamesDir.listFiles { file -> file.extension == "json" }.orEmpty()
        val loaded = coroutineScope {
            files.map { file ->
                async {
                    runCatching {
                        json.decodeFromString<AnalyzedGame>(file.readText())
                    }.getOrNull()
                }
            }.awaitAll()
        }
            .filterNotNull()
            .sortedByDescending { it.analyzedAtMillis }
        _games.value = loaded
    }

    suspend fun saveGame(game: AnalyzedGame) = withContext(Dispatchers.IO) {
        val file = File(gamesDir, "${game.id}.json")
        file.writeText(json.encodeToString(game))
        _games.value = (_games.value.filterNot { it.id == game.id } + game)
            .sortedByDescending { it.analyzedAtMillis }
    }

    suspend fun deleteGame(id: String) = withContext(Dispatchers.IO) {
        val file = File(gamesDir, "$id.json")
        if (file.exists()) file.delete()
        _games.value = _games.value.filterNot { it.id == id }
    }

    fun findById(id: String): AnalyzedGame? = _games.value.firstOrNull { it.id == id }

    companion object {
        val OPERA_GAME_PGN = """
            [Event "Paris Opera House"]
            [Site "Paris FRA"]
            [Date "1858.11.02"]
            [White "Paul Morphy"]
            [Black "Duke Karl / Count Isouard"]
            [Result "1-0"]
            [Opening "Philidor Defense"]

            1. e4 e5 2. Nf3 d6 3. d4 Bg4 4. dxe5 Bxf3 5. Qxf3 dxe5 6. Bc4 Nf6
            7. Qb3 Qe7 8. Nc3 c6 9. Bg5 b5 10. Nxb5 cxb5 11. Bxb5+ Nbd7
            12. O-O-O Rd8 13. Rxd7 Rxd7 14. Rd1 Qe6 15. Bxd7+ Nxd7 16. Qb8+ Nxb8
            17. Rd8# 1-0
        """.trimIndent()
    }
}
