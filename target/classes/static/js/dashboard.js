let currentUser = null;
let loadedTickets = [];
let loadedAgents = [];
let loadedPolicies = [];
let countdownInterval = null;

document.addEventListener("DOMContentLoaded", async () => {
    currentUser = await requireAuth();
    if (!currentUser) return;

    renderNavbarUser(currentUser);
    configureRoleWorkspace(currentUser.role);
    bindEventHandlers();

    await loadInitialData();
    startLiveCountdownTimer();
});

function renderNavbarUser(user) {
    document.getElementById("navUserName").textContent = user.fullName;
    document.getElementById("navUserDept").textContent = `· ${user.department}`;
    const roleBadge = document.getElementById("navUserRole");
    roleBadge.textContent = user.role;
    roleBadge.className = `badge badge-role-${user.role}`;
}

function configureRoleWorkspace(role) {
    const titleEl = document.getElementById("workspaceTitle");
    const subtitleEl = document.getElementById("workspaceSubtitle");
    const tableTitleEl = document.getElementById("ticketTableTitle");

    if (role === "EMPLOYEE") {
        titleEl.textContent = "My IT Support Requests";
        subtitleEl.textContent = "Raise incidents, track live SLA countdowns, and reply to support technicians.";
        tableTitleEl.textContent = "My Tickets";
        document.getElementById("openCreateTicketBtn").classList.remove("hidden");
    } else if (role === "AGENT") {
        titleEl.textContent = "Technician SLA Work Queue";
        subtitleEl.textContent = "Assigned tickets prioritized by escalation state and earliest SLA deadline.";
        tableTitleEl.textContent = "My Assigned Queue (Urgency Order)";
    } else if (role === "LEAD") {
        titleEl.textContent = "IT Operations & Escalation Command Center";
        subtitleEl.textContent = "Monitor organization-wide SLA health, agent workload balance, and escalated incidents.";
        tableTitleEl.textContent = "All Organization Tickets";
        document.getElementById("openUserMgmtBtn").classList.remove("hidden");
        document.getElementById("openSlaPolicyBtn").classList.remove("hidden");
        document.getElementById("workloadSection").classList.remove("hidden");
    }
}

function bindEventHandlers() {
    document.getElementById("logoutBtn").addEventListener("click", logout);
    document.getElementById("refreshBtn").addEventListener("click", refreshDashboard);

    document.getElementById("filterStatus").addEventListener("change", loadTickets);
    document.getElementById("filterPriority").addEventListener("change", loadTickets);
    document.getElementById("filterEscalated").addEventListener("change", loadTickets);
    document.getElementById("clearFiltersBtn").addEventListener("click", () => {
        document.getElementById("filterStatus").value = "";
        document.getElementById("filterPriority").value = "";
        document.getElementById("filterEscalated").value = "";
        loadTickets();
    });

    document.getElementById("filterEscalatedBtn").addEventListener("click", () => {
        document.getElementById("filterEscalated").value = "true";
        document.getElementById("filterStatus").value = "";
        document.getElementById("filterPriority").value = "";
        loadTickets();
    });

    document.querySelectorAll("[data-close-modal]").forEach((btn) => {
        btn.addEventListener("click", () => closeModal(btn.dataset.closeModal));
    });

    document.getElementById("openCreateTicketBtn").addEventListener("click", () => {
        document.getElementById("createTicketError").classList.add("hidden");
        openModal("createTicketModal");
    });

    document.getElementById("openSlaPolicyBtn").addEventListener("click", async () => {
        await loadPolicies();
        renderSlaPolicyEditor();
        openModal("slaPolicyModal");
    });

    document.getElementById("openUserMgmtBtn").addEventListener("click", async () => {
        document.getElementById("userMgmtError").classList.add("hidden");
        await loadAllUsersTable();
        openModal("userMgmtModal");
    });

    document.getElementById("createTicketForm").addEventListener("submit", handleCreateTicket);
    document.getElementById("escalateForm").addEventListener("submit", handleEscalateSubmit);
    document.getElementById("createUserForm").addEventListener("submit", handleCreateUserByLead);
}

async function loadInitialData() {
    const tasks = [loadPolicies(), loadTickets()];
    if (currentUser.role === "EMPLOYEE") {
        tasks.push(loadCategories());
    }
    if (currentUser.role === "AGENT" || currentUser.role === "LEAD") {
        tasks.push(loadSummary());
    }
    if (currentUser.role === "LEAD") {
        tasks.push(loadAgents());
    }
    await Promise.all(tasks);
}

