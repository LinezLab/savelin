# Savelin glass recipe (Wave 1)

Text-only reference. No screenshots, no image assets, no picture descriptions are embedded in this
document or in the code comments that accompany it.

Scope of Wave 1: record the exact toast surface as an immutable recipe, expose a shared resolver and
modifier, route the toast through it with zero visual change, and add pure JVM tests. Wave 1 does not
change the theme, navigation, screens, or the appearance of any control. No tag and no release are
created; release follows after all waves.

All tints are neutral: pure white or pure black at low alpha. Theme primary, secondary, tertiary and
surface colours, and any pink, purple or blue fill, are never used as a glass tint.

## 1. Exact toast recipe (`bcf12ed`)

Two toast paths share one mechanism, `Modifier.glass` in `core-ui-glass/src/main/java/com/pinfold/app/ui/glass/Surfaces.kt:44-101`.

| Path | Chain | `glass()` branch |
| --- | --- | --- |
| Live toast | `Overlays.kt:524-569` -> `.homeToastGlass(luminance)` at `:558` -> `HomeToastGlass.kt:11-26` | `Surfaces.kt:61-69` (recorder) |
| Fixed toast (nav, rail, menus, detail buttons, card chips, back-to-top) | `.toastGlass()` -> `HomeToastGlass.kt:35-43` | `Surfaces.kt:71-78` (fixed reading) |

Backdrop and layer:

* Source is `LocalBackdrop.current` (`Surfaces.kt:56`), whose default is `emptyBackdrop()` (`Backdrops.kt:54`).
* Live toast calls `rememberGlassLuminance(enabled = true)` (`Overlays.kt:535`), forcing the recorder on
  regardless of the Adaptive setting. The recorder draws the backdrop a second time downscaled
  (`AdaptiveGlass.kt:64-81`): `DOWN = 8`, `SAMPLES = 6`, `SAMPLE_INTERVAL_MS = 220`
  (`AdaptiveGlass.kt:138-142`). Hysteresis is `0.44` dark / `0.56` light, with a `220 ms` glide
  (`AdaptiveGlass.kt:115-132`, `AdaptiveInk.kt:170-175`).
* Fixed toast uses no recorder and `luminanceValue = toastLuminance`, which is `0.14f` in the dark theme
  and `0.86f` in the light theme (`HomeToastGlass.kt:29,42`).
* `shadow = null` is explicit (`Surfaces.kt:64,74`) and `innerShadow` defaults to null
  (`backdrop/.../DrawBackdropModifier.kt:98`). The vendor defaults of 24 dp black washes are never drawn.

Effects and numbers:

* Shape: `Capsule` (`HomeToastGlass.kt:12`), which is kyant `Capsule(RoundedCornerStyle.Circular)`
  (`Shapes.kt:11`): circular corners, no continuous path mask. Callers may override it, for example
  `RoundedRectangle(24.dp)` (`GlassMenuOverlay.kt:79`).
* Blur: designed `12.dp` (`HomeToastGlass.kt:21,39`), applied as
  `blur(12.dp * style.blur * luminanceFactor)` (`AdaptiveGlass.kt:198`); the factor is
  `lerp(1, 1.5, l)` for light and `lerp(1, 0.6, -l)` for dark with `l = signed(luminance)`.
* Colour: the adaptive path uses `colorControls`, never `vibrancy()` (`AdaptiveGlass.kt:193-197`):
  brightness `lerp(0.08, 0.42, l)` or `lerp(0.08, -0.2, -l)` plus `style.brightness`; contrast
  `lerp(1, 0.25, l)` for light and `1` for dark; saturation `style.saturation`. The non-adaptive
  stack uses `vibrancy()` (`Style.kt:190`), not the toast.
* Lens: designed height `12.dp`, amount `24.dp` (`HomeToastGlass.kt:22-23,40-41`), applied as
  `lens(12.dp * style.refractionHeight, 24.dp * style.refractionAmount, depthEffect = style.depthEffect,
  chromaticAberration = style.chromaticAberration)` (`AdaptiveGlass.kt:199-204`). The engine is API 33+
  only (`backdrop/.../effects/Lens.kt:27`); the amount is passed negated to the shader (`:54`), and only
  `RoundedRectangularShape` / `CornerBasedShape` are supported (`:67-104`).
