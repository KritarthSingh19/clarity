# Clarity — Design System and Motion Spec ("Clarity Glass")

Original design language for `com.kritarth.clarity`. Nothing here is copied from another product: the palette, the ring,
the glass recipe, the icons-by-name mapping and the motion values are specific to Clarity. Machine-readable values live in
[`tokens.json`](tokens.json); this document explains them and specifies every screen and widget. Code owners: `ui/theme`
(tokens, `ClarityTheme`, `ClarityMotion`), `ui/components` (glass, ring, charts, timeline), `widget` (Glance).

Reference device: OnePlus Nord CE3 5G (Android 15, 120 Hz AMOLED, ~392 × 873 dp). Layouts also hold from 320 dp to 600 dp wide.

Free references used for conventions only: Material 3 (state layers, touch targets, type roles), Material Design motion
(easing curves), Apple HIG (clarity of hierarchy, haptic restraint), Tailwind spacing rhythm (4-dp base), shadcn/ui
(token naming), Lucide/Material Symbols (icon discipline).

---

## 1. Principles

1. **Glass is a material, not a filter.** Frosted surfaces are used for containers (cards, bar, dialogs) only. Content (text, charts) is always crisp and sits on a surface whose contrast is guaranteed (section 2).
2. **One number per card.** Every card has one large figure and one label. Detail is revealed by scrubbing, not by clutter.
3. **Motion explains change.** Springs communicate cause (press, value change, navigation); nothing animates for decoration except the slow backdrop drift.
4. **120 Hz budget = 8.33 ms.** No animation may trigger measure/layout per frame (section 8.1). Animated values are read in `graphicsLayer {}` or draw lambdas only.
5. **Private by default.** No network, no remote fonts, no remote images; icons and noise are generated/bundled locally.

---

## 2. Colour

Light and dark palettes follow the system setting (`isSystemInDarkTheme()`); there is no in-app theme toggle.
All hex values: `tokens.json → color`.

### 2.1 Backdrop (vibrant gradient)

A full-screen, oversized (screen + 48 dp each side) layer drawn **once** into a `GraphicsLayer` (`rememberGraphicsLayer()`,
`record {}` on size/theme change) and then only translated:

- Base: 4-stop linear gradient at 160°.
- Three soft radial blobs (violet, cyan, magenta/pink) composited at their `maxAlpha`.
- Drift: the whole layer translates ±24 dp (x) / ±16 dp (y) over 40 s (`graphicsLayer { translationX/Y }`, reverse repeat), only while the lifecycle is `STARTED`. No re-recording per frame.

| | Light | Dark |
|---|---|---|
| Base stops | `#C9D3FF` `#DCCBFF` `#FFCDE0` `#FFDDBF` | `#0A0A22` `#1B1050` `#3B1066` `#0C3A5E` |
| Blobs | `#D2C4FF` `#BFE6FF` `#FFC4DA` (α ≤ 0.55) | `#5B3FF0` (α ≤ 0.35) `#1FB5D6` (α ≤ 0.25) `#C23AA0` (α ≤ 0.15) |
| Invariant (guarantees the contrast table) | luminance ≥ 0.58 everywhere | luminance ≤ 0.039 everywhere |

Any new backdrop colour must be re-checked against the invariant, then against section 2.3.

### 2.2 Content colours

| Token | Light | Dark | Use |
|---|---|---|---|
| `ink` | `#15132B` | `#F6F5FF` | Primary text, values |
| `inkSecondary` | `#4A4668` | `#D6D3F0` | Labels, supporting text |
| `inkTertiary` | `#5B5778` | `#BDB9DE` | Axis labels, captions, inactive tab |
| `accent` | `#4328C8` | `#C0B5FF` | Links, selected tab, text buttons, selected icon |
| `accentVivid` | `#5B3FF0` | `#A090FF` | Ring start, bars, graphics (never body text) |
| `accentSecondary` | `#0A8FB8` | `#3CD7F0` | Ring end, unlock series |
| `sleep` | `#3B3FB5` | `#B4C1FF` | Sleep capsule, sleep text |
| `good` / `warning` / `error` | `#0B6B4A` / `#8A4B00` / `#B3261E` | `#6EE7B7` / `#FFC266` / `#FFB0AA` | Status text and icons |
| `onAccent` | `#FFFFFF` | `#0A0A22` | Text on filled accent buttons |

### 2.3 WCAG AA contrast (relative luminance, rounded down)

Computed by hand with the WCAG formula `(L1 + 0.05) / (L2 + 0.05)` against the **worst-case** surface: the glass tint
composited over the least favourable backdrop pixel allowed by the invariants.
Light worst-case card surface luminance ≈ 0.83 (white α 0.62 over luminance 0.58); dark ≈ 0.0695 (white α 0.10 over luminance 0.039).
Text requires ≥ 4.5:1, non-text graphics ≥ 3:1. Re-run with a script if any token changes (this agent could not execute code in this session, so these are hand calculations; a JVM unit test in `ui/theme` should assert them).

| Foreground on glass card | Light | Dark | AA text (4.5) |
|---|---|---|---|
| `ink` | 15.2 | 8.1 | pass |
| `inkSecondary` | 7.4 | 6.0 | pass |
| `inkTertiary` | 5.7 | 4.6 | pass |
| `accent` | 7.4 | 4.7 | pass |
| `good` | 5.4 | 5.7 | pass |
| `warning` | 5.7 | 5.5 | pass |
| `error` | 5.4 | 5.0 | pass |
| `sleep` (text) | 6.8 | 5.0 | pass |
| `accentVivid` (ring start, non-text) | 5.1 | 3.3 | ≥ 3 pass |
| `accentSecondary` (ring end, non-text) | 3.1 | 5.0 | ≥ 3 pass |
| `onAccent` on `accent` button | 8.8 | 10.4 | pass |

| Surface | `ink` | `inkSecondary` | `inkTertiary` | `accent` |
|---|---|---|---|---|
| Bottom bar, light | 15.8 | – | 5.9 | 7.7 |
| Bottom bar, dark | 14.6 | – | 8.3 | 8.4 |
| Frosted fallback, light | 17.0 | 8.3 | 6.4 | 8.3 |
| Frosted fallback, dark | 14.8 | 11.0 | 8.5 | 8.6 |
| Widget, light (over any wallpaper) | 13.9 | 6.8 | 5.2 | 6.8 |
| Widget, dark (over any wallpaper) | 13.5 | 10.0 | 7.7 | 7.8 |

Rules: colour is never the only carrier of meaning (values are always printed; the ring track and chart grid are decorative);
disabled controls use 38 % alpha (exempt); focus ring is a 2 dp `focusRing` outline.

---

## 3. Typography

System font (`FontFamily.Default`), no bundled or downloadable fonts. All numerals use `fontFeatureSettings = "tnum"`
so digits do not jitter when values change. Respect system font scale up to 1.3× without clipping (cards grow in height; hero ring text
scales down with `maxLines = 1` and a fixed ring size).

| Role | sp / line | Weight | Tracking | Use |
|---|---|---|---|---|
| `displayHero` | 52 / 56 | 600 | −1.0 | Ring centre value |
| `display` | 40 / 44 | 600 | −0.5 | Sleep duration |
| `headlineLarge` | 32 / 38 | 700 | −0.3 | Screen titles |
| `headline` | 24 / 30 | 600 | 0 | Dialog titles, section value |
| `statValue` | 28 / 32 | 600 | −0.2 | Stat cards |
| `title` | 18 / 24 | 600 | 0 | Card titles |
| `bodyLarge` | 16 / 24 | 400 | 0.1 | Settings row title, descriptions |
| `body` | 14 / 20 | 400 | 0.1 | Supporting text |
| `label` | 12 / 16 | 500 | 0.4 | Stat labels, axis labels, chips, tab labels |

Minimum informational size is 12 sp. Durations use `duration_hours_minutes` / `duration_minutes`; clock times use the system 12/24 h preference (`DateFormat.is24HourFormat`).

---

## 4. Spacing, radius, layout grid

- 4 dp base grid: 4 · 8 · 12 · 16 · 20 · 24 · 32 · 48.
- Screen horizontal padding 20 dp; card padding 20 dp (hero card 24 dp); gap between cards 12 dp; gap between sections 24 dp.
- Radii: 8 (xs) · 12 (s) · 20 (m, small tiles and chips) · 28 (l, cards) · 32 (xl, hero, bar, dialogs) · pill.
- Minimum touch target 48 × 48 dp (visual element may be smaller; use `minimumInteractiveComponentSize`).
- Edge-to-edge: content scrolls under the status bar and the bar. `LazyColumn` `contentPadding`: top = status-bar inset + 8 dp,
  bottom = 108 dp (bar 64 + margin 12 + breathing 32) + navigation-bar inset.
- Content max width 560 dp, centred, for wider windows.

---

## 5. The glass material

### 5.1 Recipe (card, `GlassSurface` composable)

Layers, bottom to top, inside one `Modifier.graphicsLayer { shape; clip = true }`:

1. **Frost source** — a draw of the cached backdrop `GraphicsLayer`, translated by minus the card's position in the window (so it lines up with the real backdrop), with `renderEffect = BlurEffect(radiusX, radiusY, TileMode.Clamp)` on that *layer*. Radius **24 dp** (cards), **32 dp** (bottom bar), **16 dp** (dialogs). Blur is `android.graphics.RenderEffect`, API 31+ (our minSdk), executed on the RenderThread: no layout, no composition.
2. **Tint** — flat fill: light white α **0.62**, dark white α **0.10** (bar: light white α 0.72, dark `#14123A` α 0.62; dialog: light white 0.80, dark `#1C1A44` 0.80).
3. **Noise** — 128 × 128 px monochrome tile, fixed seed, α **0.035** light / **0.050** dark, tiled with `ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))`. The tile is generated once at process start on `Dispatchers.Default`, never on the main thread; until it exists the layer is skipped (invisible difference).
4. **Border** — 1 dp, 135° gradient: light white α 0.90 → 0.25; dark white α 0.28 → 0.06.
5. **Specular line** — 1 dp horizontal line along the top edge, inset 20 dp from the corners: light white α 0.50, dark white α 0.18.
6. **Shadow** — elevation `e2` (6 dp), tinted shadow colours from `tokens.json → elevation`. Android clips hardware shadows to outside the outline, so the translucent fill is not darkened by its own shadow.

