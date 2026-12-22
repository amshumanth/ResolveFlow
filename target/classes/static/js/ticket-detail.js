let currentUser = null;
let currentTicketId = null;
let currentDetail = null;
let slaTimerHandle = null;

document.addEventListener("DOMContentLoaded", async () => {
    currentUser = await requireAuth();
    if (!currentUser) return;

    document.getElementById("navUserName").textContent = currentUser.fullName;
    const roleBadge = document.getElementById("navUserRole");
    roleBadge.textContent = currentUser.role;
    roleBadge.className = `badge badge-role-${currentUser.role}`;

    document.getElementById("logoutBtn").addEventListener("click", logout);

    const params = new URLSearchParams(window.location.search);
    currentTicketId = params.get("id");
    if (!currentTicketId) {
        showFatalError("Missing ticket id in URL.");
        return;
    }

    if (currentUser.role === "AGENT" || currentUser.role === "LEAD") {
        document.getElementById("internalNoteToggleWrap").classList.remove("hidden");
    }

    document.getElementById("commentForm").addEventListener("submit", handlePostComment);
    document.getElementById("closeDetailEscalateModal").addEventListener("click", () => {
        document.getElementById("detailEscalateModal").classList.add("hidden");
    });
    document.getElementById("cancelDetailEscalateBtn").addEventListener("click", () => {
        document.getElementById("detailEscalateModal").classList.add("hidden");
    });
    document.getElementById("detailEscalateForm").addEventListener("submit", handleDetailEscalate);

    await loadDetail();
    startLiveSlaTicker();
});

function showFatalError(msg) {
    const errEl = document.getElementById("detailError");
    errEl.textContent = msg;
    errEl.classList.remove("hidden");
    document.getElementById("detailContent").classList.add("hidden");
}

async function loadDetail() {
    try {
        currentDetail = await apiFetch(`/api/tickets/${currentTicketId}`);
        renderDetail(currentDetail);
    } catch (err) {
        showFatalError(err.message || "Unable to load ticket details");
    }
}

function renderDetail(detail) {
    const t = detail.ticket;
    document.title = `${t.ticketCode} — ResolveFlow`;
    document.getElementById("ticketCode").textContent = t.ticketCode;
    document.getElementById("ticketTitle").textContent = t.title;
    document.getElementById("ticketDescription").textContent = t.description;

    const pBadge = document.getElementById("ticketPriorityBadge");
    pBadge.textContent = t.priority;
    pBadge.className = `badge badge-priority-${t.priority}`;

    const sBadge = document.getElementById("ticketStatusBadge");
    sBadge.textContent = t.status;
    sBadge.className = `badge badge-status-${t.status}`;

    const escBadge = document.getElementById("ticketEscalatedBadge");
    const escBox = document.getElementById("ticketEscalationBox");
    if (t.isEscalated) {
        escBadge.classList.remove("hidden");
        escBox.classList.remove("hidden");
        document.getElementById("ticketEscalationReason").textContent = t.escalationReason || "Escalated";
        document.getElementById("ticketEscalatedAt").textContent = t.escalatedAt ? ` (${formatDateTime(t.escalatedAt)})` : "";
    } else {
        escBadge.classList.add("hidden");
        escBox.classList.add("hidden");
    }

    updateSlaBadge(t);
    document.getElementById("slaDueAtValue").textContent = formatDateTime(t.slaDueAt);
    document.getElementById("totalPausedValue").textContent =
        t.pausedAt ? `${t.totalPausedMinutes}m (currently paused since ${formatDateTime(t.pausedAt)})` : `${t.totalPausedMinutes}m`;
    document.getElementById("policyTargetsValue").textContent =
        `${formatDurationMinutes(detail.responseSlaMinutes)} / ${formatDurationMinutes(detail.resolutionSlaMinutes)}`;
    document.getElementById("requesterValue").textContent = `${t.requesterName} (${t.requesterDepartment})`;
    document.getElementById("assigneeValue").textContent = t.assigneeName || "Unassigned";
    document.getElementById("categoryValue").textContent = t.categoryName;
    document.getElementById("timestampsValue").textContent = t.resolvedAt
        ? `${formatDateTime(t.createdAt)} → Resolved ${formatDateTime(t.resolvedAt)}`
        : `Created ${formatDateTime(t.createdAt)}`;

    const resumeHint = document.getElementById("employeeResumeHint");
    if (currentUser.role === "EMPLOYEE" && t.status === "PENDING_USER") {
        resumeHint.classList.remove("hidden");
    } else {
        resumeHint.classList.add("hidden");
    }

    renderActionButtons(t);
    renderComments(detail.comments || []);
    renderAuditTimeline(detail.auditLogs || []);
}

