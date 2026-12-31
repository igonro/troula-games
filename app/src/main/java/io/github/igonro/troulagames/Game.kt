package io.github.igonro.troulagames

import androidx.annotation.ArrayRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import io.github.igonro.troulagames.Devices.ONE
import io.github.igonro.troulagames.Devices.ONE_OR_MORE
import io.github.igonro.troulagames.Devices.SEVERAL

enum class Devices(@param:StringRes val label: Int, @param:StringRes val shortLabel: Int) {
    ONE(R.string.devices_one, R.string.devices_one_short),
    ONE_OR_MORE(R.string.devices_one_or_more, R.string.devices_one_or_more_short),
    SEVERAL(R.string.devices_several, R.string.devices_several_short),
}

// Al dar uno a un juego nuevo: que se distinga de los colores de su icono y que no lo lleven los juegos de al lado.
private val YELLOW = Color(0xFFFFCB3D)
private val ORANGE = Color(0xFFFF9F4A)
private val CORAL = Color(0xFFFF7D6E)
private val PINK = Color(0xFFFF94CB)
private val LILAC = Color(0xFFE0A6FF)
private val VIOLET = Color(0xFFB59BFF)
private val BLUE = Color(0xFF86A8FF)
private val SKY = Color(0xFF63BDFF)
private val TEAL = Color(0xFF4FD6D8)
private val MINT = Color(0xFF3FD3A5)
private val LIME = Color(0xFFA6DC5C)
private val SAND = Color(0xFFF4DCA8)

/** Bloque de la portada en el que sale un juego. Los de estilo sirven también para filtrar. */
enum class Style(@param:StringRes val label: Int = 0) {
    COMPETITION, WORDS(R.string.style_words), QUIZ(R.string.style_quiz), BLUFF(R.string.style_bluff), RISK(R.string.style_risk),
    TEAM(R.string.style_team),
    /** Todos juntos en una sola tarjeta. */
    MINIS,
    /** Cada minijuego, que no tiene tarjeta propia. */
    MINI,
    /** Solo se llega desde otro juego. */
    HIDDEN,
}