All draw operations are done in one `drawWithCache` block (shapes, brushes, `Path` allocated in the cache lambda, not per frame).

### 5.2 Performance rules

- At most **4 blurred surfaces visible at once** (bar + 3 cards). A fifth and further card automatically use the frosted fallback. Cards that scroll under the bar use the fallback for the part below the bar through the bar's own blur.
- The bottom bar blurs *content*: the screen content is recorded into a `GraphicsLayer`; the bar draws that layer again, clipped to the bar's rounded rect, with `BlurEffect` 32 dp. The blur runs on the GPU thread; scrolling stays on the main thread's cheap draw path.
- Blur radii and tints are constants; they are never animated. Press feedback animates scale/alpha only.
- Backdrop layer is recorded at most once per size/theme change.

### 5.3 Degradation when blur is unavailable ("Frosted" mode)

`GlassCapability` is `Full` or `Frosted`, provided through a `CompositionLocal` and recomputed on lifecycle resume and on
`PowerManager.ACTION_POWER_SAVE_MODE_CHANGED`:

- `Frosted` when `PowerManager.isPowerSaveMode` is true, or when the 4-surface cap is exceeded for that surface.
- Frosted = no `RenderEffect`. The tint becomes denser so contrast stays ≥ the glass table: light white α **0.88**, dark `#1C1A44` α **0.92**, bar α **0.92**. Border, specular line, noise and shadow are unchanged, so the surface still reads as the same material.
- Contrast of Frosted is higher than Full (section 2.3).
- Motion is unaffected by `Frosted`; it is only affected by reduced motion (section 8.5).
- Widgets always use the frosted treatment (section 10.3) because RemoteViews cannot blur.

---

## 6. Elevation

| Level | dp | Use |
|---|---|---|
| e0 | 0 | Backdrop, inline rows inside cards |
| e1 | 2 | Chips, segmented control |
| e2 | 6 | Glass cards |
| e3 | 12 | Bottom bar, scrub tooltip |
| e4 | 24 | Dialogs, dropdown menu |

Light shadows are tinted `#4328C8` (ambient α 0.06, spot α 0.16); dark shadows black (ambient 0.20, spot 0.45). Use
`Modifier.shadow(elevation, shape, ambientColor, spotColor)`. Elevation does not change with state; pressed = scale 0.97 only.

---

## 7. Iconography

- **Set:** Material Symbols **Rounded**, weight 400, grade 0, optical size 24 dp (Apache-2.0). Delivered as VectorDrawable XML files in `res/drawable/ic_<name>.xml` (outlined) and `ic_<name>_filled.xml` (fill = 1); no font and no icon library (none in the version catalog).
- Sizes: 20 inline · 24 default/tab · 22 stat tile · 48 hero · 56 empty states · 72 onboarding. Tint = `ink`/`inkSecondary` (decorative) or `accent` (selected), never below the AA table.
- Tab icons: selected = filled variant + `accent`; unselected = outlined + `inkTertiary`.
- Decorative icons have `contentDescription = null`; actionable icons get the action's string.

| Purpose | Symbol name |
|---|---|
| Tab Today / Trends / Sleep / Settings | `donut_large` / `monitoring` / `bedtime` / `settings` |
| Unlocks / Sessions / Longest session / Woke up | `lock_open` / `smartphone` / `timer` / `wb_twilight` |
| Empty day / Error / Retry | `hourglass_empty` / `error` / `refresh` |
| Permission / App lock / Fingerprint | `key` / `lock` / `fingerprint` |
| Retention / Export CSV / Delete all | `calendar_month` / `download` / `delete_forever` |
| Privacy note / Edit sleep / Reset to estimate | `shield_lock` / `edit` / `restart_alt` |

App launcher icon (adaptive, original): background = dark gradient `#1B1050 → #0C3A5E`; foreground = a thick open ring (270° arc, round caps) with
`accentVivid → accentSecondary` sweep gradient, plus a small solid dot at the arc's gap; monochrome layer = the same ring in one colour. Safe zone 66 dp of 108 dp.

---

## 8. Motion

### 8.1 The no-layout-per-frame rule

| Do | Don't |
|---|---|
| Read `Animatable.value` inside `graphicsLayer { scaleX = … }`, `drawWithContent`, `Canvas {}` | Read it in composition (`val s = anim.value` in the composable body) |
| Animate `translationX/Y`, `scaleX/Y`, `alpha`, `rotationZ`, draw offsets, arc sweep, bar heights drawn on Canvas | Animate `Modifier.size/height/padding/offset(Dp)`, `AnimatedContent` size change, `animateContentSize` |
| Lay out destination content once at its final size | Use `sharedBounds`/`Modifier.animateBounds` for large elements (they re-measure each frame) |
| Use `Modifier.graphicsLayer` with `compositingStrategy = Offscreen` only on translucent cards that fade as a whole | Fade cards by animating each child's alpha |

Other rules: stable immutable UI models (`@Immutable`/`@Stable`), `LazyColumn` with keys and `contentType`, no allocations in draw lambdas,
charts on one `Canvas` each, `Path`/`Paint`/`Brush` objects remembered, no `Modifier.blur` on moving content (use the layer approach in 5.2).

### 8.2 Easing and durations

| Name | Value | Use |
|---|---|---|
| `standard` | cubic-bezier(0.2, 0, 0, 1) | Fades, crossfades |
| `emphasizedDecelerate` | cubic-bezier(0.05, 0.7, 0.1, 1) | Entering |
| `emphasizedAccelerate` | cubic-bezier(0.3, 0, 0.8, 0.15) | Exiting |
| Durations | instant 90 · short 150 · medium 250 · long 400 ms | Springs are preferred; tweens only for fades, shimmer, drift |

### 8.3 Springs per interaction (`ClarityMotion`, Compose `spring(dampingRatio, stiffness)`)

| Interaction | Damping ratio | Stiffness | Animated property (draw/graphicsLayer only) |
|---|---|---|---|
| Press down (cards, buttons, rows) | 0.80 | 1500 | scale 1 → 0.97 |
| Press release | 0.55 | 400 | scale → 1 (≈ 1.01 overshoot) |
| Hero ring, first appearance | 0.85 | 90 | sweep 0 → value |
| Hero ring, value update | 0.80 | 120 | sweep old → new |
| Bar/line chart grow-in | 0.80 | 300 | one `Animatable` 0 → 1; per-bar stagger computed in draw (14 ms/bar for 7 days, 6 ms/bar for 30 days) |
| Bottom-bar indicator | 0.75 | 500 | indicator `translationX` between tab centres |
| Segmented control (7 / 30) | 0.80 | 600 | indicator `translationX` |
| Switch thumb | 0.70 | 800 | thumb `translationX` + track colour crossfade |
| Scrub tooltip | 0.90 | 1500 | `translationX` snapping to the nearest bar/hour |
| Dialog / time-picker enter | 0.80 | 400 | scale 0.92 → 1 + alpha (scrim: 200 ms in / 150 ms out, `standard`) |
| Sleep capsule edit preview | 0.85 | 350 | start/end fractions drawn on Canvas |
| Shared element | 0.82 | 380 | progress 0 → 1 driving scale + translation (8.4) |
| Unlock reveal | 0.90 | 250 | content scale 1.04 → 1 + alpha |
| Toast | 0.75 | 500 | `translationY` 24 dp → 0 + alpha (auto-dismiss 2.5 s, tween 150 out) |

Tweens: tab enter 250 ms `emphasizedDecelerate` (alpha 0 → 1, scale 0.98 → 1); tab exit 150 ms `emphasizedAccelerate` (alpha 1 → 0);
state swap (loading ⇄ content ⇄ empty ⇄ error) 250 ms `standard` crossfade; shimmer 1400 ms linear loop (gradient `translationX` in draw);
backdrop drift 40 s linear reverse (layer translation).

**Numbers do not count up per frame** (that would re-measure text each frame). A changed value "rolls": the old text
(`graphicsLayer`: translationY 0 → −8 dp, alpha → 0) and the new text (translationY +8 dp → 0, alpha 0 → 1) overlap for 220 ms,
both laid out once, in a fixed-width tabular box.

### 8.4 Shared-element transitions (layout-free)

Implemented as a custom `SharedGlassTransition` (not `sharedBounds`). Source and destination rects are measured once
(`onGloballyPositioned`, in window coordinates) when the transition starts. A single progress `Animatable` (spring above) drives, in
`graphicsLayer`: `translationX/Y` from source to destination, `scaleX/Y` from `source.size / dest.size`, and a content crossfade
(source content alpha 1 → 0 over progress 0–0.4, destination content 0 → 1 over 0.3–1). The destination is laid out once at its final size.

| Transition | From → to | Behaviour |
|---|---|---|
| Last-night card | Today "Last night" card → Sleep screen hero card | Card morphs; sleep capsule (shared key `sleep-capsule`) keeps its identity while the rest crossfades. Tab indicator moves in parallel. Haptic `GESTURE_START` at start |
| Adjust → editor | Sleep "Adjust" button → time-picker dialog | Button's pill grows into the dialog container (radius 28 → 32), dialog content fades in after 40 % |
| Range chip | Trends 7/30 selection | Not shared: indicator spring only; chart crossfades 250 ms and bars regrow |

Back navigation reverses the same progress (predictive back drives progress directly with the gesture; commit = spring to 0).

### 8.5 Reduced motion

If `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` (or system "Remove animations"): springs become `snap()`, shimmer and drift stop (static),
shared elements and tab transitions become 90 ms alpha crossfades, rolling numbers swap instantly. Blur remains (it is static).

---

## 9. Haptics

