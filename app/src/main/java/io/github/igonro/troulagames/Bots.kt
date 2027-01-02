package io.github.igonro.troulagames

import kotlin.math.exp
import kotlin.math.roundToLong
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

private val BotNames = listOf("Lola", "Pepe", "Rocío", "Manolo", "Carmen", "Paco", "Lucía", "Toño", "Marta", "Xoán", "Nuria", "Chema", "Elena", "Iker", "Sara", "Rafa", "Alba", "Uxía", "Quique")

/** Perfil de un bot nuevo: un personaje predefinido al azar que no repita nombre ni aspecto, o uno de reserva si se acaban. */
fun botProfile(taken: List<Profile>, characters: List<Character> = emptyList(), random: Random = Random): Profile {
    val names = taken.map { it.name.lowercase() }.toSet()
    val looks = taken.map { it.avatar.visible }.toSet()
    characters.filter { "Bot ${it.name}".lowercase() !in names && it.look.visible !in looks }
        .takeIf { it.isNotEmpty() }
        ?.random(random)
        ?.let { return Profile("Bot ${it.name}", it.look) }
    val name = (BotNames.shuffled(random).asSequence() + generateSequence(1) { it + 1 }).map { "Bot $it" }.first { it.lowercase() !in names }
    return Profile(name, Avatar.random(random))
}

/** Por si no hay mazos a mano. */
private val SpareWords = listOf("Casa", "Perro", "Playa", "Tortilla", "Guitarra", "Bicicleta", "Montaña", "Paraguas", "Reloj", "Pulpo", "Tren", "Sol")

/** Lo que hace un bot y cuánto espera antes. Con [framesMs], también cuánto tarda desde que terminan las animaciones de la pantalla. */
class BotMove(val action: JSONObject, val delayMs: Long, val framesMs: Long = -1)

/**
 * Jugador de mentira. Mira su propia pantalla y elige algo que se pueda hacer en ella, con los reflejos, la memoria y los despistes de
 * una persona. [words] da palabras para escribir y [skill], de 0 a 1, lo bien que se le da: cada bot, a lo suyo, y ninguno imbatible.
 */
