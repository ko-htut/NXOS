package dev.nx1.messages

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/** One part of an MMS (a picture, the text, the SMIL layout). */
class MmsPart(
    val contentType: String,
    val data: ByteArray,
    val charset: Int = 0,
    val name: String? = null,
    val contentId: String? = null,
    val contentLocation: String? = null,
) {
    val isText get() = contentType.startsWith("text/")
    val isSmil get() = contentType == "application/smil"
    val isImage get() = contentType.startsWith("image/")

    /** The part as text, in its charset (UTF-8 when it names none). */
    fun text(): String = Pdu.decode(data, charset)
}

/** The header fields NX Messages uses from an MMS PDU, and its parts. Times are in seconds, as in the PDU. */
class MmsPdu(
    val type: Int,
    val transactionId: String? = null,
    val from: String? = null,
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    val subject: String? = null,
    val date: Long = 0,
    val contentLocation: String? = null,
    val messageSize: Long = 0,
    /** Absolute expiry in seconds, or a relative one with [expiryRelative]. */
    val expiry: Long = 0,
    val expiryRelative: Boolean = false,
    val messageId: String? = null,
    val contentType: String? = null,
    val responseStatus: Int = 0,
    val status: Int = 0,
    val parts: List<MmsPart> = emptyList(),
)

/**
 * MMS PDUs (OMA MMS encapsulation over WAP WSP encoding): reads notifications and received messages, and writes
 * send requests and notification responses. Pure Kotlin, no Android classes, so it runs in the JVM unit tests.
 */
object Pdu {
    // X-Mms-Message-Type values
    const val SEND_REQ = 0x80
    const val SEND_CONF = 0x81
    const val NOTIFICATION_IND = 0x82
    const val NOTIFYRESP_IND = 0x83
    const val RETRIEVE_CONF = 0x84
    const val ACKNOWLEDGE_IND = 0x85
    const val DELIVERY_IND = 0x86

    // X-Mms-Status in a notification response
    const val STATUS_RETRIEVED = 0x81
    const val STATUS_DEFERRED = 0x83

    // X-Mms-Response-Status "Ok" in a send confirmation
    const val RESPONSE_OK = 0x80

    // MMS header fields (the WSP short-integer, without the top bit)
    private const val H_BCC = 0x01
    private const val H_CC = 0x02
    private const val H_CONTENT_LOCATION = 0x03
    private const val H_CONTENT_TYPE = 0x04
    private const val H_DATE = 0x05
    private const val H_EXPIRY = 0x08
    private const val H_FROM = 0x09
    private const val H_MESSAGE_ID = 0x0B
    private const val H_MESSAGE_TYPE = 0x0C
    private const val H_MMS_VERSION = 0x0D
    private const val H_MESSAGE_SIZE = 0x0E
    private const val H_RESPONSE_STATUS = 0x12
    private const val H_STATUS = 0x15
    private const val H_SUBJECT = 0x16
    private const val H_TO = 0x17
    private const val H_TRANSACTION_ID = 0x18

    // Part header fields (WSP)
    private const val P_CONTENT_LOCATION = 0x0E
    private const val P_CONTENT_ID = 0x40

    // Content-type parameters (WSP well-known parameters)
    private const val PARAM_CHARSET = 0x01
    private const val PARAM_TYPE_INT = 0x03
    private const val PARAM_NAME = 0x05
    private const val PARAM_FILENAME = 0x06
    private const val PARAM_TYPE = 0x09
    private const val PARAM_START = 0x0A
    private const val PARAM_START_INFO = 0x0B
    private const val PARAM_NAME2 = 0x17
    private const val PARAM_FILENAME2 = 0x18

    const val MMS_VERSION_1_2 = 0x92
    const val UTF8 = 106

