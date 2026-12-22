package io.github.igonro.troulagames

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject

private const val DATA_MARK = "/*DATA*/null"

/** Textos que usa la página, con el mismo nombre que en la aplicación. */
@VisibleForTesting
val WebStrings = mapOf(
    "aldea_dawn" to R.string.aldea_dawn,
    "aldea_day" to R.string.aldea_day,
    "aldea_debate" to R.string.aldea_debate,
    "aldea_died" to R.string.aldea_died,
    "aldea_hunter_help" to R.string.aldea_hunter_help,
    "aldea_hunter_title" to R.string.aldea_hunter_title,
    "aldea_mates" to R.string.aldea_mates,
    "aldea_night" to R.string.aldea_night,
    "aldea_nobody" to R.string.aldea_nobody,
    "aldea_nobody_died" to R.string.aldea_nobody_died,
    "aldea_nobody_out" to R.string.aldea_nobody_out,
    "aldea_not_wolf" to R.string.aldea_not_wolf,
    "aldea_role_of" to R.string.aldea_role_of,
    "aldea_room_secret" to R.string.aldea_room_secret,
    "aldea_room_shoot" to R.string.aldea_room_shoot,
    "aldea_see_role" to R.string.aldea_see_role,
    "aldea_shot" to R.string.aldea_shot,
    "aldea_sleeping" to R.string.aldea_sleeping,
    "aldea_village_wins" to R.string.aldea_village_wins,
    "aldea_vote" to R.string.aldea_vote,
    "aldea_votes_missing" to R.string.aldea_votes_missing,
    "aldea_was" to R.string.aldea_was,
    "aldea_wolves_win" to R.string.aldea_wolves_win,
    "aldea_you_are_out" to R.string.aldea_you_are_out,
    "caos_button" to R.string.caos_button,
    "caos_end" to R.string.caos_end,
    "caos_hull" to R.string.caos_hull,
    "caos_level" to R.string.caos_level,
    "caos_next_level" to R.string.caos_next_level,
    "caos_press" to R.string.caos_press,
    "caos_reached" to R.string.caos_reached,
    "caos_ready" to R.string.caos_ready,
    "caos_set" to R.string.caos_set,
    "caos_turn_off" to R.string.caos_turn_off,
    "caos_turn_on" to R.string.caos_turn_on,
    "categorias_review" to R.string.categorias_review,
    "categorias_stop" to R.string.categorias_stop,
    "categorias_stopped" to R.string.categorias_stopped,
    "categorias_time_up" to R.string.categorias_time_up,
    "close" to R.string.close,
    "connect_name" to R.string.connect_name,
    "cooperative_end" to R.string.cooperative_end,
    "dibuja_change" to R.string.dibuja_change,
    "dibuja_draws" to R.string.dibuja_draws,
    "dibuja_guess" to R.string.dibuja_guess,
    "dibuja_guessed" to R.string.dibuja_guessed,
    "done" to R.string.done,
    "drawing" to R.string.drawing,
    "game_how_to_play" to R.string.game_how_to_play,
    "hit" to R.string.hit,
    "host_continues" to R.string.host_continues,
    "impostor_guess_right" to R.string.impostor_guess_right,
    "impostor_guess_wrong" to R.string.impostor_guess_wrong,
    "join_enter" to R.string.join_enter,
    "lobby_guest" to R.string.lobby_guest,
    "lobby_host" to R.string.lobby_host,
    "lobby_players" to R.string.lobby_players,
    "miss" to R.string.miss,
    "pista_clue" to R.string.pista_clue,
    "pista_guess" to R.string.pista_guess,
    "pista_guesser" to R.string.pista_guesser,
    "pista_none" to R.string.pista_none,
    "pista_one_word" to R.string.pista_one_word,
    "pista_review_help" to R.string.pista_review_help,
    "pista_reviewing" to R.string.pista_reviewing,
    "pista_same_word" to R.string.pista_same_word,
    "pista_show" to R.string.pista_show,
    "pista_you_guess" to R.string.pista_you_guess,
    "rebano_answer" to R.string.rebano_answer,
    "rebano_black_sheep" to R.string.rebano_black_sheep,
    "rebano_help" to R.string.rebano_help,
    "respuestas_lie" to R.string.respuestas_lie,
    "respuestas_too_good" to R.string.respuestas_too_good,
    "respuestas_truth" to R.string.respuestas_truth,
    "respuestas_vote" to R.string.respuestas_vote,
    "respuestas_voters" to R.string.respuestas_voters,
    "respuestas_write" to R.string.respuestas_write,
    "respuestas_write_help" to R.string.respuestas_write_help,
    "room_closed" to R.string.room_closed,
    "room_connecting" to R.string.room_connecting,
    "room_full" to R.string.room_full,
    "room_reconnecting" to R.string.room_reconnecting,
    "room_unreachable" to R.string.room_unreachable,
    "room_wait_game" to R.string.room_wait_game,
    "room_waiting" to R.string.room_waiting,
    "round" to R.string.round,
    "round_of" to R.string.round_of,
    "send" to R.string.send,
    "sintonia_max" to R.string.sintonia_max,
    "telefono_chain" to R.string.telefono_chain,
    "telefono_idea" to R.string.telefono_idea,
    "telefono_phrase" to R.string.telefono_phrase,
    "telefono_step" to R.string.telefono_step,
    "telefono_what" to R.string.telefono_what,
    "telefono_write" to R.string.telefono_write,
    "tie" to R.string.tie,
    "undo" to R.string.undo,
    "web_leave" to R.string.web_leave,
    "web_off" to R.string.web_off,
    "web_on" to R.string.web_on,
    "web_replaced" to R.string.web_replaced,
    "web_welcome" to R.string.web_welcome,
    "winner" to R.string.winner,
)