class Bot(
    private val random: Random = Random,
    private val skill: Double = random.nextDouble(0.25, 0.9),
    private val words: () -> List<String> = { SpareWords },
) {
    /** Lo que ya ha hecho y no debe repetir. */
    private val done = mutableSetOf<String>()

    /** Su sitio en la mesa, para no elegirse a sí mismo. */
    var seat = -1

    /**
     * Qué hacer con [view], o nada. [again] si ya ha hecho algo en este paso de la partida. [heard] es lo que no sale en su pantalla
     * ([RoomGame.botHint]): lo que le dicen en voz alta o la respuesta, que acierta más o menos según lo listo que sea.
     */
    fun move(game: Game, view: JSONObject, again: Boolean = false, heard: JSONObject? = null): BotMove? = when {
        view.optString("phase") == "SERIES" -> move(Game.valueOf(view.getString("game")), view.getJSONObject("mini"), again, heard)?.let { move ->
            // Como en SeriesScreen: lo que no dice su paso, lleva el de la serie.
            if (!move.action.has("step")) move.action.put("step", view.getString("step"))
            move
        }
        view.has("ui") -> table(game, view, again, heard)
        else -> own(game, view, again, heard)
    }

    private fun pause(from: Double, to: Double) = (random.nextDouble(from, to) * 1000).toLong()
    private fun send(delay: Long, vararg values: Pair<String, Any>) = BotMove(act(*values), delay)
    private fun once(key: String) = done.add(key)
    private fun chance(probability: Double) = random.nextDouble() < probability

    /** Acierta entre [worst] y [best] de las veces, según se le dé. */
    private fun succeeds(worst: Double, best: Double) = chance(worst + (best - worst) * skill)

    /** Más tarda cuanto peor se le da: entre [quick] y [slow] segundos, cada vez algo distinto. */
    private fun takes(quick: Double, slow: Double) = ((quick + (slow - quick) * (1 - skill)) * random.nextDouble(0.75, 1.35) * 1000).toLong()

    /** Lo que tarda en tocar cuando algo cambia. De vez en cuando está mirando a otro lado. */
    private fun reflex() = if (chance(0.08)) random.nextLong(700, 1500) else (takes(0.25, 0.42) + random.nextInt(60)).coerceIn(230, 650)

    private fun gauss() = (random.nextDouble() + random.nextDouble() + random.nextDouble()) * 2 / 3 - 1

    private fun pool() = words().ifEmpty { SpareWords }
    private fun word() = pool().random(random)
    private fun wordFor(letter: String) = pool().filter { plain(it).startsWith(plain(letter)) }.randomOrNull(random).orEmpty()

    /** Un garabato de un solo trazo, en el formato de [strokesToJson]. */
    private fun doodle(color: Int): JSONArray {
        var x = random.nextInt(250, 750)
        var y = random.nextInt(250, 750)
        val points = mutableListOf(color, x, y)
        repeat(random.nextInt(6, 14)) {
            x = (x + random.nextInt(-160, 161)).coerceIn(60, 940)
            y = (y + random.nextInt(-160, 161)).coerceIn(60, 940)
            points += listOf(x, y)
        }
        return JSONArray(points)
    }

    // Juegos que describen su pantalla con ScreenBuilder: se elige entre lo que se puede tocar.

    private class Choice(val action: JSONObject, val weight: Double)

    private fun table(game: Game, view: JSONObject, again: Boolean, heard: JSONObject?): BotMove? {
        if (view.optString("phase") == "END") return null
        val step = view.getString("step")
        val frames = view.optJSONArray("frames")?.objects().orEmpty()
        val framesMs = frames.sumOf { it.getLong("ms") }
        val ui = view.getJSONArray("ui").objects()
        val buttons = view.getJSONArray("actions").objects()
        // Ya sabe a qué se juega, pero no contesta al instante.
        buttons.mapNotNull { it.optJSONObject("act") }.firstOrNull { it.has("ready") }?.let {
            return BotMove(JSONObject(it.toString()).put("step", step), framesMs + pause(1.0, 3.0), framesMs)
        }
        if (game == Game.SALIDA && framesMs > 0 && chance(0.04)) return BotMove(act("early" to true, "step" to step), framesMs * 3 / 4)
        val choices = when {
            heard?.has("number") == true -> listOf(Choice(act("answer" to "${estimate(heard)}"), 1.0))
            heard != null && succeeds(0.5, 0.92) -> listOf(Choice(heard, 1.0))
            else -> choices(game, ui, buttons, frames)
        }
        if (choices.isEmpty()) return timed(frames, view.optJSONObject("auto"), step)
        val action = JSONObject(pick(choices).toString()).put("step", step)
        val wait = ui.firstOrNull { it.getString("t") == "stopwatch" }?.let { aim(it, frames) } ?: tempo(game, again)
        return BotMove(action, framesMs + wait, framesMs)
    }

    /** Un número cerca del bueno. Los años se fallan por décadas, y lo demás, en proporción. */
    private fun estimate(heard: JSONObject): Long {
        val number = heard.getLong("number")
        if (heard.getBoolean("year")) return number + (gauss() * (60 - 50 * skill)).roundToLong()
        return (number * exp(gauss() * (1.4 - skill))).roundToLong().coerceAtLeast(0)
    }

    /** Cuenta los segundos de cabeza, más o menos. */
    private fun aim(stopwatch: JSONObject, frames: List<JSONObject>): Long {
        val left = stopwatch.getInt("target") * 1000L - frames.filter { frame -> frame.getJSONArray("ui").objects().any { it.getString("t") == "stopwatch" } }.sumOf { it.getLong("ms") }
        return (left * (1 + gauss() * (0.3 - 0.22 * skill))).toLong().coerceAtLeast(300)
    }

    /** Sin nada que tocar al final, quizá se puede tocar durante las animaciones, como en La trituradora. A veces se le pasa. */
    private fun timed(frames: List<JSONObject>, auto: JSONObject?, step: String): BotMove? {
        val live = frames.indices.filter { choices(null, frames[it].getJSONArray("ui").objects(), frames[it].getJSONArray("actions").objects()).isNotEmpty() }
        val chosen = random.nextInt(live.size + 10)
        if (chosen < live.size) {
            val frame = live[chosen]
            val action = pick(choices(null, frames[frame].getJSONArray("ui").objects(), frames[frame].getJSONArray("actions").objects()))
            val start = frames.take(frame).sumOf { it.getLong("ms") }
            return BotMove(JSONObject(action.toString()).put("step", step), start + frames[frame].getLong("ms") / 2)
        }
        return auto?.let { BotMove(JSONObject(it.toString()).put("step", step), frames.sumOf { frame -> frame.getLong("ms") } + 300) }
    }

    /** Lo que se tarda en decidir. En los juegos en los que se habla, más, para dar tiempo a hablar. */
    private fun tempo(game: Game?, again: Boolean) = when {
        game == Game.HOUSTON -> if (again) pause(1.5, 3.5) else pause(5.0, 10.0)
        game == Game.DETECTIVE -> pause(10.0, 20.0)
        game == Game.DIEZ -> pause(8.0, 15.0)
        game == Game.ROSCO -> pause(3.0, 6.0)
        game == Game.SUELTALA -> pause(4.0, 9.0)
        game == Game.LINCE -> takes(2.0, 6.0)
        game == Game.BINGO -> pause(1.5, 4.0)
        game == Game.FLASH -> takes(0.8, 2.2)
        game == Game.CUANTO || game == Game.ORDEN -> takes(4.0, 11.0)
        game == Game.SALIDA -> reflex()
        game == Game.TRAMPOSOS -> takes(0.8, 2.2)
        game == Game.DIFERENTE || game == Game.PATATA -> takes(1.0, 4.0)
        game == Game.EXPRES -> takes(7.0, 14.0)
        game == Game.MEMORIA || game == Game.ECO -> takes(1.8, 5.0)
        game in SoloGames -> takes(0.9, 2.8)
        again -> pause(0.7, 1.6)
        else -> pause(1.0, 3.0)
    }

    /** Volver atrás, cambiar la carta o terminar no hacen avanzar la partida, juzgar lo que se ha dicho es cosa de personas, y lo del anfitrión lo sigue haciendo la persona. */
    private fun useful(action: JSONObject) = listOf("back", "change", "doubt", "finish", "force", "next", "pair", "peek", "reset", "undo", "valid").none(action::has) &&
        action.opt("choose") != false && action.opt("move") != true

    private fun choices(game: Game?, ui: List<JSONObject>, buttons: List<JSONObject>, frames: List<JSONObject> = emptyList()): List<Choice> {
        val pieces = mutableListOf<JSONObject>()
        val fields = mutableMapOf<String, JSONObject>()
        for (block in ui) {
            when (block.getString("t")) {
                "options", "spots", "ticket", "timeline", "sea" -> pieces += block.getJSONArray("cells").objects().mapNotNull { it.optJSONObject("act") }
                "seats" -> pieces += block.getJSONArray("people").objects().mapNotNull { it.optJSONObject("act") }
                "grid" -> if (block.optInt("pick") > 0) pieces += picks(block, frames) else pieces += block.getJSONArray("cells").objects().mapNotNull { it.optJSONObject("act") }
                "piles" -> pieces += block.getJSONArray("people").objects().flatMap { it.getJSONArray("cards").objects() }.mapNotNull { it.optJSONObject("act") }
                "cards" -> pieces += block.getJSONArray("cards").objects().mapNotNull { it.optJSONObject("act") }
                "dice" -> block.getJSONArray("acts").let { acts -> pieces += List(acts.length()) { acts.optJSONObject(it) }.filterNotNull() }
                "wires" -> pieces += block.getJSONArray("wires").objects().mapNotNull { it.optJSONObject("act") }
                "push", "signal", "stopwatch" -> block.optJSONObject("act")?.let { pieces += it }
                "field", "keypad" -> fields[block.getString("id")] = block
            }
        }
        val special = when (game) {
            Game.BINGO, Game.FLASH -> bingo(ui)
            Game.LINCE -> lince(ui)
            else -> null
        }
        if (special != null) return special.map { Choice(it, 1.0) }
        val useful = pieces.filter(::useful)
        // Si se sabe qué está bien, como en los minijuegos, casi siempre acierta.
        val right = useful.filter { it.optBoolean("right") }
        val tapped = if (right.isNotEmpty() && useful.size > right.size) (if (succeeds(0.65, 0.97)) right else useful - right.toSet()) else useful
        val choices = tapped.map { Choice(it, 4.0 / tapped.size) }.toMutableList()
        for (button in buttons) {
            val action = button.optJSONObject("act") ?: continue
            if (!button.optBoolean("enabled", true) || !useful(action)) continue
            val needs = button.optString("needs")
            val filled = JSONObject(action.toString())
            if (needs.isNotEmpty()) filled.put(needs, fill(fields[needs]))
            choices += Choice(filled, if (button.getString("t") == "main") 4.0 else 1.0)
        }
        return choices
    }

    private fun pick(choices: List<Choice>): JSONObject {
        var left = random.nextDouble(choices.sumOf { it.weight })
        return choices.firstOrNull { choice -> (left - choice.weight).also { left = it } < 0 }?.action ?: choices.last().action
    }

    /** Lo que escribe en un campo de texto o en un teclado de números. */
    private fun fill(field: JSONObject?): String = when {
        field == null -> word()
        field.getString("t") == "keypad" -> List(field.optInt("max", 3)) { random.nextInt(10) }.joinToString("")
        field.optBoolean("number") -> if ("año" in field.optString("label").lowercase()) "${random.nextInt(1850, 2021)}" else "${random.nextInt(1, listOf(10, 100, 1000).random(random))}"
        else -> word()
    }.take(field?.optInt("max", 40)?.coerceAtLeast(1) ?: 40)

    /** Las casillas que se han iluminado antes, en orden, con algún olvido. */
    private fun remembered(frames: List<JSONObject>, cells: List<Int>): List<Int> {
        val pads = frames.flatMap { it.getJSONArray("ui").objects() }.filter { it.getString("t") == "grid" && it.optString("look") == "pads" }
        return pads.flatMap { grid -> grid.getJSONArray("cells").objects().withIndex().filter { !it.value.optBoolean("dim") }.map { it.index } }
            .map { if (succeeds(0.78, 0.98)) it else cells.random(random) }
    }

    /** Casillas que se tocan una tras otra: en orden si lo hay, o las que se acuerda. */
    private fun picks(block: JSONObject, frames: List<JSONObject>): List<JSONObject> {
        val count = block.getInt("pick")
        val order = block.optJSONArray("order")?.ints().orEmpty()
        val cells = block.getJSONArray("cells").objects().indices.filter { !block.getJSONArray("cells").getJSONObject(it).optBoolean("blank") }
        val picks = when {
            order.isNotEmpty() -> order
            block.optBoolean("repeats") -> remembered(frames, cells).ifEmpty { List(count) { cells.random(random) } }
            else -> (remembered(frames, cells) + cells.shuffled(random)).distinct().take(count)
        }
        if (picks.size < count) return emptyList()
        return listOf(act("picks" to JSONArray(picks), "errors" to if (order.isNotEmpty() && !succeeds(0.5, 0.9)) random.nextInt(1, 4) else 0))
    }

    /** Marca lo que ha salido, con retraso y no siempre. */
    private fun bingo(ui: List<JSONObject>): List<JSONObject>? {
        val tickets = ui.filter { it.getString("t") == "ticket" }
        if (tickets.isEmpty()) return null
        val called = ui.filter { it.getString("t") == "balls" }.flatMap { it.getJSONArray("numbers").ints() }.toSet()
        val marks = tickets.flatMap { it.getJSONArray("cells").objects() }.mapNotNull { it.optJSONObject("act") }.filter { it.optInt("mark") in called }
        return if (succeeds(0.8, 0.97)) marks.distinctBy { it.optInt("mark") } else emptyList()
    }

    /** Busca el dibujo que está en las dos tarjetas, aunque a veces se equivoca. */
    private fun lince(ui: List<JSONObject>): List<JSONObject>? {
        val spots = ui.filter { it.getString("t") == "spots" }
        val mine = spots.flatMap { it.getJSONArray("cells").objects() }.filter { it.has("act") }
        if (mine.isEmpty()) return null
        val center = spots.flatMap { it.getJSONArray("cells").objects() }.filter { !it.has("act") }.map { it.getString("text") }.toSet()
        val right = mine.filter { it.getString("text") in center }
        return (if (right.isNotEmpty() && succeeds(0.6, 0.95)) right else mine).map { it.getJSONObject("act") }
    }

    // Juegos con su propia pantalla.

    private fun own(game: Game, view: JSONObject, again: Boolean, heard: JSONObject?): BotMove? = when (game) {
        Game.ESMORGA -> esmorga(view, again, heard)
        Game.IMPOSTOR -> impostor(view)
        Game.ALDEA -> aldea(view)
        Game.ARTISTA -> artista(view)
        Game.TELEFONO -> telefono(view, heard)
        Game.DIBUJA -> dibuja(view, heard)
        Game.PISTA -> pista(view)
        Game.PREGUNTAS, Game.GATILLO -> quiz(view, heard)
        Game.REBANO -> rebano(view, heard)
        Game.RESPUESTAS -> respuestas(view, heard)
        Game.CATEGORIAS -> categorias(view)
        Game.CAOS -> caos(view, heard)
        Game.CODIGO -> codigo(view, heard)
        Game.PALABRAS, Game.RONDAS -> race(view)
        Game.BOMBA -> if (view.getString("phase") == "PLAY" && view.getBoolean("holds")) send(pause(2.0, 5.0), "pass" to true) else null
        Game.PREFIERES -> if (view.getString("phase") == "WRITE" && !view.optBoolean("done")) {
            send(pause(2.0, 5.0), "choice" to random.nextInt(view.getJSONArray("options").length()))
        } else {
            null
        }
        Game.FRENTE -> if (view.getString("phase") == "PLAY" && view.optBoolean("gives")) {
            send(pause(4.0, 8.0), "clue" to view.getInt("clue"), (if (chance(0.35)) "hit" else "miss") to true)
        } else {
            null
        }
        Game.SINTONIA -> when {
            view.getString("phase") == "CLUE" && view.getBoolean("guides") -> send(pause(4.0, 7.0), "told" to true)
            view.getString("phase") == "GUESS" && !view.optBoolean("done") ->
                send(pause(6.0, 14.0), "needle" to ((heard?.getInt("target") ?: 50) + gauss() * (55 - 40 * skill)).toInt().coerceIn(0, 100), "lock" to true)
            else -> null
        }
        else -> null
    }

    private fun esmorga(view: JSONObject, again: Boolean, heard: JSONObject?): BotMove? {
        val state = view.getJSONObject("state")
        val phase = state.getString("phase")
        val mini = view.optJSONObject("mini")
        if (mini != null) {
            return when (phase) {
                "DUEL" -> duel(mini)
                "QUIZ" -> if (mini.has("options") && mini.getBoolean("answers") && !mini.has("answer") && heard != null) send(pause(3.0, 8.0), "choice" to answer(heard, mini.getJSONArray("options").length())) else null
                else -> move(Game.valueOf(state.getString("game")), mini, again, heard)
            }
        }
        if (!view.getBoolean("acts")) return null
        val game = esmorgaFromJson(state)
        // Lo que tarda en verse cómo avanza su personaje, con algo de margen por si el móvil va lento.
        if (game.phase == Esmorga.Phase.MOVE) return BotMove(act("arrived" to game.moves), walkMs(game) + 1_500)
        if (game.phase == Esmorga.Phase.PRIZE) return BotMove(act("arrived" to game.moves), PRIZE_MS + 1_500)
        if (game.phase == Esmorga.Phase.EVENT) return BotMove(act("arrived" to game.moves), eventMs(game) + 1_500)
        // Antes de elegir minijuego hay que dejar que se lea el aviso.
        return esmorgaPlan(game, random)?.let { BotMove(it, pause(1.5, 3.0) + if (game.phase == Esmorga.Phase.GAME) NOTICE_MS else 0) }
    }

    private fun duel(view: JSONObject): BotMove? {
        if (!view.getBoolean("plays") || view.optBoolean("done")) return null
        return when (view.getString("phase")) {
            "READY" -> send(pause(1.0, 3.0), "done" to true)
            "GO" -> reflex().let { send(it, "touch" to it.toInt()) }
            else -> null
        }
    }

    private fun impostor(view: JSONObject): BotMove? = when (view.getString("phase")) {
        "DEAL" -> if (!view.optBoolean("done")) send(pause(2.0, 5.0), "done" to true) else null
        // Lo que se dice en voz alta lo juzgan antes las personas, si las hay.
        "GUESS" -> if (!view.optBoolean("caught")) send(pause(30.0, 40.0), "hit" to random.nextBoolean()) else null
        else -> null
    }

    private fun aldea(view: JSONObject): BotMove? {
        val phase = view.getString("phase")
        val targets = view.optJSONArray("targets")?.objects().orEmpty()
        fun target(chosen: JSONObject?) = send(pause(2.0, 5.0), "target" to (chosen ?: targets.random(random)).getInt("id"))
        return when {
            phase == "DEAL" -> if (!view.optBoolean("done")) send(pause(2.0, 5.0), "done" to true) else null
            phase == "HUNTER" -> if (view.optBoolean("shoots")) target(null) else null
            !view.getBoolean("alive") || targets.isEmpty() -> null
            phase == "NIGHT" -> {
                val chosen = targets.find { it.optBoolean("chosen") }
                // Los lobos tienen que ponerse de acuerdo: casi siempre sigue a los demás.
                val mates = targets.find { it.optJSONArray("by")?.length() ?: 0 > 0 }
                when {
                    view.has("seen") -> if (!view.optBoolean("done")) send(pause(2.0, 4.0), "done" to true) else null
                    chosen == null -> target(mates)
                    mates != null && mates !== chosen && chance(0.6) -> target(mates)
                    else -> null
                }
            }
            // Echarse a uno mismo no tiene sentido.
            phase == "DAY" -> if (!view.optBoolean("voted")) target(targets.filter { it.getInt("id") != seat }.randomOrNull(random)) else null
            else -> null
        }
    }

    private fun artista(view: JSONObject): BotMove? = when (view.getString("phase")) {
        "DEAL" -> if (!view.optBoolean("done")) send(pause(2.0, 5.0), "done" to true) else null
        "DRAW" -> if (view.optBoolean("draws")) send(pause(3.0, 6.0), "done" to JSONArray(listOf(doodle(view.getInt("player"))))) else null
        "GUESS" -> if (!view.optBoolean("caught")) send(pause(30.0, 40.0), "hit" to random.nextBoolean()) else null
        else -> null
    }

    private fun telefono(view: JSONObject, heard: JSONObject?): BotMove? {
        val step = view.getInt("step")
        if (step >= view.getInt("steps") || view.optBoolean("done")) return null
        // Pasa lo que le habría llegado a otro, para no estropear la cadena.
        if (heard != null) return BotMove(JSONObject(heard.toString()).put("step", step), pause(8.0, 16.0))
        if (step % 2 == 0) return send(pause(4.0, 9.0), "step" to step, "text" to word())
        return send(pause(6.0, 12.0), "step" to step, "strokes" to JSONArray(List(random.nextInt(2, 5)) { doodle(random.nextInt(PenColors.size)) }))
    }

    private fun dibuja(view: JSONObject, heard: JSONObject?): BotMove? {
        if (view.getString("phase") != "DRAW") return null
        if (view.optBoolean("draws")) {
            val strokes = view.getJSONArray("strokes")
            if (strokes.length() >= 6) return null
            return send(pause(2.0, 4.0), "strokes" to JSONArray(strokes.toString()).put(doodle(random.nextInt(PenColors.size))))
        }
        if (view.optBoolean("knows")) return null
        // Prueba con palabras del mismo largo, como haría cualquiera mirando los huecos.
        val turn = view.getInt("turn")
        val tries = (0 until 6).firstOrNull { once("dibuja$turn-$it") } ?: return null
        val letters = view.getString("word").count { it == '_' }
        // Cuanto más dibujo hay, más fácil es verlo.
        val sees = heard != null && tries > 0 && succeeds(0.05, 0.2 + 0.05 * tries)
        val guess = if (sees) heard.getString("word") else pool().filter { word -> word.count(Char::isLetterOrDigit) == letters }.takeIf { tries > 0 && it.isNotEmpty() }?.random(random) ?: word()
        return send(pause(7.0, 14.0), "guess" to guess)
    }

    private fun pista(view: JSONObject): BotMove? {
        if (view.optBoolean("guesses") || view.optBoolean("done")) return null
        val round = view.getInt("round")
        return when (view.getString("phase")) {
            "WRITE" -> if (view.optBoolean("done")) {
                null
            } else {
                val word = view.getString("word")
                val clues = pool().filter { ' ' !in it.trim() && clueError(it, word) == null }.shuffled(random).take(view.getInt("cluesEach"))
                send(pause(4.0, 8.0), "clues" to JSONArray(clues.ifEmpty { listOf("Pista") }))
            }
            "REVIEW" -> if (once("pista-show-$round")) send(pause(6.0, 10.0), "show" to true) else null
            "GUESS" -> send(pause(30.0, 40.0), "hit" to random.nextBoolean())
            else -> null
        }
    }

    /** Lo que responde a una pregunta: las difíciles las falla más. */
    private fun answer(heard: JSONObject, options: Int): Int {
        val right = heard.getInt("choice")
        val knows = chance((0.5 + 0.6 * skill - 0.55 * heard.getDouble("hard")).coerceIn(0.2, 0.93))
        return if (knows) right else ((0 until options) - right).random(random)
    }

    private fun quiz(view: JSONObject, heard: JSONObject?): BotMove? {
        if (view.getString("phase") != "ASK" || view.optInt("yours", -1) >= 0 || view.optBoolean("failed")) return null
        val read = view.optLong("read")
        val options = view.getJSONArray("choices").length()
        val thinking = takes(2.0, 6.0)
        return send(read + thinking, "choice" to if (heard == null) random.nextInt(options) else answer(heard, options), "round" to view.getInt("round"), "ms" to thinking)
    }

    /** Para que a veces coincidan, cada pregunta tiene unas pocas respuestas posibles. */
    private fun rebano(view: JSONObject, heard: JSONObject?): BotMove? {
        if (view.getString("phase") != "WRITE" || view.optBoolean("done")) return null
        val herd = pool().shuffled(Random(view.getString("question").hashCode())).take(3)
        return send(pause(10.0, 22.0), "answer" to if (heard != null && chance(0.5)) heard.getString("answer") else herd.random(random))
    }

    private fun respuestas(view: JSONObject, heard: JSONObject?): BotMove? = when (view.getString("phase")) {
        "WRITE" -> if (view.optBoolean("done")) null else send(pause(8.0, 18.0), "answer" to (heard?.optString("answer").orEmpty().ifEmpty { word() }))
        "VOTE" -> if (view.optBoolean("done")) {
            null
        } else {
            val options = view.getJSONArray("options").objects().withIndex().filter { !it.value.optBoolean("mine") }.map { it.index }
            val truth = heard?.optInt("truth", -1)?.takeIf { it in options && succeeds(0.1, 0.5) }
            (truth ?: options.randomOrNull(random))?.let { send(pause(5.0, 11.0), "vote" to it) }
        }
        else -> null
    }

    private fun categorias(view: JSONObject): BotMove? {
        val round = view.getInt("round")
        return when (view.getString("phase")) {
            // Escribe de una vez lo que se le ocurre y deja en blanco lo demás. Nunca grita «¡Tutti frutti!».
            "WRITE" -> if (once("categorias$round")) {
                val letter = view.getString("letter")
                val answers = view.getJSONArray("categories").strings().map { if (chance(0.8)) wordFor(letter) else "" }
                send(pause(10.0, 25.0), "draft" to JSONArray(answers))
            } else {
                null
            }
            "REVIEW" -> {
                val answers = view.getJSONArray("answers").objects()
                val target = answers.indices.filter { it != seat && answers[it].optBoolean("canObject") && answers[it].getString("text").isNotEmpty() }.randomOrNull(random)
                if (target != null && once("categorias$round-${view.getString("category")}") && chance(0.15)) send(pause(3.0, 6.0), "object" to target) else null
            }
            else -> null
        }
    }

    /** Cumple su orden si el mando es suyo. Si no, toca mandos al azar, porque no oye lo que piden los demás. */
    private fun caos(view: JSONObject, heard: JSONObject?): BotMove? {
        if (view.getString("phase") == "READY" && !view.optBoolean("done")) return send(pause(1.0, 3.0), "ready" to true)
        if (view.getString("phase") != "PLAY") return null
        // A veces no se entera de lo que le piden.
        if (heard != null && succeeds(0.55, 0.9)) return send(pause(1.5, 4.0), "control" to heard.getInt("control"), "value" to heard.getInt("value"))
        val panel = view.getJSONArray("panel").objects()
        val order = view.getJSONObject("order")
        val own = panel.indexOfFirst { it.getString("name") == order.getString("name") }
        if (own >= 0 && chance(0.85)) return send(pause(1.5, 3.5), "control" to own, "value" to order.getInt("value"))
        val control = panel.indices.random(random)
        val values = ControlKind.valueOf(panel[control].getString("kind")).values
        val value = ((0 until values) - panel[control].getInt("value")).randomOrNull(random) ?: 0
        return send(pause(2.5, 6.0), "control" to control, "value" to value)
    }

    private fun codigo(view: JSONObject, heard: JSONObject?): BotMove? {
        val phase = view.getString("phase")
        if (phase == TEAMS || view.getString("team") != view.getString("yourTeam")) return null
        val guide = view.getBoolean("isGuide")
        val open = view.getJSONArray("open").ints().toSet()
        val selected = view.getInt("selected")
        return when {
            phase == "PASS" || phase == "CLUE" -> if (guide) send(pause(5.0, 10.0), "clue" to random.nextInt(1, 4)) else null
            phase != "GUESS" || guide -> null
            selected >= 0 && selected !in open -> send(pause(2.0, 4.0), "reveal" to selected)
            heard != null && succeeds(0.4, 0.85) -> BotMove(heard, pause(5.0, 11.0))
            chance(0.7) -> (view.getJSONArray("words").strings().indices - open).randomOrNull(random)?.let { send(pause(4.0, 8.0), "select" to it) }
            else -> send(pause(2.0, 4.0), "stop" to true)
        }
    }

    /** Quien explica marca a quién acierta, o pasa. */
    private fun race(view: JSONObject): BotMove? {
        if (!view.optBoolean("plays")) return null
        val number = view.getInt("number")
        val guessers = view.optJSONArray("guessers")?.ints().orEmpty().ifEmpty { listOf(view.getInt("active")) }
        return if (view.optInt("passes") > 0 && chance(0.3)) {
            send(pause(4.0, 8.0), "card" to number, "pass" to true)
        } else {
            send(pause(4.0, 8.0), "card" to number, "hit" to guessers.random(random))
        }
    }
}

