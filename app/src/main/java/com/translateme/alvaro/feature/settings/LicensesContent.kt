package com.translateme.alvaro.feature.settings

import android.content.res.Resources
import com.translateme.alvaro.R
import org.json.JSONObject

/** La etiqueta de la tipografía en `app/aboutlibraries/libraries`. */
private const val FONT_TAG = "font"

data class LicensesContent(
    val libraries: List<LibraryUi>,
    val fonts: List<LibraryUi>,
)

data class LibraryUi(
    val id: String,
    val name: String,
    val version: String?,
    val licenses: List<LicenseUi>,
)

/** Sin [text] solo se puede enseñar su [url]. */
data class LicenseUi(
    val name: String,
    val text: String?,
    val url: String?,
)

/**
 * Lee la lista que AboutLibraries genera al compilar. Tarda: no se llama desde el hilo principal.
 * No usa su biblioteca, `aboutlibraries-core`, porque está compilada para Java 21 y los tests se ejecutan en el 17.
 */
fun loadLicenses(resources: Resources): LicensesContent {
    val json = JSONObject(resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() })
    val licenses = json.getJSONObject("licenses")
    val licensesById = licenses.keys().asSequence().associateWith { licenses.getJSONObject(it).toLicense() }
    val libraries = json.getJSONArray("libraries")
    val (fonts, others) =
        List(libraries.length()) { libraries.getJSONObject(it) }.partition { it.optString("tag") == FONT_TAG }
    return LicensesContent(
        libraries = others.map { it.toLibrary(licensesById) }.sortedBy { it.name.lowercase() },
        fonts = fonts.map { it.toLibrary(licensesById) },
    )
}

private fun JSONObject.toLicense() = LicenseUi(name = getString("name"), text = textOrNull("content"), url = textOrNull("url"))

private fun JSONObject.toLibrary(licensesById: Map<String, LicenseUi>): LibraryUi {
    val ids = getJSONArray("licenses")
    return LibraryUi(
        id = getString("uniqueId"),
        name = getString("name"),
        version = textOrNull("artifactVersion"),
        licenses = List(ids.length()) { licensesById.getValue(ids.getString(it)) },
    )
}

private fun JSONObject.textOrNull(key: String): String? = optString(key).ifBlank { null }
