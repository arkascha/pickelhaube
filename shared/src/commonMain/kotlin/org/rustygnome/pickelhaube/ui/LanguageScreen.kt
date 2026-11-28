package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.ui.theme.TextRoles
import org.rustygnome.pickelhaube.data.Languages
import org.rustygnome.pickelhaube.platform.LocalAppPlatform

/**
 * The app's language: the system's ("Auto"), or one of the languages Pickelhaube is translated into,
 * each with its national flag; "Auto" with a globe. Choosing one goes back and redraws the app in it (see [org.rustygnome.pickelhaube.platform.AppPlatform.setLanguage]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val platform = LocalAppPlatform.current
    // The current choice (null = Auto).
    val current = remember { platform.currentLanguage() }
    val options = listOf<Pair<String?, String>>(null to stringResource(Res.string.settings_language_system)) +
        Languages.supported

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.settings_language)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                stringResource(Res.string.settings_language_hint),
                style = TextRoles.hint,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Column(Modifier.selectableGroup()) {
                options.forEach { (tag, name) ->
                    ListItem(
                        headlineContent = { Text(name) },
                        leadingContent = { RadioButton(selected = tag == current, onClick = null) },
                        // At the right edge, so the flags line up whatever the length of the names.
                        trailingContent = {
                            Text(
                                tag?.let { Languages.flag(it, "") } ?: Languages.AUTO_SYMBOL,
                                fontSize = 22.sp,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = tag == current, role = Role.RadioButton) {
                                // Back to the settings first, so they are what gets redrawn in the new language.
                                onBack()
                                if (tag != current) platform.setLanguage(tag)
                            },
                    )
                }
            }
        }
    }
}

