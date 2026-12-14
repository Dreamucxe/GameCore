package com.gamecore.data.plugin

import android.content.Context
import com.gamecore.BuildConfig
import com.gamecore.core.common.IoDispatcher
import com.gamecore.core.common.TextSanitizer
import com.gamecore.core.plugin.ActiveDashboardWidget
import com.gamecore.core.plugin.ActiveIcon
import com.gamecore.core.plugin.ActiveOverlayModule
import com.gamecore.core.plugin.ActivePluginAutomation
import com.gamecore.core.plugin.ActiveTheme
import com.gamecore.core.plugin.ApiResult
import com.gamecore.core.plugin.AutomationHistoryRecord
import com.gamecore.core.plugin.DataScope
import com.gamecore.core.plugin.InstallOutcome
import com.gamecore.core.plugin.InstalledPlugin
import com.gamecore.core.plugin.LoadedPlugin
import com.gamecore.core.plugin.PluginAutomationHistoryStore
import com.gamecore.core.plugin.PluginGrant
import com.gamecore.core.plugin.PluginGroup
import com.gamecore.core.plugin.PluginGrouping
import com.gamecore.core.plugin.PluginInstallPlan
import com.gamecore.core.plugin.PluginManifest
import com.gamecore.core.plugin.PluginManifestCodec
import com.gamecore.core.plugin.PluginOrigin
import com.gamecore.core.plugin.PluginPackageLoader
import com.gamecore.core.plugin.PluginPermission
import com.gamecore.core.plugin.PluginPermissionGate
import com.gamecore.core.plugin.PluginPreviewResult
import com.gamecore.core.plugin.PluginPreviewState
import com.gamecore.core.plugin.PluginRegistry
import com.gamecore.core.plugin.PluginRuntimeState
import com.gamecore.core.plugin.PluginSection
import com.gamecore.core.plugin.PluginSections
import com.gamecore.core.plugin.RollbackOutcome
import com.gamecore.core.plugin.ScheduledTheme
import com.gamecore.core.plugin.content.AutomationEngine
import com.gamecore.core.plugin.content.AutomationRule
import com.gamecore.core.plugin.content.RulesCodec
import com.gamecore.core.plugin.dashboard.PluginDashboardCodec
import com.gamecore.core.plugin.dashboard.PluginDashboardWidget
import com.gamecore.core.plugin.overlay.PluginOverlayCodec
import com.gamecore.core.plugin.overlay.PluginOverlayModule
import com.gamecore.core.plugin.settings.PluginSettings
import com.gamecore.core.plugin.settings.PluginSettingsCodec
import com.gamecore.core.plugin.settings.PluginSettingsSchema
import com.gamecore.core.plugin.settings.SettingValue
import com.gamecore.core.plugin.theme.PluginTheme
import com.gamecore.core.plugin.theme.glassIntensityScale
import com.gamecore.core.plugin.icon.PluginIconArtwork
import com.gamecore.core.plugin.icon.PluginIconCodec
import com.gamecore.core.plugin.icon.PluginIconSpec
import com.gamecore.core.plugin.theme.PluginThemeCodec
import com.gamecore.core.plugin.ui.PluginScreen
import com.gamecore.core.plugin.ui.PluginScreensCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one place plugins are read from disk, and the only implementation of [PluginRegistry].
 *
 * Everything here follows from one rule: **a plugin is data that is re-validated every time it is
 * read.** Nothing is trusted because it was trusted before.
 *
 *  1. **A sideloaded plugin is stored as the original `.gcplugin` bytes**, not as a parsed manifest
 *     row, and every [refresh] re-runs [PluginPackageLoader.load] over those bytes. A file edited on
 *     disk between two launches — by a backup tool, a root shell, a half-finished write — is therefore
 *     rejected on the next start instead of being trusted from a cached manifest that no longer
 *     describes it.
 *  2. **A bundled plugin goes through the same codecs**, parsed out of `assets/plugins/<dir>/` rather
 *     than a zip. "We shipped it" is not a security property, and a bundled example that skipped
 *     validation would be the one package in the system nobody checks. The one memoised value is the
 *     digest of those immutable APK assets, and only for the exact version code and APK timestamp that
 *     produced it — a different build is a miss, and the manifest is still decoded on every launch.
 *  3. **The plugin id is validated before it becomes a file name.** The id *is* the file name, so an
 *     id that escapes the directory is a path traversal with the user's own storage on the other side
 *     of it. [TextSanitizer.validatePackageName] decides, and a failure is a refusal, never a cleanup.
 *  4. **No method throws.** Every risky step — a disk read, an unzip, a parse — is wrapped and
 *     degrades to a value: an absent plugin, an empty section list, a typed [InstallOutcome]. An
 *     exception escaping a plugin operation would take down the host, which is the single outcome this
 *     whole design exists to prevent. The wrapping is deliberately around the *non-suspending* calls
 *     only, so a coroutine cancellation still propagates as cancellation rather than being swallowed
 *     as a plugin failure.
 *  5. **Plugin text is sanitised where it enters [InstalledPlugin]**, not where it is drawn. The
 *     manifest codec already sanitised it once; doing it again here is the same both-boundaries rule
 *     [TextSanitizer] states for itself, and it means no composable has to remember.
 *  6. **Nothing is read in the constructor.** Hilt builds singletons on whichever thread asks first,
 *     which for a ViewModel dependency is the main thread, and opening the encrypted file is Keystore
 *     work. The flows start empty with [isLoaded] false until someone calls [refresh].
 *
 * The flows are the host's view of all of this; the bytes never leave this class. A ViewModel holding
 * the [PluginRegistry] interface can list, toggle, grant and remove — it cannot reach a package, a
 * shell or the grant store.
 */