* Tint: `adaptiveWash` is `White` at `lerp(0.10, 0.30, l)` over light and `Black` at
  `lerp(0.10, 0.34, -l)` over dark (`AdaptiveGlass.kt:215-218`), then `glassTint(style)` scales the alpha
  by `style.tint` (`Style.kt:202-203`). The live path calls `surfaceWash()` (`Surfaces.kt:59,68`), the
  fixed path calls `glassTint(style)` directly (`Surfaces.kt:77`).
* Rim: `glassHighlight(style)` (`Surfaces.kt:66,76`; `Style.kt:206-207`). Vendor `Highlight.Default` is
  width `0.5 dp`, blur radius `0.25 dp`, alpha `style.highlight`
  (`backdrop/.../highlight/Highlight.kt:16-26`); its style is white at `0.5`, `BlendMode.Plus`, 45 degrees,
  falloff `1` (`HighlightStyle.kt:55-60`), with an AGSL shader on API 33+ and a paint fallback below.
* Depth effect and chromatic aberration are the booleans of `GlassStyle`
  (`Style.kt:26-27`). The first-launch preset is Crystal (`Style.kt:143-149`), whose effective toast lens
  is `18 dp / 38.4 dp` (`Style.kt:50`).
* Content: `widthIn(max = 520.dp)`; padding `start = 20`, `end = 6` with an action and `20` without,
  `top = bottom = 6` (`Overlays.kt:557-559`). Text is `ClearType.Label`, `maxLines = 3`, with `8 dp`
  vertical padding (`:562`); the action has a `10 dp` spacer (`:564`) and is
  `GlassPill(height = 38.dp, horizontalPadding = 14.dp)` (`:565`).
* Ink: `adaptiveInk(luminance, c.ink)` (`Overlays.kt:536`) resolves to `InkOnLight = #15171C`
  (`AdaptiveInk.kt:246`) or white, animated over `220 ms` (`AdaptiveInk.kt:170-175`). The action pill
  uses the fixed `toastInk(toastLuminance)` (`Buttons.kt:281,324`; `HomeToastGlass.kt:32`).
* Motion: enter on `IosMotion.Menu` (`Overlays.kt:534`), a spring with damping `0.7`, stiffness `360` and
  threshold `0.0005` (`Motion.kt:343-348,355-356,370`). `floatingLayer` writes
  `translationY = (1 - p) * 24.dp.toPx() + dragY` and `alpha = p` (`Overlays.kt:550-556`); dragging
  dismisses above `80 px` (`:541-548`).
* Settings: only `GlassSettings.style` is read (`Surfaces.kt:57`). The toast does not read
  `ComponentGlass.resolve(SNACKBARS_TOOLTIPS)`, `ComponentGlassStyle.intensity`, `specular`, `noise`,
  `cornerRadius`, `opacity` or `contentColor` (`ComponentGlass.kt:39-64`), nor any Global/Custom mode.

## 2. Every difference against current buttons and chips

