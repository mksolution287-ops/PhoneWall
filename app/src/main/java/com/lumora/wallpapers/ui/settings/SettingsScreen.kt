package com.lumora.wallpapers.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lumora.wallpapers.BuildConfig
import com.lumora.wallpapers.R
import com.lumora.wallpapers.data.model.ContentCategory
import com.lumora.wallpapers.data.model.MinResolution
import com.lumora.wallpapers.data.model.WallpaperTarget
import com.lumora.wallpapers.data.prefs.ThemeMode
import com.lumora.wallpapers.data.prefs.UserPreferencesRepository
import com.lumora.wallpapers.data.prefs.UserSettings
import com.lumora.wallpapers.system.AutoWallpaperScheduler
import com.lumora.wallpapers.ui.common.labelRes
import com.lumora.wallpapers.ui.common.lumoraViewModelFactory
import com.lumora.wallpapers.ui.components.ScreenHeader
import com.lumora.wallpapers.ui.components.lumoraSwitchColors
import com.lumora.wallpapers.ui.components.pixabayEnabled
import com.lumora.wallpapers.ui.language.AppLanguage
import com.lumora.wallpapers.ui.theme.Dimens
import com.lumora.wallpapers.ui.theme.LumoraTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferences: UserPreferencesRepository,
    private val scheduler: AutoWallpaperScheduler,
) : ViewModel() {

    val settings: StateFlow<UserSettings> =
        preferences.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun setTheme(mode: ThemeMode) = launch { preferences.setThemeMode(mode) }
    fun setCategories(value: Set<ContentCategory>) = launch { if (value.isNotEmpty()) preferences.setCategories(value) }
    fun setMinResolution(value: MinResolution) = launch { preferences.setMinResolution(value) }
    fun setPortraitOnly(value: Boolean) = launch { preferences.setPortraitOnly(value) }
    fun setAutoTarget(value: WallpaperTarget) = launch { preferences.setAutoChangeTarget(value) }
    fun setAutoChange(enabled: Boolean) = launch {
        preferences.setAutoChange(enabled)
        scheduler.sync(enabled)
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        val Factory = lumoraViewModelFactory { c, _ -> SettingsViewModel(c.preferences, c.autoWallpaperScheduler) }
    }
}

private enum class SettingsDialog { THEME, CATEGORIES, RESOLUTION, TARGET }

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    onOpenLanguage: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val proSoon = stringResource(R.string.settings_pro_soon)
    val privacyUrl = stringResource(R.string.privacy_policy_url)
    val wallhavenUrl = stringResource(R.string.wallhaven_url)
    val pixabayUrl = stringResource(R.string.pixabay_url)

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = Dimens.screenPadding,
                    end = Dimens.screenPadding,
                    top = statusTop + Dimens.statusTop,
                    bottom = contentPadding.calculateBottomPadding(),
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ScreenHeader(caption = stringResource(R.string.settings_subtitle), title = stringResource(R.string.settings_title))

