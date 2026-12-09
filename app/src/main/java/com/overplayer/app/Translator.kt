package com.overplayer.app

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}

/** On-device lyric translation (ML Kit). The language model downloads once, then works offline. */
object Translator {
    val languages = listOf("fa" to "فارسی", "en" to "English", "ar" to "العربية", "tr" to "Türkçe", "es" to "Español", "fr" to "Français", "de" to "Deutsch", "ru" to "Русский")

    suspend fun translateLines(lines: List<String>, targetTag: String): Result<List<String>> = withContext(Dispatchers.Default) {
        runCatching {
            val sample = lines.filter { it.isNotBlank() }.take(10).joinToString(" ")
            val identifier = LanguageIdentification.getClient()
            val detected = try { identifier.identifyLanguage(sample).awaitResult() } finally { identifier.close() }
            val source = TranslateLanguage.fromLanguageTag(detected) ?: throw IllegalStateException("زبان متن تشخیص داده نشد")
            val target = TranslateLanguage.fromLanguageTag(targetTag) ?: throw IllegalStateException("زبان مقصد پشتیبانی نمی‌شود")
            if (source == target) return@runCatching lines
            val translator = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build())
            try {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitResult()
                lines.map { if (it.isBlank()) "" else translator.translate(it).awaitResult() }
            } finally {
                translator.close()
            }
        }
    }
}