| Cause | Evidence at `bcf12ed` | Effect |
| --- | --- | --- |
| Circles break the lens | `Lens.kt:67-104` supports only `RoundedRectangularShape` / `CornerBasedShape`, otherwise throws (`:100-104`). `GlassCircle` passes foundation `CircleShape` (`Buttons.kt:49,430`), as do card play/status chips (`HomeScreen.kt:367,376` -> `SavelinGlass.kt:180`). `LayerRecorder.kt:24-33` catches `Throwable`, so the failure is silent. | Highest-probability cause for round controls. |
| Hard-coded pill geometry | `SavelinGlass.modifierFor` fixes `blur = 12.dp`, `lensHeight = 12.dp`, `lensAmount = 24.dp` for CHIPS, NAVIGATION, BUTTONS and SNACKBARS with `scaleByStyle = false` (`SavelinGlass.kt:132-143`). `MenuCard` reads only the blur slider (`Overlays.kt:351`). `GlassCircle` forces `blur = 2.dp` (`Buttons.kt:430`). The fine-tune UI omits `refractionHeight`, depth, chromatic and brightness (`GlassMotionScreen.kt:107-111`). | Presets and sliders are partly ignored. |
| Candy fills over the lens | Candy buttons paint `White@0.42` plus tint at `0.8` (`Buttons.kt:168-170`); the neutral `clear.glass` wash is `White@0.26` light and `#C9D2FF@0.11` dark (`theme/Theme.kt:71,96`), drawn over the refraction (`Buttons.kt:174`); adaptive wash adds another `0.10-0.34` (`AdaptiveGlass.kt:217`). | Refraction is hidden under wash. |
| Heavy menu frost | `MenuCard` uses `c.frost` at `0.82` light / `0.90` dark (`Overlays.kt:350`; `Theme.kt:73,98`). | Almost opaque compared with the toast's adaptive wash. |
| Wrong backdrop source | Screens receive `LocalBackdrop = wall` (`Backdrops.kt:375-377`), so detail buttons (`App.kt:329-348` -> `DetailScreen.kt:631,767`) and in-screen toasts (`App.kt:376-404`) refract only the flat wallpaper; `DetailScreen` paints its floor in that same layer (`:284`). Chrome controls correctly receive `wall + screens` (`Backdrops.kt:369-382`); card chips sit above an opaque `GlassHost` (`HomeScreen.kt:316-330`; `Surfaces.kt:140-148`). | Controls read a dead, flat backdrop. |
| Silent capability ladder | All effects are gated at API 31 (`DrawBackdropModifier.kt:416-422`); blur and colour return early below 31 (`Blur.kt:20`, `ColorFilter.kt:21`), lens below 33 (`Lens.kt:27`), AGSL rim below 33 (`HighlightStyle.kt:81-95`). minSdk is 29 (`app/build.gradle.kts:20`). No engine is reported. | 29-30 wash + rim; 31-32 colour + blur, no lens; 33+ full. |
| Dead resolver | `LocalComponentGlass` / `ProvideComponentGlass` have no consumers (`ComponentGlass.kt:239-244`). `chipEffect` is mirrored (`App.kt:145-147`) and stored (`ComponentGlass.kt:126,143-147`) but never read by a component; `modifierFor` is unreachable from card chips. | Component settings have no visual effect. |
| Toast vs control divergence | `glassControl` boosts the rim by `(1 + 0.8 * p)` (`Buttons.kt:156-158`), drops `surface`, `fill`, `tintAt` and `adaptWash` in its toast branch (`:160-178`), and uses fixed ink (`Buttons.kt:281,324`) instead of the recorder. `flatWash` returns early at `:120-135`. | Controls do not match the toast even when they share its numbers. |
| Lens height | Toast and resting controls are both `12 dp` (`HomeToastGlass.kt:22`; `Buttons.kt:149`) against a `40 dp` chip (`Buttons.kt:308`) and a `60 dp` nav pill (`FloatingPillNav.kt:76`). | Not the primary cause; at Crystal the `38.4 dp` amount is larger than a chip's height. |

## 3. Planned shared API (implemented in Wave 1)

`core-ui-glass/src/main/java/com/pinfold/app/ui/glass/GlassRecipe.kt`:

* `@Immutable enum class GlassEngine { FULL_33, BLUR_31, FLAT_29, OPAQUE }`
* `@Immutable enum class Reading { RECORDER, FIXED_TOAST, THEME, NONE }`
* `@Immutable enum class SurfaceKind { LENS_GLASS, TINT_RIM_ONLY, OPAQUE_NEUTRAL }`
* `@Immutable data class GlassRecipe(shape, kind, engine, blur, refractionHeight, refractionAmount,
  wash, highlight, reading, luminanceValue, ink, pressBoost, depthEffect, chromaticAberration,
  brightness, contrast, saturation, tint)`
* `object GlassRecipeNumbers` holds the designed toast numbers and recorder constants.
* `fun glassEngineFor(sdkInt, opaque, solid): GlassEngine` and the pure
  `fun resolveGlassRecipe(preset, component, shape, engine, reading, componentStyle, luminanceValue,
  wash, ink, pressBoost, chipEffect, opaque): GlassRecipe`. No Android or Compose runtime is used by
  the pure part, so it can be tested directly on the JVM.
