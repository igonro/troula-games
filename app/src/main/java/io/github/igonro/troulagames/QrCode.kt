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

/** Tamaños con corrección L, que en una pantalla basta y permite un código con casillas más grandes. Todos caben en un solo bloque. */
private enum class QrSize(val side: Int, val dataBytes: Int, val checkBytes: Int) {
    SMALL(25, 34, 10),
    MEDIUM(29, 55, 15),
    LARGE(33, 80, 20),
    HUGE(37, 108, 26),
}

/** Bytes que no son del texto: el tipo, la longitud y el final. */
private const val HEADER_BYTES = 2

/** Formato: corrección L y máscara 0, con su propia corrección de errores ya calculada. */
private const val FORMAT_BITS = 0b111011111000100

/** Casillas negras de un código QR, por filas, o nulo si el texto no cabe. */
fun qrCode(text: String): List<BooleanArray>? {
    val content = text.toByteArray()
    val size = QrSize.entries.find { content.size <= it.dataBytes - HEADER_BYTES } ?: return null
    val data = qrData(content, size.dataBytes)
    return QrMatrix(size.side).apply { fill(data + errorCorrection(data, size.checkBytes)) }.dark
}

private fun qrData(content: ByteArray, size: Int): List<Int> {
    // Tipo «bytes» (4), longitud y contenido, desplazados medio byte. El hueco final se rellena como pide la norma.
    val nibbles = mutableListOf(4, content.size shr 4, content.size and 15)
    content.forEach { nibbles += listOf(it.toInt() and 0xFF shr 4, it.toInt() and 15) }
    nibbles += 0
    val bytes = nibbles.chunked(2) { (high, low) -> high * 16 + low }
    return bytes + List(size - bytes.size) { if (it % 2 == 0) 0xEC else 0x11 }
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
private fun errorCorrection(data: List<Int>, size: Int): List<Int> {
    val divisor = IntArray(size).also { it[size - 1] = 1 }
    var root = 1
    repeat(size) {
        for (i in divisor.indices) divisor[i] = multiply(divisor[i], root) xor (divisor.getOrNull(i + 1) ?: 0)
        root = multiply(root, 2)
    }
    var rest = List(size) { 0 }
    data.forEach { byte ->
        val factor = byte xor rest.first()
        rest = (rest.drop(1) + 0).mapIndexed { i, it -> it xor multiply(divisor[i], factor) }
    }
    return rest
}

private class QrMatrix(private val size: Int) {
    val dark = List(size) { BooleanArray(size) }
    private val reserved = List(size) { BooleanArray(size) }

    private fun set(x: Int, y: Int, value: Boolean) {
        if (x !in 0 until size || y !in 0 until size) return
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
        for (i in 0 until size) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        squares(3, 3, 4, setOf(2, 4))
        squares(size - 4, 3, 4, setOf(2, 4))
        squares(3, size - 4, 4, setOf(2, 4))
        squares(size - 7, size - 7, 2, setOf(1))
        for (i in 0..14) {
            val bit = FORMAT_BITS shr i and 1 == 1
            when {
                i < 6 -> set(8, i, bit)
                i < 8 -> set(8, i + 1, bit)
                i == 8 -> set(7, 8, bit)
                else -> set(14 - i, 8, bit)
            }
            if (i < 8) set(size - 1 - i, 8, bit) else set(8, size - 15 + i, bit)
        }
        set(8, size - 8, true)
    }

    /** Coloca los datos en zigzag, de dos en dos columnas desde la derecha. */
    fun fill(bytes: List<Int>) {
        var bit = 0
        for (pair in 0 until size / 2) {
            // La columna 6 es de guía y se salta.
            val right = (size - 1 - 2 * pair).let { if (it <= 6) it - 1 else it }
            for (step in 0 until size) for (x in listOf(right, right - 1)) {
                val y = if (pair % 2 == 0) size - 1 - step else step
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
    val modules = remember(text) { qrCode(text) } ?: return
    Canvas(
        Modifier
            .clip(CardShape)
            .background(Color.White)
            .padding(20.dp)
            .size(200.dp)
            .semantics { contentDescription = description },
    ) {
        // Con un tamaño entero no quedan rayas entre las casillas.
        val side = (size.width / modules.size).toInt().toFloat()
        val margin = (size.width - side * modules.size) / 2
        modules.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark -> if (dark) drawRect(Color.Black, Offset(margin + x * side, margin + y * side), Size(side, side)) }
        }
    }
}
