# Mushafku — DESIGN.md

Minimalist offline-first Islamic reader, prayer schedule, and Qibla compass for Android (Kotlin + Jetpack Compose). Follows Anti-Slop UI, Accessibility, and Mobile Layout rules.

## Color Tokens & Verified WCAG AA Contrast

No gradients, no neon accents, no glassmorphism, no soft elevation shadows across cards. Hierarchy comes from Material 3 tonal surface layers (`background`, `surfaceContainerLow`, `surfaceContainer`, `surfaceContainerHigh`, `secondaryContainer`) without wireframe borders around cards. On Android 12+, Material You (Monet) dynamic colors are enabled by default and can be toggled off in Settings to use the verified static Light/Dark palettes below.

### Light Theme (Warm Paper)

| Token | Hex | Pair | Contrast | Requirement |
|---|---|---|---|---|
| `background` | `#F4F2EC` | `onBackground` `#1C1F1D` | 14.85:1 | >= 4.5:1 |
| `surface` | `#F4F2EC` | `onSurface` `#1C1F1D` | 14.85:1 | >= 4.5:1 |
| `surfaceContainer` | `#FFFFFF` | `onSurface` `#1C1F1D` | 16.63:1 | >= 4.5:1 |
| `surfaceVariant` | `#EAE7DF` | `onSurfaceVariant` `#535854` | 5.88:1 | >= 4.5:1 |
| `onSurfaceVariant` | `#535854` | `background` `#F4F2EC` | 6.49:1 | >= 4.5:1 |
| `primary` | `#1F5E4B` | `onPrimary` `#FFFFFF` | 7.61:1 | >= 4.5:1 |
| `primary` (text/link) | `#1F5E4B` | `background` `#F4F2EC` | 6.79:1 | >= 4.5:1 |
| `primaryContainer` | `#E2EFEA` | `onPrimaryContainer` `#123C2F` | 10.37:1 | >= 4.5:1 |
| `error` | `#9E2A2B` | `onError` `#FFFFFF` | 7.45:1 | >= 4.5:1 |
| `warningContainer` | `#FBF0D9` | `onWarningContainer` `#7A4E00` | 6.36:1 | >= 4.5:1 |
| `outline` (controls) | `#737067` | `surfaceContainer` `#FFFFFF` / `background` `#F4F2EC` | 4.95:1 / 4.42:1 | >= 3.0:1 |
| `outlineVariant` (hairline divider only) | `#DEDAD0` | decorative divider | — | non-interactive |

### Dark Theme (Slate Charcoal)

| Token | Hex | Pair | Contrast | Requirement |
|---|---|---|---|---|
| `background` | `#121513` | `onBackground` `#ECEFEA` | 15.85:1 | >= 4.5:1 |
| `surface` | `#121513` | `onSurface` `#ECEFEA` | 15.85:1 | >= 4.5:1 |
| `surfaceContainer` | `#1E2320` | `onSurface` `#ECEFEA` | 13.75:1 | >= 4.5:1 |
| `surfaceVariant` | `#232925` | `onSurfaceVariant` `#ADB5AE` | 7.06:1 | >= 4.5:1 |
| `onSurfaceVariant` | `#ADB5AE` | `background` `#121513` | 8.75:1 | >= 4.5:1 |
| `primary` | `#76C1A6` | `onPrimary` `#0E2D23` | 7.01:1 | >= 4.5:1 |
| `primary` (text/link) | `#76C1A6` | `background` `#121513` | 8.71:1 | >= 4.5:1 |
| `primaryContainer` | `#1B3B30` | `onPrimaryContainer` `#CDEBE0` | 9.65:1 | >= 4.5:1 |
| `error` | `#F0908E` | `onError` `#3D0B0C` | 7.26:1 | >= 4.5:1 |
| `warningContainer` | `#332710` | `onWarningContainer` `#F0C674` | 9.06:1 | >= 4.5:1 |
| `outline` (controls) | `#7A827C` | `surfaceContainer` `#1E2320` / `background` `#121513` | 4.03:1 / 4.65:1 | >= 3.0:1 |
| `outlineVariant` (hairline divider only) | `#2C342E` | decorative divider | — | non-interactive |

## Typography

- **Arabic mushaf:** `Amiri` (`res/font/amiri_regular.ttf`, SIL OFL 1.1), `26sp`, `lineHeight = 50sp` (prevents harakat clipping), explicit `LayoutDirection.Rtl` and right alignment.
- **Latin & UI:** system sans-serif (`FontFamily.Default`) to respect user readability and keep APK lean.
- **Numerals:** tabular lining feel via `fontFeatureSettings = "tnum"` on countdown timers, prayer times, and Qibla degree readouts.
- **Scaling:** all text uses `sp` so 200% font scale remains legible with no clipped rows.

## Shape & Spacing

- Base grid: `4dp` increments; screen horizontal padding `16dp`; card internal padding `16dp`.
- Corner radii: cards `16dp` (with `12dp` theme `large` shape for sheets), buttons/inputs `8dp`, small status chips `6dp` (avoid uniform pill shapes everywhere).
- Minimum tap target: `48×48dp` for every interactive control (`IconButton`, toggles, list actions).

## Iconography (`antislop-ui`)

- Single custom monoline outline vector set (`res/drawable/ic_*.xml`), `24×24dp`, `strokeWidth = 1.75`, `strokeLineCap = round`, `strokeLineJoin = round`.
- Zero `material-icons-extended` dependency, zero emojis as UI icons.
- Active bookmark uses the same `24×24dp` silhouette filled so state is distinguishable without color alone.
- Every icon-only control carries an explicit Indonesian `contentDescription`.

## Required States

- **Empty:** clean message + action (e.g., empty bookmarks, empty search result).
- **Loading:** lightweight inline progress indicator (no skeleton shimmer decoration).
- **Error / Offline:** clear non-color status text (`warning` icon + message) for failed audio download, missing GPS, or denied exact-alarm permission.
- **Sensor Unavailable / Low Accuracy (Qibla):** displays exact True-North Qibla bearing in degrees plus explicit figure-8 calibration prompt without relying on color alone.
- **Motion:** minimal state transitions; compass needle rotates directly from filtered heading delta with no decorative ambient animations.
