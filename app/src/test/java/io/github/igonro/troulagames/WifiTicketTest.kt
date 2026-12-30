package io.github.igonro.troulagames

import org.junit.Assert.*
import org.junit.Test
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

class WifiTicketTest {
    private fun read(text: String): String {
        val matrix = checkNotNull(qrCode(text))
        val side = (matrix.size + 8) * 5
        val pixels = IntArray(side * side) {
            if (matrix.getOrNull(it / side / 5 - 4)?.getOrNull(it % side / 5 - 4) == true) 0 else 0xffffff
        }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))).text
    }

    @Test fun invitationAndBrowserCodes() {
        val ticket = WifiTicket("Android;AP", "abcd:1234", "192.168.53.1")
        val scanned = checkNotNull(WifiTicket.parse(read(ticket.invitation)))
        assertEquals(ticket.invitation, scanned.invitation)
        assertEquals("WIFI:T:WPA;S:Android\\;AP;P:abcd\\:1234;;", read(ticket.wifi))
        assertEquals("http://192.168.53.1:47613", read("http://192.168.53.1:47613"))
    }

    @Test fun rejectsMalformedOrExternalDestinations() {
        for (ip in listOf("127.0.0.1", "8.8.8.8", "192.168.0.300", "172.32.0.1", "10.0.0.1:80"))
            assertNull(WifiTicket.parse(WifiTicket("AP", "12345678", ip).invitation))
        assertNull(WifiTicket.parse("TROULA1\n10.0.0.1\nap\nshort"))
        assertNull(WifiTicket.parse("TROULA1\n10.0.0.1\nap\n12345678\nextra"))
    }
}
