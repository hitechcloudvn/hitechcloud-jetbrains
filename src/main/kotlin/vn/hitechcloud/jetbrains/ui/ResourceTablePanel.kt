package vn.hitechcloud.jetbrains.ui

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.icons.AllIcons
import com.intellij.ui.DoubleClickListener
import com.intellij.ui.ScrollPaneFactory
import com.intellij.ui.table.TableView
import com.intellij.util.ui.ColumnInfo
import com.intellij.util.ui.ListTableModel
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.HiTechCloudClient
import vn.hitechcloud.jetbrains.service.HiTechCloudSession
import java.awt.event.MouseEvent
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.JComponent

/** A column backed by a getter. */
class TextColumn<T>(name: String, private val getter: (T) -> String?) : ColumnInfo<T, String>(name) {
    override fun valueOf(item: T): String = getter(item).orEmpty()
}

/**
 * Read-only table of User API resources with Refresh / Open in browser and optional extra actions.
 * Loading runs on a pooled thread; the table updates on the EDT.
 */
open class ResourceTablePanel<T>(
    protected val project: Project,
    parentDisposable: Disposable,
    columns: List<ColumnInfo<T, *>>,
    private val loader: (HiTechCloudClient) -> List<T>,
    private val urlOf: ((T) -> String)? = null,
    private val emptyMessage: String = HiTechCloudBundle.message("view.empty"),
    private val extraActions: List<AnAction> = emptyList(),
) : SimpleToolWindowPanel(true, true), Disposable {
    protected val model = ListTableModel<T>(*columns.toTypedArray())
    val table = TableView(model)
    private val generation = AtomicInteger()

    init {
        table.setShowGrid(false)
        table.emptyText.text = HiTechCloudBundle.message("view.loading")
        setContent(ScrollPaneFactory.createScrollPane(table))
        toolbar = createToolbar()
        object : DoubleClickListener() {
            override fun onDoubleClick(event: MouseEvent): Boolean {
                val item = selected() ?: return false
                urlOf?.let { BrowserUtil.browse(it(item)) } ?: return false
                return true
            }
        }.installOn(table)
        ApplicationManager.getApplication().messageBus.connect(this).subscribe(HiTechCloudSession.TOPIC, HiTechCloudSession.Listener { refresh() })
        com.intellij.openapi.util.Disposer.register(parentDisposable, this)
        refresh()
    }

    fun selected(): T? = table.selectedObject

    private fun createToolbar(): JComponent {
        val group = DefaultActionGroup()
        group.add(object : DumbAwareAction(HiTechCloudBundle.message("action.refresh"), null, AllIcons.Actions.Refresh) {
            override fun getActionUpdateThread() = ActionUpdateThread.EDT

            override fun actionPerformed(e: AnActionEvent) = refresh()
        })
        if (urlOf != null) {
            group.add(object : DumbAwareAction(HiTechCloudBundle.message("action.openInBrowser"), null, AllIcons.General.Web) {
                override fun getActionUpdateThread() = ActionUpdateThread.EDT

                override fun update(e: AnActionEvent) {
                    e.presentation.isEnabled = selected() != null
                }

                override fun actionPerformed(e: AnActionEvent) {
                    selected()?.let { BrowserUtil.browse(urlOf.invoke(it)) }
                }
            })
        }
        extraActions.forEach { group.add(it) }
        val toolbar = ActionManager.getInstance().createActionToolbar("HiTechCloud.Resource", group, true)
        toolbar.targetComponent = this
        return toolbar.component
    }

    /** Reloads the table. Stale results from an older load are discarded. */
    fun refresh() {
        val current = generation.incrementAndGet()
        table.emptyText.text = HiTechCloudBundle.message("view.loading")
        model.items = emptyList()
        ApplicationManager.getApplication().executeOnPooledThread {
            val outcome: Result<List<T>?> = runCatching { HiTechCloudSession.getInstance().client()?.let(loader) }
            ApplicationManager.getApplication().invokeLater({
                if (current != generation.get() || project.isDisposed) return@invokeLater
                outcome.fold(
                    onSuccess = { items ->
                        if (items == null) {
                            showSignedOut()
                        } else {
                            table.emptyText.text = emptyMessage
                            model.items = items
                            onLoaded(items)
                        }
                    },
                    onFailure = { table.emptyText.text = Ui.describe(it) },
                )
            }, ModalityState.any())
        }
    }

    private fun showSignedOut() {
        val empty = table.emptyText
        empty.text = HiTechCloudBundle.message("view.signedOut")
        empty.appendSecondaryText(HiTechCloudBundle.message("action.signIn"), com.intellij.ui.SimpleTextAttributes.LINK_PLAIN_ATTRIBUTES) {
            ActionManager.getInstance().getAction("HiTechCloud.SignIn")?.let { action ->
                ActionManager.getInstance().tryToExecute(action, null, table, "HiTechCloud.Resource", true)
            }
        }
    }

    protected open fun onLoaded(items: List<T>) {}

    override fun dispose() {}
}