/** Partes de la vista que cambian solas con el tiempo y no dicen nada nuevo. */
private val Volatile = setOf("left", "progress")

/** La vista sin lo que cambia solo, para saber si ha pasado algo. */
private fun comparable(value: Any?): Any? = when (value) {
    is JSONObject -> if (value.optString("t") in Volatile) null else JSONObject().also { copy -> value.keys().forEach { key -> if (key !in Volatile) copy.put(key, comparable(value.get(key)) ?: JSONObject.NULL) } }
    is JSONArray -> JSONArray(List(value.length()) { comparable(value.get(it)) ?: JSONObject.NULL })
    else -> value
}

private val StepKeys = listOf("step", "phase", "round", "turn", "number", "clue", "night")

/** Qué paso de la partida enseña una vista. Dentro de un paso, lo que hace un bot va más rápido. */
private fun stepOf(view: JSONObject): String = StepKeys.joinToString("|") { view.opt(it)?.toString().orEmpty() } +
    view.optJSONObject("state")?.let { "/${it.opt("phase")}${it.opt("turn")}" }.orEmpty() + view.optJSONObject("mini")?.let { "/" + stepOf(it) }.orEmpty()

/** Si se repite lo mismo sin cambiar nada, lo que se espera antes de probar otra cosa. */
private const val BOT_RETRY_MS = 15_000L

