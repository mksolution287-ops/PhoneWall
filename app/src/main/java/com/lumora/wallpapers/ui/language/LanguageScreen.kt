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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import com.lumora.wallpapers.R
import com.lumora.wallpapers.ads.NativeAdSize
import com.lumora.wallpapers.ads.NativeAdSlot
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.navigation.LanguageRoute
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.components.LocalGuide
import com.lumora.wallpapers.ui.components.GuideStep
import com.lumora.wallpapers.ui.components.guideTarget
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.launch
import java.util.Locale

/** Languages that ship translations (see res/values-xx and res/xml/locales_config.xml). */
enum class AppLanguage(val tag: String, @StringRes val nativeName: Int, @StringRes val localizedName: Int) {
    ENGLISH("en", R.string.language_native_en, R.string.language_name_en),
    HINDI("hi", R.string.language_native_hi, R.string.language_name_hi),
    SPANISH("es", R.string.language_native_es, R.string.language_name_es),
    GERMAN("de", R.string.language_native_de, R.string.language_native_de),
    ARABIC("ar", R.string.language_native_ar, R.string.language_native_ar),
    KOREAN("ko", R.string.language_native_ko, R.string.language_native_ko),
    JAPANESE("ja", R.string.language_native_ja, R.string.language_native_ja),
    PORTUGUESE("pt",R.string.language_native_pt,R.string.language_native_pt),
    TURKISH("tr",R.string.language_native_tr,R.string.language_native_tr),
    MANDARIN("zh", R.string.language_native_zh, R.string.language_native_zh);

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

/** Confirm-check colour from the design. */
private val ConfirmBlue = Color(0xFFF44336)

@Composable
fun LanguageScreen(
    onContinue: (fromSettings: Boolean) -> Unit,
    onBack: () -> Unit,
    viewModel: LanguageViewModel = viewModel(factory = LanguageViewModel.Factory),
) {
    var selected by rememberSaveable { mutableStateOf(AppLanguage.current()) }
    val scope = rememberCoroutineScope()
    val guide = LocalGuide.current
    LaunchedEffect(Unit) { guide.go(GuideStep.LANGUAGE) }
    DisposableEffect(Unit) { onDispose { if (guide.step == GuideStep.LANGUAGE) guide.go(null) } }

    val confirm: () -> Unit = {
        scope.launch {
            guide.go(null)
            viewModel.markChosen()
            onContinue(viewModel.fromSettings)
            // Recreates the activity if the language actually changed; navigation state is restored.
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(selected.tag))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header: [back] title ........ check
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = Dimens.screenPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (viewModel.fromSettings) {
                IconButton(onClick = onBack, modifier = Modifier.padding(end = 4.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Text(
                text = stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = confirm) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = stringResource(R.string.action_continue),
                    tint = ConfirmBlue,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(
                start = Dimens.screenPadding,
                end = Dimens.screenPadding,
                top = Dimens.spaceLg,
                bottom = Dimens.spaceLg,
            ),
        ) {
            items(AppLanguage.entries, key = { it.tag }) { lang ->
                LanguageRow(
                    name = stringResource(lang.localizedName),
                    selected = lang == selected,
                    onClick = { selected = lang; guide.go(null) },
                    modifier = if (lang == AppLanguage.ENGLISH) Modifier.guideTarget(GuideStep.LANGUAGE) else Modifier,
                )
            }
        }

        // No ad under the dimmed guide layer.
        if (guide.step != GuideStep.LANGUAGE) {
            NativeAdSlot(
                size = NativeAdSize.LARGE,
            )
        }
    }
}

@Composable
private fun LanguageRow(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = CircleShape,
        color = colors.surfaceContainer,
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RadioDot(selected = selected)
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackground,
            )
        }
    }
}

/** Filled circle with a lighter centre: orange when selected, grey otherwise. */
@Composable
private fun RadioDot(selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else colors.outline),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.3f)),
        )
    }
}