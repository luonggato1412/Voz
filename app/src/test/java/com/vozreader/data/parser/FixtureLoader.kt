package com.vozreader.data.parser

internal object FixtureLoader {
    fun load(filename: String): String {
        val stream = checkNotNull(
            FixtureLoader::class.java.classLoader?.getResourceAsStream("fixtures/$filename"),
        ) { "Fixture not found: fixtures/$filename" }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
