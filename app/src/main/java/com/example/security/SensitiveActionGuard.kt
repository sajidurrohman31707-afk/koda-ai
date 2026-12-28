package com.example.security

enum class SensitiveActionType(
    val title: String,
    val promptReason: String,
) {
    DELETE_DATA(
        "Delete Important Data",
        "Confirm your identity to permanently delete local records.",
    ),
    SEND_MESSAGE(
        "Send Message",
        "Confirm your identity before opening messaging or sending content.",
    ),
    PUBLISH_CONTENT(
        "Publish Content",
        "Confirm your identity before publishing or posting outside Koda.",
    ),
    ACCESS_SENSITIVE(
        "Access Private Vault",
        "Confirm your identity to view or unlock private owner information.",
    ),
    CHANGE_SECURITY(
        "Change Security Settings",
        "Confirm your identity before modifying Admin authentication or agent permissions.",
    ),
    SHARE_PRIVATE(
        "Share Private Information",
        "Confirm your identity before exporting or sharing private notes outside this device.",
    ),
}

data class PendingSensitiveRequest(
    val type: SensitiveActionType,
    val summary: String,
    val onApproved: () -> Unit,
)

/**
 * Policy gate that enforces fresh step-up authentication for sensitive actions,
 * even when Admin Mode is already active.
 */
object SensitiveActionGuard {
    fun requiresStepUp(type: SensitiveActionType): Boolean = true

    fun classifyCommand(rawInput: String): SensitiveActionType? {
        val lower = rawInput.trim().lowercase()
        return when {
            lower.contains("delete ") || lower.contains("clear history") || lower.contains("wipe") ->
                SensitiveActionType.DELETE_DATA
            lower.contains("send message") || lower.contains("open messages") || lower.contains("sms") ->
                SensitiveActionType.SEND_MESSAGE
            lower.contains("publish") || lower.contains("post ") ->
                SensitiveActionType.PUBLISH_CONTENT
            lower.contains("share ") || lower.contains("export ") ->
                SensitiveActionType.SHARE_PRIVATE
            lower.contains("wake phrase") || lower.contains("security setting") || lower.contains("disable mic") ->
                SensitiveActionType.CHANGE_SECURITY
            else -> null
        }
    }
}