async function refreshDashboard() {
    const tasks = [loadTickets()];
    if (currentUser.role === "AGENT" || currentUser.role === "LEAD") {
        tasks.push(loadSummary());
    }
    await Promise.all(tasks);
    showToast("Workspace refreshed", "success");
}

async function loadCategories() {
    const categories = await apiFetch("/api/categories");
    const select = document.getElementById("ticketCategory");
    select.innerHTML = categories
        .map((c) => `<option value="${c.id}">${escapeHtml(c.name)}</option>`)
        .join("");
}

async function loadPolicies() {
    loadedPolicies = await apiFetch("/api/sla-policies");
    const prioritySelect = document.getElementById("ticketPriority");
    if (prioritySelect) {
        prioritySelect.innerHTML = loadedPolicies
            .map((p) => `<option value="${p.priority}">${p.priority} (Resolve within ${formatDurationMinutes(p.resolutionTimeMinutes)})</option>`)
            .join("");
        prioritySelect.value = "MEDIUM";
    }
}

async function loadAgents() {
    loadedAgents = await apiFetch("/api/users/agents");
}

async function loadSummary() {
    const summary = await apiFetch("/api/dashboard/summary");
    document.getElementById("kpiOpen").textContent = summary.openCount + summary.inProgressCount;
    document.getElementById("kpiOpenHint").textContent = `${summary.openCount} Open · ${summary.inProgressCount} In Progress`;
    document.getElementById("kpiPaused").textContent = summary.pausedCount;
    document.getElementById("kpiEscalated").textContent = summary.escalatedCount;
    document.getElementById("kpiResolved").textContent = summary.resolvedCount;

    if (currentUser.role === "LEAD") {
        const banner = document.getElementById("escalationBanner");
        if (summary.escalatedCount > 0) {
            document.getElementById("escalationBannerText").textContent =
                `${summary.escalatedCount} active ticket(s) are currently escalated or SLA-breached and require attention.`;
            banner.classList.remove("hidden");
        } else {
            banner.classList.add("hidden");
        }
        renderWorkloadTable(summary.agentWorkloads || []);
    }
}

function renderWorkloadTable(workloads) {
    const tbody = document.getElementById("workloadTableBody");
    if (!workloads.length) {
        tbody.innerHTML = `<tr><td colspan="7" class="text-muted">No active support agents found.</td></tr>`;
        return;
    }
    tbody.innerHTML = workloads.map((w) => `
        <tr>
            <td><strong>${escapeHtml(w.fullName)}</strong><br><span class="text-muted">${escapeHtml(w.email)}</span></td>
            <td>${escapeHtml(w.department)}</td>
            <td>${w.openCount}</td>
            <td>${w.inProgressCount}</td>
            <td>${w.pausedCount}</td>
            <td><strong>${w.totalActiveCount}</strong></td>
            <td>${w.escalatedCount > 0 ? `<span class="badge badge-escalated">${w.escalatedCount}</span>` : "0"}</td>
        </tr>
    `).join("");
}

async function loadTickets() {
    const params = new URLSearchParams();
    const status = document.getElementById("filterStatus").value;
    const priority = document.getElementById("filterPriority").value;
    const escalated = document.getElementById("filterEscalated").value;

    if (status) params.set("status", status);
    if (priority) params.set("priority", priority);
    if (escalated) params.set("escalated", escalated);

    const qs = params.toString() ? `?${params.toString()}` : "";
    loadedTickets = await apiFetch(`/api/tickets${qs}`);

    if (currentUser.role === "EMPLOYEE") {
        updateEmployeeKpis(loadedTickets);
    }

    renderTicketsTable(loadedTickets);
}

function updateEmployeeKpis(tickets) {
    const open = tickets.filter((t) => t.status === "OPEN" || t.status === "IN_PROGRESS").length;
    const paused = tickets.filter((t) => t.status === "PENDING_USER").length;
    const escalated = tickets.filter((t) => t.isEscalated && t.status !== "RESOLVED" && t.status !== "CLOSED").length;
    const resolved = tickets.filter((t) => t.status === "RESOLVED").length;

    document.getElementById("kpiOpen").textContent = open;
    document.getElementById("kpiPaused").textContent = paused;
    document.getElementById("kpiEscalated").textContent = escalated;
    document.getElementById("kpiResolved").textContent = resolved;
}

