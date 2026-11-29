# Post view redesign: "I × J" implementation plan

The chosen design: a Material 3 Expressive-style viewer (I) that the user drags up into an art-tinted bento grid (J).
Mockups: `C:\Users\Alpha\Documents\e621-post-view-mockups\` (`post-view-options.pdf`, page 1).
One correction to the mockup: bento row 2 is **Favorites (narrow) on the left, Species (wide) on the right**.

**Problem:** today's `InfoPanel` takes up to 420dp, which is 54% of the media height. Post data is split across three places: the panel, the ⓘ `PostInfoSheet`, and the comments entry.

---

## 0. Ground truth (checked against the code on 2026-11-28, main @ 56c9cee, v2.42.1 / code 143)

| Fact | Consequence |
|---|---|
| Compose BOM `2025.09.00` gives **material3 1.4.0**, which has no public Expressive APIs. The latest BOM, **`2026.11.01`**, gives **material3 1.5.0 (stable)** and foundation/ui 1.13.0. In 1.5.0, `ButtonGroup`, `ButtonGroupDefaults.connected*ButtonShapes`, `ToggleButton` (shape morphs on press and check), `MaterialExpressiveTheme` and `MotionScheme.expressive()` are public with **no opt-in**. `MaterialShapes` (`Cookie9Sided`, `SoftBurst`, `toShape()`) is public but still needs `@OptIn(ExperimentalMaterial3ExpressiveApi)`. `LoadingIndicator` is also opt-in, and we don't use it anyway (rainbow rule). | **Bump the BOM to 2026.11.01 in Phase 0.** Use the real components. The only opt-in is for `MaterialShapes`. This still fits the redesign's "stable only" rule because it's a stable release and nothing from an alpha is used. |
| Compose 1.13 AARs declare `minCompileSdk=37`, **`minCompileMinorSdk=1`** and `minAndroidGradlePluginVersion=9.1.0`. We have AGP 9.3.1 (fine), `compileSdk = release(37)`, and only `android-37.0` installed. | Install platform **37.1** and set `compileSdk { version = release(37) { minorApiLevel = 1 } }`. targetSdk stays 37. |
| material3 1.5.0 still has no public seed-to-scheme API. HCT is `internal`, and `DynamicTonalPalette` is wallpaper-only. | Phase 2 still needs `material-color-utilities`, or our own port of the scheme code. |
| `palette-ktx 1.0.0` is declared but has no callers. | Phase 2 uses it. |
| `minSdk = 28` | `Modifier.blur` only works on API 31+. Below that, the glow falls back to a palette gradient. |
| `PostDetailScreen.kt` is 2,226 lines and holds the screen, InfoPanel, VoteFavoriteRow, PostInfoSheet, CommentsSheet, the dialogs and the tag chips. | Split it up as part of Phase 1 (see file plan). |
| `ZoomableBox` runs its own gesture loop (pinch, pan, double-tap, swipe-**down**-to-dismiss). An upward drag at scale 1 is currently left unconsumed. | Add an **upward** branch to the *same* loop. A second `pointerInput` would race it (see the comment in ZoomableBox.kt). |
| `PostDetailScreen` has **no BackHandler**, on purpose: the NavHost owns predictive back for the shrink-into-thumbnail transition. | Add a `PredictiveBackHandler` that is **enabled only while the bento is open**. When collapsed, back still goes to the NavHost. |
| `PostDetailScreen` is called from about 8 places in `E621NavGraph.kt`, plus `PostByIdScreen`. | New parameters get defaults, or ride inside the existing settings object. Don't add 8 more call-site edits per setting. |
| `NON_ARTIST_TAGS` is private in `DeletedPostRecovery.kt:377`. | Move it to `data/model` and share it with the Artist tile. |
| `TagCategory` has ARTIST, CONTRIBUTOR (new with v2), COPYRIGHT, CHARACTER, SPECIES, GENERAL, LORE, META. | e6AI: see §4, Artist tile. |
| Existing data sources: `fetchComments(postId)`, `PoolRepository.fetchPoolContent(poolId)`, `AvatarRepository`, `fetchFlagReason`, `fetchPostVersions`, `fetchRawJson`. | Each tile has a data source already. No new API work. |

---

## 1. Architecture

### 1.1 One detent state, hoisted above the pager

```kotlin
enum class PostViewDetent { Collapsed, Expanded }

