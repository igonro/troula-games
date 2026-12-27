package io.github.igonro.troulagames

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Un personaje guardado con su nombre. [group] solo sirve para ordenar los de un archivo. */
data class Character(val name: String, val look: Avatar, val group: String = "")

private const val FILE_TYPE = "troula-characters"
private const val MAX_IN_FILE = 500

/** El que se ve igual que [look], si lo hay. */
fun List<Character>.like(look: Avatar) = look.visible.let { seen -> find { it.look.visible == seen } }

/** Con los de [others] que aún no estaban. */
fun List<Character>.adding(others: List<Character>) = others.fold(this) { all, one -> if (all.like(one.look) == null) all + one else all }

fun writeCharacters(characters: List<Character>): String = JSONObject().put("type", FILE_TYPE).put("version", 1)
    .put("characters", JSONArray(characters.map { JSONObject().put("name", it.name).apply { if (it.group.isNotEmpty()) put("group", it.group) }.put("look", it.look.code) }))
    .toString(1)

/** Los personajes de un archivo, sin los que no se entienden, o nada si no es de los nuestros. */
fun readCharacters(text: String): List<Character>? = runCatching {
    val file = JSONObject(text)
    require(file.getString("type") == FILE_TYPE)
    val list = file.getJSONArray("characters")
    (0 until minOf(list.length(), MAX_IN_FILE)).mapNotNull { index ->
        val one = list.optJSONObject(index) ?: return@mapNotNull null
        Character(cleanName(one.optString("name")).ifEmpty { "?" }, Avatar.parse(one.optString("look")) ?: return@mapNotNull null, one.optString("group").take(40))
    }
}.getOrNull()

/** Los que trae la aplicación. */
fun exampleCharacters(context: Context) = context.resources.openRawResource(R.raw.personajes).bufferedReader().use { readCharacters(it.readText()) }.orEmpty()