function renderTicketsTable(tickets) {
    const tbody = document.getElementById("ticketsTableBody");
    if (!tickets.length) {
        tbody.innerHTML = `<tr><td colspan="8" class="text-muted">No tickets match the current view.</td></tr>`;
        return;
    }

    tbody.innerHTML = tickets.map((t) => {
        const sla = computeSlaDisplay(t);
        const escalatedBadge = t.isEscalated
            ? `<span class="badge badge-escalated" title="${escapeHtml(t.escalationReason || "Escalated")}">ESCALATED</span>`
            : "";

        return `
            <tr class="${t.isEscalated ? "row-escalated" : ""}">
                <td>
                    <a href="/ticket-detail.html?id=${t.id}"><strong>${escapeHtml(t.ticketCode)}</strong></a>
                    ${escalatedBadge}
                    <div style="max-width: 290px; font-weight: 500; margin-top: 2px;">
                        <a href="/ticket-detail.html?id=${t.id}" style="color: inherit;">${escapeHtml(t.title)}</a>
                    </div>
                </td>
                <td>${escapeHtml(t.categoryName)}</td>
                <td><span class="badge badge-priority-${t.priority}">${t.priority}</span></td>
                <td><span class="badge badge-status-${t.status}">${t.status}</span></td>
                <td>
                    ${escapeHtml(t.requesterName)}
                    <div class="text-muted">${escapeHtml(t.requesterDepartment)}</div>
                </td>
                <td>${renderAssigneeCell(t)}</td>
                <td>
                    <span class="sla-timer ${sla.cssClass}" data-sla-ticket-id="${t.id}">${escapeHtml(sla.text)}</span>
                    ${t.totalPausedMinutes > 0 ? `<div class="text-muted">Paused +${t.totalPausedMinutes}m</div>` : ""}
                </td>
                <td>${renderRowActions(t)}</td>
            </tr>
        `;
    }).join("");
}

function renderAssigneeCell(ticket) {
    if (currentUser.role !== "LEAD") {
        return ticket.assigneeName
            ? `<span>${escapeHtml(ticket.assigneeName)}</span>`
            : `<span class="text-muted">Unassigned</span>`;
    }
    const disabled = ticket.status === "CLOSED" ? "disabled" : "";
    const options = [
        `<option value="">-- Select Agent --</option>`,
        ...loadedAgents.map((a) =>
            `<option value="${a.id}" ${ticket.assigneeId === a.id ? "selected" : ""}>${escapeHtml(a.fullName)}</option>`
        )
    ].join("");
    return `
        <select class="form-control form-control-sm" ${disabled}
                onchange="handleReassign(${ticket.id}, this.value)">
            ${options}
        </select>
    `;
}

function renderRowActions(t) {
    const viewBtn = `<a class="btn btn-secondary btn-sm" href="/ticket-detail.html?id=${t.id}">Details</a>`;
    const parts = [viewBtn];

    if (currentUser.role === "EMPLOYEE" && t.status === "RESOLVED") {
        parts.push(`<button type="button" class="btn btn-warning btn-sm" onclick="quickTransition(${t.id}, 'IN_PROGRESS')">Reopen</button>`);
        parts.push(`<button type="button" class="btn btn-success btn-sm" onclick="quickTransition(${t.id}, 'CLOSED')">Close</button>`);
    }

    if (currentUser.role === "AGENT") {
        if (t.status === "OPEN") {
            parts.push(`<button type="button" class="btn btn-primary btn-sm" onclick="quickTransition(${t.id}, 'IN_PROGRESS')">Start Work</button>`);
        } else if (t.status === "IN_PROGRESS") {
            parts.push(`<button type="button" class="btn btn-warning btn-sm" onclick="quickTransition(${t.id}, 'PENDING_USER')">Pause SLA</button>`);
            parts.push(`<button type="button" class="btn btn-success btn-sm" onclick="quickTransition(${t.id}, 'RESOLVED')">Resolve</button>`);
            if (!t.isEscalated) {
                parts.push(`<button type="button" class="btn btn-danger-outline btn-sm" onclick="openEscalateModal(${t.id}, '${escapeHtml(t.ticketCode)}')">Escalate</button>`);
            }
        } else if (t.status === "PENDING_USER") {
            parts.push(`<button type="button" class="btn btn-primary btn-sm" onclick="quickTransition(${t.id}, 'IN_PROGRESS')">Resume SLA</button>`);
            if (!t.isEscalated) {
                parts.push(`<button type="button" class="btn btn-danger-outline btn-sm" onclick="openEscalateModal(${t.id}, '${escapeHtml(t.ticketCode)}')">Escalate</button>`);
            }
        }
    }

    return `<div class="action-group">${parts.join("")}</div>`;
}