`View.performHapticFeedback(HapticFeedbackConstants.X)` (no permission, honours the system touch-feedback setting). Best-effort: the Nord CE3's motor
may render some constants as the same tick. Maximum one haptic per 40 ms, none while scrolling.

| Event | Constant | Min SDK / fallback |
|---|---|---|
| Tab select | `CLOCK_TICK` | 21 |
| 7 / 30 range switch | `SEGMENT_TICK` | 34 → `CLOCK_TICK` |
| Scrub across bars/hours | `SEGMENT_FREQUENT_TICK` | 34 → `CLOCK_TICK` |
| Switch on / off | `TOGGLE_ON` / `TOGGLE_OFF` | 34 → `CONFIRM` / `CLOCK_TICK` |
| Save sleep correction, export done, unlock success | `CONFIRM` | 30 |
| Invalid sleep range, unlock failure | `REJECT` | 30 |
| Press "Delete" in confirm dialog | `LONG_PRESS` | 1 |
| Shared element start | `GESTURE_START` | 30 |

Guard each constant with `Build.VERSION.SDK_INT` (minSdk is 31, so 21/30 need no guard; 34 does).

---

## 10. Screens

Common frame: `Box { Backdrop; NavHost content; GlassBottomBar }`. Every screen is a `LazyColumn` (keys + contentType) with the large title scrolling away,
status-bar protection via a 24 dp top fade of the backdrop colour (draw-only). Strings come from `strings.xml`; new strings needed are listed in 12.

### 10.1 Bottom bar (all main screens)

Floating glass capsule, 64 dp high, 16 dp side margin, 12 dp above the navigation inset, radius 32, blur 32 dp, elevation e3.
Four equal slots; each: 24 dp icon + 12 sp label (stacked, 4 dp apart), touch area full slot height. Selected: 56 × 32 dp pill behind the icon in `accent` α 0.18, icon filled + `accent`,
label `accent`; unselected: outlined icon + `inkTertiary`. The pill slides with the tab-indicator spring. Hidden (alpha → 0, 150 ms) on Usage Access and Lock screens.
Semantics: `Role.Tab`, selected state announced, labels always visible.

### 10.2 Today

Order top to bottom (all within 20 dp side padding):

1. **Header** — `today_title` (headlineLarge) and the date (`label`, `inkSecondary`, e.g. "Thu 27 Nov").
2. **Hero card** (glass, radius 32, padding 24, full width). Ring 232 dp, stroke 20 dp, round caps, start −90°. Track: `ink` α 0.14. Sweep gradient `ringGradient`.
   Ring value = today's screen time ÷ the average daily screen time of the last 30 complete days ("100 % = your usual day"). Beyond 100 % a second lap
   is drawn on top with `ringOverlap` colours (max 200 %). With fewer than 3 complete days of history the reference is a fixed 6 h. Ring centre: `displayHero` duration, below it `today_screen_time` label.
   Under the ring (16 dp gap): comparison chip (pill, 32 dp high, `label`): "x % above/below usual" in `warning` (above) or `good` (below), with `trending_up`/`trending_down` 16 dp; omitted when no reference.
3. **Stat grid** — 2 × 2 glass tiles (radius 20, padding 16, gap 12; each tile ≥ 120 dp high): 22 dp icon in a 40 dp circle (`accentVivid` α 0.16),
   `statValue`, `label`. Tiles: Unlocks (`lock_open`), Sessions (`smartphone`), Longest session (`timer`), Woke up (`wb_twilight`, clock time or "–" when unknown).
4. **Last night card** (glass, radius 28): `sleep_last_night` title, duration (`headline`), range "23:40 – 06:45" (`body`), 12 dp mini capsule over the 21:00–11:00 axis. Tap → shared-element transition to Sleep (8.4). Shows `sleep_no_data` when none.
5. **Hour by hour card** (glass, radius 28): title `today_hourly_title`; 24 bars, 120 dp chart (section 11.1). Scrub tooltip shows "14:00 · 18 min · 3 unlocks".

States:

| State | Treatment |
|---|---|
| **Loading** | Skeletons in the same geometry: ring track only (no sweep) + shimmer on the centre placeholder bar (96 × 40 dp, radius 12), tiles with two shimmer bars each, charts as 24 grey stubs. Shimmer: `ink` α 0.06 → 0.14 gradient, 1400 ms. Crossfade to content (250 ms) |
| **Empty** (no events today) | Ring at 0 (track only) with "0 min"; tiles show 0 / "–"; hourly card shows `hourglass_empty` 56 dp (`inkTertiary`) + `today_no_data` (`body`, centred); no scrubbing |
| **Permission missing** (revoked after onboarding) | Top glass banner (radius 20, `warning` 4 dp leading bar, `key` icon, `usage_access_missing_banner`, text button `usage_access_open_settings`); stored data below shown at 60 % alpha and non-interactive. First-run permission missing → full-screen onboarding (10.6) instead |
| **Backfilling** | Slim glass strip under the header: 3 dp indeterminate linear indicator (`accentVivid`, draw-only) + `backfill_in_progress` (`label`); content updates live as days arrive (ring springs with `ringUpdate`) |
| **Error** | In place of the hero card: glass card, `error` icon 48 dp in `error` colour, `error_generic`, filled button `action_retry` (48 dp high, radius pill) |

### 10.3 Trends

1. **Header** — `trends_title`.
2. **Segmented control** — 44 dp high pill, glass e1, two segments `trends_range_7` / `trends_range_30`, sliding indicator (`accent` α 0.18 fill + `accent` text) with the segmented spring. Default 7 days.
3. **Summary row** — three equal glass tiles (radius 20, padding 12, gap 8): `trends_avg_screen_time`, `trends_avg_unlocks`, `trends_avg_sleep` (`title` value, `label` 2 lines max).
4. **Screen time chart card** — `trends_screen_time_chart` title; bar chart (11.2).
5. **Unlocks chart card** — `trends_unlocks_chart` title; line/area chart (11.3).

States: **Loading** skeleton tiles + grey bar stubs; **Empty** (no data in range) — charts replaced by `hourglass_empty` + `today_no_data`, summary tiles show "–";
**Permission missing** — same banner as Today above the control, data dimmed; **Partial history** (OS kept fewer days than the range) — days without data draw no bar (a 2 dp ghost dot) and the averages use only days that have data;
**Error** — error card as in Today.

### 10.4 Sleep

1. **Header** — `sleep_title`.
2. **Hero card** (glass, radius 32, padding 24): `sleep_last_night` label, duration in `display` + source chip (`sleep_estimated` or `sleep_corrected`, pill, `sleep` colour text, `sleep` α 0.16 fill),
   then the **night timeline** (11.4, 72 dp high), then three columns `sleep_bedtime` / `sleep_wake` / `sleep_duration` (`title` over `label`).
3. **Actions row** — text-less outline buttons 48 dp high: `sleep_edit` (`edit` icon + text, `accent`), and when corrected `sleep_reset` (`restart_alt`).
4. **Previous nights** — glass card listing up to 7 earlier nights; each row 56 dp: date (`bodyLarge`), duration (`title`), 6 dp mini capsule on the same axis (`sleep`), "corrected" dot when user-set. Tap selects the night, which re-animates the hero (spring `sleepTimelineEdit`).

**Editor** (dialog, glass 32 radius, 24 dp padding): `sleep_edit` title, two time fields (`sleep_bedtime`, `sleep_wake`; Material 3 `TimePicker` in the dialog), live preview timeline, buttons `action_cancel` / `sleep_save`.
Invalid (wake ≤ bedtime, or outside the 21:00–11:00 axis by more than the editor allows): `sleep_invalid_range` in `error` below the fields, Save disabled, `REJECT` haptic once.

States: **Loading** skeleton capsule + shimmer; **Empty** — hero card shows `bedtime` 56 dp + `sleep_no_data`, with `sleep_edit` still available so the user can enter a window; **Permission missing** — banner + dimmed stored nights;
**Error** — error card; **Saving** — Save shows a 20 dp progress indicator, dialog is non-dismissable until the suspend call returns.

### 10.5 Settings

Large title `settings_title`, then one glass card per group (radius 28, rows 64 dp min, 1 dp `ink` α 0.08 dividers inset 56 dp):

| Group | Row |
|---|---|
| Security | `lock` · `settings_app_lock` + `settings_app_lock_desc` · switch (thumb spring, `TOGGLE_ON/OFF`). If neither biometrics nor a screen lock is enrolled the switch is disabled and `lock_unavailable` shows in `warning` below the row |
| Data | `calendar_month` · `settings_retention` · value chip `settings_retention_days` (30 / 90 / 180 / 365, default 90) opening a glass dropdown (e4) |
| Data | `download` · `settings_export_csv` + `settings_export_csv_desc` · trailing chevron; running → 20 dp circular progress; done → toast `settings_export_done` + `CONFIRM` |
| Danger | `delete_forever` · `settings_delete_all` (title and icon in `error`) + `settings_delete_all_desc` → confirm dialog (`settings_delete_confirm_title`, `settings_delete_confirm_body`, `action_cancel`, `settings_delete_confirm` in `error`) → toast `settings_deleted` |
| Privacy | `shield_lock` · `settings_privacy_note` (`body`, `inkSecondary`), no interaction |

States: lock **unavailable** (above); export **running / failed** (`error_generic` toast + retry from the row); delete **running** (dialog replaced by 24 dp progress, non-dismissable); retention lowered shows no extra UI (data trimmed silently, other screens update via flows).
Permission-missing banner is not repeated here (Settings has no usage data).

### 10.6 Usage Access onboarding (first run, and when permission is revoked and the stored database is empty)

Full screen, bar hidden. Centered column: 120 dp glass circle containing `key` 72 dp (`accent`), `usage_access_title` (`headlineLarge`, centred), `usage_access_body` (`bodyLarge`, `inkSecondary`, max width 320 dp),
filled button `usage_access_open_settings` (56 dp high, pill, `accent` fill, `onAccent` text, 24 dp horizontal padding), 48 dp from the bottom inset. On `ON_RESUME` the permission is re-read; if granted, the screen exits with the shared hero-ring fade and Today shows the backfilling state.

