/**
 * CampusRide — Payment Service Admin UI
 * JavaScript Vanilla ES6 + Fetch API (aucune dépendance externe)
 */

const API_BASE = "";

// Cache local des données pour alimenter le Dashboard et les formulaires d'édition
const state = {
    payments: [],
    refunds: [],
    transactions: []
};

const pageTitles = {
    "dashboard": "Dashboard",
    "payments": "Gestion des paiements",
    "refunds": "Gestion des remboursements",
    "transactions": "Transactions (Lecture seule)",
    "processed-events": "Processed Events (Lecture seule)",
    "summary": "Résumé financier utilisateur",
    "booking-search": "Recherche par réservation"
};

// ============================================================================
// INITIALISATION
// ============================================================================
document.addEventListener("DOMContentLoaded", () => {
    setupNavigation();
    setupEventListeners();
    loadAllData();
});

function setupNavigation() {
    const navButtons = document.querySelectorAll(".nav-item");
    const sidebar = document.getElementById("sidebar");
    const menuToggle = document.getElementById("menuToggle");

    navButtons.forEach((btn) => {
        btn.addEventListener("click", () => {
            const targetPage = btn.dataset.page;

            navButtons.forEach((b) => b.classList.remove("active"));
            btn.classList.add("active");

            document.querySelectorAll(".page").forEach((p) => p.classList.remove("active"));
            document.getElementById(`page-${targetPage}`).classList.add("active");

            document.getElementById("pageTitle").textContent = pageTitles[targetPage] || "Admin";
            sidebar.classList.remove("open");
        });
    });

    menuToggle.addEventListener("click", () => {
        sidebar.classList.toggle("open");
    });
}

function setupEventListeners() {
    document.getElementById("refreshAllBtn").addEventListener("click", loadAllData);
    document.getElementById("dashRefreshBtn").addEventListener("click", loadAllData);

    // Payments
    document.getElementById("addPaymentBtn").addEventListener("click", () => openPaymentForm());
    document.getElementById("cancelPaymentBtn").addEventListener("click", closePaymentForm);
    document.getElementById("refreshPaymentsBtn").addEventListener("click", loadPayments);
    document.getElementById("paymentForm").addEventListener("submit", handlePaymentSubmit);

    // Refunds
    document.getElementById("addRefundBtn").addEventListener("click", () => openRefundForm());
    document.getElementById("cancelRefundBtn").addEventListener("click", closeRefundForm);
    document.getElementById("refreshRefundsBtn").addEventListener("click", loadRefunds);
    document.getElementById("refundForm").addEventListener("submit", handleRefundSubmit);

    // Transactions
    document.getElementById("refreshTransactionsBtn").addEventListener("click", loadTransactions);

    // Summary & Booking Search
    document.getElementById("summaryForm").addEventListener("submit", handleSummarySearch);
    document.getElementById("bookingSearchForm").addEventListener("submit", handleBookingSearch);
}

// ============================================================================
// UTILITAIRES FETCH & NOTIFICATIONS
// ============================================================================
async function apiFetch(path, options = {}) {
    const url = `${API_BASE}${path}`;
    const config = {
        headers: { "Content-Type": "application/json", ...(options.headers || {}) },
        ...options
    };

    try {
        const response = await fetch(url, config);
        updateApiStatus(true);

        if (!response.ok) {
            let serverMsg = "";
            try {
                const errJson = await response.json();
                serverMsg = errJson.message || "";
            } catch (_) {
                // Pas de corps JSON
            }
            const label = formatHttpError(response.status, serverMsg);
            showToast(label, "error");
            throw new Error(label);
        }

        if (response.status === 204) {
            return null;
        }
        return await response.json();
    } catch (err) {
        if (err.name === "TypeError") {
            updateApiStatus(false);
            showToast("Impossible de joindre l'API Gateway.", "error");
        }
        throw err;
    }
}