@Stable
class PostViewState(initial: PostViewDetent) {
    val drag = AnchoredDraggableState(initial)   // foundation, stable API
    val progress: Float                          // 0 = I (collapsed), 1 = J (bento); derived from drag.offset
    val isExpanded: Boolean
    suspend fun expand(); suspend fun collapse()
}
```

- It lives in `PostDetailScreen` and is **not** stored per page. Because each page reads the same state, swiping between posts keeps the bento open.
- `initial` comes from the new setting `openPostsExpanded` (default off).
- There are exactly two anchors. The drag distance comes from measured layout: the collapsed art height minus the header-thumbnail height.

### 1.2 Each pager page draws the whole post at the shared progress

Each page of the `HorizontalPager` is a `PostPage(post, state, …)` composable. The page draws:

1. **Glow layer**: blurred, scaled-up preview image (API 31+) or a palette radial gradient, filling the page.
2. **Art** (`MediaViewer`): bounds are `lerp(collapsedArtRect, headerThumbRect, progress)`. The geometry is computed by hand, with no `SharedTransitionLayout`, so the morph tracks the finger exactly. The grid↔detail nav shared element (`postSharedBounds`) stays on this same node.
3. **Header bar** (back, counter, rating badge, sound warning, and from about 0.6 progress the docked action row). It sits on top of the art.
4. **Bottom block** (artist row + button group + handle + tile sliver). It translates up with `progress` and fades its artist row out as the header gains the docked actions.
5. **Bento** (`LazyVerticalGrid`, 3 columns). It sits below the header. Its alpha and offset follow progress, with staggering added in Phase 3.

Neighbouring pages show the same detent during a swipe. Tiles that need the network (comments preview, pool) only load when `page == currentPage && pager settled`, so a swipe doesn't fire requests for each page it passes.

### 1.3 Gesture rules (agreed)

| Source | Behaviour |
|---|---|
| Handle, artist row, bottom block | `Modifier.anchoredDraggable(state.drag, Vertical)` |
| Art at scale 1, drag **up** | New `onDragUp(delta)` / `onDragUpEnd(velocity)` callbacks in ZoomableBox's gesture loop feed `drag.dispatchRawDelta` / `settle`. The branch stays disabled while zoomed, multi-touch, or once a down-dismiss drag has started. |
| Art, drag **down** (collapsed) | Unchanged: swipe-down-to-dismiss |
| Videos | Drag starts only from the handle or artist row, never on top of the player controls. |
| Header (expanded), drag down | `anchoredDraggable` on the header collapses. |
| Bento scroll at top, pulling down | A `NestedScrollConnection` passes the overscroll to `drag`, which collapses the bento the way a bottom sheet would. |
| Back (expanded) | `PredictiveBackHandler(enabled = isExpanded)` scrubs `progress` back toward 0 and settles to Collapsed. |
| Back (collapsed) | Not intercepted, so the NavHost's predictive back still works. |
| Tap art (collapsed) | Toggles fullscreen, as today: chrome and bottom block hide. |
| Tap header thumbnail (expanded) | Collapses. |

Only two detents exist. There is no half-open state.

### 1.4 Fullscreen

The `infoVisible` toggle stays. While collapsed, hiding it fades out the top bar and the bottom block, and the art reclaims their space. In fullscreen, dragging from the art is disabled. You leave fullscreen with a tap first.

---

## 2. Collapsed view (I)

From bottom to top, pinned to the bottom above the nav-bar inset:

- **Handle and tile sliver**: a 32×4 handle and about 20dp of the first bento row peeking out, tinted.
- **Button group**: a material3 `ButtonGroup` of connected buttons with segments Vote (▲ score ▼), Comments (count), Save (download), Share (menu). It uses `ButtonGroupDefaults.connectedLeading/Middle/TrailingButtonShapes()`, so press-morphing of the shapes comes built in. The vote, download-queue, share and permission logic moves over from `VoteFavoriteRow` and `InfoPanel` unchanged, including `AnimatedCount`, haptics and the storage-permission launcher. The upvote and downvote states are `ToggleButton` checked states.
- **Cookie favorite button**: a separate 56dp toggle shaped like `MaterialShapes.Cookie9Sided.toShape()` (opt-in). In Phase 1 the shape is static. In Phase 3 it morphs from circle to cookie (`Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided)`) and spins slightly on favorite, replacing the star scale bounce. It keeps the fav count and the favourite-also-upvotes logic.
- The viewer is wrapped in `MaterialExpressiveTheme(colorScheme = postScheme, motionScheme = MotionScheme.expressive())`, so component springs follow the Expressive motion spec. The rest of the app keeps its current theme.
- **Artist row**: avatar ring, name (first artist plus "+N"), species line, and 3–5 palette swatches (Phase 2). Tapping the row opens the artist page, or the tag menu when there are several artists or no artist page exists.

The art is centred in the remaining space and letterboxed, and the glow fills the gaps. A wide image gets glow above and below it.

**Videos**: controls stay inside the art box. `isActive` becomes `active && page == currentPage && !state.isExpanded`, so opening the bento pauses playback, and collapsing it does **not** auto-resume unless autoplay is on.

**Top bar**: back, `n / total` pill, spacer, rating badge, then a **sound warning icon** (red `VolumeUp` with a "!" badge) when the post has the `sound_warning` tag. The ⓘ button is removed because its contents move into the More tile.
`TagChip` drops the white `sound_warning` border. The caution-stripe blacklist border stays.

---

## 3. Expanded view (J)

**Sticky header** (art shrunk to about 72dp, rounded 16dp): thumbnail, back, counter, rating, sound icon, then the docked action row (vote, comments, cookie favorite, save, share) in compact form (40dp). Save and Share therefore have no tiles.

**Bento**: a 3-column `LazyVerticalGrid` with 10dp gaps, tiles using 24dp corners, contentPadding that includes the nav-bar inset, and a tinted surface `tileContainer` from the post scheme (§5).

### 3.1 Layout rule, which is a pure function

```kotlin
enum class TileWidth { Narrow /*1*/, Wide /*2*/, Full /*3*/ }
data class TileSpec(val kind: TileKind, val width: TileWidth)
fun layoutBento(tiles: List<TileSpec>): List<BentoRow>
```

The tiles arrive in priority order. Full tiles take a row of their own, in place. Wide and narrow tiles pair up into rows, and the side alternates on each row (row 1 wide-left, row 2 wide-right, and so on). A wide or narrow tile with no partner takes a row of its own at full width. With every tile present the result is: **Row 1 Artist (wide) + Score; Row 2 Favorites + Species (wide)**, a zig-zag. Because tiles are conditional, missing ones shift the pairing and the rule still holds.
Unit-test it in `app/src/test` with every-tile-present, no-species, no-artist, odd-leftover, and only-full cases.

### 3.2 Tiles

| Tile | Width | Shown when | Content / action |
|---|---|---|---|
| Artist | Wide | an artist-like tag exists | Avatar ring + first name + "+N". "View all posts →" opens the artist page, or searches when none exists. Long-press opens the tag menu. |
| Score | Narrow | always | Ring split up/down (`ScoreHigh`/`ScoreLow`), net score in the middle. Tap opens a small up/down popover. Long-press shows the up/down counts. |
| Favorites | Narrow | always | Star + `favCount`. Tap toggles favourite and turns the tile gold. |
| Species | Wide | species tags exist | First few species chips + "Rated **Explicit** · N tags total". |
| Comments | Wide | always | Count. When `commentCount > 0`, a preview of the latest comment (avatar + name + one line, loaded lazily via `fetchComments`). Tap opens the existing `CommentsSheet`. |
| Pool | Full | `pools` not empty | Pool name, "4 of 9", strip of neighbouring thumbnails (`fetchPoolContent`, first pool; "+N pools" if more). Tapping a thumbnail opens the pool. |
| Tags | Full | tags exist | Preview: about 2 lines of chips + "+N more". **Expands in place** into the full `TagSections` with today's `TagChip` menus, blacklist highlighting, related and wiki dialogs. No sheet. It is an item in the same lazy grid, so the expanded state is a `remember(post.id)` boolean. |
| File | Narrow | always | Ext, W×H, size. Tap copies the MD5. |
| Uploaded | Narrow | `createdAt` exists | Relative time, date, "by #uploader". |
| Sources | Full | sources exist | Source domains with favicons as link rows. |
| Relationships | Wide | parent or children exist | Parent / N children chips (existing `RelationshipsRow` logic). |
| Description | Full | description not blank | `DTextView`, clamped to 4 lines with tap-to-expand. |
| More | Full | always (last) | **Status** first when the post is not active: deleted, pending, flagged (with `FlagReasonBox`), or recovered, colored as `StatusInfoRow` is today. Then every ⓘ-sheet action as pills: copy tags, open on site, add to set, add to collection, history, raw JSON, flag. Then the ID, MD5, approver and updated info rows (tap to copy). |

There is no separate Status tile. Relationships and Description weren't in the mockup but held ⓘ-sheet data that must not be lost. Each belongs in its own tile rather than squeezed into More.

### 3.3 Artist resolution (e621 and e6AI)

`fun Post.primaryArtists(site: Site): List<String>`, in `data/model`:
- Filter `NON_ARTIST_TAGS` (moved out of DeletedPostRecovery).
- e621: use `tags.artist`. If that is empty, fall back to `tags.contributor`.
- e6AI: **check before coding** which v2 category e6AI uses for the human credit (artist, director or contributor) and how `PostTags` deserialises it. Sample a few posts' raw JSON through the existing raw-JSON dialog or `curl https://e6ai.net/posts.json?limit=5`. Then set the category order per site so the tile never shows the AI model tag as the artist. The tile label follows the site ("Artist" or "Director").

