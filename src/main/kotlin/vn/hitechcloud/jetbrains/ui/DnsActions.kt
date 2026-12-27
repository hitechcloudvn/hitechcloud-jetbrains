package vn.hitechcloud.jetbrains.ui

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.BaseUrl
import vn.hitechcloud.jetbrains.api.DnsRecord
import vn.hitechcloud.jetbrains.api.DnsZone
import vn.hitechcloud.jetbrains.service.HiTechCloudSession
import javax.swing.JComponent

/** DNS write actions. Every change is confirmed in a modal dialog first, as in the VS Code extension. */
object DnsActions {
    val RECORD_TYPES = listOf("A", "AAAA", "CNAME", "MX", "TXT", "NS", "SRV", "CAA")

    fun recordsPath(zone: DnsZone) = "/service/${BaseUrl.enc(zone.serviceId)}/dns/${BaseUrl.enc(zone.domainId)}"

    fun recordPath(zone: DnsZone, record: DnsRecord) = "${recordsPath(zone)}/records/${BaseUrl.enc(record.id)}"

    /** Request body for a new record; priority only for MX/SRV. */
    fun recordBody(type: String, name: String, content: String, ttl: Int, priority: Int?): Map<String, Any> {
        val body = linkedMapOf<String, Any>("name" to name.trim(), "type" to type, "content" to content.trim(), "ttl" to ttl)
        if ((type == "MX" || type == "SRV") && priority != null) body["priority"] = priority
        return body
    }

    class AddRecord(
        private val project: Project,
        private val zone: () -> DnsZone?,
        private val onDone: () -> Unit,
    ) : DumbAwareAction(HiTechCloudBundle.message("action.addRecord"), null, AllIcons.General.Add) {
        override fun getActionUpdateThread() = ActionUpdateThread.EDT

        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = zone() != null
        }

        override fun actionPerformed(e: AnActionEvent) {
            val target = zone() ?: return
            val dialog = RecordDialog(project, target.displayName)
            if (!dialog.showAndGet()) return
            val body = dialog.body()
            val summary = "${body["name"]} ${body["type"]} ${body["content"]} (TTL ${body["ttl"]})"
            if (Messages.showYesNoDialog(project, HiTechCloudBundle.message("dns.add.confirm", target.displayName, summary), HiTechCloudBundle.message("action.addRecord"), null) != Messages.YES) return
            Ui.background(project, HiTechCloudBundle.message("action.addRecord"), {
                val client = HiTechCloudSession.getInstance().client() ?: error(HiTechCloudBundle.message("view.signedOut"))
                client.request("POST", "${recordsPath(target)}/records", body = body)
            }) {
                Ui.notify(project, HiTechCloudBundle.message("dns.add.done"))
                onDone()
            }
        }
    }

    class DeleteRecord(
        private val project: Project,
        private val zone: () -> DnsZone?,
        private val record: () -> DnsRecord?,
        private val onDone: () -> Unit,
    ) : DumbAwareAction(HiTechCloudBundle.message("action.deleteRecord"), null, AllIcons.General.Remove) {
        override fun getActionUpdateThread() = ActionUpdateThread.EDT

        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = zone() != null && record() != null
        }

        override fun actionPerformed(e: AnActionEvent) {
            val target = zone() ?: return
            val item = record() ?: return
            val summary = "${item.type.orEmpty()} ${item.name ?: "@"} ${item.content}"
            if (Messages.showYesNoDialog(
                    project,
                    HiTechCloudBundle.message("dns.delete.confirm", target.displayName, summary),
                    HiTechCloudBundle.message("action.deleteRecord"),
                    HiTechCloudBundle.message("action.deleteRecord"),
                    Messages.getCancelButton(),
                    Messages.getWarningIcon(),
                ) != Messages.YES
            ) {
                return
            }
            Ui.background(project, HiTechCloudBundle.message("action.deleteRecord"), {
                val client = HiTechCloudSession.getInstance().client() ?: error(HiTechCloudBundle.message("view.signedOut"))
                client.request("DELETE", recordPath(target, item))
            }) {
                Ui.notify(project, HiTechCloudBundle.message("dns.delete.done"))
                onDone()
            }
        }
    }

    private class RecordDialog(project: Project, zoneName: String) : DialogWrapper(project) {
        private val type = ComboBox(RECORD_TYPES.toTypedArray())
        private val name = JBTextField("@")
        private val content = JBTextField()
        private val ttl = JBTextField("3600")
        private val priority = JBTextField("10")

        init {
            title = HiTechCloudBundle.message("dns.add.title", zoneName)
            init()
        }

        override fun createCenterPanel(): JComponent = panel {
            row(HiTechCloudBundle.message("column.type")) { cell(type) }
            row(HiTechCloudBundle.message("column.name")) { cell(name).align(AlignX.FILL).comment(HiTechCloudBundle.message("dns.add.name.comment")) }
            row(HiTechCloudBundle.message("column.content")) { cell(content).align(AlignX.FILL).focused() }
            row(HiTechCloudBundle.message("column.ttl")) { cell(ttl) }
            row(HiTechCloudBundle.message("column.priority")) { cell(priority).comment(HiTechCloudBundle.message("dns.add.priority.comment")) }
        }

        override fun doValidate(): ValidationInfo? = when {
            content.text.isBlank() -> ValidationInfo(HiTechCloudBundle.message("dns.add.content.empty"), content)
            ttl.text.trim().toIntOrNull()?.takeIf { it > 0 } == null -> ValidationInfo(HiTechCloudBundle.message("dns.add.ttl.invalid"), ttl)
            else -> null
        }

        fun body(): Map<String, Any> {
            val selected = type.selectedItem as String
            return recordBody(selected, name.text.ifBlank { "@" }, content.text, ttl.text.trim().toInt(), priority.text.trim().toIntOrNull() ?: 0)
        }
    }
}