function formatHttpError(status, detail) {
    const known = {
        400: "Erreur 400 — Requête invalide",
        402: "Erreur 402 — Paiement refusé",
        403: "Erreur 403 — Accès refusé (utilisateur désactivé)",
        404: "Erreur 404 — Ressource introuvable",
        409: "Erreur 409 — Conflit / Doublon"
    };
    const prefix = known[status] || `Erreur ${status}`;
    return detail ? `${prefix} : ${detail}` : prefix;
}

function updateApiStatus(online) {
    const pill = document.getElementById("apiStatus");
    pill.textContent = online ? "En ligne" : "Hors ligne";
    pill.classList.toggle("error", !online);
}

/**
 * Vérifie la disponibilité du microservice via la Gateway (GET /api/payments/hello).
 */
async function checkApiHealth() {
    try {
        const response = await fetch("/api/payments/hello");
        updateApiStatus(response.ok);
    } catch (_) {
        updateApiStatus(false);
    }
}

function showToast(message, type = "info") {
    const container = document.getElementById("toastContainer");
    const toast = document.createElement("div");
    toast.className = `toast ${type}`;
    toast.textContent = message;
    container.appendChild(toast);

    setTimeout(() => {
        toast.remove();
    }, 4000);
}

function formatMoney(val) {
    const num = Number(val || 0);
    return `${num.toFixed(2)} TND`;
}

function formatDate(isoString) {
    if (!isoString) return "-";
    const date = new Date(isoString);
    return Number.isNaN(date.getTime()) ? isoString : date.toLocaleString("fr-FR");
}

function statusBadge(value) {
    const key = String(value || "").toLowerCase();
    return `<span class="badge badge-${key}">${escapeHtml(value)}</span>`;
}

function escapeHtml(str) {
    if (str === null || str === undefined) return "";
    return String(str)
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;");
}

// ============================================================================
// CHARGEMENT GLOBAL & DASHBOARD
// ============================================================================
async function loadAllData() {
    await checkApiHealth();
    await Promise.allSettled([loadPayments(), loadRefunds(), loadTransactions()]);
    renderDashboard();
}

function renderDashboard() {
    const totalPaid = state.payments
        .filter((p) => ["COMPLETED", "SUCCESS", "REFUNDED"].includes(p.status))
        .reduce((acc, p) => acc + Number(p.amount || 0), 0);

    const totalRefunded = state.refunds
        .reduce((acc, r) => acc + Number(r.amount || 0), 0);

    const net = totalPaid - totalRefunded;

    document.getElementById("statPaymentCount").textContent = state.payments.length;
    document.getElementById("statRefundCount").textContent = state.refunds.length;
    document.getElementById("statTotalPaid").textContent = formatMoney(totalPaid);
    document.getElementById("statTotalRefunded").textContent = formatMoney(totalRefunded);
    document.getElementById("statNetAmount").textContent = formatMoney(net);

    const tbody = document.getElementById("dashRecentPaymentsBody");
    const recent = state.payments.slice(-5).reverse();
    if (recent.length === 0) {
        tbody.innerHTML = '<tr><td colspan="6" class="empty-cell">Aucun paiement enregistré.</td></tr>';
        return;
    }

    tbody.innerHTML = recent.map((p) => `
        <tr>
            <td>${p.id}</td>
            <td>${p.bookingId}</td>
            <td>${p.payerId}</td>
            <td><strong>${formatMoney(p.amount)}</strong></td>
            <td>${statusBadge(p.status)}</td>
            <td>${formatDate(p.paymentDate)}</td>
        </tr>
    `).join("");
}

// ============================================================================
// PAYMENTS CRUD
// ============================================================================
async function loadPayments() {
    try {
        state.payments = await apiFetch("/api/payments");
        renderPaymentsTable();
        renderDashboard();
    } catch (_) {
        document.getElementById("paymentsTableBody").innerHTML =
            '<tr><td colspan="8" class="empty-cell">Erreur lors du chargement des paiements.</td></tr>';
    }
}