---

## 4. Theme from the art (Phase 2)

- `ui/theme/PostTheme.kt`: `PostColorScheme(seed: Color?) : ColorScheme`, generated as a **dark** M3 scheme from the seed through tonal-palette math (HCT). Add `com.google.android.material:material-color-utilities` (small, stable and pure Java). Otherwise port the tiny `Scheme.dark` subset ourselves. Pick one at implementation time; the dependency is preferred.
- The seed comes from `androidx.palette`: vibrant, then dominant, then muted. If the chosen swatch's chroma is below a threshold (grey or B&W art), return `null`, which uses the **default blue** scheme.
- Extraction is in `data/palette/PostPaletteCache`: `Dispatchers.Default`, an LRU of about 200 entries keyed by `site + post.id`, input is the **preview** image from Coil's memory/disk cache (shrunk to 64px). Videos always use the preview. Prefetch for current ±1 page.
- Apply it with `MaterialTheme(colorScheme = postScheme) { PostPage(...) }` per page, crossfading via `animateColorAsState` when the seed arrives. Tiles, button group, swatches and the glow gradient all read from the scheme. Tag chips keep their **category colours**, which carry meaning.
- Contrast: M3 tones guarantee on-color contrast. Rating, score and status colours are semantic and stay fixed.

---

## 5. File plan

