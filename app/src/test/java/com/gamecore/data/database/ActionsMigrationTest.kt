package com.gamecore.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * The 25 → 26 DDL, checked against the entities it has to satisfy.
 *
 * The module has no Robolectric and `room-testing` is on the instrumented classpath only, so this is
 * the same pure-JVM proxy test the session-event and dashboard migrations use: run the migration against
 * a recorder of `execSQL`, then assert the statements are additive and that the column names, affinities
 * and nullability match [ActionProfileEntity], [ActionSequenceEntity] and [ActionTriggerEntity]. A
 * mismatch here is not a failed test on a device — it is a Room schema exception on launch for every user
 * who updates, which is why it is worth a test.
 */
class ActionsMigrationTest {

    private fun recordSql(migration: Migration): List<String> {
        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
            InvocationHandler { _, method, args ->
                if (method.name == "execSQL") {
                    if (args != null && args.isNotEmpty()) statements.add(args[0] as String)
                    null
                } else {
                    defaultValue(method.returnType)
                }
            },
        ) as SupportSQLiteDatabase
        migration.migrate(db)
        return statements
    }

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        Boolean::class.javaPrimitiveType -> false
        Int::class.javaPrimitiveType -> 0
        Long::class.javaPrimitiveType -> 0L
        Short::class.javaPrimitiveType -> 0.toShort()
        Byte::class.javaPrimitiveType -> 0.toByte()
        Double::class.javaPrimitiveType -> 0.0
        Float::class.javaPrimitiveType -> 0.0f
        Char::class.javaPrimitiveType -> ' '
        else -> null
    }

    @Test
    fun `migrates from 25 to 26`() {
        val migration = GameCoreMigrations.MIGRATION_25_26
        assertEquals(25, migration.startVersion)
        assertEquals(26, migration.endVersion)
    }

    @Test
    fun `is registered in ALL`() {
        assertTrue(
            "MIGRATION_25_26 must be appended to GameCoreMigrations.ALL or the Room builder never applies it",
            GameCoreMigrations.ALL.any { it.startVersion == 25 && it.endVersion == 26 },
        )
    }

    @Test
    fun `creates action_profiles with columns matching the entity`() {
        val create = recordSql(GameCoreMigrations.MIGRATION_25_26)
            .single { it.contains("CREATE TABLE") && it.contains("`action_profiles`") }

        assertTrue(create.contains("`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"))
        assertTrue(create.contains("`package_name` TEXT NOT NULL"))
        assertTrue(create.contains("`name` TEXT NOT NULL"))
        assertTrue(create.contains("`volume_up` TEXT NOT NULL"))
        assertTrue(create.contains("`volume_down` TEXT NOT NULL"))
        assertTrue(create.contains("`volume_up_sequence_id` INTEGER"))
        assertTrue(create.contains("`volume_down_sequence_id` INTEGER"))
        assertFalse(create.contains("`volume_up_sequence_id` INTEGER NOT NULL"))
        assertFalse(create.contains("`volume_down_sequence_id` INTEGER NOT NULL"))
        assertTrue(create.contains("`created_at` INTEGER NOT NULL"))
        assertTrue(create.contains("`updated_at` INTEGER NOT NULL"))
    }

    @Test
    fun `creates action_sequences with columns matching the entity`() {
        val create = recordSql(GameCoreMigrations.MIGRATION_25_26)
            .single { it.contains("CREATE TABLE") && it.contains("`action_sequences`") }

        assertTrue(create.contains("`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"))
        assertTrue(create.contains("`profile_id` INTEGER"))
        assertFalse(create.contains("`profile_id` INTEGER NOT NULL"))
        assertTrue(create.contains("`name` TEXT NOT NULL"))
        assertTrue(create.contains("`package_name` TEXT"))
        assertFalse(create.contains("`package_name` TEXT NOT NULL"))
        assertTrue(create.contains("`document` TEXT NOT NULL"))
        assertTrue(create.contains("`point_count` INTEGER NOT NULL"))
        assertTrue(create.contains("`duration_us` INTEGER NOT NULL"))
        assertTrue(create.contains("`screen_width` INTEGER NOT NULL"))
        assertTrue(create.contains("`screen_height` INTEGER NOT NULL"))
        assertTrue(create.contains("`rotation` INTEGER NOT NULL"))
        assertTrue(create.contains("`created_at` INTEGER NOT NULL"))
        assertTrue(create.contains("`updated_at` INTEGER NOT NULL"))
    }

    @Test
    fun `creates action_triggers with columns matching the entity`() {
        val create = recordSql(GameCoreMigrations.MIGRATION_25_26)
            .single { it.contains("CREATE TABLE") && it.contains("`action_triggers`") }

        assertTrue(create.contains("`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"))
        assertTrue(create.contains("`profile_id` INTEGER NOT NULL"))
        assertTrue(create.contains("`slot` INTEGER NOT NULL"))
        assertTrue(create.contains("`sequence_id` INTEGER"))
        assertFalse(create.contains("`sequence_id` INTEGER NOT NULL"))
        assertTrue(create.contains("`label` TEXT NOT NULL"))
        assertTrue(create.contains("`x_fraction` REAL NOT NULL"))
        assertTrue(create.contains("`y_fraction` REAL NOT NULL"))
        assertTrue(create.contains("`size_dp` INTEGER NOT NULL"))
        assertTrue(create.contains("`opacity_percent` INTEGER NOT NULL"))
        assertTrue(create.contains("`visible` INTEGER NOT NULL"))
    }

    @Test
    fun `adds the package name unique index`() {
        val index = recordSql(GameCoreMigrations.MIGRATION_25_26)
            .single { it.contains("INDEX") && it.contains("`index_action_profiles_package_name`") }

        assertTrue(index.contains("CREATE UNIQUE INDEX IF NOT EXISTS"))
        assertTrue(index.contains("ON `action_profiles` (`package_name`)"))
    }

    @Test
    fun `adds the sequence profile index`() {
        val index = recordSql(GameCoreMigrations.MIGRATION_25_26)
            .single { it.contains("INDEX") && it.contains("`index_action_sequences_profile_id`") }

        assertTrue(index.contains("ON `action_sequences` (`profile_id`)"))
    }

    @Test
    fun `adds the trigger slot unique index`() {
        val index = recordSql(GameCoreMigrations.MIGRATION_25_26)
            .single { it.contains("INDEX") && it.contains("`index_action_triggers_profile_id_slot`") }

        assertTrue(index.contains("CREATE UNIQUE INDEX IF NOT EXISTS"))
        assertTrue(index.contains("ON `action_triggers` (`profile_id`, `slot`)"))
    }

    @Test
    fun `does not rewrite or drop any existing row`() {
        val statements = recordSql(GameCoreMigrations.MIGRATION_25_26)

        assertEquals(6, statements.size)
        statements.forEach { sql ->
            assertTrue("expected additive DDL, got: $sql", sql.startsWith("CREATE "))
            assertFalse(sql.contains("DROP", ignoreCase = true))
            assertFalse(sql.contains("ALTER", ignoreCase = true))
        }
    }
}
