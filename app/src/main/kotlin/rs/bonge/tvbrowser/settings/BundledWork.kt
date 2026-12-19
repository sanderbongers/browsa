package rs.bonge.tvbrowser.settings

import android.content.Context
import org.json.JSONObject
import rs.bonge.tvbrowser.R

/** Something the app bundles, with the licence it comes under. */
data class BundledWork(
    val name: String,
    val licence: String,
    val text: String,
)

/** The bundled font and icons, then the libraries the build lists, by name. */
internal fun readBundledWorks(context: Context): List<BundledWork> {
    fun asset(name: String) =
        context.assets
            .open("licenses/$name")
            .bufferedReader()
            .use { it.readText() }
    val own =
        listOf(
            BundledWork("Inter", "OFL-1.1", asset("inter.txt")),
            BundledWork("Material Symbols", "Apache-2.0", asset("material-symbols.txt")),
        )
    val listed =
        context.resources
            .openRawResource(R.raw.aboutlibraries)
            .bufferedReader()
            .use { JSONObject(it.readText()) }
    val licences = listed.getJSONObject("licenses")
    val libraries = listed.getJSONArray("libraries")
    val works =
        (0 until libraries.length()).map { index ->
            val library = libraries.getJSONObject(index)
            val id = library.getJSONArray("licenses").optString(0)
            val licence = licences.optJSONObject(id)
            BundledWork(
                name = library.optString("name").ifBlank { library.getString("uniqueId") },
                licence = licence?.optString("spdxId")?.ifBlank { null } ?: id,
                text = licence?.optString("content").orEmpty(),
            )
        }
    // Many libraries share a name, as the parts of one AndroidX library do.
    return own + works.distinctBy { it.name to it.licence }.sortedBy { it.name.lowercase() }
}
