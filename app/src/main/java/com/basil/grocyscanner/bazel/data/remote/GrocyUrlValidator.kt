package com.basil.grocyscanner.bazel.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object GrocyUrlValidator {

    sealed interface ValidationResult {
        data class Valid(
            val normalizedBaseUrl: String,
            val isCleartextHttp: Boolean,
        ) : ValidationResult

        data class Invalid(val reason: String) : ValidationResult
    }

    /**
     * Normalizes a user-provided Grocy server URL into a Retrofit base URL ending with `/`.
     * Accepts only explicit http:// or https:// URLs without embedded credentials or queries.
     */
    fun validateAndNormalize(rawUrl: String): ValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return ValidationResult.Invalid("Enter your Grocy server URL (for example https://grocy.example.com).")
        }

        val parsed = trimmed.toHttpUrlOrNull()
            ?: return ValidationResult.Invalid("URL must start with https:// or http:// and include a valid host.")

        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return ValidationResult.Invalid("Do not embed usernames or passwords in the URL.")
        }

        if (parsed.host.isBlank()) {
            return ValidationResult.Invalid("URL is missing a server hostname or IP address.")
        }

        // Strip trailing `/api` or empty trailing segments if user pasted the API base URL.
        val cleanedSegments = parsed.pathSegments
            .dropLastWhile { it.isBlank() }
            .let { segments ->
                if (segments.lastOrNull()?.equals("api", ignoreCase = true) == true) {
                    segments.dropLast(1)
                } else {
                    segments
                }
            }

        val builder = parsed.newBuilder()
            .query(null)
            .fragment(null)

        // Rebuild path cleanly ending with `/`
        val basePath = if (cleanedSegments.isEmpty()) {
            "/"
        } else {
            "/" + cleanedSegments.joinToString("/") + "/"
        }
        builder.encodedPath(basePath)

        val normalized = builder.build().toString()
        return ValidationResult.Valid(
            normalizedBaseUrl = normalized,
            isCleartextHttp = parsed.scheme.equals("http", ignoreCase = true),
        )
    }
}
