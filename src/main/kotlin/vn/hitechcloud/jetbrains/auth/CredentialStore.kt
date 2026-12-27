package vn.hitechcloud.jetbrains.auth

import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.Credentials as IdeCredentials
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import vn.hitechcloud.jetbrains.api.Credentials

/** Stores the User API credentials in the IDE password safe (OS keychain or KeePass). Call off the EDT. */
object CredentialStore {
    private val attributes = CredentialAttributes(generateServiceName("HiTechCloud", "User API"))

    fun load(): Credentials? {
        val stored = PasswordSafe.instance.get(attributes) ?: return null
        return CredentialCodec.decode(stored.userName, stored.getPasswordAsString())
    }

    fun save(credentials: Credentials?) {
        val value = credentials?.let { CredentialCodec.encode(it) }?.let { (user, secret) -> IdeCredentials(user, secret) }
        PasswordSafe.instance.set(attributes, value)
    }
}
