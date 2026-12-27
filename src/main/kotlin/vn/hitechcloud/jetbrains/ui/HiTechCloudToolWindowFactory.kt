package vn.hitechcloud.jetbrains.ui

import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.Splitter
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import vn.hitechcloud.jetbrains.HiTechCloudBundle
import vn.hitechcloud.jetbrains.api.Balance
import vn.hitechcloud.jetbrains.api.DnsRecord
import vn.hitechcloud.jetbrains.api.DnsZone
import vn.hitechcloud.jetbrains.api.Domain
import vn.hitechcloud.jetbrains.api.Invoice
import vn.hitechcloud.jetbrains.api.Models
import vn.hitechcloud.jetbrains.api.Service
import vn.hitechcloud.jetbrains.api.Ticket
import vn.hitechcloud.jetbrains.service.HiTechCloudSession
import java.awt.datatransfer.StringSelection
import javax.swing.JComponent

private typealias M = HiTechCloudBundle

/** Tool window "HiTechCloud": account, services, domains, DNS, invoices and tickets. */
class HiTechCloudToolWindowFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val disposable = toolWindow.disposable
        val tabs = listOf<Pair<String, JComponent>>(
            M.message("tab.account") to accountPanel(project, disposable),
            M.message("tab.services") to servicesPanel(project, disposable),
            M.message("tab.domains") to domainsPanel(project, disposable),
            M.message("tab.dns") to DnsPanel(project, disposable).component,
            M.message("tab.invoices") to invoicesPanel(project, disposable),
            M.message("tab.tickets") to ticketsPanel(project, disposable),
        )
        val factory = ContentFactory.getInstance()
        tabs.forEach { (title, component) -> toolWindow.contentManager.addContent(factory.createContent(component, title, false)) }
        val manager = ActionManager.getInstance()
        toolWindow.setTitleActions(
            listOfNotNull(
                manager.getAction("HiTechCloud.SignIn"),
                manager.getAction("HiTechCloud.CallApi"),
                manager.getAction("HiTechCloud.ConnectMcp"),
                manager.getAction("HiTechCloud.SignOut"),
            ),
        )
    }

    private data class Row(val label: String, val value: String)

    private fun accountPanel(project: Project, disposable: com.intellij.openapi.Disposable) = ResourceTablePanel(
        project,
        disposable,
        listOf(TextColumn<Row>(M.message("column.field")) { it.label }, TextColumn(M.message("column.value")) { it.value }),
        loader = { client ->
            val details = Models.parseDetails(client.get("/details"))
            val balance: Balance? = runCatching { Models.parseBalance(client.get("/balance")) }.getOrNull()
            buildList {
                add(Row(M.message("account.name"), details.fullName.ifEmpty { "—" }))
                add(Row(M.message("account.email"), details.email ?: "—"))
                details.companyname?.takeIf { it.isNotBlank() }?.let { add(Row(M.message("account.company"), it)) }
                details.id?.let { add(Row(M.message("account.id"), it)) }
                balance?.credit?.let { add(Row(M.message("account.credit"), listOfNotNull(it, balance.currency).joinToString(" "))) }
                add(Row(M.message("account.apiUrl"), client.baseUrl))
            }
        },
        urlOf = { Models.CLIENT_AREA_URL },
    )

    private fun servicesPanel(project: Project, disposable: com.intellij.openapi.Disposable) = ResourceTablePanel(
        project,
        disposable,
        listOf(
            TextColumn<Service>(M.message("column.name")) { it.name ?: "#${it.id}" },
            TextColumn(M.message("column.domain")) { it.domain },
            TextColumn(M.message("column.status")) { it.status },
            TextColumn(M.message("column.billingCycle")) { it.billingCycle },
            TextColumn(M.message("column.nextDue")) { it.nextDue },
            TextColumn(M.message("column.amount")) { it.total },
        ),
        loader = { Models.parseServices(it.get("/service")) },
        urlOf = { it.portalUrl },
        emptyMessage = M.message("view.noServices"),
    )

    private fun domainsPanel(project: Project, disposable: com.intellij.openapi.Disposable): ResourceTablePanel<Domain> {
        lateinit var panel: ResourceTablePanel<Domain>
        val nameservers = object : DumbAwareAction(M.message("action.showNameservers"), null, AllIcons.Nodes.Related) {
            override fun getActionUpdateThread() = ActionUpdateThread.EDT

            override fun update(e: AnActionEvent) {
                e.presentation.isEnabled = panel.selected() != null
            }

            override fun actionPerformed(e: AnActionEvent) {
                val domain = panel.selected() ?: return
                Ui.background(project, M.message("progress.contacting"), {
                    val client = HiTechCloudSession.getInstance().client() ?: return@background emptyList()
                    Models.parseNameservers(client.get("/domain/${vn.hitechcloud.jetbrains.api.BaseUrl.enc(domain.id)}/ns"))
                }) { list ->
                    if (list.isEmpty()) {
                        Messages.showInfoMessage(project, M.message("domain.noNameservers", domain.displayName), M.message("action.showNameservers"))
                        return@background
                    }
                    val copy = Messages.showOkCancelDialog(project, list.joinToString("\n"), M.message("domain.nameservers", domain.displayName), M.message("action.copy"), Messages.getCancelButton(), null)
                    if (copy == Messages.OK) CopyPasteManager.getInstance().setContents(StringSelection(list.joinToString("\n")))
                }
            }
        }
        panel = ResourceTablePanel(
            project,
            disposable,
            listOf(
                TextColumn<Domain>(M.message("column.domain")) { it.displayName },
                TextColumn(M.message("column.status")) { it.status },
                TextColumn(M.message("column.expires")) { it.expires ?: it.nextDue },
            ),
            loader = { Models.parseDomains(it.get("/domain")) },
            urlOf = { it.portalUrl },
            emptyMessage = M.message("view.noDomains"),
            extraActions = listOf(nameservers),
        )
        return panel
    }

    private fun invoicesPanel(project: Project, disposable: com.intellij.openapi.Disposable) = ResourceTablePanel(
        project,
        disposable,
        listOf(
            TextColumn<Invoice>(M.message("column.number")) { it.displayNumber },
            TextColumn(M.message("column.status")) { it.status },
            TextColumn(M.message("column.amount")) { listOfNotNull(it.total, it.currency).joinToString(" ") },
            TextColumn(M.message("column.date")) { it.date },
            TextColumn(M.message("column.dueDate")) { it.dueDate },
        ),
        loader = { Models.parseInvoices(it.get("/invoice")) },
        urlOf = { it.portalUrl },
        emptyMessage = M.message("view.noInvoices"),
    )

    private fun ticketsPanel(project: Project, disposable: com.intellij.openapi.Disposable): ResourceTablePanel<Ticket> {
        val newTicket: AnAction = object : DumbAwareAction(M.message("action.newTicket"), null, AllIcons.General.Add) {
            override fun getActionUpdateThread() = ActionUpdateThread.BGT

            override fun actionPerformed(e: AnActionEvent) = BrowserUtil.browse(Models.NEW_TICKET_URL)
        }
        return ResourceTablePanel(
            project,
            disposable,
            listOf(
                TextColumn<Ticket>(M.message("column.number")) { "#${it.number}" },
                TextColumn(M.message("column.subject")) { it.subject },
                TextColumn(M.message("column.status")) { it.status },
                TextColumn(M.message("column.department")) { it.department },
                TextColumn(M.message("column.lastReply")) { it.lastReply },
            ),
            loader = { Models.parseTickets(it.get("/tickets")) },
            urlOf = { it.portalUrl },
            emptyMessage = M.message("view.noTickets"),
            extraActions = listOf(newTicket),
        )
    }
}