function startLiveCountdownTimer() {
    if (countdownInterval) clearInterval(countdownInterval);
    countdownInterval = setInterval(() => {
        for (const t of loadedTickets) {
            const el = document.querySelector(`[data-sla-ticket-id="${t.id}"]`);
            if (!el) continue;
            const sla = computeSlaDisplay(t);
            el.textContent = sla.text;
            el.className = `sla-timer ${sla.cssClass}`;
        }
    }, 1000);
}

async function handleCreateTicket(e) {
    e.preventDefault();
    const errorEl = document.getElementById("createTicketError");
    errorEl.classList.add("hidden");
    const btn = document.getElementById("submitCreateTicketBtn");
    btn.disabled = true;

    try {
        const payload = {
            title: document.getElementById("ticketTitle").value.trim(),
            categoryId: Number(document.getElementById("ticketCategory").value),
            priority: document.getElementById("ticketPriority").value,
            description: document.getElementById("ticketDescription").value.trim()
        };
        const created = await apiFetch("/api/tickets", {
            method: "POST",
            body: JSON.stringify(payload)
        });
        closeModal("createTicketModal");
        document.getElementById("createTicketForm").reset();
        await loadTickets();
        const assignedTo = created.assigneeName ? `Assigned to ${created.assigneeName}` : "Unassigned";
        showToast(`${created.ticketCode} created · ${assignedTo}`, "success");
    } catch (err) {
        errorEl.textContent = err.message || "Could not create ticket";
        errorEl.classList.remove("hidden");
    } finally {
        btn.disabled = false;
    }
}

async function quickTransition(ticketId, targetStatus) {
    try {
        await apiFetch(`/api/tickets/${ticketId}/status`, {
            method: "PATCH",
            body: JSON.stringify({ status: targetStatus })
        });
        await refreshDashboard();
        showToast(`Ticket status updated to ${targetStatus}`, "success");
    } catch (err) {
        showToast(err.message || "Failed to update status", "error");
    }
}

async function handleReassign(ticketId, assigneeId) {
    if (!assigneeId) return;
    try {
        const updated = await apiFetch(`/api/tickets/${ticketId}/assign`, {
            method: "PATCH",
            body: JSON.stringify({ assigneeId: Number(assigneeId) })
        });
        await refreshDashboard();
        showToast(`${updated.ticketCode} reassigned to ${updated.assigneeName}`, "success");
    } catch (err) {
        showToast(err.message || "Reassignment failed", "error");
        await loadTickets();
    }
}

function openEscalateModal(ticketId, ticketCode) {
    document.getElementById("escalateTicketId").value = ticketId;
    document.getElementById("escalateTicketLabel").textContent = `Escalating ${ticketCode} to Team Lead for priority intervention.`;
    document.getElementById("escalateReason").value = "";
    document.getElementById("escalateError").classList.add("hidden");
    openModal("escalateModal");
}

async function handleEscalateSubmit(e) {
    e.preventDefault();
    const errorEl = document.getElementById("escalateError");
    errorEl.classList.add("hidden");
    const btn = document.getElementById("submitEscalateBtn");
    btn.disabled = true;

    const ticketId = document.getElementById("escalateTicketId").value;
    try {
        await apiFetch(`/api/tickets/${ticketId}/escalate`, {
            method: "POST",
            body: JSON.stringify({ reason: document.getElementById("escalateReason").value.trim() })
        });
        closeModal("escalateModal");
        await refreshDashboard();
        showToast("Ticket escalated to Team Lead", "success");
    } catch (err) {
        errorEl.textContent = err.message || "Escalation failed";
        errorEl.classList.remove("hidden");
    } finally {
        btn.disabled = false;
    }
}

