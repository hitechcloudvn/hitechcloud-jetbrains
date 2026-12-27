package vn.hitechcloud.jetbrains.actions

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBPasswordField
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.ApiException
import vn.hitechcloud.jetbrains.api.Credentials
import vn.hitechcloud.jetbrains.api.Endpoints
import vn.hitechcloud.jetbrains.api.LoginResult
import vn.hitechcloud.jetbrains.api.Models
import vn.hitechcloud.jetbrains.service.HiTechCloudSession
import vn.hitechcloud.jetbrains.ui.Ui
import javax.swing.JComponent

/** Sign in with a personal token (recommended) or email + password with optional 2FA. */
class SignInAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project
        val options = arrayOf(
            HiTechCloudBundle.message("signIn.method.token"),
            HiTechCloudBundle.message("signIn.method.password"),
            Messages.getCancelButton(),
        )
        when (Messages.showDialog(project, HiTechCloudBundle.message("signIn.method.message"), HiTechCloudBundle.message("signIn.title"), options, 0, Messages.getQuestionIcon())) {
            0 -> signInWithToken(project)
            1 -> signInWithPassword(project)
        }
    }

    private fun signInWithToken(project: Project?) {
        val token = Messages.showPasswordDialog(project, HiTechCloudBundle.message("signIn.token.prompt"), HiTechCloudBundle.message("signIn.token.title"), null)
        if (token.isNullOrBlank()) {
            if (token != null) return
            val create = HiTechCloudBundle.message("signIn.token.create")
            if (Messages.showOkCancelDialog(project, HiTechCloudBundle.message("signIn.token.none"), HiTechCloudBundle.message("signIn.title"), create, Messages.getCancelButton(), null) == Messages.OK) {
                BrowserUtil.browse(Endpoints.PORTAL_URL)
            }
            return
        }
        verifyAndStore(project, Credentials.PersonalToken(token.trim()))
    }

    private fun signInWithPassword(project: Project?) {
        val dialog = PasswordDialog(project)
        if (!dialog.showAndGet()) return
        val email = dialog.email
        val password = dialog.password
        val session = HiTechCloudSession.getInstance()
        val client = session.anonymousClient()
        try {
            var result = Ui.modal(project, HiTechCloudBundle.message("progress.contacting")) { client.login(email, password) }
            if (result is LoginResult.MfaRequired) {
                val code = Messages.showInputDialog(
                    project,
                    result.message ?: HiTechCloudBundle.message("signIn.mfa.prompt"),
                    HiTechCloudBundle.message("signIn.mfa.title"),
                    null,
                )?.trim()
                if (code.isNullOrEmpty()) return
                result = Ui.modal(project, HiTechCloudBundle.message("progress.contacting")) { client.login(email, password, code) }
                if (result is LoginResult.MfaRequired) {
                    Messages.showErrorDialog(project, HiTechCloudBundle.message("signIn.mfa.rejected"), HiTechCloudBundle.message("signIn.title"))
                    return
                }
            }
            verifyAndStore(project, (result as LoginResult.Ok).credentials)
        } catch (error: ApiException) {
            Messages.showErrorDialog(project, HiTechCloudBundle.message("signIn.failed", error.message.orEmpty()), HiTechCloudBundle.message("signIn.title"))
        } catch (error: Exception) {
            Messages.showErrorDialog(project, Ui.describe(error), HiTechCloudBundle.message("signIn.title"))
        }
    }

    /** Calls GET /details. A 401 rejects the credentials; other failures may be saved anyway. */
    private fun verifyAndStore(project: Project?, credentials: Credentials) {
        val session = HiTechCloudSession.getInstance()
        val name = try {
            Ui.modal(project, HiTechCloudBundle.message("progress.contacting")) {
                val details = Models.parseDetails(session.newClient(credentials).get("/details"))
                details.fullName.ifEmpty { details.email.orEmpty() }
            }
        } catch (error: ApiException) {
            if (error.isUnauthorized) {
                Messages.showErrorDialog(project, HiTechCloudBundle.message("signIn.rejected"), HiTechCloudBundle.message("signIn.title"))
                return
            }
            if (!saveAnyway(project, error)) return
            ""
        } catch (error: Exception) {
            if (!saveAnyway(project, error)) return
            ""
        }
        Ui.modal(project, HiTechCloudBundle.message("progress.saving")) { session.signIn(credentials) }
        Ui.notify(project, if (name.isEmpty()) HiTechCloudBundle.message("signIn.done") else HiTechCloudBundle.message("signIn.doneAs", name))
    }

    private fun saveAnyway(project: Project?, error: Throwable): Boolean = Messages.showYesNoDialog(
        project,
        HiTechCloudBundle.message("signIn.unverified", Ui.describe(error)),
        HiTechCloudBundle.message("signIn.title"),
        HiTechCloudBundle.message("signIn.saveAnyway"),
        Messages.getCancelButton(),
        Messages.getWarningIcon(),
    ) == Messages.YES

    private class PasswordDialog(project: Project?) : DialogWrapper(project) {
        private val emailField = JBTextField()
        private val passwordField = JBPasswordField()

        val email: String get() = emailField.text.trim()
        val password: String get() = String(passwordField.password)

        init {
            title = HiTechCloudBundle.message("signIn.password.title")
            init()
        }

        override fun createCenterPanel(): JComponent = panel {
            row(HiTechCloudBundle.message("signIn.password.email")) { cell(emailField).align(AlignX.FILL).focused() }
            row(HiTechCloudBundle.message("signIn.password.password")) { cell(passwordField).align(AlignX.FILL) }
            row { comment(HiTechCloudBundle.message("signIn.password.comment")) }
        }

        override fun doValidate() = when {
            !email.contains('@') -> com.intellij.openapi.ui.ValidationInfo(HiTechCloudBundle.message("signIn.password.invalidEmail"), emailField)
            passwordField.password.isEmpty() -> com.intellij.openapi.ui.ValidationInfo(HiTechCloudBundle.message("signIn.password.empty"), passwordField)
            else -> null
        }
    }
}