//            ProCard(onUpgrade = { scope.launch { snackbar.showSnackbar(proSoon) } })

            SettingsGroup(stringResource(R.string.settings_section_preferences)) {
                SettingsRow(Icons.Outlined.Language, stringResource(R.string.settings_language), stringResource(AppLanguage.current().nativeName), onClick = onOpenLanguage)
                SettingsRow(Icons.Outlined.DarkMode, stringResource(R.string.settings_theme), stringResource(settings.themeMode.labelRes()), onClick = { dialog = SettingsDialog.THEME })
            }

            SettingsGroup(stringResource(R.string.settings_section_content)) {
                val categories = ContentCategory.entries.filter { it in settings.filters.categories }
                    .map { stringResource(it.labelRes()) }
                    .joinToString()
                SettingsRow(Icons.Outlined.Category, stringResource(R.string.settings_categories), categories, onClick = { dialog = SettingsDialog.CATEGORIES })
                SettingsRow(Icons.Outlined.HighQuality, stringResource(R.string.settings_min_resolution), stringResource(settings.filters.minResolution.labelRes()), onClick = { dialog = SettingsDialog.RESOLUTION })
                SwitchRow(
                    icon = Icons.Outlined.AspectRatio,
                    title = stringResource(R.string.settings_portrait_only),
                    subtitle = stringResource(R.string.settings_portrait_only_body),
                    checked = settings.filters.portraitOnly,
                    onCheckedChange = viewModel::setPortraitOnly,
                )
            }

            SettingsGroup(stringResource(R.string.settings_section_automation)) {
                SwitchRow(
                    icon = Icons.Outlined.Autorenew,
                    title = stringResource(R.string.settings_auto_change),
                    subtitle = stringResource(R.string.settings_auto_change_body),
                    checked = settings.autoChangeEnabled,
                    onCheckedChange = viewModel::setAutoChange,
                )
                if (settings.autoChangeEnabled) {
                    SettingsRow(Icons.Outlined.PhoneAndroid, stringResource(R.string.settings_auto_change_target), stringResource(settings.autoChangeTarget.labelRes()), onClick = { dialog = SettingsDialog.TARGET })
                }
            }

            SettingsGroup(stringResource(R.string.settings_section_about)) {
                SettingsRow(Icons.Outlined.StarOutline, stringResource(R.string.settings_rate), onClick = { context.openStoreListing() })
                SettingsRow(Icons.Outlined.Policy, stringResource(R.string.settings_privacy), onClick = { context.openUrl(privacyUrl) })
//                SettingsRow(Icons.Outlined.Public, stringResource(R.string.settings_source), onClick = { context.openUrl(wallhavenUrl) })
//                if (pixabayEnabled) {
//                    SettingsRow(Icons.Outlined.PhotoCamera, stringResource(R.string.pixabay_attribution), onClick = { context.openUrl(pixabayUrl) })
//                }
            }

            Text(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

        }

        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding()),
        )
    }

    when (dialog) {
        SettingsDialog.THEME -> SingleChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries,
            selected = settings.themeMode,
            label = { stringResource(it.labelRes()) },
            onSelect = { viewModel.setTheme(it); dialog = null },
            onDismiss = { dialog = null },
        )
        SettingsDialog.RESOLUTION -> SingleChoiceDialog(
            title = stringResource(R.string.settings_min_resolution),
            options = MinResolution.entries,
            selected = settings.filters.minResolution,
            label = { stringResource(it.labelRes()) },
            onSelect = { viewModel.setMinResolution(it); dialog = null },
            onDismiss = { dialog = null },
        )
        SettingsDialog.TARGET -> SingleChoiceDialog(
            title = stringResource(R.string.settings_auto_change_target),
            options = WallpaperTarget.entries,
            selected = settings.autoChangeTarget,
            label = { stringResource(it.labelRes()) },
            onSelect = { viewModel.setAutoTarget(it); dialog = null },
            onDismiss = { dialog = null },
        )
        SettingsDialog.CATEGORIES -> CategoriesDialog(
            selected = settings.filters.categories,
            onConfirm = { viewModel.setCategories(it); dialog = null },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

@Composable
private fun ProCard(onUpgrade: () -> Unit) {
    val colors = LumoraTheme.colors
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.brandViolet, colors.brandPink)))
            .border(1.dp, colors.onImage.copy(alpha = 0.12f), shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(36.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp)) }
            }
            Text(stringResource(R.string.settings_pro_title), style = MaterialTheme.typography.titleLarge, color = colors.onImage)
        }
        Text(stringResource(R.string.settings_pro_body), style = MaterialTheme.typography.bodyMedium, color = colors.onImageMuted)
        Button(
            onClick = onUpgrade,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = colors.onImage, contentColor = MaterialTheme.colorScheme.onPrimary),
        ) {
            Text(stringResource(R.string.settings_pro_cta), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Dimens.spaceXs),
        )
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(content = content)
        }
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Box(
        Modifier
            .size(34.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    value: String? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.spaceLg, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowIcon(icon)
        Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onBackground, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = Dimens.spaceLg, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowIcon(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, colors = lumoraSwitchColors())
    }
}

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                            .padding(vertical = Dimens.spaceSm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = option == selected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary),
                        )
                        Text(label(option), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = Dimens.spaceMd))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.primary) }
        },
    )
}

@Composable
private fun CategoriesDialog(
    selected: Set<ContentCategory>,
    onConfirm: (Set<ContentCategory>) -> Unit,
    onDismiss: () -> Unit,
) {
    var current by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(stringResource(R.string.settings_categories), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(stringResource(R.string.settings_categories_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = Dimens.spaceSm), color = MaterialTheme.colorScheme.outlineVariant)
                ContentCategory.entries.forEach { category ->
                    val checked = category in current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .toggleable(value = checked, role = Role.Checkbox, onValueChange = {
                                current = if (checked) current - category else current + category
                            })
                            .padding(vertical = Dimens.spaceXs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary, checkmarkColor = MaterialTheme.colorScheme.onPrimary),
                        )
                        Text(stringResource(category.labelRes()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = Dimens.spaceMd))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current) }, enabled = current.isNotEmpty()) {
                Text(stringResource(R.string.action_done), color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
    )
}

private fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        // No browser installed; nothing sensible to do.
    }
}

private fun Context.openStoreListing() {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))
    } catch (_: ActivityNotFoundException) {
        openUrl("https://play.google.com/store/apps/details?id=$packageName")
    }
}