* `@Composable fun rememberToastRecipe(luminance)` and `GlassRecipes.toast(luminance)` /
  `GlassRecipes.toastFixed(shape)` / `GlassRecipes.forComponent(...)`.
* `@Composable fun Modifier.glassSurface(recipe, luminance = null)`: `LENS_GLASS` delegates to the
  existing `glass()` recorder / fixed-reading overloads with `scaleByStyle = false` because the recipe
  already carries the preset multipliers; `TINT_RIM_ONLY` delegates to `Modifier.wash`;
  `OPAQUE_NEUTRAL` paints a neutral solid fill. The modifier is draw-only and consumes no pointers.

`homeToastGlass` and `toastGlass` remain as thin delegates, so every existing call site keeps compiling.
The live toast in `Overlays.kt` now builds the recipe and applies `glassSurface`; its padding, text,
action, motion and ink path are unchanged. The recorder instance is passed through to `glassSurface`
so the same reading drives both the effects and the ink.

## 4. File-by-file differences and later waves

| File | Wave 1 | Later wave |
| --- | --- | --- |
| `docs/GLASS-RECIPE.md` | Added (this text-only record). | Keep numbers in sync with the resolver. |
| `core-ui-glass/.../GlassRecipe.kt` | Added: enums, recipe, pure resolver, composable recipes, modifier. | Extend `forComponent` as groups are adopted. |
| `core-ui-glass/.../HomeToastGlass.kt` | Reduced to delegates over the recipe. | Remove after all call sites migrate. |
| `core-ui-glass/.../Overlays.kt` | `GlassToast` uses `GlassRecipes.toast` and `glassSurface`; public signature unchanged. | `MenuCard` may adopt a resolved group recipe. |
| `core-ui-glass/.../ComponentGlass.kt` | Added an internal test seed for mode/custom values; no behaviour change. | Wire `LocalComponentGlass`, `chipEffect`, specular and opacity into consumers. |
| `core-ui-glass/src/test/.../GlassRecipeResolutionTest.kt` | Added pure JUnit4 coverage of numbers, presets, modes, chip effect, ladder and opaque forcing. | Extend per migrated component. |
| `core-ui-glass/.../Buttons.kt` | Untouched; candy fill, circle lens failure and press rim boost remain. | Migrate controls to `glassSurface` and replace circles with supported shapes. |
| `core-ui-glass/.../SavelinGlass.kt` | Untouched; `modifierFor` hard-coded pill values remain. | Route `modifierFor` through the pure resolver. |
| `app/.../ui/App.kt`, `ui/detail/DetailScreen.kt`, `ui/components/FloatingPillNav.kt`, `FilterRail.kt`, `GlassMenuOverlay.kt`, `ui/home/HomeScreen.kt`, `ui/settings/*` | Untouched. | Adopt `GlassRecipes.forComponent`, put screen content in a `GlassLayer` so controls refract it, and use `chipEffect = LIGHT` for grid chips. |

Backdrop plumbing for later waves: `GlassStage` (`Backdrops.kt:358-387`) currently gives screens only
`wall`, chrome `wall + screens`, and overlays the full stack. `GlassLayer` (`Backdrops.kt:63-76`) already
implements the sibling pattern needed to wrap screen content and place controls above it. Do not
reintroduce `CompositingStrategy.Offscreen` around stage children: commit `9189d94` removed it after a
restore-underflow crash. Do not add raw canvas `save`/`restore` or extra `layer.record` calls.

Capability ladder:

| Condition | Engine | Kind | Behaviour |
| --- | --- | --- | --- |
| API 33+ | `FULL_33` | `LENS_GLASS` | colour controls + blur + lens, depth and chromatic per style, AGSL rim |
| API 31-32 | `BLUR_31` | `LENS_GLASS` with zero lens numbers | colour controls + blur, paint rim, no lens |
| API 29-30 | `FLAT_29` | `TINT_RIM_ONLY` | neutral wash + rim only |
| Solid preset, reduced transparency or Battery Saver | `OPAQUE` | `OPAQUE_NEUTRAL` | neutral solid fill, no backdrop pass |