function renderPaymentsTable() {
    const tbody = document.getElementById("paymentsTableBody");
    if (state.payments.length === 0) {
        tbody.innerHTML = '<tr><td colspan="8" class="empty-cell">Aucun paiement trouvé.</td></tr>';
        return;
    }

    tbody.innerHTML = state.payments.map((p) => `
        <tr>
            <td>${p.id}</td>
            <td>${p.bookingId}</td>
            <td>${p.payerId}</td>
            <td><strong>${formatMoney(p.amount)}</strong></td>
            <td>${escapeHtml(p.cardLast4 || "-")}</td>
            <td>${statusBadge(p.status)}</td>
            <td>${formatDate(p.paymentDate)}</td>
            <td class="actions-cell">
                <button class="btn btn-warning btn-sm" onclick="editPayment(${p.id})">Modifier</button>
                <button class="btn btn-danger btn-sm" onclick="deletePayment(${p.id})">Supprimer</button>
            </td>
        </tr>
    `).join("");
}

function openPaymentForm(payment = null) {
    document.getElementById("paymentFormCard").classList.remove("hidden");
    document.getElementById("paymentFormTitle").textContent =
        payment ? `Modifier le paiement #${payment.id}` : "Ajouter un paiement";

    document.getElementById("paymentId").value = payment ? payment.id : "";
    document.getElementById("payBookingId").value = payment ? payment.bookingId : "";
    document.getElementById("payPayerId").value = payment ? payment.payerId : "";
    document.getElementById("payAmount").value = payment ? payment.amount : "";
    document.getElementById("payCardLast4").value = payment ? (payment.cardLast4 || "") : "";
    document.getElementById("payStatus").value = payment ? payment.status : "COMPLETED";
}

function closePaymentForm() {
    document.getElementById("paymentFormCard").classList.add("hidden");
    document.getElementById("paymentForm").reset();
    document.getElementById("paymentId").value = "";
}

async function handlePaymentSubmit(e) {
    e.preventDefault();

    const id = document.getElementById("paymentId").value;
    const bookingId = Number(document.getElementById("payBookingId").value);
    const payerId = Number(document.getElementById("payPayerId").value);
    const amount = Number(document.getElementById("payAmount").value);
    const cardLast4 = document.getElementById("payCardLast4").value.trim();
    const status = document.getElementById("payStatus").value;

    // Validation JavaScript
    if (!bookingId || bookingId <= 0) {
        showToast("Erreur 400 : bookingId doit être un entier positif.", "error");
        return;
    }
    if (!payerId || payerId <= 0) {
        showToast("Erreur 400 : payerId doit être un entier positif.", "error");
        return;
    }
    if (!amount || amount <= 0) {
        showToast("Erreur 400 : le montant doit être strictement positif.", "error");
        return;
    }
    if (cardLast4 && cardLast4.length !== 4) {
        showToast("Erreur 400 : cardLast4 doit contenir exactement 4 caractères.", "error");
        return;
    }

    const payload = {
        bookingId,
        payerId,
        amount,
        cardLast4: cardLast4 || null,
        status
    };

    try {
        if (id) {
            await apiFetch(`/api/payments/${id}`, {
                method: "PUT",
                body: JSON.stringify(payload)
            });
            showToast("Paiement modifié", "success");
        } else {
            await apiFetch("/api/payments", {
                method: "POST",
                body: JSON.stringify(payload)
            });
            showToast("Paiement créé", "success");
        }
        closePaymentForm();
        await loadPayments();
    } catch (_) {
        // Notification déjà affichée par apiFetch
    }
}

window.editPayment = function (id) {
    const payment = state.payments.find((p) => p.id === id);
    if (payment) openPaymentForm(payment);
};

