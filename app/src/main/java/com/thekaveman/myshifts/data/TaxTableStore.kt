package com.thekaveman.myshifts.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tax tables: those bundled in assets/tax/, overlaid with copies downloaded from the repo (newer years,
 * or corrections). Downloads are checked by [TaxTable.parse] before they're kept, so a bad file is ignored.
 */
class TaxTableStore(private val context: Context) {
    private val dir = File(context.filesDir, "tax")

    /** Every usable table, downloaded ones winning over bundled ones for the same year. Blocking. */
    fun load(): TaxTables {
        val tables = mutableMapOf<Int, TaxTable>()
        val assets = context.assets
        for (name in assets.list(ASSET_DIR).orEmpty().filter { it.endsWith(".json") }) {
            runCatching { TaxTable.parse(assets.open("$ASSET_DIR/$name").bufferedReader().use { it.readText() }) }
                .onSuccess { tables[it.year] = it }
        }
        for (file in dir.listFiles().orEmpty().filter { it.name.endsWith(".json") }) {
            runCatching { TaxTable.parse(file.readText()) }
                .onSuccess { tables[it.year] = it }
                .onFailure { file.delete() }
        }
        return TaxTables(tables.values)
    }

    /**
     * Downloads the tables for [years] from the repo, if they exist there. Returns true if any table
     * was added or changed. The request carries nothing but a generic User-Agent. Blocking.
     */
    fun fetch(years: Collection<Int>): Boolean {
        var changed = false
        dir.mkdirs()
        for (year in years) {
            val text = download("$BASE_URL$year.json") ?: continue
            val table = runCatching { TaxTable.parse(text) }.getOrNull() ?: continue
            if (table.year != year) continue
            val file = File(dir, "$year.json")
            if (file.exists() && file.readText() == text) continue
            val tmp = File(dir, "$year.json.tmp")
            tmp.writeText(text)
            if (tmp.renameTo(file)) changed = true else tmp.delete()
        }
        return changed
    }

    private fun download(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "PalletShifts-UpdateCheck")
        }
        return try {
            if (conn.responseCode != 200) null
            else conn.inputStream.bufferedReader().use { it.readText() }.takeIf { it.length < 64_000 }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val ASSET_DIR = "tax"

        /** The same folder as the bundled files, on the main branch: adding a file there reaches every install. */
        const val BASE_URL = "https://raw.githubusercontent.com/${UpdateChecker.REPO}/main/app/src/main/assets/tax/"
    }
}