The engine is resolved explicitly rather than inferred from effects; no silent fallback is introduced.
Wave 1 leaves the toast on its exact `glass()` path so its rendering is identical on every API level;
the resolver's ladder applies to component recipes adopted in later waves.

## 5. Verification

Pure JUnit4 tests live in `core-ui-glass/src/test/java/com/pinfold/app/ui/glass/GlassRecipeResolutionTest.kt`
and cover: exact toast numbers and recorder constants; every named preset's scaling; Global, Custom,
Match-buttons and override resolution through `ComponentGlass.resolve`; chip-effect Light versus Full;
the four engines; and Solid / reduced transparency forcing opaque. No Android runtime is required.
Compilation, lint, unit tests and the universal build are verified by CI on each pushed commit because
Gradle is not run locally.

## 6. Wave 2: controls, backdrops and capability

Wave 2 applies the immutable recipe to free-standing controls and makes the active tier visible.

Free-standing surfaces (drawn directly over the page, grid or artwork) use
`Modifier.freeStandingGlass(component, shape)`, which calls `GlassRecipes.forComponent` and
`Modifier.glassSurface`. The nav dock is `NAVIGATION` with a morphing `RoundedCornerShape`; the
settings circle, right-edge rail and back-to-top are `NAVIGATION` with `Capsule`; the card menu is
`POPUPS` with `RoundedRectangle(24.dp)` and keeps its `floatingLayer`; the detail Back, Open and More
buttons are `BUTTONS` with `Capsule`. Press bubbles stay circular draws and every click, long press,
state and semantics node is unchanged: these modifiers are draw-only.

Card chips in the scrolling grid resolve the `CHIPS` recipe. With `chipEffect = LIGHT` (the default)
the recipe is `TINT_RIM_ONLY`: the chip paints the neutral wash and lit rim over the opaque
`GlassHost` layer holding that card's own picture, with no lens, blur or recorder of its own. With
`chipEffect = FULL` the same recipe becomes `LENS_GLASS` and the chip samples that host layer through
the recipe's blur and refraction. This wires the previously dead `ComponentGlass.chipEffect` flag.
`GlassCircle` and the two round card chips now use kyant `Capsule` instead of foundation
`CircleShape`: the lens shader accepts rounded/corner-based shapes and silently skips circles on
API 33+, so a round control previously had no refraction while the toast did.

Backdrop plumbing uses the existing `GlassLayer` (a `rememberLayerBackdrop` plus a
`rememberCombinedBackdrop`, no `graphicsLayer`): `DetailScreen` records its artwork and metadata as
content and draws the bottom controls in `above`; `SettingsScaffold` puts its scrolling body in
content and its Back/title row in `above`; the Glass Motion preset preview puts its neutral gradient
in content and the glass sample in `above`. Home cards keep their opaque `GlassHost`, and the app's
chrome layer is untouched. The `GlassStage` `CompositingStrategy.Offscreen` wrappers removed in
`9189d94` are not restored, and no raw canvas `save`/`restore` or new `layer.record` is added.

Capability state lives in `GlassCapability` (`core-ui-glass/.../GlassRecipe.kt`). App computes it once
from `rememberPowerSaveMode()`, the stored `reduceTransparency` setting and the active preset, then
`GlassRecipes` and `homeToastGlass` read `GlassCapability.engine` instead of calling `glassEngineFor`
at each surface. The tiers are FULL_33 (colour, blur, lens, rim), BLUR_31 (colour and blur, no
lens), FLAT_29 (tint and rim), and OPAQUE (a neutral solid fill) when the Solid preset, Reduce
transparency or Battery Saver is active. `GlassMotionScreen` shows a read-only "Glass engine" row
with the label and `glassEngineReason(...)`; there is no silent fallback. All tints remain pure
white or black at low alpha, and the preset preview's former pink/blue/green gradient is now a
neutral white/black gradient.

## 7. Wave 4: shared recipe, tiers and scroll settings

Text only: this wave adds no images, screenshots or picture assets to the docs or code comments.
Wave 4 documents the implemented behaviour; it changes no app code, settings, tests or visual
behaviour. The [README](../README.md) carries the short summary; this file is the detailed recipe.

