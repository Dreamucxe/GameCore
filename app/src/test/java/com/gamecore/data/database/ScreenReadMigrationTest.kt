package com.gamecore.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * The 26 → 27 DDL, checked against the entities it has to satisfy.
 *
 * Same pure-JVM proxy as [ActionsMigrationTest]: run the migration against a recorder of `execSQL`, then
 * assert the statements are additive and that the table, index and columns match
 * [ScreenReadCalibrationEntity], [SessionEntity] and [SessionSampleEntity]. Upgrading a phone must not hit
 * a Room schema exception on launch, and there is no Robolectric here to catch it any other way.
 */
class ScreenReadMigrationTest {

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
    fun `migrates from 26 to 27`() {
        val migration = GameCoreMigrations.MIGRATION_26_27
        assertEquals(26, migration.startVersion)
        assertEquals(27, migration.endVersion)
    }

    @Test
    fun `is registered in ALL`() {
        assertTrue(
            "MIGRATION_26_27 must be appended to GameCoreMigrations.ALL or the Room builder never applies it",
            GameCoreMigrations.ALL.any { it.startVersion == 26 && it.endVersion == 27 },
        )
    }

    @Test
    fun `creates the calibration table with the entity's columns`() {
        val create = recordSql(GameCoreMigrations.MIGRATION_26_27)
            .single { it.startsWith("CREATE TABLE IF NOT EXISTS `screen_read_calibrations`") }
        listOf(
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL",
            "`package_name` TEXT NOT NULL",
            "`display_width` INTEGER NOT NULL",
            "`display_height` INTEGER NOT NULL",
            "`density_dpi` INTEGER NOT NULL",
            "`fps_left` INTEGER NOT NULL",
            "`fps_top` INTEGER NOT NULL",
            "`fps_right` INTEGER NOT NULL",
            "`fps_bottom` INTEGER NOT NULL",
            "`ping_left` INTEGER NOT NULL",
            "`ping_top` INTEGER NOT NULL",
            "`ping_right` INTEGER NOT NULL",
            "`ping_bottom` INTEGER NOT NULL",
            "`fps_value` INTEGER NOT NULL",
            "`ping_value` INTEGER NOT NULL",
            "`bank` BLOB",
            "`updated_at` INTEGER NOT NULL",
        ).forEach { column ->
            assertTrue("$column missing from the created table: $create", create.contains(column))
        }
    }

    @Test
    fun `creates the geometry unique index`() {
        val index = recordSql(GameCoreMigrations.MIGRATION_26_27)
            .single { it.startsWith("CREATE UNIQUE INDEX") }
        assertTrue(index.contains("screen_read_calibrations"))
        listOf("package_name", "display_width", "display_height", "density_dpi").forEach { column ->
            assertTrue("$column missing from the unique index: $index", index.contains("`$column`"))
        }
    }

    @Test
    fun `adds nullable sample columns without rewriting the table`() {
        val statements = recordSql(GameCoreMigrations.MIGRATION_26_27)
        assertEquals(
            1,
            statements.count { it == "ALTER TABLE `session_samples` ADD COLUMN `screen_read_fps` REAL" },
        )
        assertEquals(
            1,
            statements.count {
                it == "ALTER TABLE `session_samples` ADD COLUMN `screen_read_ping` INTEGER"
            },
        )
        assertEquals(
            1,
            statements.count { it == "ALTER TABLE `sessions` ADD COLUMN `avg_screen_read_fps` REAL" },
        )
        assertEquals(
            1,
            statements.count { it == "ALTER TABLE `sessions` ADD COLUMN `avg_screen_read_ping` INTEGER" },
        )
    }

    @Test
    fun `every statement is additive`() {
        // A backfill or a DROP in an upgrade is a data-loss risk hidden in a migration; this one only
        // creates and adds, so an interrupted upgrade leaves the old rows untouched.
        recordSql(GameCoreMigrations.MIGRATION_26_27).forEach { statement ->
            val upper = statement.uppercase()
            assertTrue("unexpected destructive statement: $statement", !upper.contains("DROP "))
            assertTrue("unexpected destructive statement: $statement", !upper.contains("DELETE "))
            assertTrue("unexpected destructive statement: $statement", !upper.contains("UPDATE "))
        }
    }
}
