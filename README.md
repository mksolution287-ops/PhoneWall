# Lumora — Wallpaper app (Kotlin + Jetpack Compose + Wallhaven API)

## Run it
1. Open the `lumora` folder in Android Studio (Ladybug or newer) and let Gradle sync.
2. Optional: add a Wallhaven API key to `local.properties`:
   ```
   WALLHAVEN_API_KEY=your_key_here
   ```
   The app works without a key. It only requests SFW content (`purity=100`).
3. Run on a device or emulator with API 26 or higher.

## Screens
| Screen | Wallhaven call |
|---|---|
| Splash | — (picks the start screen from saved preferences) |
| Language | — (per-app locale via `AppCompatDelegate`) |
| Onboarding ×3 | `search?sorting=toplist&topRange=1M` for the preview images |
| Home | Wallpaper of the day: `toplist&topRange=1d`. Feed: `sorting=date_added` + chip keyword, paged |
| Collections | Curated keyword sets; covers from `sorting=favorites` |
| Trending | `sorting=toplist` with `topRange` 1d / 1w / 1M / 1y, paged |
| Favorites | Stored locally in Room |
| Settings | Theme, categories, min resolution (`atleast`), portrait only (`ratios=portrait`), daily auto-change |
| Detail | `w/{id}` for tags, colours, uploader; set as Home/Lock/Both; download |
| Browse | Search results, tag (`q=id:<tagId>`) and colour (`colors=`) listings |

## Theming and text
- **Colours:** every colour is defined in `res/values/colors.xml`. `ui/theme/Theme.kt` maps them into the Material 3 `ColorScheme` plus `LumoraTheme.colors` for the extra brand colours. Screens never use colour literals. The only exception is the wallpaper palette dots on the Detail screen, whose colours come from the API.
- **Strings:** every piece of UI text is in `res/values/strings.xml`, with full translations in `values-hi` and `values-es`. To add a language, add `values-xx/strings.xml`, list it in `res/xml/locales_config.xml`, and add it to `AppLanguage`.
- **Sizes:** spacing and sizes are in `ui/theme/Dimens.kt`, typography in `Type.kt` (Inter and Inter Display are bundled in `res/font`, under the SIL Open Font License).

## Structure
```
data/remote      Retrofit API + DTOs (kotlinx.serialization)
data/paging      PagingSource (24 per page, de-duplicated, random-seed aware)
data/local       Room favorites
data/prefs       DataStore settings
data/repository  Single entry point for the UI
system           WallpaperManager / DownloadManager / WorkManager auto-change
ui/...           One package per screen, each with its ViewModel
```

## Notes
- Wallhaven allows 45 requests per minute. The app shows a friendly error on HTTP 429, and Collections loads its covers one after another.
- "Lumora Pro" in Settings shows a "coming soon" message. Connect it to Play Billing (for example, to remove your AdMob ads).
- Replace `privacy_policy_url` in `strings.xml` with your real policy URL before you publish.