    /** WSP well-known content types, by their short-integer code. */
    private val TYPES = arrayOf(
        "*/*", "text/*", "text/html", "text/plain", "text/x-hdml", "text/x-ttml", "text/x-vCalendar", "text/x-vCard",
        "text/vnd.wap.wml", "text/vnd.wap.wmlscript", "text/vnd.wap.wta-event", "multipart/*", "multipart/mixed",
        "multipart/form-data", "multipart/byterantes", "multipart/alternative", "application/*", "application/java-vm",
        "application/x-www-form-urlencoded", "application/x-hdmlc", "application/vnd.wap.wmlc",
        "application/vnd.wap.wmlscriptc", "application/vnd.wap.wta-eventc", "application/vnd.wap.uaprof",
        "application/vnd.wap.wtls-ca-certificate", "application/vnd.wap.wtls-user-certificate",
        "application/x-x509-ca-cert", "application/x-x509-user-cert", "image/*", "image/gif", "image/jpeg", "image/tiff",
        "image/png", "image/vnd.wap.wbmp", "application/vnd.wap.multipart.*", "application/vnd.wap.multipart.mixed",
        "application/vnd.wap.multipart.form-data", "application/vnd.wap.multipart.byteranges",
        "application/vnd.wap.multipart.alternative", "application/xml", "text/xml", "application/vnd.wap.wbxml",
        "application/x-x968-cross-cert", "application/x-x968-ca-cert", "application/x-x968-user-cert", "text/vnd.wap.si",
        "application/vnd.wap.sic", "text/vnd.wap.sl", "application/vnd.wap.slc", "text/vnd.wap.co",
        "application/vnd.wap.coc", "application/vnd.wap.multipart.related", "application/vnd.wap.sia",
        "text/vnd.wap.connectivity-xml", "application/vnd.wap.connectivity-wbxml", "application/pkcs7-mime",
        "application/vnd.wap.hashed-certificate", "application/vnd.wap.signed-certificate",
        "application/vnd.wap.cert-response", "application/xhtml+xml", "application/wml+xml", "text/css",
        "application/vnd.wap.mms-message", "application/vnd.wap.rollover-certificate",
    )

    const val MULTIPART_RELATED = "application/vnd.wap.multipart.related"
    const val MULTIPART_MIXED = "application/vnd.wap.multipart.mixed"

    // -- Reading ------------------------------------------------------------------------------------------------------

    class FormatException(msg: String) : Exception(msg)

    private class Reader(val b: ByteArray, var pos: Int = 0, val end: Int = b.size) {
        fun more() = pos < end
        fun peek(): Int = if (pos < end) b[pos].toInt() and 0xFF else throw FormatException("end of PDU")
        fun u8(): Int = peek().also { pos++ }

        fun uintvar(): Long {
            var v = 0L
            repeat(5) {
                val x = u8()
                v = (v shl 7) or (x and 0x7F).toLong()
                if (x and 0x80 == 0) return v
            }
            throw FormatException("uintvar too long")
        }

        fun valueLength(): Int {
            val x = u8()
            return when {
                x <= 30 -> x
                x == 31 -> uintvar().toInt()
                else -> throw FormatException("not a value length: $x")
            }
        }

        /** Text-string or quoted-string up to its NUL. */
        fun text(): String {
            if (peek() == 0x7F || peek() == 0x22) pos++
            val start = pos
            while (pos < end && b[pos].toInt() != 0) pos++
            val s = String(b, start, pos - start, Charsets.UTF_8)
            if (pos < end) pos++
            return s
        }

        fun longInt(): Long {
            val n = u8()
            if (n > 30) throw FormatException("not a long integer")
            var v = 0L
            repeat(n) { v = (v shl 8) or u8().toLong() }
            return v
        }

        /** Short-integer or long-integer. */
        fun integer(): Long = if (peek() >= 0x80) (u8() and 0x7F).toLong() else longInt()

        /** Encoded-string-value: a text-string, or a length, a charset and the text. */
        fun encodedString(): String {
            if (peek() > 31) return text()
            val len = valueLength()
            val stop = pos + len
            val charset = if (peek() >= 0x80 || peek() <= 30) integer().toInt() else 0
            var start = pos
            if (start < stop && (b[start].toInt() and 0xFF) == 0x7F) start++
            var last = stop
            while (last > start && b[last - 1].toInt() == 0) last--
            pos = stop
            return decode(b.copyOfRange(start, last), charset)
        }

