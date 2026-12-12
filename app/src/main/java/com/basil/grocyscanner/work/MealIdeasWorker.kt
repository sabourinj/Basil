package com.basil.grocyscanner.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.SecurePrefs
import com.basil.grocyscanner.domain.model.MealSuggestions
import com.basil.grocyscanner.notifications.MealIdeasNotifier
import kotlinx.coroutines.CancellationException
import java.io.File
import java.util.UUID

/**
 * Asks Gemini for meal ideas off the screen. Android freezes an app soon after it leaves
 * the screen, which used to stall the request until Basil came back; as work it keeps
 * going, and says so with a notification when Plan isn't showing. The prompt and Gemini's
 * reply go through files, since they can outgrow WorkManager's data limit.
 */
class MealIdeasWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val notifier = MealIdeasNotifier(applicationContext)
        fun fail(message: String): Result {
            if (!planOnScreen) notifier.ideasFailed(message)
            return Result.failure(workDataOf(KEY_ERROR to message))
        }

        val prefs = SecurePrefs.get(applicationContext)
        val key = prefs.getString("GEMINI_KEY", null)
            ?.takeIf { prefs.getBoolean("AI_ENABLED", false) && it.isNotBlank() }
            ?: return fail("Turn on Gemini AI in Settings to get meal ideas.")
        val prompt = promptFile(applicationContext).takeIf { it.exists() }?.readText()
            ?: return fail("Couldn't get meal ideas: the request went missing. Try again.")

        return try {
            val reply = EnrichmentWorker.askGeminiJsonText(key, GeminiConfig.model(prefs), prompt, temperature = 0.7f)
            val suggestions = MealSuggestions.parse(reply)
            if (suggestions.isEmpty()) return fail("Gemini didn't come up with anything. Try again.")
            replyFile(applicationContext).writeText(reply)
            if (!planOnScreen) notifier.ideasReady(suggestions.map { it.title })
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Meal ideas failed", e)
            fail("Couldn't get meal ideas: ${e.localizedMessage ?: "Gemini didn't answer"}")
        }
    }

    companion object {
        const val KEY_ERROR = "error"
        private const val TAG = "MealIdeasWorker"
        private const val UNIQUE_NAME = "basil-meal-ideas"

        /** Plan on screen with Basil in front: the news shows there, so no notification. */
        @Volatile var planOnScreen = false

        private fun promptFile(context: Context) = File(context.filesDir, "meal_ideas_prompt.txt")
        private fun replyFile(context: Context) = File(context.filesDir, "meal_ideas_reply.json")

        /** Starts asking Gemini [prompt], replacing any ask still going; returns the work's id. */
        fun enqueue(context: Context, prompt: String): UUID {
            promptFile(context).writeText(prompt)
            replyFile(context).delete()
            val work = OneTimeWorkRequestBuilder<MealIdeasWorker>()
                // Started by a tap and waited on: run now, not when the system gets round to it
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, work)
            return work.id
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }

        /** The latest ask's id while it's still going, e.g. after Basil was closed and reopened. */
        fun runningId(context: Context): UUID? =
            WorkManager.getInstance(context).getWorkInfosForUniqueWork(UNIQUE_NAME).get()
                .lastOrNull { !it.state.isFinished }?.id

        /** Gemini's last reply, if it came in within [maxAgeMillis]. */
        fun lastReply(context: Context, maxAgeMillis: Long = 6 * 60 * 60 * 1000L): String? {
            val file = replyFile(context)
            if (!file.exists() || System.currentTimeMillis() - file.lastModified() > maxAgeMillis) return null
            return file.readText()
        }
    }
}