New package `ui/screens/detail/`:

| File | Contents |
|---|---|
| `PostDetailScreen.kt` | The screen shell only: pager, `PostViewState`, back handler, sheets/dialog hosting (about 300 lines). |
| `PostViewState.kt` | Detent enum, state, nested-scroll connection, predictive-back glue. |
| `PostPage.kt` | Per-page layout, art-rect lerp, glow, collapsed bottom block, header. |
| `PostActions.kt` | Button group, cookie favorite, docked compact variant. All vote/fav/download/share logic, moved from `VoteFavoriteRow`/`InfoPanel`. |
| `bento/BentoLayout.kt` | `TileSpec`, `layoutBento`, row rendering. |
| `bento/Tiles.kt` | Each tile composable. |
| `PostMoreActions.kt` | The ⓘ sheet's dialogs: JSON, flag, history, set, collection, moved over intact. |
| `TagSections.kt` | `TagSections`/`TagSection`/`TagChip`/`WikiPageDialog`/`RelatedTagsDialog`, moved over intact (minus the sound_warning border). |
| `CommentsSheet.kt` | Moved as it is. |

Elsewhere: `ui/components/ZoomableBox.kt` (drag-up branch), `MediaViewer.kt` (pass-through), `ui/theme/PostTheme.kt` (also hosts a small `MorphShape(morph, progress)` helper for the Phase 3 cookie morph), `data/model/ArtistTags.kt`, `data/palette/PostPaletteCache.kt`, settings (`UserSettings`, `UserPreferences`, `SettingsBackup`, `SettingsScreen`, Viewer page), and the NavGraph only for the new setting.

Moving files is a separate first commit with **no behaviour change** (move + compile), so the diffs of the later commits stay reviewable.

---

## 6. Phases

Each phase: bump the version (minor), add a What's New entry (only for user-visible phases, folding into the top entry until a release ships), run `assembleRelease`, install the signed release build on the device, launch it, and the user tests. Work happens on a local `post-view` branch, fast-forwarded into main when the user approves (same as the `redesign` branch).

### Phase 0: Compose upgrade + file split (no UI change)
1. **Commit 1, the BOM bump:** `composeBom = "2026.11.01"`, compileSdk 37.1 (install the platform first). Compose jumps four minor versions (1.9 → 1.13), so expect deprecation warnings and possibly small API breaks. Fix only those. **Regression check on the device:** grid→detail shared element and predictive back (`SharedTransitions.kt`, and the paused-video workaround around `Routes.DETAIL`), pager swipe, zoom/pan/down-dismiss, pull-to-refresh, bottom bar, sheets and dialogs. Bump the version as a patch (2.42.2), with no What's New entry because nothing changes for the user.
2. **Commit 2:** the §5 file moves, with no behaviour change. Verify with `compileReleaseKotlin`, then `assembleRelease`.

