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

private val YELLOW = Color(0xFFFFCB3D)
private val CORAL = Color(0xFFFF7D6E)
private val MINT = Color(0xFF3FD3A5)
private val SKY = Color(0xFF63BDFF)
private val VIOLET = Color(0xFFB59BFF)
private val PINK = Color(0xFFFF94CB)

/** Catálogo en el orden del ranking de docs/juegos.md. Sin [maxPlayers] no hay límite de jugadores. */
enum class Game(
    @param:StringRes val title: Int,
    @param:StringRes val tagline: Int,
    @param:ArrayRes val steps: Int,
    @param:DrawableRes val icon: Int,
    val color: Color,
    val devices: Devices,
    val minPlayers: Int,
    val maxPlayers: Int = Int.MAX_VALUE,
) {
    /** Junta los demás en un tablero, así que va antes del ranking. */
    ESMORGA(R.string.esmorga_name, R.string.esmorga_tagline, R.array.esmorga_steps, R.drawable.game_esmorga, VIOLET, ONE_OR_MORE, 2, 10),
    PALABRAS(R.string.palabras_name, R.string.palabras_tagline, R.array.palabras_steps, R.drawable.game_palabras, YELLOW, ONE, 4),
    IMPOSTOR(R.string.impostor_name, R.string.impostor_tagline, R.array.impostor_steps, R.drawable.game_impostor, CORAL, ONE_OR_MORE, 3, 20),
    RONDAS(R.string.rondas_name, R.string.rondas_tagline, R.array.rondas_steps, R.drawable.game_rondas, MINT, ONE, 4),
    FRENTE(R.string.frente_name, R.string.frente_tagline, R.array.frente_steps, R.drawable.game_frente, SKY, ONE, 2),
    TELEFONO(R.string.telefono_name, R.string.telefono_tagline, R.array.telefono_steps, R.drawable.game_telefono, VIOLET, SEVERAL, 4, 16),
    SINTONIA(R.string.sintonia_name, R.string.sintonia_tagline, R.array.sintonia_steps, R.drawable.game_sintonia, PINK, ONE, 2),
    BOMBA(R.string.bomba_name, R.string.bomba_tagline, R.array.bomba_steps, R.drawable.game_bomba, CORAL, ONE, 2, 20),
    ARTISTA(R.string.artista_name, R.string.artista_tagline, R.array.artista_steps, R.drawable.game_artista, MINT, ONE_OR_MORE, 4, 12),
    PREGUNTAS(R.string.preguntas_name, R.string.preguntas_tagline, R.array.preguntas_steps, R.drawable.game_preguntas, VIOLET, ONE_OR_MORE, 2, 20),
    PISTA(R.string.pista_name, R.string.pista_tagline, R.array.pista_steps, R.drawable.game_pista, YELLOW, ONE_OR_MORE, 3, 10),
    RESPUESTAS(R.string.respuestas_name, R.string.respuestas_tagline, R.array.respuestas_steps, R.drawable.game_respuestas, SKY, SEVERAL, 3, 16),
    REBANO(R.string.rebano_name, R.string.rebano_tagline, R.array.rebano_steps, R.drawable.game_rebano, PINK, SEVERAL, 4, 20),
    GATILLO(R.string.gatillo_name, R.string.gatillo_tagline, R.array.gatillo_steps, R.drawable.game_gatillo, YELLOW, SEVERAL, 2, 20),
    ALDEA(R.string.aldea_name, R.string.aldea_tagline, R.array.aldea_steps, R.drawable.game_aldea, VIOLET, ONE_OR_MORE, 5, 20),
    CODIGO(R.string.codigo_name, R.string.codigo_tagline, R.array.codigo_steps, R.drawable.game_codigo, CORAL, ONE_OR_MORE, 4),
    CATEGORIAS(R.string.categorias_name, R.string.categorias_tagline, R.array.categorias_steps, R.drawable.game_categorias, MINT, SEVERAL, 2, 20),
    CAOS(R.string.caos_name, R.string.caos_tagline, R.array.caos_steps, R.drawable.game_caos, VIOLET, SEVERAL, 2, 8),
    /** Con un solo móvil es por equipos y hacen falta cuatro. La preparación ya lo avisa. */
    DIBUJA(R.string.dibuja_name, R.string.dibuja_tagline, R.array.dibuja_steps, R.drawable.game_dibuja, PINK, ONE_OR_MORE, 3),
    PREFIERES(R.string.prefieres_name, R.string.prefieres_tagline, R.array.prefieres_steps, R.drawable.game_prefieres, YELLOW, ONE, 2),
    ;

    /** Se puede jugar pasando un solo móvil. */
    val playsOnOnePhone get() = devices != SEVERAL

    /** Se puede jugar en una sala, con un móvil por persona. */
    val playsInRoom get() = devices != ONE
}