/**
 * Hace jugar a los bots de una partida, cada uno en su asiento y a su ritmo. Hay que llamar a [update] cada vez que cambie algo. [post]
 * programa algo para dentro de unos milisegundos y devuelve cómo cancelarlo.
 */
class BotTable(
    private val game: Game,
    private val engine: RoomGame,
    bots: Map<Int, Bot>,
    private val clock: () -> Long,
    private val post: (Long, () -> Unit) -> (() -> Unit),
    private val act: (Int, JSONObject) -> Unit,
) {
    private class Plan(val view: String, val step: String, val move: BotMove?, val cancel: () -> Unit)
    private class Seen(val step: String, val since: Long) {
        var actedOn = ""
        var actedAt = Long.MIN_VALUE
    }

    private val bots = bots.toMutableMap()
    private val plans = mutableMapOf<Int, Plan>()

    init {
        bots.forEach { (seat, bot) -> bot.seat = seat }
    }

    /** Un bot ocupa el sitio de alguien que se ha ido. */
    fun add(seat: Int, bot: Bot) {
        bot.seat = seat
        bots[seat] = bot
        update()
    }

    /** Y se lo devuelve si vuelve. */
    fun remove(seat: Int) {
        bots -= seat
        plans.remove(seat)?.cancel?.invoke()
        if (puppet == seat) puppet = -1
    }

    private val seen = mutableMapOf<Int, Seen>()
    private var stopped = false

    /** Bot por el que juega ahora la persona. Mientras, se está quieto. */
    var puppet = -1
        set(value) {
            plans.remove(value)?.cancel?.invoke()
            field = value
            update()
        }

    fun update() {
        if (stopped) return
        for (seat in bots.keys) if (seat !in plans && seat != puppet) plan(seat)
    }

    fun stop() {
        stopped = true
        plans.values.forEach { it.cancel() }
        plans.clear()
    }

    private fun seenFor(seat: Int, step: String) = seen[seat]?.takeIf { it.step == step } ?: Seen(step, clock()).also { seen[seat] = it }

    private fun plan(seat: Int) {
        val view = engine.view(seat)
        val key = comparable(view).toString()
        val step = stepOf(view)
        val state = seenFor(seat, step)
        val now = clock()
        val again = state.actedAt >= state.since
        if (state.actedOn == key && now - state.actedAt < BOT_RETRY_MS) {
            plans[seat] = Plan(key, step, null, post(state.actedAt + BOT_RETRY_MS - now) { if (plans.remove(seat) != null) update() })
            return
        }
        val move = bots.getValue(seat).move(game, view, again, engine.botHint(seat)) ?: return
        // La primera vez se cuenta desde que apareció la pantalla, para respetar sus animaciones.
        val delay = if (again) move.delayMs else (state.since + move.delayMs - now).coerceAtLeast(100)
        plans[seat] = Plan(key, step, move, post(delay) { fire(seat) })
    }

    private fun fire(seat: Int) {
        val plan = plans.remove(seat) ?: return
        if (stopped || seat == puppet || plan.move == null) return
        val view = engine.view(seat)
        val key = comparable(view).toString()
        val step = stepOf(view)
        // Si ha cambiado de paso, lo que iba a hacer ya no vale: vuelve a pensarlo con calma.
        if (step != plan.step) return update()
        val move = if (key == plan.view) plan.move else bots.getValue(seat).move(game, view, true, engine.botHint(seat)) ?: return update()
        val state = seenFor(seat, step)
        val now = clock()
        val action = JSONObject(move.action.toString())
        if (move.framesMs >= 0 && !action.has("ms")) action.put("ms", (now - state.since - move.framesMs).coerceAtLeast(0))
        state.actedOn = key
        state.actedAt = now
        act(seat, action)
    }
}
