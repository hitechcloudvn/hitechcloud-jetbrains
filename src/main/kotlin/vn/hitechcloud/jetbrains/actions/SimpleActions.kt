package vn.hitechcloud.jetbrains.actions

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.Messages
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.Endpoints
import vn.hitechcloud.jetbrains.service.HiTechCloudSession
import vn.hitechcloud.jetbrains.ui.Ui

class SignOutAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project
        val session = HiTechCloudSession.getInstance()
        if (Messages.showYesNoDialog(project, HiTechCloudBundle.message("signOut.confirm"), HiTechCloudBundle.message("signOut.title"), null) != Messages.YES) return
        Ui.background(project, HiTechCloudBundle.message("signOut.title"), { session.signOut() }) {
            Ui.notify(project, HiTechCloudBundle.message("signOut.done"))
        }
    }
}

class OpenDocsAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) = BrowserUtil.browse(Endpoints.DOCS_URL)
}

class OpenAiHubAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) = BrowserUtil.browse(Endpoints.AI_HUB_URL)
}

class OpenPortalAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) = BrowserUtil.browse(Endpoints.PORTAL_URL)
}
