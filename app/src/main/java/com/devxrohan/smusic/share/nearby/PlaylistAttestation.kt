package com.devxrohan.smusic.share.nearby

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.UUID

internal class PlaylistVerificationUnavailable : Exception()

internal object PlaylistAttestation {
    private const val KEYSTORE = "AndroidKeyStore"
    private val tokenPattern = Regex("""\d{10}\.[a-f0-9]{32}\.[a-f0-9]{64}\.[a-f0-9]{64}""")

    fun payloadDigest(payload: String): String = sha256(payload).joinToString("") {
        it.toUByte().toString(16).padStart(2, '0')
    }

    fun prove(payload: String, token: String): JSONObject {
        if (!tokenPattern.matches(token)) throw PlaylistVerificationUnavailable()
        val challenge = sha256("SMusic playlist attestation v1\n$token")
        val message = "SMusic playlist signature v1\n$token".encodeToByteArray()
        val alias = "smusic-playlist-${UUID.randomUUID()}"
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        try {
            val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setAttestationChallenge(challenge)
                .build()
            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE)
            generator.initialize(spec)
            val key = generator.generateKeyPair().private
            val chain = keyStore.getCertificateChain(alias)?.takeIf { it.size in 2..6 }
                ?: throw PlaylistVerificationUnavailable()
            val signature = Signature.getInstance("SHA256withECDSA").apply {
                initSign(key)
                update(message)
            }.sign()
            return JSONObject()
                .put("token", token)
                .put("payload", payload)
                .put("chain", JSONArray(chain.map { Base64.encodeToString(it.encoded, Base64.NO_WRAP) }))
                .put("signature", Base64.encodeToString(signature, Base64.NO_WRAP))
        } catch (error: java.security.GeneralSecurityException) {
            throw PlaylistVerificationUnavailable()
        } catch (error: java.security.ProviderException) {
            throw PlaylistVerificationUnavailable()
        } finally {
            runCatching { keyStore.deleteEntry(alias) }
        }
    }

    private fun sha256(value: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value.encodeToByteArray())
}
