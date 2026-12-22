package com.gamecore.core.whatsnew

/** One shipped feature line inside a release: a short title and a plain sentence of what it does. */
data class FeatureNote(val title: String, val description: String)

/**
 * One release and everything worth telling the user it introduced.
 *
 * [versionCode] is the monotonic key every decision compares — it is never shown. [versionName] and
 * [date] are display-only: a marketing string that can move sideways, and a plain `YYYY-MM-DD` the
 * screen prints beside it.
 */
data class ReleaseNote(
    val versionCode: Int,
    val versionName: String,
    val date: String,
    val features: List<FeatureNote>,
)

/**
 * The single source of truth for the in-app changelog, newest release first.
 *
 * Both surfaces read this object and nothing else: the one-time card after an update summarises the
 * releases the user has not seen, and the Settings screen lists every release here. It is plain
 * compiled-in Kotlin — no Room, no `strings.xml`, no `android.*` — so [WhatsNewLogic] can decide
 * against it in a JVM test.
 *
 * Standing rule: every future release that adds a user-facing feature appends one [ReleaseNote] here,
 * newest first, at the same time its `versionCode` / `versionName` are bumped in
 * `app/build.gradle.kts`. That single append is what makes the card fire for anyone upgrading into the
 * release — no other wiring changes. Keep the copy factual and short; describe only features that
 * actually shipped.
 */
object WhatsNewRegistry {

