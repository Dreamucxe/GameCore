package com.gamecore.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Hand-written schema migrations, one per version step.
 *
 * There is no `fallbackToDestructiveMigration` in this app, and this object is why. The database
 * holds session history a user cannot regenerate — a two-month record of how their device behaved
 * — and "the schema changed so your history is gone" is not a thing an app gets to do quietly on
 * an update it chose to ship. Every statement here is additive: new table, new nullable columns,
 * no drops and no rewrites.
 *
 * The SQL is written to match what Room generates for the same entities, because Room verifies the
 * schema on open and a column that differs in nullability or affinity throws
 * `IllegalStateException` at that point — on launch, for every user who updates. The exact
 * `CREATE TABLE` text is taken from the exported schema JSON in `app/schemas`, which is what
 * `exportSchema = true` is there for.
 *
 * Column order is not part of the comparison. `ALTER TABLE ADD COLUMN` can only append, so a
 * migrated `game_profiles` has `color_preset_id` last where a fresh install has it in the middle;
 * Room reads `PRAGMA table_info` into a map keyed by name, so both satisfy it.
 */
internal object GameCoreMigrations {

    /**
     * Version 1 → 2: colour correction.
     *
     * Three additions. `color_presets` mirrors `crosshair_presets` — a flat row per preset, one
     * column per slider. `game_profiles.color_preset_id` is nullable with no default because null
     * is the honest value for a profile written before this feature existed: it asked for nothing
     * to be done to the display, and a default of any preset id would silently start correcting
     * the colour of every game the user already had a profile for. The two `sessions` columns are
     * nullable for the same reason — a session recorded last month has no colour reading, and NULL
     * says that where an empty string would read as "no correction was active", a claim this app
     * has no evidence for.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `color_presets` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`red_gain` INTEGER NOT NULL, " +
                    "`green_gain` INTEGER NOT NULL, " +
                    "`blue_gain` INTEGER NOT NULL, " +
                    "`gamma_mode` TEXT NOT NULL, " +
                    "`gamma` INTEGER NOT NULL, " +
                    "`red_gamma` INTEGER NOT NULL, " +
                    "`green_gamma` INTEGER NOT NULL, " +
                    "`blue_gamma` INTEGER NOT NULL, " +
                    "`saturation` INTEGER NOT NULL, " +
                    "`contrast` INTEGER NOT NULL, " +
                    "`hue_degrees` INTEGER NOT NULL, " +
                    "`brightness_offset` INTEGER NOT NULL, " +
                    "`vision_filter` TEXT NOT NULL, " +
                    "`invert_colors` INTEGER NOT NULL)",
            )
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `color_preset_id` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `color_preset` TEXT")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `color_values` TEXT")
        }
    }

    /**
     * Version 2 → 3: per-game display size.
     *
     * One nullable TEXT column holding a `WxH` token, and nullable for a sharper version of the
     * reason `color_preset_id` is. A `wm size` override outlives a reboot and is put back only
     * because a profile carrying one says to put it back; a default here would hand every existing
     * profile a size it never asked for, and the first launch after the update would stretch the
     * display of every game the user already had configured.
     *
     * TEXT rather than two integers so that a width cannot exist without a height. The token is
     * parsed on the way out and an unrecognised one reads as null, which is the same as the column
     * being absent — so a row from a hand-edited database costs the user nothing.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `display_size` TEXT")
        }
    }

    /**
     * Version 3 → 4: the per-game switch for closing background apps at launch.
     *
     * The first additive column in this file with a default, and the first that is `NOT NULL`. Both
     * follow from what the column means: the other three additions were "which preset, if any", where
     * absence is a complete answer, and this one is "should GameCore close your other apps", where
     * absence is not an answer at all. `DEFAULT 0` is the whole point — every profile that existed
     * before this feature did reads back with the feature off, which is also what a profile created
     * after it reads back as until the user turns it on.
     *
     * The entity field is a plain non-null `Boolean` with no `@ColumnInfo(defaultValue = …)`: the
     * default belongs to this migration, which is where existing rows are filled in, and declaring it
     * on the entity as well would put a `defaultValue` in the exported schema that the migrated table
     * does not carry, failing Room's own schema verification for a value nothing reads.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `game_profiles` " +
                    "ADD COLUMN `free_ram_on_launch` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    /**
     * Version 4 → 5: the per-session latency probe log.
     *
     * Six nullable INTEGER columns on `sessions`, and nullable rather than `DEFAULT 0` for the reason
     * the colour columns are: absence here is a complete answer. A session recorded before this feature
     * existed had no log kept for it, and filling those rows with zeroes would state that no probe
     * failed and none spiked during a session nobody was counting — a measurement invented by a
     * migration. NULL reads back as "no log", which is what happened.
     *
     * `latency_probes` is the presence flag the mapper tests, so all six are written together or not at
     * all. Deliberately six columns and not a table: the samples are already summarised by the time
     * they get here, and a session's probe log is written with the session and read with it.
     */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `latency_probes` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `latency_failed` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `latency_spikes` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `latency_worst` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `latency_jitter` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `latency_failed_run` INTEGER")
        }
    }

    /**
     * Version 5 → 6: the per-game CPU core preset.
     *
     * One nullable TEXT column holding a `CpuAffinityPreset` name, and nullable for the plainest
     * version of the reason `display_size` is: null is not a placeholder here, it is the feature's own
     * default. There is no `LEAVE_TO_OS` member to fill existing rows with, because leaving the
     * scheduler alone is the absence of an instruction rather than an instruction — so a `NOT NULL
     * DEFAULT` here would have had to invent a value for a state the enum deliberately does not name.
     *
     * A name this build does not recognise reads back as null through `Mappers.toModel`, and the
     * profile simply stops choosing cores. That is the safe direction: the failure mode of the wrong
     * answer is a game pinned to cores nobody picked.
     */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `cpu_affinity` TEXT")
        }
    }

    /**
     * Version 6 → 7: the Aim Lab tables.
     *
     * Six new tables, no change to any existing one — the largest single migration in this file and still
     * strictly additive. The `CREATE TABLE`/`CREATE INDEX` text matches what Room generates for the
     * entities in `AimLabEntities.kt`, verified against the exported `7.json` after the first build, so
     * Room's open-time schema check passes. Autogenerated `Long` ids are
     * `INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL`; booleans are `INTEGER NOT NULL`; nullable columns omit
     * `NOT NULL`. The controls table has a composite primary key and the records table a unique index on
     * its four key columns, which is what makes a personal record an upsert rather than a read-then-write.
     *
     * There is nothing to back-fill: a user updating from 6 simply has no Aim Lab history yet, which is the
     * truth, so every table starts empty. No `fallbackToDestructiveMigration`, here as everywhere.
     */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `aimlab_sessions` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`mode` TEXT NOT NULL, " +
                    "`difficulty` TEXT NOT NULL, " +
                    "`started_at` INTEGER NOT NULL, " +
                    "`ended_at` INTEGER NOT NULL, " +
                    "`weapon_name` TEXT, " +
                    "`sensitivity_name` TEXT, " +
                    "`score` INTEGER NOT NULL, " +
                    "`hits` INTEGER NOT NULL, " +
                    "`shots` INTEGER NOT NULL, " +
                    "`targets_missed` INTEGER NOT NULL, " +
                    "`reaction_attempts` INTEGER NOT NULL, " +
                    "`reaction_fastest` INTEGER NOT NULL, " +
                    "`reaction_slowest` INTEGER NOT NULL, " +
                    "`reaction_avg` REAL NOT NULL, " +
                    "`reaction_median` REAL NOT NULL, " +
                    "`avg_acquire` REAL NOT NULL, " +
                    "`tracking_error_avg` REAL NOT NULL, " +
                    "`time_on_target` REAL NOT NULL, " +
                    "`recoil_compensation` REAL NOT NULL, " +
                    "`gyro_stability` REAL NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_aimlab_sessions_mode` ON `aimlab_sessions` (`mode`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_aimlab_sessions_started_at` " +
                    "ON `aimlab_sessions` (`started_at`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `aimlab_weapons` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`category` TEXT NOT NULL, " +
                    "`fire_rate_rpm` INTEGER NOT NULL, " +
                    "`magazine_size` INTEGER NOT NULL, " +
                    "`reload_millis` INTEGER NOT NULL, " +
                    "`ads_time_millis` INTEGER NOT NULL, " +
                    "`movement_penalty` REAL NOT NULL, " +
                    "`spread` REAL NOT NULL, " +
                    "`vertical_per_shot` REAL NOT NULL, " +
                    "`horizontal_per_shot` REAL NOT NULL, " +
                    "`randomness` REAL NOT NULL, " +
                    "`recovery_per_second` REAL NOT NULL, " +
                    "`is_built_in` INTEGER NOT NULL)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `aimlab_sensitivities` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`preset` TEXT NOT NULL, " +
                    "`camera_sensitivity` REAL NOT NULL, " +
                    "`ads_multiplier` REAL NOT NULL, " +
                    "`gyro_sensitivity` REAL NOT NULL, " +
                    "`gyro_ads_multiplier` REAL NOT NULL, " +
                    "`horizontal_scale` REAL NOT NULL, " +
                    "`vertical_scale` REAL NOT NULL, " +
                    "`deadzone_percent` INTEGER NOT NULL, " +
                    "`smoothing_percent` INTEGER NOT NULL, " +
                    "`response_exponent` REAL NOT NULL, " +
                    "`invert_x` INTEGER NOT NULL, " +
                    "`invert_y` INTEGER NOT NULL)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `aimlab_layouts` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `aimlab_controls` (" +
                    "`layout_id` INTEGER NOT NULL, " +
                    "`role` TEXT NOT NULL, " +
                    "`x_fraction` REAL NOT NULL, " +
                    "`y_fraction` REAL NOT NULL, " +
                    "`width_fraction` REAL NOT NULL, " +
                    "`height_fraction` REAL NOT NULL, " +
                    "`opacity_percent` INTEGER NOT NULL, " +
                    "`shape` TEXT NOT NULL, " +
                    "`enabled` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`layout_id`, `role`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_aimlab_controls_layout_id` " +
                    "ON `aimlab_controls` (`layout_id`)",
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `aimlab_records` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`mode` TEXT NOT NULL, " +
                    "`difficulty` TEXT NOT NULL, " +
                    "`weapon_name` TEXT, " +
                    "`metric` TEXT NOT NULL, " +
                    "`value` REAL NOT NULL, " +
                    "`previous_value` REAL, " +
                    "`achieved_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_aimlab_records_mode_difficulty_weapon_name_metric` " +
                    "ON `aimlab_records` (`mode`, `difficulty`, `weapon_name`, `metric`)",
            )
        }
    }

    /**
     * Version 7 → 8: the scoring/rendering generation stamp for the first-person 3D rewrite.
     *
     * The 3D view measures aim in angles and hits by ray–sphere, so its scores are not comparable with
     * the flat 2D arena's (§6). Two additive columns record which engine wrote a row: `scoring_version`
     * on `aimlab_sessions` and on `aimlab_records`. Both are `NOT NULL DEFAULT 1` — every row that
     * already exists was written by the 2D engine, and 1 is `SessionSummary.SCORING_VERSION_2D`, so a
     * user's whole history back-fills to "legacy 2D" without a value being invented for it. New rows
     * write 2 (the 3D generation).
     *
     * The records table's unique key gains `scoring_version`, so a 3D record and a 2D record for the same
     * mode/difficulty/weapon/metric are separate rows that never overwrite each other and are never
     * ranked against one another. The old four-column unique index is dropped and recreated with the
     * fifth column; SQLite has no `ALTER INDEX`, so it is a drop-and-create, which is safe because an
     * index carries no data. Strictly additive to the tables themselves — no row is dropped or rewritten,
     * and there is no `fallbackToDestructiveMigration`, here as everywhere.
     */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `aimlab_sessions` ADD COLUMN `scoring_version` INTEGER NOT NULL DEFAULT 1",
            )
            db.execSQL(
                "ALTER TABLE `aimlab_records` ADD COLUMN `scoring_version` INTEGER NOT NULL DEFAULT 1",
            )
            // Re-key the records uniqueness to include the generation, so 2D and 3D records coexist.
            db.execSQL("DROP INDEX IF EXISTS `index_aimlab_records_mode_difficulty_weapon_name_metric`")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_aimlab_records_mode_difficulty_weapon_name_metric_scoring_version` " +
                    "ON `aimlab_records` (`mode`, `difficulty`, `weapon_name`, `metric`, `scoring_version`)",
            )
        }
    }

    /**
     * Version 8 → 9: per-orientation control placements for landscape support.
     *
     * One additive column, `orientation`, on `aimlab_controls`, `NOT NULL DEFAULT 'PORTRAIT'` — so every
     * control row that already exists becomes its layout's portrait set, which is exactly what it was
     * before landscape existed. No row is dropped or rewritten and no existing layout loses a control.
     *
     * The controls table's primary key was `(layout_id, role)`; it becomes `(layout_id, role,
     * orientation)` so one role can hold a portrait placement and a landscape placement in the same
     * layout. SQLite cannot alter a primary key in place, so the table is rebuilt: create the new table,
     * copy every existing row into it (stamped `PORTRAIT`), drop the old, rename. This is the standard
     * SQLite table-rebuild and it preserves every row — the `INSERT … SELECT` carries the data across
     * before the old table is dropped. The `CREATE TABLE`/index text matches what Room generates for the
     * updated `AimLabControlEntity`, verified against the exported `9.json`.
     */
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `aimlab_controls_new` (" +
                    "`layout_id` INTEGER NOT NULL, " +
                    "`role` TEXT NOT NULL, " +
                    "`x_fraction` REAL NOT NULL, " +
                    "`y_fraction` REAL NOT NULL, " +
                    "`width_fraction` REAL NOT NULL, " +
                    "`height_fraction` REAL NOT NULL, " +
                    "`opacity_percent` INTEGER NOT NULL, " +
                    "`shape` TEXT NOT NULL, " +
                    "`enabled` INTEGER NOT NULL, " +
                    "`orientation` TEXT NOT NULL DEFAULT 'PORTRAIT', " +
                    "PRIMARY KEY(`layout_id`, `role`, `orientation`))",
            )
            db.execSQL(
                "INSERT INTO `aimlab_controls_new` (" +
                    "`layout_id`, `role`, `x_fraction`, `y_fraction`, `width_fraction`, " +
                    "`height_fraction`, `opacity_percent`, `shape`, `enabled`, `orientation`) " +
                    "SELECT `layout_id`, `role`, `x_fraction`, `y_fraction`, `width_fraction`, " +
                    "`height_fraction`, `opacity_percent`, `shape`, `enabled`, 'PORTRAIT' " +
                    "FROM `aimlab_controls`",
            )
            db.execSQL("DROP TABLE `aimlab_controls`")
            db.execSQL("ALTER TABLE `aimlab_controls_new` RENAME TO `aimlab_controls`")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_aimlab_controls_layout_id` " +
                    "ON `aimlab_controls` (`layout_id`)",
            )
        }
    }

    /**
     * Version 9 → 10: weapon fire modes.
     *
     * Two additive columns on `aimlab_weapons`: `fire_mode` (`NOT NULL DEFAULT 'AUTO'`) and `burst_count`
     * (`NOT NULL DEFAULT 3`). Every weapon that existed before fire modes fired automatically — which is
     * what the loop already did — so an old row reads back unchanged. Strictly additive; no row is dropped
     * or rewritten, no `fallbackToDestructiveMigration`.
     */
    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `aimlab_weapons` ADD COLUMN `fire_mode` TEXT NOT NULL DEFAULT 'AUTO'")
            db.execSQL("ALTER TABLE `aimlab_weapons` ADD COLUMN `burst_count` INTEGER NOT NULL DEFAULT 3")
        }
    }

    /**
     * Version 10 → 11: the 3.5 features' per-profile settings and session-summary columns.
     *
     * The one additive migration for the whole 3.5 run, and it is additive in the strictest sense: every
     * statement is an `ALTER TABLE … ADD COLUMN`, no table is rebuilt, no row is rewritten, no index
     * changes. Every new profile column defaults to the feature being off (or its parameter absent), so a
     * profile written by 3.4 reads back through the mappers exactly as it did — thermal auto-downshift,
     * the network check and "keep full performance" are all off, which is also a new profile's default.
     * The session columns are all nullable with no default: a session recorded before these features ran,
     * or one where the feature was off, has nothing to report and reads NULL, which the mappers turn back
     * into "not recorded" rather than a row of zeroes that would read as a real measurement.
     *
     * The column names and types match [GameProfileEntity] and [SessionEntity] exactly, so Room's own
     * schema validation against `11.json` passes without a rebuild.
     */
    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // --- game_profiles: thermal auto-downshift (§B) ---
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_downshift_enabled` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_limit_deci` INTEGER")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_status_floor` TEXT")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_floor_rate` REAL")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_hysteresis_deci` INTEGER")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_sustain_hot_millis` INTEGER")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_sustain_cool_millis` INTEGER")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `thermal_min_interval_millis` INTEGER")
            // --- game_profiles: network check (§C) ---
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `network_check_enabled` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `network_prelaunch_warn` INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `network_alerts_enabled` INTEGER NOT NULL DEFAULT 0")
            // --- game_profiles: full performance (§D) ---
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `full_performance_enabled` INTEGER NOT NULL DEFAULT 0")

            // --- sessions: 3.5 summary columns, all nullable ---
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `downshift_count` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `lowest_rate_hz` REAL")
            // Just the transport for the network side: the session's latency average is already
            // `avg_latency` (v5) and its variability the `latency_*` columns, and this app stores no
            // packet-loss figure it cannot measure. A parallel avg/jitter/loss trio here would only
            // duplicate or invent those, so it is not added.
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `transport` TEXT")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `full_performance_overridden` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `system_reenabled_saver` INTEGER")
        }
    }

    /**
     * Version 11 → 12: the per-profile resolution override (§B) and its session record.
     *
     * Two additive columns, one on each table, and additive in the strictest sense — both are
     * `ALTER TABLE … ADD COLUMN … TEXT` with no default, no table rebuilt, no row rewritten, no index
     * touched. `game_profiles.resolution_override` holds a [com.gamecore.core.model.ResolutionScale]
     * name, NULL meaning "leave the resolution alone", so every profile written before this feature
     * existed reads back with the override off — which is also a new profile's default. `sessions
     * .resolution_applied` is the session record of what was applied, NULL for a session that predates
     * the feature or ran without it. The mappers parse both by name and fall back to null, so a NULL
     * column is read as "not set" rather than a spurious `FULL`.
     *
     * The column names and types match [GameProfileEntity] and [SessionEntity] exactly, so Room's
     * schema validation against `12.json` passes without a rebuild.
     */
    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `resolution_override` TEXT")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `resolution_applied` TEXT")
        }
    }

    /**
     * Version 12 → 13: the config-editor backup ledger.
     *
     * One new table, `config_backups`, and nothing touched on any existing one — additive in the
     * same strict sense as the Aim Lab tables were: a `CREATE TABLE` and two `CREATE INDEX`, no drop,
     * no rewrite, no column added to a table that already held rows. A user updating from 12 has no
     * config backups yet — that is the truth — so the table starts empty and there is nothing to
     * back-fill.
     *
     * The table is the ledger for §A6's "first edit preserves the original" rule: it records that a
     * file was copied aside, where the copy is, and enough to warn and restore, never the bytes. The
     * unique index on `backup_path` is load-bearing rather than an optimisation — it is what makes the
     * original's first-write-wins a database invariant, so `insertIfAbsent` on the deterministic
     * original path can never overwrite the one untouched copy. `kind` holds a
     * [com.gamecore.core.model.ConfigBackupKind] name, parsed back defensively like every enum here.
     *
     * The `CREATE TABLE`/`CREATE INDEX` text matches what Room generates for [ConfigBackupEntity],
     * verified against the exported `13.json` after the build — an autogenerated `Long` id is
     * `INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL`, nullable columns omit `NOT NULL`. No
     * `fallbackToDestructiveMigration`, here as everywhere.
     */
    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `config_backups` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`package_name` TEXT NOT NULL, " +
                    "`user_id` INTEGER NOT NULL, " +
                    "`relative_path` TEXT NOT NULL, " +
                    "`backup_path` TEXT NOT NULL, " +
                    "`kind` TEXT NOT NULL, " +
                    "`label` TEXT, " +
                    "`size_bytes` INTEGER NOT NULL, " +
                    "`sha256` TEXT, " +
                    "`source_last_update_time` INTEGER, " +
                    "`created_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_config_backups_backup_path` " +
                    "ON `config_backups` (`backup_path`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS " +
                    "`index_config_backups_package_name_user_id_relative_path` " +
                    "ON `config_backups` (`package_name`, `user_id`, `relative_path`)",
            )
        }
    }

    /**
     * Version 13 → 14: Instant Replay (§3.6), five additive columns across the two existing tables and
     * nothing else touched — additive in the strictest sense, every one an `ALTER TABLE … ADD COLUMN`
     * with no table rebuilt, no row rewritten, no index changed. Template is [MIGRATION_10_11] (both
     * tables, NOT-NULL toggles carry their DEFAULT here) and [MIGRATION_11_12] (nullable session record,
     * no default).
     *
     * `game_profiles` gets the opt-in and its two settings, NOT-NULL with a DEFAULT so every profile
     * written before this feature existed reads the feature off / the 30s default window / audio off —
     * which is also a new profile's default. The DEFAULT lives here in the migration only; the matching
     * entity fields carry a Kotlin default and NO `@ColumnInfo(defaultValue=)`, or the exported `14.json`
     * would disagree with what this migration wrote and fail Room's open check.
     *
     * `sessions` gets the two-column session record, both nullable with no default: a session that ran
     * with the feature off, or one recorded before it existed, has nothing to report and reads NULL,
     * which the mappers turn back into "not recorded" rather than a `0` that would read as a real total.
     *
     * The column names and types match [GameProfileEntity] and [SessionEntity] exactly, so Room's schema
     * validation against `14.json` passes without a rebuild.
     */
    val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // --- game_profiles: Instant Replay opt-in + settings (§3.6) ---
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `instant_replay_enabled` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `instant_replay_buffer_seconds` INTEGER NOT NULL DEFAULT 30")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `instant_replay_include_audio` INTEGER NOT NULL DEFAULT 0")
            // --- sessions: Instant Replay record, both nullable ---
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `instant_replay_used` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `clips_saved` INTEGER")
        }
    }

    /**
     * Version 14 → 15: Charge bypass (§3.5 power). One additive column on `game_profiles` and nothing
     * else touched — a single `ALTER TABLE … ADD COLUMN`, no table rebuilt, no row rewritten. Template is
     * the `game_profiles` half of [MIGRATION_13_14]: a NOT-NULL toggle that carries its DEFAULT here in
     * the migration only, so every profile written before this feature existed reads the feature off,
     * which is also a new profile's default.
     *
     * The DEFAULT lives here and NOT as a `@ColumnInfo(defaultValue=)` on the entity field, or the
     * exported `15.json` would disagree with what this migration wrote and fail Room's open check. The
     * column name and type match [GameProfileEntity.chargeBypassEnabled] exactly, so schema validation
     * against `15.json` passes without a rebuild.
     */
    val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `charge_bypass_enabled` INTEGER NOT NULL DEFAULT 0")
        }
    }

    /**
     * Version 15 → 16: the per-game volume-button point trigger (§3.7). Nine additive columns on
     * `game_profiles` and nothing else touched — every one an `ALTER TABLE … ADD COLUMN`, no table rebuilt,
     * no row rewritten, no index changed. Template is the `game_profiles` half of [MIGRATION_13_14]: a
     * NOT-NULL toggle carrying its DEFAULT here in the migration only, beside eight nullable columns that
     * carry none.
     *
     * `volume_trigger_enabled` is the per-game switch, NOT-NULL with `DEFAULT 0`, so every profile written
     * before this feature existed reads the trigger off — which is also a new profile's default. The eight
     * per-key columns are nullable with no default: a key with no `_mode` is unassigned, a point whose two
     * fraction columns are NULL was never placed, and a NULL hold falls back in the mapper. NULL is the
     * honest value for all of them on a pre-feature row, exactly as `cpu_affinity` and `display_size` are
     * NULL on the rows that predate them.
     *
     * The DEFAULT on the toggle lives here and NOT as a `@ColumnInfo(defaultValue=)` on the entity field, or
     * the exported `16.json` would disagree with what this migration wrote and fail Room's open check. The
     * column names and types match [GameProfileEntity] exactly, so schema validation against `16.json`
     * passes without a rebuild.
     */
    val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_enabled` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_up_x` REAL")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_up_y` REAL")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_up_mode` TEXT")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_up_hold_ms` INTEGER")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_down_x` REAL")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_down_y` REAL")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_down_mode` TEXT")
            db.execSQL("ALTER TABLE `game_profiles` ADD COLUMN `volume_trigger_down_hold_ms` INTEGER")
        }
    }

    /**
     * Version 16 → 17: the durable plugin automation history ledger.
     *
     * One new table, `plugin_automation_events`, and nothing touched on any existing one — additive in
     * the same strict sense as [MIGRATION_12_13]'s `config_backups`: a `CREATE TABLE` and one `CREATE
     * INDEX`, no drop, no rewrite, no column added to a table that already held rows. A user updating
     * from 16 has no plugin automation history yet — that is the truth — so the table starts empty and
     * there is nothing to back-fill.
     *
     * The table is the long-lived record behind [com.gamecore.core.plugin.PluginAutomationHistoryStore]:
     * one row per [com.gamecore.core.plugin.AuditEntry] that has crossed the persistence boundary, the
     * trail the user reviews after a plugin has misbehaved out of sight. The index on `pluginId` is what
     * keeps a per-plugin review, the user's per-plugin clear and an uninstall's delete from scanning the
     * whole table as it fills toward its retention cap; it is non-unique because one plugin writes many
     * lines. `outcome` holds a [com.gamecore.core.plugin.AuditEntry.Outcome] name, parsed back
     * defensively like every enum here, so a row written by an older build stays readable after the enum
     * grows a case.
     *
     * The `CREATE TABLE`/`CREATE INDEX` text matches what Room generates for [PluginAutomationEventEntity],
     * verified against the exported `17.json` after the build — the autogenerated `Long` id is
     * `INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL`, the one nullable column `durationMillis` omits
     * `NOT NULL`, and the columns carry the entity's own property names because that entity declares no
     * snake_case `@ColumnInfo` aliases. A column that differed from the entity in name, affinity or
     * nullability would fail Room's schema validation on open — on launch, for every user who updates —
     * so this SQL is exact rather than approximate. No `fallbackToDestructiveMigration`, here as everywhere.
     */
    val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `plugin_automation_events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`timestampMillis` INTEGER NOT NULL, " +
                    "`pluginId` TEXT NOT NULL, " +
                    "`operation` TEXT NOT NULL, " +
                    "`outcome` TEXT NOT NULL, " +
                    "`detail` TEXT NOT NULL, " +
                    "`durationMillis` INTEGER)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_plugin_automation_events_pluginId` " +
                    "ON `plugin_automation_events` (`pluginId`)",
            )
        }
    }

    /**
     * Version 17 → 18: the two composed-dashboard tables, strictly additive.
     *
     * Two `CREATE TABLE`s and one `CREATE INDEX` in the same mould as [MIGRATION_16_17] — nothing
     * dropped or rewritten, no column added to a populated table. A user updating from 17 has composed no
     * dashboard yet, so both tables start empty with nothing to back-fill; the first row is written by the
     * first real edit (see [com.gamecore.data.repository.DashboardRepository]).
     *
     * `dashboard_layouts` holds a layout's identity, `dashboard_items` its ordered references joined by
     * `layoutId`; the non-unique index on that column keeps a per-layout read and a save's wholesale
     * item-replace off a full-table scan. No foreign key — items are rewritten as a set and deleted with
     * their layout — matching the no-cascade discipline the other config tables keep.
     *
     * The DDL matches what Room generates for [DashboardLayoutEntity] and [DashboardItemEntity], verified
     * against the exported `18.json`: a difference in a column's name, affinity or nullability would fail
     * Room's validation on open. No `fallbackToDestructiveMigration`, here as everywhere.
     */
    val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `dashboard_layouts` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`schemaVersion` INTEGER NOT NULL, " +
                    "`isSelected` INTEGER NOT NULL, " +
                    "`createdAtMillis` INTEGER NOT NULL, " +
                    "`updatedAtMillis` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `dashboard_items` (" +
                    "`itemId` TEXT NOT NULL, " +
                    "`layoutId` INTEGER NOT NULL, " +
                    "`kind` TEXT NOT NULL, " +
                    "`pluginId` TEXT NOT NULL, " +
                    "`refId` TEXT NOT NULL, " +
                    "`position` INTEGER NOT NULL, " +
                    "`visible` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`itemId`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_dashboard_items_layoutId` " +
                    "ON `dashboard_items` (`layoutId`)",
            )
        }
    }

    /**
     * Version 18 → 19: the conditions the session opened in.
     *
     * Three nullable columns on `sessions` and nothing else touched — every one an
     * `ALTER TABLE … ADD COLUMN`, no table rebuilt, no row rewritten, no index changed. Template is
     * [MIGRATION_13_14]'s sessions half: nullable with no default, because absence is a complete answer.
     * A session recorded before the opening snapshot carried these readings has nothing to report and
     * reads NULL, which the mappers keep distinct from a `false` that would read as "the condition was
     * measured and was off". `thermal_status` holds a [com.gamecore.core.model.ThermalStatus] name,
     * `power_saver` the system power-save flag, and `refresh_capped` whether the display's active mode was
     * below the peak it reported at that instant.
     *
     * The column names and types match [SessionEntity] exactly, so Room's schema validation against
     * `19.json` passes without a rebuild.
     */
    val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `thermal_status` TEXT")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `power_saver` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `refresh_capped` INTEGER")
        }
    }

    /**
     * Version 19 → 20: the session event timeline.
     *
     * One new table and one index, strictly additive — no column on a populated table is touched and
     * no row is rewritten. A user updating from 19 has no events for their old sessions, which is the
     * truth about those sessions: the feature did not exist while they ran, and an empty timeline is
     * what the report should show rather than a back-filled guess.
     *
     * The DDL matches [SessionEventEntity] and the generated `20.json` exactly: a column that differs
     * in name, affinity or nullability fails Room's schema validation on open. `detail` and `value`
     * are nullable with no default because absence is a complete answer for both; `kind` is the
     * [com.gamecore.core.model.SessionEventKind] name, not an ordinal. The index is on `session_id`
     * alone, which is the only predicate the read side uses; ordering by `elapsed_millis` happens
     * within that small subset and does not need a covering index.
     */
    val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `session_events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`session_id` INTEGER NOT NULL, " +
                    "`elapsed_millis` INTEGER NOT NULL, " +
                    "`kind` TEXT NOT NULL, " +
                    "`detail` TEXT, " +
                    "`value` REAL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_session_events_session_id` " +
                    "ON `session_events` (`session_id`)",
            )
        }
    }

    /**
     * Version 20 → 21: saved controller profiles and drift-run summaries.
     *
     * Two new tables and four indexes, strictly additive. No column on a populated table is altered and no
     * row is rewritten, so a user updating from 20 keeps every session, profile and plugin record. The
     * tables are empty after the migration, which is the truth: no controller result existed before the
     * feature did, and a back-filled row would be an invented measurement.
     *
     * The DDL matches [ControllerProfileEntity], [ControllerTestResultEntity] and the generated `21.json`
     * exactly — name, affinity and nullability all have to agree or Room refuses to open the database.
     * Repeated text values (`curve`, `stick`, `verdict`) are stored as their enum names, not ordinals, and
     * the mappers drop an unrecognised name instead of defaulting it.
     */
    val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `controller_profiles` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`device_signature` TEXT NOT NULL, " +
                    "`device_name` TEXT NOT NULL, " +
                    "`deadzone` REAL NOT NULL, " +
                    "`curve` TEXT NOT NULL, " +
                    "`exponent` REAL NOT NULL, " +
                    "`drift_offset` REAL NOT NULL, " +
                    "`drift_jitter` REAL NOT NULL, " +
                    "`notes` TEXT NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_controller_profiles_device_signature` " +
                    "ON `controller_profiles` (`device_signature`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_controller_profiles_updated_at` " +
                    "ON `controller_profiles` (`updated_at`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `controller_test_results` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`device_signature` TEXT NOT NULL, " +
                    "`device_name` TEXT NOT NULL, " +
                    "`stick` TEXT NOT NULL, " +
                    "`started_at` INTEGER NOT NULL, " +
                    "`duration_ms` INTEGER NOT NULL, " +
                    "`sample_count` INTEGER NOT NULL, " +
                    "`offset_x` REAL NOT NULL, " +
                    "`offset_y` REAL NOT NULL, " +
                    "`offset_magnitude` REAL NOT NULL, " +
                    "`jitter` REAL NOT NULL, " +
                    "`stability_percent` REAL NOT NULL, " +
                    "`peak_magnitude` REAL NOT NULL, " +
                    "`verdict` TEXT NOT NULL, " +
                    "`offset_threshold` REAL NOT NULL, " +
                    "`jitter_threshold` REAL NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_controller_test_results_device_signature` " +
                    "ON `controller_test_results` (`device_signature`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_controller_test_results_started_at` " +
                    "ON `controller_test_results` (`started_at`)",
            )
        }
    }

    /**
     * Version 21 → 22: the emulator frontend's ROM library.
     *
     * One new table and three indexes, strictly additive. No populated table is altered and no row is
     * rewritten, so a user updating from 21 keeps every session, profile and controller result. The table
     * starts empty, which is the truth: no ROM had been added before the feature existed.
     *
     * The DDL matches [RomEntity] and the generated `22.json` exactly — name, affinity and nullability all
     * have to agree or Room refuses to open the database. `size_bytes`, `emulator_package` and
     * `last_launched_at` are nullable with no default because absence is a real answer: the provider may
     * not expose a size, no emulator has been chosen yet, and a file has not been launched. The unique
     * index on `uri` is the duplicate rule the repository also checks in memory.
     */
    val MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `rom_library` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`uri` TEXT NOT NULL, " +
                    "`display_name` TEXT NOT NULL, " +
                    "`size_bytes` INTEGER, " +
                    "`extension` TEXT NOT NULL, " +
                    "`system` TEXT NOT NULL, " +
                    "`emulator_package` TEXT, " +
                    "`added_at` INTEGER NOT NULL, " +
                    "`last_launched_at` INTEGER, " +
                    "`launch_count` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_rom_library_uri` " +
                    "ON `rom_library` (`uri`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_rom_library_system` " +
                    "ON `rom_library` (`system`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_rom_library_added_at` " +
                    "ON `rom_library` (`added_at`)",
            )
        }
    }

    /**
     * **Version 23** adds the Smart Intelligence tables.
     *
     * Two strictly additive tables: completed benchmark summaries with the per-window FPS sample
     * set, and the local decision/outcome log the confidence adjustment is computed from. No
     * existing table or row is touched. The summary columns are nullable because a device that
     * never reported a metric must read back as absent rather than zero, and the raw sampling
     * points are deliberately not stored — they exist only to produce the summary and the
     * per-window list.
     */
    val MIGRATION_22_23 = object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `smart_benchmarks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`profile` TEXT NOT NULL, " +
                    "`game_package` TEXT, " +
                    "`game_label` TEXT, " +
                    "`goal` TEXT NOT NULL, " +
                    "`started_at` INTEGER NOT NULL, " +
                    "`ended_at` INTEGER NOT NULL, " +
                    "`sample_count` INTEGER NOT NULL, " +
                    "`duration_ms` INTEGER NOT NULL, " +
                    "`avg_fps` REAL, " +
                    "`lowest_window_fps` REAL, " +
                    "`one_percent_low_fps` REAL, " +
                    "`frame_variation_percent` REAL, " +
                    "`p95_frame_ms` REAL, " +
                    "`p99_frame_ms` REAL, " +
                    "`jank_percent` REAL, " +
                    "`avg_cpu` REAL, " +
                    "`peak_cpu` REAL, " +
                    "`cpu_source` TEXT, " +
                    "`avg_gpu` REAL, " +
                    "`peak_gpu` REAL, " +
                    "`gpu_source` TEXT, " +
                    "`avg_memory` REAL, " +
                    "`peak_memory` REAL, " +
                    "`memory_source` TEXT, " +
                    "`avg_temperature` INTEGER, " +
                    "`peak_temperature` INTEGER, " +
                    "`temperature_source` TEXT, " +
                    "`start_battery` INTEGER, " +
                    "`end_battery` INTEGER, " +
                    "`battery_drain_per_hour` REAL, " +
                    "`battery_source` TEXT, " +
                    "`avg_refresh_rate` REAL, " +
                    "`refresh_rate_source` TEXT, " +
                    "`fps_source` TEXT, " +
                    "`unavailable` TEXT NOT NULL, " +
                    "`fps_windows` TEXT NOT NULL, " +
                    "`baseline_run_id` INTEGER)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_benchmarks_started_at` " +
                    "ON `smart_benchmarks` (`started_at`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_benchmarks_game_package` " +
                    "ON `smart_benchmarks` (`game_package`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `smart_learning_records` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`action_key` TEXT NOT NULL, " +
                    "`game_package` TEXT, " +
                    "`goal` TEXT NOT NULL, " +
                    "`decision` TEXT NOT NULL, " +
                    "`outcome` TEXT NOT NULL, " +
                    "`metric_name` TEXT, " +
                    "`before_value` REAL, " +
                    "`after_value` REAL, " +
                    "`note` TEXT, " +
                    "`source_run_id` INTEGER, " +
                    "`created_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_learning_records_action_key` " +
                    "ON `smart_learning_records` (`action_key`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_learning_records_game_package` " +
                    "ON `smart_learning_records` (`game_package`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_learning_records_created_at` " +
                    "ON `smart_learning_records` (`created_at`)",
            )
        }
    }

    /**
     * **Version 24** adds the tested-action snapshot to benchmark rows.
     *
     * Nine nullable columns, all null for every row written before this version. Null is the
     * honest value: those runs were captured without an immutable action reference, and guessing
     * one from the learning log at read time is exactly the bug this schema change removes. The
     * columns are copied from the confirmed application event rather than joined, so clearing the
     * learning history does not silently rewrite what an old benchmark says it tested.
     */
    val MIGRATION_23_24 = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_record_id` INTEGER",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_key` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_title` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_game_package` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_goal` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_applied_at` INTEGER",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_metrics` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` ADD COLUMN `tested_action_target` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `smart_benchmarks` " +
                    "ADD COLUMN `tested_action_effect_confirmed_at` INTEGER",
            )
        }
    }

    /**
     * Version 24 → 25: the two battery readings a power figure is built from.
     *
     * `session_samples` gains a nullable integer for current in microamps and one for voltage in
     * millivolts. They are appended, nullable and with no default because a sample written before
     * this version has no such measurement, and a default of zero would read as a measured no-draw
     * — the one claim the FPS-per-watt readout must never make. Nothing is rewritten; old sessions
     * simply report no power figure.
     */
    val MIGRATION_24_25 = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `session_samples` ADD COLUMN `current_microamps` INTEGER",
            )
            db.execSQL(
                "ALTER TABLE `session_samples` ADD COLUMN `voltage_millivolts` INTEGER",
            )
        }
    }

    /**
     * Version 25 → 26: the Actions touch record/playback tables.
     *
     * Three new tables and three indexes, strictly additive — no existing table is altered and no row is
     * rewritten, so a user updating from 25 keeps every session, profile, benchmark and controller
     * result. The tables start empty, which is the truth: no recording existed before the feature did.
     *
     * `action_profiles` is keyed by a unique `package_name` because one game has one profile; the two
     * volume columns hold a `VolumeAction` name, parsed defensively above the persistence line. The
     * sequence ids are nullable because an unbound key is a complete state, not a missing one.
     *
     * `action_sequences.document` is the whole point list as one versioned JSON document from
     * [com.gamecore.actions.data.ActionSequenceCodec], not a row per sample. A recording can hold up to
     * 200 000 samples; a point table would make one save 200 000 inserts and one read a 200 000-row join,
     * and would repeat the sequence's name, geometry, repeat and chain on every row. The codec's hard
     * point cap is what keeps a single row bounded, and the point count, duration and screen geometry are
     * denormalised beside the document so the library list never parses JSON. `profile_id` is nullable
     * because an imported sequence may belong to no game yet; its index keeps a per-profile list off a
     * full-table scan.
     *
     * `action_triggers` has a unique `(profile_id, slot)` index, which is what makes "slot 3" mean one
     * button. A save replaces the set wholesale inside [ActionsDao.replaceTriggers]. `visible` is
     * `INTEGER NOT NULL` because SQLite has no boolean type and Room maps a Kotlin `Boolean` to 0/1.
     *
     * There are no foreign keys, matching the other config tables: the cascade is one explicit
     * transaction in [ActionsDao.deleteProfileCascade], and this migration cannot fail halfway on a
     * constraint order. The DDL matches the entities and the generated `26.json` exactly — a difference
     * in a column's name, affinity or nullability fails Room's validation on open.
     */
    val MIGRATION_25_26 = object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `action_profiles` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`package_name` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`volume_up` TEXT NOT NULL, " +
                    "`volume_down` TEXT NOT NULL, " +
                    "`volume_up_sequence_id` INTEGER, " +
                    "`volume_down_sequence_id` INTEGER, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_action_profiles_package_name` " +
                    "ON `action_profiles` (`package_name`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `action_sequences` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`profile_id` INTEGER, " +
                    "`name` TEXT NOT NULL, " +
                    "`package_name` TEXT, " +
                    "`document` TEXT NOT NULL, " +
                    "`point_count` INTEGER NOT NULL, " +
                    "`duration_us` INTEGER NOT NULL, " +
                    "`screen_width` INTEGER NOT NULL, " +
                    "`screen_height` INTEGER NOT NULL, " +
                    "`rotation` INTEGER NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_action_sequences_profile_id` " +
                    "ON `action_sequences` (`profile_id`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `action_triggers` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`profile_id` INTEGER NOT NULL, " +
                    "`slot` INTEGER NOT NULL, " +
                    "`sequence_id` INTEGER, " +
                    "`label` TEXT NOT NULL, " +
                    "`x_fraction` REAL NOT NULL, " +
                    "`y_fraction` REAL NOT NULL, " +
                    "`size_dp` INTEGER NOT NULL, " +
                    "`opacity_percent` INTEGER NOT NULL, " +
                    "`visible` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_action_triggers_profile_id_slot` " +
                    "ON `action_triggers` (`profile_id`, `slot`)",
            )
        }
    }

    /**
     * The screen-read calibration table and the session columns that keep its readings apart.
     *
     * Three additive statements on existing tables plus one new table. A session recorded before this
     * version has NULL in both screen-read sample columns and both aggregates, which is the truth: no
     * value was read off a game's HUD during it. The calibration table stores shapes and coordinates, not
     * frames; deleting a game's rows is the only cleanup it needs.
     *
     * The unique index is what makes "one calibration per game and geometry" a database invariant rather
     * than a rule the repository has to remember, matching the Actions tables' discipline.
     */
    val MIGRATION_26_27 = object : Migration(26, 27) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `screen_read_calibrations` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`package_name` TEXT NOT NULL, " +
                    "`display_width` INTEGER NOT NULL, " +
                    "`display_height` INTEGER NOT NULL, " +
                    "`density_dpi` INTEGER NOT NULL, " +
                    "`fps_left` INTEGER NOT NULL, " +
                    "`fps_top` INTEGER NOT NULL, " +
                    "`fps_right` INTEGER NOT NULL, " +
                    "`fps_bottom` INTEGER NOT NULL, " +
                    "`ping_left` INTEGER NOT NULL, " +
                    "`ping_top` INTEGER NOT NULL, " +
                    "`ping_right` INTEGER NOT NULL, " +
                    "`ping_bottom` INTEGER NOT NULL, " +
                    "`fps_value` INTEGER NOT NULL, " +
                    "`ping_value` INTEGER NOT NULL, " +
                    "`bank` BLOB, " +
                    "`updated_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_screen_read_calibrations_package_name_display_width_display_height_density_dpi` " +
                    "ON `screen_read_calibrations` " +
                    "(`package_name`, `display_width`, `display_height`, `density_dpi`)",
            )
            db.execSQL("ALTER TABLE `session_samples` ADD COLUMN `screen_read_fps` REAL")
            db.execSQL("ALTER TABLE `session_samples` ADD COLUMN `screen_read_ping` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `avg_screen_read_fps` REAL")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `avg_screen_read_ping` INTEGER")
        }
    }

    /** Every migration, in order, for [androidx.room.RoomDatabase.Builder.addMigrations]. */
    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
        MIGRATION_14_15,
        MIGRATION_15_16,
        MIGRATION_16_17,
        MIGRATION_17_18,
        MIGRATION_18_19,
        MIGRATION_19_20,
        MIGRATION_20_21,
        MIGRATION_21_22,
        MIGRATION_22_23,
        MIGRATION_23_24,
        MIGRATION_24_25,
        MIGRATION_25_26,
        MIGRATION_26_27,
    )
}
