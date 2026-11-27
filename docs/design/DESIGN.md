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
