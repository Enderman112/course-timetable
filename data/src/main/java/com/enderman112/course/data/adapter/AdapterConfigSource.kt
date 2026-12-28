package com.enderman112.course.data.adapter

import android.content.Context
import com.enderman112.course.core.zf.ZfAdapterConfig
import com.enderman112.course.core.zf.ZfAdapterConfigLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads bundled school adapters once from assets.
 * A missing or invalid adapter must not stop manual use of the app or hide other valid adapters.
 */
@Singleton
class AdapterConfigSource @Inject constructor(
    @ApplicationContext context: Context,
) {
    val configs: List<ZfAdapterConfig> by lazy {
        val names = runCatching {
            context.assets.list(ASSET_DIR).orEmpty()
                .filter { it.endsWith(".json") }
                .sorted()
        }.getOrDefault(emptyList())
        names.mapNotNull { name ->
            runCatching {
                context.assets.open("$ASSET_DIR/$name").bufferedReader(Charsets.UTF_8).use { reader ->
                    ZfAdapterConfigLoader.decode(reader.readText())
                }
            }.getOrNull()
        }.distinctBy { it.id }
    }

    val config: ZfAdapterConfig? get() = configs.firstOrNull()

    private companion object {
        const val ASSET_DIR = "adapters"
    }
}