        /** Skips one value of an unknown header, by its first byte (WSP value encoding). */
        fun skipValue() {
            val x = peek()
            when {
                x <= 30 -> { pos++; pos += x }
                x == 31 -> { pos++; pos += uintvar().toInt() }
                x < 0x80 -> text()
                else -> pos++
            }
        }

        class ContentType(val type: String, val charset: Int, val name: String?, val start: String?, val related: String?)

        fun contentType(): ContentType {
            val x = peek()
            if (x >= 0x80) { pos++; return ContentType(wellKnown(x and 0x7F), 0, null, null, null) }
            if (x >= 0x20) return ContentType(text(), 0, null, null, null)
            val len = valueLength()
            val stop = pos + len
            val type = if (peek() >= 0x80) wellKnown(u8() and 0x7F) else text()
            var charset = 0; var name: String? = null; var start: String? = null; var related: String? = null
            while (pos < stop) {
                if (peek() >= 0x80) {
                    when (u8() and 0x7F) {
                        PARAM_CHARSET -> charset = if (peek() == 0x80) { pos++; 0 } else integer().toInt()
                        PARAM_TYPE_INT -> integer()
                        PARAM_NAME, PARAM_NAME2 -> name = text()
                        PARAM_FILENAME, PARAM_FILENAME2 -> if (name == null) name = text() else text()
                        PARAM_TYPE -> related = if (peek() >= 0x80) wellKnown(u8() and 0x7F) else text()
                        PARAM_START -> start = text()
                        PARAM_START_INFO -> text()
                        else -> skipValue()
                    }
                } else {
                    // Untyped parameter: token-text, then an integer or a text value.
                    val key = text().lowercase()
                    val value = if (peek() >= 0x80 || peek() <= 30) integer().toString() else text()
                    when (key) {
                        "charset" -> value.toIntOrNull()?.let { charset = it }
                        "name" -> name = value
                        "start" -> start = value
                        "type" -> related = value
                    }
                }
            }
            pos = stop
            return ContentType(type, charset, name, start, related)
        }
    }

    private fun wellKnown(code: Int) = TYPES.getOrNull(code) ?: "application/octet-stream"

    /** Text in an MIBenum charset (the MMS ones; UTF-8 for anything else). */
    fun decode(bytes: ByteArray, charset: Int): String = String(bytes, when (charset) {
        3 -> Charsets.US_ASCII
        4 -> Charsets.ISO_8859_1
        1000 -> Charsets.UTF_16BE
        1013 -> Charsets.UTF_16BE
        1014 -> Charsets.UTF_16LE
        1015 -> Charsets.UTF_16
        2026 -> runCatching { Charset.forName("Big5") }.getOrDefault(Charsets.UTF_8)
        else -> Charsets.UTF_8
    })

    /** "+959123/TYPE=PLMN" → "+959123". */
    fun address(raw: String) = raw.substringBefore("/TYPE=").trim()

    /** Reads an MMS PDU; throws [FormatException] when it is not one. */
    fun parse(bytes: ByteArray): MmsPdu {
        val r = Reader(bytes)
        var type = -1; var txId: String? = null; var from: String? = null; var subject: String? = null
        val to = mutableListOf<String>(); val cc = mutableListOf<String>()
        var date = 0L; var location: String? = null; var size = 0L; var expiry = 0L; var relative = false
        var msgId: String? = null; var responseStatus = 0; var status = 0
        var ct: Reader.ContentType? = null
        while (r.more()) {
            val field = r.u8()
            if (field < 0x80) { r.pos--; r.text(); r.text(); continue }  // application header: name, value
            when (field and 0x7F) {
                H_MESSAGE_TYPE -> type = r.u8()
                H_TRANSACTION_ID -> txId = r.text()
                H_MMS_VERSION -> r.u8()
                H_FROM -> {
                    val len = r.valueLength(); val stop = r.pos + len
                    if (len > 0 && r.u8() == 0x80) from = address(r.encodedString())
                    r.pos = stop
                }
                H_TO -> to += address(r.encodedString())
                H_CC -> cc += address(r.encodedString())
                H_BCC -> r.encodedString()
                H_SUBJECT -> subject = r.encodedString()
                H_DATE -> date = r.longInt()
                H_CONTENT_LOCATION -> location = r.text()
                H_MESSAGE_SIZE -> size = r.longInt()
                H_EXPIRY -> {
                    val len = r.valueLength(); val stop = r.pos + len
                    relative = r.u8() == 0x81
                    expiry = r.longInt()
                    r.pos = stop
                }
                H_MESSAGE_ID -> msgId = r.text()
                H_RESPONSE_STATUS -> responseStatus = r.u8()
                H_STATUS -> status = r.u8()
                H_CONTENT_TYPE -> { ct = r.contentType(); break }  // the body follows the content type
                else -> r.skipValue()
            }
        }
        if (type < 0) throw FormatException("no message type")
        val parts = mutableListOf<MmsPart>()
        val body = ct
        if (body != null && r.more()) {
            if (body.type.startsWith("application/vnd.wap.multipart.") || body.type.startsWith("multipart/")) parts += multipart(r)
            else parts += MmsPart(body.type, bytes.copyOfRange(r.pos, bytes.size), body.charset, body.name)
        }
        return MmsPdu(type, txId, from, to, cc, subject, date, location, size, expiry, relative, msgId, body?.type,
            responseStatus, status, parts)
    }

