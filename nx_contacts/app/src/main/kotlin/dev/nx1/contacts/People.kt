package dev.nx1.contacts

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import java.text.Normalizer
import java.util.Locale

/** A contact in the list. */
data class Person(val id: Long, val lookup: String, val name: String, val photo: String?, val starred: Boolean)

/** A phone number or email with its label ("Mobile", "Work" …). */
data class Entry(val value: String, val type: Int, val label: String?)

data class Details(val person: Person, val phones: List<Entry>, val emails: List<Entry>, val rawIds: List<Long>)

/** What the editor saves. */
data class Draft(val name: String, val phones: List<Entry>, val emails: List<Entry>)

/** Grouping and avatar helpers (pure, unit-tested). */
object Names {
    /** The list section for [name]: its first letter (accents removed, upper case), Myanmar consonants as themselves, else "#". */
    fun section(name: String): String {
        val first = name.trim().firstOrNull() ?: return "#"
        if (first in 'က'..'႟') return first.toString()  // Myanmar
        if (!first.isLetter()) return "#"
        val plain = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).firstOrNull() ?: first
        return plain.uppercase(Locale.ROOT)
    }

    /** One or two letters for the avatar: initials of the first two words (one letter for a single word / Myanmar). */
    fun initials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        val a = words[0].first()
        if (a in 'က'..'႟' || words.size == 1) return a.uppercase()
        return (a.toString() + words[1].first()).uppercase()
    }

    /** A stable 0..5 index into the avatar palette for [name]. */
    fun tone(name: String) = Math.floorMod(name.trim().lowercase(Locale.ROOT).hashCode(), 6)

    /** Digits and + only, for comparing numbers. */
    fun digits(number: String) = number.filter { it.isDigit() || it == '+' }
}

/** ContactsContract access for NX Contacts. New contacts are device (local) contacts. */
object People {
    fun list(c: Context, query: String = ""): List<Person> {
        val uri = if (query.isBlank()) Contacts.CONTENT_URI
            else Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(query.trim()))
        val out = mutableListOf<Person>()
        runCatching {
            c.contentResolver.query(uri, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY,
                Contacts.PHOTO_THUMBNAIL_URI, Contacts.STARRED), null, null,
                "${Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC")?.use { cur ->
                while (cur.moveToNext()) out += Person(cur.getLong(0), cur.getString(1) ?: "", cur.getString(2) ?: "",
                    cur.getString(3), cur.getInt(4) == 1)
            }
        }
        return out
    }

    fun person(c: Context, id: Long): Person? = runCatching {
        c.contentResolver.query(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), arrayOf(Contacts._ID, Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_URI, Contacts.STARRED), null, null, null)?.use { cur ->
            if (cur.moveToFirst()) Person(cur.getLong(0), cur.getString(1) ?: "", cur.getString(2) ?: "", cur.getString(3), cur.getInt(4) == 1) else null
        }
    }.getOrNull()

    /** A contact id from a contact, lookup or raw-contact / data uri. */
    fun idFrom(c: Context, uri: Uri): Long? = runCatching {
        val u = if (uri.toString().contains("/lookup/")) Contacts.lookupContact(c.contentResolver, uri) ?: return null else uri
        c.contentResolver.query(u, arrayOf(Data.CONTACT_ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
            ?: ContentUris.parseId(u)
    }.getOrNull()

    fun details(c: Context, id: Long): Details? {
        val p = person(c, id) ?: return null
        val phones = mutableListOf<Entry>(); val emails = mutableListOf<Entry>(); val raw = mutableSetOf<Long>()
        runCatching {
            c.contentResolver.query(Data.CONTENT_URI, arrayOf(Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.RAW_CONTACT_ID),
                "${Data.CONTACT_ID}=?", arrayOf(id.toString()), "${Data.IS_PRIMARY} DESC")?.use { cur ->
                while (cur.moveToNext()) {
                    raw += cur.getLong(4)
                    val value = cur.getString(1) ?: continue
                    val e = Entry(value, cur.getInt(2), cur.getString(3))
                    when (cur.getString(0)) {
                        Phone.CONTENT_ITEM_TYPE -> if (phones.none { Names.digits(it.value) == Names.digits(value) }) phones += e
                        Email.CONTENT_ITEM_TYPE -> if (emails.none { it.value.equals(value, true) }) emails += e
                    }
                }
            }
        }
        return Details(p, phones, emails, raw.toList())
    }

    fun phoneLabel(c: Context, e: Entry) = Phone.getTypeLabel(c.resources, e.type, e.label).toString()
    fun emailLabel(c: Context, e: Entry) = Email.getTypeLabel(c.resources, e.type, e.label).toString()

    /**
     * Saves [d]: a new device contact when [rawId] is null, else replaces the name, numbers and emails of that raw
     * contact. Returns the contact id.
     */
    fun save(c: Context, rawId: Long?, d: Draft): Long? = runCatching {
        val ops = ArrayList<ContentProviderOperation>()
        fun data(mime: String, values: ContentValues) {
            val b = ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE, mime).withValues(values)
            if (rawId == null) b.withValueBackReference(Data.RAW_CONTACT_ID, 0) else b.withValue(Data.RAW_CONTACT_ID, rawId)
            ops += b.build()
        }
        if (rawId == null) {
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build()
        } else {
            ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection("${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE} IN (?,?,?)",
                    arrayOf(rawId.toString(), StructuredName.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE)).build()
        }
        data(StructuredName.CONTENT_ITEM_TYPE, ContentValues().apply { put(StructuredName.DISPLAY_NAME, d.name.trim()) })
        d.phones.filter { it.value.isNotBlank() }.forEach { p ->
            data(Phone.CONTENT_ITEM_TYPE, ContentValues().apply { put(Phone.NUMBER, p.value.trim()); put(Phone.TYPE, p.type); p.label?.let { put(Phone.LABEL, it) } })
        }
        d.emails.filter { it.value.isNotBlank() }.forEach { e ->
            data(Email.CONTENT_ITEM_TYPE, ContentValues().apply { put(Email.ADDRESS, e.value.trim()); put(Email.TYPE, e.type); e.label?.let { put(Email.LABEL, it) } })
        }
        val res = c.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val raw = rawId ?: ContentUris.parseId(res[0].uri!!)
        c.contentResolver.query(ContentUris.withAppendedId(RawContacts.CONTENT_URI, raw), arrayOf(RawContacts.CONTACT_ID), null, null, null)
            ?.use { if (it.moveToFirst()) it.getLong(0) else null }
    }.getOrNull()

    fun star(c: Context, id: Long, on: Boolean) = runCatching {
        c.contentResolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), ContentValues().apply { put(Contacts.STARRED, if (on) 1 else 0) }, null, null)
    }

    fun delete(c: Context, id: Long) = runCatching {
        c.contentResolver.delete(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), null, null) > 0
    }.getOrDefault(false)

    /** The phone data uri for a contact's first number (ACTION_PICK of phones). */
    fun phoneUri(c: Context, id: Long, number: String): Uri? = runCatching {
        c.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone._ID, Phone.NUMBER), "${Phone.CONTACT_ID}=?", arrayOf(id.toString()), null)?.use { cur ->
            var found: Long? = null
            while (cur.moveToNext()) if (Names.digits(cur.getString(1) ?: "") == Names.digits(number)) { found = cur.getLong(0); break }
            found?.let { ContentUris.withAppendedId(Phone.CONTENT_URI, it) }
        }
    }.getOrNull()
}