function updateSlaBadge(t) {
    const sla = computeSlaDisplay(t);
    const badge = document.getElementById("liveSlaBadge");
    badge.textContent = sla.text;
    badge.className = `sla-timer ${sla.cssClass}`;
}

function startLiveSlaTicker() {
    if (slaTimerHandle) clearInterval(slaTimerHandle);
    slaTimerHandle = setInterval(() => {
        if (currentDetail && currentDetail.ticket) {
            updateSlaBadge(currentDetail.ticket);
        }
    }, 1000);
}

function renderActionButtons(t) {
    const container = document.getElementById("ticketActionButtons");
    const buttons = [];

    if (currentUser.role === "EMPLOYEE" && t.status === "RESOLVED") {
        buttons.push(`<button type="button" class="btn btn-warning btn-sm" onclick="transitionStatus('IN_PROGRESS')">Reopen Ticket</button>`);
        buttons.push(`<button type="button" class="btn btn-success btn-sm" onclick="transitionStatus('CLOSED')">Close Ticket</button>`);
    }

    if (currentUser.role === "AGENT" || currentUser.role === "LEAD") {
        if (t.status === "OPEN") {
            buttons.push(`<button type="button" class="btn btn-primary btn-sm" onclick="transitionStatus('IN_PROGRESS')">Start Work</button>`);
            buttons.push(`<button type="button" class="btn btn-secondary btn-sm" onclick="transitionStatus('CLOSED')">Close</button>`);
        } else if (t.status === "IN_PROGRESS") {
            buttons.push(`<button type="button" class="btn btn-warning btn-sm" onclick="transitionStatus('PENDING_USER')">Request User Info (Pause SLA)</button>`);
            buttons.push(`<button type="button" class="btn btn-success btn-sm" onclick="transitionStatus('RESOLVED')">Mark Resolved</button>`);
        } else if (t.status === "PENDING_USER") {
            buttons.push(`<button type="button" class="btn btn-primary btn-sm" onclick="transitionStatus('IN_PROGRESS')">Resume SLA</button>`);
        } else if (t.status === "RESOLVED") {
            buttons.push(`<button type="button" class="btn btn-warning btn-sm" onclick="transitionStatus('IN_PROGRESS')">Reopen</button>`);
            buttons.push(`<button type="button" class="btn btn-success btn-sm" onclick="transitionStatus('CLOSED')">Close</button>`);
        }
    }

    if (currentUser.role === "AGENT" && !t.isEscalated && t.status !== "RESOLVED" && t.status !== "CLOSED") {
        buttons.push(`<button type="button" class="btn btn-danger-outline btn-sm" onclick="openDetailEscalateModal()">Escalate to Lead</button>`);
    }

    container.innerHTML = buttons.join("");
}

function renderComments(comments) {
    document.getElementById("commentCountLabel").textContent = `${comments.length} message(s)`;
    const list = document.getElementById("commentList");
    if (!comments.length) {
        list.innerHTML = `<div class="text-muted">No comments posted on this incident yet.</div>`;
        return;
    }

    list.innerHTML = comments.map((c) => `
        <article class="comment-item ${c.isInternalNote ? "internal" : ""}">
            <div class="comment-header">
                <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
                    <strong>${escapeHtml(c.authorName)}</strong>
                    <span class="badge badge-role-${c.authorRole}">${c.authorRole}</span>
                    ${c.isInternalNote ? `<span class="badge badge-status-PENDING_USER">INTERNAL STAFF NOTE</span>` : ""}
                </div>
                <span class="text-muted">${formatDateTime(c.createdAt)}</span>
            </div>
            <div class="comment-body">${escapeHtml(c.content)}</div>
        </article>
    `).join("");
}

