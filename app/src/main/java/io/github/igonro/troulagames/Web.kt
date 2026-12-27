package io.github.igonro.troulagames

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.util.Base64
import androidx.annotation.DrawableRes
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntRect
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

private const val ANDROID = "http://schemas.android.com/apk/res/android"
private const val DATA_MARK = "/*DATA*/null"

/** Textos que usa la página, con el mismo nombre que en la aplicación. */
@VisibleForTesting
val WebStrings = mapOf(
    "alarm_away" to R.string.alarm_away,
    "alarm_left" to R.string.alarm_left,
    "alarm_missing" to R.string.alarm_missing,
    "alarm_more" to R.string.alarm_more,
    "alarm_more_ready" to R.string.alarm_more_ready,
    "alarm_next" to R.string.alarm_next,
    "alarm_one" to R.string.alarm_one,
    "alarm_start" to R.string.alarm_start,
    "alarm_yours" to R.string.alarm_yours,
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
    "aldea_voted_by" to R.string.aldea_voted_by,
    "aldea_room_shoot" to R.string.aldea_room_shoot,
    "aldea_see_role" to R.string.aldea_see_role,
    "aldea_shot" to R.string.aldea_shot,
    "aldea_sleeping" to R.string.aldea_sleeping,
    "aldea_village_why" to R.string.aldea_village_why,
    "aldea_village_wins" to R.string.aldea_village_wins,
    "aldea_voted_out" to R.string.aldea_voted_out,
    "aldea_vote" to R.string.aldea_vote,
    "aldea_was" to R.string.aldea_was,
    "aldea_wolf_alone" to R.string.aldea_wolf_alone,
    "aldea_wolves_why" to R.string.aldea_wolves_why,
    "aldea_wolves_win" to R.string.aldea_wolves_win,
    "aldea_you_are_out" to R.string.aldea_you_are_out,
    "artista_caught" to R.string.artista_caught,
    "artista_room_draw" to R.string.artista_room_draw,
    "artista_secret" to R.string.artista_secret,
    "artista_secret_fake" to R.string.artista_secret_fake,
    "artista_guessed" to R.string.artista_guessed,
    "artista_missed" to R.string.artista_missed,
    "artista_wrong" to R.string.artista_wrong,
    "artista_you" to R.string.artista_you,
    "back" to R.string.back,
    "more" to R.string.more,
    "bomba_boom" to R.string.bomba_boom,
    "bomba_change" to R.string.bomba_change,
    "bomba_change_syllable" to R.string.bomba_change_syllable,
    "caos_button" to R.string.caos_button,
    "caos_end" to R.string.caos_end,
    "caos_hull" to R.string.caos_hull,
    "caos_level" to R.string.caos_level,
    "caos_next_level" to R.string.caos_next_level,
    "caos_press" to R.string.caos_press,
    "caos_say" to R.string.caos_say,
    "caos_reached" to R.string.caos_reached,
    "caos_ready" to R.string.caos_ready,
    "caos_set" to R.string.caos_set,
    "caos_turn_off" to R.string.caos_turn_off,
    "caos_turn_on" to R.string.caos_turn_on,
    "categorias_review" to R.string.categorias_review,
    "categorias_review_two" to R.string.categorias_review_two,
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
    "codigo_opened" to R.string.codigo_opened,
    "codigo_opened_neutral" to R.string.codigo_opened_neutral,
    "codigo_opened_trap" to R.string.codigo_opened_trap,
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
    "dibuja_you" to R.string.dibuja_you,
    "dibuja_guess" to R.string.dibuja_guess,
    "dibuja_spoken" to R.string.dibuja_spoken,
    "dibuja_guessed" to R.string.dibuja_guessed,
    "dibuja_points" to R.string.dibuja_points,
    "done" to R.string.done,
    "drawing" to R.string.drawing,
    "duel_early" to R.string.duel_early,
    "duel_now" to R.string.duel_now,
    "duel_room_help" to R.string.duel_room_help,
    "duel_tied" to R.string.duel_tied,
    "duel_time" to R.string.duel_time,
    "duel_versus" to R.string.duel_versus,
    "duel_wait" to R.string.duel_wait,
    "duel_watch" to R.string.duel_watch,
    "esmorga_bonus_star" to R.string.esmorga_bonus_star,
    "esmorga_duel_choose" to R.string.esmorga_duel_choose,
    "esmorga_duel_start" to R.string.esmorga_duel_start,
    "esmorga_final" to R.string.esmorga_final,
    "esmorga_last_round" to R.string.esmorga_last_round,
    "esmorga_quiz_none" to R.string.esmorga_quiz_none,
    "esmorga_quiz_show" to R.string.esmorga_quiz_show,
    "esmorga_reward" to R.string.esmorga_reward,
    "esmorga_roll" to R.string.esmorga_roll,
    "esmorga_see_all" to R.string.esmorga_see_all,
    "esmorga_turn_order" to R.string.esmorga_turn_order,
    "esmorga_tie" to R.string.esmorga_tie,
    "esmorga_turn" to R.string.esmorga_turn,
    "esmorga_waiting" to R.string.esmorga_waiting,
    "frente_answer" to R.string.frente_answer,
    "frente_give" to R.string.frente_give,
    "frente_giver" to R.string.frente_giver,
    "frente_hit" to R.string.frente_hit,
    "frente_miss" to R.string.frente_miss,
    "game_how_to_play" to R.string.game_how_to_play,
    "hide" to R.string.hide,
    "hit" to R.string.hit,
    "host_continues" to R.string.host_continues,
    "impostor_decoy" to R.string.impostor_decoy,
    "impostor_group_wins" to R.string.impostor_group_wins,
    "impostor_outnumbered" to R.string.impostor_outnumbered,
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
    "item_use" to R.string.item_use,
    "join_enter" to R.string.join_enter,
    "keep_talking" to R.string.keep_talking,
    "lobby_guest" to R.string.lobby_guest,
    "lobby_host" to R.string.lobby_host,
    "lobby_players" to R.string.lobby_players,
    "mark_right" to R.string.mark_right,
    "mark_wrong" to R.string.mark_wrong,
    "mini_bomba_categories" to R.string.mini_bomba_categories,
    "mini_bomba_had" to R.string.mini_bomba_had,
    "mini_bomba_has" to R.string.mini_bomba_has,
    "mini_bomba_pass" to R.string.mini_bomba_pass,
    "mini_bomba_syllables" to R.string.mini_bomba_syllables,
    "mini_bomba_yours" to R.string.mini_bomba_yours,
    "mini_explains" to R.string.mini_explains,
    "mini_foul_mime" to R.string.mini_foul_mime,
    "mini_foul_words" to R.string.mini_foul_words,
    "mini_mime" to R.string.mini_mime,
    "mini_mimes" to R.string.mini_mimes,
    "pass_left" to R.string.pass_left,
    "mini_prefieres_choose" to R.string.mini_prefieres_choose,
    "mini_prefieres_guess" to R.string.mini_prefieres_guess,
    "mini_prefieres_hits" to R.string.mini_prefieres_hits,
    "mini_prefieres_says" to R.string.mini_prefieres_says,
    "mini_prefieres_voters" to R.string.mini_prefieres_voters,
    "mini_team_hit" to R.string.mini_team_hit,
    "mini_watch_mime" to R.string.mini_watch_mime,
    "mini_watch_words" to R.string.mini_watch_words,
    "mini_watcher_score" to R.string.mini_watcher_score,
    "mini_who_guessed" to R.string.mini_who_guessed,
    "hits_so_far" to R.string.hits_so_far,
    "miss" to R.string.miss,
    "next" to R.string.next,
    "pass" to R.string.pass,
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
    "prefieres_or" to R.string.prefieres_or,
    "quiz_answered" to R.string.quiz_answered,
    "quiz_judge" to R.string.quiz_judge,
    "quiz_mate_answers" to R.string.quiz_mate_answers,
    "quiz_missed" to R.string.quiz_missed,
    "quiz_no_answer" to R.string.quiz_no_answer,
    "quiz_number" to R.string.quiz_number,
    "quiz_points" to R.string.quiz_points,
    "quiz_race_late" to R.string.quiz_race_late,
    "quiz_race_nobody" to R.string.quiz_race_nobody,
    "quiz_race_point" to R.string.quiz_race_point,
    "quiz_race_time" to R.string.quiz_race_time,
    "quiz_read" to R.string.quiz_read,
    "quiz_right" to R.string.quiz_right,
    "quiz_solution" to R.string.quiz_solution,
    "quiz_time_up" to R.string.quiz_time_up,
    "quiz_wrong" to R.string.quiz_wrong,
    "quiz_you_answer" to R.string.quiz_you_answer,
    "quiz_your_turn" to R.string.quiz_your_turn,
    "rebano_answer" to R.string.rebano_answer,
    "rebano_black_sheep" to R.string.rebano_black_sheep,
    "rebano_tied" to R.string.rebano_tied,
    "rebano_help" to R.string.rebano_help,
    "rebano_help_once" to R.string.rebano_help_once,
    "respuestas_lie" to R.string.respuestas_lie,
    "respuestas_too_good" to R.string.respuestas_too_good,
    "respuestas_truth" to R.string.respuestas_truth,
    "respuestas_truth_stamp" to R.string.respuestas_truth_stamp,
    "pista_repeated" to R.string.pista_repeated,
    "impostor_tag" to R.string.impostor_tag,
    "respuestas_vote" to R.string.respuestas_vote,
    "respuestas_voters" to R.string.respuestas_voters,
    "respuestas_write" to R.string.respuestas_write,
    "respuestas_write_help" to R.string.respuestas_write_help,
    "ready_wait" to R.string.ready_wait,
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
    "room_waiting_host" to R.string.room_waiting_host,
    "room_waiting" to R.string.room_waiting,
    "round" to R.string.round,
    "round_of" to R.string.round_of,
    "send" to R.string.send,
    "sintonia_change" to R.string.sintonia_change,
    "sintonia_dial" to R.string.sintonia_dial,
    "sintonia_lock" to R.string.sintonia_lock,
    "sintonia_max" to R.string.sintonia_max,
    "sintonia_place" to R.string.sintonia_place,
    "sintonia_tell" to R.string.sintonia_tell,
    "sintonia_told" to R.string.sintonia_told,
    "starts" to R.string.starts,
    "telefono_chain" to R.string.telefono_chain,
    "telefono_count" to R.string.telefono_count,
    "telefono_idea" to R.string.telefono_idea,
    "telefono_phrase" to R.string.telefono_phrase,
    "telefono_step" to R.string.telefono_step,
    "telefono_what" to R.string.telefono_what,
    "telefono_write" to R.string.telefono_write,
    "team_winner" to R.string.team_winner,
    "tie" to R.string.tie,
    "undo" to R.string.undo,
    "vote_title" to R.string.vote_title,
    "web_leave" to R.string.web_leave,
    "web_off" to R.string.web_off,
    "web_on" to R.string.web_on,
    "web_open_app" to R.string.web_open_app,
    "web_replaced" to R.string.web_replaced,
    "web_welcome" to R.string.web_welcome,
    "winner" to R.string.winner,
    "esmorga_board" to R.string.esmorga_board,
    "esmorga_fork" to R.string.esmorga_fork,
    "esmorga_game" to R.string.esmorga_game,
    "esmorga_game_waiting" to R.string.esmorga_game_waiting,
    "esmorga_game_yours" to R.string.esmorga_game_yours,
    "esmorga_round_game" to R.string.esmorga_round_game,
    "esmorga_over" to R.string.esmorga_over,
    "esmorga_duel_result" to R.string.esmorga_duel_result,
    "esmorga_map_close" to R.string.esmorga_map_close,
    "esmorga_map_whole" to R.string.esmorga_map_whole,
    "esmorga_moving" to R.string.esmorga_moving,
    "esmorga_pass" to R.string.esmorga_pass,
    "esmorga_quiz_won" to R.string.esmorga_quiz_won,
    "esmorga_shop" to R.string.esmorga_shop,
    "esmorga_shop_help" to R.string.esmorga_shop_help,
    "esmorga_shop_leave" to R.string.esmorga_shop_leave,
    "esmorga_slowed" to R.string.esmorga_slowed,
    "esmorga_star_buy" to R.string.esmorga_star_buy,
    "esmorga_star_far" to R.string.esmorga_star_far,
    "esmorga_star_here" to R.string.esmorga_star_here,
    "esmorga_star_offer" to R.string.esmorga_star_offer,
    "esmorga_star_won" to R.string.esmorga_star_won,
    "esmorga_star_taken" to R.string.esmorga_star_taken,
    "esmorga_star_gone" to R.string.esmorga_star_gone,
    "esmorga_star_thief" to R.string.esmorga_star_thief,
    "esmorga_star_witch" to R.string.esmorga_star_witch,
    "esmorga_star_count" to R.string.esmorga_star_count,
    "esmorga_witch" to R.string.esmorga_witch,
    "esmorga_witch_coins" to R.string.esmorga_witch_coins,
    "esmorga_witch_help" to R.string.esmorga_witch_help,
    "esmorga_witch_star" to R.string.esmorga_witch_star,
    "esmorga_witch_who" to R.string.esmorga_witch_who,
    "esmorga_witch_awake" to R.string.esmorga_witch_awake,
    "esmorga_witch_pass" to R.string.esmorga_witch_pass,
    "avatar_color" to R.string.avatar_color,
    "avatar_presets" to R.string.avatar_presets,
    "avatar_save" to R.string.avatar_save,
    "avatar_none" to R.string.avatar_none,
    "avatar_previous" to R.string.avatar_previous,
    "avatar_next" to R.string.avatar_next,
    "avatar_any_color" to R.string.avatar_any_color,
    "avatar_details" to R.string.avatar_details,
    "avatar_hue" to R.string.avatar_hue,
    "avatar_saturation" to R.string.avatar_saturation,
    "avatar_light" to R.string.avatar_light,
    "avatar_ear_both" to R.string.avatar_ear_both,
    "avatar_ear_left" to R.string.avatar_ear_left,
    "avatar_ear_right" to R.string.avatar_ear_right,
    "avatar_no_hair" to R.string.avatar_no_hair,
    "avatar_no_hair_color" to R.string.avatar_no_hair_color,
    "avatar_no_streak" to R.string.avatar_no_streak,
    "avatar_no_iris" to R.string.avatar_no_iris,
    "avatar_no_beard" to R.string.avatar_no_beard,
    "avatar_no_trim" to R.string.avatar_no_trim,
    "avatar_no_legs" to R.string.avatar_no_legs,
    "avatar_no_hat" to R.string.avatar_no_hat,
    "avatar_no_hat_color" to R.string.avatar_no_hat_color,
    "characters_add" to R.string.characters_add,
    "characters_save_current" to R.string.characters_save_current,
    "characters_import_file" to R.string.characters_import_file,
    "characters_options" to R.string.characters_options,
    "characters_export" to R.string.characters_export,
    "characters_delete" to R.string.characters_delete,
    "characters_delete_all" to R.string.characters_delete_all,
    "characters_delete_all_ask" to R.string.characters_delete_all_ask,
    "characters_restore_all" to R.string.characters_restore_all,
    "characters_export_all" to R.string.characters_export_all,
    "characters_name" to R.string.characters_name,
    "characters_saved" to R.string.characters_saved,
    "characters_repeated" to R.string.characters_repeated,
    "characters_restored" to R.string.characters_restored,
    "characters_unreadable" to R.string.characters_unreadable,
    "characters_import" to R.string.characters_import,
    "characters_imported" to R.string.characters_imported,
    "characters_import_all" to R.string.characters_import_all,
    "characters_import_title" to R.string.characters_import_title,
    "characters_import_done" to R.string.characters_import_done,
    "cancel" to R.string.cancel,
    "avatar_option" to R.string.avatar_option,
    "avatar_random" to R.string.avatar_random,
    "avatar_title" to R.string.avatar_title,
    "avatar_turn" to R.string.avatar_turn,
    "person_away" to R.string.person_away,
    "person_offline" to R.string.person_offline,
    "person_replaced" to R.string.person_replaced,
    "person_x" to R.string.person_x,
    "person_x_unverified" to R.string.person_x_unverified,
    "profile_change" to R.string.profile_change,
    "profile_edit_avatar" to R.string.profile_edit_avatar,
    "profile_photo" to R.string.profile_photo,
    "profile_photo_avatar" to R.string.profile_photo_avatar,
    "profile_photo_failed" to R.string.profile_photo_failed,
    "profile_photo_help" to R.string.profile_photo_help,
    "profile_photo_loading" to R.string.profile_photo_loading,
    "profile_photo_x" to R.string.profile_photo_x,
    "profile_title" to R.string.profile_title,
    "profile_x" to R.string.profile_x,
    "profile_x_help" to R.string.profile_x_help,
    "room_kicked" to R.string.room_kicked,
    "room_locked" to R.string.room_locked,
)

