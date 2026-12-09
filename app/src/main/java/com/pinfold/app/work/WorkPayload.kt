package com.pinfold.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.crypto.Crypto
import java.util.Base64

/**
 * WorkManager persists its input data, so URLs are sealed with the work subkey before they are
 * handed to the queue. The worker still accepts the old plaintext keys for requests enqueued
 * before an upgrade.
 */
object WorkPayload {
    private const val AAD = "sonil/work/link-fetch/v1"
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    data class Payload(val url: String, val isPrivate: Boolean?, val hasPrivateFlag: Boolean)

    fun seal(key: ByteArray, url: String, isPrivate: Boolean?): String {
        val text = (isPrivate?.toString() ?: "") + "\n" + url
        return encoder.encodeToString(
            Crypto.seal(key, text.toByteArray(Charsets.UTF_8), AAD.toByteArray(Charsets.UTF_8)),
        )
    }

    /** Returns null when the payload is not ours or fails authentication. */
    fun open(key: ByteArray, payload: String): Payload? = runCatching {
        val text = String(
            Crypto.open(key, decoder.decode(payload), AAD.toByteArray(Charsets.UTF_8)),
            Charsets.UTF_8,
        )
        val flag = text.substringBefore('\n', "")
        val url = text.substringAfter('\n', "")
        if (url.isBlank()) null
        else Payload(url, flag.toBooleanStrictOrNull(), flag.isNotEmpty())
    }.getOrNull()

    fun enqueue(context: Context, url: String, isPrivate: Boolean? = null) {
        val input = runCatching {
            workDataOf(
                LinkFetchWorker.KEY_PAYLOAD to seal(AtRest.subkey(AtRest.Purpose.WORK), url, isPrivate),
            )
        }.getOrElse {
            // Encryption is unavailable in the fail-safe shell; keep the plaintext keys the
            // worker still understands rather than dropping the save.
            if (isPrivate != null) {
                workDataOf(LinkFetchWorker.KEY_URL to url, LinkFetchWorker.KEY_IS_PRIVATE to isPrivate)
            } else {
                workDataOf(LinkFetchWorker.KEY_URL to url)
            }
        }
        val request = OneTimeWorkRequestBuilder<LinkFetchWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(input)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }
}