window.deletePayment = async function (id) {
    if (!confirm(`Supprimer le paiement #${id} ?`)) return;
    try {
        await apiFetch(`/api/payments/${id}`, { method: "DELETE" });
        showToast("Paiement supprimé", "success");
        await loadPayments();
    } catch (_) {
        // Notification déjà affichée
    }
};

// ============================================================================
// REFUNDS CRUD
// ============================================================================
async function loadRefunds() {
    try {
        state.refunds = await apiFetch("/api/refunds");
        renderRefundsTable();
        renderDashboard();
    } catch (_) {
        document.getElementById("refundsTableBody").innerHTML =
            '<tr><td colspan="6" class="empty-cell">Erreur lors du chargement des remboursements.</td></tr>';
    }
}

function renderRefundsTable() {
    const tbody = document.getElementById("refundsTableBody");
    if (state.refunds.length === 0) {
        tbody.innerHTML = '<tr><td colspan="6" class="empty-cell">Aucun remboursement trouvé.</td></tr>';
        return;
    }

    tbody.innerHTML = state.refunds.map((r) => `
        <tr>
            <td>${r.id}</td>
            <td>${r.paymentId}</td>
            <td><strong>${formatMoney(r.amount)}</strong></td>
            <td>${escapeHtml(r.reason || "-")}</td>
            <td>${formatDate(r.refundedAt)}</td>
            <td class="actions-cell">
                <button class="btn btn-warning btn-sm" onclick="editRefund(${r.id})">Modifier</button>
                <button class="btn btn-danger btn-sm" onclick="deleteRefund(${r.id})">Supprimer</button>
            </td>
        </tr>
    `).join("");
}

function openRefundForm(refund = null) {
    document.getElementById("refundFormCard").classList.remove("hidden");
    document.getElementById("refundFormTitle").textContent =
        refund ? `Modifier le remboursement #${refund.id}` : "Ajouter un remboursement";

    document.getElementById("refundId").value = refund ? refund.id : "";
    document.getElementById("refPaymentId").value = refund ? refund.paymentId : "";
    document.getElementById("refAmount").value = refund ? refund.amount : "";
    document.getElementById("refReason").value = refund ? (refund.reason || "") : "";
}

function closeRefundForm() {
    document.getElementById("refundFormCard").classList.add("hidden");
    document.getElementById("refundForm").reset();
    document.getElementById("refundId").value = "";
}

async function handleRefundSubmit(e) {
    e.preventDefault();

    const id = document.getElementById("refundId").value;
    const paymentId = Number(document.getElementById("refPaymentId").value);
    const amount = Number(document.getElementById("refAmount").value);
    const reason = document.getElementById("refReason").value.trim();

    if (!paymentId || paymentId <= 0) {
        showToast("Erreur 400 : paymentId doit être un entier positif.", "error");
        return;
    }
    if (!amount || amount <= 0) {
        showToast("Erreur 400 : le montant doit être strictement positif.", "error");
        return;
    }

    const payload = { paymentId, amount, reason: reason || null };

    try {
        if (id) {
            await apiFetch(`/api/refunds/${id}`, {
                method: "PUT",
                body: JSON.stringify(payload)
            });
            showToast("Remboursement modifié", "success");
        } else {
            await apiFetch("/api/refunds", {
                method: "POST",
                body: JSON.stringify(payload)
            });
            showToast("Remboursement créé", "success");
        }
        closeRefundForm();
        await loadRefunds();
    } catch (_) {
        // Notification déjà affichée
    }
}

window.editRefund = function (id) {
    const refund = state.refunds.find((r) => r.id === id);
    if (refund) openRefundForm(refund);
};

window.deleteRefund = async function (id) {
    if (!confirm(`Supprimer le remboursement #${id} ?`)) return;
    try {
        await apiFetch(`/api/refunds/${id}`, { method: "DELETE" });
        showToast("Remboursement supprimé", "success");
        await loadRefunds();
    } catch (_) {
        // Notification déjà affichée
    }
};