@Singleton
class PluginRegistryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SecurePluginGrantStore,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val settings: PluginSettings,
    private val history: PluginAutomationHistoryStore,
) : PluginRegistry {

    private val installedState = MutableStateFlow<List<InstalledPlugin>>(emptyList())
    override val installed: StateFlow<List<InstalledPlugin>> = installedState.asStateFlow()

    /**
     * The user's own groups. Automatic permission and section groups are not stored here — they are
     * derived from [installedState] by [PluginGrouping.automatic] — so this flow never contains a
     * membership that a removed plugin could leave behind.
     */
    private val groupsState = MutableStateFlow<List<PluginGroup>>(emptyList())
    override val groups: StateFlow<List<PluginGroup>> = groupsState.asStateFlow()

    /** The custom groups have been read once. Mirrors [loadedState] for the group document only. */
    private var groupsLoaded = false

    private val activeThemeState = MutableStateFlow<ActiveTheme?>(null)
    override val activeTheme: StateFlow<ActiveTheme?> = activeThemeState.asStateFlow()

    /**
     * The scheduler's layer above the manual theme selection.
     *
     * In memory rather than in the grant store: the schedule itself is persisted, and re-resolving
     * it on the next launch is the correct behaviour. A stale override surviving a crash would be a
     * theme nobody asked for.
     */
    private val scheduledThemeState = MutableStateFlow<ScheduledTheme?>(null)

    private val activeIconState = MutableStateFlow<ActiveIcon?>(null)
    override val activeIcon: StateFlow<ActiveIcon?> = activeIconState.asStateFlow()

    private val iconOffersState = MutableStateFlow<List<ActiveIcon>>(emptyList())
    override val iconOffers: StateFlow<List<ActiveIcon>> = iconOffersState.asStateFlow()

    private val overlayModulesState = MutableStateFlow<List<ActiveOverlayModule>>(emptyList())
    override val activeOverlayModules: StateFlow<List<ActiveOverlayModule>> = overlayModulesState.asStateFlow()

    private val dashboardWidgetsState = MutableStateFlow<List<ActiveDashboardWidget>>(emptyList())
    override val activeDashboardWidgets: StateFlow<List<ActiveDashboardWidget>> =
        dashboardWidgetsState.asStateFlow()

    private val automationsState = MutableStateFlow<List<ActivePluginAutomation>>(emptyList())
    override val activeAutomations: StateFlow<List<ActivePluginAutomation>> =
        automationsState.asStateFlow()

    /**
     * Starts **on**, before the first read.
     *
     * Fail closed: until the store has been read we do not know whether the user revoked plugin
     * access, and the answer that cannot be wrong in a damaging direction is "revoked". [isLoaded] is
     * what a screen gates its content on, so this is not a value the user sees as a claim — it is the
     * value the gate would get if anything asked before the first [refresh].
     */
    private val killSwitchState = MutableStateFlow(true)
    override val killSwitchOn: StateFlow<Boolean> = killSwitchState.asStateFlow()

    private val loadedState = MutableStateFlow(false)
    override val isLoaded: StateFlow<Boolean> = loadedState.asStateFlow()

    /**
     * Decided by [publishSelectedTheme] when the answer is final, and by [reload] as a backstop.
     *
     * Separate from [loadedState] because the startup cover only needs to know what the first frame
     * will look like: once the selected theme has been read — or it is known that no plugin theme
     * applies — waiting for the other 267 plugins buys nothing visible.
     */
    private val appearanceReadyState = MutableStateFlow(false)
    override val appearanceReady: StateFlow<Boolean> = appearanceReadyState.asStateFlow()

    /**
     * Pure policy, no state, no Android — so it is constructed here rather than injected.
     *
     * The theme path asks this the same question every broker call asks, instead of reading the grant
     * map itself, because a second way of deciding "may this plugin act" is a second way of getting it
     * wrong.
     */
    private val gate = PluginPermissionGate()

    /**
     * Pure decision logic, no state and no Android, so it is constructed here like [gate]. Used only
     * to drop a plugin's malformed rules at resolve time; the host still re-validates nothing it did
     * not, because every fired action goes back through [gate] at the broker.
     */
    private val automationEngine = AutomationEngine()

    /** Serialises the read-modify-publish sequences; without it two toggles can publish out of order. */
    private val lock = Mutex()

    /**
     * The one previous package per plugin id.
     *
     * A plain [File] handle, not a directory read: constructing the registry must stay free of I/O for
     * the reason the class comment gives. The store creates the directory only when it records a
     * backup.
     */
    private val previousVersions = PluginPreviousVersionStore(
        File(File(context.filesDir, DIRECTORY_NAME), PREVIOUS_DIRECTORY_NAME),
    )

    /** Plugin id to its record. Held under [lock]; holds no bytes and no parsed sections. */
    private var records: Map<String, PluginRecord> = emptyMap()

    /** The APK's timestamp, memoised: it cannot change while this process is alive. */
    @Volatile
    private var apkModifiedOnce: Long? = null

    /**
     * One parsed theme, keyed by plugin id and the digest it came from.
     *
     * [publish] re-resolves the active theme on every state change, and resolving it means opening the
     * plugin's package and parsing its theme — so without this, flipping an unrelated switch would
     * cost an unzip. Keying on the digest is what keeps it honest: a plugin whose bytes changed is
     * re-parsed rather than served from memory.
     */
    private var themeCache: Pair<String, PluginTheme>? = null

    /**
     * Parsed overlay modules, keyed by plugin id and the digest they came from.
     *
     * [themeCache]'s reasoning, as a map because modules compose where themes arbitrate — there can be
     * three in force at once, and [publish] re-resolves all of them on every state change, so without
     * this a user flipping an unrelated switch would pay three unzips. Keyed on the digest for the same
     * reason: a plugin whose bytes changed is re-parsed rather than served from memory.
     */
    private var moduleCache: Map<String, PluginOverlayModule> = emptyMap()

    /**
     * Parsed widgets, keyed by plugin id and the digest they came from.
     *
     * [moduleCache]'s reasoning exactly, as a map of lists because a plugin may declare several
     * widgets and [publish] re-resolves all of them on every state change — without this a user
     * flipping an unrelated switch would pay an unzip per widget-bearing plugin. Keyed on the digest
     * so a plugin whose bytes changed is re-parsed rather than served stale, and cleared when the
     * kill switch goes on, for the same reason [resolveOverlayModules] clears [moduleCache].
     */
    private var widgetCache: Map<String, List<PluginDashboardWidget>> = emptyMap()

    // ------------------------------------------------------------------------------------ reading

    override suspend fun refresh() {
        withContext(io) {
            lock.withLock {
                // Pay the Keystore cost here, on the IO dispatcher, so the first grant a UI thread
                // reads back is a memory read rather than a keyset decrypt.
                store.preload()
                // The theme first, from the one plugin that supplies it, so the first frames after the
                // cover lifts are already themed; then the whole catalogue, which is what the plugin
                // list and the overlay/widget resolvers need. See [publishSelectedTheme].
                publishSelectedTheme()
                reload()
            }
        }
    }

    /**
     * Publishes the theme in force before the catalogue is scanned, or does nothing.
     *
     * The scan is what made a themed launch slow: it reads every manifest in the APK (and, on a cold
     * digest cache, every section file as well), and only then did [publish] set the theme. The theme
     * needs exactly one plugin's `theme.json`, so this resolves that one plugin first — two or three
     * asset reads — and publishes it. The full scan follows immediately and publishes the complete,
     * authoritative state; a theme that survives this first pass is the same value the scan will
     * produce, so it is not re-emitted.
     *
     * **This never publishes a theme the full pass would refuse.** It walks [resolveThemeFor]'s own
     * filter chain — the plugin must be installed, runnable, enabled, not suspended or quarantined,
     * hold `change_ui` in its grant, declare a theme, and the theme must parse (including the glass
     * control check). The only thing it skips is *finding* the plugin cheaply, and a wrong or stale
     * locator cannot substitute a plugin: the manifest is decoded and validated, and its id must match.
     *
     * **It touches one flow.** Only [activeThemeState] is set. [installed], [iconOffers], the overlay
     * and widget lists and the automation list stay empty until [reload] publishes them, and
     * [isLoaded] stays false, so nothing can mistake a one-plugin view for the whole catalogue. The
     * one consumer that reads [activeTheme] together with the catalogue — `GlassMaterialStore`, which
     * resolves a glass control through [sectionsOf] — keys on [isLoaded] and re-resolves when the
     * catalogue arrives.
     *
     * On a later [refresh] in the same process [records] is already populated, the scan is warm, and
     * this returns without doing anything: [reload] is the cheaper and authoritative path there.
     */
    private fun publishSelectedTheme() {
        if (records.isNotEmpty()) return
        val killSwitch = store.isSystemKillSwitchOn()
        // Published with the theme it guards: the two values come from the same store read, and a UI
        // that sees plugin colours should also see the switch that permits them.
        killSwitchState.value = killSwitch
        if (killSwitch) {
            // No plugin may style the app with the switch on, so the house theme is final. Waiting for
            // the scan would only delay a frame that cannot change.
            appearanceReadyState.value = true
            return
        }

        // The same selection order [resolveActiveTheme] uses: an explicit "GameCore's own theme"
        // from the scheduler wins over everything; a scheduled plugin is tried first and a manual
        // selection is the fallback if it does not resolve.
        val scheduled = scheduledThemeState.value
        if (scheduled == ScheduledTheme.Default) {
            // Nothing a plugin could add to the first frame; the house theme is the final answer.
            appearanceReadyState.value = true
            return
        }
        val targets = ArrayList<String>(2)
        (scheduled as? ScheduledTheme.Plugin)?.pluginId?.let { targets += it }
        store.selectedThemePluginId()?.let { if (it !in targets) targets += it }
        if (targets.isEmpty()) {
            // No selection: the house theme is the final answer.
            appearanceReadyState.value = true
            return
        }

        var unlocated = 0
        for (pluginId in targets) {
            val record = locateRecord(pluginId)
            if (record == null) {
                unlocated++
                continue
            }
            val plugin = record.toInstalledPlugin()
            val active = resolveThemeFor(record, plugin, killSwitch) ?: continue
            activeThemeState.value = active
            // A glass theme whose intensity control names a setting cannot be drawn final yet: the
            // control is resolved from `settings.json` by GlassMaterialStore, and that lookup goes
            // through the registry lock this scan is holding. Publishing the theme makes it appear;
            // leaving the flag to reload() keeps the cover up until the control is resolvable, so the
            // first uncovered frame is the finished one rather than a backdrop that pops in.
            if (active.theme.glass?.intensitySetting == null) {
                appearanceReadyState.value = true
            }
            return
        }
        // Every selected plugin was found and refused (disabled, ungranted, no theme, a theme that no
        // longer parses): the house theme is the final answer, exactly as the full pass will publish.
        // Only an id that could not be located leaves the question open — it may not be installed, or
        // the locator may be missing for this APK — so that case waits for [reload] rather than claim
        // an appearance that may be wrong.
        if (unlocated == 0) appearanceReadyState.value = true
    }

    /**
     * Finds one plugin's record without scanning the catalogue, or null.
     *
     * A sideloaded package is found by name, because its file name *is* its id. A bundled plugin is
     * found through [BundledPluginLocationCache] — the map the last full scan wrote, keyed to this
     * APK — because the id cannot be turned into the asset directory by any rule. Either way the
     * bytes are read through the normal reader, so the manifest is decoded, the id validated and the
     * declared sections checked exactly as in a scan; the id is then compared with the one asked for.
     *
     * When both a package and an asset hold the id, [preferred] decides, in the same order [reload]
     * uses (bundled read first, package second), so the fast pass cannot pick the copy the full pass
     * would not.
     */
    private fun locateRecord(pluginId: String): PluginRecord? {
        val packageFile = pluginDirectory()?.let { File(it, packageFileName(pluginId)) }
        val fromPackage = packageFile?.takeIf { it.isFile }?.let { runCatching { readPackage(it) }.getOrNull() }

        val stamp = bundledCacheStamp()
        val locations = stamp?.let { readBundledLocations(it) }.orEmpty()
        val directory = locations[pluginId]
        val fromAsset = if (directory != null) {
            val cachedDigest = stamp?.let { readBundledDigestCache(it) }?.get(directory)
            runCatching { readBundledPlugin(directory, cachedDigest) }.getOrNull()
                ?.record
                ?.takeIf { it.manifest.id == pluginId }
        } else if (locations.isEmpty()) {
            // No locator for this APK yet (the first launch after install or update): fall back to
            // reading manifests, which the full scan then learns the map from. A valid map that does
            // not contain the id means the plugin simply is not bundled, so there is nothing to scan.
            scanBundledManifests(pluginId)
        } else {
            null
        }

        return when {
            fromPackage == null -> fromAsset
            fromAsset == null -> fromPackage
            // reload() sees the asset record first and the package second, so ask the same question.
            preferred(fromAsset, fromPackage) === fromPackage -> fromPackage
            else -> fromAsset
        }
    }

    /**
     * Finds one bundled plugin without a locator, by reading manifests until one matches its id.
     *
     * The first launch after an install or an update has no locator for the new APK, and this is the
     * bridge to it: at most one manifest read per bundled plugin — small files, no section reads —
     * against the full scan's every section of every plugin. The scan that follows writes the locator,
     * so this cost is paid once per APK, not per launch. Null when no directory matches, which the
     * caller treats exactly like an absent plugin.
     */
    private fun scanBundledManifests(pluginId: String): PluginRecord? {
        val directories = runCatching { context.assets.list(ASSET_ROOT) }.getOrNull() ?: return null
        val stamp = bundledCacheStamp()
        val cached = stamp?.let { readBundledDigestCache(it) }.orEmpty()
        for (directory in directories) {
            val base = "$ASSET_ROOT/$directory"
            val bytes = readAsset("$base/${PluginPackageLoader.MANIFEST_ENTRY}") ?: continue
            val manifest = when (val decoded = PluginManifestCodec.decode(bytes.toString(Charsets.UTF_8))) {
                is PluginManifestCodec.Result.Parsed -> decoded.manifest
                is PluginManifestCodec.Result.Rejected -> continue
            }
            if (TextSanitizer.validatePackageName(manifest.id) == null) continue
            if (manifest.id != pluginId) continue
            // Found it: run the full admitted read for this one plugin, as the scan would.
            return runCatching { readBundledPlugin(directory, cached[directory]) }.getOrNull()?.record
        }
        return null
    }

    /**
     * Rescans both sources and republishes.
     *
     * A duplicate id is resolved by version first: the newer manifest is the installed plugin, so an
     * APK update that ships a newer bundled build is not held back by an older package on disk. On a
     * tie the sideloaded package wins, because it is the copy the user explicitly installed from the
     * curated index; the bundled asset is the fallback that reappears when that package is removed.
     * Neither copy can arrive without passing the loader and, for a market install, the index hash.
     */
    private suspend fun reload() {
        val scanned = LinkedHashMap<String, PluginRecord>()
        for (record in readBundled() + readSideloaded()) {
            val id = record.manifest.id
            val current = scanned[id]
            if (current == null || preferred(current, record) === record) scanned[id] = record
        }
        records = scanned
        if (!groupsLoaded) {
            groupsState.value = PluginGroupCodec.decode(store.pluginGroupsJson())
            groupsLoaded = true
        }
        publish()
        // Both flags after the publish, never before: isLoaded truthfully means "the flows are
        // published", and appearanceReady is the backstop for a launch where the fast pass could not
        // decide (a selection it could not locate). Setting it here means the cover is never held
        // past the full scan by a fast pass that failed to answer.
        loadedState.value = true
        appearanceReadyState.value = true
    }

    /**
     * Which of two records for the same id is the installed copy.
     *
     * Version is the user-visible fact, so it decides first. A tie is not resolved by scan order:
     * the package file is an explicit install and outranks the asset the APK happens to carry.
     */
    private fun preferred(current: PluginRecord, candidate: PluginRecord): PluginRecord {
        val byVersion = candidate.manifest.version.compareTo(current.manifest.version)
        return when {
            byVersion > 0 -> candidate
            byVersion < 0 -> current
            candidate.source is PluginSource.Package && current.source !is PluginSource.Package -> candidate
            else -> current
        }
    }

    /** Recomputes every flow from [records] plus the store. No package is opened except for a theme. */
    private fun publish() {
        val killSwitch = store.isSystemKillSwitchOn()
        val plugins = records.values.map { it.toInstalledPlugin() }.sortedWith(DISPLAY_ORDER)
        killSwitchState.value = killSwitch
        installedState.value = plugins
        activeThemeState.value = resolveActiveTheme(plugins, killSwitch, scheduledThemeState.value)
        val iconOffers = resolveIconOffers(plugins, killSwitch)
        iconOffersState.value = iconOffers
        activeIconState.value = resolveActiveIcon(iconOffers)
        overlayModulesState.value = resolveOverlayModules(plugins, killSwitch)
        dashboardWidgetsState.value = resolveDashboardWidgets(plugins, killSwitch)
        automationsState.value = resolveAutomations(plugins, killSwitch)
    }

    private fun PluginRecord.toInstalledPlugin(): InstalledPlugin {
        val id = manifest.id
        return InstalledPlugin(
            manifest = sanitised(manifest),
            sha256 = sha256,
            origin = origin,
            enabled = store.isEnabled(id),
            suspended = store.isSuspended(id),
            // The supervisor builds this string from a failure detail that can contain plugin text,
            // and it is drawn in a list row like any other untrusted name.
            suspensionDetail = store.suspensionDetail(id)?.let { TextSanitizer.sanitizeName(it, MAX_DETAIL_LENGTH) },
            grant = store.grantFor(id),
            installedAtMillis = installedAtMillis,
            quarantined = store.isQuarantined(id),
            quarantineDetail = store.quarantineDetail(id)
                ?.let { TextSanitizer.sanitizeName(it, MAX_DETAIL_LENGTH) },
            // Only a sideloaded package has bytes that a rollback can restore. The existence check is
            // one stat per sideloaded plugin on each publish, which is cheaper than a flow of its own
            // and keeps "the action is shown only when a backup exists" literally true.
            canRollback = origin == PluginOrigin.SIDELOADED && previousVersions.has(id),
        )
    }

    /**
     * Re-sanitises the four strings the UI draws, with the same caps the manifest codec applied.
     *
     * A name that sanitises away to nothing falls back to the id, because §24's honest-UI rule cuts
     * both ways: a row the user cannot identify is no better than a row that lies.
     */
    private fun sanitised(manifest: PluginManifest): PluginManifest = manifest.copy(
        name = TextSanitizer.sanitizeName(manifest.name, MAX_NAME_LENGTH).ifEmpty { manifest.id },
        developer = TextSanitizer.sanitizeName(manifest.developer, MAX_DEVELOPER_LENGTH),
        description = TextSanitizer.sanitizeMultiline(manifest.description, MAX_DESCRIPTION_LENGTH),
        changelog = TextSanitizer.sanitizeMultiline(manifest.changelog, MAX_CHANGELOG_LENGTH),
    )

    // ------------------------------------------------------------------------------------ bundled

    /**
     * Reads every bundled plugin, a few directories at a time.
     *
     * The work is per-directory and independent — open a manifest, maybe read its sections, hash them,
     * parse — and AssetManager holds its native lock only for the lookup, so several readers overlap
     * the inflation, the hashing and the JSON parsing instead of queueing them behind one another. On
     * the cold path that is more than a thousand serial calls; on the warm one it is 268 manifest
     * reads. Four at a time keeps the phone's storage and the allocator comfortable.
     *
     * Order is fixed, not inherited from completion: the directories are sorted before the fan-out and
     * read back in that order, so the record list, the [`preferred`] fold in [reload] and the two cache
     * files are the same on every launch. Nothing is shared between the workers — each returns its own
     * read and the maps are built on this thread from those results. Cancellation is left alone: the
     * `runCatching` wraps only the non-suspending reader, never [`withPermit`](Semaphore.withPermit).
     */
    private suspend fun readBundled(): List<PluginRecord> = coroutineScope {
        val directories = runCatching { context.assets.list(ASSET_ROOT) }.getOrNull() ?: emptyArray()
        val stamp = bundledCacheStamp()
        val cached = stamp?.let(::readBundledDigestCache).orEmpty()
        val apkMillis = apkModifiedMillis()
        val ordered = directories.sortedArray()
        val permits = Semaphore(SCAN_PARALLELISM)

        val reads = ordered.map { directory ->
            async(io) {
                permits.withPermit {
                    runCatching { readBundledPlugin(directory, cached[directory], apkMillis) }.getOrNull()
                }
            }
        }
        val results = reads.awaitAll()

        val computed = LinkedHashMap<String, String>()
        val records = ArrayList<PluginRecord>(results.size)
        results.forEachIndexed { index, read ->
            if (read == null) return@forEachIndexed
            records += read.record
            if (read.digestComputed) computed[ordered[index]] = read.record.sha256
        }

        if (stamp != null && computed.isNotEmpty()) {
            // Drop entries for directories the APK no longer carries; keep the hit ones untouched.
            writeBundledDigestCache(stamp, cached.filterKeys { it in directories } + computed)
        }
        if (stamp != null && directories.isNotEmpty()) {
            // Only when the enumeration worked and found something: a transient empty listing must
            // never overwrite a good locator with an empty map, which would cost every later launch
            // the manifest scan this file exists to avoid.
            writeBundledLocations(stamp, records.associate { it.manifest.id to it.source })
        }
        records
    }

    /**
     * Remembers which asset directory holds each bundled plugin, keyed by the same APK stamp as the
     * digest cache and stored beside it.
     *
     * The id cannot be mapped to its directory by a rule: most of the bundled art packs keep an id
     * (`…gamecore.aic.art100026`) that is nothing like the directory they ship in
     * (`aic-100026-studies-of-pierre-renoir-his-mother`). So the one thing a fast startup needs — the
     * location of the plugin whose theme is in force — is remembered from the last full scan rather
     * than guessed. It is a locator, not a trust: the manifest read through it is still decoded and
     * validated, and its id is checked against the one asked for, so a stale entry can only fail to
     * find a plugin, never substitute one.
     */
    private fun writeBundledLocations(stamp: BundledPluginDigestCache.Stamp, sources: Map<String, PluginSource>) {
        val locations = sources.mapNotNull { (id, source) ->
            val directory = (source as? PluginSource.Asset)?.base?.substringAfterLast('/') ?: return@mapNotNull null
            id to directory
        }.toMap()
        writeLocationCache(stamp, locations)
    }

    /** The locator cache keeps its own stamp type; this is the one place the two meet. */
    private fun BundledPluginDigestCache.Stamp.forLocationCache(): BundledPluginLocationCache.Stamp =
        BundledPluginLocationCache.Stamp(versionCode, apkMillis)

    private fun readBundledLocations(stamp: BundledPluginDigestCache.Stamp): Map<String, String> =
        runCatching {
            val file = locationCacheFile()
            if (!file.isFile || file.length() > MAX_LOCATION_CACHE_BYTES) return@runCatching emptyMap()
            BundledPluginLocationCache.parse(file.readText(), stamp.forLocationCache())
        }.getOrDefault(emptyMap())

    private fun writeLocationCache(stamp: BundledPluginDigestCache.Stamp, locations: Map<String, String>) {
        runCatching {
            val file = locationCacheFile()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(BundledPluginLocationCache.format(stamp.forLocationCache(), locations))
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText())
                temp.delete()
            }
        }
    }

    private fun locationCacheFile(): File = File(context.filesDir, BundledPluginLocationCache.FILE_NAME)

    /**
     * Reads one `assets/plugins/<directory>/` as a plugin, or null.
     *
     * Null for every failure, including a declared section whose file is missing — the same structural
     * disagreement [PluginPackageLoader] rejects a zip for. A broken bundled plugin simply does not
     * appear, because there is nothing the user could do about one, and `BundledPluginsTest` is the
     * gate that stops a broken one shipping in the first place.
     *
     * [cachedDigest] is used only when it was stored for this exact APK stamp. In that case the section
     * bytes are the ones already hashed, so the digest is reused and the manifest is still decoded and
     * validated below. A hit skips only the thousands of section reads that made startup slow; any
     * doubt about the APK has already invalidated the cache before this function is called.
     */
    private fun readBundledPlugin(directory: String, cachedDigest: String?, apkMillis: Long = apkModifiedMillis()): BundledRead? {
        val base = "$ASSET_ROOT/$directory"
        val manifestBytes = readAsset("$base/${PluginPackageLoader.MANIFEST_ENTRY}") ?: return null
        val manifest = when (val decoded = PluginManifestCodec.decode(manifestBytes.toString(Charsets.UTF_8))) {
            is PluginManifestCodec.Result.Parsed -> decoded.manifest
            is PluginManifestCodec.Result.Rejected -> return null
        }
        if (TextSanitizer.validatePackageName(manifest.id) == null) return null

        val digest: String
        if (cachedDigest != null) {
            digest = cachedDigest
        } else {
            val entries = mutableListOf(PluginPackageLoader.MANIFEST_ENTRY to manifestBytes)
            for (section in manifest.declares) {
                val sectionEntries = bundledSectionEntries(base, section)
                if (sectionEntries.isEmpty()) return null
                entries += sectionEntries
            }
            digest = digestOf(entries)
        }
        return BundledRead(
            record = PluginRecord(
                manifest = manifest,
                sha256 = digest,
                source = PluginSource.Asset(base),
                // A bundled plugin has no file of its own; the APK it arrived in is the only date there is.
                installedAtMillis = apkMillis,
            ),
            digestComputed = cachedDigest == null,
        )
    }

    /** One bundled read, plus whether its digest had to be computed rather than read from the cache. */
    private data class BundledRead(
        val record: PluginRecord,
        val digestComputed: Boolean,
    )

    /**
     * The cache key, or null when the platform cannot give a stable APK date.
     *
     * A zero date is not evidence of anything, and treating it as a key would let two different APKs
     * share a cache. The version code is included beside it because an in-place reinstall can preserve
     * a file timestamp, while a published update always changes the version code.
     */
    private fun bundledCacheStamp(): BundledPluginDigestCache.Stamp? {
        val apkMillis = apkModifiedMillis()
        if (apkMillis <= 0L) return null
        return BundledPluginDigestCache.Stamp(BuildConfig.VERSION_CODE, apkMillis)
    }

    /**
     * Where the digest cache lives: `filesDir`, not `cacheDir`.
     *
     * The cache exists so a launch does not re-read and re-hash 4 MB of assets, and `cacheDir` defeats
     * that intent: the platform is free to delete it whenever storage runs low, and this app runs on
     * phones that often sit near full. An eviction is silent here — the write path is best-effort, so
     * the next launch simply finds no file and pays the whole cold scan again. `filesDir` is not
     * evicted, and the class [BundledPluginDigestCache] is still only a cache: the stamp below (version
     * code plus APK date) makes every file from another build a miss, and a manifest is still decoded
     * and validated on every launch regardless of what a digest line says.
     */
    private fun digestCacheFile(): File = File(context.filesDir, BundledPluginDigestCache.FILE_NAME)

    private fun readBundledDigestCache(stamp: BundledPluginDigestCache.Stamp): Map<String, String> =
        runCatching {
            val file = digestCacheFile()
            if (!file.isFile || file.length() > MAX_DIGEST_CACHE_BYTES) return@runCatching emptyMap()
            BundledPluginDigestCache.parse(file.readText(), stamp)
        }.getOrDefault(emptyMap())

    /** Best-effort and atomic: a failed write leaves the previous cache in place and changes nothing. */
    private fun writeBundledDigestCache(
        stamp: BundledPluginDigestCache.Stamp,
        digests: Map<String, String>,
    ) {
        runCatching {
            val file = digestCacheFile()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(BundledPluginDigestCache.format(stamp, digests))
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText())
                temp.delete()
            }
        }
    }

    /**
     * Every asset that makes up one bundled section, as `path to bytes`, sorted by path.
     *
     * Two layouts are accepted, because both are already shipped and neither is worth a migration:
     *
     *  - **One flat file.** A section whose package prefix is a directory (`screens/`) is normally
     *    carried as `screens.json` beside the manifest. That is how every bundled pack before 5.7
     *    lays its `screens` and `rules` out, and it stays the simplest thing to read in a text editor.
     *  - **A real directory.** `widgets/` holds one file per widget because [PluginDashboardCodec]
     *    parses one widget per file, and the multi-widget packs need every one of them. A directory
     *    is used when it exists; the flat fallback is only consulted when it does not.
     *
     * Sorting is part of the contract: [digestOf] hashes these paths' bytes in order, and a digest
     * that changed with the asset manager's listing order would make one build look like two.
     *
     * The `entryPrefix` itself decides whether a listing is even possible. A prefix without a trailing
     * slash (`theme.json`, `icon.json`, `settings.json`, `pill.json`) names one file and can never be a
     * directory, so it is read directly — 530 of the 785 listings a flat bundled inventory used to
     * make were these probes, and each was a binder call that could only come back empty. Only a
     * trailing-slash prefix (`screens/`, `widgets/`, …) has two layouts, and there the directory still
     * wins over the flat `<name>.json`, exactly as before.
     */
    private fun bundledSectionEntries(base: String, section: PluginSection): List<Pair<String, ByteArray>> {
        val prefix = section.entryPrefix
        if (!prefix.endsWith("/")) {
            return listOfNotNull(readAsset("$base/$prefix")?.let { prefix to it })
        }
        val directory = prefix.trimEnd('/')
        val names = runCatching { context.assets.list("$base/$directory") }.getOrNull()
            ?.filter { it.endsWith(".json") }
            ?.sorted()
            .orEmpty()
        if (names.isNotEmpty()) {
            return names.mapNotNull { name ->
                readAsset("$base/$directory/$name")?.let { "$directory/$name" to it }
            }
        }
        val flat = bundledEntryName(section)
        return listOfNotNull(readAsset("$base/$flat")?.let { flat to it })
    }

    /**
     * Where a single-file bundled section lives.
     *
     * A bundled plugin is loose files inside the APK rather than a zip, so a section whose package
     * prefix is a directory (`rules/`) is carried as one file named for the section (`rules.json`).
     * The alternative — shipping real zips in `assets/` — would mean the plugins GameCore itself
     * ships are the only ones a developer cannot read with a text editor.
     */
    private fun bundledEntryName(section: PluginSection): String {
        val prefix = section.entryPrefix
        return if (prefix.endsWith("/")) prefix.trimEnd('/') + ".json" else prefix
    }

    /**
     * SHA-256 over the manifest bytes and each section's bytes, in sorted path order.
     *
     * A bundled plugin has no package to hash, and a plugin may never state its own digest, so this is
     * computed over exactly what was read. Sorted by path so the value does not depend on the order
     * the asset manager happened to list files in — a digest that changes between two runs of the same
     * build would be worse than none, because the install screen and the marketplace both treat it as
     * an identity. Lowercase hex, as [PluginPackageLoader] writes it.
     */
    private fun digestOf(entries: List<Pair<String, ByteArray>>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        entries.sortedBy { it.first }.forEach { digest.update(it.second) }
        val bytes = digest.digest()
        val out = StringBuilder(bytes.size * 2)
        for (byte in bytes) {
            val value = byte.toInt() and 0xff
            out.append(HEX[value ushr 4]).append(HEX[value and 0x0f])
        }
        return out.toString()
    }

    /** One asset, under the loader's own per-entry ceiling. Null if absent or over the cap. */
    private fun readAsset(path: String): ByteArray? = runCatching {
        context.assets.open(path).use { readCapped(it, PluginPackageLoader.MAX_ENTRY_BYTES) }
    }.getOrNull()

    /**
     * Reads at most [maxBytes], returning null the moment that is exceeded.
     *
     * The declared length of anything outside the APK's own files is not trusted, so the cap is
     * applied to what is actually read rather than to a size field.
     */
    private fun readCapped(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(READ_CHUNK_BYTES)
        var total = 0
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(chunk, 0, read)
        }
        return out.toByteArray()
    }

    // ------------------------------------------------------------------------------------ sideloaded

    private fun readSideloaded(): List<PluginRecord> {
        val directory = pluginDirectory() ?: return emptyList()
        val files = runCatching { directory.listFiles() }.getOrNull() ?: emptyArray()
        return files
            .filter { it.isFile && it.name.endsWith(PACKAGE_EXTENSION) }
            .mapNotNull { runCatching { readPackage(it) }.getOrNull() }
    }

    /**
     * Re-validates one stored package.
     *
     * The file name has to match the id inside the manifest, because the name is the identity
     * [remove] deletes by: a file whose manifest says something else would leave `remove` deleting the
     * wrong plugin, or nothing at all. A package that fails the loader is dropped from the list
     * rather than kept as a broken row — the bytes stay on disk, so nothing is destroyed by a bad read.
     */
    private fun readPackage(file: File): PluginRecord? {
        val loaded = loadPackage(file) ?: return null
        if (file.name != packageFileName(loaded.manifest.id)) return null
        return PluginRecord(
            manifest = loaded.manifest,
            sha256 = loaded.sha256,
            source = PluginSource.Package(file),
            // When the package was written: install time, or the moment an update replaced the file.
            installedAtMillis = file.lastModified().coerceAtLeast(0L),
        )
    }

    /**
     * The APK's last-modified time, read once per process.
     *
     * Bundled plugins have no file of their own, so this is the only honest date for them: when the
     * app they ship inside was installed or last updated. A platform that cannot report it yields 0,
     * which the manager treats as "no date" rather than as 1970.
     */
    private fun apkModifiedMillis(): Long = apkModifiedOnce ?: runCatching {
        File(context.applicationInfo.sourceDir).lastModified().coerceAtLeast(0L)
    }.getOrDefault(0L).also { apkModifiedOnce = it }

    private fun loadPackage(file: File): LoadedPlugin? {
        // Checked before the read, not after: the point of the cap is not holding the bytes at all.
        if (file.length() > PluginPackageLoader.MAX_PACKAGE_BYTES) return null
        return when (val result = PluginPackageLoader.load(file.readBytes())) {
            is PluginPackageLoader.Result.Loaded -> result.plugin
            is PluginPackageLoader.Result.Rejected -> null
        }
    }

    private fun pluginDirectory(): File? {
        val directory = File(context.filesDir, DIRECTORY_NAME)
        if (directory.exists()) return directory
        return if (runCatching { directory.mkdirs() }.getOrDefault(false)) directory else null
    }

    /** The id is the file name, which is why [install] validates it as a package name first. */
    private fun packageFileName(pluginId: String): String = "$pluginId$PACKAGE_EXTENSION"

    // ------------------------------------------------------------------------------------ install

    override suspend fun install(bytes: ByteArray, origin: PluginOrigin): InstallOutcome =
        withContext(io) { lock.withLock { installLocked(bytes, origin) } }

    private suspend fun installLocked(bytes: ByteArray, origin: PluginOrigin): InstallOutcome {
        if (origin == PluginOrigin.BUNDLED) {
            // A bundled plugin's bytes are covered by the app's own signature because they are inside
            // the APK. Writing a file and labelling it bundled would claim a property it cannot have,
            // and would hand the user a row they are told cannot be removed.
            return InstallOutcome.StorageFailed("a bundled plugin ships inside the app and is not installed")
        }

        val loaded = when (val result = PluginPackageLoader.load(bytes)) {
            is PluginPackageLoader.Result.Rejected ->
                return InstallOutcome.Rejected(result.reason, result.detail.takeIf { it.isNotEmpty() })
            is PluginPackageLoader.Result.Loaded -> result.plugin
        }

        val manifest = loaded.manifest
        if (!manifest.compatibility.isRunnable) return InstallOutcome.Incompatible(manifest.compatibility)

        // The manifest codec already validated the id; this is the check that matters for *storage*,
        // stated where the id turns into a path.
        val id = TextSanitizer.validatePackageName(manifest.id)
            ?: return InstallOutcome.Rejected(
                PluginPackageLoader.Reason.UNSAFE_PATH,
                "the plugin id cannot be used as a file name",
            )

        // A bundled plugin may be replaced by a package the user installs from the curated index.
        // The bundled asset stays in the APK and wins again if that package is removed, but while the
        // package exists it is the installed copy — the same rule [reload] applies. Refuse a package
        // older than the bundled copy instead of writing bytes that the next scan would ignore.
        val bundled = records[id]
        if (bundled != null &&
            bundled.origin == PluginOrigin.BUNDLED &&
            bundled.manifest.version > manifest.version
        ) {
            return InstallOutcome.Rejected(
                PluginPackageLoader.Reason.DUPLICATE_ENTRY,
                "the bundled copy (${bundled.manifest.versionName}) is newer than this package",
            )
        }

        val replaced = installedState.value.firstOrNull { it.id == id }
        val replacedRecord = records[id]
        val directory = pluginDirectory()
            ?: return InstallOutcome.StorageFailed("the plugin directory could not be created")

        // Keep exactly one previous package, copied before the current file is overwritten. When the
        // copy cannot be made, any older backup is dropped rather than left to claim it is the
        // immediate previous version: a rollback that restores the wrong bytes is worse than no
        // rollback action at all.
        val backupStored = replacedRecord != null &&
            replacedRecord.origin == PluginOrigin.SIDELOADED &&
            backupCurrent(replacedRecord)
        if (!backupStored) previousVersions.clear(id)

        when (val written = writePackage(File(directory, packageFileName(id)), bytes)) {
            is WriteResult.Written -> Unit
            is WriteResult.Failed -> {
                // Nothing was overwritten, so the backup taken above is the currently installed
                // version rather than a previous one. Drop it instead of offering a no-op rollback.
                if (backupStored) previousVersions.clear(id)
                return InstallOutcome.StorageFailed(written.detail)
            }
        }

        // Installing is deliberately not consenting: no grant, switched off, and any suspension left
        // over from a previous version of the same id cleared so the new bytes start from a clean
        // state the user is asked about on the detail screen. A quarantine is deliberately *not*
        // cleared: it is the user's (or supervisor's) persistent stop, and an update does not earn it
        // back. Releasing it stays an explicit act.
        store.clearGrant(id)
        store.setEnabled(id, false)
        store.clearSuspension(id)

        // Rescan rather than append the manifest we just parsed, so what the caller is handed is what
        // the loader reads back off disk. A half-written file fails here instead of appearing
        // installed.
        reload()

        val stored = installedState.value.firstOrNull { it.id == id }
            ?: return InstallOutcome.StorageFailed("the stored package could not be read back")
        return InstallOutcome.Installed(stored, replaced)
    }

    /**
     * Copies the currently installed package into the previous-version slot.
     *
     * Only a sideloaded package has a file to copy. The size is checked against the loader's cap
     * before reading, so a file tampered with on disk cannot make this allocate an unbounded array.
     * A failure here is reported as false and the caller removes any stale backup; the install itself
     * still proceeds.
     */
    /**
     * Validates [bytes] without writing anything.
     *
     * It runs the same loader the install path runs, so a preview cannot accept a package an install
     * would refuse (or vice versa). The installed/records snapshot is taken under the lock; parsing
     * happens outside it, the same rule [sectionsOf] follows.
     */
    override suspend fun previewInstall(bytes: ByteArray): PluginPreviewResult = withContext(io) {
        val loaded = when (val result = PluginPackageLoader.load(bytes)) {
            is PluginPackageLoader.Result.Rejected ->
                return@withContext PluginPreviewResult.Refused(
                    result.reason,
                    result.detail.takeIf { it.isNotEmpty() },
                )
            is PluginPackageLoader.Result.Loaded -> result.plugin
        }
        val manifest = loaded.manifest
        val id = TextSanitizer.validatePackageName(manifest.id)
            ?: return@withContext PluginPreviewResult.Refused(
                PluginPackageLoader.Reason.UNSAFE_PATH,
                "the plugin id cannot be used as a file name",
            )
        val (existing, bundled) = lock.withLock {
            installedState.value.firstOrNull { it.id == id } to
                (records[id]?.origin == PluginOrigin.BUNDLED)
        }
        PluginPreviewResult.Ready(
            PluginPreviewState(
                plan = PluginInstallPlan.from(manifest, loaded.sha256),
                sizeBytes = bytes.size.toLong(),
                replaces = existing,
                replacingBundled = bundled,
            ),
        )
    }

    /**
     * Restores the one previous package for [pluginId] through [installLocked].
     *
     * No special write path exists for rollback: the old bytes go back through the same loader, the
     * same compatibility check, the same storage write and the same grant reset as any install. The
     * normal install path then backs up the version being replaced, so the action remains a true
     * one-step toggle.
     */
    override suspend fun rollback(pluginId: String): RollbackOutcome = withContext(io) {
        lock.withLock {
            val installedCopy = installedState.value.firstOrNull { it.id == pluginId }
                ?: return@withLock RollbackOutcome.NoPreviousVersion
            if (installedCopy.origin == PluginOrigin.BUNDLED) {
                return@withLock RollbackOutcome.NoPreviousVersion
            }
            val bytes = previousVersions.read(pluginId)
                ?: return@withLock RollbackOutcome.NoPreviousVersion
            when (val outcome = installLocked(bytes, PluginOrigin.SIDELOADED)) {
                is InstallOutcome.Installed -> RollbackOutcome.Restored(outcome.plugin, outcome.replaced)
                else -> RollbackOutcome.Failed(outcome)
            }
        }
    }

    /**
     * Persistently stops a plugin and records why.
     *
     * The plugin is switched off in the same write so the manager cannot show an enabled switch beside
     * a quarantined badge. Its grant is left intact: releasing restores the plugin's ability to run,
     * but it stays off until the user turns it back on, so a release cannot silently restart anything.
     */
    override suspend fun quarantine(pluginId: String, detail: String?) {
        withContext(io) {
            lock.withLock {
                if (!records.containsKey(pluginId)) return@withLock
                store.quarantine(pluginId, detail)
                store.setEnabled(pluginId, false)
                store.clearSuspension(pluginId)
                publish()
            }
        }
    }

    /** Clears the persistent stop. The plugin remains off; enabling it is a separate user action. */
    override suspend fun releaseQuarantine(pluginId: String) {
        withContext(io) {
            lock.withLock {
                if (!records.containsKey(pluginId)) return@withLock
                store.releaseQuarantine(pluginId)
                store.clearSuspension(pluginId)
                publish()
            }
        }
    }

    private fun backupCurrent(record: PluginRecord): Boolean {
        val source = record.source as? PluginSource.Package ?: return false
        return runCatching {
            if (!source.file.isFile || source.file.length() > PluginPackageLoader.MAX_PACKAGE_BYTES) {
                return false
            }
            previousVersions.record(record.manifest.id, source.file.readBytes())
        }.getOrDefault(false)
    }

    private fun writePackage(file: File, bytes: ByteArray): WriteResult = try {
        file.writeBytes(bytes)
        WriteResult.Written
    } catch (error: IOException) {
        // Storage full, the directory removed under us, or a filesystem that refused the write.
        WriteResult.Failed(error.javaClass.simpleName)
    } catch (error: SecurityException) {
        // A device whose app-private directory is not writable at all.
        WriteResult.Failed(error.javaClass.simpleName)
    }

    override suspend fun remove(pluginId: String): Boolean = withContext(io) {
        lock.withLock {
            val record = records[pluginId] ?: return@withLock false
            val file = when (val source = record.source) {
                // Nothing on disk to delete: a bundled plugin can only be switched off.
                is PluginSource.Asset -> return@withLock false
                is PluginSource.Package -> source.file
            }
            val deleted = runCatching { file.delete() }.getOrDefault(false)
            if (!deleted && file.exists()) return@withLock false

            // The grant, the namespace and the flags go with the file. Leaving a grant behind would
            // mean reinstalling the same id silently inherits consent the user gave to other bytes.
            store.clearGrant(pluginId)
            store.clearNamespace(pluginId)
            store.setEnabled(pluginId, false)
            store.clearSuspension(pluginId)
            store.releaseQuarantine(pluginId)
            previousVersions.clear(pluginId)
            if (store.selectedThemePluginId() == pluginId) store.setSelectedThemePluginId(null)
            if (store.selectedIconPluginId() == pluginId) store.setSelectedIconPluginId(null)
            forgetPluginFromGroups(pluginId)

            reload()
            true
        }
    }

    // ------------------------------------------------------------------------------------ state

    override suspend fun setEnabled(pluginId: String, enabled: Boolean) {
        withContext(io) {
            lock.withLock {
                if (!records.containsKey(pluginId)) return@withLock
                // A quarantined plugin never loads, so recording "enabled" would leave the switch on
                // while the plugin is stopped — the exact state the manager's honesty rule forbids.
                // Release is the only way out, and it leaves the plugin off for the user to start.
                if (enabled && store.isQuarantined(pluginId)) return@withLock
                store.setEnabled(pluginId, enabled)
                // Switching a plugin back on is the user's "try again": the supervisor's suspension is
                // a this-run observation, and keeping it would leave them toggling a switch that does
                // nothing. §32 — no dead taps.
                if (enabled) store.clearSuspension(pluginId)
                publish()
            }
        }
    }

    override suspend fun grant(pluginId: String, grant: PluginGrant) {
        withContext(io) {
            lock.withLock {
                val record = records[pluginId] ?: return@withLock
                // Stored under the record's id rather than the one the grant object carries, so a
                // grant built for one plugin cannot be written into another's slot.
                store.saveGrant(grant.copy(pluginId = record.manifest.id))
                publish()
            }
        }
    }

    override suspend fun setActiveTheme(pluginId: String?) {
        withContext(io) {
            lock.withLock {
                store.setSelectedThemePluginId(pluginId)
                publish()
                // A selection that cannot produce a theme is not kept: it would sit in the file
                // looking like the user's choice while the app draws its own colours. Validate the
                // manual selection itself, not activeThemeState, because a scheduler override may be
                // the theme currently in force.
                val plugins = records.values.map { it.toInstalledPlugin() }
                if (pluginId != null &&
                    resolveThemeFor(pluginId, plugins, store.isSystemKillSwitchOn()) == null
                ) {
                    store.setSelectedThemePluginId(null)
                }
            }
        }
    }

    // --------------------------------------------------------------------------------------- groups

    override suspend fun createGroup(name: String, pluginIds: Set<String>): PluginGroup? =
        withContext(io) {
            lock.withLock {
                val clean = PluginGrouping.normaliseName(name) ?: return@withLock null
                val current = groupsState.value
                if (current.size >= PluginGrouping.MAX_CUSTOM_GROUPS) return@withLock null
                if (current.any { it.name.equals(clean, ignoreCase = true) }) return@withLock null
                val group = PluginGroup(
                    id = PluginGrouping.CUSTOM_PREFIX + UUID.randomUUID().toString(),
                    name = clean,
                    pluginIds = pluginIds
                        .asSequence()
                        .filter { it in records }
                        .take(PluginGrouping.MAX_MEMBERS)
                        .toSet(),
                    automatic = false,
                )
                groupsState.value = current + group
                persistGroups()
                group
            }
        }

    override suspend fun renameGroup(groupId: String, name: String): Boolean = withContext(io) {
        lock.withLock {
            val clean = PluginGrouping.normaliseName(name) ?: return@withLock false
            val current = groupsState.value
            val index = current.indexOfFirst { it.id == groupId && !it.automatic }
            if (index < 0) return@withLock false
            if (current.any { it.id != groupId && it.name.equals(clean, ignoreCase = true) }) {
                return@withLock false
            }
            groupsState.value = current.toMutableList().also {
                it[index] = it[index].copy(name = clean)
            }
            persistGroups()
            true
        }
    }

    override suspend fun deleteGroup(groupId: String): Boolean = withContext(io) {
        lock.withLock {
            val current = groupsState.value
            if (current.none { it.id == groupId && !it.automatic }) return@withLock false
            groupsState.value = current.filterNot { it.id == groupId }
            persistGroups()
            true
        }
    }

    override suspend fun setGroupMember(
        groupId: String,
        pluginId: String,
        member: Boolean,
    ): Boolean = withContext(io) {
        lock.withLock {
            if (pluginId !in records) return@withLock false
            val current = groupsState.value
            val index = current.indexOfFirst { it.id == groupId && !it.automatic }
            if (index < 0) return@withLock false
            val group = current[index]
            val updated = if (member) {
                if (group.pluginIds.size >= PluginGrouping.MAX_MEMBERS) return@withLock false
                group.pluginIds + pluginId
            } else {
                group.pluginIds - pluginId
            }
            if (updated == group.pluginIds) return@withLock true
            groupsState.value = current.toMutableList().also {
                it[index] = group.copy(pluginIds = updated)
            }
            persistGroups()
            true
        }
    }

    override suspend fun setGroupGame(
        groupId: String,
        gamePackage: String?,
        gameLabel: String?,
    ): Boolean = withContext(io) {
        lock.withLock {
            val current = groupsState.value
            val index = current.indexOfFirst { it.id == groupId && !it.automatic }
            if (index < 0) return@withLock false

            val group = current[index]
            if (gamePackage == null) {
                if (group.gamePackage == null) return@withLock true
                groupsState.value = current.toMutableList().also {
                    it[index] = group.copy(gamePackage = null, gameLabel = null)
                }
                persistGroups()
                return@withLock true
            }

            val clean = TextSanitizer.validatePackageName(gamePackage) ?: return@withLock false
            val label = TextSanitizer.sanitizeName(gameLabel, GAME_LABEL_LENGTH).trim()
                .ifEmpty { clean }

            // One set per game. Moving the binding is one write so a reader can never see two groups
            // claiming the same package, which would make "which set applies?" depend on list order.
            val updated = current.mapIndexed { i, value ->
                when {
                    i == index -> value.copy(gamePackage = clean, gameLabel = label)
                    !value.automatic && value.gamePackage == clean ->
                        value.copy(gamePackage = null, gameLabel = null)
                    else -> value
                }
            }
            if (updated == current) return@withLock true
            groupsState.value = updated
            persistGroups()
            true
        }
    }

    /**
     * Writes the custom groups back in one edit.
     *
     * Kept private and called under [lock] by every mutator, so two quick taps cannot encode two
     * different snapshots and leave the later write carrying the earlier membership. The encoded
     * document is the only group value the store ever sees.
     */
    private fun persistGroups() {
        store.setPluginGroupsJson(
            if (groupsState.value.isEmpty()) null else PluginGroupCodec.encode(groupsState.value),
        )
    }

    /**
     * Drops [pluginId] from every custom group, persisting only when something changed.
     *
     * An uninstall clears the plugin's grant, namespace and flags; its group rows are the same kind
     * of leftover. Keeping the id would make a reinstalled plugin silently inherit a membership the
     * user did not renew, and would draw a count the installed list cannot match.
     */
    private fun forgetPluginFromGroups(pluginId: String) {
        val current = groupsState.value
        if (current.none { pluginId in it.pluginIds }) return
        groupsState.value = current.map { group ->
            if (pluginId !in group.pluginIds) group else group.copy(pluginIds = group.pluginIds - pluginId)
        }
        persistGroups()
    }

    override suspend fun setScheduledTheme(override: ScheduledTheme?) {
        withContext(io) {
            lock.withLock {
                // The scheduler re-applies its answer on every tick so an explicit reset cannot
                // leave the schedule switched off until the next window edge. That only stays cheap
                // if an unchanged answer does not republish every registry flow.
                if (scheduledThemeState.value == override) return@withLock
                scheduledThemeState.value = override
                publish()
            }
        }
    }

    override suspend fun resetToDefaultTheme() {
        withContext(io) {
            lock.withLock {
                store.setSelectedThemePluginId(null)
                // Reset is the escape hatch, so it also clears a scheduler override. Leaving the
                // scheduler in force would make the button appear to do nothing when the current
                // window is a plugin theme.
                scheduledThemeState.value = null
                // Set directly rather than re-derived through publish(): null needs nothing from the
                // plugin — not its file, not its parse, not even its presence — which is exactly what
                // makes this the one theme operation that cannot fail. It still works when the
                // encrypted file will not open, because the flow is in memory.
                activeThemeState.value = null
            }
        }
    }

    override suspend fun setActiveIcon(pluginId: String?) {
        withContext(io) {
            lock.withLock {
                store.setSelectedIconPluginId(pluginId)
                publish()
                // [setActiveTheme]'s rule: a selection that cannot produce an icon is not kept,
                // because it would read as the user's choice while the app wears something else.
                if (pluginId != null && activeIconState.value == null) {
                    store.setSelectedIconPluginId(null)
                }
            }
        }
    }

    override suspend fun resetToPluginIcon() {
        withContext(io) {
            lock.withLock {
                store.setSelectedIconPluginId(null)
                // Direct, for [resetToDefaultTheme]'s reason: clearing a selection needs nothing from
                // the plugin and must work even when the encrypted file cannot be opened.
                activeIconState.value = null
            }
        }
    }

    override suspend fun iconArtwork(pluginId: String): ByteArray? = withContext(io) {
        val record = lock.withLock { records[pluginId] } ?: return@withContext null
        val path = readIcon(record)?.artworkPath ?: return@withContext null
        looseEntry(record, path)?.takeIf { PluginIconArtwork.isAcceptable(it) }
    }

    override suspend fun setKillSwitch(on: Boolean) {
        withContext(io) {
            lock.withLock {
                store.setSystemKillSwitch(on)
                // Re-read rather than mirrored: on a device where the store cannot persist, the switch
                // stays on and the UI shows the truth instead of the request.
                publish()
            }
        }
    }

    override suspend fun clearSuspension(pluginId: String) {
        withContext(io) {
            lock.withLock {
                store.clearSuspension(pluginId)
                publish()
            }
        }
    }

    // ------------------------------------------------------------------------------------ sections

    /**
     * Parses one plugin's sections on demand.
     *
     * The record is taken under the lock and the parsing happens outside it, because a parse is a disk
     * read and an unzip while the lock also serialises every switch flip — holding it across a parse
     * would make a plugin's own content the thing that delays the user turning it off.
     */
    override suspend fun sectionsOf(pluginId: String): PluginSections? = withContext(io) {
        val record = lock.withLock { records[pluginId] } ?: return@withContext null
        PluginSections(
            theme = if (PluginSection.THEME in record.manifest.declares) readTheme(record) else null,
            rules = if (PluginSection.RULES in record.manifest.declares) readRules(record) else emptyList(),
            overlayModule =
                if (PluginSection.PILL in record.manifest.declares) readOverlayModule(record) else null,
            settings = if (PluginSection.SETTINGS in record.manifest.declares) readSettings(record) else null,
            screens =
                if (PluginSection.SCREENS in record.manifest.declares) readScreens(record) else emptyList(),
        )
    }

    /**
     * One plugin's offered theme, read without going through [cachedTheme].
     *
     * Deliberately not [sectionsOf] with one field taken: the library asks this for every installed
     * plugin, and the other four sections are disk reads the grid never draws. It also does not use
     * the one-slot [themeCache], because a library pass would evict the active theme on every card
     * and make the next [publish] re-read it — the screen holds what it parsed, so a second parse is
     * not a cost worth paying for a cache that would then be wrong. The record is taken under the
     * lock and parsed outside it for the same reason [sectionsOf] is.
     */
    override suspend fun themeOf(pluginId: String): PluginTheme? = withContext(io) {
        val record = lock.withLock { records[pluginId] } ?: return@withContext null
        if (PluginSection.THEME !in record.manifest.declares) return@withContext null
        readTheme(record)
    }

    /**
     * Reads one of a plugin's own settings through the typed surface, under its live runtime state.
     *
     * The schema is the caller's — the ViewModel parsed it from [sectionsOf] and passes it back — so no
     * settings state is held here; this supplies the one thing the ViewModel must not have, the
     * [com.gamecore.core.plugin.PluginRuntimeState] built from the store's own enabled/suspended/kill
     * switch truth, and lets [PluginSettings] be the single funnel (gate, rate limit, clamp, audit). The
     * record is taken under [lock] because [records] is, and the facade call is made outside it, the
     * same rule as [sectionsOf]: the surface does a Keystore-backed read, and holding the lock across it
     * would make a plugin's own storage the thing that delays the next switch flip. An id that names
     * nothing installed is an [ApiResult.Error], the shape an unknown setting id already carries.
     */
    override suspend fun readPluginSetting(
        pluginId: String,
        schema: PluginSettingsSchema,
        id: String,
    ): ApiResult<SettingValue> = withContext(io) {
        val record = lock.withLock { records[pluginId] }
            ?: return@withContext ApiResult.Error("no plugin is installed with id \"$pluginId\"")
        val state = record.toInstalledPlugin().runtimeState(store.isSystemKillSwitchOn())
        settings.get(state, schema, id)
    }

    /**
     * Stores one of a plugin's own settings through the typed surface, under its live runtime state.
     *
     * [readPluginSetting]'s shape for a write: the same take-record-under-lock then delegate-outside-it,
     * so the facade's clamp and audit happen in one place, and the coerced value [PluginSettings.set]
     * returns is handed straight back so the control can reflect what was actually stored rather than
     * what was typed.
     */
    override suspend fun setPluginSetting(
        pluginId: String,
        schema: PluginSettingsSchema,
        id: String,
        value: SettingValue,
    ): ApiResult<SettingValue> = withContext(io) {
        val record = lock.withLock { records[pluginId] }
            ?: return@withContext ApiResult.Error("no plugin is installed with id \"$pluginId\"")
        val state = record.toInstalledPlugin().runtimeState(store.isSystemKillSwitchOn())
        settings.set(state, schema, id, value)
    }

    /**
     * The theme in force, or null.
     *
     * Null is returned for a plugin that is missing, not runnable on this build, disabled, suspended,
     * without a declared theme, without `change_ui` in its *grant*, or whose `theme.json` no longer
     * parses — and also while the kill switch is on, which the interface does not list but which
     * follows from what the switch promises: a plugin's colours are the most visible involvement it
     * has in the app, and a kill switch that leaves them in place has not stopped plugin involvement.
     *
     * That every one of those degrades to null is what makes "reset to default" unfailing: null is
     * always reachable, needs nothing from the plugin, and is the app's own theme.
     */
    private fun resolveActiveTheme(
        plugins: List<InstalledPlugin>,
        killSwitch: Boolean,
        scheduled: ScheduledTheme? = null,
    ): ActiveTheme? {
        // The scheduler's default is an explicit "GameCore's own theme", not "no override". A null
        // scheduled value means the manual selection is in force.
        if (scheduled == ScheduledTheme.Default) return null
        val scheduledId = (scheduled as? ScheduledTheme.Plugin)?.pluginId
        if (scheduledId != null) {
            val scheduledTheme = resolveThemeFor(scheduledId, plugins, killSwitch)
            // A scheduled plugin that stopped resolving falls back to the manual selection rather
            // than leaving the app with no theme; the scheduler will replace the target on its next
            // resolution, but the user should not see a dead override until then.
            if (scheduledTheme != null) return scheduledTheme
        }
        val selectedId = store.selectedThemePluginId() ?: return null
        return resolveThemeFor(selectedId, plugins, killSwitch)
    }

    private fun resolveThemeFor(
        pluginId: String,
        plugins: List<InstalledPlugin>,
        killSwitch: Boolean,
    ): ActiveTheme? {
        val record = records[pluginId] ?: return null
        val plugin = plugins.firstOrNull { it.id == pluginId } ?: return null
        return resolveThemeFor(record, plugin, killSwitch)
    }

    /**
     * The one theme filter chain, for a record in hand.
     *
     * Split out so the fast startup pass and the full resolve ask exactly the same question: installed,
     * active, `change_ui` granted, a theme declared, and a theme that parses. There is one copy of this
     * rule on purpose — a second, slightly different one on the fast path is how a disabled or
     * ungranted plugin would end up styling the app on launch.
     */
    private fun resolveThemeFor(
        record: PluginRecord,
        plugin: InstalledPlugin,
        killSwitch: Boolean,
    ): ActiveTheme? {
        if (!plugin.isActive) return null
        if (!gate.isAllowed(plugin.runtimeState(killSwitch), PluginPermission.CHANGE_UI)) return null
        if (PluginSection.THEME !in record.manifest.declares) return null
        val theme = cachedTheme(record) ?: return null
        return ActiveTheme(pluginId = plugin.id, pluginName = plugin.name, theme = theme)
    }

    private fun cachedTheme(record: PluginRecord): PluginTheme? {
        val key = "${record.manifest.id}@${record.sha256}"
        themeCache?.let { if (it.first == key) return it.second }
        val theme = readTheme(record) ?: return null
        themeCache = key to theme
        return theme
    }

    private fun readTheme(record: PluginRecord): PluginTheme? {
        val raw = sectionEntries(record, PluginSection.THEME).firstOrNull() ?: return null
        val theme = when (val decoded = PluginThemeCodec.decode(raw.toString(Charsets.UTF_8))) {
            is PluginThemeCodec.Result.Parsed -> decoded.theme
            is PluginThemeCodec.Result.Rejected -> return null
        }
        return theme.takeIf { glassControlResolves(record, theme) }
    }

    /**
     * Whether a schema-4 theme's glass intensity control names a setting this plugin actually has.
     *
     * The one cross-section check the theme path carries, and it exists because the theme file cannot
     * carry it: `theme.json` does not know what its sibling `settings.json` declares. The codec holds
     * the *shape* of the name — non-blank, inside the store's id cap — and this holds it to the
     * declaration, which is the part that decides whether the Control Center the user is shown does
     * anything at all.
     *
     * A theme that names a setting which does not exist, or which is not a number, or whose range
     * cannot be read as a 0..1 travel, is rejected whole rather than loaded with its control quietly
     * dropped. That is the harsher of the two available answers and it is the right one here: the
     * alternative renders the material at its authored intensity behind a slider that moves and
     * changes nothing, which is a screen that lies to the user about what it is doing. Rejecting the
     * theme leaves the app on its own colours, where it is obvious at a glance that something is
     * wrong.
     *
     * Cost is one extra read of `settings.json`, and only for a plugin whose theme carries a `glass`
     * block with a control in it — which is to say, only for the plugins that asked for one. The
     * official ones are refused before they are built rather than here: `ThemeGlassBuilder` fails the
     * package in `PluginBuilder.build`.
     */
    private fun glassControlResolves(record: PluginRecord, theme: PluginTheme): Boolean {
        val wanted = theme.glass?.intensitySetting ?: return true
        val def = readSettings(record)?.byId(wanted) ?: return false
        return def.glassIntensityScale() != null
    }

    /**
     * Every plugin currently allowed to offer an icon, in registry order.
     *
     * [resolveOverlayModules]'s loop shape rather than [resolveActiveTheme]'s single selection,
     * because the picker has to show the user what is on offer before they accept it. The selection
     * is applied to this list afterwards, so the permission chain is walked once per publish either
     * way.
     */
    private fun resolveIconOffers(plugins: List<InstalledPlugin>, killSwitch: Boolean): List<ActiveIcon> {
        val out = ArrayList<ActiveIcon>()
        for (plugin in plugins) {
            if (!plugin.isActive) continue
            val record = records[plugin.id] ?: continue
            if (PluginSection.ICON !in record.manifest.declares) continue
            if (!gate.isAllowed(plugin.runtimeState(killSwitch), PluginPermission.CHANGE_ICON)) continue
            val spec = readIcon(record) ?: continue
            out += ActiveIcon(pluginId = plugin.id, pluginName = plugin.name, spec = spec)
        }
        return out
    }

    /**
     * The icon request the user accepted, or null.
     *
     * A selection that is no longer in [offers] — the plugin was disabled, uninstalled, suspended, its
     * grant revoked, or its `icon.json` stopped parsing — resolves to null, which is what makes "use
     * the icon I picked" always reachable.
     */
    private fun resolveActiveIcon(offers: List<ActiveIcon>): ActiveIcon? {
        val selectedId = store.selectedIconPluginId() ?: return null
        return offers.firstOrNull { it.pluginId == selectedId }
    }

    /**
     * Reads and vets one plugin's `icon.json`.
     *
     * Icon requests are not cached the way themes are: a theme is read on every start and every
     * publish because a whole screen depends on it, whereas this is a few hundred bytes read only
     * when the picker is open or a switch is being made. A cache here would be state to invalidate in
     * exchange for nothing.
     */
    private fun readIcon(record: PluginRecord): PluginIconSpec? {
        val raw = sectionEntries(record, PluginSection.ICON).firstOrNull() ?: return null
        val spec = when (val decoded = PluginIconCodec.decode(raw.toString(Charsets.UTF_8))) {
            is PluginIconCodec.Result.Parsed -> decoded.spec
            is PluginIconCodec.Result.Rejected -> return null
        }
        val path = spec.artworkPath ?: return spec
        val bytes = looseEntry(record, path) ?: return null
        return spec.takeIf { PluginIconArtwork.isAcceptable(bytes) }
    }

    /**
     * One loose entry from a package — `assets/...` rather than a section file.
     *
     * [sectionEntries] walks a section prefix; artwork sits under `assets/`, which the loader admits
     * by prefix precisely so a section can point at it. Bundled plugins keep the same layout under
     * their asset directory, so both sources resolve the same way.
     */
    private fun looseEntry(record: PluginRecord, path: String): ByteArray? = runCatching {
        when (val source = record.source) {
            is PluginSource.Asset -> readAsset("${source.base}/$path")
            is PluginSource.Package -> loadPackage(source.file)?.entry(path)
        }
    }.getOrNull()

    /**
     * The plugin's settings schema, or null.
     *
     * [readTheme]'s shape exactly: one file, parsed through its codec, and an unparseable file degrades
     * to null — the plugin simply offers no settings rather than failing the whole section. Settings is
     * a single `settings.json`, so there is no aggregate to cap the way [readScreens] and [readRules]
     * must; the codec owns every bound on the one file.
     */
    private fun readSettings(record: PluginRecord): PluginSettingsSchema? {
        val raw = sectionEntries(record, PluginSection.SETTINGS).firstOrNull() ?: return null
        return when (val decoded = PluginSettingsCodec.decode(raw.toString(Charsets.UTF_8))) {
            is PluginSettingsCodec.Result.Parsed -> decoded.schema
            is PluginSettingsCodec.Result.Rejected -> null
        }
    }

    /**
     * Every overlay module allowed to draw right now, in registry order, capped at what the overlay
     * layer can physically show.
     *
     * [resolveActiveTheme]'s filter chain, with two differences that both follow from a module being a
     * readout rather than a repaint. It runs over *every* plugin instead of one stored selection,
     * because modules compose where themes arbitrate. And it carries one check past the permission: a
     * module that displays a figure also needs the data scope that figure comes from, since the right
     * to draw a box over a game is not the right to put a temperature in it.
     *
     * The cap is applied by stopping the loop rather than taking a prefix, so a module past the limit
     * costs nothing — it is never unzipped and never parsed. Which modules were dropped is not reported
     * from here; the manager derives that by comparing this list against the plugins that declare a
     * `pill` section, which keeps this function a filter and nothing else.
     *
     * With the kill switch on the cache is cleared rather than kept warm. A user reaching for that
     * switch is telling the app something is wrong, and the honest response is to drop the parsed bytes
     * and re-read them if they turn it back on, rather than hold a plugin's content in memory because
     * doing so would make re-enabling fractionally faster.
     */
    private fun resolveOverlayModules(
        plugins: List<InstalledPlugin>,
        killSwitch: Boolean,
    ): List<ActiveOverlayModule> {
        if (killSwitch) {
            moduleCache = emptyMap()
            return emptyList()
        }
        val out = ArrayList<ActiveOverlayModule>(PluginOverlayModule.MAX_MODULES_ON_SCREEN)
        val cache = HashMap<String, PluginOverlayModule>(PluginOverlayModule.MAX_MODULES_ON_SCREEN)
        for (plugin in plugins) {
            if (out.size >= PluginOverlayModule.MAX_MODULES_ON_SCREEN) break
            if (!plugin.isActive) continue
            val record = records[plugin.id] ?: continue
            if (PluginSection.PILL !in record.manifest.declares) continue
            val state = plugin.runtimeState(killSwitch)
            if (!gate.isAllowed(state, PluginPermission.CREATE_OVERLAY)) continue
            val key = "${plugin.id}@${record.sha256}"
            val module = moduleCache[key] ?: readOverlayModule(record) ?: continue
            cache[key] = module
            if (!scopesGranted(state, module)) continue
            out += ActiveOverlayModule(pluginId = plugin.id, pluginName = plugin.name, module = module)
        }
        moduleCache = cache
        return out
    }

    /**
     * Every dashboard widget allowed to draw right now, in registry order, capped in aggregate at
     * [PluginDashboardCodec.MAX_WIDGETS] across every plugin.
     *
     * [resolveOverlayModules] for the home surface, with the one structural difference that a plugin
     * may contribute more than one widget: the dashboard is a scrolling grid, not three fixed slots,
     * so this flattens each plugin's widgets into one list and stops when the list is full rather
     * than capping per plugin. The cap is read from the codec, which the codec's own KDoc asks for,
     * so the dashboard, the SDK and this resolver share one number. Stopping the loop rather than
     * taking a prefix means a widget past the limit is never scope-checked and a plugin past it is
     * never unzipped. With the kill switch on the cache is dropped, not kept warm, for the reason
     * [resolveOverlayModules] gives.
     */
    private fun resolveDashboardWidgets(
        plugins: List<InstalledPlugin>,
        killSwitch: Boolean,
    ): List<ActiveDashboardWidget> {
        if (killSwitch) {
            widgetCache = emptyMap()
            return emptyList()
        }
        val cap = PluginDashboardCodec.MAX_WIDGETS
        val out = ArrayList<ActiveDashboardWidget>(cap)
        val cache = HashMap<String, List<PluginDashboardWidget>>()
        for (plugin in plugins) {
            if (out.size >= cap) break
            if (!plugin.isActive) continue
            val record = records[plugin.id] ?: continue
            if (PluginSection.WIDGETS !in record.manifest.declares) continue
            val state = plugin.runtimeState(killSwitch)
            if (!gate.isAllowed(state, PluginPermission.ADD_DASHBOARD_WIDGETS)) continue
            val key = "${plugin.id}@${record.sha256}"
            val widgets = widgetCache[key] ?: readWidgets(record)
            cache[key] = widgets
            for (widget in widgets) {
                if (out.size >= cap) break
                if (!scopesGranted(state, widget)) continue
                out += ActiveDashboardWidget(pluginId = plugin.id, pluginName = plugin.name, widget = widget)
            }
        }
        widgetCache = cache
        return out
    }

    /**
     * Every plugin automation allowed to run right now, grouped by plugin, in registry order.
     *
     * [resolveOverlayModules]' filter chain over the `rules` section instead of `pill`, and the one
     * that is not a drawable surface: there is no screen cap because there is no screen — each entry
     * is a plugin's background rule set, and the number of entries is bounded by how many installed,
     * active, granted plugins declare rules. The per-plugin rule count is already capped in aggregate
     * by [readRules] ([MAX_RULES_PER_PLUGIN]); the rules are then filtered to those that pass
     * [AutomationEngine] validation, so a malformed rule drops out here rather than reaching a
     * runner. A plugin with no valid rule is omitted entirely — an entry carrying an empty list is a
     * dead row for the runner to skip. No scope check: an automation's data appetite is re-checked
     * by the broker when it actually fires an action, which is also where [state] is spent.
     */
    private fun resolveAutomations(
        plugins: List<InstalledPlugin>,
        killSwitch: Boolean,
    ): List<ActivePluginAutomation> {
        if (killSwitch) return emptyList()
        val out = ArrayList<ActivePluginAutomation>()
        for (plugin in plugins) {
            if (!plugin.isActive) continue
            val record = records[plugin.id] ?: continue
            if (PluginSection.RULES !in record.manifest.declares) continue
            val state = plugin.runtimeState(killSwitch)
            if (!gate.isAllowed(state, PluginPermission.RUN_AUTOMATIONS)) continue
            val rules = readRules(record).filter {
                automationEngine.validate(it) is AutomationEngine.Validation.Valid
            }
            if (rules.isEmpty()) continue
            out += ActivePluginAutomation(
                pluginId = plugin.id,
                pluginName = plugin.name,
                state = state,
                rules = rules,
            )
        }
        return out
    }

    /**
     * True when the user has approved every data scope the module's figures come from.
     *
     * [PluginOverlayModule.requiredScopes] is empty for a module that shows no figures, so a decorative
     * one passes without the loop running — a plugin that only wants to label a corner of the screen
     * never has to ask for device readings. The question is put to [gate] per scope rather than read off
     * the grant directly, so a module's figures travel the same code path the broker uses and cannot be
     * read through a route the rest of the system would refuse.
     *
     * One missing scope drops the whole module rather than blanking the one figure inside it. A readout
     * showing an em dash where a temperature should be is indistinguishable from a device with no
     * thermal sensor, and a user who declined thermals is owed the clearer answer: the module is not on
     * screen, and the plugin's own row says which permission would put it there.
     */
    private fun scopesGranted(state: PluginRuntimeState, module: PluginOverlayModule): Boolean =
        module.requiredScopes.all { scope ->
            gate.isAllowed(state, PluginPermission.READ_APPROVED_DATA, scope)
        }

    /**
     * True when the user has approved every data scope this widget's figures come from.
     *
     * The [scopesGranted] module overload for the dashboard: a widget's `stat` nodes ride behind the
     * same per-scope [PluginPermission.READ_APPROVED_DATA] grants, derived by
     * [PluginDashboardWidget.requiredScopes] from the content tree so a declared appetite can never
     * disagree with the drawn one. A decorative widget has no required scopes and passes without the
     * loop running; one missing scope drops the whole widget rather than blanking a figure inside it,
     * for the reason the module overload gives.
     */
    private fun scopesGranted(state: PluginRuntimeState, widget: PluginDashboardWidget): Boolean =
        widget.requiredScopes.all { scope ->
            gate.isAllowed(state, PluginPermission.READ_APPROVED_DATA, scope)
        }

    /**
     * The data scopes a plugin currently holds, decided by the same gate the [scopesGranted] overloads
     * use rather than by reading the stored grant.
     *
     * One pass over [DataScope], asking the gate whether each is allowed for the plugin's live runtime
     * state. Routing it through [PluginPermissionGate.isAllowed] is what folds in the kill switch and a
     * disabled or suspended plugin for free: an inactive plugin is denied every scope and so yields the
     * empty set, exactly as an unknown id does. The screen route turns this into a per-id prefilter on
     * live `stat`/`series` nodes, the backstop that keeps a figure off a surface whose scope the user
     * never approved.
     */
    override fun grantedScopesFor(pluginId: String): Set<DataScope> {
        val plugin = installedState.value.firstOrNull { it.id == pluginId } ?: return emptySet()
        val state = plugin.runtimeState(killSwitchState.value)
        return DataScope.entries.filterTo(LinkedHashSet()) { scope ->
            gate.isAllowed(state, PluginPermission.READ_APPROVED_DATA, scope.id)
        }
    }

    /**
     * The automation trail a plugin holding the automation-history scope may have the host show.
     *
     * [grantedScopesFor] is the gate: the scope is read from it, not from the stored grant, so the kill
     * switch and a disabled, suspended, or never-granted plugin all fall through to the denial, and the
     * entry point the user tapped and this data door can never disagree about the same plugin. A plugin
     * that names nothing installed yields the empty scope set and so the same denial. Only once the scope
     * is allowed does the read touch the store, on [io] because it is a database read; the store already
     * returns the trail newest-first and sanitised, so there is nothing to re-check here. The read is
     * across every plugin (`pluginId = null`) because the screen reviews the user's whole trail — the
     * records are host-rendered and never returned to plugin code, which is what keeps that from exposing
     * one plugin's line to another.
     */
    override suspend fun automationHistory(
        pluginId: String,
        limit: Int,
    ): ApiResult<List<AutomationHistoryRecord>> {
        if (!isAutomationHistoryAllowed(pluginId)) {
            return ApiResult.Error("plugin \"$pluginId\" may not read automation history")
        }
        return withContext(io) { ApiResult.Ok(history.recent(pluginId = null, limit = limit)) }
    }

    /**
     * Clears the user's whole automation trail, gated identically to [automationHistory]. The clear is
     * the user's own, reached only through the host screen's confirmed control; a denied or unknown
     * plugin gets the error and the log is left untouched.
     */
    override suspend fun clearAutomationHistory(pluginId: String): ApiResult<Unit> {
        if (!isAutomationHistoryAllowed(pluginId)) {
            return ApiResult.Error("plugin \"$pluginId\" may not clear automation history")
        }
        return withContext(io) {
            history.clear(pluginId = null)
            ApiResult.Ok(Unit)
        }
    }

    /** Whether [pluginId] holds [DataScope.AUTOMATION_HISTORY] right now, read through the one gate. */
    private fun isAutomationHistoryAllowed(pluginId: String): Boolean =
        DataScope.AUTOMATION_HISTORY in grantedScopesFor(pluginId)

    /**
     * The module a plugin declares, or null when it has none or `pill.json` no longer parses.
     *
     * [readTheme]'s shape, and null for the same reason: an unparseable section degrades to the plugin
     * simply not contributing, never to an error the overlay has to render. The codec normalises what it
     * returns, so a module reaching the service already has its anchor and opacity in range.
     */
    private fun readOverlayModule(record: PluginRecord): PluginOverlayModule? {
        val raw = sectionEntries(record, PluginSection.PILL).firstOrNull() ?: return null
        return when (val decoded = PluginOverlayCodec.decode(raw.toString(Charsets.UTF_8))) {
            is PluginOverlayCodec.Result.Parsed -> decoded.module
            is PluginOverlayCodec.Result.Rejected -> null
        }
    }

    /**
     * Every rule the plugin carries, capped in aggregate.
     *
     * [RulesCodec] caps the rules in one file, but a package may carry many files under `rules/`, so
     * without a cap across the section a plugin could ship two hundred files to get around a
     * thirty-two rule limit. A file that fails to parse is skipped rather than failing the section:
     * one bad rules file must not silence the ones that are fine.
     */
    private fun readRules(record: PluginRecord): List<AutomationRule> {
        val out = ArrayList<AutomationRule>()
        for (raw in sectionEntries(record, PluginSection.RULES)) {
            when (val decoded = RulesCodec.decode(raw.toString(Charsets.UTF_8))) {
                is RulesCodec.Result.Parsed -> out += decoded.rules
                is RulesCodec.Result.Rejected -> Unit
            }
            if (out.size >= MAX_RULES_PER_PLUGIN) break
        }
        return out.take(MAX_RULES_PER_PLUGIN)
    }

    /**
     * Every screen the plugin carries, de-duplicated by id across files and capped in aggregate.
     *
     * [readRules]' shape, with one addition that follows from a screen being addressable where a rule
     * is not: the route opens a screen by its id, so two files each declaring a `"home"` screen have no
     * defined winner, and the loader keeps the first it reads. First-wins is the same rule [reload] uses
     * to resolve two plugins claiming one id, and it is stable across refreshes in a way last-wins —
     * which depends on file-enumeration order — is not. The cap is across the whole section, not per
     * file, so a plugin cannot ship forty files of one screen each to get past a thirty-two screen
     * limit; a file that fails to parse is skipped so one bad screen file does not silence the rest.
     */
    private fun readScreens(record: PluginRecord): List<PluginScreen> {
        val byId = LinkedHashMap<String, PluginScreen>()
        for (raw in sectionEntries(record, PluginSection.SCREENS)) {
            when (val decoded = PluginScreensCodec.decode(raw.toString(Charsets.UTF_8))) {
                is PluginScreensCodec.Result.Parsed ->
                    for (screen in decoded.screens) {
                        if (byId.size >= MAX_SCREENS_PER_PLUGIN) break
                        byId.putIfAbsent(screen.id, screen)
                    }
                is PluginScreensCodec.Result.Rejected -> Unit
            }
            if (byId.size >= MAX_SCREENS_PER_PLUGIN) break
        }
        return byId.values.toList()
    }

    /**
     * Every widget a plugin declares, de-duplicated by id across files and capped per plugin.
     *
     * [readScreens]' shape — a plugin's `widgets/` section is a directory and
     * [PluginDashboardCodec] parses one widget per file, so this reads them all and keeps the first
     * of any duplicated id, which is stable across refreshes where last-wins (file-enumeration
     * order) is not. A file that no longer parses is skipped rather than failing the section: one
     * bad widget file must not blank the rest. The per-plugin bound is [PluginDashboardCodec.MAX_WIDGETS]
     * so a plugin cannot make the resolver parse an unbounded directory; the dashboard-wide aggregate
     * cap is applied again in [resolveDashboardWidgets].
     */
    private fun readWidgets(record: PluginRecord): List<PluginDashboardWidget> {
        val byId = LinkedHashMap<String, PluginDashboardWidget>()
        for (raw in sectionEntries(record, PluginSection.WIDGETS)) {
            if (byId.size >= PluginDashboardCodec.MAX_WIDGETS) break
            when (val decoded = PluginDashboardCodec.decode(raw.toString(Charsets.UTF_8))) {
                is PluginDashboardCodec.Result.Parsed -> byId.putIfAbsent(decoded.widget.id, decoded.widget)
                is PluginDashboardCodec.Result.Rejected -> Unit
            }
        }
        return byId.values.toList()
    }

    /** The raw bytes of a section, from the APK or from the stored package. Empty on any failure. */
    private fun sectionEntries(record: PluginRecord, section: PluginSection): List<ByteArray> =
        runCatching {
            when (val source = record.source) {
                is PluginSource.Asset ->
                    bundledSectionEntries(source.base, section).map { it.second }
                is PluginSource.Package -> {
                    val loaded = loadPackage(source.file)
                    if (loaded == null) emptyList() else loaded.pathsUnder(section).mapNotNull { loaded.entry(it) }
                }
            }
        }.getOrDefault(emptyList())

    // ------------------------------------------------------------------------------------ models

    /**
     * What is kept about one plugin between refreshes: enough to list it and to find it again.
     *
     * Deliberately not its bytes and not its parsed sections. A list row needs a name, a version and a
     * switch; only the detail screen and the runtime need content, and holding every plugin's parsed
     * sections for the sake of a row is how a plugin system starts costing the host its own memory.
     */
    private data class PluginRecord(
        val manifest: PluginManifest,
        val sha256: String,
        val source: PluginSource,
        /**
         * When these bytes reached the device — the package file's write time, or the APK's for a
         * bundled plugin. Zero when the platform will not say, which sorts last rather than pretending
         * to be an old date.
         */
        val installedAtMillis: Long = 0L,
    ) {
        /** Derived, so a record can never claim an origin its source contradicts. */
        val origin: PluginOrigin
            get() = when (source) {
                is PluginSource.Asset -> PluginOrigin.BUNDLED
                is PluginSource.Package -> PluginOrigin.SIDELOADED
            }
    }

    private sealed interface PluginSource {
        /** Loose files in the APK under `assets/plugins/<name>/`. */
        data class Asset(val base: String) : PluginSource

        /** The original `.gcplugin` bytes in the app's own files directory. */
        data class Package(val file: File) : PluginSource
    }

    private sealed interface WriteResult {
        data object Written : WriteResult
        data class Failed(val detail: String) : WriteResult
    }

    private companion object {
        /** `assets/plugins/` — the bundled plugins' root. */
        const val ASSET_ROOT = "plugins"

        /** `filesDir/plugins/` — one `.gcplugin` file per sideloaded plugin, named from its id. */
        const val DIRECTORY_NAME = "plugins"

        /** `filesDir/plugins/previous/` — at most one `.gcplugin` per id, the version being replaced. */
        const val PREVIOUS_DIRECTORY_NAME = "previous"

        const val PACKAGE_EXTENSION = ".gcplugin"

        const val READ_CHUNK_BYTES = 64 * 1024

        /**
         * How many bundled plugin directories are read at once.
         *
         * The scan is I/O-bound: each worker spends its time inside AssetManager and the inflater, not
         * on the CPU, so a few overlap well without turning a phone's storage into a queue of 268
         * simultaneous reads.
         */
        const val SCAN_PARALLELISM = 4

        /** Far above the ~30 KB a full bundled digest list needs; a larger file is damaged, not useful. */
        const val MAX_DIGEST_CACHE_BYTES = 1_048_576L

        /** Likewise for the id-to-directory map: 268 short lines, so this is generous. */
        const val MAX_LOCATION_CACHE_BYTES = 1_048_576L

        // The manifest codec's own caps, re-applied where the strings enter InstalledPlugin.
        const val MAX_NAME_LENGTH = 64
        const val MAX_DEVELOPER_LENGTH = 64
        const val MAX_DESCRIPTION_LENGTH = 512
        const val MAX_CHANGELOG_LENGTH = 2_048

        /** A suspension detail is one line under a list row, not a paragraph. */
        const val MAX_DETAIL_LENGTH = 120

        /** A game label under a set name, not the profile's full description. */
        const val GAME_LABEL_LENGTH = 60

        /** Across the whole `rules/` section, not per file. */
        const val MAX_RULES_PER_PLUGIN = 32

        /** Across the whole `screens/` section, not per file. Matches [PluginScreensCodec.MAX_SCREENS]. */
        const val MAX_SCREENS_PER_PLUGIN = 32

        private val HEX = "0123456789abcdef".toCharArray()

        /**
         * Bundled first, then sideloaded, each alphabetical by name with the id as the tie-break.
         *
         * Total and independent of the store, so the list does not reshuffle when a switch is flipped
         * — a row moving under the finger that just touched it is how a user turns off the wrong
         * plugin. The origin is mapped explicitly rather than taken from the enum's ordinal, so
         * reordering [PluginOrigin] cannot silently reorder the manager.
         */
        private val DISPLAY_ORDER = compareBy<InstalledPlugin>(
            { if (it.origin == PluginOrigin.BUNDLED) 0 else 1 },
            { it.name.lowercase() },
            { it.id },
        )
    }
}

