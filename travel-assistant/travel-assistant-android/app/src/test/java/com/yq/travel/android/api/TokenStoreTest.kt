package com.yq.travel.android.api

import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TokenStoreTest {
    @get:Rule val directory = TemporaryFolder()
    private val key = KeyGenerator.getInstance("AES").generateKey()
    private fun store(endpoint: String = "https://api.test") =
        EncryptedTokenStore(directory.root, endpoint) { key }

    @Test fun tokenIsEncryptedAndBoundToItsEndpoint() {
        store().write("test-session-token")
        val ciphertext = directory.root.listFiles()!!.single().readBytes()
        assertFalse(ciphertext.decodeToString().contains("test-session-token"))
        assertEquals("test-session-token", store().read())
        store().write("test-session-token")
        assertFalse(ciphertext.contentEquals(directory.root.listFiles()!!.single().readBytes()))
        assertNull(store("https://other.test").read())
        assertNull(store().read())
    }

    @Test fun damagedTokenAndLogoutDoNotRestoreCredentials() {
        val session = store()
        session.write("test-token")
        val file = directory.root.listFiles()!!.single()
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = bytes.last().inc()
        file.writeBytes(bytes)
        assertNull(session.read())
        assertFalse(file.exists())
        session.write("second-token")
        session.clear()
        assertNull(session.read())
    }
}
