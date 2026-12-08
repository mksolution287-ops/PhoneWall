package com.lumora.wallpapers.ui.language

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.components.BackTopBar
import com.lumora.wallpapers.ui.components.PrimaryButton
import com.lumora.wallpapers.ui.components.SearchField
import com.lumora.wallpapers.ui.navigation.LanguageRoute
import com.lumora.wallpapers.ui.theme.Dimens
import kotlinx.coroutines.launch
import java.util.Locale

/** Languages that ship translations (see res/values-xx and res/xml/locales_config.xml). */
enum class AppLanguage(val tag: String, @StringRes val nativeName: Int, @StringRes val localizedName: Int) {
    ENGLISH("en", R.string.language_native_en, R.string.language_name_en),
    HINDI("hi", R.string.language_native_hi, R.string.language_name_hi),
    SPANISH("es", R.string.language_native_es, R.string.language_name_es),
    GERMAN("de",R.string.language_native_de,R.string.language_native_de),
    ARABIC("ar",R.string.language_native_ar,R.string.language_native_ar),
    KOREAN("ko",R.string.language_native_ko,R.string.language_native_ko),
    JAPANESE("ja",R.string.language_native_ja,R.string.language_native_ja),
    MANDARIN("zh",R.string.language_native_zh,R.string.language_native_zh);


    companion object {
        fun current(): AppLanguage {
            val active = AppCompatDelegate.getApplicationLocales()[0] ?: Locale.getDefault()
            return entries.firstOrNull { it.tag == active.language } ?: ENGLISH
        }
    }
}

class LanguageViewModel(
    private val preferences: UserPreferencesRepository,
    val fromSettings: Boolean,
) : ViewModel() {
    suspend fun markChosen() = preferences.setLanguageChosen()

    companion object {
        val Factory = lumoraViewModelFactory { c, handle ->
            LanguageViewModel(c.preferences, handle.toRoute<LanguageRoute>().fromSettings)
        }
    }
}

@Composable
fun LanguageScreen(
    onContinue: (fromSettings: Boolean) -> Unit,
    onBack: () -> Unit,
    viewModel: LanguageViewModel = viewModel(factory = LanguageViewModel.Factory),
) {
    var selected by rememberSaveable { mutableStateOf(AppLanguage.current()) }
    var query by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val labels = AppLanguage.entries.associateWith { stringResource(it.nativeName) to stringResource(it.localizedName) }
    val visible = remember(query, labels) {
        AppLanguage.entries.filter { lang ->
            val (native, localized) = labels.getValue(lang)
            query.isBlank() || native.contains(query, ignoreCase = true) || localized.contains(query, ignoreCase = true)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = Dimens.screenPadding),
        ) {
            if (viewModel.fromSettings) {
                BackTopBar(title = stringResource(R.string.settings_language), onBack = onBack, modifier = Modifier.padding(top = Dimens.spaceLg))
            } else {
                Column(
                    modifier = Modifier.padding(top = Dimens.spaceXxl),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(R.string.language_step).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(stringResource(R.string.language_title), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text(stringResource(R.string.language_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 120.dp),
            ) {
                items(visible, key = { it.tag }) { lang ->
                    val (native, localized) = labels.getValue(lang)
                    LanguageRow(
                        code = lang.tag.uppercase(),
                        native = native,
                        localized = localized,
                        selected = lang == selected,
                        onClick = { selected = lang },
                    )
                }
            }
        }

        PrimaryButton(
            text = stringResource(R.string.action_continue),
            onClick = {
                scope.launch {
                    viewModel.markChosen()
                    onContinue(viewModel.fromSettings)
                    // Recreates the activity if the language actually changed; navigation state is restored.
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(selected.tag))
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(Dimens.screenPadding),
        )
    }
}

@Composable
private fun LanguageRow(
    code: String,
    native: String,
    localized: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        border = BorderStroke(1.5.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(code, style = MaterialTheme.typography.labelMedium, color = colors.onBackground)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(native, style = MaterialTheme.typography.titleSmall, color = colors.onBackground)
                Text(localized, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.primary else colors.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.cd_selected), tint = colors.onPrimary, modifier = Modifier.size(14.dp))
                } else {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(colors.outline)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer),
                    )
                }
            }
        }
    }
}
