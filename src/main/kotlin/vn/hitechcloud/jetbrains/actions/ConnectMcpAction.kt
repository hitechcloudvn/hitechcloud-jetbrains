package vn.hitechcloud.jetbrains.actions

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.LocalFileSystem
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.Endpoints
import vn.hitechcloud.jetbrains.mcp.McpConfig
import vn.hitechcloud.jetbrains.ui.Ui
import java.awt.datatransfer.StringSelection
import java.nio.file.Files
import java.nio.file.Path

/**
 * Connects the HiTechCloud customer MCP server to JetBrains AI Assistant or Junie.
 * Files only contain the server URL: the user signs in with OAuth (HiTechCloud ID) inside the client.
 */
class ConnectMcpAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project
        val options = arrayOf(
            HiTechCloudBundle.message("mcp.target.aiAssistant"),
            HiTechCloudBundle.message("mcp.target.junieProject"),
            HiTechCloudBundle.message("mcp.target.junieUser"),
            Messages.getCancelButton(),
        )
        val choice = Messages.showDialog(
            project,
            HiTechCloudBundle.message("mcp.target.message", Endpoints.MCP_URL),
            HiTechCloudBundle.message("mcp.title"),
            options,
            0,
            Messages.getQuestionIcon(),
        )
        when (choice) {
            0 -> connectAiAssistant(project)
            1 -> writeJunie(project, McpConfig.Target.JUNIE_PROJECT)
            2 -> writeJunie(project, McpConfig.Target.JUNIE_USER)
        }
    }

    private fun connectAiAssistant(project: Project?) {
        CopyPasteManager.getInstance().setContents(StringSelection(McpConfig.snippet()))
        Messages.showInfoMessage(project, HiTechCloudBundle.message("mcp.aiAssistant.copied"), HiTechCloudBundle.message("mcp.title"))
        ShowSettingsUtil.getInstance().showSettingsDialog(project, AI_ASSISTANT_MCP_SETTINGS)
    }

    private fun writeJunie(project: Project?, target: McpConfig.Target) {
        val root = project?.guessProjectDir()?.toNioPath()
        val file = McpConfig.junieFile(target, root, Path.of(System.getProperty("user.home"))) ?: run {
            Messages.showErrorDialog(project, HiTechCloudBundle.message("mcp.noProject"), HiTechCloudBundle.message("mcp.title"))
            return
        }
        val existing = if (Files.isRegularFile(file)) Files.readString(file) else null
        when (val result = McpConfig.merge(existing)) {
            is McpConfig.MergeResult.Invalid -> {
                Messages.showErrorDialog(project, HiTechCloudBundle.message("mcp.invalid", file.toString()), HiTechCloudBundle.message("mcp.title"))
            }
            McpConfig.MergeResult.Unchanged -> Ui.notify(project, HiTechCloudBundle.message("mcp.unchanged", file.toString()))
            is McpConfig.MergeResult.Changed -> {
                if (Messages.showYesNoDialog(project, HiTechCloudBundle.message("mcp.confirmWrite", file.toString()), HiTechCloudBundle.message("mcp.title"), null) != Messages.YES) return
                Files.createDirectories(file.parent)
                Files.writeString(file, result.text)
                val vf = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(file)
                if (project != null && vf != null) FileEditorManager.getInstance(project).openFile(vf, true)
                Ui.notify(project, HiTechCloudBundle.message("mcp.written", file.toString()))
            }
        }
    }

    companion object {
        /** Display name of the AI Assistant MCP settings page. */
        const val AI_ASSISTANT_MCP_SETTINGS = "Model Context Protocol (MCP)"
    }
}

class CopyMcpConfigAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        CopyPasteManager.getInstance().setContents(StringSelection(McpConfig.snippet()))
        Ui.notify(e.project, HiTechCloudBundle.message("mcp.copied"))
    }
}

class OpenMcpDocsAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) = BrowserUtil.browse(Endpoints.MCP_DOCS_URL)
}