@VisibleForTesting
val WebPlurals = mapOf(
    "artista_fakes_win" to R.plurals.artista_fakes_win,
    "artista_were" to R.plurals.artista_were,
    "caos_total" to R.plurals.caos_total,
    "categorias_objections" to R.plurals.categorias_objections,
    "codigo_guesses" to R.plurals.codigo_guesses,
    "esmorga_steps_left" to R.plurals.esmorga_steps_left,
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

/** La misma página en un solo archivo, para enviársela a quien entra por internet. */
@SuppressLint("ResourceType")
fun onlinePage(context: Context): String {
    val font = context.resources.openRawResource(R.font.lilita_one).use { it.readBytes() }
    return webPage(context.resources).replace("url(/letra.ttf)", "url(data:font/ttf;base64,${Base64.encodeToString(font, Base64.NO_WRAP)})")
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
    val icons = JSONObject().put("STAR", vectorIcon(resources, R.drawable.ic_star)).put("COIN", vectorIcon(resources, R.drawable.ic_coin))
        .put("DUEL", vectorIcon(resources, R.drawable.ic_duel)).put("GIFT", vectorIcon(resources, R.drawable.ic_gift))
        .put("WHISTLE", vectorIcon(resources, R.drawable.ic_whistle)).put("GROUP", vectorIcon(resources, R.drawable.ic_group)).put("CHECK", vectorIcon(resources, R.drawable.ic_check)).put("CLOSE", vectorIcon(resources, R.drawable.ic_close)).put("BACK", vectorIcon(resources, R.drawable.ic_back))
    // Los demás se pintan de un solo color.
    val dieColors = JSONArray(listOf(Ink.css(), Color.White.css()))
    Game.entries.filter { it.playsInRoom || it in RoomMinis }.forEach {
        icons.put(it.name, vectorIcon(resources, it.icon).apply { if (it == Game.ESMORGA) put("colors", dieColors) })
        games.put(
            it.name,
            JSONObject().put("title", resources.getString(it.title)).put("color", it.color.css()).put("look", gameLook(it))
                .put("steps", JSONArray(resources.getStringArray(it.steps))),
        )
    }
    val penNames = resources.getStringArray(R.array.pen_colors)
    val pens = PenColors.mapIndexed { pen, color -> JSONObject().put("color", color.css()).put("name", penNames.getOrNull(pen)) }
    val codes = JSONObject()
    CodeColor.entries.forEach {
        codes.put(it.name, JSONObject().put("label", resources.getString(it.label)).put("color", it.color.css()).put("text", it.contentColor.css()))
    }
    return JSONObject()
        .put("version", BuildConfig.VERSION_CODE)
        .put("t", texts)
        .put("games", games)
        .put("pens", JSONArray(pens))
        .put("icons", icons)
        .put("party", partyData(resources))
        .put("looks", looksData(resources))
        .put("island", islandData())
        .put("pixels", JSONObject(PixelIcons as Map<*, *>))
        .put("codes", codes)
        .put("sounds", JSONObject(Sound.entries.associate { sound -> sound.name to JSONObject().put("vibration", sound.vibrationMs).put("tones", JSONArray(sound.tones.map { JSONArray(listOf(it.from, it.to, it.ms, it.voice.name)) })) }))
        .put("ideas", JSONArray(resources.openRawResource(R.raw.frases).bufferedReader().useLines { parseDeck(it) }.values.flatten().map(::cardTitle)))
        .put(
            "limits",
            JSONObject().put("dibujaSeconds", DIBUJA_SECONDS)
                .put("clueNumbers", ClueNumbers.last)
                .put("starPrice", STAR_PRICE).put("duelCoins", DUEL_COINS).put("quizPrize", QUIZ_PRIZE).put("witchPrice", WITCH_PRICE).put("witchStarPrice", WITCH_STAR_PRICE)
                .put("zones", JSONArray(SintoniaZones.map { (distance, color) -> JSONObject().put("distance", distance).put("color", color.css()) })),
        )
}

/** Textos y colores del Modo Esmorga. */
private fun partyData(resources: Resources): JSONObject {
    fun texts(title: Int, help: Int) = JSONObject().put("title", resources.getString(title)).put("help", resources.getString(help))
    val bonusIcons = mapOf(Bonus.WINS to Game.ESMORGA.name, Bonus.UNLUCKY to Game.BOMBA.name, Bonus.COINS to "COIN")
    return JSONObject()
        .put("tiles", JSONObject(Tile.entries.associate { it.name to texts(it.title, it.help) }))
        .put("items", JSONObject(Item.entries.associate { it.name to texts(it.title, it.help).put("icon", it.icon).put("price", it.price).put("target", it.needsTarget) }))
        .put("events", JSONObject(Event.entries.associate { it.name to resources.getString(it.text) }))
        .put("routes", JSONObject(Route.entries.associate { "${it.first}" to texts(it.title, it.help).put("icon", it.icon).apply { if (it == Route.CASTRO) put("asleep", resources.getString(R.string.route_castro_asleep)) } }))
        .put("surprises", JSONObject(Surprise.entries.associate { it.name to resources.getString(it.text) }))
        .put("bonuses", JSONObject(Bonus.entries.associate { it.name to JSONObject().put("title", resources.getString(it.title)).put("icon", bonusIcons[it]) }))
        .put("minis", JSONObject(RoomMinis.entries.associate { (game, mini) -> game.name to JSONArray(listOf(false, true).map { resources.getString(mini.help(it)) }) }))
        .put("teams", JSONArray(resources.getStringArray(R.array.team_names)))
        .put("sides", JSONArray(List(Game.ESMORGA.maxPlayers) { sideColor(it).css() }))
        .put("quiz", JSONObject(QuizCategory.entries.associate { it.name to resources.getString(it.title) }))
}

/** Los dibujos de píxeles y todo lo que se puede elegir de un personaje. */
private fun looksData(resources: Resources): JSONObject {
    fun part(rect: IntRect) = JSONArray(listOf(rect.left, rect.top, rect.width, rect.height))
    val features = Feature.entries.map { feature ->
        JSONObject().put("name", feature.name).put("options", JSONArray(feature.options)).apply { if (feature.isColor) put("colors", JSONArray(swatches(feature).map { it.css() })) }
    }
    val groups = FeatureGroup.entries.map {
        JSONObject().put("label", resources.getString(it.label)).put("shape", it.shape.name).put("colors", JSONArray(it.colors.map(Feature::name))).put("closeup", part(it.closeup)).put("sample", part(it.sample))
    }
    return JSONObject().put("drawings", resources.openRawResource(R.raw.dibujos).bufferedReader().use { it.readText() })
        .put("features", JSONArray(features)).put("groups", JSONArray(groups)).put("skins", JSONArray(SkinColors.map { it.css() }))
        .put("onePiece", JSONArray(OnePiece))
        .put("old", JSONObject().put("eyes", JSONArray(EyeColors.map { it.css() })).put("hair", JSONArray(HairColors.map { it.css() })).put("cloth", JSONArray(ClothColors.map { it.css() })))
       .put("characters", resources.openRawResource(R.raw.personajes).bufferedReader().use { it.readText() }).put("colors", JSONObject(FixedColors.entries.associate { "${it.key}" to it.value.css() }))
}

/** El mapa del Modo Esmorga. */
private fun islandData(): JSONObject {
    fun outline(points: List<Pair<Float, Float>>) = JSONArray(points.flatMap { listOf(it.first, it.second) })
    return JSONObject()
        .put("spots", JSONArray(EsmorgaMap.spots.map { JSONObject().put("x", it.x).put("y", it.y).put("next", JSONArray(it.next.toList())) }))
        .put("port", EsmorgaMap.PORT).put("landing", EsmorgaMap.LANDING)
        .put("shore", outline(EsmorgaMap.shore)).put("sand", outline(EsmorgaMap.sand)).put("woods", outline(EsmorgaMap.woods)).put("cliff", outline(EsmorgaMap.cliff))
        .put("witch", EsmorgaMap.WITCH).put("chest", EsmorgaMap.CHEST)
        .put("world", JSONObject().put("x", EsmorgaMap.LEFT).put("y", EsmorgaMap.TOP).put("width", EsmorgaMap.WIDTH).put("height", EsmorgaMap.HEIGHT))
        // La ruta de la barca, punto a punto.
        .put("route", JSONArray((0..40).map { EsmorgaMap.sail(it / 40f) }.map { JSONArray(listOf(it.first, it.second)) }))
        .put("decor", JSONArray(EsmorgaMap.decor.map { JSONObject().put("name", it.name).put("x", it.x).put("y", it.y) }))
        .put("tiles", JSONObject(TileColors.entries.associate { it.key.name to Color(it.value).css() }))
}

/** El dibujo de un icono de la aplicación, que en la página se pinta como SVG. Los trazos se escriben igual en los dos formatos. */
@SuppressLint("ResourceType") // Se lee el propio archivo del vector.
private fun vectorIcon(resources: Resources, @DrawableRes id: Int): JSONObject = resources.getXml(id).use { xml ->
    var size = 0f
    val paths = JSONArray()
    while (xml.next() != XmlPullParser.END_DOCUMENT) {
        if (xml.eventType != XmlPullParser.START_TAG) continue
        xml.getAttributeValue(ANDROID, "viewportWidth")?.let { size = it.toFloat() }
        xml.getAttributeValue(ANDROID, "pathData")?.let(paths::put)
    }
    JSONObject().put("size", size.toInt()).put("paths", paths)
}