function renderSlaPolicyEditor() {
    const container = document.getElementById("slaPolicyList");
    document.getElementById("slaPolicyError").classList.add("hidden");
    container.innerHTML = loadedPolicies.map((p) => `
        <div class="meta-item" style="display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap;">
            <div>
                <span class="badge badge-priority-${p.priority}">${p.priority}</span>
            </div>
            <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
                <label class="text-muted">Resp (min):
                    <input type="number" min="1" class="form-control form-control-sm" style="width: 82px;"
                           id="resp_${p.priority}" value="${p.responseTimeMinutes}">
                </label>
                <label class="text-muted">Resolve (min):
                    <input type="number" min="1" class="form-control form-control-sm" style="width: 92px;"
                           id="res_${p.priority}" value="${p.resolutionTimeMinutes}">
                </label>
                <button type="button" class="btn btn-primary btn-sm" onclick="saveSlaPolicy('${p.priority}')">Save</button>
            </div>
        </div>
    `).join("");
}

async function saveSlaPolicy(priority) {
    const errorEl = document.getElementById("slaPolicyError");
    errorEl.classList.add("hidden");
    const resp = Number(document.getElementById(`resp_${priority}`).value);
    const res = Number(document.getElementById(`res_${priority}`).value);

    try {
        await apiFetch(`/api/sla-policies/${priority}`, {
            method: "PUT",
            body: JSON.stringify({ responseTimeMinutes: resp, resolutionTimeMinutes: res })
        });
        await loadPolicies();
        showToast(`${priority} SLA policy updated`, "success");
    } catch (err) {
        errorEl.textContent = err.message || "Could not update policy";
        errorEl.classList.remove("hidden");
    }
}

function openModal(id) {
    document.getElementById(id).classList.remove("hidden");
}

function closeModal(id) {
    document.getElementById(id).classList.add("hidden");
}

async function loadAllUsersTable() {
    const users = await apiFetch("/api/users");
    const tbody = document.getElementById("usersTableBody");
    tbody.innerHTML = users.map((u) => `
        <tr>
            <td><strong>${escapeHtml(u.fullName)}</strong><br><span class="text-muted">${escapeHtml(u.email)}</span></td>
            <td><span class="badge badge-role-${u.role}">${u.role}</span></td>
            <td>${escapeHtml(u.department)}</td>
            <td>${u.active ? `<span class="badge badge-status-RESOLVED">ACTIVE</span>` : `<span class="badge badge-status-CLOSED">INACTIVE</span>`}</td>
            <td>
                ${u.id === currentUser.id
                    ? `<span class="text-muted">Current Lead</span>`
                    : `<button type="button" class="btn btn-secondary btn-sm" onclick="toggleUserActive(${u.id})">${u.active ? "Deactivate" : "Activate"}</button>`}
            </td>
        </tr>
    `).join("");
}

async function handleCreateUserByLead(e) {
    e.preventDefault();
    const errorEl = document.getElementById("userMgmtError");
    errorEl.classList.add("hidden");
    const btn = document.getElementById("submitCreateUserBtn");
    btn.disabled = true;

    try {
        const payload = {
            fullName: document.getElementById("newUserFullName").value.trim(),
            email: document.getElementById("newUserEmail").value.trim(),
            department: document.getElementById("newUserDept").value.trim(),
            role: document.getElementById("newUserRole").value,
            password: document.getElementById("newUserPassword").value
        };
        const created = await apiFetch("/api/users", {
            method: "POST",
            body: JSON.stringify(payload)
        });
        document.getElementById("createUserForm").reset();
        await Promise.all([loadAllUsersTable(), loadAgents(), refreshDashboard()]);
        showToast(`${created.role} account created for ${created.fullName}`, "success");
    } catch (err) {
        errorEl.textContent = err.message || "Could not create account";
        errorEl.classList.remove("hidden");
    } finally {
        btn.disabled = false;
    }
}

async function toggleUserActive(userId) {
    const errorEl = document.getElementById("userMgmtError");
    errorEl.classList.add("hidden");
    try {
        const updated = await apiFetch(`/api/users/${userId}/active`, { method: "PATCH" });
        await Promise.all([loadAllUsersTable(), loadAgents(), refreshDashboard()]);
        showToast(`${updated.fullName} is now ${updated.active ? "active" : "inactive"}`, "success");
    } catch (err) {
        errorEl.textContent = err.message || "Failed to update account status";
        errorEl.classList.remove("hidden");
    }
}