@VisibleForTesting
val WebPlurals = mapOf(
    "caos_total" to R.plurals.caos_total,
    "categorias_objections" to R.plurals.categorias_objections,
    "hits" to R.plurals.hits,
)

/** Listas que siguen el orden de [AldeaRole]. */
@VisibleForTesting
val WebRoleTexts = mapOf(
    "aldea_role_help" to R.array.aldea_role_help,
    "aldea_roles" to R.array.aldea_roles,
    "aldea_room_night" to R.array.aldea_room_night,
)

/** Archivos de la versión para el navegador, con la que se entra en una sala sin instalar la aplicación. */
@SuppressLint("ResourceType") // La tipografía también es un archivo y se puede leer tal cual.
fun webFile(context: Context, path: String): WebFile? = when (path) {
    "/" -> WebFile("text/html; charset=utf-8", webPage(context.resources).toByteArray())
    "/letra.ttf" -> WebFile("font/ttf", context.resources.openRawResource(R.font.lilita_one).use { it.readBytes() })
    else -> null
}

private fun webPage(resources: Resources): String {
    val page = resources.openRawResource(R.raw.web).bufferedReader().use { it.readText() }
    // Sin «<» no se puede cerrar la etiqueta del código por accidente.
    return page.replace(DATA_MARK, webData(resources).toString().replace("<", "\\u003c"))
}

private fun webData(resources: Resources): JSONObject {
    val texts = JSONObject()
    WebStrings.forEach { (name, id) -> texts.put(name, resources.getString(id)) }
    WebPlurals.forEach { (name, id) -> texts.put(name, JSONArray(listOf(1, 2).map { resources.getQuantityString(id, it) })) }
    WebRoleTexts.forEach { (name, id) -> texts.put(name, JSONObject(AldeaRole.entries.map { it.name }.zip(resources.getStringArray(id)).toMap())) }
    val games = JSONObject()
    Game.entries.filter { it.playsInRoom }.forEach {
        games.put(
            it.name,
            JSONObject().put("title", resources.getString(it.title)).put("color", it.color.toCss())
                .put("steps", JSONArray(resources.getStringArray(it.steps))),
        )
    }
    val penNames = resources.getStringArray(R.array.pen_colors)
    val pens = PenColors.mapIndexed { pen, color -> JSONObject().put("color", color.toCss()).put("name", penNames.getOrNull(pen)) }
    return JSONObject()
        .put("version", BuildConfig.VERSION_CODE)
        .put("t", texts)
        .put("games", games)
        .put("pens", JSONArray(pens))
        .put("ideas", JSONArray(resources.openRawResource(R.raw.frases).bufferedReader().useLines { parseDeck(it) }.values.flatten().map(::cardTitle)))
        .put(
            "limits",
            JSONObject().put("dibujaSeconds", DIBUJA_SECONDS).put("categoriasSeconds", CATEGORIAS_SECONDS).put("rebanoGoal", REBANO_GOAL),
        )
}

private fun Color.toCss() = "#%06X".format(toArgb() and 0xFFFFFF)
