package vn.hitechcloud.jetbrains.settings

import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.SimpleListCellRenderer
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.ApiEnvironment
import vn.hitechcloud.jetbrains.api.Endpoints
import vn.hitechcloud.jetbrains.service.HiTechCloudSession

/** Settings | Tools | HiTechCloud. */
class HiTechCloudConfigurable : BoundConfigurable(HiTechCloudBundle.message("settings.title")) {
    private val settings = HiTechCloudSettings.getInstance()

    override fun createPanel(): DialogPanel = panel {
        row(HiTechCloudBundle.message("settings.environment")) {
            comboBox(ApiEnvironment.entries, SimpleListCellRenderer.create("") { "${it.name.lowercase()}  ${it.baseUrl}" })
                .bindItem({ settings.environment }, { settings.environment = it ?: ApiEnvironment.PRODUCTION })
        }
        row(HiTechCloudBundle.message("settings.apiUrl")) {
            textField()
                .align(AlignX.FILL)
                .bindText({ settings.apiUrl }, { settings.apiUrl = it })
                .comment(HiTechCloudBundle.message("settings.apiUrl.comment"))
        }
        row {
            comment(HiTechCloudBundle.message("settings.credentials.comment"))
        }
        row {
            browserLink(HiTechCloudBundle.message("settings.docs"), Endpoints.DOCS_URL)
        }
    }

    override fun apply() {
        super.apply()
        HiTechCloudSession.getInstance().settingsChanged()
    }
}
