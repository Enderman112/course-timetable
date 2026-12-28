package com.enderman112.course.data.adapter

import android.content.Context
import com.enderman112.course.core.zf.ZfAdapterConfig
import com.enderman112.course.core.zf.ZfAdapterConfigLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads the bundled school adapter once from assets.
 * A missing or invalid adapter must not stop manual use of the app.
 */
@Singleton
class AdapterConfigSource @Inject constructor(
    @ApplicationContext context: Context,
) {
    val config: ZfAdapterConfig? by lazy {
        runCatching {
            context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { reader ->
                ZfAdapterConfigLoader.decode(reader.readText())
            }
        }.getOrNull()
    }

    private companion object {
        const val ASSET_PATH = "adapters/huznu_zf.json"
    }
}