### 10.7 Lock screen (app lock)

Backdrop only (no app content is composed; `FLAG_SECURE`). Centered: glass circle 96 dp with `fingerprint` 48 dp, `lock_title` (`headline`), button `lock_unlock` (filled, 56 dp). The biometric prompt opens automatically on resume;
cancel leaves this screen. Failure: circle shakes (±6 dp `translationX` spring 0.35/800, ~300 ms) + `REJECT`. Success: unlock reveal spring + `CONFIRM`.
If no lock is enrolled: `lock_unavailable` below the button in `warning`, button disabled.

---

## 11. Charts

All charts: one `Canvas` each, no per-frame allocation, values and labels drawn with `TextMeasurer` results cached by data+size.
Each has `semantics { contentDescription = <one-sentence summary, e.g. "Screen time per day, average 3 hours 12 minutes, highest Thursday 5 hours 2 minutes">; }` and `customActions` or a visually hidden list
for per-bar values (TalkBack). Grid: `chartGrid` 1 dp dashed (4/4), 3 horizontal lines. Axis text `label` in `inkTertiary`. Average line `chartAverageLine` dashed with a trailing label.
Selection: touch or drag scrubs; unselected marks drop to α 0.45; tooltip is a glass pill (e3, `label`) above the mark; `SEGMENT_FREQUENT_TICK` on each step.
Colours: `tokens.json → color.*.chart*`. Grow-in uses the `barGrow` spring.

### 11.1 Hourly timeline (Today)

24 bars, 120 dp plot height, 3 dp gaps, bar radius 4 dp (top corners). Bar height = minutes of screen-on that hour ÷ 60 (full height = 60 min). Colour = `hourHeat` step by intensity (0–15, 15–30, 30–45, 45–60 min).
Hours with no screen time: 2 dp dot, `ink` α 0.15. Unlock count shown as a 4 dp dot row above bars with ≥ 1 unlock (max 3 dots, then "+"). X labels at 0, 6, 12, 18 (`label`). Future hours today: bars absent, no dots.

### 11.2 Trend bars (Trends)

Y axis: 0 to the next "nice" hour above the max (labels 3 ticks). 7 days: 10 dp gaps, weekday initials as x labels. 30 days: 4 dp gaps, bar width ≥ 6 dp, bar radius 2 dp, x labels every 7th day as "d MMM".
Colour `chartScreen`; today's bar has a `ringOverlap`-gradient top; incomplete days (isComplete = false) use α 0.6 with a hatch-free solid colour.

### 11.3 Unlocks line/area (Trends)

Smooth monotone cubic line 2.5 dp, `chartUnlocks`; area under it a vertical gradient (α 0.28 → 0). 7 days: 6 dp point dots (filled `chartUnlocks`, 2 dp inner ring in the surface colour). 30 days: no dots except the selected point.
Line draws with a trim progress (0 → 1, `barGrow` spring) via `PathMeasure.getSegment` cached per data set.

### 11.4 Night timeline (Sleep)

Horizontal 14 h axis 21:00 → 11:00, 72 dp high, radius 20 track (`ink` α 0.08). Screen-on sessions overlapping the night: 2 dp vertical ticks full height (`inkTertiary`).
Sleep window: capsule (radius 20, full height minus 8 dp) filled with a horizontal gradient `sleep` α 0.9 → `accentSecondary` α 0.7, with 1 dp `ink` α 0.2 border. Axis labels every 2 h below (`label`). A thin cursor line + tooltip appears on touch showing the time.
Times outside the axis clamp with an arrow glyph `chevron_left`/`chevron_right` at the edge. In the editor the capsule start/end move with the `sleepTimelineEdit` spring.

---

## 12. Strings the frontend needs added (owned by the architecture agent)

`today_vs_usual_above` ("%1$d%% above usual"), `today_vs_usual_below` ("%1$d%% below usual"), `today_last_night_title` (reuse `sleep_last_night`),
`sleep_previous_nights` ("Previous nights"), `sleep_axis_hint` ("21:00 – 11:00"), `sleep_edit_title` (reuse `sleep_edit`), `trends_no_data_range` (reuse `today_no_data`),
`settings_export_failed` ("Export failed"), `a11y_chart_summary` (templated), `a11y_ring_summary` ("Screen time %1$s, %2$d%% of your usual day"),
`widget_hours_minutes_short` (reuse `duration_hours_minutes`). Everything else in this spec uses existing strings.

---

## 13. Widgets (Glance 1.1.1, `glance-appwidget`)

Widgets cannot blur or run springs; they use the **frosted (non-blurred) treatment** and static layouts. Data comes from `WidgetSnapshotProvider`; they are refreshed by `GlanceWidgetRefresher` after each sync. Tap anywhere opens `MainActivity` via `actionStartActivity`.

### 13.1 Frosted widget treatment

- Corner radius 28 dp (on Android 12+ use `@android:dimen/system_app_widget_background_radius` if the launcher exposes it, else 28 dp; inner content radii derive from it minus padding).
- Fill: vertical gradient `fillTop → fillBottom` at α 0.96. Light `#F2EEFF → #E4ECFF`; dark `#1D1A4A → #16254F` (day/night via `drawable-night`).
- Border: 1 dp, white α 0.55 (light) / 0.14 (dark). Top highlight: the upper 40 % of the widget carries a white-to-transparent gradient (α 0.35 light / 0.10 dark).
- No blur, no noise bitmap, no shadow (the launcher adds its own).
- Contrast worst case over any wallpaper is in section 2.3 (≥ 5.2:1 for `inkTertiary`, ≥ 6.8:1 for `accent`).

Drawable `res/drawable/widget_bg_frosted.xml` (light; the `-night` variant swaps the colours):

```xml
<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape android:shape="rectangle">
            <corners android:radius="28dp" />
            <gradient android:type="linear" android:angle="270"
                android:startColor="#F5F2EEFF" android:endColor="#F5E4ECFF" />
            <stroke android:width="1dp" android:color="#8CFFFFFF" />
        </shape>
    </item>
    <item android:bottom="60dp">
        <shape android:shape="rectangle">
            <corners android:topLeftRadius="28dp" android:topRightRadius="28dp" />
            <gradient android:type="linear" android:angle="270"
                android:startColor="#59FFFFFF" android:endColor="#00FFFFFF" />
        </shape>
    </item>
</layer-list>
```

