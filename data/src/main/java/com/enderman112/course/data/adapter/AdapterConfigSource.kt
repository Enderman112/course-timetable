package com.enderman112.course.data.adapter

import com.enderman112.course.core.zf.AdapterCatalog
import com.enderman112.course.core.zf.ZfAdapterConfig
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Exposes the school adapters embedded in the shared module.
 * Invalid adapter entries are ignored so manual use of the app is never blocked.
 */
@Singleton
class AdapterConfigSource @Inject constructor() {
    val configs: List<ZfAdapterConfig>
        get() = AdapterCatalog.all

    val config: ZfAdapterConfig? get() = configs.firstOrNull()
}