### Phase 1: layout, drag and tiles (2.43.0)
1. `PostViewState` + `PostPage` geometry with static colours (current dark surfaces + accent).
2. The collapsed bottom block: artist row, button group, static cookie favorite, handle + sliver.
3. Header with docked compact actions, cross-fading on progress.
4. `layoutBento` + unit tests; all tiles in §3.2, with tags expanding in place and the More tile holding status + ⓘ actions.
5. Gestures from §1.3: ZoomableBox drag-up branch, header drag, nested scroll, predictive back while expanded.
6. Video pauses when expanded. Sound-warning icon in the top bar; chip border removed.
7. Remove `InfoPanel`, `PostInfoSheet`, the ⓘ button and `infoSheetVisible`.
8. Setting **"Open posts with details expanded"** (Viewer settings page, default off, included in backup).
9. Check the nav shared-element entry and exit in both start states. With the setting on, the grid thumbnail should morph into the header thumbnail, because `postSharedBounds` is on the art node whose bounds are already lerped. Videos keep the instant pop.

### Phase 2: dynamic colour (2.44.0)
§4 in full, plus the artist-row palette swatches and the glow fallback for API 28–30.

### Phase 3: Expressive motion (2.45.0)
- The cookie favorite morphs (`Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided)`, driven by the expressive motion scheme's spatial spring) and spins slightly on toggle.
- Tiles stagger in: each tile's alpha and translateY are driven by `progress` with a per-index delay (`((progress - i*0.04)/0.6).coerceIn(0,1)`), so the motion tracks the finger rather than running on a timer.
- The score ring sweeps when the tile first shows. The favorites tile flips to gold on favorite.
- Loading inside tiles (comments preview, pool strip) uses **`RainbowSpinner` / rainbow components only**. If a wavy Expressive-style loader is wanted, build it as a rainbow variant in our components; never use stock Material indicators.
- Pressed states on button-group segments come built in with `ButtonGroup` and the connected shapes. Only the docked compact variant needs its size tuned.

### Two-pane layout for tablets and landscape (2.46.0, built)
Built as `TwoPanePostPage` in `PostPage.kt`: the pane is 40% of the width, clamped to 360–460dp. The artist row and the full-size actions sit at the top of the pane's tile list. Tapping the art slides the pane away. Back always leaves the viewer.

When the window width is ≥ 600dp (expanded/medium), put the art on the left and the bento on the right, both always visible. The detent is ignored and the drag is disabled. `PostPage` takes a `twoPane` flag. The tiles and `layoutBento` are reused unchanged, and only the column count may change.

---

## 7. Risks and open checks

1. **Gesture conflicts**: the pager's horizontal swipe vs. the art drag-up vs. down-dismiss vs. zoom. Mitigation: one gesture loop with a slop-based axis lock (already in place for down-dismiss), and the up-branch is a mirror of the down-branch. Test zoomed pan, two-finger joins mid-drag, and diagonal swipes.
2. **Nav shared element + paused-video workaround** (the comments around `Routes.DETAIL` / `POST_DETAIL` and `DetailTransition.showingVideo`). The art node changes parents, so keep `postSharedBounds` on the outermost art box and don't nest it under a `graphicsLayer` that scales it.
3. **Cost of the pager composing bento for neighbouring pages**: tiles are light. Network tiles are gated on settled + current, and the palette is cached.
4. **e6AI artist category**: verify before writing §3.3.
5. **Colour-utilities dependency**: confirm the artifact size is small and R8 strips it fine. Otherwise port the scheme code.
6. **The Compose 1.9 → 1.13 jump** touches every screen, not just the viewer. That's why it is its own commit with a full on-device pass before any redesign work. If something breaks badly, fall back to an intermediate BOM that still maps material3 1.5.0, rather than dropping the Expressive components.
7. **Accessibility**: every tile and segment gets a `contentDescription` / role. The drag has a non-gesture alternative: tapping the handle toggles the detent, and so does a semantics custom action ("Show details" / "Hide details").

## 8. Out of scope
Long-press tile rearranging (shown in the J mockup's notes), comment *posting* from the tile, and any change to the grid or other screens.
