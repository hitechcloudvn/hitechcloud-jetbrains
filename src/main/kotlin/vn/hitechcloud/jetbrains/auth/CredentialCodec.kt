package vn.hitechcloud.jetbrains.auth

import vn.hitechcloud.jetbrains.api.Credentials

/** Encodes credentials as (user name, secret) pairs for the IDE password safe. Pure, unit tested. */
object CredentialCodec {
    private const val PAT = "pat"
    private const val SESSION = "session"

    fun encode(credentials: Credentials): Pair<String, String> = when (credentials) {
        is Credentials.PersonalToken -> PAT to credentials.token
        is Credentials.Session -> SESSION to listOfNotNull(credentials.token, credentials.refresh).joinToString("\n")
    }

    fun decode(userName: String?, secret: String?): Credentials? {
        if (secret.isNullOrBlank()) return null
        return when (userName) {
            PAT -> Credentials.PersonalToken(secret.trim())
            SESSION -> {
                val parts = secret.split('\n', limit = 2)
                Credentials.Session(parts[0].trim(), parts.getOrNull(1)?.trim()?.ifEmpty { null })
            }
            else -> null
        }
    }
}
