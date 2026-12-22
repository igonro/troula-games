package io.github.igonro.troulagames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// Versión 3 con corrección M: un solo bloque y sitio de sobra para la dirección de una sala.
private const val QR_SIZE = 29
private const val DATA_BYTES = 44
private const val CHECK_BYTES = 26
private const val MAX_TEXT_BYTES = DATA_BYTES - 2

/** Formato: corrección M y máscara 0, con su propia corrección de errores ya calculada. */
private const val FORMAT_BITS = 0b101010000010010

/** Casillas negras de un código QR, por filas. */
fun qrCode(text: String): List<BooleanArray> {
    val content = text.toByteArray()
    require(content.size <= MAX_TEXT_BYTES) { "No cabe: $text" }
    val data = qrData(content)
    return QrMatrix().apply { fill(data + errorCorrection(data)) }.dark
}

private fun qrData(content: ByteArray): List<Int> {
    // Tipo «bytes» (4), longitud y contenido, desplazados medio byte. El hueco final se rellena como pide la norma.
    val nibbles = mutableListOf(4, content.size shr 4, content.size and 15)
    content.forEach { nibbles += listOf(it.toInt() and 0xFF shr 4, it.toInt() and 15) }
    nibbles += 0
    val bytes = nibbles.chunked(2) { (high, low) -> high * 16 + low }
    return bytes + List(DATA_BYTES - bytes.size) { if (it % 2 == 0) 0xEC else 0x11 }
}

/** Producto en el cuerpo de 256 elementos que usan los códigos QR. */
private fun multiply(a: Int, b: Int): Int {
    var result = 0
    for (bit in 7 downTo 0) {
        result = (result shl 1) xor ((result shr 7) * 0x11D)
        if (b shr bit and 1 == 1) result = result xor a
    }
    return result
}

/** Resto de Reed-Solomon. */
private fun errorCorrection(data: List<Int>): List<Int> {
    val divisor = IntArray(CHECK_BYTES).also { it[CHECK_BYTES - 1] = 1 }
    var root = 1
    repeat(CHECK_BYTES) {
        for (i in divisor.indices) divisor[i] = multiply(divisor[i], root) xor (divisor.getOrNull(i + 1) ?: 0)
        root = multiply(root, 2)
    }
    var rest = List(CHECK_BYTES) { 0 }
    data.forEach { byte ->
        val factor = byte xor rest.first()
        rest = (rest.drop(1) + 0).mapIndexed { i, it -> it xor multiply(divisor[i], factor) }
    }
    return rest
}

private class QrMatrix {
    val dark = List(QR_SIZE) { BooleanArray(QR_SIZE) }
    private val reserved = List(QR_SIZE) { BooleanArray(QR_SIZE) }

    private fun set(x: Int, y: Int, value: Boolean) {
        if (x !in 0 until QR_SIZE || y !in 0 until QR_SIZE) return
        dark[y][x] = value
        reserved[y][x] = true
    }

    /** Cuadrados concéntricos, blancos a las distancias de [white] del centro. */
    private fun squares(centerX: Int, centerY: Int, radius: Int, white: Set<Int>) {
        for (y in -radius..radius) for (x in -radius..radius) {
            set(centerX + x, centerY + y, maxOf(kotlin.math.abs(x), kotlin.math.abs(y)) !in white)
        }
    }

    init {
        for (i in 0 until QR_SIZE) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        squares(3, 3, 4, setOf(2, 4))
        squares(QR_SIZE - 4, 3, 4, setOf(2, 4))
        squares(3, QR_SIZE - 4, 4, setOf(2, 4))
        squares(QR_SIZE - 7, QR_SIZE - 7, 2, setOf(1))
        for (i in 0..14) {
            val bit = FORMAT_BITS shr i and 1 == 1
            when {
                i < 6 -> set(8, i, bit)
                i < 8 -> set(8, i + 1, bit)
                i == 8 -> set(7, 8, bit)
                else -> set(14 - i, 8, bit)
            }
            if (i < 8) set(QR_SIZE - 1 - i, 8, bit) else set(8, QR_SIZE - 15 + i, bit)
        }
        set(8, QR_SIZE - 8, true)
    }

    /** Coloca los datos en zigzag, de dos en dos columnas desde la derecha. */
    fun fill(bytes: List<Int>) {
        var bit = 0
        for (pair in 0 until QR_SIZE / 2) {
            // La columna 6 es de guía y se salta.
            val right = (QR_SIZE - 1 - 2 * pair).let { if (it <= 6) it - 1 else it }
            for (step in 0 until QR_SIZE) for (x in listOf(right, right - 1)) {
                val y = if (pair % 2 == 0) QR_SIZE - 1 - step else step
                if (reserved[y][x]) continue
                val value = bit < bytes.size * 8 && bytes[bit / 8] shr (7 - bit % 8) and 1 == 1
                dark[y][x] = value != ((x + y) % 2 == 0)
                bit++
            }
        }
    }
}

@Composable
fun QrCode(text: String, description: String) {
    val modules = remember(text) { qrCode(text) }
    Canvas(
        Modifier
            .clip(CardShape)
            .background(Color.White)
            .padding(24.dp)
            .size(174.dp)
            .semantics { contentDescription = description },
    ) {
        // Con un tamaño entero no quedan rayas entre las casillas.
        val side = (size.width / QR_SIZE).toInt().toFloat()
        modules.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark -> if (dark) drawRect(Color.Black, Offset(x * side, y * side), Size(side, side)) }
        }
    }
}