/** DNS: zones on the left, records of the selected zone on the right, add/delete with confirmation. */
private class DnsPanel(private val project: Project, disposable: com.intellij.openapi.Disposable) {
    private var selectedZone: DnsZone? = null

    val records: ResourceTablePanel<DnsRecord> = ResourceTablePanel(
        project,
        disposable,
        listOf(
            TextColumn<DnsRecord>(M.message("column.type")) { it.type },
            TextColumn(M.message("column.name")) { it.name ?: "@" },
            TextColumn(M.message("column.content")) { it.content },
            TextColumn(M.message("column.ttl")) { it.ttl },
            TextColumn(M.message("column.priority")) { it.priority },
        ),
        loader = { client ->
            val zone = selectedZone
            if (zone == null) emptyList() else Models.parseDnsRecords(client.get(DnsActions.recordsPath(zone)))
        },
        emptyMessage = M.message("dns.selectZone"),
        extraActions = listOf(
            DnsActions.AddRecord(project, { selectedZone }) { reloadRecords() },
            DnsActions.DeleteRecord(project, { selectedZone }, { recordsSelected() }) { reloadRecords() },
        ),
    )

    val zones: ResourceTablePanel<DnsZone> = ResourceTablePanel(
        project,
        disposable,
        listOf(TextColumn<DnsZone>(M.message("column.zone")) { it.displayName }, TextColumn(M.message("column.service")) { "#${it.serviceId}" }),
        loader = { Models.parseDnsZones(it.get("/dns")) },
        emptyMessage = M.message("view.noZones"),
    )

    val component: JComponent = Splitter(false, 0.3f).apply {
        firstComponent = zones
        secondComponent = records
    }

    init {
        zones.table.selectionModel.addListSelectionListener { event ->
            if (!event.valueIsAdjusting && zones.selected() != selectedZone) {
                selectedZone = zones.selected()
                reloadRecords()
            }
        }
    }

    private fun recordsSelected(): DnsRecord? = records.selected()

    private fun reloadRecords() = records.refresh()
}