    private fun multipart(r: Reader): List<MmsPart> {
        val out = mutableListOf<MmsPart>()
        val count = r.uintvar().toInt()
        repeat(count) {
            val headersLen = r.uintvar().toInt()
            val dataLen = r.uintvar().toInt()
            val headersEnd = r.pos + headersLen
            val h = Reader(r.b, r.pos, headersEnd)
            val ct = h.contentType()
            var cid: String? = null; var cl: String? = null
            while (h.more()) {
                val x = h.u8()
                if (x < 0x80) { h.pos--; h.text(); if (h.more()) h.text(); continue }
                when (x and 0x7F) {
                    P_CONTENT_LOCATION -> cl = h.text()
                    P_CONTENT_ID -> cid = h.text()
                    else -> h.skipValue()
                }
            }
            r.pos = headersEnd
            if (r.pos + dataLen > r.b.size) throw FormatException("part runs past the PDU")
            out += MmsPart(ct.type, r.b.copyOfRange(r.pos, r.pos + dataLen), ct.charset, ct.name ?: cl, cid, cl)
            r.pos += dataLen
        }
        return out
    }

    // -- Writing ------------------------------------------------------------------------------------------------------

    private class Writer {
        val o = ByteArrayOutputStream()
        fun u8(x: Int) = o.write(x and 0xFF)
        fun bytes(b: ByteArray) = o.write(b)
        fun uintvar(v: Long) {
            val groups = ArrayList<Int>()
            var x = v
            do { groups += (x and 0x7F).toInt(); x = x shr 7 } while (x > 0)
            for (i in groups.indices.reversed()) u8(groups[i] or if (i > 0) 0x80 else 0)
        }
        fun valueLength(n: Int) = if (n <= 30) u8(n) else { u8(31); uintvar(n.toLong()) }
        fun text(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            if (b.isNotEmpty() && (b[0].toInt() and 0xFF) >= 0x80) u8(0x7F)
            bytes(b); u8(0)
        }
        fun quoted(s: String) { u8(0x22); bytes(s.toByteArray(Charsets.UTF_8)); u8(0) }
        fun longInt(v: Long) {
            val b = ArrayList<Int>()
            var x = v
            do { b += (x and 0xFF).toInt(); x = x shr 8 } while (x > 0)
            u8(b.size); for (i in b.indices.reversed()) u8(b[i])
        }
        /** Plain text when it is ASCII, else UTF-8 with its charset. */
        fun encodedString(s: String) {
            if (s.all { it.code in 0x20..0x7E }) { text(s); return }
            val inner = Writer().apply { u8(0x80 or UTF8); text(s) }.o.toByteArray()
            valueLength(inner.size); bytes(inner)
        }
        fun toBytes(): ByteArray = o.toByteArray()
    }

    private fun typeCode(type: String) = TYPES.indexOf(type)