/**
 * The previous-version slot: at most one `.gcplugin` per plugin id, under `filesDir/plugins/previous/`.
 *
 * Separated from [PluginRegistryImpl] so its one interesting property — "exactly one previous version,
 * never a chain" — is a JVM unit test over a temporary directory rather than something only observable
 * by installing two builds on a device. The directory is created lazily, only when a real backup is
 * recorded.
 *
 * An id is validated as a package name before it becomes a file name, for the same path-traversal
 * reason the registry validates before writing a package. A failure is a refusal, never a cleanup.
 */
internal class PluginPreviousVersionStore(private val directory: File) {

    /** The one backup file for [pluginId], or null when the id is not a safe file name. */
    fun fileFor(pluginId: String): File? {
        val safeId = TextSanitizer.validatePackageName(pluginId) ?: return null
        return File(directory, "$safeId.gcplugin")
    }

    /** True when a readable backup slot exists. Used to show the rollback action only when real. */
    fun has(pluginId: String): Boolean = runCatching { fileFor(pluginId)?.isFile == true }.getOrDefault(false)

    /**
     * Replaces the one previous version with [bytes].
     *
     * Empty, oversized and unsafe-id writes are refused rather than truncated: a truncated package is
     * not a rollback, and a file name that escapes [directory] is a path traversal. The temporary file
     * lives beside the target so the rename is on the same filesystem; a crash can leave a `.tmp`, which
     * [has] and [read] ignore, and [clear] removes.
     */
    fun record(pluginId: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > PluginPackageLoader.MAX_PACKAGE_BYTES) return false
        val target = fileFor(pluginId) ?: return false
        return runCatching {
            val parent = target.parentFile ?: return false
            if (!parent.exists() && !parent.mkdirs()) return false
            if (!parent.isDirectory) return false
            val temp = File(parent, "${target.name}.tmp")
            temp.writeBytes(bytes)
            if (temp.renameTo(target)) {
                return true
            }
            // Some filesystems refuse rename-over-existing. Writing in place keeps the one-file
            // invariant; a half-written target will fail the loader on the rollback attempt, which is
            // reported as a real failure rather than silently restored.
            target.writeBytes(bytes)
            runCatching { temp.delete() }
            target.isFile
        }.getOrDefault(false)
    }

    /** The previous bytes, or null when absent, unreadable, oversized or named unsafely. */
    fun read(pluginId: String, maxBytes: Int = PluginPackageLoader.MAX_PACKAGE_BYTES): ByteArray? {
        val file = fileFor(pluginId) ?: return null
        return runCatching {
            if (!file.isFile || file.length() > maxBytes) return null
            file.readBytes()
        }.getOrNull()
    }

    /** Deletes the backup (and any interrupted temporary file). True when the slot is empty afterwards. */
    fun clear(pluginId: String): Boolean {
        val file = fileFor(pluginId) ?: return false
        runCatching { File(file.parentFile, "${file.name}.tmp").delete() }
        return runCatching { !file.exists() || file.delete() }.getOrDefault(false)
    }
}
