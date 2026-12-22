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
    "artista_caught" to R.string.artista_caught,
    "artista_room_draw" to R.string.artista_room_draw,
    "artista_secret" to R.string.artista_secret,
    "artista_secret_fake" to R.string.artista_secret_fake,
    "artista_you" to R.string.artista_you,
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
    "codigo_be_guide" to R.string.codigo_be_guide,
    "codigo_clue" to R.string.codigo_clue,
    "codigo_end_turn" to R.string.codigo_end_turn,
    "codigo_give_clue" to R.string.codigo_give_clue,
    "codigo_guessing" to R.string.codigo_guessing,
    "codigo_is_guide" to R.string.codigo_is_guide,
    "codigo_left" to R.string.codigo_left,
    "codigo_number" to R.string.codigo_number,
    "codigo_reveal" to R.string.codigo_reveal,
    "codigo_switch" to R.string.codigo_switch,
    "codigo_teams" to R.string.codigo_teams,
    "codigo_teams_help" to R.string.codigo_teams_help,
    "codigo_thinking" to R.string.codigo_thinking,
    "codigo_winner" to R.string.codigo_winner,
    "codigo_you" to R.string.codigo_you,
    "codigo_you_guide" to R.string.codigo_you_guide,
    "connect_name" to R.string.connect_name,
    "cooperative_end" to R.string.cooperative_end,
    "dibuja_change" to R.string.dibuja_change,
    "dibuja_draws" to R.string.dibuja_draws,
    "dibuja_guess" to R.string.dibuja_guess,
    "dibuja_guessed" to R.string.dibuja_guessed,
    "done" to R.string.done,
    "drawing" to R.string.drawing,
    "game_how_to_play" to R.string.game_how_to_play,
    "hide" to R.string.hide,
    "hit" to R.string.hit,
    "host_continues" to R.string.host_continues,
    "impostor_decoy" to R.string.impostor_decoy,
    "impostor_group_wins" to R.string.impostor_group_wins,
    "impostor_guess_hint" to R.string.impostor_guess_hint,
    "impostor_guess_right" to R.string.impostor_guess_right,
    "impostor_guess_title" to R.string.impostor_guess_title,
    "impostor_guess_wrong" to R.string.impostor_guess_wrong,
    "impostor_hint" to R.string.impostor_hint,
    "impostor_places" to R.string.impostor_places,
    "impostor_secret_blank" to R.string.impostor_secret_blank,
    "impostor_secret_innocent" to R.string.impostor_secret_innocent,
    "impostor_secret_place" to R.string.impostor_secret_place,
    "impostor_secret_spy" to R.string.impostor_secret_spy,
    "impostor_secret_undercover" to R.string.impostor_secret_undercover,
    "impostor_spy_choose" to R.string.impostor_spy_choose,
    "impostor_spy_guess_title" to R.string.impostor_spy_guess_title,
    "impostor_spy_one_vote" to R.string.impostor_spy_one_vote,
    "impostor_spy_said" to R.string.impostor_spy_said,
    "impostor_spy_say" to R.string.impostor_spy_say,
    "impostor_spy_talk" to R.string.impostor_spy_talk,
    "impostor_spy_was" to R.string.impostor_spy_was,
    "impostor_spy_wins" to R.string.impostor_spy_wins,
    "impostor_talk" to R.string.impostor_talk,
    "impostor_was_blank" to R.string.impostor_was_blank,
    "impostor_was_innocent" to R.string.impostor_was_innocent,
    "impostor_was_undercover" to R.string.impostor_was_undercover,
    "impostor_you" to R.string.impostor_you,
    "impostor_you_spy" to R.string.impostor_you_spy,
    "join_enter" to R.string.join_enter,
    "keep_talking" to R.string.keep_talking,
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
    "room_host_starts_vote" to R.string.room_host_starts_vote,
    "room_peek" to R.string.room_peek,
    "room_reconnecting" to R.string.room_reconnecting,
    "room_secret" to R.string.room_secret,
    "room_unreachable" to R.string.room_unreachable,
    "room_vote_hint" to R.string.room_vote_hint,
    "room_wait_game" to R.string.room_wait_game,
    "room_waiting" to R.string.room_waiting,
    "round" to R.string.round,
    "round_of" to R.string.round_of,
    "send" to R.string.send,
    "sintonia_max" to R.string.sintonia_max,
    "starts" to R.string.starts,
    "telefono_chain" to R.string.telefono_chain,
    "telefono_idea" to R.string.telefono_idea,
    "telefono_phrase" to R.string.telefono_phrase,
    "telefono_step" to R.string.telefono_step,
    "telefono_what" to R.string.telefono_what,
    "telefono_write" to R.string.telefono_write,
    "tie" to R.string.tie,
    "undo" to R.string.undo,
    "vote_title" to R.string.vote_title,
    "web_leave" to R.string.web_leave,
    "web_off" to R.string.web_off,
    "web_on" to R.string.web_on,
    "web_replaced" to R.string.web_replaced,
    "web_welcome" to R.string.web_welcome,
    "winner" to R.string.winner,
)

@VisibleForTesting
val WebPlurals = mapOf(
    "artista_fakes_win" to R.plurals.artista_fakes_win,
    "artista_were" to R.plurals.artista_were,
    "caos_total" to R.plurals.caos_total,
    "categorias_objections" to R.plurals.categorias_objections,
    "codigo_guesses" to R.plurals.codigo_guesses,
    "hits" to R.plurals.hits,
    "impostor_impostors_win" to R.plurals.impostor_impostors_win,
    "impostor_were" to R.plurals.impostor_were,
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
    val codes = JSONObject()
    CodeColor.entries.forEach {
        codes.put(it.name, JSONObject().put("label", resources.getString(it.label)).put("color", it.color.toCss()).put("text", it.contentColor.toCss()))
    }
    return JSONObject()
        .put("version", BuildConfig.VERSION_CODE)
        .put("t", texts)
        .put("games", games)
        .put("pens", JSONArray(pens))
        .put("codes", codes)
        .put("ideas", JSONArray(resources.openRawResource(R.raw.frases).bufferedReader().useLines { parseDeck(it) }.values.flatten().map(::cardTitle)))
        .put(
            "limits",
            JSONObject().put("dibujaSeconds", DIBUJA_SECONDS).put("categoriasSeconds", CATEGORIAS_SECONDS).put("rebanoGoal", REBANO_GOAL)
                .put("clueNumbers", ClueNumbers.last),
        )
}

private fun Color.toCss() = "#%06X".format(toArgb() and 0xFFFFFF)
