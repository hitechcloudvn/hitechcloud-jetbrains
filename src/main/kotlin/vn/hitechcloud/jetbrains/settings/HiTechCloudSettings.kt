package vn.hitechcloud.jetbrains.settings

import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import vn.hitechcloud.jetbrains.api.ApiEnvironment
import vn.hitechcloud.jetbrains.api.BaseUrl

/** Application-level, non-secret settings. Credentials live in the password safe. */
@Service(Service.Level.APP)
@State(name = "HiTechCloudSettings", storages = [Storage("hitechcloud.xml")])
class HiTechCloudSettings : SimplePersistentStateComponent<HiTechCloudSettings.SettingsState>(SettingsState()) {
    class SettingsState : BaseState() {
        var environment by string(ApiEnvironment.PRODUCTION.name)
        var apiUrl by string("")
    }

    var environment: ApiEnvironment
        get() = ApiEnvironment.fromName(state.environment) ?: ApiEnvironment.PRODUCTION
        set(value) {
            state.environment = value.name
        }

    var apiUrl: String
        get() = state.apiUrl.orEmpty()
        set(value) {
            state.apiUrl = value.trim()
        }

    /** Override > HITECHCLOUD_API_URL > environment. */
    fun resolveBaseUrl(): String = BaseUrl.resolve(apiUrl, System.getenv("HITECHCLOUD_API_URL"), environment.name)

    companion object {
        fun getInstance(): HiTechCloudSettings = service()
    }
}
