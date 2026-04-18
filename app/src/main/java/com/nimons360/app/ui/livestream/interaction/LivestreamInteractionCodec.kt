package com.nimons360.app.ui.livestream.interaction

import org.json.JSONObject

sealed interface LivestreamInteractionEvent {
    val familyId: Int
    val senderIdentity: String
    val senderName: String
    val sentAtMs: Long

    data class Comment(
        override val familyId: Int,
        override val senderIdentity: String,
        override val senderName: String,
        val message: String,
        override val sentAtMs: Long,
    ) : LivestreamInteractionEvent

    data class Reaction(
        override val familyId: Int,
        override val senderIdentity: String,
        override val senderName: String,
        val reaction: ReactionType,
        override val sentAtMs: Long,
    ) : LivestreamInteractionEvent
}

enum class ReactionType {
    Like,
    Love,
}

object LivestreamInteractionCodec {

    private const val MAX_COMMENT_LENGTH = 160

    fun encode(event: LivestreamInteractionEvent): String {
        val root = JSONObject()

        when (event) {
            is LivestreamInteractionEvent.Comment -> {
                val message = event.message.trim().take(MAX_COMMENT_LENGTH)
                root.put("type", "comment")
                root.put("familyId", event.familyId)
                root.put("senderIdentity", event.senderIdentity)
                root.put("senderName", event.senderName)
                root.put("message", message)
                root.put("sentAtMs", event.sentAtMs)
            }

            is LivestreamInteractionEvent.Reaction -> {
                root.put("type", "reaction")
                root.put("familyId", event.familyId)
                root.put("senderIdentity", event.senderIdentity)
                root.put("senderName", event.senderName)
                root.put("reaction", event.reaction.name.lowercase())
                root.put("sentAtMs", event.sentAtMs)
            }
        }

        return root.toString()
    }

    fun decode(raw: String): LivestreamInteractionEvent? {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null

        val familyId = root.optInt("familyId", -1)
        if (familyId <= 0) return null

        val senderIdentity = root.optString("senderIdentity")
        val senderName = root.optString("senderName").ifBlank { "Member" }
        val sentAtMs = root.optLong("sentAtMs", System.currentTimeMillis())

        return when (root.optString("type").lowercase()) {
            "comment" -> {
            val message = root.optString("message").trim().take(MAX_COMMENT_LENGTH)
                if (message.isBlank()) return null
                LivestreamInteractionEvent.Comment(
                    familyId = familyId,
                    senderIdentity = senderIdentity,
                    senderName = senderName,
                    message = message,
                    sentAtMs = sentAtMs,
                )
            }

            "reaction" -> {
                val reaction = when (root.optString("reaction").lowercase()) {
                    "love" -> ReactionType.Love
                    else -> ReactionType.Like
                }

                LivestreamInteractionEvent.Reaction(
                    familyId = familyId,
                    senderIdentity = senderIdentity,
                    senderName = senderName,
                    reaction = reaction,
                    sentAtMs = sentAtMs,
                )
            }

            else -> null
        }
    }
}