(`#F5` = α 0.96. Night variant: `#F51D1A4A → #F516254F`, stroke `#24FFFFFF`, highlight `#1AFFFFFF → #00FFFFFF`. The highlight item's `bottom` is 40 % of the minimum height, so 60 dp is correct for 110 dp.)

Text colours (Glance `ColorProvider(day, night)`): primary `#15132B / #F6F5FF`, secondary `#4A4668 / #D6D3F0`, accent `#4328C8 / #C0B5FF`.

### 13.2 Small — 2 × 2 (min 110 × 110 dp, resizeMode none)

Padding 12 dp, `Column`, vertical arrangement space-between:

1. Row (centre-aligned): `smartphone` 16 dp `accent` · 6 dp · `widget_screen_time` (12 sp, 500, secondary).
2. Screen time value: `duration_hours_minutes` / `duration_minutes` (24 sp, 600, primary; 20 sp if ≥ 10 h so "12h 05m" fits in 86 dp), `maxLines = 1`.
3. 1 dp divider (`ink` α 0.10), full width.
4. Row: `lock_open` 16 dp `accent` · 6 dp · `widget_unlocks` (12 sp, secondary).
5. Unlock count (24 sp, 600, primary).

Content description of the whole widget: "Screen time 3 hours 12 minutes, 47 unlocks today."

| State | Content |
|---|---|
| Loading (before first data) | Default Glance loading layout, same frosted background |
| Empty (permission granted, no events yet today) | Values "0 min" and "0" |
| Permission missing | `key` 24 dp `warning` centred, `widget_needs_access` (12 sp, primary, centred, 3 lines max); replaces items 1–5 |
| Error / stale | Last stored snapshot is shown; no error text (widgets must not show raw errors) |

### 13.3 Medium — 4 × 2 (min 250 × 110 dp)

Padding 14 dp, `Row` with two equal-weight halves separated by a 1 dp vertical divider (`ink` α 0.10, 12 dp inset top/bottom) and 12 dp gaps.

- **Left half:** exactly the five elements of the small widget (13.2), same sizes.
- **Right half** (`Column`, space-between):
  1. Row: `bedtime` 16 dp `sleep` · 6 dp · `widget_last_night` (12 sp, secondary).
  2. Sleep duration (24 sp, 600, primary; `duration_hours_minutes`).
  3. Range "23:40 – 06:45" (12 sp, secondary, system 12/24 h format).
  4. Mini bar, 6 dp high, radius 3 dp: three `Box`es in a `Row` with weights = minutes (bedtime − 21:00, duration, 11:00 − wake) coloured track (`ink` α 0.10) / `sleep` / track. Sleep outside the axis is clamped.

Content description: "Screen time 3 hours 12 minutes, 47 unlocks today. Last night you slept 7 hours 5 minutes, 23:40 to 06:45."

| State | Content |
|---|---|
| Loading | Default Glance loading layout |
| Empty today | Left "0 min" / "0"; right unchanged |
| No sleep data | Right half: `bedtime` icon in `inkTertiary`, "–" (24 sp) and `widget_no_sleep` (12 sp, secondary); no mini bar |
| Permission missing | Whole widget: `key` icon + `widget_needs_access` centred, no divider |
| Stale | Last stored snapshot |

---

## 14. Accessibility checklist

- Text ≥ 4.5:1, graphics ≥ 3:1 (section 2.3); frosted fallback is always at least as high.
- Touch targets ≥ 48 dp; tabs expose `Role.Tab` with selected state; switches expose `Role.Switch`.
- Charts have a text summary and a reachable per-item list; scrub is not the only way to read values.
- Font scale 1.3× tested: cards grow vertically, nothing is clipped (hero ring text uses `maxLines = 1` with the ring unchanged).
- Reduced motion respected (8.5); no flashing; haptics follow system setting.
- App lock screen and recents are `FLAG_SECURE`; no sensitive values in notifications (none exist).

## 15. Implementation map

| Spec | Code (`com.kritarth.clarity.ui.theme` unless noted) |
|---|---|
| Colours, `Palette` light/dark | `ClarityColors.kt`, `ClarityTheme` provides `LocalClarityColors` |
| Typography | `ClarityType.kt` (with `tnum`) |
| Spacing/radius | `ClaritySpacing.kt`, `ClarityShapes.kt` |
| Springs, durations, easing | `ClarityMotion.kt` (`object ClarityMotion { val pressDown = spring<Float>(0.80f, 1500f) … }`) |
| Glass | `GlassSurface`, `GlassCapability`, `NoiseTile` in `ui/components` |
| Backdrop | `ClarityBackdrop` in `ui/components` |
| Charts, ring, timeline | `HeroRing`, `HourChart`, `TrendBars`, `UnlockLine`, `NightTimeline` in `ui/components` |
| Widgets | `widget/` + `res/drawable/widget_bg_frosted.xml` (+ `drawable-night`) |
| Contrast regression test | JVM test in `ui/theme` asserting every pair in section 2.3 ≥ 4.5 / 3.0 using the same formula |

---
---

# Part II — Clarity v1.1 additions

Everything in sections 1–15 stays in force and unchanged. Part II **extends** it for the eight v1.1 features (`docs/ARCHITECTURE.md` sections 13–24).
Machine-readable values: `tokens.json → v1_1`. Section numbers continue (16 onward). Rules that apply to every v1.1 screen:

- **No new colour.** Every v1.1 element reuses a v1.0 token, so the contrast table in 2.3 already covers it (16.1 adds the few new pairings).
- **Glass language only:** `GlassSurface` cards (radius 28, hero 32, tiles 20), 20 dp side padding, 12 dp gaps, 24 dp sections, the 4-blurred-surface cap (5.2) and the `Frosted` fallback (5.3) apply to new screens too.
  On the long new screens (Apps, Weekly report) only the first three cards in view blur; later cards use `Frosted` individually.
- **Calm tone.** Goals, bedtime and insights never use red, alarm icons, exclamation marks, shaking, pulsing or haptics for "you did badly". `error` colour is reserved for real errors (failed export, wrong password, delete).
  Over a goal = calm accent (`accentSecondary` fill, `accent` text). Wording is factual ("2 h 10 m over your 2 h goal").
- **Numbers behind every claim.** Any score, insight or comparison prints the inputs under it in `label`/`inkSecondary` (section 21.4).
- **120 Hz:** same rule as 8.1. New animated values (goal fill, gauge sweep, trim, stagger, week switch) are read in `graphicsLayer`/draw lambdas only. Lists use `LazyColumn` with `key = packageName` / date and `contentType`.
  Icons are decoded off the main thread, cached, and drawn with `drawImage` (no `Image` re-layout on arrival: the 40 dp slot is fixed and the bitmap fades in with `alpha`).
- **Hidden until useful:** features that are off or have no data show their one-line entry point, not empty chrome (goals card absent when no goal; insights absent under 7 days).

## 16. v1.1 tokens in brief

### 16.1 Colour roles and the few new contrast pairings

| Role | Light | Dark | Token reused |
|---|---|---|---|
| Goal bar (within limit) | `#5B3FF0 → #0A8FB8` | `#A090FF → #3CD7F0` | `ringGradient` |
| Goal bar (exceeded) | `#0A8FB8` solid | `#3CD7F0` solid | `accentSecondary` |
| Goal exceeded text | `#4328C8` | `#C0B5FF` | `accent` |
| Goal track | `ink` α 0.14 | `ink` α 0.14 | ring track |
| App proportional bar / track | `accentVivid` / `ink` α 0.08 | same | |
| App icon placeholder | `accentVivid` α 0.16 tile, `accent` first letter | same | |
| Regularity: bedtime series (circle) | `sleep` `#3B3FB5` | `#B4C1FF` | |
| Regularity: wake series (diamond) | `accentSecondary` `#0A8FB8` | `#3CD7F0` | |
| Consistency / debt level | regular `good` · fairly `accent` · irregular `warning` | same names | |
| Change vs last week | up `warning`, down `good` (text always includes the sign and a trend icon) | | |

Contrast of the new pairings (hand-computed, rounded down, same method and worst-case surfaces as 2.3; the contrast unit test must assert them):

| Pairing | Light | Dark | Requirement |
|---|---|---|---|
| Goal bar vivid end on glass (non-text) | 5.1 | 3.3 | ≥ 3 pass |
| Goal bar calm fill on glass (non-text) | 3.1 | 5.0 | ≥ 3 pass |
| Goal exceeded text (`accent`) on glass | 7.4 | 4.7 | ≥ 4.5 pass |
| Regularity bedtime marker (`sleep`) | 6.8 | 5.0 | ≥ 3 pass |
| Regularity wake marker (`accentSecondary`) | 3.1 | 5.0 | ≥ 3 pass |
| Widget goal bar vivid on widget fill `#E4ECFF` / `#16254F` | 5.2 | 5.6 | ≥ 3 pass |
| Widget goal bar calm on widget fill | 3.1 | 8.6 | ≥ 3 pass |

Both regularity series differ also by marker shape (circle vs diamond) and by an on-chart legend, so colour is never the only cue. Level words ("Regular", "Fairly regular", "Irregular") are always printed next to the score.

### 16.2 Layout constants

App row min 64 dp (icon 40 dp / radius 12, proportional bar 4 dp high at the row bottom); goal bar 8 dp / radius 4 (6 dp in widgets); app trend chart 160 dp; regularity chart 200 dp; consistency gauge 96 dp, 10 dp stroke, 270° sweep;
day strip 56 dp with 40 dp chips; report metric tile ≥ 104 dp; insight card padding 20 dp; password field 56 dp. Full list: `tokens.json → v1_1.layout`.

### 16.3 Iconography additions (Material Symbols Rounded, weight 400, new `res/drawable/ic_<name>.xml` outlined only)

| Purpose | Symbol | Purpose | Symbol |
|---|---|---|---|
| Apps / top apps | `apps` | Goals | `flag` |
| Notifications on / off | `notifications` / `notifications_off` | Wind-down reminder | `alarm` |
| After bedtime | `nightlight` | Consistency | `event_repeat` |
| Sleep debt | `hourglass_bottom` | Insight | `lightbulb` |
| Weekly report | `summarize` | Backup (export) | `upload_file` |
| Restore | `settings_backup_restore` | Password / show / hide | `password` / `visibility` / `visibility_off` |
| Back | `arrow_back` | Previous / next week | `chevron_left` / `chevron_right` |
| Streak | `event_available` | Stepper | `remove` / `add` |
| Quick Settings tile | `ic_tile_donut` (monochrome `donut_large`) | Widget goal icon | `ic_widget_flag` in `drawable-nodpi` |

Existing icons are reused where the meaning is the same (`bedtime`, `trending_up/down`, `key`, `error`, `refresh`, `hourglass_empty`, `download`, `delete_forever`, `shield_lock`, `chevron_right`).
App icons are the apps' own launcher icons loaded from the `PackageManager` at runtime (shown as is, never recoloured); Clarity ships no third-party brand icon.

## 17. v1.1 motion, shared elements, haptics

### 17.1 Springs (`ClarityMotion`, additions to 8.3; all animate draw/graphicsLayer properties only)

| Interaction | Damping | Stiffness | Animated property |
|---|---|---|---|
| Goal bar fill | 0.85 | 140 | fill fraction (draw, scaleX from left) |
| Goal crossed settle | tween 400 ms `standard` | | gradient → calm colour crossfade, once, no repeat |
| List item enter (first 8 rows) | 0.85 | 380 | alpha + translationY 12 dp → 0, stagger 24 ms |
| App proportional bar | 0.80 | 300 | scaleX 0 → 1, stagger 30 ms |
| Day chip selection | 0.80 | 600 | pill `translationX` |
| Stepper press | 0.80 | 900 | scale 0.94 |
| Consistency gauge | 0.85 | 100 | sweep 0 → score |
| Regularity chart reveal | 0.80 | 260 | series trim 0 → 1 (cached `PathMeasure`) |
| Report cards enter | 0.85 | 320 | alpha + translationY 16 dp, stagger 40 ms, ≤ 6 cards |
| Report week switch | 0.90 | 400 | content translationX ±24 dp + alpha |
| Insight card enter | 0.85 | 320 | alpha + scale 0.98 → 1, stagger 60 ms |
| Backup dialog step swap | 0.85 | 420 | content crossfade + translationX ±16 dp |
| Backup progress | linear 1200 ms loop | | draw-only indeterminate sweep |

Existing springs (press, shared element, dialog, toast, switch) are reused for the new cards, rows, dialogs and switches.

### 17.2 Shared elements (same layout-free `SharedGlassTransition`, 8.4)

| From → to | Shared | Rest |
|---|---|---|
| Top-apps row → App detail | the app icon bitmap (key `app-icon-<package>`) and name | crossfade |
| Today "Top apps" card → Apps screen | card container → header card | crossfade |
| Today "Weekly report" card → report hero | container | crossfade |
| Sleep wind-down card → time-picker dialog | the pill → dialog (as "Adjust → editor") | dialog content fades in after 40 % |

Predictive back drives progress as in 8.4. Dialog and screen content is composed once at final size.

### 17.3 Haptics (additions to section 9; none while scrolling, ≤ 1 per 40 ms)

| Event | Constant | Fallback |
|---|---|---|
| Stepper / wheel detent (goal limits, lead time, sleep target) | `SEGMENT_FREQUENT_TICK` (34) | `CLOCK_TICK` |
| Goal saved / bedtime saved / backup done | `CONFIRM` (30) | – |
| Goal turned off | `TOGGLE_OFF` (34) | `CLOCK_TICK` |
| Day chip select | `SEGMENT_TICK` (34) | `CLOCK_TICK` |
| Week switch | `CLOCK_TICK` | – |
| Backup passwords differ / wrong password | `REJECT` (30) | – |
| Press "Replace my data" in restore confirmation | `LONG_PRESS` | – |
| Goal crossed while the app is open | **none** (never signal a goal miss) | – |

## 18. Today and Trends additions

Today order becomes: header → permission banner → hero card → **goals card** → stat grid → **top apps card** → **insights** → last night → hour by hour → **weekly report entry**.
Existing cards keep their geometry; new cards are inserted without changing them (a goal tick on the ring is the only change to the hero, see 18.1).

### 18.1 Goals card and ring tick
- Shown only when at least one goal is active (otherwise nothing is added to Today). Glass, radius 28, padding 20. Title row: `flag` 20 dp + `goals_card_title`; right: streak chip `event_available` + "n days in a row" (`label`, `accent`, pill, hidden when 0).
- One row per active goal (min 64 dp): label ("Screen time", "Unlocks"), right-aligned "1 h 20 m of 2 h" / "31 of 60 unlocks" (`body`, tabular), 8 dp bar below (gradient fill, track `ink` α 0.14, fill spring `goalFill`). Under it, a `label` line: "40 min left" or, when exceeded, "10 min over" in `accent`.
- Exceeded: bar full (100 %, never longer), fill crossfades to the calm solid colour (400 ms, once per crossing), no icon change, no haptic, no colour of `error`.
- Hero ring: when the screen-time goal is active a 4 dp tick marks where the goal falls on the ring (goal ÷ the ring reference); purely decorative, described in the ring's semantics ("goal 2 hours").
- Tap → `goals` screen. States: **loading** one 64 dp skeleton row; **permission missing** values dimmed to 60 %; **notifications blocked** (goal set, `POST_NOTIFICATIONS` denied) → quiet `label` line with `notifications_off` 16 dp "Reminders are off" and text button `notifications_open_settings` (no repeat prompt).

### 18.2 Top apps card (Feature 1)
- Glass, radius 28, padding 20, title `apps_top_title` + date `label`; up to 5 rows (min 64 dp, separated by `ink` α 0.08 dividers inset 68 dp): 40 dp icon (radius 12), name (`bodyLarge`, 1 line, ellipsis), right-aligned time (`title`, tabular), under the name a 4 dp proportional bar (relative to the day's top app) and a `label` "3 unlocks started here" (`apps_first_after_unlock`, `inkSecondary`, omitted when 0). Footer text button `apps_see_all` (48 dp).
- Rows fade/slide in (`listItemEnter`); bars grow (`appBarGrow`). Press = scale 0.97. Tap row → App detail; footer → Apps screen for that day.
- Icons: fixed 40 dp slot, drawn with `drawImage`; until the bitmap arrives a placeholder (tile `accentVivid` α 0.16 with the first letter). An uninstalled package keeps the placeholder and shows its package name (`inkSecondary`) with `apps_uninstalled` label.
- **Loading:** 5 skeleton rows (icon square, two shimmer bars). **Empty:** `apps` 56 dp (`inkTertiary`) + `apps_empty` ("App details start with the next sync") — also the state on the first day after the update, because earlier days have no per-app data. **Permission missing:** banner above Today covers it; the card shows stored rows dimmed. **Error:** compact error row with `action_retry`.

### 18.3 Insights section (Feature 6; Today and Trends)
- Shown only when `InsightsReport.isAvailable` (≥ 7 days of data); otherwise nothing on Today, and on Trends one `label` line `insights_needs_data` ("Insights appear after 7 days of data. 3 of 7 so far") with a 4 dp progress bar.
- Section header `lightbulb` 20 dp + `insights_title`. 1–3 glass cards (radius 28, padding 20): a 40 dp tinted icon circle, a plain sentence (`bodyLarge`, e.g. "You unlock your phone most around 8 am."), and below a `label` `inkSecondary` "The numbers": "112 of 804 unlocks in the last 30 days happened between 08:00 and 09:00." A text button "Show details" expands to a mini bar view (24 hour bars for peak hour, two bars for weekday/weekend, three app rows for "following app") — expansion is a crossfade of two pre-laid-out layers (no height animation; the card is measured at the larger size once collapsed via `heightIn(min)` swap on state change with a 150 ms alpha cross-fade).
- Wording is neutral ("about the same", "a bit more"), never judgemental or medical. Weekday vs weekend sentence: "Weekends: 4 h 12 m a day, weekdays: 3 h 05 m a day (+36 %)". When a rule's minimum data is missing, that card is simply absent.
- Enter: `insightEnter`. **Loading:** two skeleton cards. **Error:** section omitted (insights are optional; no error chrome).

### 18.4 Weekly report entry card (Feature 5)
- Visible from Sunday 18:00 until the next Saturday end, when the latest week has data. Glass, radius 28, `summarize` icon, `report_entry_title` "Your week is ready", `label` "Mon 1 – Sun 7 Dec · avg 3 h 12 m a day", chevron. Tap opens the report with the container shared transition (17.2).

### 18.5 Trends
- After the unlock chart: insights section (18.3). Under the summary row, a **day selector strip** (56 dp, 7 chips of 40 dp, newest at the right, weekday initial over date number, selection pill `dayChipSelect`) lets the user pick a day for the per-app list; selecting a day shows a compact top-apps card for that day (same card, 3 rows) with `apps_see_all`.
  The strip is hidden in the 30-day range (`apps` screen has the full day strip). Days with no data are shown as outlined chips and are still selectable (empty state).

## 19. Apps screens (Feature 1)

### 19.1 Apps screen (`apps/{epochDay}`)
Back arrow (`arrow_back`, 48 dp) + `apps_title`. **Day strip** (56 dp, last 14 days scrollable, selected day centred by `animateScrollToItem`, pill spring) with the date in `label` below. **Totals card** (glass radius 32, padding 24): total screen time of the apps (`display`), "n apps · k unlocks attributed" (`label`).
Then all apps as rows (same row as 18.2 plus a 3-digit rank in `label` `inkTertiary`), `LazyColumn` key = `packageName`, at most 100 shown; the rest summarised in one `label` row "and 12 more under 1 minute". Only visible rows request icons.
States: loading (5 skeleton rows), empty (day has no app data: `apps` 56 dp + `apps_empty_day`), permission missing (banner + dimmed stored rows), error card with retry.

### 19.2 App detail (`app/{packageName}/{epochDay}`)
Header: shared icon 56 dp (not a card) + name (`headline`) + package name (`label`, `inkTertiary`, selectable). **Trend card** (glass, radius 28): title `apps_trend_title` "Last 7 days", bar chart 160 dp (7 bars, 10 dp gaps, weekday initials, bars `appBarFill`, the selected day's bar highlighted and the others at α 0.45, scrub tooltip "Tue · 1 h 12 m", average dashed line with trailing label). Chart summary for TalkBack (`apps_trend_summary`).
**Stats row:** two glass tiles (radius 20): "Average a day" and "Opened after unlock" (total count over the 7 days, `label` "times it was the first app after an unlock"). Missing days draw a 2 dp ghost dot and are excluded from the average (say so in a `label` footnote when any day is missing).
States: loading skeleton bars; empty (no use in 7 days) `hourglass_empty` + `apps_trend_empty`; uninstalled app: the card still shows stored history and a `label` "This app is no longer installed".

## 20. Goals (Feature 2) and notification design

### 20.1 Goals screen (`goals`; from the Today goals card, Settings → "Goals and reminders", and `DEST_GOALS`)
Header `goals_title`, `body` `goals_intro` ("Off by default. Goals only measure; they never block apps."). Two glass cards:
1. **Screen time**: row with `timer` icon, title, a switch (default off). When on: a stepper row: `remove` / value (`statValue`, e.g. "2 h 30 m") / `add` buttons (48 dp, `stepper` press spring, long press auto-repeats every 120 ms) with steps of 15 min between 15 min and 16 h, plus a slider under it with a 4 dp track and a 24 dp thumb (spring-less, drag). Detents give the stepper haptic.
2. **Unlocks**: same pattern, `lock_open`, steps of 5 between 5 and 500.
3. **Reminders card** (only when a goal is on): "One calm notification when a goal is passed, at most once a day per goal" (`goals_notify_explain`); there is no separate sound or vibration option because the channel is silent; the status line shows one of: "Notifications on", `notifications_off` "Notifications are blocked" + text button `notifications_open_settings` (system app notification settings), or a primary button `notifications_allow` which asks for permission in context (explainer first, no repeat after denial).
Switch → on reveals its controls with a **fixed-height** swap (both states laid out once in a `Box` sized to the larger one; opacity/translation crossfade, 250 ms) so nothing resizes per frame.
States: loading (cards skeleton, ~100 ms from DataStore), error (retry card), saving (settings write is a suspend call; controls stay interactive, the switch shows the optimistic value).

### 20.2 Notification copy and layout (system-rendered; Clarity controls text, icon, channel)
All notifications: channel importance LOW (no sound, no vibration, no heads-up, no badge), `VISIBILITY_PRIVATE` with a public version showing only "Clarity", small icon `ic_donut_large` (white vector), accent colour `#4328C8` (light) / `#A090FF` (dark), one title + one body line, no action buttons, `setAutoCancel(true)`, `setOnlyAlertOnce(true)`, timeout 6 h (goals) / 2 h (wind-down). Never in all caps, never an exclamation mark.

| Kind | Title | Body |
|---|---|---|
| Screen time goal passed | "A small check-in" | "You've reached your 2 h screen time goal for today. 2 h 03 m so far." |
| Unlock goal passed | "A small check-in" | "That's 60 unlocks today, your goal. No need to do anything." |
| Wind-down reminder | "Wind-down time" | "Your bedtime is at 23:00. A good moment to put the phone down." |
| Weekly report | "Your week in review" | "Average 3 h 12 m a day, 8% less than the week before. Tap to see it." |

Tapping opens Clarity on Today, Goals, Sleep or the Weekly report (`AppLinks`). Exact-once: ledger claim per (kind, day); nothing is posted if the permission is missing.

## 21. Sleep additions (Features 3 and 4)

Sleep order becomes: header → hero card → actions row → **after-bedtime card** → **wind-down card** → **sleep insights section** → previous nights. Hero and previous nights are unchanged.

### 21.1 After-bedtime card (`AfterBedtimeCard`, Feature 3)
Glass, radius 28, padding 20. Title `nightlight` 20 dp + `wind_down_after_title` "Phone after bedtime". Last night: two figures side by side (`statValue`): minutes (e.g. "18 min") and unlocks ("3 unlocks"), `label` under each. Under them the explanation (`label`, `inkSecondary`): "Between 23:00 and 06:45 your screen was on for 18 minutes and you unlocked it 3 times." `wind_down_after_explain`.
**Recent nights**: 7 compact rows (date, minutes, unlocks, 6 dp bar proportional to the largest, `sleep` colour). A bar of zero shows `check_circle`-free text "none" (no celebration icon). Tap a row selects that night's figures (spring crossfade).
States: **loading** two shimmer figures; **off** (wind-down disabled) one `body` line `wind_down_after_off` + text button `wind_down_turn_on`; **empty** (no nights yet) `bedtime` 48 dp + `wind_down_after_empty`; **no sleep window** (estimator found none and no correction) the card uses bedtime + 8 h and says so in the explanation; **permission missing**: banner above; stored figures dimmed.

### 21.2 Wind-down card (`WindDownSettingsCard`)
Glass, radius 28. Header row `bedtime` + `wind_down_title` + switch (default off; `TOGGLE_*` haptics). On: two time rows (min 56 dp): "Bedtime" → value chip "23:00", "Reminder" → "22:30" (`alarm` icon; derived value, tap opens the lead-time chooser with 15/30/45/60/90 min as a segmented list; the chip shows the resulting clock time). Tapping the bedtime chip opens a glass time-picker dialog (Material 3 `TimePicker`, `dialog` enter spring, `CONFIRM` on save).
Notifications row: status as in 20.1 (on / blocked + settings link / allow button). Same enable-flow rule: the permission is requested in context on enabling, not before.
States: off (single row), on, blocked notifications, loading (skeleton ~100 ms), error (toast `error_generic` and the switch snaps back).

### 21.3 Sleep insights section (`SleepInsightsSection`, Feature 4)
Header `event_repeat` 20 dp + `sleep_insights_title`. Three glass cards (radius 28, padding 20) and the chart:
1. **Consistency card:** range chip (7 / 30 days, segmented 40 dp, `rangeSwitch` haptic) + gauge 96 dp (sweep `consistencyGauge`; score 0–100 in `title` in the centre, level word under it in `label`, colour by level). Beside it: "Bedtime varies by ±38 min, wake time by ±22 min" (`body`) and the explanation `label` "Based on 6 nights". With fewer than 3 nights the gauge is a plain track and `sleep_consistency_need_more` ("Needs 3 nights with sleep data") shows.
2. **Sleep debt card:** big figure `display` "2 h 10 m" (or "None"), the sentence "below your 8 h target over the last 7 days" and `sleep_debt_explain` `label`: "Slept 51 h 50 m over 7 nights; target 56 h." Under it a stepper "Target 8 h" (`remove`/`add`, 15 min steps, 5–12 h; value written immediately). A surplus reads "0 h — you're ahead by 1 h 15 m" in `good`. Never a red or "you must" wording.
3. **Regularity chart card** (22.1).
Nights without data are skipped (not zero). State rules: loading skeleton gauge + two bars; empty (no nights) `bedtime` 48 dp + `sleep_insights_empty`; error → section omitted with `error_generic` row + retry.

### 21.4 Explaining numbers (all features)
A claim line (what it means) is always followed by an `inkSecondary` `label` line with the counts that produced it and the period ("Based on …"). Where a calculation has a threshold (≥ 3 nights, ≥ 7 days, ≥ 20 unlocks) the card says what is still missing instead of hiding silently.

## 22. Charts (additions to 11)

### 22.1 Regularity chart (`RegularityChart`)
One `Canvas`, 200 dp high, up to 30 nights (7 or 30 following the chip). Two stacked **lanes** inside the card (no dual axis confusion): top lane **Bedtime** (axis from 18:00 → 06:00 — offset from 18:00, ticks every 2 h), bottom lane **Wake time** (04:00 → 14:00), each 84 dp with a 16 dp gap; lane titles `label`.
Each lane: nights on the x axis (7: 10 dp gaps, weekday initials; 30: x labels every 7th, as 11.2), dots (bedtime filled circle 6 dp `sleep`, wake diamond 7 dp `accentSecondary`) joined by a 2 dp polyline (α 0.5) and a background band (`accentVivid` α 0.10) for the median ± 30 min. Corrected nights get a 2 dp ring around the dot (surface colour inner stroke), described in the legend.
Reveal: polyline trim + dots scale in with `regularityReveal`. Touch/drag scrubs the nearest night: both lanes highlight that night, tooltip `sleep_regularity_tooltip` "Tue 2 Dec · bed 23:40 · up 06:45". TalkBack: summary sentence + the list of nights as custom actions. Empty: lanes show hairline guides and `sleep_insights_empty`. Missing nights: gap in the line (no interpolation), a 2 dp ghost dot on the baseline.

### 22.2 App trend bars
As 11.2 week mode, one series `appBarFill`, 160 dp. Unit label adapts: minutes below 2 h, else hours with 1 decimal.

### 22.3 Weekly report mini charts
7-bar screen-time sparkline (56 dp, no axes, best day in `good` ring, worst day in `accent` ring, today absent) used in the report hero; same drawing code as 11.2 with an `isCompact` flag.

## 23. Weekly report screen (Feature 5, `weekly_report/{weekEndEpochDay}`)

Header: back arrow, `report_title`, and a **week switch** row: `chevron_left` / "Mon 1 – Sun 7 Dec" (`title`, centre) / `chevron_right` (48 dp targets; next disabled and 38 % alpha at the latest week; previous disabled at the oldest week with data). Switching animates content with `reportWeekSwitch`.
Content, in order (cards enter staggered with `reportCardEnter`):

1. **Hero card** (glass 32, padding 24): `report_avg_label` "Average a day", `display` "3 h 12 m", change chip "−8 % vs the week before" (`trending_down` 16 dp `good`; "+12 %" `trending_up` `warning`; omitted when no previous week), then the 7-bar sparkline (22.3) with weekday initials, and `label` "Total 22 h 24 m over 7 days".
2. **Metric tiles** (2 × 1 glass tiles, radius 20): "Unlocks a day" (`lock_open`, `statValue`, change chip) and "Total unlocks".
3. **Calmest and busiest day** (glass 28): two rows with date, weekday, time, unlocks; "Calmest day" has `good` check-free label, "Busiest day" `accent`. Hidden with fewer than 2 days with data.
4. **Sleep card** (glass 28, `bedtime`): "Average sleep 7 h 05 m", `label` "over 6 nights"; shows `sleep_no_data` when none.
5. **Goal streaks card** (only when a goal is active): per goal "Screen time: 4 days in a row (best 9)"; `event_available`; calm wording when 0 ("Starts again tomorrow").
6. **Footer** `label`: "Days without data are not counted."

States: **loading** skeleton hero + two tiles; **empty week** (no data) `hourglass_empty` 56 dp + `report_empty`; **partial week** (< 7 days with data) hero shows `label` "Based on 4 of 7 days"; **permission missing** banner + stored data; **error** card + retry.
Opened from the notification: cold start goes through the lock screen first (10.7), then straight to this screen without a back stack stub beyond Today.

## 24. Backup and restore screen (Feature 8, `backup`; entry in Settings → Data)

Header `backup_title`, `body` `backup_intro` ("A single encrypted file you keep. Nothing leaves your phone unless you move the file."). Two glass cards and a note:

1. **Export card** (`upload_file`): title `backup_export`, `label` "All history: days, sessions, sleep, app usage"; filled button `backup_export_action` (56 dp pill). Flow (each step is a glass dialog radius 32, content swap `backupStepSwap`): ① system **file picker** (`CreateDocument`, suggested name `clarity-backup-YYYY-MM-DD.clrb`) → ② **password dialog**: two fields (56 dp, `password` leading icon, `visibility` toggle 48 dp, password never shown by default), `label` "At least 12 characters. If you forget it, the file cannot be opened — there is no recovery." (`backup_password_rule`), live match check ("Passwords match" `good` / "Passwords differ" `error`), primary button disabled until valid → ③ **progress** (non-dismissable, indeterminate draw-only bar, `backup_working` "Encrypting…", a few seconds due to the 600 000-iteration key derivation) → ④ **done** toast `backup_export_done` + `CONFIRM` and `label` with file size and day count.
2. **Restore card** (`settings_backup_restore`): title `backup_restore`, `label` "Replaces the history on this phone with the file's". Flow: ① file picker (`OpenDocument`) → ② password dialog (single field) → ③ progress "Checking the file…" (`inspect`, nothing is changed yet) → ④ **confirmation dialog** with the facts: "Backup from 2 Dec 2026 · 74 days · 6 Oct – 2 Dec", `backup_restore_confirm_warning` "This replaces all history on this phone. Your settings stay." (title colour `ink`, **not** red; the confirm button label "Replace my data" is `accent` filled; `LONG_PRESS` on press) and `action_cancel` as the default focus → ⑤ progress "Restoring…" (non-dismissable) → ⑥ toast `backup_restore_done` + `CONFIRM`, Today refreshes.
3. **Privacy note** (`shield_lock`, `body`): "AES-256 encryption with a key made from your password. No cloud, no account."

Errors (dialog stays open, `error` text in the field's supporting line, `REJECT`): wrong password or damaged file — one message `backup_error_wrong_or_corrupt` ("Wrong password, or the file is damaged"; intentionally indistinguishable), not a Clarity backup `backup_error_not_backup`, newer version `backup_error_newer_version` ("Made by a newer version of Clarity"), file too large, read/write failure `backup_error_io`. After a failed restore: "Your data was not changed." (`backup_restore_untouched`). Attempts are never limited or logged; the password lives only in a `CharArray` and is cleared when the dialog leaves composition; `FLAG_SECURE` is already on.
States: **idle**, **working** (buttons disabled, 24 dp progress in the card), **permission/picker cancelled** (user backs out — no message), **empty database** (export disabled with `backup_nothing_to_export`).
Accessibility: fields have labels, show/hide toggles announce state, progress announces "Encrypting" via `liveRegion`.

## 25. Settings additions

New rows (same 64 dp row, divider inset 56 dp), added to the existing groups without reordering existing rows:

| Group | Row |
|---|---|
| Wellbeing (new first-after-Security group) | `flag` Goals and reminders → `goals` · `bedtime` Bedtime wind-down (value "Off" / "23:00") → Sleep wind-down card · `summarize` Weekly report switch (default on; subtitle "Sunday 18:00") and "Open latest report" row · `hourglass_bottom` Sleep target value chip (8 h) |
| Data | `upload_file` Backup and restore → `backup` (above export CSV) |

If notification permission is denied while a notifying feature is on, a `label` `warning` line "Notifications are off for Clarity" + text button to system notification settings appears under the group (shown once, no re-prompting). Delete all data warning text additionally lists the new data: "history, app usage, goal and bedtime records (settings stay)". 

## 26. Quick Settings tile (Feature 7)

System-rendered, so Clarity controls only icon, label and subtitle. Icon `ic_tile_donut` (24 dp monochrome vector of `donut_large`; the system tints it). Label "Clarity". Subtitle `tile_subtitle`: "2h 14m · 38 unlocks" (tabular and short so it fits one line on narrow tiles; `duration_short` formatting, never wraps).

| State | Tile |
|---|---|
| Active | `STATE_ACTIVE`, subtitle as above, updated by `onStartListening` and after each sync |
| Usage Access missing | `STATE_INACTIVE`, subtitle `tile_needs_access` ("Allow access"); tap opens Clarity's onboarding |
| Before first data | label only (no subtitle), `STATE_ACTIVE`; never a spinner |
| App lock on | same totals as the widgets; tapping opens Clarity, which asks to unlock |

Tap → `startActivityAndCollapse` → `MainActivity` (Today). Added through the system's tile editor by the user; Clarity never prompts to add it automatically.

## 27. Widgets with goals (frosted, non-blurred; 13 unchanged)

The treatment (13.1) and both sizes are unchanged. Goals add content only when at least one goal is active; with both goals off the widgets are pixel-identical to v1.0. Widgets cannot animate; the fill is drawn at the last synced fraction.
**Goal bar:** 6 dp high, radius 3 dp, a `Row` of two weighted `Box`es (fill weight = fraction × 100 clamped to 1..100, track = remainder; track `ink` α 0.10; fill `accentVivid`, or the calm `accentSecondary` once exceeded; widget contrast: 5.2 / 3.1 light and 5.6 / 8.6 dark, section 16.1).

### 27.1 Small — 2 × 2 (110 × 110 dp minimum, unchanged size)
With a goal active (the goal with the highest fraction is shown; ties prefer screen time):
1. Row: `smartphone` 16 dp `accent` · `widget_screen_time` (12 sp, secondary) · spacer · **"42%"** (12 sp, 600, primary; `accent` when exceeded).
2. Screen time value (24 sp, 600; 20 sp from 10 h).
3. **Goal bar replaces the hairline divider** (6 dp).
4. Row: `lock_open` 16 dp + `widget_unlocks` (12 sp).
5. Unlock count (24 sp, 600).
Content description adds "42 percent of your screen time goal" (or "unlock goal"). When the displayed goal is the unlock goal the percent and bar still sit on row 1/3 and say so in the description. Exceeded: bar full, calm fill, the percent shows "100%+" no larger than 12 sp.

| State | Content |
|---|---|
| Loading | Default Glance loading layout, frosted background |
| Goals off | exact v1.0 layout |
| Empty today (goal active) | "0 min", "0", bar empty, "0%" |
| Permission missing | v1.0 permission layout (no goal content) |
| Stale | last snapshot including its goal fractions |

### 27.2 Medium — 4 × 2 (250 × 110 dp minimum, unchanged size)
Right half unchanged (last night). Left half with goals active:
1. Row `smartphone` + `widget_screen_time` + trailing percent of the screen-time goal (12 sp) when that goal is active.
2. Screen time (24 sp).
3. 6 dp screen-time goal bar replaces the divider (only if that goal is active; otherwise the hairline).
4. Row `lock_open` + `widget_unlocks` + trailing percent of the unlock goal (only if active).
5. Unlock count (24 sp) with a 4 dp unlock goal bar under it when that goal is active (the height of this bar is taken from the item spacing; vertical arrangement stays space-between, nothing exceeds 110 dp).
Content description: "Screen time 3 hours 12 minutes, 80 percent of your goal. 47 unlocks, 78 percent of your goal. Last night you slept 7 hours 5 minutes, 23:40 to 06:45."
States as in 13.3, plus: one goal active → only that bar appears; permission missing → whole-widget layout of 13.3 unchanged.

## 28. New strings the frontend must add (`strings.xml`, owned by architecture/frontend)

Names the design relies on, besides those already contracted in `docs/ARCHITECTURE.md`:
`goals_card_title`, `goals_title`, `goals_intro`, `goals_notify_explain`, `notifications_allow`, `notifications_open_settings`, `notifications_off_inline`,
`apps_title`, `apps_top_title`, `apps_see_all`, `apps_first_after_unlock`, `apps_uninstalled`, `apps_empty`, `apps_empty_day`, `apps_trend_title`, `apps_trend_empty`, `apps_trend_summary`,
`insights_title`, `insights_needs_data`, `insights_show_details`, `report_entry_title`, `report_title`, `report_avg_label`, `report_empty`, `report_partial`,
`wind_down_title`, `wind_down_after_title`, `wind_down_after_explain`, `wind_down_after_empty`, `wind_down_turn_on`, `sleep_insights_title`, `sleep_insights_empty`, `sleep_target_title`,
`backup_title`, `backup_intro`, `backup_export`, `backup_export_action`, `backup_restore`, `backup_password_rule`, `backup_working`, `backup_export_done`, `backup_restore_done`, `backup_restore_untouched`,
`backup_error_wrong_or_corrupt`, `backup_error_not_backup`, `backup_error_newer_version`, `backup_error_io`, `backup_nothing_to_export`, `tile_subtitle`, `tile_needs_access`.
Notification texts follow the table in 20.2. All strings are plain sentences, no exclamation marks; every number is passed as a placeholder (plurals via `plurals`, e.g. unlocks, nights, days).

## 29. Accessibility and performance checklist (v1.1)

- Every new tap target ≥ 48 dp; steppers expose `Role.Button` with "Increase screen time goal, now 2 h 30 m" and a `progressSemantics` slider for the slider; switches expose `Role.Switch`; day chips `Role.Tab` with selected state.
- Charts have a summary sentence and per-item custom actions (app trend, regularity chart, report sparkline). Goal bars expose `progressBarRangeInfo`, text "1 h 20 m of 2 h" (not just a bar).
- Never rely on colour: levels have words, series differ by shape, over-goal has the sentence "10 min over".
- App icons are decorative (`apps_a11y_icon` only in the detail header); the row text names the app.
- Font scale 1.3×: rows grow (names wrap to 2 lines, icon stays 40 dp); dialogs scroll; gauge text stays inside the 96 dp circle (`maxLines = 1`, level word below the gauge).
- Reduced motion (8.5) disables all v1.1 staggers, trims, sweeps and the week-switch slide.
- Performance: ≤ 4 blurred surfaces visible (bar + 3); lists key by `packageName`/date; icon bitmaps are 40 dp × density, cached (about 4 MB LRU), decoded on `Dispatchers.IO`; backup key derivation and codec on `Dispatchers.Default`;
  insights/consistency/report computations are in repositories, never in composition; Canvas objects (`Path`, `Brush`, text layouts) are cached by data+size; no shared element uses `sharedBounds`; none of the new transitions measure per frame.

## 30. v1.1 implementation map

| Spec | Code |
|---|---|
| Springs, durations, haptic helpers (17) | `ClarityMotion.kt`, `Haptics.kt` (extend; names `goalFill`, `appBarGrow`, `listItemEnter`, `dayChipSelect`, `stepper`, `consistencyGauge`, `regularityReveal`, `reportCardEnter`, `reportWeekSwitch`, `insightEnter`, `backupStepSwap`) |
| Goals card, goal bar, stepper (18.1, 20) | `GoalsCard`, `GoalBar`, `GoalStepper` in `ui/components`; `GoalsScreen` |
| Top apps, rows, icons (18.2, 19) | `TopAppsCard`, `AppRow`, `AppIcon`, `AppsScreen`, `AppDetailScreen`, `AppTrendChart` |
| Insights (18.3) | `InsightsSection`, `InsightCard` |
| After-bedtime, wind-down, sleep insights (21) | `AfterBedtimeCard`, `WindDownSettingsCard`, `SleepInsightsSection`, `ConsistencyGauge`, `RegularityChart` |
| Weekly report (23) | `WeeklyReportScreen`, `WeekSwitch`, `Sparkline` |
| Backup (24) | `BackupScreen`, `BackupPasswordDialog`, `BackupProgressDialog`, `RestoreConfirmDialog` |
| Tile (26) | `tile/ClarityTileService`, `res/drawable/ic_tile_donut.xml` |
| Widgets with goals (27) | `widget/WidgetContent.kt` (+ `ic_widget_flag` only if a flag icon is used on the widget) |
| Contrast regression test | extend the `ui/theme` test with the pairs in 16.1 |

Verification note: the contrast ratios in this part were computed by hand using the formula in 2.3; no script could be run in the design session, so the regression test in the table above is the authoritative check.
