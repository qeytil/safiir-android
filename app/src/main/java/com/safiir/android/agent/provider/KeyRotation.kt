package com.safiir.android.agent.provider

enum class ErrorClass {
    INVALID_KEY,
    FORBIDDEN,
    QUOTA_EXHAUSTED,
    RATE_LIMITED,
    TOOLS_UNSUPPORTED,
    CONFIG_ERROR,
    NOT_FOUND,
    NETWORK,
    AMBIGUOUS,
    SERVER,
    UNKNOWN,
}

object KeyRotation {

    fun eligible(profile: ProviderProfile, nowMs: Long): List<ApiKeyMeta> {
        return profile.keys
            .filter {
                it.state == KeyState.AVAILABLE ||
                    (it.state == KeyState.RATE_LIMITED && nowMs >= it.retryAfterEpochMs)
            }
            .sortedBy { it.priority }
    }

    fun classify(httpCode: Int, body: String?): ErrorClass {
        val b = (body ?: "").lowercase()
        return when {
            httpCode == 401 -> ErrorClass.INVALID_KEY
            httpCode == 403 -> ErrorClass.FORBIDDEN
            httpCode == 404 -> ErrorClass.NOT_FOUND
            httpCode == 429 -> if (looksLikeQuota(b)) ErrorClass.QUOTA_EXHAUSTED else ErrorClass.RATE_LIMITED
            httpCode == 400 && b.contains("tool") &&
                (b.contains("unsupported") || b.contains("not supported") || b.contains("invalid")) -> ErrorClass.TOOLS_UNSUPPORTED
            httpCode == 400 -> ErrorClass.CONFIG_ERROR
            httpCode in 500..599 -> ErrorClass.SERVER
            else -> ErrorClass.UNKNOWN
        }
    }

    fun isRetryableWithNextKey(error: ErrorClass): Boolean = when (error) {
        ErrorClass.INVALID_KEY, ErrorClass.FORBIDDEN, ErrorClass.QUOTA_EXHAUSTED, ErrorClass.RATE_LIMITED -> true
        else -> false
    }

    private fun looksLikeQuota(body: String): Boolean {
        return body.contains("insufficient_quota") ||
            body.contains("quota_exceeded") ||
            body.contains("quota exceeded") ||
            body.contains("billing_hard_limit") ||
            body.contains("credit balance") ||
            body.contains("exceeded your current quota") ||
            body.contains("payment required")
    }
}
