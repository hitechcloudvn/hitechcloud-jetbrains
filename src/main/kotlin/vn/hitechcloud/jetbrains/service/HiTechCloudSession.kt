package vn.hitechcloud.jetbrains.service

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.util.messages.Topic
import vn.hitechcloud.jetbrains.api.Credentials
import vn.hitechcloud.jetbrains.api.HiTechCloudClient
import vn.hitechcloud.jetbrains.auth.CredentialStore
import vn.hitechcloud.jetbrains.settings.HiTechCloudSettings

/** Holds the signed-in User API client. All network and password-safe calls must run off the EDT. */
@Service(Service.Level.APP)
class HiTechCloudSession {
    fun interface Listener {
        fun sessionChanged()
    }

    @Volatile
    private var cached: HiTechCloudClient? = null

    @Volatile
    private var loaded = false

    /** Signed-in client, or null. Loads credentials from the password safe on first use. */
    fun client(): HiTechCloudClient? {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val stored = runCatching { CredentialStore.load() }.onFailure { thisLogger().warn("Cannot read HiTechCloud credentials", it) }.getOrNull()
                    cached = stored?.let { newClient(it) }
                    loaded = true
                }
            }
        }
        return cached
    }

    val isSignedIn: Boolean get() = client() != null

    /** An unauthenticated client for the current settings (used for login). */
    fun anonymousClient(): HiTechCloudClient = newClient(null)

    fun newClient(credentials: Credentials?): HiTechCloudClient = HiTechCloudClient(
        baseUrl = HiTechCloudSettings.getInstance().resolveBaseUrl(),
        credentials = credentials,
        userAgent = userAgent(),
        onCredentialsChanged = { CredentialStore.save(it) },
    )

    fun signIn(credentials: Credentials) {
        CredentialStore.save(credentials)
        synchronized(this) {
            cached = newClient(credentials)
            loaded = true
        }
        publish()
    }

    fun signOut() {
        val current = cached
        runCatching { current?.logout() }
        CredentialStore.save(null)
        synchronized(this) {
            cached = null
            loaded = true
        }
        publish()
    }

    /** Base URL changed: rebuild the client with the same credentials. */
    fun settingsChanged() {
        ApplicationManager.getApplication().executeOnPooledThread {
            synchronized(this) {
                cached = cached?.credentials?.let { newClient(it) }
            }
            publish()
        }
    }

    private fun publish() {
        ApplicationManager.getApplication().invokeLater {
            ApplicationManager.getApplication().messageBus.syncPublisher(TOPIC).sessionChanged()
        }
    }

    private fun userAgent(): String = "hitechcloud-jetbrains/$PLUGIN_VERSION"

    companion object {
        const val PLUGIN_ID = "vn.hitechcloud.jetbrains"

        /** Plugin version, written into hitechcloud-plugin.properties at build time. */
        val PLUGIN_VERSION: String by lazy {
            runCatching {
                HiTechCloudSession::class.java.getResourceAsStream("/hitechcloud-plugin.properties")?.use { stream ->
                    java.util.Properties().apply { load(stream) }.getProperty("version")
                }
            }.getOrNull() ?: "dev"
        }

        @JvmField
        val TOPIC: Topic<Listener> = Topic.create("HiTechCloud session", Listener::class.java)

        fun getInstance(): HiTechCloudSession = service()
    }
}
