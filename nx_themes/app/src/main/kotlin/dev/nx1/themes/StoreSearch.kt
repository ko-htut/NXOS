package dev.nx1.themes

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Store search and categories (NX Themes 2.15, plan A3). A pack matches when the query is in any of its names (English
 * and Burmese, whatever the phone's language), its tags (ids and both labels), or the names of its icon set and font.
 * Built-in packs carry tags in ThemeStore; a .nxtheme pack can list its own in manifest "tags".
 */
object StoreSearch {
    const val COLOUR = "colour"

    /** The category chips, in order. Each shows only when some pack has the tag. */
    val CATEGORIES = listOf("anime", "myanmar", "cute", "dark", "elegant", COLOUR)

    private fun labelRes(tag: String) = when (tag) {
        "anime" -> R.string.tag_anime
        "myanmar" -> R.string.tag_myanmar
        "cute" -> R.string.tag_cute
        "dark" -> R.string.tag_dark
        "elegant" -> R.string.tag_elegant
        COLOUR -> R.string.tag_colour
        "animal" -> R.string.tag_animal
        "tech" -> R.string.tag_tech
        "live" -> R.string.tag_live
        "minimal" -> R.string.tag_minimal
        else -> 0
    }

    /** A tag's label in the phone's language; tags NX does not know show as written. */
    fun label(c: Context, tag: String) = labelRes(tag).takeIf { it != 0 }?.let { c.getString(it) } ?: tag

    private var locales: List<Context>? = null

    /** English and Burmese resources, so a search finds a pack by either name. */
    private fun locales(c: Context): List<Context> = locales ?: listOf("en", "my").map { lang ->
        c.applicationContext.createConfigurationContext(Configuration(c.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) })
    }.also { locales = it }

    private fun norm(s: String) = s.lowercase(Locale.ROOT).trim()

    private var builtInNames: Map<String, List<String>>? = null

    private fun builtInNames(c: Context): Map<String, List<String>> = builtInNames ?: locales(c)
        .flatMap { ThemeStore.builtIns(it).map { s -> s.id to s.name } }
        .groupBy({ it.first }, { it.second }).also { builtInNames = it }

    private fun names(c: Context, spec: NxThemeSpec): List<String> = listOf(spec.name) + when {
        DataPacks.isData(spec.id) -> DataPacks.names(c, spec.id)
        spec.builtIn -> builtInNames(c)[spec.id].orEmpty()
        else -> emptyList()
    }

    private fun words(c: Context, spec: NxThemeSpec): String {
        val tagWords = spec.tags.flatMap { tag ->
            listOf(tag) + locales(c).map { label(it, tag) }
        }
        val icons = if (spec.iconPack == IconPacks.KEEP) emptyList() else locales(c).map { IconPacks.label(it, spec.iconPack) }
        val font = if (spec.font == FontStyles.KEEP) emptyList() else locales(c).map { FontStyles.label(it, spec.font) }
        return norm((names(c, spec) + tagWords + icons + font).joinToString(" "))
    }

    fun matches(c: Context, spec: NxThemeSpec, query: String): Boolean {
        val q = norm(query)
        return q.isEmpty() || words(c, spec).contains(q)
    }

    fun matchesIconPack(c: Context, pack: String, query: String): Boolean {
        val q = norm(query)
        return q.isNotEmpty() && locales(c).any { norm(IconPacks.label(it, pack)).contains(q) }
    }

    fun matchesFont(c: Context, style: String, query: String): Boolean {
        val q = norm(query)
        return q.isNotEmpty() && locales(c).any { norm(FontStyles.label(it, style)).contains(q) }
    }

    /** The categories some pack in [packs] belongs to. */
    fun categories(packs: List<NxThemeSpec>) = CATEGORIES.filter { cat -> packs.any { cat in it.tags } }
}
