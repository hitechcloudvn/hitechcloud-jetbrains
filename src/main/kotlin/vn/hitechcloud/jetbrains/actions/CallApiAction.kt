package vn.hitechcloud.jetbrains.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.testFramework.LightVirtualFile
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.AlignY
import com.intellij.ui.dsl.builder.panel
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.ApiException
import vn.hitechcloud.jetbrains.api.HiTechCloudClient
import vn.hitechcloud.jetbrains.api.Json
import vn.hitechcloud.jetbrains.service.HiTechCloudSession
import vn.hitechcloud.jetbrains.ui.Ui
import javax.swing.JComponent

/** Sends any User API request and opens the JSON response in an editor tab. */
class CallApiAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val session = HiTechCloudSession.getInstance()
        Ui.background(project, HiTechCloudBundle.message("progress.contacting"), { session.client() }) { client ->
            if (client == null) {
                if (Messages.showOkCancelDialog(project, HiTechCloudBundle.message("callApi.signInFirst"), HiTechCloudBundle.message("callApi.title"), HiTechCloudBundle.message("action.signIn"), Messages.getCancelButton(), null) == Messages.OK) {
                    SignInAction().actionPerformed(e)
                }
                return@background
            }
            open(project, client)
        }
    }

    private fun open(project: Project, client: HiTechCloudClient) {
        val dialog = CallApiDialog(project, client.baseUrl)
        if (!dialog.showAndGet()) return
        val method = dialog.method
        val path = dialog.path
        val body = dialog.body
        if (method != "GET" &&
            Messages.showYesNoDialog(
                project,
                HiTechCloudBundle.message("callApi.confirm", method, path),
                HiTechCloudBundle.message("callApi.title"),
                HiTechCloudBundle.message("callApi.send"),
                Messages.getCancelButton(),
                Messages.getWarningIcon(),
            ) != Messages.YES
        ) {
            return
        }
        val started = System.currentTimeMillis()
        Ui.background(project, "$method $path", {
            try {
                client.request(method, path, body = body)
            } catch (error: ApiException) {
                mapOf("error" to mapOf("status" to error.status, "message" to error.message, "body" to error.body))
            }
        }) { result ->
            val file = LightVirtualFile("hitechcloud-${method.lowercase()}.json", FileTypeManager.getInstance().getFileTypeByExtension("json"), Json.stringify(result, 2) + "\n")
            FileEditorManager.getInstance(project).openFile(file, true)
            Ui.notify(project, HiTechCloudBundle.message("callApi.finished", method, path, System.currentTimeMillis() - started))
        }
    }

    private class CallApiDialog(project: Project, baseUrl: String) : DialogWrapper(project) {
        private val methodBox = ComboBox(HiTechCloudClient.HTTP_METHODS.toTypedArray())
        private val pathBox = ComboBox(COMMON_PATHS.toTypedArray()).apply { isEditable = true }
        private val bodyArea = JBTextArea(8, 60)
        private val hint = HiTechCloudBundle.message("callApi.path.comment", baseUrl)

        val method: String get() = methodBox.selectedItem as String
        val path: String get() = (pathBox.editor.item as? String ?: pathBox.selectedItem as String).trim()
        val body: Any? get() = bodyArea.text.trim().takeIf { it.isNotEmpty() && method != "GET" }?.let { Json.parse(it) }

        init {
            title = HiTechCloudBundle.message("callApi.title")
            init()
        }

        override fun createCenterPanel(): JComponent = panel {
            row(HiTechCloudBundle.message("callApi.method")) { cell(methodBox) }
            row(HiTechCloudBundle.message("callApi.path")) { cell(pathBox).align(AlignX.FILL).comment(hint) }
            row(HiTechCloudBundle.message("callApi.body")) {
                cell(JBScrollPane(bodyArea)).align(AlignX.FILL).align(AlignY.FILL).comment(HiTechCloudBundle.message("callApi.body.comment"))
            }.resizableRow()
        }

        override fun doValidate(): ValidationInfo? {
            if (!path.startsWith("/")) return ValidationInfo(HiTechCloudBundle.message("callApi.path.invalid"), pathBox)
            if (method != "GET" && bodyArea.text.isNotBlank()) {
                try {
                    Json.parse(bodyArea.text)
                } catch (_: Json.ParseException) {
                    return ValidationInfo(HiTechCloudBundle.message("callApi.body.invalid"), bodyArea)
                }
            }
            return null
        }
    }

    companion object {
        val COMMON_PATHS = listOf("/details", "/service", "/domain", "/dns", "/invoice", "/tickets", "/balance")
    }
}