    /** A part's Content-type with its charset (text) and name (files). */
    private fun partContentType(w: Writer, p: MmsPart) {
        val inner = Writer()
        val code = typeCode(p.contentType)
        if (code >= 0) inner.u8(0x80 or code) else inner.text(p.contentType)
        if (p.isText || p.isSmil) { inner.u8(0x80 or PARAM_CHARSET); inner.u8(0x80 or UTF8) }
        p.name?.let { inner.u8(0x80 or PARAM_NAME); inner.text(it) }
        val b = inner.toBytes()
        w.valueLength(b.size); w.bytes(b)
    }

    /** An address for To: a number gets "/TYPE=PLMN", an e-mail address stays as it is. */
    fun toAddress(a: String) = if ('@' in a) a else Text.normalize(a) + "/TYPE=PLMN"

    /**
     * An m-send-req: multipart/related, its first part the SMIL layout ([smil] content id), then the others. The
     * MMSC fills in the sender (insert-address-token).
     */
    fun sendRequest(transactionId: String, to: List<String>, subject: String?, parts: List<MmsPart>): ByteArray {
        val w = Writer()
        w.u8(0x80 or H_MESSAGE_TYPE); w.u8(SEND_REQ)
        w.u8(0x80 or H_TRANSACTION_ID); w.text(transactionId)
        w.u8(0x80 or H_MMS_VERSION); w.u8(MMS_VERSION_1_2)
        w.u8(0x80 or H_FROM); w.u8(1); w.u8(0x81)
        to.forEach { w.u8(0x80 or H_TO); w.encodedString(toAddress(it)) }
        if (!subject.isNullOrBlank()) { w.u8(0x80 or H_SUBJECT); w.encodedString(subject) }
        val smil = parts.firstOrNull { it.isSmil }
        // Content-Type: multipart/related; start=<smil>; type=application/smil
        val ct = Writer().apply {
            u8(0x80 or typeCode(MULTIPART_RELATED))
            if (smil != null) {
                u8(0x80 or PARAM_START); text(smil.contentId ?: "<smil>")
                u8(0x80 or PARAM_TYPE); text("application/smil")
            }
        }.toBytes()
        w.u8(0x80 or H_CONTENT_TYPE); w.valueLength(ct.size); w.bytes(ct)
        val ordered = listOfNotNull(smil) + parts.filter { it !== smil }
        w.uintvar(ordered.size.toLong())
        for (p in ordered) {
            val h = Writer()
            partContentType(h, p)
            p.contentId?.let { h.u8(0x80 or P_CONTENT_ID); h.quoted(it) }
            p.contentLocation?.let { h.u8(0x80 or P_CONTENT_LOCATION); h.text(it) }
            val hb = h.toBytes()
            w.uintvar(hb.size.toLong()); w.uintvar(p.data.size.toLong()); w.bytes(hb); w.bytes(p.data)
        }
        return w.toBytes()
    }

    /** An m-notifyresp-ind: tells the MMSC the message was retrieved (or deferred). */
    fun notifyResponse(transactionId: String, status: Int = STATUS_RETRIEVED): ByteArray = Writer().apply {
        u8(0x80 or H_MESSAGE_TYPE); u8(NOTIFYRESP_IND)
        u8(0x80 or H_TRANSACTION_ID); text(transactionId)
        u8(0x80 or H_MMS_VERSION); u8(MMS_VERSION_1_2)
        u8(0x80 or H_STATUS); u8(status)
    }.toBytes()

    /** A SMIL layout for one picture (if any) above the text (if any), with the parts' file names. */
    fun smil(image: String?, text: String?): String {
        val regions = buildString {
            if (image != null) append("<region id=\"Image\" fit=\"meet\" top=\"0\" left=\"0\" height=\"${if (text != null) "80%" else "100%"}\" width=\"100%\"/>")
            if (text != null) append("<region id=\"Text\" top=\"${if (image != null) "80%" else "0"}\" left=\"0\" height=\"${if (image != null) "20%" else "100%"}\" width=\"100%\"/>")
        }
        val body = buildString {
            if (image != null) append("<img src=\"$image\" region=\"Image\"/>")
            if (text != null) append("<text src=\"$text\" region=\"Text\"/>")
        }
        return "<smil><head><layout><root-layout/>$regions</layout></head><body><par dur=\"5000ms\">$body</par></body></smil>"
    }
}
