package vn.hitechcloud.jetbrains.ui

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.ApiException
import vn.hitechcloud.jetbrains.api.NetworkException

object Ui {
    private const val GROUP = "HiTechCloud"

    fun notify(project: Project?, message: String, type: NotificationType = NotificationType.INFORMATION) {
        NotificationGroupManager.getInstance().getNotificationGroup(GROUP).createNotification(message, type).notify(project)
    }

    /** Human readable error for dialogs and empty states. */
    fun describe(error: Throwable): String = when (error) {
        is ApiException -> when {
            error.isUnauthorized -> HiTechCloudBundle.message("error.unauthorized")
            error.isRateLimited -> HiTechCloudBundle.message("error.rateLimited")
            else -> HiTechCloudBundle.message("error.api", error.status, error.message.orEmpty())
        }
        is NetworkException -> HiTechCloudBundle.message("error.network", error.message.orEmpty())
        else -> error.message ?: error.javaClass.simpleName
    }

    /** Runs [work] in a cancellable background task; callbacks run on the EDT. */
    fun <T> background(
        project: Project?,
        title: String,
        work: (ProgressIndicator) -> T,
        onError: (Throwable) -> Unit = { notify(project, describe(it), NotificationType.ERROR) },
        onSuccess: (T) -> Unit,
    ) {
        ProgressManager.getInstance().run(object : Task.Backgroundable(project, title, true) {
            private var result: Result<T>? = null

            override fun run(indicator: ProgressIndicator) {
                result = try {
                    Result.success(work(indicator))
                } catch (e: ProcessCanceledException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }

            override fun onSuccess() {
                result?.fold(onSuccess, onError)
            }

            override fun onThrowable(error: Throwable) = onError(error)
        })
    }

    /** Runs [work] under a modal progress dialog and returns its result (rethrows failures). */
    fun <T> modal(project: Project?, title: String, work: () -> T): T =
        ProgressManager.getInstance().runProcessWithProgressSynchronously<T, Exception>({ work() }, title, true, project)
}
