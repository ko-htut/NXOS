package dev.nx1.messages

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** MMS PDU reading and writing (run: ./gradlew testReleaseUnitTest). */
class PduTest {
    private fun bytes(vararg parts: Any): ByteArray = ByteArrayOutputStream().apply {
        for (p in parts) when (p) {
            is Int -> write(p)
            is String -> { write(p.toByteArray(Charsets.UTF_8)); write(0) }
            is ByteArray -> write(p)
        }
    }.toByteArray()

    @Test fun sendRequestRoundTrip() {
        val image = ByteArray(300) { (it * 7).toByte() }
        val text = "မင်္ဂလာပါ hello"
        val parts = listOf(
            MmsPart("application/smil", Pdu.smil("image.jpg", "text.txt").toByteArray(), Pdu.UTF8, "smil.xml", "<smil>", "smil.xml"),
            MmsPart("image/jpeg", image, name = "image.jpg", contentId = "<image>", contentLocation = "image.jpg"),
            MmsPart("text/plain", text.toByteArray(), Pdu.UTF8, "text.txt", "<text>", "text.txt"),
        )
        val pdu = Pdu.parse(Pdu.sendRequest("NX1", listOf("+95 9 123 456", "09777"), "ခေါင်းစဉ်", parts))
        assertEquals(Pdu.SEND_REQ, pdu.type)
        assertEquals("NX1", pdu.transactionId)
        assertEquals(listOf("+959123456", "09777"), pdu.to)
        assertEquals("ခေါင်းစဉ်", pdu.subject)
        assertEquals(Pdu.MULTIPART_RELATED, pdu.contentType)
        assertEquals(3, pdu.parts.size)
        assertTrue(pdu.parts[0].isSmil)
        assertEquals("image/jpeg", pdu.parts[1].contentType)
        assertArrayEquals(image, pdu.parts[1].data)
        assertEquals("<image>", pdu.parts[1].contentId)
        assertEquals("image.jpg", pdu.parts[1].contentLocation)
        assertEquals("text/plain", pdu.parts[2].contentType)
        assertEquals(text, pdu.parts[2].text())
        assertEquals(Pdu.UTF8, pdu.parts[2].charset)
    }

    @Test fun notification() {
        val from = "+959123456/TYPE=PLMN"
        val subject = "ပုံ".toByteArray(Charsets.UTF_8)
        val data = bytes(
            0x8C, Pdu.NOTIFICATION_IND,
            0x98, "T123",
            0x8D, 0x92,
            0x89, from.length + 2, 0x80, from,
            0x8A, 0x80,                                   // message class: personal
            0x8E, 0x02, 0x01, 0xF4,                       // size 500
            0x88, 0x05, 0x81, 0x03, 0x01, 0x51, 0x80,     // expiry: relative 86400 s
            0x83, "http://mmsc.example/abc",
            0x96, subject.size + 3, 0xEA, 0x7F, subject, 0x00,
        )
        val pdu = Pdu.parse(data)
        assertEquals(Pdu.NOTIFICATION_IND, pdu.type)
        assertEquals("T123", pdu.transactionId)
        assertEquals("+959123456", pdu.from)
        assertEquals(500L, pdu.messageSize)
        assertEquals(86400L, pdu.expiry)
        assertTrue(pdu.expiryRelative)
        assertEquals("http://mmsc.example/abc", pdu.contentLocation)
        assertEquals("ပုံ", pdu.subject)
    }

    @Test fun retrieveConfWithShortTypes() {
        // retrieve-conf, multipart/mixed as a short integer, one text/plain part (short type, no charset).
        val body = "hi".toByteArray()
        val data = bytes(
            0x8C, Pdu.RETRIEVE_CONF, 0x8D, 0x92,
            0x89, 0x07, 0x80, "09777",
            0x85, 0x04, 0x65, 0x00, 0x00, 0x00,
            0x84, 0xA3,
            0x01,                    // one part
            0x01, body.size,         // headers length, data length
            0x83,                    // text/plain
            body,
        )
        val pdu = Pdu.parse(data)
        assertEquals(Pdu.RETRIEVE_CONF, pdu.type)
        assertEquals("09777", pdu.from)
        assertEquals(0x65000000L, pdu.date)
        assertEquals(Pdu.MULTIPART_MIXED, pdu.contentType)
        assertEquals(1, pdu.parts.size)
        assertEquals("text/plain", pdu.parts[0].contentType)
        assertEquals("hi", pdu.parts[0].text())
    }

    @Test fun notifyResponse() {
        val pdu = Pdu.parse(Pdu.notifyResponse("T9"))
        assertEquals(Pdu.NOTIFYRESP_IND, pdu.type)
        assertEquals("T9", pdu.transactionId)
        assertEquals(Pdu.STATUS_RETRIEVED, pdu.status)
    }

    @Test fun sendConfirmation() {
        val pdu = Pdu.parse(bytes(0x8C, Pdu.SEND_CONF, 0x98, "NX1", 0x8D, 0x92, 0x92, 0x80, 0x8B, "MID-1"))
        assertEquals(Pdu.SEND_CONF, pdu.type)
        assertEquals(Pdu.RESPONSE_OK, pdu.responseStatus)
        assertEquals("MID-1", pdu.messageId)
    }

    @Test fun addresses() {
        assertEquals("+959123", Pdu.address("+959123/TYPE=PLMN"))
        assertEquals("+959123/TYPE=PLMN", Pdu.toAddress("+95 9 123"))
        assertEquals("a@b.c", Pdu.toAddress("a@b.c"))
    }
}