// ============================================================================
// TRANSACTIONS (LECTURE SEULE)
// ============================================================================
async function loadTransactions() {
    try {
        state.transactions = await apiFetch("/api/transactions");
        renderTransactionsTable();
    } catch (_) {
        document.getElementById("transactionsTableBody").innerHTML =
            '<tr><td colspan="5" class="empty-cell">Erreur lors du chargement des transactions.</td></tr>';
    }
}

function renderTransactionsTable() {
    const tbody = document.getElementById("transactionsTableBody");
    if (state.transactions.length === 0) {
        tbody.innerHTML = '<tr><td colspan="5" class="empty-cell">Aucune transaction trouvée.</td></tr>';
        return;
    }

    tbody.innerHTML = state.transactions.map((t) => `
        <tr>
            <td>${t.id}</td>
            <td>${t.paymentId}</td>
            <td>${statusBadge(t.type)}</td>
            <td><strong>${formatMoney(t.amount)}</strong></td>
            <td>${formatDate(t.transactionDate)}</td>
        </tr>
    `).join("");
}

// ============================================================================
// PROCESSED EVENTS (LECTURE SEULE — AUCUN ENDPOINT REST EXPOSÉ)
// ============================================================================
// Note : La table processed_events est interne à l'idempotence RabbitMQ.
// Si un endpoint public (ex. GET /api/processed-events) est ajouté plus tard,
// le membre 4 devra également ajouter /api/processed-events/** dans la Gateway.

// ============================================================================
// SUMMARY & BOOKING SEARCH
// ============================================================================
async function handleSummarySearch(e) {
    e.preventDefault();
    const userId = document.getElementById("summaryUserId").value.trim();
    const resultBox = document.getElementById("summaryResult");

    if (!userId) {
        showToast("Erreur 400 : veuillez saisir un userId.", "error");
        resultBox.classList.add("hidden");
        return;
    }

    try {
        const data = await apiFetch(`/api/payments/summary?userId=${encodeURIComponent(userId)}`);
        document.getElementById("sumUserId").textContent = data.userId;
        document.getElementById("sumTotalSpent").textContent = formatMoney(data.totalSpent);
        document.getElementById("sumTotalRefunded").textContent = formatMoney(data.totalRefunded);
        document.getElementById("sumPaymentCount").textContent = data.paymentCount;
        document.getElementById("sumRefundCount").textContent = data.refundCount;
        resultBox.classList.remove("hidden");
    } catch (_) {
        resultBox.classList.add("hidden");
    }
}

async function handleBookingSearch(e) {
    e.preventDefault();
    const bookingId = document.getElementById("searchBookingId").value.trim();
    const resultBox = document.getElementById("bookingSearchResult");

    if (!bookingId) {
        showToast("Erreur 400 : veuillez saisir un bookingId.", "error");
        resultBox.classList.add("hidden");
        return;
    }

    try {
        const data = await apiFetch(`/api/payments/booking/${encodeURIComponent(bookingId)}`);
        
        // GET /api/payments/booking/{bookingId} renvoie une LISTE
        if (!Array.isArray(data) || data.length === 0) {
            resultBox.classList.add("hidden");
            showToast(`Aucun paiement pour la réservation ${bookingId}.`, "info");
            return;
        }

        // Afficher le premier paiement (ou le seul)
        const p = data[0];
        document.getElementById("bsId").textContent = p.id;
        document.getElementById("bsBookingId").textContent = p.bookingId;
        document.getElementById("bsPayerId").textContent = p.payerId;
        document.getElementById("bsAmount").textContent = formatMoney(p.amount);
        document.getElementById("bsCardLast4").textContent = p.cardLast4 || "-";
        document.getElementById("bsStatus").innerHTML = statusBadge(p.status);
        document.getElementById("bsPaymentDate").textContent = formatDate(p.paymentDate);
        resultBox.classList.remove("hidden");
    } catch (_) {
        resultBox.classList.add("hidden");
    }
}
