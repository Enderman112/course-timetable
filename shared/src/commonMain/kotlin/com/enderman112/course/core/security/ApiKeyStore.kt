package com.enderman112.course.core.security

/** BYO API key storage boundary. Platform implementations must keep the key encrypted. */
interface ApiKeyStore {
    fun save(apiKey: String)
    fun load(): String?
    fun clear()
}