/** Catálogo en el orden del ranking de docs/juegos.md. Sin [maxPlayers] no hay límite de jugadores. */
enum class Game(
    @param:StringRes val title: Int,
    @param:StringRes val tagline: Int,
    @param:ArrayRes val steps: Int,
    @param:DrawableRes val icon: Int,
    val color: Color,
    val devices: Devices,
    val style: Style,
    /** Lo que dura una partida normal, más o menos. */
    val minutes: Int,
    val minPlayers: Int,
    val maxPlayers: Int = Int.MAX_VALUE,
) {
    /** Junta los demás en un tablero, así que va antes del ranking. */
    ESMORGA(R.string.esmorga_name, R.string.esmorga_tagline, R.array.esmorga_steps, R.drawable.game_esmorga, VIOLET, ONE_OR_MORE, Style.COMPETITION, 35, 2, 10),
    TORNEO(R.string.torneo_name, R.string.torneo_tagline, R.array.torneo_steps, R.drawable.game_torneo, MINT, ONE_OR_MORE, Style.COMPETITION, 30, 2, 20),
    BINGO(R.string.bingo_name, R.string.bingo_tagline, R.array.bingo_steps, R.drawable.game_bingo, YELLOW, SEVERAL, Style.COMPETITION, 20, 2, 20),
    HOUSTON(R.string.houston_name, R.string.houston_tagline, R.array.houston_steps, R.drawable.game_houston, VIOLET, SEVERAL, Style.TEAM, 15, 2, 8),
    PALABRAS(R.string.palabras_name, R.string.palabras_tagline, R.array.palabras_steps, R.drawable.game_palabras, LIME, ONE, Style.WORDS, 20, 4),
    IMPOSTOR(R.string.impostor_name, R.string.impostor_tagline, R.array.impostor_steps, R.drawable.game_impostor, SKY, ONE_OR_MORE, Style.BLUFF, 10, 3, 20),
    RONDAS(R.string.rondas_name, R.string.rondas_tagline, R.array.rondas_steps, R.drawable.game_rondas, CORAL, ONE, Style.WORDS, 25, 4),
    FRENTE(R.string.frente_name, R.string.frente_tagline, R.array.frente_steps, R.drawable.game_frente, LILAC, ONE, Style.WORDS, 15, 2),
    TELEFONO(R.string.telefono_name, R.string.telefono_tagline, R.array.telefono_steps, R.drawable.game_telefono, YELLOW, SEVERAL, Style.WORDS, 15, 4, 16),
    DADOS(R.string.dados_name, R.string.dados_tagline, R.array.dados_steps, R.drawable.game_dados, VIOLET, SEVERAL, Style.BLUFF, 15, 2, 8),
    DIEZ(R.string.diez_name, R.string.diez_tagline, R.array.diez_steps, R.drawable.game_diez, LIME, ONE_OR_MORE, Style.WORDS, 15, 4, 11),
    SINTONIA(R.string.sintonia_name, R.string.sintonia_tagline, R.array.sintonia_steps, R.drawable.game_sintonia, TEAL, ONE, Style.TEAM, 15, 2),
    SUELTALA(R.string.sueltala_name, R.string.sueltala_tagline, R.array.sueltala_steps, R.drawable.game_sueltala, BLUE, SEVERAL, Style.WORDS, 10, 2, 10),
    CUANTO(R.string.cuanto_name, R.string.cuanto_tagline, R.array.cuanto_steps, R.drawable.game_cuanto, PINK, ONE_OR_MORE, Style.QUIZ, 10, 2, 20),
    MALETA(R.string.maleta_name, R.string.maleta_tagline, R.array.maleta_steps, R.drawable.game_maleta, SKY, SEVERAL, Style.RISK, 10, 3, 8),
    CARRERA(R.string.carrera_name, R.string.carrera_tagline, R.array.carrera_steps, R.drawable.game_carrera, VIOLET, ONE_OR_MORE, Style.RISK, 15, 2, 8),
    BOMBA(R.string.bomba_name, R.string.bomba_tagline, R.array.bomba_steps, R.drawable.game_bomba, SAND, ONE, Style.WORDS, 10, 2, 20),
    ARTISTA(R.string.artista_name, R.string.artista_tagline, R.array.artista_steps, R.drawable.game_artista, TEAL, ONE_OR_MORE, Style.BLUFF, 10, 4, 12),
    PREGUNTAS(R.string.preguntas_name, R.string.preguntas_tagline, R.array.preguntas_steps, R.drawable.game_preguntas, ORANGE, ONE_OR_MORE, Style.QUIZ, 10, 2, 20),
    PISTA(R.string.pista_name, R.string.pista_tagline, R.array.pista_steps, R.drawable.game_pista, PINK, ONE_OR_MORE, Style.TEAM, 15, 3, 10),
    RESPUESTAS(R.string.respuestas_name, R.string.respuestas_tagline, R.array.respuestas_steps, R.drawable.game_respuestas, BLUE, SEVERAL, Style.BLUFF, 15, 3, 16),
    REBANO(R.string.rebano_name, R.string.rebano_tagline, R.array.rebano_steps, R.drawable.game_rebano, MINT, SEVERAL, Style.QUIZ, 20, 4, 20),
    GATILLO(R.string.gatillo_name, R.string.gatillo_tagline, R.array.gatillo_steps, R.drawable.game_gatillo, SKY, SEVERAL, Style.HIDDEN, 10, 2, 20),
    FLASH(R.string.flash_name, R.string.flash_tagline, R.array.flash_steps, R.drawable.game_flash, YELLOW, SEVERAL, Style.HIDDEN, 1, 2, 20),
    ALDEA(R.string.aldea_name, R.string.aldea_tagline, R.array.aldea_steps, R.drawable.game_aldea, CORAL, ONE_OR_MORE, Style.BLUFF, 25, 5, 20),
    CODIGO(R.string.codigo_name, R.string.codigo_tagline, R.array.codigo_steps, R.drawable.game_codigo, SKY, ONE_OR_MORE, Style.WORDS, 20, 4),
    LINCE(R.string.lince_name, R.string.lince_tagline, R.array.lince_steps, R.drawable.game_lince, YELLOW, SEVERAL, Style.RISK, 5, 2, 8),
    FLORES(R.string.flores_name, R.string.flores_tagline, R.array.flores_steps, R.drawable.game_flores, LIME, SEVERAL, Style.BLUFF, 15, 3, 8),
    ROSCO(R.string.rosco_name, R.string.rosco_tagline, R.array.rosco_steps, R.drawable.game_rosco, SAND, ONE_OR_MORE, Style.QUIZ, 15, 2, 6),
    PRINGA(R.string.pringa_name, R.string.pringa_tagline, R.array.pringa_steps, R.drawable.game_pringa, PINK, SEVERAL, Style.RISK, 10, 2, 10),
    CATEGORIAS(R.string.categorias_name, R.string.categorias_tagline, R.array.categorias_steps, R.drawable.game_categorias, VIOLET, SEVERAL, Style.WORDS, 15, 2, 20),
    CAOS(R.string.caos_name, R.string.caos_tagline, R.array.caos_steps, R.drawable.game_caos, ORANGE, SEVERAL, Style.TEAM, 10, 2, 8),
    /** Con un solo móvil es por equipos y hacen falta cuatro. La preparación ya lo avisa. */
    DIBUJA(R.string.dibuja_name, R.string.dibuja_tagline, R.array.dibuja_steps, R.drawable.game_dibuja, TEAL, ONE_OR_MORE, Style.WORDS, 15, 3),
    RULETA(R.string.ruleta_name, R.string.ruleta_tagline, R.array.ruleta_steps, R.drawable.game_ruleta, BLUE, ONE_OR_MORE, Style.QUIZ, 15, 2, 8),
    ORDEN(R.string.orden_name, R.string.orden_tagline, R.array.orden_steps, R.drawable.game_orden, LILAC, ONE_OR_MORE, Style.QUIZ, 10, 2, 20),
    DETECTIVE(R.string.detective_name, R.string.detective_tagline, R.array.detective_steps, R.drawable.game_detective, LIME, ONE_OR_MORE, Style.TEAM, 15, 2, 20),
    ABORDAJE(R.string.abordaje_name, R.string.abordaje_tagline, R.array.abordaje_steps, R.drawable.game_abordaje, SKY, SEVERAL, Style.RISK, 10, 2, 8),
    TOCADO(R.string.tocado_name, R.string.tocado_tagline, R.array.tocado_steps, R.drawable.game_tocado, MINT, SEVERAL, Style.RISK, 10, 2, 8),
    PREFIERES(R.string.prefieres_name, R.string.prefieres_tagline, R.array.prefieres_steps, R.drawable.game_prefieres, YELLOW, ONE, Style.WORDS, 10, 2),
    MINIS(R.string.minis_name, R.string.minis_tagline, R.array.minis_steps, R.drawable.game_minis, SKY, ONE_OR_MORE, Style.MINIS, 5, 2, 20),
    SALIDA(R.string.salida_name, R.string.salida_tagline, R.array.salida_steps, R.drawable.game_salida, LILAC, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    TRAMPOSOS(R.string.tramposos_name, R.string.tramposos_tagline, R.array.tramposos_steps, R.drawable.game_tramposos, SAND, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    PATATA(R.string.patata_name, R.string.patata_tagline, R.array.patata_steps, R.drawable.game_patata, LIME, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    DIFERENTE(R.string.diferente_name, R.string.diferente_tagline, R.array.diferente_steps, R.drawable.game_diferente, PINK, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    CUENTA(R.string.cuenta_name, R.string.cuenta_tagline, R.array.cuenta_steps, R.drawable.game_cuenta, MINT, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    EXPRES(R.string.expres_name, R.string.expres_tagline, R.array.expres_steps, R.drawable.game_expres, CORAL, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    MEMORIA(R.string.memoria_name, R.string.memoria_tagline, R.array.memoria_steps, R.drawable.game_memoria, TEAL, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    ECO(R.string.eco_name, R.string.eco_tagline, R.array.eco_steps, R.drawable.game_eco, PINK, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    CRONO(R.string.crono_name, R.string.crono_tagline, R.array.crono_steps, R.drawable.game_crono, YELLOW, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    TRITURADORA(R.string.trituradora_name, R.string.trituradora_tagline, R.array.trituradora_steps, R.drawable.game_trituradora, MINT, ONE_OR_MORE, Style.MINI, 1, 2, 20),
    ;

    /** Se puede jugar pasando un solo móvil. */
    val playsOnOnePhone get() = devices != SEVERAL

    /** Se puede jugar en una sala, con un móvil por persona. */
    val playsInRoom get() = devices != ONE
}