    val releases: List<ReleaseNote> = listOf(
        ReleaseNote(
            versionCode = 83,
            versionName = "5.19.0",
            date = "2026-12-14",
            features = listOf(
                FeatureNote(
                    "FPS and ping from the game itself",
                    "Calibrate the two numbers a game draws on screen and GameCore reads them " +
                        "with a 20-frame vote, showing n/a rather than guessing when the value " +
                        "is unclear. Calibration keeps the two rectangles and learned digit " +
                        "shapes only, never a screenshot or a frame.",
                ),
                FeatureNote(
                    "Separate from gamecore's own measurements",
                    "Screen-read FPS and ping get their own HUD stats, session columns and " +
                        "report lines so they are never mixed with the platform frame rate or " +
                        "the network probe. The calibration overlay is hidden from capture on " +
                        "secure screens.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 82,
            versionName = "5.18.1",
            date = "2026-12-13",
            features = listOf(
                FeatureNote(
                    "The plugin theme arrives at once",
                    "A plugin theme used to wait for GameCore to read the whole plugin library " +
                        "first, which could take seconds and kept the phone busy. The theme you " +
                        "picked is now read on its own before that, and the rest of the library " +
                        "loads behind it.",
                ),
                FeatureNote(
                    "Less work every launch",
                    "GameCore's built-in plugins no longer need reading again from scratch on each " +
                        "start, and the record of what was already checked is kept somewhere the " +
                        "system will not clear when storage runs low.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 81,
            versionName = "5.18.0",
            date = "2026-12-09",
            features = listOf(
                FeatureNote(
                    "Faster start",
                    "The opening cover now stays for 0.3 seconds at its shortest instead of 0.9, " +
                        "and its mark settles within that beat. Later launches also stop re-reading " +
                        "and re-hashing every bundled plugin: the first launch after an install or " +
                        "update verifies them, and the next reuses that verified result.",
                ),
                FeatureNote(
                    "Clearer words",
                    "The longest explanations in Setup, Backup, Sessions and Permissions are " +
                        "shorter and use plainer language. All 51 languages were updated together, " +
                        "and the facts are unchanged: what stays on the device, what a restore " +
                        "replaces, and what each permission is for.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 80,
            versionName = "5.17.0",
            date = "2026-12-05",
            features = listOf(
                FeatureNote(
                    "Scheduled backups",
                    "Pick a folder once and GameCore writes a backup there weekly, surviving " +
                        "reboots and app updates. The schedule offers daily and thirty-day runs too, " +
                        "and a manual Back up now uses the same folder and the same document.",
                ),
                FeatureNote(
                    "Told only when it fails",
                    "A successful scheduled backup is silent. A failed one posts a single " +
                        "notification that says whether the folder needs choosing again or the file " +
                        "could not be written; the card shows the last successful run.",
                ),
                FeatureNote(
                    "Stats in Quick Settings",
                    "A GameCore stats tile shows CPU load and temperature from the last snapshot " +
                        "the monitor took. It reads the cache rather than starting a sampler, says " +
                        "when there is no recent reading, and opens Performance when tapped.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 79,
            versionName = "5.16.0",
            date = "2026-12-04",
            features = listOf(
                FeatureNote(
                    "Fifty-one languages",
                    "Home, Settings, Sessions, Backup & restore and Permissions now read in every " +
                        "language GameCore offers, with right-to-left Arabic, Hebrew, Persian and Urdu " +
                        "laying the same screens out from the other side.",
                ),
                FeatureNote(
                    "Nothing lost in translation",
                    "Every catalogue carries the same keys as English, no line is blank, and every " +
                        "positional marker survives translation. A line with no translation yet still " +
                        "falls back to English instead of disappearing.",
                ),
                FeatureNote(
                    "Readable at any size",
                    "The localized screens keep their layout at 200% font scale, from the Settings hero " +
                        "and shortcut tiles to the session dialogs and permission cards.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 78,
            versionName = "5.15.1",
            date = "2026-12-04",
            features = listOf(
                FeatureNote(
                    "Full-screen 3D Stats",
                    "The Live performance header on Home now has an expand control that opens the " +
                        "same instrument panel full-screen, with the existing Performance and Graphs " +
                        "tabs. Details still opens the Performance screen directly.",
                ),
                FeatureNote(
                    "Searchable",
                    "3D Stats is in the global search index, so the screen can be found by name, " +
                        "\"instrument\", \"cores\" or any of the readings it draws.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 77,
            versionName = "5.15.0",
            date = "2026-12-02",
            features = listOf(
                FeatureNote(
                    "3D Stats",
                    "Home's Live performance section now draws CPU cores, memory banks, the battery, " +
                        "temperature and refresh rate as hardware whose shape carries the reading. The " +
                        "existing 3D Home switch turns the panel on or off. Every value comes from the " +
                        "existing monitor; a sensor this device does not expose says N/A rather than " +
                        "guessing.",
                ),
                FeatureNote(
                    "Reduced effects",
                    "A Settings switch keeps the 3D instrument shapes on Home but stops their pulse, " +
                        "scrolling wave and glow. Low-RAM devices turn it on automatically.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 76,
            versionName = "5.14.0",
            date = "2026-12-01",
            features = listOf(
                FeatureNote(
                    "Actions: touch recording",
                    "With Shizuku, Actions reads a touchscreen's kernel event node and keeps every " +
                        "finger, position, pressure and microsecond timestamp. Without a readable " +
                        "touchscreen node recording is unavailable and says why, rather than " +
                        "capturing a partial stream and calling it the feature.",
                ),
                FeatureNote(
                    "True multi-touch playback",
                    "Playback injects Android's own multi-pointer MotionEvent stream through the " +
                        "existing Shizuku bridge, so a sequence that holds several fingers down " +
                        "replays as one gesture. A sequence this device cannot inject is refused, " +
                        "never flattened into sequential taps.",
                ),
                FeatureNote(
                    "A labelled single-pointer fallback",
                    "Without Shizuku, GameCore's accessibility service can play one-finger " +
                        "sequences as real gestures. Multi-finger sequences are still refused, and " +
                        "the editor, monitor and diagnostics name the backend that actually ran.",
                ),
                FeatureNote(
                    "Editor, triggers and volume keys",
                    "Edit at stroke granularity: delete a stroke or a whole finger, move it, re-time " +
                        "the sequence, play a prefix, repeat or loop, and chain other sequences once. " +
                        "Each game profile gets ten floating triggers and independent Volume Up / " +
                        "Volume Down bindings, claimed only while the tracked game is in front.",
                ),
                FeatureNote(
                    "Diagnostics and calibration",
                    "A capability card reports what this device measured. Diagnostics lists the " +
                        "touchscreen's nodes and raw axis ranges and stores an axis-correction switch " +
                        "set for new recordings, so a sideways or mirrored capture can be corrected " +
                        "without rewriting older ones.",
                ),
                FeatureNote(
                    "Imported files are untrusted",
                    "Import caps size, points, name length, chain length and delay, and checks " +
                        "coordinates, times, pressure, finger ids and a recomputed duration before " +
                        "anything reaches the database. A stored sequence with problems still opens " +
                        "with those problems listed.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 75,
            versionName = "5.13.1",
            date = "2026-11-26",
            features = listOf(
                FeatureNote(
                    "Startup lines in every language",
                    "The startup mask's preparing and ready lines now have translations in all 51 " +
                        "catalogues. Before this, 50 languages fell back to English for those two " +
                        "lines while the rest of the screen stayed translated.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 74,
            versionName = "5.13.0",
            date = "2026-11-25",
            features = listOf(
                FeatureNote(
                    "Render scale, scoped to the game",
                    "On Android 13 and later with Shizuku, a profile's resolution preset now uses " +
                        "Android's Game Mode: only that game is downscaled, the rest of the phone keeps " +
                        "its own resolution, and the change applies the next time the game launches. " +
                        "Android 13 needs a Performance or Battery mode for that; without one GameCore " +
                        "keeps the whole-display route, as it does on Android 12 and below. Either way " +
                        "the same restore row puts it back when the session ends.",
                ),
                FeatureNote(
                    "A frame cap for rates the panel does not have",
                    "A profile can now ask for 30 FPS on a 60 Hz-only screen. Rates the panel lists " +
                        "stay refresh-rate modes; a rate it does not list is applied as an Android Game " +
                        "Mode frame cap scoped to the game, on its next launch. Your performance mode " +
                        "is written as Game Mode performance or battery where the device supports it. " +
                        "The shell cannot read these overrides back, so the report says requested " +
                        "rather than claiming it confirmed them.",
                ),
                FeatureNote(
                    "Efficiency preset",
                    "One action in the profile editor sets Battery mode, the lowest frame rate this " +
                        "device can hold, 60% render scale, thermal step-down and the Shizuku " +
                        "optimizations. It is a shortcut over fields you can still see and change " +
                        "individually — not a hidden mode.",
                ),
                FeatureNote(
                    "Frames per watt",
                    "A session report now shows frames per watt when the device measured battery " +
                        "current, voltage and frame rate together. The figure is the average frame " +
                        "rate divided by the average measured draw, and the row says exactly that. " +
                        "Sessions on a charger never get one, and a device that reports none of these " +
                        "gets the reason instead of a number.",
                ),
                FeatureNote(
                    "GPU clock in the HUD",
                    "The live stat list now includes GPU clock in MHz, read from the kernel's devfreq " +
                        "node. Like GPU usage it reads n/a with the reason on devices that do not " +
                        "publish a frequency, and never shows a fabricated 0.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 73,
            versionName = "5.12.0",
            date = "2026-11-23",
            features = listOf(
                FeatureNote(
                    "Crashes leave a record",
                    "GameCore now keeps a log history for app and game crashes. A game crash is " +
                        "read from Android's crash buffer when shell access is available; without it the " +
                        "session boundary is recorded and the limit is stated. Any record can be copied " +
                        "or shared, the history survives a restart, and a single switch turns capture off.",
                ),
                FeatureNote(
                    "Discover plugins and their updates",
                    "Discover reads a curated index kept in GameCore's repository, compares it with what " +
                        "is installed, and lists available updates beside new plugins. Every download is " +
                        "checked against the index's SHA-256 before the normal package loader and consent " +
                        "screen see it, and an updated plugin arrives switched off with its grant cleared. " +
                        "The updates include the plugins that ship inside GameCore: a downloaded copy is " +
                        "the installed one until it is removed, when the bundled copy returns.",
                ),
                FeatureNote(
                    "Plugin health without a score",
                    "The plugin manager now says which plugins are running normally, stopped, " +
                        "quarantined or unsupported, and why. The verdict comes from GameCore's own " +
                        "registry and the calls the permission gate recorded this run, so there is no " +
                        "backend rating and no number a plugin can inflate.",
                ),
                FeatureNote(
                    "A plugin set for each game",
                    "A custom plugin group can be bound to a game and switched on when that game starts. " +
                        "A set only enables plugins whose permissions are already granted: it never " +
                        "grants, never releases a quarantine and never overrides a suspension. The same " +
                        "set is put back when the game stops, including after a process death.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 72,
            versionName = "5.11.1",
            date = "2026-11-22",
            features = listOf(
                FeatureNote(
                    "The joystick under the wheel keeps working",
                    "A gaming gesture now starts its injected touch at the wheel's centre, not at " +
                        "wherever the thumb landed. A wheel placed over a game's movement stick presses " +
                        "that stick where the game expects it, and movement stays relative to the thumb.",
                ),
                FeatureNote(
                    "The wheel can always be dragged away",
                    "A position lock no longer traps the wheel. Dragging it in positioning mode unlocks " +
                        "and places it in the same gesture, while the floating emergency handle remains " +
                        "independently movable.",
                ),
                FeatureNote(
                    "Taps survive the hand-off, and failure lets go",
                    "The wheel leaves touch mode and retries the first injected DOWN on a measured " +
                        "schedule instead of dropping short taps. If the hand-off cannot succeed, the " +
                        "wheel switches itself off rather than blocking the game's controls.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 71,
            versionName = "5.11",
            date = "2026-11-21",
            features = listOf(
                FeatureNote(
                    "A real amplified wheel",
                    "The High Sensitivity Wheel now processes a bounded virtual joystick into a " +
                        "Shizuku-injected touch stream. Profiles cover 1×–4× gain, independent axes, " +
                        "deadzone, radius, curves, inversion and optional smoothing.",
                ),
                FeatureNote(
                    "Profiles and an emergency handle",
                    "Named profiles, optional game bindings, calibration and positioning share one " +
                        "floating control. Its position persists, but injection never re-enables itself " +
                        "after GameCore restarts.",
                ),
                FeatureNote(
                    "Injection starts with a warning and an escape route",
                    "The first enable requires an at-your-own-risk acknowledgement. During play the " +
                        "wheel hands touches through to the game, targets the detected game uid where " +
                        "Android supports it, reports measured app and binder timing, and cancels held " +
                        "pointers on every shutdown path.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 70,
            versionName = "5.10.1",
            date = "2026-11-20",
            features = listOf(
                FeatureNote(
                    "Seven, thirty or ninety days at a glance",
                    "Sessions now has a Trends section with per-game and all-games views. Average " +
                        "FPS, temperature, battery drain and play time are compared with the same " +
                        "number of days immediately before the selected range.",
                ),
                FeatureNote(
                    "Frame evidence without invented precision",
                    "The section names the best and worst measured session by average frame rate. " +
                        "It does not manufacture 1% lows or jank from a stored window average; it " +
                        "states that those need per-frame history the current recorder does not keep.",
                ),
                FeatureNote(
                    "A chart that can also be read",
                    "Daily line and bar charts have a day-by-day table, spoken high and low " +
                        "summaries, labelled deltas and gaps for readings the device did not expose. " +
                        "A conditions banner calls out changed heat, charging or play patterns before " +
                        "a difference is attributed to the game.",
                ),
                FeatureNote(
                    "History reads stay bounded",
                    "Trend totals are grouped by local day and package inside fixed date windows. " +
                        "Smart Intelligence now asks SQLite only for the recent or post-baseline " +
                        "sessions its rules can use instead of loading all session history.",
                ),
                FeatureNote(
                    "A calmer start",
                    "A full-screen mark now covers the first seconds of a launch while plugins and " +
                        "the saved theme load. Home no longer draws the 3D metric instruments for a " +
                        "frame before the stored card choice arrives, and a plugin-themed install " +
                        "opens on its own colours instead of flashing the house theme first.",
                ),
                FeatureNote(
                    "A startup look you choose",
                    "Settings → Behavior offers Orbit, Pulse, Minimal or Off. The three looks share " +
                        "the same mark and progress line; Off shows the app immediately. Animations " +
                        "off, or the system's remove-animations switch, leaves the cover in place " +
                        "with its motion stopped.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 67,
            versionName = "5.8",
            date = "2026-11-20",
            features = listOf(
                FeatureNote(
                    "A verdict that matches the number on screen",
                    "Benchmark comparisons now weight each measurement window by the frames it " +
                        "actually contained, so the A/B verdict and the average FPS shown beside it " +
                        "come from the same statistic. A run on the charger is no longer compared " +
                        "with one on battery: the comparison says INCONCLUSIVE and names the reason.",
                ),
                FeatureNote(
                    "No recycled frames",
                    "The frame probe now refuses a window with too few new frames instead of " +
                        "counting the ring buffer again, and live session monitoring keeps its own " +
                        "frame cursor. A benchmark capture and the session monitor can no longer " +
                        "consume each other's frames or reset each other's position.",
                ),
                FeatureNote(
                    "Evidence from the run that measured it",
                    "Thermal, battery, memory and affinity advice now read the latest run of the " +
                        "profile that exercises that metric, not whichever profile ran last. " +
                        "Learning history is kept per game and per goal, so an outcome measured on " +
                        "one game does not change confidence for another.",
                ),
                FeatureNote(
                    "A comparison cannot start blind",
                    "Before an FPS comparison profile starts, GameCore checks that the selected game " +
                        "exposes real frame timing and disables Start with the reason when it does " +
                        "not. During a capture the screen stays awake, and leaving asks for " +
                        "confirmation before the run is cancelled.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 66,
            versionName = "5.7",
            date = "2026-11-18",
            features = listOf(
                FeatureNote(
                    "A library of every theme",
                    "Settings › Look & feel now opens a Theme Library: all 254 bundled themes in one " +
                        "searchable grid, each card drawn in its own palette, corner radius and typeface " +
                        "before you apply it. Search by theme, plugin, developer or font, filter to Dark, " +
                        "Light or the active theme, and return to GameCore's own colours at any time. " +
                        "Applying a theme from a plugin that is off or has never been granted Change the " +
                        "look asks first and names exactly what it will change.",
                ),
                FeatureNote(
                    "The whole theme collection, in the box",
                    "GameCore now ships 268 plugin packs, 254 of them themes, as readable files in the " +
                        "app instead of a download you have to find. Everything the library shows is " +
                        "installed and available offline, and every pack is checked by the same loader a " +
                        "sideloaded plugin goes through before the build is allowed to ship.",
                ),
                FeatureNote(
                    "Share a profile",
                    "The profile editor has the same Share action as the Games list. It exports the saved " +
                        "profile with every custom crosshair and colour preset it uses, and hands the file " +
                        "to any app that accepts JSON. A profile with unsaved edits asks you to save first, " +
                        "so what travels is what is on the card.",
                ),
                FeatureNote(
                    "More room for large text",
                    "The Settings summary figures now wrap to two by two on narrow screens and at large " +
                        "font scales, and the Theme Library's grid drops to two columns when the text needs " +
                        "the space. Every new control keeps a spoken label, a 48 dp touch target and a " +
                        "selected state TalkBack can announce.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 65,
            versionName = "5.6",
            date = "2026-11-18",
            features = listOf(
                FeatureNote(
                    "Three floating buttons, one switch",
                    "The in-game button now has three looks. Reactor, the new default, puts a segmented " +
                        "energy ring around a lit core; Vanguard is a rounded armour plate with lit corner " +
                        "brackets; Classic is the original dark disc, unchanged. Choose one in Settings › " +
                        "Overlay › Floating button, and the live button changes on the next frame.",
                ),
                FeatureNote(
                    "Motion that answers the touch",
                    "Reactor and Vanguard dip under the thumb, spring back on release, and send a one-shot " +
                        "shockwave or light sweep when a surface opens. Reactor's ring turns a quarter turn " +
                        "and its glyph becomes a close mark while the panel is up. Holding for the layout " +
                        "picker fills a charge arc before the picker appears. Classic deliberately skips " +
                        "all of it, so reverting really is the old button.",
                ),
                FeatureNote(
                    "The same button underneath",
                    "Size, both opacities, idle fade, edge snap, remembered portrait and landscape " +
                        "positions, tap and double-tap behaviour, the layout-picker long press, haptics and " +
                        "the thermal dot work exactly as before. The style is stored with the rest of the " +
                        "button settings, so it survives restarts and travels in a config backup.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 64,
            versionName = "5.5",
            date = "2026-11-18",
            features = listOf(
                FeatureNote(
                    "A Settings control centre",
                    "Settings now opens on the look you are wearing: the current theme, accent, text " +
                        "size and density read as four figures, with the theme packs underneath them. " +
                        "Four shortcut tiles open Overlay, Permissions, Plugins and Tools directly, and " +
                        "the rest of the screen is grouped under Look & feel, Game behaviour, Monitoring " +
                        "and Access & data instead of one long unbroken card stack.",
                ),
                FeatureNote(
                    "A liquid glass dock",
                    "The bottom bar now wears the same material as the rest of a glass plugin theme — " +
                        "translucency, gloss, rim and the theme's own backdrop — instead of staying an " +
                        "opaque plate. Selecting a tab sends one specular band across the bar, lifts the " +
                        "icon and springs the selected capsule; the sweep is skipped when animations are " +
                        "off.",
                ),
                FeatureNote(
                    "Livelier navigation",
                    "Screen pushes and pops now scale slightly as they fade and slide, so moving deeper " +
                        "and coming back read as different motions. Theme pack chips swell and warm as " +
                        "they are selected, and the custom-colour picker expands into place.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 63,
            versionName = "5.4",
            date = "2026-11-17",
            features = listOf(
                FeatureNote(
                    "Every primary screen rearranged",
                    "Home leads with a full-bleed hero and a bento of live readings; Games is a " +
                        "two-column library grid; Aim Lab opens on a progress hero and a grouped mode " +
                        "grid; Sessions keeps a stat bento and a timeline history. Cards were moved, " +
                        "not only recoloured.",
                ),
                FeatureNote(
                    "More motion, still short",
                    "Cards and tiles dip under the thumb, overlay tiles cross-fade their fill and " +
                        "outline, live figures roll to their new value, warning chips and permission " +
                        "notes expand into place, and lists reflow instead of jumping. Reduced motion " +
                        "snaps every one of them to its end state.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 62,
            versionName = "5.3",
            date = "2026-11-09",
            features = listOf(
                FeatureNote(
                    "A compact Plugin section",
                    "The plugin manager now opens with a one-line safety card, a horizontal row of " +
                        "theme swatches, collapsible appearance controls, one combined install-and-create " +
                        "card and compact plugin cards whose secondary actions fold behind Manage. Every " +
                        "installed plugin, group, setting, permission, install, rollback and removal " +
                        "action remains available.",
                ),
                FeatureNote(
                    "Ordering and overlays fixed",
                    "\"By date\" now breaks equal install timestamps by version, so bundled plugins " +
                        "visibly reorder. The stats pill and floating button stay off until you turn " +
                        "them on, and Home remembers when you turn them off.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 61,
            versionName = "5.2",
            date = "2026-11-08",
            features = listOf(
                FeatureNote(
                    "A compact Plugin Studio",
                    "Plugin authoring now uses shorter cards, collapsed summaries and tighter " +
                        "spacing on mobile. The Theme workspace starts as one horizontal row with " +
                        "its palette, corner radius and type preview, while every existing editor, " +
                        "preview, validation, import and export control remains available.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 60,
            versionName = "5.1",
            date = "2026-11-06",
            features = listOf(
                FeatureNote(
                    "Performance Intelligence, entirely offline",
                    "A new screen turns this device's real CPU, memory, display, battery, thermal, " +
                        "GPU clock and capability readings into a plain-language report and evidence-backed " +
                        "recommendations. Choose maximum performance, stable FPS, cooler gaming or " +
                        "battery efficiency; missing readings stay missing, and incompatible actions " +
                        "are never offered.",
                ),
                FeatureNote(
                    "Real capture benchmarks and comparisons",
                    "Six capture profiles observe a game or device workload that is already running. " +
                        "Completed runs retain measured summaries and real FPS windows when Android " +
                        "exposes them; before-and-after verdicts require matching conditions, a " +
                        "practical difference and statistical confidence instead of a simulated score.",
                ),
                FeatureNote(
                    "Local outcome learning with full controls",
                    "Applications, dismissals and measured improvements or regressions can adjust " +
                        "future confidence without leaving the phone. Learning can be paused without " +
                        "deleting history, benchmark and learning data reset separately, and optional " +
                        "game-launch analysis and recommendation notifications start off manual/off.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 59,
            versionName = "5.0",
            date = "2026-11-05",
            features = listOf(
                FeatureNote(
                    "One theme at a time",
                    "The plugin manager now gives theme selection its own single-choice switch " +
                        "instead of borrowing each plugin's enable switch. Turning a theme on turns " +
                        "the previous one off in the same step, and the plugin itself stays installed " +
                        "and running — it simply stops supplying GameCore's colours. A plugin that is " +
                        "off, stopped or missing \"Change the look\" stays visible with the reason it " +
                        "cannot be selected yet.",
                ),
                FeatureNote(
                    "Groups a plugin can share",
                    "Plugins can now be filtered by groups, and one plugin can belong to as many as " +
                        "it honestly matches. Theme, dashboard, Pill, automation, screen and icon " +
                        "groups are derived from what each package declares, and permission groups " +
                        "from what it requests. Create your own groups in the manager, then add any " +
                        "number of plugins to them from each plugin's detail page.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 58,
            versionName = "4.9",
            date = "2026-11-05",
            features = listOf(
                FeatureNote(
                    "A slimmer CPU package",
                    "The outer processor frame is smaller and uses a single thin outline instead of " +
                        "a doubled rim, giving the die and its core blocks more of the tile. The " +
                        "header rule and die outline are thinner too. Pins, traces, clocks and the " +
                        "performance/efficiency layout are unchanged.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 57,
            versionName = "4.8",
            date = "2026-11-05",
            features = listOf(
                FeatureNote(
                    "A CPU die arranged like the silicon",
                    "The fastest core tier now sits as large blocks stacked down the left side of " +
                        "the die, while every slower core is grouped in the grid beside it, matching " +
                        "the reference chip. A performance block is more than twice the area of an " +
                        "efficiency core at the usual two-plus-six layout. When only one core is " +
                        "faster, or every ceiling is equal, the tile keeps the ordinary grid instead " +
                        "of inventing a cluster.",
                ),
                FeatureNote(
                    "RAM and refresh rate match their references",
                    "RAM is now a square chip package with pins on all four sides, a printed RAM " +
                        "header, a horizontal meter and the percentage and used/total pair on its " +
                        "face. Refresh rate is a rounded card with a recessed panel, a layered " +
                        "figure-eight glyph and the rate printed large over its caption. Both stay " +
                        "drawn from the active theme's surfaces, outline and accent.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 56,
            versionName = "4.7",
            date = "2026-11-04",
            features = listOf(
                FeatureNote(
                    "A CPU die shaped like the chip",
                    "Cells on the 3D CPU tile are now sized by each core's maximum clock: prime cores " +
                        "take visibly more of the die than efficiency cores, and a row of faster " +
                        "cores is taller than a row of slower ones. The package frame is trimmed " +
                        "slightly to give the die more room. Hidden ceilings fall back to the " +
                        "average of the cores the kernel does report, never an invented clock.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 55,
            versionName = "4.6",
            date = "2026-11-04",
            features = listOf(
                FeatureNote(
                    "Five readings, five 3D instruments",
                    "Each whole Home tile is now its instrument instead of a logo inside the old " +
                        "rectangle: CPU is a pinned processor package split into one cell per core " +
                        "with its live clock, RAM a pinned module, battery a portrait pack with " +
                        "a lightning mark, temperature a vertical bulb thermometer and refresh rate " +
                        "a monitor on its stand. Every object is drawn from the active theme's " +
                        "surfaces, outline and accent, so it blends into the dashboard rather than " +
                        "sitting on it as brighter artwork. Settings › Appearance restores the " +
                        "original cards at any time.",
                ),
                FeatureNote(
                    "A graph for every CPU core",
                    "The Performance screen now keeps a rolling history for every CPU core and draws " +
                        "a scaled, gridded chart from Older to Now. It plots utilisation when exposed " +
                        "or normalised clock position otherwise; parked and unreadable samples remain " +
                        "gaps rather than becoming false zeroes.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 54,
            versionName = "4.5",
            date = "2026-11-04",
            features = listOf(
                FeatureNote(
                    "A fourth panel shape: Turbo deck",
                    "One tall GAMETURBO plate now pins to the left edge, with the game visible on " +
                        "the right. Quick capture tiles, the overlay switches, the record button, " +
                        "the action grid, levels, media and quick apps all live on the plate, which " +
                        "scrolls on its own. Every existing control and action is still there.",
                ),
                FeatureNote(
                    "Change the layout without leaving the game",
                    "Long-press the floating button, or tap Layout in the quick sheet, to open the " +
                        "in-game picker. Four silhouettes show the shapes, the current one is marked, " +
                        "and choosing one applies immediately. A tap, a drag and a double tap on the " +
                        "button behave exactly as before.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 53,
            versionName = "4.4",
            date = "2026-11-03",
            features = listOf(
                FeatureNote(
                    "Two angled wings, every control",
                    "The control panel has a third shape: two bent plates fold in from the screen " +
                        "edges with the game still visible between them. It keeps aspect ratio, " +
                        "refresh rate, colour, crosshair, levels, media, quick apps and every action " +
                        "tile. Tapping the gap or the close button leaves, and the Layout tile cycles " +
                        "Turbo wings, Centered and Split edges in place. Fresh installs start on " +
                        "Turbo wings; existing layouts remain available.",
                ),
                FeatureNote(
                    "A 3D gauge on each wing",
                    "Each wing carries a bevelled stat ring. Choose CPU, GPU, RAM or temperature for " +
                        "the left and right side in Settings › Overlay, or tap the caption under a " +
                        "gauge to cycle it without leaving the game. Each choice has its own 3D " +
                        "treatment: amber circuit, cyan facet, green memory stack or heat ring. The " +
                        "figure is always a real reading; a sensor this device cannot supply shows " +
                        "n/a with the reason, never a zero.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 52,
            versionName = "4.3",
            date = "2026-11-01",
            features = listOf(
                FeatureNote(
                    "Build more than a theme",
                    "Plugin Studio and Plugin Maker 1.1 can combine a theme, read-only screens, " +
                        "a bounded monitoring overlay, typed settings, dashboard widgets and " +
                        "edge-triggered automation rules in one deterministic package. Required " +
                        "permission and live-data scope requests are derived from the content; " +
                        "installing the package still grants none of them.",
                ),
                FeatureNote(
                    "Test rules without touching the device",
                    "The Test workspace validates every authored section, checks static conflicts, " +
                        "inspects the exact zip and SHA-256, and evaluates rules against visibly " +
                        "simulated triggers and readings. Simulation never calls Shizuku or the " +
                        "production action broker.",
                ),
                FeatureNote(
                    "Import without silent loss",
                    "Studio can reopen every section it authors. A package carrying profiles, Aim " +
                        "Lab data, icon or asset files it cannot preserve is refused with the file " +
                        "name instead of being exported with that data missing.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 51,
            versionName = "4.2",
            date = "2026-11-01",
            features = listOf(
                FeatureNote(
                    "Make a plugin on the phone",
                    "The new GameCore Plugin Maker is a separate app for designing a theme and " +
                        "saving it as a .gcplugin. It edits all thirteen colour roles, the bundled " +
                        "faces, the type ramp, glass and glitch, with a colour wheel, eight " +
                        "templates, undo, autosaved projects and a device preview. It needs no " +
                        "computer and writes the same deterministic package as the command-line " +
                        "tools.",
                ),
                FeatureNote(
                    "Check before you export",
                    "The studio measures WCAG contrast for every ink and surface pair, warns about " +
                        "translucent ink and extreme scales, previews colour-vision types, and " +
                        "shows the package's exact contents and SHA-256 before saving. Import reads " +
                        "an existing theme and names anything it cannot write back.",
                ),
                FeatureNote(
                    "Create a plugin without leaving GameCore",
                    "Plugins › Create a plugin opens the same editor inside GameCore. Saving goes " +
                        "through the system file picker, and the result installs from Plugins › " +
                        "Choose files like any other package.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 50,
            versionName = "4.1",
            date = "2026-10-31",
            features = listOf(
                FeatureNote(
                    "Fifty-one languages",
                    "Every screen, button and setup step can now speak one of fifty-one languages. " +
                        "Choose one on the first setup step or later in Settings › Appearance; " +
                        "until you do, GameCore follows the device. Right-to-left languages flip " +
                        "the layout, and a line that has no translation yet falls back to English " +
                        "rather than disappearing.",
                ),
                FeatureNote(
                    "Build a plugin without reading our source",
                    "plugin-template/ is a complete, installable theme in two JSON files, and " +
                        "tools/build-plugin.py checks it against the same rules GameCore enforces " +
                        "and writes a reproducible .gcplugin with a SHA-256 beside it. The template " +
                        "README says which fields are required and what each one changes.",
                ),
                FeatureNote(
                    "Correctness fixes",
                    "The energy estimate now averages the two middle sessions when a game has an " +
                        "even number of them, stutter reports choose the five worst frame times " +
                        "rather than the five latest, and a five-pixel display-size difference is " +
                        "no longer reported as a different panel.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 49,
            versionName = "4.0",
            date = "2026-10-30",
            features = listOf(
                FeatureNote(
                    "Whole-app font themes",
                    "Nine Liquid Glass font packages now change the typeface everywhere, not only " +
                        "inside the plugin section. Each package is a complete theme that keeps the " +
                        "glass material and Control Center slider while applying one bundled face " +
                        "across the app; switching packages switches the whole-app font.",
                ),
                FeatureNote(
                    "Eight more bundled faces",
                    "Orbitron, Press Start 2P, VT323, Comic Neue, Cinzel, Inter, JetBrains Mono and " +
                        "Rubik join the Minecraft-inspired pixel face. All eight are open-source " +
                        "families bundled with their SIL Open Font License texts, so the font " +
                        "packages stay data-only and ship no font files of their own.",
                ),
                FeatureNote(
                    "Pick several plugin files at once",
                    "The plugin manager's file picker now takes more than one .gcplugin at a time. " +
                        "Every file you pick is read and shown to you first — which ones can be " +
                        "installed, and why the others cannot — and one confirmation installs them " +
                        "all. Installing still grants nothing: every permission starts off.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 47,
            versionName = "3.9.0",
            date = "2026-10-30",
            features = listOf(
                FeatureNote(
                    "Whole-app font themes",
                    "Nine Liquid Glass font packages now change the typeface everywhere, not only " +
                        "inside the plugin section. Each package is a complete theme that keeps the " +
                        "glass material and Control Center slider while applying one bundled face " +
                        "across the app; switching packages switches the whole-app font.",
                ),
                FeatureNote(
                    "Eight more bundled faces",
                    "Orbitron, Press Start 2P, VT323, Comic Neue, Cinzel, Inter, JetBrains Mono and " +
                        "Rubik join the Minecraft-inspired pixel face. All eight are open-source " +
                        "families bundled with their SIL Open Font License texts, so the font " +
                        "packages stay data-only and ship no font files of their own.",
                ),
                FeatureNote(
                    "Pick several plugin files at once",
                    "The plugin manager's file picker now takes more than one .gcplugin at a time. " +
                        "Every file you pick is read and shown to you first — which ones can be " +
                        "installed, and why the others cannot — and one confirmation installs them " +
                        "all. Installing still grants nothing: every permission starts off.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 44,
            versionName = "3.6.0",
            date = "2026-10-27",
            features = listOf(
                FeatureNote(
                    "A theme and dashboard schedule",
                    "Daily time windows can switch the plugin theme and the Home dashboard, and a " +
                        "per-game override wins while that game is running. A schedule is an override " +
                        "layer: when no window or game applies, the manual theme and Home-stats " +
                        "choice return unchanged.",
                ),
                FeatureNote(
                    "Active plugins at the top of Home",
                    "A compact strip names the plugins that are actually running, using the same " +
                        "enabled, suspended, quarantine and compatibility rules as the Plugins " +
                        "screen. It is absent when nothing is running and says so when the global " +
                        "plugin switch is on.",
                ),
                FeatureNote(
                    "Ten more data-only plugin packs",
                    "Night Shift, Colorblind Safe, Papercut, Minimal Vitals, Thermal Desk, Battery " +
                        "Badge, Cooldown Ladder, Exit Restore, Charger Boost and Stat Dictionary join " +
                        "the official set. They are JSON and image data read through the same codecs " +
                        "as every other package; none of them adds code, a shell, a network call or a " +
                        "permission the host does not already gate.",
                ),
                FeatureNote(
                    "Plugin search and appearance",
                    "Search installed plugins by name, id, developer, description or version. The " +
                        "plugin section also has its own font and text-size controls, including a " +
                        "bundled Minecraft-inspired pixel face, without changing the rest of the app.",
                ),
                FeatureNote(
                    "The plugin section follows your theme",
                    "The plugin manager, detail screen and automation history now use the theme the " +
                        "rest of GameCore is wearing. The safety switch, consent switches and removal " +
                        "dialog keep GameCore's own colours, so a plugin cannot restyle the controls " +
                        "that turn it off.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 43,
            versionName = "3.5.0",
            date = "2026-10-25",
            features = listOf(
                FeatureNote(
                    "Emulators, marked experimental",
                    "GameCore can recognise a set of emulators already installed on the device by " +
                        "package name, open one, and try to hand it a ROM. It does not include, " +
                        "download or install an emulator, and opening an emulator is not counted as " +
                        "a game launch.",
                ),
                FeatureNote(
                    "A ROM library that leaves the file in place",
                    "Pick a disc image or ROM with Android's document picker and confirm which " +
                        "system it belongs to. GameCore keeps a persisted document link and the " +
                        "metadata the provider exposes; it does not copy the file, and forgetting a " +
                        "row does not delete anything.",
                ),
                FeatureNote(
                    "Windows programs are open-only",
                    "A .exe can be filed in the library, but Winlator runs Windows programs inside " +
                        "its own container and exposes no supported way to receive a specific file. " +
                        "GameCore opens the container and says so instead of claiming the program ran.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 41,
            versionName = "3.19.0",
            date = "2026-10-24",
            features = listOf(
                FeatureNote(
                    "Display changes ask before they stay",
                    "Every display-size change GameCore makes now shows a fifteen-second countdown " +
                        "with Keep and Revert. Silence puts the previous size back, and a size left " +
                        "unconfirmed across a restart is recovered at launch instead of waiting for " +
                        "you to find the screen that set it.",
                ),
                FeatureNote(
                    "Recovery console",
                    "A display-recovery screen in Settings puts the panel back to its own size, " +
                        "confirms whether the elevated shell is reachable, and can be opened from the " +
                        "recovery notification when the app itself is hard to read.",
                ),
                FeatureNote(
                    "Frame-time attribution",
                    "Session reports now say what was happening around each frame-time spike — " +
                        "thermal throttling, a capped refresh rate, battery saver, load, temperature " +
                        "or a profile that did not fully apply — and name a spike nothing explains " +
                        "as unexplained.",
                ),
                FeatureNote(
                    "Session timeline and receipt",
                    "Every session now keeps a timeline of profile applies, thermal changes, refresh " +
                        "changes, power-saver transitions and frame-time spikes, and can render the " +
                        "report as a shareable PNG receipt.",
                ),
                FeatureNote(
                    "New-device migration",
                    "Backups carry an optional device snapshot. Restoring one shows where the file " +
                        "came from and names the refresh rates, display sizes and Android versions " +
                        "that may not mean the same thing on this device. Files written before this " +
                        "release still restore and read as unknown origin.",
                ),
                FeatureNote(
                    "Energy budget per game",
                    "The profile editor estimates a game's battery cost from its finished sessions — " +
                        "median percent per hour, how many sessions it rests on, and the playtime " +
                        "that leaves at the current level when the device is not charging.",
                ),
                FeatureNote(
                    "Network versus device attribution",
                    "Session reports compare frame-time spikes against two measured lanes — this " +
                        "device to the router, and the path beyond it — and say which one answered " +
                        "slowly at that moment, or that the network record does not support an " +
                        "explanation. No game server is contacted or claimed.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 40,
            versionName = "3.18.0",
            date = "2026-10-23",
            features = listOf(
                FeatureNote(
                    "Search the whole app",
                    "A search row under the Home header finds screens, features and settings by " +
                        "name or by what they do, and opens the result directly.",
                ),
                FeatureNote(
                    "Device Fitness Check",
                    "One checkup of the sensors, special permissions, display rate, thermal and " +
                        "power state, and the GPU. Each gap says what it costs, and every gap the " +
                        "device can close opens the Android settings page that closes it.",
                ),
                FeatureNote(
                    "Sensor calibration",
                    "A ten-second still capture of the gyroscope and accelerometer, the live trace " +
                        "while it runs, and then the bias, noise and drift those readings actually " +
                        "show.",
                ),
                FeatureNote(
                    "Frame-time percentiles",
                    "Session reports now show p95 and p99 frame times beside the average, recorded " +
                        "with the thermal status, power-saver state and refresh-capped state they " +
                        "were measured under.",
                ),
                FeatureNote(
                    "Thermal guard",
                    "GameCore warns once when the system starts throttling, using the platform's own " +
                        "explanation, and clears the warning when the device recovers. Hysteresis " +
                        "keeps a reading that bounces at the threshold from repeating the alert.",
                ),
                FeatureNote(
                    "Profile-apply diagnostics",
                    "The Games screen reports how the last profile application ended, so a profile " +
                        "that did not take effect is a named outcome instead of a silent miss.",
                ),
                FeatureNote(
                    "Plugin preview, rollback and quarantine",
                    "See what a plugin changes before installing it, roll back to the previous " +
                        "version in one tap, and quarantine a plugin that misbehaves — it is switched " +
                        "off with the reason kept, not uninstalled.",
                ),
                FeatureNote(
                    "A training plan from your own history",
                    "Aim Lab Home recommends today's run from the sessions and records you have " +
                        "actually made, and says in a sentence which figure earned the recommendation.",
                ),
                FeatureNote(
                    "Backups carry history, and history has a retention window",
                    "A backup now includes finished game sessions, Aim Lab runs and personal " +
                        "records. Restore merges them without deleting anything, and the retention " +
                        "setting removes sessions older than the window you choose.",
                ),
                FeatureNote(
                    "Accessibility options",
                    "Choose a target palette for Aim Lab, mirror its on-screen controls for a " +
                        "left-handed grip, and raise the minimum height of navigation rows, settings " +
                        "switches and overlay panel chips.",
                ),
                FeatureNote(
                    "Game detection exclusions",
                    "Choose which apps are never treated as a game, and pin the profile detection " +
                        "should use. Every enabled profile is still watched for the apps you leave " +
                        "alone.",
                ),
                FeatureNote(
                    "Custom aspect ratios",
                    "Save your own display shapes beside the four presets. A saved ratio appears as " +
                        "its own chip in the GamePill's Aspect tile and as a row in the profile editor.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 39,
            versionName = "3.17.0",
            date = "2026-10-22",
            features = listOf(
                FeatureNote(
                    "Tilt training for phones without a gyroscope",
                    "A phone with no gyroscope can now run the gyro challenge as Tilt training, " +
                        "read from the accelerometer. Bank the phone left or right in the plane of " +
                        "the screen to steer, and tip the top edge away from you to aim up. A phone " +
                        "that has a gyroscope is unchanged — it is still the input.",
                ),
                FeatureNote(
                    "Tilt runs stay apart from gyro records",
                    "An accelerometer cannot sense turning on the spot — gravity does not change " +
                        "when the phone rotates about itself — so a tilt run is filed under its own " +
                        "mode and never ranked against a gyro record. A device with neither sensor " +
                        "gets a plain explanation instead of a Start button.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 38,
            versionName = "3.16.0",
            date = "2026-10-22",
            features = listOf(
                FeatureNote(
                    "Themes can be made of glass",
                    "A plugin theme can now ask for a material instead of a flat colour: a " +
                        "translucent, glossy surface with a specular rim, a highlight that falls " +
                        "across the face and drifts slowly down it, and an iOS-style spring that " +
                        "settles a panel when it changes. On Android 12 and newer the backdrop " +
                        "behind a panel is blurred too.",
                ),
                FeatureNote(
                    "Glass Control Center",
                    "One slider for how much material the app is wearing. It scales the " +
                        "transparency, the gloss and the blur together, over a live panel drawn from " +
                        "the exact material you are about to save — so you can see it before you let " +
                        "go. Settings shows the row only while a theme with a material is active, and " +
                        "your Animations setting still wins: with animation off the material is drawn " +
                        "at rest, without the drift or the settle.",
                ),
                FeatureNote(
                    "Liquid Glass GameCore, rewritten",
                    "The iOS-inspired theme now asks for the material it was named after, with an " +
                        "Intensity control in the Control Center. It needs this version of GameCore, " +
                        "and Android 11 and below get the translucency, rim and gloss against a sharp " +
                        "backdrop — backdrop blur is an Android 12 feature, and the Control Center " +
                        "says so rather than calling it frosted.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 37,
            versionName = "3.15.0",
            date = "2026-10-21",
            features = listOf(
                FeatureNote(
                    "GameCore has five icons now",
                    "Settings → App icon shows the set: the Core mark, a one-colour Mono for " +
                        "themed-icon launchers, Glitch torn cyan-and-red, Neon's magenta reticle and " +
                        "Redline cut to a hard corner. Tapping one changes the icon your launcher " +
                        "shows — the real one, not a shortcut to it.",
                ),
                FeatureNote(
                    "Plugins can pick the icon",
                    "A plugin can ask for one of the five, and Settings shows which plugin is " +
                        "currently doing it with a one-tap Undo back to your own choice.",
                ),
                FeatureNote(
                    "Plugin artwork as a pinned icon",
                    "A plugin that brings an image of its own can offer it as a home-screen " +
                        "shortcut. Android will not let any app install a bitmap as its launcher icon, " +
                        "so this is the honest version of that: your launcher asks you to confirm, " +
                        "and GameCore's own icon is untouched.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 36,
            versionName = "3.14.0",
            date = "2026-10-21",
            features = listOf(
                FeatureNote(
                    "Themes can move now",
                    "A plugin theme can carry a glitch block: the screen tears into horizontal bands " +
                        "that slide sideways, fractures into one-pixel lines, throws block noise and " +
                        "drops a frame when the phone gets hot. The whole app is affected, text and " +
                        "panels alike — it is a live re-draw, not a colour filter.",
                ),
                FeatureNote(
                    "It reads the phone",
                    "With \"hardware reactive\" on, a busy device tears about twice as often and a " +
                        "throttling one adds a vertical frame drop. Turn it off and the effect runs on " +
                        "a fixed rhythm and costs no sensor reads at all.",
                ),
                FeatureNote(
                    "Animation settings still win",
                    "Settings → Animations → Off, or the system's remove-animations switch, suppresses " +
                        "every theme effect. A plugin asks for motion; it can never take it.",
                ),
                FeatureNote(
                    "Off by default",
                    "Nothing changes unless you install and select a theme that asks for it. " +
                        "Existing themes render exactly as they did.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 35,
            versionName = "3.13.0",
            date = "2026-10-20",
            features = listOf(
                FeatureNote(
                    "One tap, the full panel",
                    "Tapping the floating button now opens the control panel straight away — every tab, " +
                        "every control — instead of the small quick sheet. The sheet's toggles, sliders " +
                        "and session clock have not gone anywhere: a double tap on the button opens it.",
                ),
                FeatureNote(
                    "Or keep the sheet first",
                    "Settings → Overlay → Quick sheet has a switch for it. Off, a tap opens the small " +
                        "sheet first and the panel stays on its \"More\" button, exactly as before.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 34,
            versionName = "3.12.0",
            date = "2026-10-20",
            features = listOf(
                FeatureNote(
                    "App-wide colour",
                    "A switch under the vector hands the app's accent to the engine. On, every screen " +
                        "is tinted by what the device is doing right now, and a theme plugin keeps " +
                        "everything else it does but stops choosing the palette. Off, a plugin's " +
                        "colours win exactly as they always have.",
                ),
                FeatureNote(
                    "The engine runs the whole time",
                    "The Theme Engine now starts with the app instead of with its settings screen, so " +
                        "its colour is alive on every screen and the first recolour is a transition " +
                        "rather than a jump. Calibrating still drives it live; leaving the screen no " +
                        "longer stops it.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 33,
            versionName = "3.11.0",
            date = "2026-10-20",
            features = listOf(
                FeatureNote(
                    "Theme Engine",
                    "Settings → Theme Engine paints a live backdrop from this device's CPU, memory " +
                        "and temperature. Low load is a soft ice-blue drifting at half speed; a busy " +
                        "or warm device turns Aurora Violet; a hot or saturated one goes molten " +
                        "crimson and travels fastest of all.",
                ),
                FeatureNote(
                    "Calibrate it yourself",
                    "The calibration screen shows the vector in force — its mode, its exact " +
                        "rgb(r, g, b) value and its fluid velocity — beside the three readings it is " +
                        "drawn from. Flat sliders let you stand in for those readings and watch the " +
                        "backdrop answer, and the thresholds that decide each mode are adjustable.",
                ),
                FeatureNote(
                    "Save points",
                    "A calibration you like can be saved under a name and recalled later; save points " +
                        "are stored on this device and survive restarts.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 32,
            versionName = "3.10.0",
            date = "2026-10-20",
            features = listOf(
                FeatureNote(
                    "Sort your plugins",
                    "The plugin manager now has an Order control: by name, by date installed, or by " +
                        "version. By date puts the most recently installed or updated package first; by " +
                        "version puts the highest version number first. The order is only how the list " +
                        "is drawn — it changes nothing about which plugins run.",
                ),
                FeatureNote(
                    "Where the date comes from",
                    "A sideloaded plugin's date is when its file was written on this device — its install " +
                        "or update. A plugin bundled with GameCore has no file of its own, so it dates " +
                        "from when the app itself was installed.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 31,
            versionName = "3.9.1",
            date = "2026-10-20",
            features = listOf(
                FeatureNote(
                    "Graphics screen",
                    "Settings → Graphics now holds two standing device controls: a render resolution preset " +
                        "that runs the display below its own pixel count, and a frame-rate cap that sets the " +
                        "highest refresh the display may use. Both read the device back after every change " +
                        "and say so when the elevated shell is missing.",
                ),
                FeatureNote(
                    "What it cannot do",
                    "A game's textures, filtering and shaders live inside its own renderer, and GameCore does " +
                        "not claim to reach them. The screen changes what the display draws and says plainly " +
                        "where that stops.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 30,
            versionName = "3.9.0",
            date = "2026-10-15",
            features = listOf(
                FeatureNote(
                    "Background image",
                    "Pick a photo of your own to draw behind the app, under Settings → Appearance. GameCore " +
                        "keeps a resized copy in its own storage and dims it so text stays readable — you choose " +
                        "how much of the image shows through.",
                ),
                FeatureNote(
                    "Graphics Tuning plugin",
                    "A guide to the in-game graphics settings that actually move frame rate, with an in-game " +
                        "readout of frame rate, GPU load and temperature so you can check a change on your own " +
                        "device. It explains and measures — it cannot change a game's graphics for you.",
                ),
                FeatureNote(
                    "Redline skin",
                    "A red-on-black RedMagic-style look under Settings → Appearance: cut-corner cards, the " +
                        "pinwheel mark and a restyled home banner. Always dark, and off until you turn it on. " +
                        "A matching RedMagic theme plugin carries the colours for a plain install.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 29,
            versionName = "3.8.1",
            date = "2026-10-11",
            features = listOf(
                FeatureNote(
                    "Eight official plugins",
                    "A first set of GameCore-made plugins you can install from a file: a Nothing-OS-style " +
                        "theme, an anime-inspired pack, a sensitivity workspace, an automation-history view, " +
                        "a personal dashboard, a local advisor, a benchmark readout and a dashboard composer. " +
                        "Each is data GameCore reads — none runs code.",
                ),
                FeatureNote(
                    "Plugin settings you can change",
                    "A plugin can offer its own options — switches, choices and numbers — and GameCore stores " +
                        "and applies them for you. The controls live in GameCore; the plugin still runs nothing.",
                ),
                FeatureNote(
                    "Your automation history, shown by a plugin",
                    "A plugin you allow can display the record of automations GameCore has already run for you. " +
                        "It reads that history only to show it — it is handed none of your other data and runs " +
                        "no code of its own.",
                ),
                FeatureNote(
                    "Live readouts on plugin screens",
                    "Plugin screens and dashboard widgets can show figures GameCore already measures — frame " +
                        "rate, temperature and the like — each drawn by GameCore from data you have allowed.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 28,
            versionName = "3.8",
            date = "2026-10-08",
            features = listOf(
                FeatureNote(
                    "Plugins",
                    "Install a plugin from a file to restyle GameCore, see exactly what it asks for, and " +
                        "turn it on. A plugin is data GameCore reads, not code — it never runs inside " +
                        "GameCore and never gets a shell.",
                ),
                FeatureNote(
                    "Permission by permission",
                    "Every plugin lists exactly what it wants and you grant each item separately. A new " +
                        "plugin arrives switched off with nothing granted, and device settings need a " +
                        "second opt-in.",
                ),
                FeatureNote(
                    "Plugin themes",
                    "A plugin can supply colours, corner rounding and scale. Unreadable colour pairs are " +
                        "replaced automatically, and the Plugins screen always draws in GameCore's own " +
                        "theme — so the way back is never styled by the plugin you are turning off.",
                ),
                FeatureNote(
                    "On-screen plugin modules",
                    "A plugin can add a small readout that sits over your game beside the Game Pill — " +
                        "frame rate, temperature and the like. It cannot cover the screen and cannot take " +
                        "touches away from the game, and it only appears once you grant that plugin the " +
                        "overlay permission. Up to three at a time.",
                ),
                FeatureNote(
                    "One switch to stop them all",
                    "A single toggle on the Plugins screen stops every plugin at once, whatever each " +
                        "plugin's own switch says.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 27,
            versionName = "3.7.2",
            date = "2026-10-01",
            features = listOf(
                FeatureNote(
                    "Dock customisation",
                    "Rearrange the floating dock's buttons and choose which appear, saved per game.",
                ),
                FeatureNote(
                    "Quick actions on the dock",
                    "Put shortcuts to GameCore's existing controls on the dock for one-tap access in game.",
                ),
                FeatureNote(
                    "Revert settings mid-session",
                    "A card on Home lists what the active profile changed and puts any of it back without " +
                        "ending play.",
                ),
                FeatureNote(
                    "In-game point-trigger placement",
                    "Place a volume-key tap target by touching the spot on screen, without opening the app.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 25,
            versionName = "3.7.0",
            date = "2026-09-30",
            features = listOf(
                FeatureNote(
                    "Floating Dock",
                    "A small draggable dock over your game with a quick control panel; it snaps to the " +
                        "screen edge and can be turned on from Settings.",
                ),
                FeatureNote(
                    "Screen Extraction",
                    "Capture the current screen, crop a region, then save it or share it.",
                ),
                FeatureNote(
                    "Touch Sampling Monitor",
                    "See your device's real touch input rate live; it shows Unavailable when the " +
                        "hardware can't report it.",
                ),
                FeatureNote(
                    "Volume Button Point Trigger",
                    "Map a volume key to tap a saved screen point per game — single, double or hold; " +
                        "needs accessibility and Shizuku.",
                ),
                FeatureNote(
                    "What's New",
                    "This screen: see new features once on update, and browse all past updates any time.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 24,
            versionName = "3.6.1",
            date = "2026-09-29",
            features = listOf(
                FeatureNote(
                    "Network Stability Mode",
                    "A live read of the connection you play on — transport, signal, link speed and a " +
                        "stability window of ping and jitter, with anything unmeasurable shown as Unavailable.",
                ),
                FeatureNote(
                    "Advanced Performance HUD",
                    "A customisable heads-up display over FPS, CPU, GPU, RAM, temperature, battery and " +
                        "ping, as a compact line or an expanded card.",
                ),
                FeatureNote(
                    "Custom Overlay Modules",
                    "Turn individual overlay modules on and off, drag them to position and resize them, " +
                        "saved as an overlay layout per game.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 23,
            versionName = "3.6",
            date = "2026-09-28",
            features = listOf(
                FeatureNote(
                    "Instant Replay",
                    "A rolling video buffer that always holds the last 15–120 seconds of play, so you can " +
                        "save a moment after it has already happened; video only, on-device, no new permission.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 22,
            versionName = "3.5.4",
            date = "2026-09-26",
            features = listOf(
                FeatureNote(
                    "Config editor",
                    "Browse a game's own configuration files and edit one in place, shown as a diff and " +
                        "written atomically after you confirm, with automatic backups; needs Shizuku.",
                ),
                FeatureNote(
                    "Resolution override",
                    "A per-game render resolution set as a scale of the display's native size and cleared " +
                        "when the game leaves; needs Shizuku.",
                ),
                FeatureNote(
                    "Config backup, transfer and suggestions",
                    "Export and restore all configuration, share game profiles as a file, and draft a " +
                        "starting profile from what a game was actually measured doing.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 18,
            versionName = "3.5",
            date = "2026-09-23",
            features = listOf(
                FeatureNote(
                    "First-run setup wizard and Setup health",
                    "A guided setup that turns on only the permissions your chosen features need, plus a " +
                        "Settings screen listing each item's real state with a fix shortcut.",
                ),
                FeatureNote(
                    "Thermal auto-downshift",
                    "Per game, step the refresh rate down when the device runs hot and back up once it has " +
                        "stayed cool long enough.",
                ),
                FeatureNote(
                    "Network check",
                    "Per game, warn about a poor connection before and during play, reading transport, band " +
                        "and link speed without any location permission.",
                ),
                FeatureNote(
                    "Keep full performance under battery saver",
                    "Per game, hold full performance even under battery saver and put the saver's own " +
                        "behaviour back when the game exits.",
                ),
                FeatureNote(
                    "Redesigned overlay and themes",
                    "A floating button with real states and a quick sheet, a tabbed full panel, and Dark, " +
                        "Light or AMOLED themes with accent colours.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 6,
            versionName = "2.0",
            date = "2026-09-08",
            features = listOf(
                FeatureNote(
                    "Split control panel",
                    "The overlay panel can split into two plates pinned to opposite screen edges, keeping " +
                        "the game visible between them.",
                ),
                FeatureNote(
                    "Refresh rate from the panel",
                    "Switch between the rates the display actually advertises without leaving the game; a " +
                        "rate is reported only after it is read back and confirmed.",
                ),
                FeatureNote(
                    "Crosshair quick-select",
                    "Hold the crosshair tile to change its design and colour without opening a screen.",
                ),
                FeatureNote(
                    "CPU core affinity (experimental)",
                    "Choose which cores a game's process may run on; it may reduce stutter but never makes " +
                        "the device faster. Needs Shizuku.",
                ),
            ),
        ),
        ReleaseNote(
            versionCode = 1,
            versionName = "1.0",
            date = "2026-09-01",
            features = listOf(
                FeatureNote(
                    "First release",
                    "GameCore's gaming overlay, per-game profiles applied on launch and restored on exit, " +
                        "honest performance monitoring, and encrypted session history.",
                ),
            ),
        ),
    )
}
