package com.translateme.alvaro.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.components.SecondaryScreen
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val RowMinHeight = 56.dp
private val providers = listOf(R.string.provider_azure, R.string.provider_deepl, R.string.provider_ml_kit)

@Composable
fun LicensesRoute(
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val resources = LocalResources.current
    val content by produceState<LicensesContent?>(null) {
        value = withContext(Dispatchers.Default) { loadLicenses(resources) }
    }
    LicensesScreen(content, onBackClick, snackbarHostState)
}

/** Sin [content], todavía se está leyendo: la lista espera entera, para que al rotar no pierda su posición. */
@Composable
fun LicensesScreen(
    content: LicensesContent?,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) = SecondaryScreen(stringResource(R.string.licenses), onBackClick, snackbarHostState) {
    if (content != null) {
        item { SectionTitle(stringResource(R.string.licenses_translation_providers)) }
        items(providers) { ProviderCard(stringResource(it)) }
        item { SectionTitle(stringResource(R.string.licenses_font)) }
        libraries(content.fonts)
        item { SectionTitle(stringResource(R.string.licenses_open_source)) }
        libraries(content.libraries)
    }
}

private fun LazyListScope.libraries(libraries: List<LibraryUi>) = items(libraries, key = { it.id }) { LibraryCard(it) }

@Composable
private fun SectionTitle(text: String) =
    Text(
        text = text,
        modifier = SecondaryContentWidth.padding(top = LocalAppSpacing.current.l).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )

@Composable
private fun ProviderCard(name: String) = Card { Text(name, style = MaterialTheme.typography.bodyLarge) }

/** Al tocarla despliega el texto de su licencia, que varias obligan a incluir. */
@Composable
private fun LibraryCard(library: LibraryUi) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val action = stringResource(if (isExpanded) R.string.license_hide else R.string.license_show)
    Column(SecondaryContentWidth) {
        Card(Modifier.clickable(onClickLabel = action) { isExpanded = !isExpanded }) {
            Text(library.title(), style = MaterialTheme.typography.bodyLarge)
            library.licenses.forEach {
                Text(it.name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (isExpanded) library.licenses.forEach { LicenseText(it) }
    }
}

@Composable
private fun LibraryUi.title(): String = if (version == null) name else stringResource(R.string.license_library, name, version)

@Composable
private fun LicenseText(license: LicenseUi) {
    val modifier = Modifier.padding(LocalAppSpacing.current.l)
    val style = MaterialTheme.typography.bodySmall
    if (license.text != null) {
        Text(license.text, modifier, style = style)
    } else if (license.url != null) {
        val link = buildAnnotatedString { withLink(LinkAnnotation.Url(license.url)) { append(license.url) } }
        Text(link, modifier, color = MaterialTheme.colorScheme.primary, style = style)
    }
}

@Composable
private fun Card(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val spacing = LocalAppSpacing.current
    Surface(SecondaryContentWidth, MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceBright) {
        Column(
            modifier = modifier.fillMaxWidth().heightIn(min = RowMinHeight).padding(horizontal = spacing.l, vertical = spacing.m),
            verticalArrangement = Arrangement.Center,
        ) { content() }
    }
}

@ScreenPreviews
@Composable
private fun LicensesScreenPreview() =
    AppTheme {
        AppScaffold(selected = ProfileKey, isNavigationVisible = false, onSelect = {}) {
            LicensesScreen(previewContent, onBackClick = {}, remember { SnackbarHostState() })
        }
    }

private val previewContent =
    LicensesContent(
        libraries =
            listOf("Activity Compose" to "1.13.1", "Dagger" to "2.61", "Kotlin Stdlib" to "2.4.21").map { (name, version) ->
                LibraryUi(
                    id = name,
                    name = name,
                    version = version,
                    licenses = listOf(LicenseUi("Apache License 2.0", text = "", url = null)),
                )
            },
        fonts =
            listOf(
                LibraryUi(
                    id = "onest",
                    name = "Onest",
                    version = "2.001",
                    licenses = listOf(LicenseUi("SIL Open Font License 1.1", "", null)),
                ),
            ),
    )
