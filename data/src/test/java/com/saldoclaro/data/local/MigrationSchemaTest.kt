package com.saldoclaro.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.DriverManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs the published migrations on the JVM against SQLite and compares the result with the schema that Room
 * exports for the latest version. Room's identity hash and generated code are not exercised here.
 */
class MigrationSchemaTest {
    // Gradle runs unit tests from the module directory.
    private val schemas = File("schemas/com.saldoclaro.data.local.FinanceDatabase")
    private val versions = schemas.list().orEmpty().mapNotNull { it.removeSuffix(".json").toIntOrNull() }.sorted()
    private val latest = versions.last()

    @Test
    fun everyExportedVersionMigratesToTheLatestSchemaKeepingItsRows() {
        assertTrue("Missing exported schemas", versions.containsAll((1..latest).toList()) && latest > 16)
        val expected = database(latest).use { it.describe() }

        for (start in 1 until latest) database(start).use { connection ->
            val inserted = connection.tables().associateWith { table -> connection.insertSample(table) }

            connection.migrate(start)

            assertEquals("Schema migrated from $start", expected, connection.describe())
            for ((table, sample) in inserted) {
                if (table !in expected) continue
                // Columns are matched by name: ALTER TABLE appends them and some migrations drop or add others.
                val kept = sample.filterKeys { it in connection.columns(table) }
                val found = connection.rows("SELECT * FROM `$table`").any { row -> kept.all { row[it.key] == it.value } }
                assertTrue("Row of $table lost when migrating from $start", found)
            }
            assertEquals("Foreign keys from $start", emptyList<Any>(), connection.rows("PRAGMA foreign_key_check"))
        }
    }

    private fun schema(version: Int): JsonObject =
        JsonParser.parseString(File(schemas, "$version.json").readText()).asJsonObject.getAsJsonObject("database")

    private fun database(version: Int): Connection = DriverManager.getConnection("jdbc:sqlite::memory:").also { connection ->
        for (entity in schema(version).getAsJsonArray("entities").map { it.asJsonObject }) {
            val table = entity["tableName"].asString
            val indices = entity.getAsJsonArray("indices")?.map { it.asJsonObject["createSql"].asString }.orEmpty()
            (listOf(entity["createSql"].asString) + indices).forEach { connection.execute(it.replace("\${TABLE_NAME}", table)) }
        }
    }

    private fun Connection.migrate(start: Int) {
        val database = Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, arguments ->
            check(method.name == "execSQL") { "Unsupported in this test: ${method.name}" }
            val bound = arguments.getOrNull(1) as Array<*>?
            execute(arguments[0] as String, bound.orEmpty().toList())
        } as SupportSQLiteDatabase
        var version = start
        while (version < latest) {
            val migration = migrations.single { it.startVersion == version }
            migration.migrate(database)
            version = migration.endVersion
        }
    }

    private fun Connection.execute(sql: String, arguments: List<Any?> = emptyList()) {
        prepareStatement(sql).use { statement ->
            arguments.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.execute()
        }
    }

    private fun Connection.rows(sql: String): List<Map<String, Any?>> = createStatement().use { statement ->
        statement.executeQuery(sql).use { result ->
            val names = (1..result.metaData.columnCount).map { result.metaData.getColumnName(it) }
            buildList { while (result.next()) add(names.associateWith { result.getObject(it) }) }
        }
    }

    private fun Connection.tables(): List<String> =
        rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'").map { it["name"] as String }

    private fun Connection.columns(table: String): List<String> = rows("PRAGMA table_info(`$table`)").map { it["name"] as String }

    /** Every identifier is 1, so the references between the sample rows are valid. */
    private fun Connection.insertSample(table: String): Map<String, Any> {
        val sample = rows("PRAGMA table_info(`$table`)").associate { column ->
            val value: Any = if (column["type"] == "INTEGER") 1 else "x"
            column["name"] as String to value
        }
        execute(
            "INSERT INTO `$table` (${sample.keys.joinToString { "`$it`" }}) VALUES (${sample.keys.joinToString { "?" }})",
            sample.values.toList(),
        )
        return sample
    }

    /** Structure of every table, independent of the order in which columns were added. */
    private fun Connection.describe(): Map<String, Any> = tables().associateWith { table ->
        val columns = rows("PRAGMA table_info(`$table`)").associate { it["name"] as String to (it - "cid" - "name") }
        val indices = rows("PRAGMA index_list(`$table`)").associate { index ->
            val name = index["name"] as String
            name to ((index - "seq" - "name") to rows("PRAGMA index_info(`$name`)").map { it["name"] })
        }
        val foreignKeys = rows("PRAGMA foreign_key_list(`$table`)").map { it - "id" }.toSet()
        Triple(columns, indices, foreignKeys)
    }
}
