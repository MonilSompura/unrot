package app.unrot.detect

import java.security.MessageDigest

/**
 * Replaces every text and description in a screen snapshot with a short token, so a saved dump
 * keeps which texts are equal (all the counter needs) but never the words themselves. The same
 * text gets the same token for the same [salt].
 */
object Tokens {
    fun of(text: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest((salt + "\u0000" + text).toByteArray())
        return "t" + digest.take(5).joinToString("") { "%02x".format(it) }
    }

    fun scrub(node: SnapNode, salt: String): SnapNode = node.copy(
        text = node.text?.let { of(it, salt) },
        desc = node.desc?.let { of(it, salt) },
        children = node.children.map { scrub(it, salt) },
    )
}