function renderAuditTimeline(logs) {
    document.getElementById("auditCountLabel").textContent = `${logs.length} event(s)`;
    const timeline = document.getElementById("auditTimeline");
    if (!logs.length) {
        timeline.innerHTML = `<div class="text-muted">No audit events recorded.</div>`;
        return;
    }

    timeline.innerHTML = logs.map((log) => {
        let variantClass = "";
        if (log.actionType.includes("ESCALATION")) variantClass = "timeline-escalation";
        else if (log.actionType.startsWith("SLA_")) variantClass = "timeline-sla";

        const valueLine = log.oldValue && log.newValue
            ? `${escapeHtml(log.oldValue)} &rarr; <strong>${escapeHtml(log.newValue)}</strong>`
            : log.newValue
                ? `<strong>${escapeHtml(log.newValue)}</strong>`
                : "";

        return `
            <div class="timeline-item ${variantClass}">
                <div class="timeline-action">${escapeHtml(formatActionLabel(log.actionType))}</div>
                <div class="timeline-meta">${escapeHtml(log.actorName)} (${escapeHtml(log.actorRole)}) · ${formatDateTime(log.createdAt)}</div>
                ${valueLine ? `<div class="timeline-values">${valueLine}</div>` : ""}
            </div>
        `;
    }).join("");
}

function formatActionLabel(actionType) {
    const map = {
        TICKET_CREATED: "Ticket Created",
        AUTO_ASSIGNED: "Auto-Assigned to Agent",
        STATUS_CHANGED: "Status Transitioned",
        SLA_PAUSED: "SLA Clock Paused",
        SLA_RESUMED: "SLA Clock Resumed",
        REASSIGNED: "Agent Reassigned",
        MANUAL_ESCALATION: "Manual Escalation to Lead",
        SYSTEM_AUTO_ESCALATION: "System Auto-Escalated (SLA Breach)"
    };
    return map[actionType] || actionType;
}

async function transitionStatus(targetStatus) {
    try {
        await apiFetch(`/api/tickets/${currentTicketId}/status`, {
            method: "PATCH",
            body: JSON.stringify({ status: targetStatus })
        });
        await loadDetail();
        showToast(`Status updated to ${targetStatus}`, "success");
    } catch (err) {
        showToast(err.message || "Could not update status", "error");
    }
}

async function handlePostComment(e) {
    e.preventDefault();
    const btn = document.getElementById("submitCommentBtn");
    btn.disabled = true;

    try {
        const content = document.getElementById("commentContent").value.trim();
        const isInternalCheckbox = document.getElementById("isInternalNote");
        const isInternalNote = (currentUser.role === "AGENT" || currentUser.role === "LEAD")
            && isInternalCheckbox.checked;

        await apiFetch(`/api/tickets/${currentTicketId}/comments`, {
            method: "POST",
            body: JSON.stringify({ content, isInternalNote })
        });
        document.getElementById("commentContent").value = "";
        if (isInternalCheckbox) isInternalCheckbox.checked = false;
        await loadDetail();
        showToast(isInternalNote ? "Internal staff note added" : "Reply posted", "success");
    } catch (err) {
        showToast(err.message || "Failed to post comment", "error");
    } finally {
        btn.disabled = false;
    }
}

function openDetailEscalateModal() {
    document.getElementById("detailEscalateReason").value = "";
    document.getElementById("detailEscalateModal").classList.remove("hidden");
}

async function handleDetailEscalate(e) {
    e.preventDefault();
    try {
        const reason = document.getElementById("detailEscalateReason").value.trim();
        await apiFetch(`/api/tickets/${currentTicketId}/escalate`, {
            method: "POST",
            body: JSON.stringify({ reason })
        });
        document.getElementById("detailEscalateModal").classList.add("hidden");
        await loadDetail();
        showToast("Ticket escalated to Team Lead", "success");
    } catch (err) {
        showToast(err.message || "Escalation failed", "error");
    }
}