### Shared recipe and the two tiers

* `Modifier.freeStandingGlass(component, shape)` resolves `GlassRecipes.forComponent` and applies
  `Modifier.glassSurface` with the toast's fixed luminance reading. Free-standing controls (the nav
  dock, settings circle, right-edge rail, back-to-top, card menu, detail Back/Open/More) have no
  recorder of their own and draw over the page behind them.
* Card chips in the scrolling grid share the `CHIPS` recipe but use the cheap tier by default:
  `chipEffect = LIGHT` resolves to `TINT_RIM_ONLY`, a neutral wash plus lit rim over the opaque
  `GlassHost` carrying that card's picture, with no blur, lens or recorder. `chipEffect = FULL`
  resolves the same component to `LENS_GLASS` when the engine supports it, sampling the host layer
  through the recipe's blur and refraction. The chip tier is a draw-only choice; click, long-press
  and semantics behaviour are identical in both tiers.
* Every surface reads the single `GlassCapability.engine` computed once in `App`, so a tier change
  reaches all controls in the same frame instead of falling back inside the vendor library.

### Engine capability ladder

| Condition | Engine | Surface kind | Behaviour |
| --- | --- | --- | --- |
| API 33+ | `FULL_33` ("Full glass") | `LENS_GLASS` | Colour controls, blur, lens with depth and chromatic setting, lit rim |
| API 31-32 | `BLUR_31` ("Blur and tint") | `LENS_GLASS` with zero lens numbers | Colour controls and blur, no lens |
| API 29-30 | `FLAT_29` ("Tint and rim") | `TINT_RIM_ONLY` | Neutral wash and lit rim only, no backdrop pass |
| Solid preset, Reduce transparency or Battery Saver | `OPAQUE` ("Neutral opaque") | `OPAQUE_NEUTRAL` | Neutral solid fill, no backdrop pass |

The Glass engine settings row reports the active tier with `glassEngineReason(...)`; there is no
silent fallback. The default background is generated on-device (`GENERATED` / `PETALS`), and there
is no cloud or Drive sync.

### Scroll and bounce settings

These live under Settings ▸ Liquid glass & motion ▸ Scroll and bounce. Defaults are the values in
`SettingsRepository`; the UI labels come from `GlassMotionScreen`.

| Setting | Key | Default | UI range / options |
| --- | --- | --- | --- |
| Scroll engine | `overscrollMode` | `IOS` | `IOS` custom rubber-band, `SYSTEM` Android edge glow, `OFF` no effect |
| Rubber-band strength | `overscrollStrength` | 0.55 | 0.2-1 (slider) |
| Edge limit (max stretch) | `overscrollMaxFraction` | 0.25 | 0.05-0.25 of the viewport (slider) |
| Fling carry-over | `overscrollFlingShare` | 0.28 | 0.1-0.4 (slider) |
| Fling bounce cap | `overscrollFlingCapFraction` | 0.12 | 0.04-0.12 of the viewport (slider) |
| Bounce after fling | `bounceOnFling` | on | switch |
| Bounce short lists | `bounceShortContent` | on | switch |
| Bounce sideways | `bounceHorizontal` | on | switch |
| iOS momentum | `iosMomentum` | off | switch; carries release speed into the settle |

`App` mirrors these values into `IosOverscrollFactory` (with the current motion style's bounce and
speed), and `OverscrollEngine` selects the active factory: `IOS` uses the rubber-band effect,
`SYSTEM` leaves the platform glow in place and `OFF` supplies no effect. The read-only Active engine
row shows `Off`, `System`, a reduced-caps custom rubber-band under Battery Saver, a snap-only
custom rubber-band under Reduce motion, or the custom rubber-band with its current strength.
Battery Saver halves strength, edge limit and both fling values; Reduce motion removes the springy
settle. Reset to defaults restores the table above and turns iOS momentum off.

The CI `check` job guards this structure: it rejects Material 3 Button/Chip imports outside
`core-ui-glass`, hard-coded coloured fills in app UI controls and the legacy overscroll symbols
that do not exist in the pinned Compose BOM. The neutral artwork fills, the plain settings rows and
the fallback-tile gradient are explicit, narrow exceptions.
