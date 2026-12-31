import {
  formatInr,
  formatMoney,
  formatCycleLabel,
  computeCycleSummary,
  simplifyDebts,
  compareCycles,
  nextCycleId,
  countActiveCycleEntries,
  computeExpectedOpeningBalances,
  isFinalExpenseReversal
} from "./accounting.js";
import {
  h,
  openModal,
  showToast,
  buildWhatsAppUrl,
  buildGroupSmsMessage,
  buildGroupSmsUrl,
  buildMemberStatementText,
  formatTimestamp,
  initials,
  emailAvatarGradient,
  isSafeAvatarDataUrl,
  copyToClipboard
} from "./dom.js";
import { openImageCropModal } from "./image-crop.js";
import {
  exportGroupExcel,
  exportGroupPdf,
  exportGroupCsv,
  exportMonthlyWrapImage,
  shareMonthlyWrapImage,
  shareOrEmailGroupReport
} from "./reports.js";
import { PANGU_CREATOR_EMAIL } from "./firebase-config.js";
import {
  parsedMembers,
  memberNamesMap,
  parsedBalances,
  deleteExpense,
  reconcileOrphanedLateExpenseReversal,
  reconcileGroupBalances,
  reconcileCarryForwardAndBalances,
  cancelPendingSettlement,
  restoreGroupMember,
  removeGroupMember,
  archiveGroup,
  sendChatMessage,
  sendSettlementReminderMessage,
  updateGroupPhoto,
  syncMemberPhotoInGroup,
  approveRevertCloseMonth,
  cancelOrRejectRevertCloseMonth,
  reviewExpenseChangeRequest,
  cancelExpenseChangeRequest
} from "./repository.js";
import { resolveThemeForCurrency, buildFestivalOverlaySvg } from "./themes.js";
import { triggerPackFeedback } from "./sound-engine.js";
import { renderCategoryDonut, renderMemberSpendBars } from "./charts.js";
import {
  openInviteGroupModal,
  openExpenseModal,
  openReasonModal,
  openSettlementModal,
  openConfirmSettlementModal,
  openCorrectSettlementModal,
  openMemberModal,
  openCloseMonthModal,
  openRevertCloseMonthModal,
  openOwnerArchiveFreshModal,
  openOwnerResetFreshModal,
  openImportCorrectedCsvModal
} from "./modals.js";
import {
  backupCsvFileName,
  buildReimportableCsv,
  triggerCsvDownload
} from "./csv-importer.js";

const TABS = [
  { id: "overview", label: "Overview" },
  { id: "activity", label: "Activity" },
  { id: "members", label: "Member" },
  { id: "chat", label: "Chat" },
  { id: "chart", label: "Chart" }
];

const autoBalanceSyncKeys = new Set();
const autoPhotoSyncKeys = new Set();

function resolveMemberPhoto(member, user, currentUserPhotoDataUrl) {
  const stored = String(member?.photoDataUrl || "").trim();
  if (isSafeAvatarDataUrl(stored)) return stored;
  if (member?.uid && user?.uid && member.uid === user.uid && isSafeAvatarDataUrl(currentUserPhotoDataUrl)) {
    return String(currentUserPhotoDataUrl).trim();
  }
  return "";
}

function renderMemberAvatar(member, { size = 40, user = null, currentUserPhotoDataUrl = "", extraClass = "" } = {}) {
  const name = member?.name || "Member";
  const email = member?.email || "";
  const photo = resolveMemberPhoto(member, user, currentUserPhotoDataUrl);
  const styleObj = {
    width: `${size}px`,
    height: `${size}px`,
    overflow: "hidden",
    padding: "0",
    fontSize: `${Math.max(10, Math.round(size * 0.35))}px`,
    background: emailAvatarGradient(email || name),
    color: "#ffffff"
  };
  return h("div", { className: `avatar${extraClass ? ` ${extraClass}` : ""}`, style: styleObj, title: name },
    photo
      ? h("img", { src: photo, alt: `${name} photo`, className: "avatar-img" })
      : initials(name)
  );
}

export function renderGroupDetailScreen({ state, actions }) {
  const { group, expenses, settlements, adjustments, messages, auditLogs = [], expenseChangeRequests = [], user, currentUserPhotoDataUrl = "", detailTab, viewingCycleId } = state;
  const members = parsedMembers(group);
  const activeMembers = members.filter((m) => m.active);
  const inactiveMembers = members.filter((m) => !m.active);
  const names = memberNamesMap(group);
  const currentMember = activeMembers.find((m) => m.uid === user.uid);

  const profilePhotoClean = String(currentUserPhotoDataUrl || "").trim();
  if (currentMember && isSafeAvatarDataUrl(profilePhotoClean) && String(currentMember.photoDataUrl || "").trim() !== profilePhotoClean) {
    const syncKey = `${group.id}:${profilePhotoClean.length}:${profilePhotoClean.slice(-16)}`;
    if (!autoPhotoSyncKeys.has(syncKey)) {
      autoPhotoSyncKeys.add(syncKey);
      Promise.resolve().then(() => syncMemberPhotoInGroup(group.id, profilePhotoClean).catch(() => {}));
    }
  }
  const currentMemberId = currentMember?.memberId || user.uid;
  const balances = parsedBalances(group);
  const isSoloCreator =
    group.createdBy === user.uid &&
    Array.isArray(group.memberUids) &&
    group.memberUids.length === 1 &&
    group.memberUids.includes(user.uid);
  const isSoleActive = isSoloCreator || (activeMembers.length === 1 && activeMembers[0].uid === user.uid);

  const availableCycles = [...new Set([
    group.activeCycleId,
    ...(group.closedCycles || []),
    ...Object.keys(group.openingBalancesByCycle || {}),
    ...expenses.map((e) => e.cycleId).filter(Boolean),
    ...settlements.map((s) => s.cycleId).filter(Boolean),
    ...adjustments.flatMap((a) => [a.cycleId, a.originalCycleId]).filter(Boolean)
  ])].filter((c) => /^\d{4}-(0[1-9]|1[0-2])$/.test(c)).sort((a, b) => compareCycles(b, a));

  const cycleId = availableCycles.includes(viewingCycleId) ? viewingCycleId : group.activeCycleId;
  const isActiveCycle = cycleId === group.activeCycleId;
  const memberIds = members.map((m) => m.memberId);

  const nonZeroEntries = (obj) => Object.entries(obj || {})
    .filter(([, v]) => Math.round(Number(v) || 0) !== 0)
    .sort(([a], [b]) => a.localeCompare(b));

  const openingForCycle = group.openingBalancesByCycle?.[cycleId] || {};
  let expectedOpening = openingForCycle;
  try {
    expectedOpening = computeExpectedOpeningBalances({
      targetCycleId: cycleId,
      closedCycles: group.closedCycles || [],
      storedOpeningsByCycle: group.openingBalancesByCycle || {},
      memberIds,
      expenses,
      settlements,
      adjustments
    });
  } catch { expectedOpening = openingForCycle; }

  const hasCarryForwardDrift =
    JSON.stringify(nonZeroEntries(expectedOpening)) !== JSON.stringify(nonZeroEntries(openingForCycle));
  const effectiveOpening = hasCarryForwardDrift ? expectedOpening : openingForCycle;

  const summary = computeCycleSummary({
    cycleId,
    memberIds,
    openingBalancesPaise: effectiveOpening,
    expenses,
    settlements,
    adjustments
  });

  const cycleExpenses = expenses
    .filter((e) => !e.deleted && e.cycleId === cycleId)
    .sort((a, b) => (b.createdAt?.toMillis?.() || 0) - (a.createdAt?.toMillis?.() || 0));
  const cycleSettlements = settlements
    .filter((s) => s.cycleId === cycleId)
    .sort((a, b) => (b.createdAt?.toMillis?.() || 0) - (a.createdAt?.toMillis?.() || 0));
  const cycleAdjustments = adjustments
    .filter((a) => a.cycleId === cycleId)
    .sort((a, b) => (b.createdAt?.toMillis?.() || 0) - (a.createdAt?.toMillis?.() || 0));
  const cycleMessages = messages
    .filter((m) => !m.cycleId || m.cycleId === cycleId || m.type === "CARRY_FORWARD")
    .sort((a, b) => (a.createdAt?.toMillis?.() || 0) - (b.createdAt?.toMillis?.() || 0));
  const recipientEmails = [...new Set(
    activeMembers.map((m) => String(m.email || "").trim())
      .filter((e) => e && e.includes("@") && e.toLowerCase() !== "member@pangu.app")
  )];
  const reportDetail = { group, cycleId, summary, names, cycleExpenses, cycleSettlements, cycleAdjustments, auditLogs };

  const hasBalanceMismatch = isActiveCycle &&
    JSON.stringify(nonZeroEntries(balances)) !== JSON.stringify(nonZeroEntries(summary.closingBalancesPaise));

  const deletedExpensesById = Object.fromEntries(expenses.filter((e) => e.deleted).map((e) => [e.id, e]));
  const netBySourceExpense = {};
  for (const adj of adjustments) {
    if (!adj.sourceExpenseId) continue;
    if (!netBySourceExpense[adj.sourceExpenseId]) netBySourceExpense[adj.sourceExpenseId] = {};
    Object.entries(adj.memberDeltasPaise || {}).forEach(([mId, d]) => {
      netBySourceExpense[adj.sourceExpenseId][mId] = (netBySourceExpense[adj.sourceExpenseId][mId] || 0) + Math.round(Number(d) || 0);
    });
  }
  const orphanedLateAdjustments = [];
  const seenOrphanSources = new Set();
  for (const adj of adjustments) {
    const srcId = adj.sourceExpenseId;
    if (adj.type !== "LATE_EXPENSE" || !srcId || seenOrphanSources.has(srcId)) continue;
    const deletedExp = deletedExpensesById[srcId];
    if (!deletedExp) continue;
    const netNonZero = Object.values(netBySourceExpense[srcId] || {}).some((v) => v !== 0);
    if (netNonZero) {
      seenOrphanSources.add(srcId);
      orphanedLateAdjustments.push({ expense: deletedExp, adj });
    }
  }

  if ((hasBalanceMismatch || hasCarryForwardDrift) && orphanedLateAdjustments.length === 0) {
    const syncKey = `${group.id}:${group.activeCycleId}:${hasCarryForwardDrift}:${JSON.stringify(nonZeroEntries(balances))}:${JSON.stringify(nonZeroEntries(summary.closingBalancesPaise))}`;
    if (!autoBalanceSyncKeys.has(syncKey)) {
      autoBalanceSyncKeys.add(syncKey);
      Promise.resolve().then(() => reconcileCarryForwardAndBalances(group.id).catch(() => {}));
    }
  }

  let simplifiedDebts = [];
  try { simplifiedDebts = simplifyDebts(summary.closingBalancesPaise); } catch { simplifiedDebts = []; }

  const groupPhotoInput = h("input", {
    type: "file",
    accept: "image/*",
    style: { display: "none" },
    onChange: async (ev) => {
      const file = ev.target.files?.[0];
      ev.target.value = "";
      if (!file) return;
      try {
        const dataUrl = await openImageCropModal(file, { title: "Crop Group Photo", shape: "rounded" });
        if (!dataUrl) return;
        await updateGroupPhoto(group.id, dataUrl);
        showToast("Group photo updated!", "success");
      } catch (err) {
        showToast(err?.message || "Could not update group photo.", "error");
      }
    }
  });
  const groupHasPhoto = isSafeAvatarDataUrl(group.photoDataUrl);
  const groupAvatarBtn = h("button", {
    type: "button",
    className: "group-avatar",
    style: { cursor: "pointer", padding: "0", border: "1px solid var(--outline)", position: "relative" },
    title: "Change group picture",
    "aria-label": "Change group picture",
    onClick: () => groupPhotoInput.click()
  },
    groupHasPhoto
      ? h("img", { src: group.photoDataUrl, alt: `${group.name} photo`, className: "avatar-img" })
      : h("span", { style: { fontWeight: "800", fontSize: "15px" } }, initials(group.name)),
    h("span", { className: "profile-avatar-badge", style: { width: "16px", height: "16px", fontSize: "9px" } }, "📷")
  );

  const header = h("div", { className: "row-between" },
    h("div", { className: "row", style: { minWidth: "0", flex: "1", gap: "8px" } },
      h("button", { type: "button", className: "icon-btn", "aria-label": "Back to groups", onClick: actions.onBack }, "←"),
      groupPhotoInput,
      groupAvatarBtn,
      h("div", { className: "col", style: { gap: "2px", minWidth: "0" } },
        h("h1", { style: { fontSize: "19px", overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" } }, group.name),
        h("span", { className: "badge", style: { width: "fit-content" } }, `${formatCycleLabel(cycleId)} · ${cycleId}`)
      )
    ),
    h("div", { className: "row", style: { gap: "2px" } },
      h("button", {
        type: "button",
        className: "icon-btn",
        "aria-label": "Monthly Wrap summary",
        title: "Monthly Wrap",
        onClick: () => openMonthlyWrapModal({
          group,
          cycleId,
          cycleExpenses,
          cycleSettlements,
          cycleAdjustments,
          allAdjustments: adjustments,
          storedBalances: balances,
          hasAnyMismatch: hasBalanceMismatch || hasCarryForwardDrift,
          summary,
          simplifiedDebts,
          names,
          currentMemberId
        })
      }, "✨"),
      actions.onOpenGroupStyle ? h("button", {
        type: "button",
        className: "icon-btn",
        "aria-label": "Group theme and layout style",
        title: "Customize this group's theme, layout & currency",
        onClick: () => actions.onOpenGroupStyle(group)
      }, "🎨") : null,
      h("button", { type: "button", className: "icon-btn", "aria-label": "Invite members", onClick: () => openInviteGroupModal(group) }, "↗"),
      isSoleActive ? h("button", {
        type: "button",
        className: "icon-btn",
        style: { color: "var(--deficit)" },
        "aria-label": "Delete group",
        onClick: () => openReasonModal({
          title: "Delete Group",
          subtitle: isSoloCreator
            ? `Archives "${group.name}" and removes it from your group list (no other signed-in users joined).`
            : `Archives "${group.name}" (all balances must be ₹0.00).`,
          label: "Note (optional)",
          placeholder: "Optional confirmation note",
          requireReason: false,
          confirmText: "Delete Group",
          danger: true,
          onConfirm: async () => {
            await archiveGroup(group.id);
            showToast("Group deleted.", "success");
            actions.onBack();
          }
        })
      }, "🗑") : null
    )
  );

  const tabBar = h("div", { className: "tab-bar", role: "tablist" },
    TABS.map((t) => h("button", {
      type: "button",
      role: "tab",
      "aria-selected": detailTab === t.id,
      className: `tab-btn${detailTab === t.id ? " active" : ""}`,
      onClick: () => actions.onTab(t.id)
    }, t.label))
  );

  const cycleRow = availableCycles.length > 1 ? h("div", { className: "scroll-x" },
    availableCycles.map((c) => h("button", {
      type: "button",
      className: `chip${c === cycleId ? " active" : ""}`,
      onClick: () => actions.onCycle(c)
    }, `${formatCycleLabel(c)}${c === group.activeCycleId ? " · Active" : " · Closed"}`))
  ) : null;

  let body;
  if (detailTab === "overview") {
    body = renderOverviewTab({ group, user, currentUserPhotoDataUrl, expenses, settlements, adjustments, cycleAdjustments, summary, simplifiedDebts, members, names, isActiveCycle, currentMemberId, reportDetail, recipientEmails, hasBalanceMismatch, hasCarryForwardDrift, orphanedLateAdjustments, expenseChangeRequests, actions });
  } else if (detailTab === "activity") {
    body = renderActivityTab({ group, cycleExpenses, cycleSettlements, cycleAdjustments, allAdjustments: adjustments, allExpenses: expenses, expenseChangeRequests, names, currentMemberId, isActiveCycle });
  } else if (detailTab === "members") {
    body = renderMembersTab({ group, activeMembers, inactiveMembers, summary, cycleId, user, currentUserPhotoDataUrl });
  } else if (detailTab === "chat") {
    body = renderChatTab({ group, cycleMessages, closingBalancesPaise: summary.closingBalancesPaise, members, user, currentUserPhotoDataUrl });
  } else {
    body = renderChartTab({ cycleExpenses, members, summary, reportDetail, recipientEmails });
  }

  return h("div", { className: "col-lg" }, header, tabBar, cycleRow, body);
}

function renderReportExportCard(reportDetail, recipientEmails, { showCloseMonth = false, isActiveCycle = false, onCloseMonth = null } = {}) {
  const onExcel = () => {
    try {
      const name = exportGroupExcel(reportDetail);
      showToast(`Excel saved: ${name} (9 sheets)`, "success");
    } catch (err) {
      showToast(err?.message || "Excel export failed.", "error");
    }
  };
  const onPdf = () => {
    try {
      const name = exportGroupPdf(reportDetail);
      showToast(`PDF saved: ${name}`, "success");
    } catch (err) {
      showToast(err?.message || "PDF export failed.", "error");
    }
  };
  const onCsv = () => {
    try {
      const name = exportGroupCsv(reportDetail);
      showToast(`CSV saved: ${name}`, "success");
    } catch (err) {
      showToast(err?.message || "CSV export failed.", "error");
    }
  };
  const onShareEmail = async () => {
    try {
      const result = await shareOrEmailGroupReport(reportDetail, recipientEmails);
      if (result === "shared") showToast("Shared Wrap Image + Excel + PDF report!", "success");
      else if (result === "downloaded_mailto") showToast("Wrap Image + Excel + PDF downloaded. Attach them in your email draft.", "success", 4500);
    } catch (err) {
      showToast(err?.message || "Could not share report.", "error");
    }
  };

  return h("div", { className: "card col" },
    h("div", { className: "col", style: { gap: "2px" } },
      h("h3", null, "Financial Report Exports"),
      h("p", { className: "small muted", style: { margin: "0" } },
        "Export member balances, expenses, settlements, adjustments and audit history for this month.")
    ),
    h("div", { className: "grid-2" },
      h("button", { type: "button", className: "btn btn-primary btn-sm", onClick: onExcel }, "Excel (.xlsx)"),
      h("button", { type: "button", className: "btn btn-tonal btn-sm", onClick: onPdf }, "PDF Report")
    ),
    h("button", { type: "button", className: "btn btn-outline btn-sm btn-full", onClick: onShareEmail },
      `Email / Share Report • Wrap + Excel + PDF${recipientEmails.length ? ` (${recipientEmails.length})` : ""}`),
    h("div", { className: showCloseMonth && isActiveCycle ? "grid-2" : "col" },
      h("button", { type: "button", className: "btn btn-ghost btn-sm", onClick: onCsv }, "CSV (.csv)"),
      showCloseMonth && isActiveCycle && onCloseMonth
        ? h("button", { type: "button", className: "btn btn-outline btn-sm", onClick: onCloseMonth }, "Close Month")
        : null
    )
  );
}

function renderOverviewTab({ group, user, currentUserPhotoDataUrl = "", expenses = [], settlements = [], adjustments = [], cycleAdjustments = [], summary, simplifiedDebts, members, names, isActiveCycle, currentMemberId, reportDetail, recipientEmails, hasBalanceMismatch, hasCarryForwardDrift = false, orphanedLateAdjustments = [], expenseChangeRequests = [], actions = {} }) {
  const pendingExpenseChanges = (expenseChangeRequests || []).filter((r) => r.status === "PENDING");
  const membersById = Object.fromEntries(members.map((m) => [m.memberId, m]));
  const currencyCode = String(group.currency || "INR").trim().toUpperCase() || "INR";
  const festival = resolveThemeForCurrency(currencyCode);
  const festivalOverlayEl = h("div", { className: "festival-overlay-slot" });
  festivalOverlayEl.innerHTML = buildFestivalOverlaySvg(festival.overlayEffect, festival.accentPrimary, festival.accentSecondary);

  const pendingRevert = group.pendingRolloverRevert || null;
  const closedCycles = group.closedCycles || [];
  const latestClosedCycle = closedCycles.length > 0 ? closedCycles[closedCycles.length - 1] : null;
  const activeEntryCounts = countActiveCycleEntries(group.activeCycleId, expenses, settlements, adjustments);
  const linkedActiveCount = members.filter((m) => m.active && m.uid).length;
  const isOwner = group.createdBy === user?.uid;
  const isRevertRequester = pendingRevert && pendingRevert.requestedByUid === user?.uid;
  const canApprovePendingRevert = pendingRevert && (isOwner || !isRevertRequester || linkedActiveCount <= 1);
  const ownerMember = members.find((m) => m.uid === group.createdBy);
  const ownerEmail = String(ownerMember?.email || "").trim();
  const mailToRecipients = ownerEmail || recipientEmails.join(",");
  const buildRevertMailto = (targetCycle, reasonText = "") => {
    const tLabel = formatCycleLabel(targetCycle || latestClosedCycle || group.activeCycleId);
    const aLabel = formatCycleLabel(group.activeCycleId);
    const subject = `Pangu Revert Close Month Request — ${group.name} (${tLabel})`;
    const bodyText = `Hi ${ownerMember?.name || "Team"},\n\nPlease review and approve reverting the month close for "${group.name}":\nReopen: ${tLabel} (from ${aLabel})\n${reasonText ? `Reason: ${reasonText}\n` : ""}\nOpen Pangu to confirm & restore balances cleanly.`;
    return `mailto:${encodeURIComponent(mailToRecipients)}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(bodyText)}`;
  };

  return h("div", { className: "col-lg" },
    // Currency-Aware Global Festival Banner (shown only while a festival is active; blank otherwise)
    festival.id !== "doomsday"
      ? h("div", { className: "festival-banner", style: { background: festival.bgGradient, borderColor: `${festival.accentPrimary}55` } },
          festivalOverlayEl,
          h("div", { className: "festival-banner-content" },
            h("span", {
              className: "badge",
              style: { width: "fit-content", background: `${festival.accentPrimary}33`, color: festival.greetingColor, border: `1px solid ${festival.accentPrimary}88` }
            }, `${currencyCode} • ${festival.badgeLabel}`),
            h("strong", { style: { color: "#ffffff", fontSize: "14px" } }, festival.greetingText),
            h("span", { className: "small", style: { color: festival.greetingColor, opacity: "0.9" } }, festival.tamilGreeting || "")
          )
        )
      : null,
    // Owner or Member Pending Revert Close Month Banner
    pendingRevert ? h("div", {
      className: "card col",
      style: { borderColor: "var(--warning, #d97706)", background: "rgba(217, 119, 6, 0.1)" }
    },
      h("strong", { style: { color: "var(--warning, #b45309)" } },
        `Revert Close Month Pending: ${formatCycleLabel(pendingRevert.fromActiveCycleId)} ↩ ${formatCycleLabel(pendingRevert.targetCycleId)}`),
      h("span", { className: "body-sm" }, `Requested by ${pendingRevert.requestedByName}: "${pendingRevert.reason}"`),
      activeEntryCounts.totalCount > 0 ? h("span", { className: "small", style: { color: "var(--warning, #b45309)" } },
        `${activeEntryCounts.totalCount} active entry/entries in ${formatCycleLabel(pendingRevert.fromActiveCycleId)} will move back into ${formatCycleLabel(pendingRevert.targetCycleId)} when approved.`) : null,
      canApprovePendingRevert
        ? h("div", { className: "col", style: { gap: "6px" } },
          h("div", { className: "grid-2" },
            h("button", {
              type: "button",
              className: "btn btn-primary btn-sm",
              onClick: async (ev) => {
                ev.currentTarget.disabled = true;
                try {
                  await approveRevertCloseMonth(group.id);
                  triggerPackFeedback("MONTH_REVERTED", null, false, `${formatCycleLabel(pendingRevert.fromActiveCycleId)} ↩ ${formatCycleLabel(pendingRevert.targetCycleId)}`);
                  showToast("Month close reverted & balances restored!", "success");
                } catch (err) {
                  ev.currentTarget.disabled = false;
                  showToast(err?.message || "Could not approve revert.", "error");
                }
              }
            }, isOwner ? "Approve (Owner)" : "Approve & Revert"),
            h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              onClick: async (ev) => {
                ev.currentTarget.disabled = true;
                try {
                  await cancelOrRejectRevertCloseMonth(group.id);
                  showToast(isRevertRequester ? "Revert request cancelled." : "Revert request rejected.", "success");
                } catch (err) {
                  ev.currentTarget.disabled = false;
                  showToast(err?.message || "Could not cancel/reject request.", "error");
                }
              }
            }, isRevertRequester ? "Cancel Request" : "Reject")
          ),
          h("a", {
            href: buildRevertMailto(pendingRevert.targetCycleId, pendingRevert.reason),
            className: "btn btn-ghost btn-sm btn-full"
          }, "Email Notice to Owner / Members")
        )
        : h("div", { className: "col", style: { gap: "6px" } },
          h("span", { className: "small muted" }, "Waiting for the group owner or another active member to confirm this revert."),
          h("div", { className: "grid-2" },
            h("a", {
              href: buildRevertMailto(pendingRevert.targetCycleId, pendingRevert.reason),
              className: "btn btn-tonal btn-sm"
            }, "Email Owner"),
            h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              onClick: async (ev) => {
                ev.currentTarget.disabled = true;
                try {
                  await cancelOrRejectRevertCloseMonth(group.id);
                  showToast("Revert request cancelled.", "success");
                } catch (err) {
                  ev.currentTarget.disabled = false;
                  showToast(err?.message || "Could not cancel request.", "error");
                }
              }
            }, "Cancel Request")
          )
        )
    ) : null,
    // Option A Pending Expense Change Confirmations
    ...pendingExpenseChanges.map((req) => {
      const isRequester = req.requestedByUid === user?.uid;
      const isDelete = req.changeType === "DELETE";
      const beforePayer = names[req.beforePaidByMemberId] || req.beforePaidByMemberId;
      const proposedPayer = names[req.proposedPaidByMemberId] || req.proposedPaidByMemberId;
      return h("div", {
        className: "card col",
        style: { borderColor: "var(--warning, #d97706)", background: "rgba(217, 119, 6, 0.1)" }
      },
        h("div", { className: "row-between" },
          h("strong", { style: { color: "var(--warning, #b45309)" } },
            `${isDelete ? "Delete Request" : "Edit Request"}: ${req.beforeTitle}`),
          h("span", { className: "badge badge-amber" }, isDelete ? "DELETE" : "EDIT")
        ),
        h("span", { className: "body-sm" },
          `Requested by ${req.requestedByName} · ${formatCycleLabel(req.cycleId)}${req.isFromClosedCycle ? " (Closed cycle)" : ""}`),
        req.reason ? h("span", { className: "small" }, `Reason: ${req.reason}`) : null,
        h("div", { className: "diff-box" },
          isDelete
            ? h("div", null, `Original: ${req.beforeTitle} · ${formatMoney(req.beforeAmountPaise, group.currency)} · Paid by ${beforePayer} (${req.beforeCategory}, ${req.beforeSplitType})`)
            : h("div", { className: "col", style: { gap: "3px" } },
                req.beforeTitle !== req.proposedTitle ? h("div", null, `Title: ${req.beforeTitle} → ${req.proposedTitle}`) : null,
                req.beforeAmountPaise !== req.proposedAmountPaise
                  ? h("div", null, h("strong", null, `Amount: ${formatMoney(req.beforeAmountPaise, group.currency)} → ${formatMoney(req.proposedAmountPaise, group.currency)}`))
                  : h("div", null, `Amount: ${formatMoney(req.beforeAmountPaise, group.currency)}`),
                req.beforePaidByMemberId !== req.proposedPaidByMemberId ? h("div", null, `Paid by: ${beforePayer} → ${proposedPayer}`) : null,
                req.beforeCategory !== req.proposedCategory ? h("div", null, `Category: ${req.beforeCategory} → ${req.proposedCategory}`) : null,
                (req.beforeSplitType !== req.proposedSplitType || JSON.stringify(req.beforeSplitsPaise || {}) !== JSON.stringify(req.proposedSplitsPaise || {}))
                  ? h("div", null, `Split: ${req.beforeSplitType} → ${req.proposedSplitType}`) : null,
                (req.beforeNotes || "") !== (req.proposedNotes || "")
                  ? h("div", null, `Notes: ${req.beforeNotes || "—"} → ${req.proposedNotes || "—"}`) : null
              )
        ),
        ...(() => {
          const isAppOwner = Boolean(
            user?.emailVerified && String(user?.email || "").toLowerCase() === PANGU_CREATOR_EMAIL.toLowerCase()
          );
          const isPrivilegedReviewer = group.createdBy === user?.uid || isAppOwner;
          const canReviewRequest = !isRequester || isPrivilegedReviewer;
          const beforePayerMember = (group.members || []).find((m) => m.memberId === req.beforePaidByMemberId);
          const beforePayerUid = (beforePayerMember?.uid || req.originalPaidByUid || "").trim();
          const payerIsDifferent = beforePayerUid
            ? beforePayerUid !== req.requestedByUid
            : req.beforePaidByMemberId !== req.requestedByMemberId;
          const adminUid = (group.createdBy || req.groupAdminUid || "").trim();
          const adminIsDifferent = Boolean(adminUid) && adminUid !== req.requestedByUid;
          const eligibleRoles = [];
          if (payerIsDifferent) eligibleRoles.push(`original payer (${beforePayer})`);
          if (adminIsDifferent) eligibleRoles.push("group admin");
          eligibleRoles.push("any other active member");
          const text = isRequester && isPrivilegedReviewer
            ? "As group creator/admin, you can confirm & apply, reject, or cancel this request. Regular members cannot approve their own edits."
            : isRequester
              ? `Waiting for another member to confirm — you cannot approve your own request. Eligible: ${eligibleRoles.join(", ")}. Balances stay unchanged until confirmed.`
              : `Who can confirm: ${eligibleRoles.join(", ")} (apart from ${req.requestedByName}). Balances stay unchanged until confirmed.`;
          const items = [
            h("span", { className: "small", style: { color: "var(--warning, #b45309)" } }, text)
          ];
          if (canReviewRequest) {
            items.push(
              h("div", { className: "grid-2" },
                h("button", {
                  type: "button",
                  className: "btn btn-primary btn-sm",
                  onClick: async (ev) => {
                    ev.currentTarget.disabled = true;
                    try {
                      await reviewExpenseChangeRequest(group.id, req.id, { approve: true });
                      triggerPackFeedback(isDelete ? "EXPENSE_DELETED" : "EXPENSE_UPDATED", null, false,
                        `${isDelete ? req.beforeTitle : req.proposedTitle} • ${formatMoney(isDelete ? req.beforeAmountPaise : req.proposedAmountPaise, group.currency)}`);
                      showToast(isDelete ? "Expense deletion confirmed & applied!" : "Expense edit confirmed & applied!", "success");
                    } catch (err) {
                      ev.currentTarget.disabled = false;
                      showToast(err?.message || "Could not confirm request.", "error");
                    }
                  }
                }, "Confirm & Apply"),
                h("button", {
                  type: "button",
                  className: "btn btn-outline btn-sm",
                  onClick: () => openReasonModal({
                    title: "Reject Expense Change?",
                    subtitle: `Rejecting ${req.requestedByName}'s ${req.changeType.toLowerCase()} request keeps "${req.beforeTitle}" and balances unchanged.`,
                    label: "Note (optional)",
                    placeholder: "Optional rejection reason",
                    confirmText: "Reject Request",
                    danger: true,
                    requireReason: false,
                    onConfirm: async (note) => {
                      await reviewExpenseChangeRequest(group.id, req.id, { approve: false, reviewNote: note });
                      showToast("Change request rejected.", "success");
                    }
                  })
                }, "Reject")
              )
            );
          }
          if (isRequester) {
            items.push(
              h("button", {
                type: "button",
                className: "btn btn-outline btn-sm btn-full",
                onClick: async (ev) => {
                  ev.currentTarget.disabled = true;
                  try {
                    await cancelExpenseChangeRequest(group.id, req.id);
                    showToast("Pending change request cancelled.", "success");
                  } catch (err) {
                    ev.currentTarget.disabled = false;
                    showToast(err?.message || "Could not cancel request.", "error");
                  }
                }
              }, "Cancel Pending Request")
            );
          }
          return items;
        })()
      );
    }),
    (() => {
      const breakdowns = Object.values(summary.breakdowns || {});
      const hasNetAdjShift = breakdowns.some((b) => (b.adjustmentsPaise || 0) !== 0);
      const netAdjShiftPaise = Math.trunc(breakdowns.reduce((acc, b) => acc + Math.abs(b.adjustmentsPaise || 0), 0) / 2);
      const signedExpenseAdjPaise = cycleAdjustments
        .filter((a) => a.type === "LATE_EXPENSE" || a.type === "EXPENSE_REVERSAL")
        .reduce((acc, a) => acc + Math.round(Number(a.amountPaise) || 0), 0);
      const adjText = signedExpenseAdjPaise !== 0
        ? formatMoney(signedExpenseAdjPaise, group.currency, true)
        : formatMoney(netAdjShiftPaise, group.currency);
      return h("div", { className: "card card-primary col" },
        h("div", { className: "row-between" },
          h("span", { className: "small", style: { opacity: "0.9", fontWeight: "700" } }, `TOTAL SPEND · ${formatCycleLabel(summary.cycleId).toUpperCase()}`),
          h("span", { className: "badge", style: { background: "rgba(255,255,255,0.2)", color: "#fff" } }, `${currencyCode} · Σ = 0`)
        ),
        h("div", { className: "amount-lg" }, formatMoney(summary.totalSpendPaise, group.currency)),
        summary.lateSpendPaise > 0
          ? h("div", { className: "row-wrap small", style: { opacity: "0.92" } },
              h("span", null, `Current Month: ${formatMoney(summary.regularSpendPaise, group.currency)}`),
              h("span", null, `· Late Entries: ${formatMoney(summary.lateSpendPaise, group.currency)}`)
            )
          : null,
        h("div", { className: "row-wrap small", style: { opacity: "0.92" } },
          h("span", null, `Confirmed Settlements: ${formatMoney(summary.totalConfirmedSettlementsPaise, group.currency)}`),
          summary.totalPendingSettlementsPaise > 0 ? h("span", null, `· Pending: ${formatMoney(summary.totalPendingSettlementsPaise, group.currency)}`) : null
        ),
        hasNetAdjShift
          ? h("div", { className: "row-wrap small", style: { opacity: "0.95", fontWeight: "600" } },
              h("span", null, `Ledger Adjustments (${cycleAdjustments.length}): ${adjText}`)
            )
          : null
      );
    })(),
    ...(isActiveCycle ? orphanedLateAdjustments.map(({ expense, adj }) =>
      h("div", { className: "card col", style: { borderColor: "var(--warning, #d97706)", background: "rgba(217, 119, 6, 0.08)" } },
        h("strong", { style: { color: "var(--warning, #b45309)" } },
          `Unreversed deleted late expense: ${expense.title} (${formatMoney(Math.abs(Number(adj.amountPaise) || 0), group.currency)})`
        ),
        h("span", { className: "small muted" },
          "This late entry was deleted earlier without reversing its carry-forward adjustment, so it is still included in Simplified Settlements. Click below to post the reversal once and resync balances."
        ),
        h("button", {
          type: "button",
          className: "btn btn-primary btn-sm",
          onClick: async (ev) => {
            ev.currentTarget.disabled = true;
            try {
              await reconcileOrphanedLateExpenseReversal(group.id, expense.id);
              showToast(`Reversed "${expense.title}" & synced balances.`, "success");
            } catch (err) {
              ev.currentTarget.disabled = false;
              showToast(err?.message || "Unable to reverse adjustment.", "error");
            }
          }
        }, "Reverse Adjustment & Fix Balances")
      )
    ) : []),
    (hasBalanceMismatch || hasCarryForwardDrift) ? h("div", { className: "card col", style: { borderColor: "var(--warning, #d97706)", background: "rgba(217, 119, 6, 0.08)", gap: "8px" } },
      h("span", { className: "small", style: { color: "var(--warning, #b45309)" } },
        hasCarryForwardDrift
          ? "Carry-forward check: stored opening balances across closed months drifted from ledger totals. Tap below to rebuild opening & current balances."
          : "Balance check: stored group summary differs from this cycle's double-entry ledger. Figures shown here use the verified split calculation."),
      h("div", { className: "grid-2" },
        h("button", {
          type: "button",
          className: "btn btn-primary btn-sm",
          onClick: async (ev) => {
            ev.currentTarget.disabled = true;
            try {
              const changed = await reconcileCarryForwardAndBalances(group.id);
              showToast(changed ? "Carry-forward & balances rebuilt cleanly!" : "Balances are already in sync.", "success");
            } catch (err) {
              ev.currentTarget.disabled = false;
              showToast(err?.message || "Unable to reconcile carry-forward.", "error");
            }
          }
        }, "Reconcile Carry-Forward"),
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm",
          onClick: async (ev) => {
            ev.currentTarget.disabled = true;
            try {
              const changed = await reconcileGroupBalances(group.id);
              showToast(changed ? "Stored group balances synced to double-entry ledger!" : "Balances are already in sync.", "success");
            } catch (err) {
              ev.currentTarget.disabled = false;
              showToast(err?.message || "Unable to sync balances.", "error");
            }
          }
        }, "Sync Stored Balances")
      )
    ) : null,
    h("div", { className: "grid-2" },
      h("button", {
        type: "button",
        className: "btn btn-primary",
        onClick: () => openExpenseModal({ group, currentMemberId })
      }, "+ Add Expense"),
      h("button", {
        type: "button",
        className: "btn btn-tonal",
        onClick: () => openInviteGroupModal(group)
      }, "Invite Friends")
    ),
    h("div", { className: "card col-lg" },
      h("div", { className: "row-between" },
        h("h2", null, "Simplified Settlements"),
        h("span", { className: "badge" }, `${simplifiedDebts.length} transfer${simplifiedDebts.length === 1 ? "" : "s"}`)
      ),
      simplifiedDebts.length === 0
        ? h("div", { className: "inline-banner banner-credit" }, "All members are settled (₹0.00)! 🎉")
        : simplifiedDebts.map((debt) => {
          const from = membersById[debt.fromMemberId] || { memberId: debt.fromMemberId, name: names[debt.fromMemberId] || debt.fromMemberId };
          const to = membersById[debt.toMemberId] || { memberId: debt.toMemberId, name: names[debt.toMemberId] || debt.toMemberId };
          const reminderText = `Hi ${from.name}, friendly Pangu reminder: please settle ${formatInr(debt.amountPaise)} to ${to.name} for "${group.name}".${to.upiId ? `\nUPI ID: ${to.upiId}` : ""}`;
          return h("div", { className: "kpi-box col" },
            h("div", { className: "row-between" },
              h("div", { className: "row", style: { gap: "10px", minWidth: "0", flex: "1" } },
                h("div", { className: "member-avatar-pair" },
                  renderMemberAvatar(from, { size: 28, user, currentUserPhotoDataUrl }),
                  renderMemberAvatar(to, { size: 28, user, currentUserPhotoDataUrl, extraClass: "avatar-overlap" })
                ),
                h("div", { className: "col", style: { gap: "2px", minWidth: "0" } },
                  h("strong", null, `${from.name} → ${to.name}`),
                  h("span", { className: "small muted" }, to.upiId ? `UPI: ${to.upiId}` : "No UPI ID saved")
                )
              ),
              h("span", { className: "amount text-primary" }, formatInr(debt.amountPaise))
            ),
            h("div", { className: "grid-2" },
              h("button", {
                type: "button",
                className: "btn btn-primary btn-sm",
                onClick: () => openSettlementModal({ group, fromMember: from, toMember: to, expectedAmountPaise: debt.amountPaise })
              }, "Settle / UPI"),
              h("a", {
                href: buildWhatsAppUrl(from.phone || "", reminderText),
                target: "_blank",
                rel: "noopener noreferrer",
                className: "btn btn-whatsapp btn-sm"
              }, "WhatsApp")
            )
          );
        })
    ),
    group.autoRolloverPausedCycle === group.activeCycleId && isActiveCycle
      ? h("div", { className: "inline-banner banner-amber" },
        "Auto-rollover is paused after reverting a mistaken month close. Close manually when ready.")
      : null,
    renderReportExportCard(reportDetail, recipientEmails, {
      showCloseMonth: true,
      isActiveCycle,
      onCloseMonth: () => openCloseMonthModal({ group, summary, memberNames: names })
    }),
    !pendingRevert && latestClosedCycle && (isActiveCycle || summary.cycleId === latestClosedCycle)
      ? h("div", { className: "card col", style: { gap: "6px" } },
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm btn-full",
          onClick: () => openRevertCloseMonthModal({ group, targetCycleId: latestClosedCycle, expenses, settlements, adjustments })
        }, `Revert Close Month (${formatCycleLabel(latestClosedCycle)})`),
        activeEntryCounts.totalCount > 0
          ? h("span", { className: "small muted" },
              `${formatCycleLabel(group.activeCycleId)} has ${activeEntryCounts.totalCount} active entry/entries — reverting will move them back into ${formatCycleLabel(latestClosedCycle)}.`)
          : h("span", { className: "small muted" },
              isOwner
                ? "Mistakenly closed? Owner can revert immediately or send a request to members."
                : "Mistakenly closed? Request a revert — group owner or another active member confirms."),
        !isOwner && mailToRecipients ? h("a", {
          href: buildRevertMailto(latestClosedCycle),
          className: "btn btn-ghost btn-sm btn-full"
        }, "Email Request to Owner / Members") : null
      )
      : null,
    isOwner ? h("div", { className: "card col", style: { gap: "8px", borderColor: "var(--outline)" } },
      h("h3", { style: { margin: "0" } }, "Owner Group Reset Controls"),
      h("p", { className: "small muted", style: { margin: "0" } },
        "Export a re-importable backup CSV before archiving or erasing, fix entries in Excel/Sheets, and re-import cleanly."),
      h("div", { className: "grid-2" },
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm",
          onClick: () => {
            try {
              const scope = isActiveCycle ? summary.cycleId : null;
              const csvText = buildReimportableCsv({
                groupName: group.name,
                currency: group.currency || "INR",
                cycleFilter: scope,
                members,
                expenses,
                settlements
              });
              const name = backupCsvFileName(group.name, scope);
              triggerCsvDownload(name, csvText);
              showToast(`Backup CSV saved: ${name}`, "success");
            } catch (err) {
              showToast(err?.message || "Could not export backup CSV.", "error");
            }
          }
        }, "Export CSV"),
        h("button", {
          type: "button",
          className: "btn btn-tonal btn-sm",
          onClick: () => {
            const input = document.createElement("input");
            input.type = "file";
            input.accept = ".csv,text/csv";
            input.onchange = async () => {
              const file = input.files?.[0];
              if (!file) return;
              const csvText = await file.text();
              openImportCorrectedCsvModal({
                group,
                csvText,
                onImportedNewGroup: (newGroupId) => {
                  if (actions.onSelectGroup && newGroupId) actions.onSelectGroup(newGroupId);
                }
              });
            };
            input.click();
          }
        }, "Import CSV")
      ),
      h("button", {
        type: "button",
        className: "btn btn-tonal btn-sm btn-full",
        onClick: () => openOwnerArchiveFreshModal({
          group,
          members,
          expenses,
          settlements,
          cycleId: summary.cycleId,
          onArchived: (newGroupId) => {
            if (actions.onSelectGroup && newGroupId) actions.onSelectGroup(newGroupId);
            else if (actions.onBack) actions.onBack();
          }
        })
      }, "Archive Old & Start Fresh (₹0.00 Copy)"),
      h("button", {
        type: "button",
        className: "btn btn-danger btn-sm btn-full",
        onClick: () => openOwnerResetFreshModal({
          group,
          members,
          expenses,
          settlements,
          cycleId: summary.cycleId
        })
      }, "Erase & Reset Same Group to ₹0.00")
    ) : null
  );
}

function renderActivityTab({ group, cycleExpenses, cycleSettlements, cycleAdjustments = [], allAdjustments = [], allExpenses = [], expenseChangeRequests = [], names, currentMemberId, isActiveCycle }) {
  const closedSet = new Set(group.closedCycles || []);
  const pendingByExpenseId = Object.fromEntries(
    (expenseChangeRequests || []).filter((r) => r.status === "PENDING").map((r) => [r.expenseId, r])
  );
  const requiresPeerApproval = Array.isArray(group.memberUids) && group.memberUids.length > 1;
  const expensesById = Object.fromEntries(allExpenses.map((e) => [e.id, e]));
  const adjsBySource = {};
  for (const adj of allAdjustments) {
    if (adj.sourceExpenseId) {
      if (!adjsBySource[adj.sourceExpenseId]) adjsBySource[adj.sourceExpenseId] = [];
      adjsBySource[adj.sourceExpenseId].push(adj);
    }
  }
  const reversedCycleByExpenseId = {};
  for (const adj of allAdjustments) {
    if (adj.type === "EXPENSE_REVERSAL" && adj.sourceExpenseId) {
      const srcExp = expensesById[adj.sourceExpenseId];
      const sameSource = adjsBySource[adj.sourceExpenseId] || [];
      if (!srcExp || isFinalExpenseReversal(srcExp, adj, sameSource)) {
        reversedCycleByExpenseId[adj.sourceExpenseId] = adj.cycleId;
      }
    }
  }
  return h("div", { className: "col-lg" },
    h("button", {
      type: "button",
      className: "btn btn-primary btn-full",
      onClick: () => openExpenseModal({ group, currentMemberId })
    }, "+ Add Expense"),
    cycleSettlements.length > 0 ? h("div", { className: "col" },
      h("h2", null, `Settlements (${cycleSettlements.length})`),
      cycleSettlements.map((s) => {
        const fromName = names[s.fromMemberId] || s.fromMemberId;
        const toName = names[s.toMemberId] || s.toMemberId;
        const statusCls = s.status === "CONFIRMED" ? "badge-credit" : s.status === "PENDING_CONFIRMATION" ? "badge-amber" : "badge-deficit";
        return h("div", { className: "card col" },
          h("div", { className: "row-between" },
            h("div", { className: "col", style: { gap: "2px" } },
              h("strong", null, `${fromName} → ${toName}`),
              h("span", { className: "small muted" }, `${s.paymentMethod} · Ref ${s.upiTxnId}`)
            ),
            h("span", { className: "amount" }, formatInr(s.actualPaidPaise))
          ),
          h("div", { className: "row-wrap" },
            h("span", { className: `badge ${statusCls}` }, s.status.replace("_", " ")),
            s.varianceType !== "EXACT" ? h("span", { className: "badge badge-excess" }, s.varianceType) : null
          ),
          s.note ? h("div", { className: "small muted" }, s.note) : null,
          s.status === "PENDING_CONFIRMATION" && isActiveCycle ? h("div", { className: "grid-2" },
            h("button", {
              type: "button",
              className: "btn btn-primary btn-sm",
              onClick: () => openConfirmSettlementModal({ group, settlement: s, fromName, toName })
            }, "Confirm"),
            h("button", {
              type: "button",
              className: "btn btn-danger btn-sm",
              onClick: () => openReasonModal({
                title: "Cancel Settlement",
                confirmText: "Cancel Payment",
                danger: true,
                onConfirm: async (reason) => { await cancelPendingSettlement(group.id, s.id, reason); showToast("Settlement cancelled.", "success"); }
              })
            }, "Cancel")
          ) : s.status === "CONFIRMED" ? h("button", {
            type: "button",
            className: "btn btn-outline btn-sm",
            onClick: () => openCorrectSettlementModal({ group, settlement: s })
          }, "Correct Amount (Adjustment)") : null
        );
      })
    ) : null,
    h("div", { className: "col" },
      h("h2", null, `Expenses (${cycleExpenses.length})`),
      cycleExpenses.length === 0
        ? h("div", { className: "card empty-state body-sm" }, "No expenses in this cycle yet. Tap + Add Expense to start.")
        : cycleExpenses.map((e) => {
          const reversedInCycle = reversedCycleByExpenseId[e.id];
          const isReversedClosed = Boolean(reversedInCycle && closedSet.has(e.cycleId));
          const pendingReq = pendingByExpenseId[e.id] || null;
          return h("div", { className: "card col" },
            h("div", { className: "row-between" },
              h("div", { className: "col", style: { gap: "2px", minWidth: "0" } },
                h("strong", null, e.title),
                h("span", { className: "small muted" }, `${e.category} · Paid by ${names[e.paidByMemberId] || e.paidByMemberId} · ${e.splitType}`)
              ),
              h("span", { className: "amount" }, formatInr(e.amountPaise))
            ),
            e.isLateEntry ? h("span", { className: "badge badge-amber", style: { width: "fit-content" } }, `Late entry from ${formatCycleLabel(e.originalCycleId)}`) : null,
            isReversedClosed ? h("span", { className: "badge badge-deficit", style: { width: "fit-content" } }, `Reversed in ${formatCycleLabel(reversedInCycle)}`) : null,
            pendingReq ? h("span", { className: "badge badge-amber", style: { width: "fit-content" } },
              `${pendingReq.changeType === "DELETE" ? "Deletion" : "Edit"} pending confirmation (${pendingReq.requestedByName})`) : null,
            e.notes ? h("div", { className: "small muted" }, e.notes) : null,
            !isReversedClosed ? h("div", { className: "grid-2" },
              h("button", {
                type: "button",
                className: "btn btn-tonal btn-sm",
                disabled: Boolean(pendingReq),
                onClick: () => openExpenseModal({ group, existing: e, currentMemberId })
              }, "Edit"),
              h("button", {
                type: "button",
                className: "btn btn-danger btn-sm",
                disabled: Boolean(pendingReq),
                onClick: () => openReasonModal({
                  title: requiresPeerApproval ? "Request Expense Removal" : "Delete Expense",
                  subtitle: requiresPeerApproval
                    ? `${e.title} (${formatMoney(e.amountPaise, group.currency)}) — balances stay unchanged until confirmed by another member (original payer, group admin, or any other active member apart from you).`
                    : `${e.title} (${formatMoney(e.amountPaise, group.currency)})`,
                  confirmText: requiresPeerApproval ? "Request Removal" : "Delete",
                  danger: true,
                  onConfirm: async (reason) => {
                    const out = await deleteExpense(group.id, e.id, reason);
                    if (out?.applied === false) {
                      showToast("Deletion submitted for confirmation.", "success");
                    } else {
                      triggerPackFeedback("EXPENSE_DELETED", null, false, `${e.title} • ${formatMoney(e.amountPaise, group.currency)}`);
                      showToast("Expense removed & audited.", "success");
                    }
                  }
                })
              }, "Delete")
            ) : null
          );
        })
    ),
    cycleAdjustments.length > 0 ? h("div", { className: "col" },
      h("h2", null, `Ledger Adjustments (${cycleAdjustments.length})`),
      cycleAdjustments.map((adj) => {
        const deltasText = Object.entries(adj.memberDeltasPaise || {})
          .filter(([, v]) => Math.round(Number(v) || 0) !== 0)
          .sort(([a], [b]) => (names[a] || a).localeCompare(names[b] || b))
          .map(([mId, v]) => `${names[mId] || mId}: ${formatInr(v, true)}`)
          .join(" · ");
        const badgeCls = adj.type === "EXPENSE_REVERSAL" ? "badge-deficit" : "badge-amber";
        return h("div", { className: "card col" },
          h("div", { className: "row-between" },
            h("span", { className: `badge ${badgeCls}` }, String(adj.type || "ADJUSTMENT").replaceAll("_", " ")),
            h("span", { className: "amount" }, formatInr(adj.amountPaise, true))
          ),
          adj.reason ? h("div", { className: "small muted" }, adj.reason) : null,
          h("div", { className: "small muted" },
            `From ${formatCycleLabel(adj.originalCycleId || adj.cycleId)}${deltasText ? ` · ${deltasText}` : ""}`)
        );
      })
    ) : null
  );
}

function renderMembersTab({ group, activeMembers, inactiveMembers, summary, cycleId, user, currentUserPhotoDataUrl = "" }) {
  const renderMemberCard = (m, isInactive) => {
    const b = summary.breakdowns[m.memberId] || {
      openingPaise: 0, paidInMonthPaise: 0, shareInMonthPaise: 0,
      settlementsPaidPaise: 0, settlementsReceivedPaise: 0, adjustmentsPaise: 0, closingPaise: 0
    };
    const isMe = m.uid && m.uid === user.uid;
    const statusText = isInactive ? "Removed" : (m.uid ? "Account linked" : "Manual member");
    const mailBody = buildMemberStatementText({ group, member: m, breakdown: b, cycleLabel: formatCycleLabel(cycleId) });
    const mailto = `mailto:${encodeURIComponent(m.email || "")}?subject=${encodeURIComponent(`Pangu Statement — ${group.name} (${cycleId})`)}&body=${encodeURIComponent(mailBody)}`;

    return h("div", { className: "card col" },
      h("div", { className: "row-between" },
        h("div", { className: "row", style: { minWidth: "0", gap: "12px" } },
          renderMemberAvatar(m, { size: 46, user, currentUserPhotoDataUrl }),
          h("div", { className: "col", style: { gap: "1px", minWidth: "0" } },
            h("strong", null, m.name),
            h("span", { className: "small text-primary" }, `${statusText} · ID: ${m.memberId}`),
            h("span", { className: "small muted" }, `${m.phone || "No +91 phone"} · ${m.email || "No email"}`),
            h("span", { className: "small muted" }, m.upiId || "No UPI ID")
          )
        ),
        h("span", { className: `amount ${b.closingPaise > 0 ? "text-credit" : b.closingPaise < 0 ? "text-deficit" : ""}` }, formatInr(b.closingPaise))
      ),
      h("div", { className: "member-stats" },
        h("div", null, h("span", null, "Open: "), formatInr(b.openingPaise)),
        h("div", null, h("span", null, "Paid: "), formatInr(b.paidInMonthPaise)),
        h("div", null, h("span", null, "Share: "), formatInr(b.shareInMonthPaise)),
        h("div", null, h("span", null, "S.Paid: "), formatInr(b.settlementsPaidPaise)),
        h("div", null, h("span", null, "S.Recv: "), formatInr(b.settlementsReceivedPaise)),
        h("div", null, h("span", null, "Adj: "), formatInr(b.adjustmentsPaise))
      ),
      h("a", { href: mailto, className: "btn btn-outline btn-sm btn-full" }, "Email Member Statement"),
      !isInactive ? h("div", { className: "grid-2" },
        h("button", {
          type: "button",
          className: "btn btn-ghost btn-sm",
          onClick: () => openMemberModal({ group, member: m })
        }, isMe ? "Edit My Details" : "Edit Details"),
        h("button", {
          type: "button",
          className: "btn btn-danger btn-sm",
          onClick: () => openReasonModal({
            title: isMe ? "Leave Group" : "Remove Member",
            subtitle: `${m.name} keeps full historical ledger records.`,
            confirmText: isMe ? "Leave Group" : "Remove",
            danger: true,
            onConfirm: async (reason) => { await removeGroupMember(group.id, m.memberId, reason); showToast(isMe ? "You left the group." : "Member removed.", "success"); }
          })
        }, isMe ? "Leave Group" : "Remove")
      ) : h("button", {
        type: "button",
        className: "btn btn-tonal btn-sm btn-full",
        onClick: async () => {
          try { await restoreGroupMember(group.id, m.memberId); showToast(`${m.name} restored!`, "success"); }
          catch (err) { showToast(err?.message || "Could not restore member.", "error"); }
        }
      }, "+ Restore Member")
    );
  };

  const smsRecipients = activeMembers.filter((m) => m.uid !== user.uid && m.phone);
  const effectiveSmsRecipients = smsRecipients.length > 0 ? smsRecipients : activeMembers.filter((m) => m.phone);
  const launchGroupSmsFromWeb = () => {
    if (effectiveSmsRecipients.length === 0) {
      showToast("Add member phone numbers first to send a Group SMS.", "info");
      return;
    }
    const closing = summary?.closingBalancesPaise || {};
    const summaryLines = activeMembers
      .map((m) => {
        const bal = Number(closing[m.memberId] || 0);
        if (bal < 0) return `${m.name}: Pay ${formatMoney(-bal, group.currency)}`;
        if (bal > 0) return `${m.name}: Receive ${formatMoney(bal, group.currency)}`;
        return null;
      })
      .filter(Boolean);
    const totalSpendPaise = Number(summary?.totalSpendPaise || 0);
    const totalSpendLabel = totalSpendPaise > 0 ? formatMoney(totalSpendPaise, group.currency) : "";
    const cycleLabel = formatCycleLabel(cycleId);

    const buildDraft = (template) => buildGroupSmsMessage({
      groupName: group.name,
      cycleLabel,
      summaryLines,
      totalSpendLabel,
      template
    });

    const draftBox = h("textarea", {
      className: "textarea",
      rows: 7,
      "data-testid": "group-sms-draft-input"
    }, buildDraft("SUMMARY"));

    const templates = [
      { id: "SUMMARY", label: "Summary" },
      { id: "REMINDER", label: "Reminder" },
      { id: "QUICK_UPDATE", label: "Quick Note" }
    ];
    let activeTpl = "SUMMARY";
    const chipEls = [];
    const syncChipStyles = () => {
      chipEls.forEach(({ id, el }) => {
        el.className = `btn btn-sm ${id === activeTpl ? "btn-primary" : "btn-outline"}`;
      });
    };
    templates.forEach(({ id, label }) => {
      const btn = h("button", {
        type: "button",
        className: `btn btn-sm ${id === activeTpl ? "btn-primary" : "btn-outline"}`,
        onClick: () => {
          activeTpl = id;
          draftBox.value = buildDraft(id);
          syncChipStyles();
        }
      }, label);
      chipEls.push({ id, el: btn });
    });

    let close = () => {};
    const openBtn = h("button", {
      type: "button",
      className: "btn btn-primary btn-full",
      "data-testid": "group-sms-send-btn",
      onClick: async () => {
        const msg = draftBox.value.trim();
        if (!msg) { showToast("Enter a message first.", "info"); return; }
        const smsUrl = buildGroupSmsUrl(effectiveSmsRecipients.map((m) => m.phone), msg);
        await copyToClipboard(msg);
        close();
        if (smsUrl) {
          window.location.href = smsUrl;
          showToast(`Opening Group SMS for ${effectiveSmsRecipients.length} member(s) (copied too).`, "success");
        } else {
          showToast("Group message copied to clipboard!", "success");
        }
      }
    }, "💬 Open Messages");

    const copyBtn = h("button", {
      type: "button",
      className: "btn btn-outline btn-full",
      onClick: async () => {
        const msg = draftBox.value.trim();
        if (!msg) return;
        await copyToClipboard(msg);
        showToast("Message copied to clipboard!", "success");
      }
    }, "Copy Message");

    close = openModal({
      title: `Group SMS (${effectiveSmsRecipients.length})`,
      subtitle: `Sending to: ${effectiveSmsRecipients.map((m) => m.name).join(", ")}`,
      content: h("div", { className: "col-lg" },
        h("div", { className: "row", style: { gap: "6px", flexWrap: "wrap" } }, ...chipEls.map((c) => c.el)),
        h("div", { className: "field" }, h("label", null, "Message (editable)"), draftBox),
        openBtn,
        copyBtn
      )
    });
  };

  return h("div", { className: "col-lg" },
    h("div", { className: "row-between" },
      h("h2", null, `Members (${activeMembers.length} active)`),
      h("div", { className: "row", style: { gap: "6px" } },
        h("button", { type: "button", className: "btn btn-tonal btn-sm", onClick: () => openMemberModal({ group }) }, "+ Add"),
        h("button", { type: "button", className: "btn btn-outline btn-sm", onClick: () => openInviteGroupModal(group) }, "Invite")
      )
    ),
    h("button", {
      type: "button",
      className: "btn btn-outline btn-sm btn-full",
      "data-testid": "group-sms-btn",
      disabled: effectiveSmsRecipients.length === 0,
      onClick: launchGroupSmsFromWeb
    }, effectiveSmsRecipients.length > 0 ? `💬 Group SMS (${effectiveSmsRecipients.length})` : "💬 Group SMS (Add phone numbers)"),
    activeMembers.map((m) => renderMemberCard(m, false)),
    inactiveMembers.length > 0 ? h("div", { className: "col" },
      h("h2", { style: { marginTop: "6px" } }, `Removed / Left Members (${inactiveMembers.length})`),
      h("p", { className: "small muted", style: { margin: "0" } }, "Restore anytime without losing ledger history."),
      inactiveMembers.map((m) => renderMemberCard(m, true))
    ) : null
  );
}

function renderChatTab({ group, cycleMessages, closingBalancesPaise = null, members = [], user, currentUserPhotoDataUrl = "" }) {
  const input = h("input", { className: "input grow", placeholder: "Message your group…", maxlength: 1500 });
  const sendBtn = h("button", {
    type: "button",
    className: "btn btn-primary btn-sm",
    onClick: async () => {
      const text = input.value.trim();
      if (!text) return;
      sendBtn.disabled = true;
      try {
        await sendChatMessage(group, text);
        input.value = "";
      } catch (err) {
        showToast(err?.message || "Failed to send message.", "error");
      } finally {
        sendBtn.disabled = false;
      }
    }
  }, "Send");

  input.addEventListener("keydown", (ev) => {
    if (ev.key === "Enter") { ev.preventDefault(); sendBtn.click(); }
  });

  const remindBtn = h("button", {
    type: "button",
    className: "btn btn-tonal btn-sm",
    onClick: async () => {
      try {
        const count = await sendSettlementReminderMessage(group, closingBalancesPaise);
        showToast(`Posted reminder for ${count} unsettled member(s)!`, "success");
      } catch (err) {
        showToast(err?.message || "Could not send reminder.", "error");
      }
    }
  }, "Post Settlement Reminder");

  return h("div", { className: "col-lg" },
    h("div", { className: "row-between" },
      h("h2", null, "Group Chat & Updates"),
      remindBtn
    ),
    h("div", { className: "card col", style: { minHeight: "280px" } },
      cycleMessages.length === 0
        ? h("div", { className: "empty-state body-sm" }, "No messages yet. Expenses, settlements, and rollovers appear here automatically.")
        : cycleMessages.map((msg) => {
          const isSystem = msg.type !== "TEXT";
          const isMine = !isSystem && msg.senderId === user.uid;
          if (isSystem || isMine) {
            return h("div", { className: `chat-bubble${isSystem ? " system" : " mine"}` },
              h("div", { className: "chat-meta" }, `${msg.senderName || "System"} · ${formatTimestamp(msg.createdAt)}`),
              h("div", { className: "chat-body" }, msg.body)
            );
          }
          const sender = members.find((m) => m.uid === msg.senderId || m.memberId === msg.senderId) || { name: msg.senderName || "Member", email: "" };
          return h("div", { className: "row", style: { gap: "8px", alignItems: "flex-end" } },
            renderMemberAvatar(sender, { size: 26, user, currentUserPhotoDataUrl }),
            h("div", { className: "chat-bubble", style: { flex: "1" } },
              h("div", { className: "chat-meta" }, `${msg.senderName || "Member"} · ${formatTimestamp(msg.createdAt)}`),
              h("div", { className: "chat-body" }, msg.body)
            )
          );
        })
    ),
    h("div", { className: "row" }, input, sendBtn)
  );
}

function renderChartTab({ cycleExpenses, members, summary, reportDetail, recipientEmails }) {
  return h("div", { className: "col-lg" },
    renderReportExportCard(reportDetail, recipientEmails),
    h("div", { className: "card col" },
      h("h2", null, "Spend by Category"),
      renderCategoryDonut(cycleExpenses)
    ),
    h("div", { className: "card col" },
      h("h2", null, "Member Paid vs Share"),
      renderMemberSpendBars(members, summary.breakdowns)
    ),
    h("div", { className: "card grid-3" },
      h("div", { className: "kpi-box" },
        h("div", { className: "kpi-label" }, "Regular"),
        h("div", { className: "kpi-value" }, formatInr(summary.regularSpendPaise))
      ),
      h("div", { className: "kpi-box" },
        h("div", { className: "kpi-label" }, "Late"),
        h("div", { className: "kpi-value" }, formatInr(summary.lateSpendPaise))
      ),
      h("div", { className: "kpi-box" },
        h("div", { className: "kpi-label" }, "Settled"),
        h("div", { className: "kpi-value" }, formatMoney(summary.totalConfirmedSettlementsPaise, reportDetail.group.currency))
      )
    )
  );
}

function openMonthlyWrapModal({ group, cycleId, cycleExpenses, cycleSettlements = [], cycleAdjustments = [], allAdjustments = [], storedBalances = null, hasAnyMismatch = false, summary, simplifiedDebts = [], names, currentMemberId }) {
  const activeExpenses = cycleExpenses.filter((e) => !e.deleted && (!e.cycleId || e.cycleId === cycleId));
  const currency = group.currency || "INR";
  const categoryTotals = {};
  const payerTotals = {};
  let biggest = null;
  for (const exp of activeExpenses) {
    const amt = Math.round(Number(exp.amountPaise) || 0);
    const cat = exp.category || "Other";
    categoryTotals[cat] = (categoryTotals[cat] || 0) + amt;
    payerTotals[exp.paidByMemberId] = (payerTotals[exp.paidByMemberId] || 0) + amt;
    if (!biggest || amt > Math.round(Number(biggest.amountPaise) || 0)) biggest = exp;
  }
  const sortedCategories = Object.entries(categoryTotals).sort((a, b) => b[1] - a[1]);
  const totalSpend = Math.max(1, summary.totalSpendPaise || sortedCategories.reduce((acc, [, v]) => acc + v, 0));
  const mergedAdjPool = allAdjustments.length > 0 ? allAdjustments : cycleAdjustments;
  const cycleReversals = mergedAdjPool.filter((a) =>
    (a.type === "EXPENSE_REVERSAL" || a.type === "SETTLEMENT_CORRECTION") &&
    (a.cycleId === cycleId || a.originalCycleId === cycleId)
  );
  const openingNonZero = Object.entries(summary.openingBalancesPaise || {}).filter(([, v]) => Math.round(Number(v) || 0) !== 0);
  const openingVolume = Math.trunc(openingNonZero.reduce((acc, [, v]) => acc + Math.abs(Math.round(Number(v) || 0)), 0) / 2);
  const memberClosings = Object.entries(summary.closingBalancesPaise || {}).sort(([, a], [, b]) => b - a);
  const topCat = sortedCategories[0] || null;
  const topPayerEntry = Object.entries(payerTotals).sort((a, b) => b[1] - a[1])[0] || null;
  const topPayerName = topPayerEntry ? (names[topPayerEntry[0]] || "Member") : "—";
  const myClosing = summary.closingBalancesPaise?.[currentMemberId] || 0;
  const cycleLabel = formatCycleLabel(cycleId);

  const effectiveDebts = simplifiedDebts.length > 0 ? simplifiedDebts : (() => {
    try { return simplifyDebts(summary.closingBalancesPaise || {}); } catch { return []; }
  })();
  const wrapDetail = { group, cycleId, summary, names, cycleExpenses, cycleSettlements, cycleAdjustments };

  const shareText = [
    `✨ Pangu Monthly Wrap — ${group.name} (${cycleLabel})`,
    `Total Spend: ${formatMoney(summary.totalSpendPaise, currency)} (${activeExpenses.length} expenses)`,
    summary.totalConfirmedSettlementsPaise > 0 ? `Confirmed Settled: ${formatMoney(summary.totalConfirmedSettlementsPaise, currency)}` : null,
    effectiveDebts.length > 0
      ? ["Settlement Plan:", ...effectiveDebts.slice(0, 5).map((d) => `• ${names[d.fromMemberId] || d.fromMemberId} → ${names[d.toMemberId] || d.toMemberId}: ${formatMoney(d.amountPaise, currency)}`)].join("\n")
      : "All settled up! 🎉",
    "Tracked with Pangu • Split fair. Settle fast."
  ].filter(Boolean).join("\n");

  const body = h("div", { className: "col-lg" },
    h("div", { className: "card card-primary col" },
      h("span", { className: "small", style: { opacity: "0.9", fontWeight: "700" } }, `MONTHLY WRAP · ${cycleLabel.toUpperCase()}`),
      h("div", { className: "amount-lg" }, formatMoney(summary.totalSpendPaise, currency)),
      h("span", { className: "small", style: { opacity: "0.9" } }, `${activeExpenses.length} expenses • ${currency}`),
      summary.lateSpendPaise > 0 ? h("span", { className: "small", style: { opacity: "0.92" } },
        `${formatMoney(summary.regularSpendPaise, currency)} current + ${formatMoney(summary.lateSpendPaise, currency)} late entries`) : null,
      cycleReversals.length > 0 ? h("span", { className: "small", style: { opacity: "0.88" } },
        `Captures ${cycleReversals.length} close-cycle reversal / correction(s)`) : null
    ),
    hasAnyMismatch ? h("div", { className: "inline-banner banner-amber" },
      "Note: Stored group summary differs from verified ledger. Figures below show exact recomputed balances.") : null,
    h("div", { className: "grid-2" },
      h("div", { className: "kpi-box" },
        h("div", { className: "kpi-label" }, "Carry-Forward Opening"),
        h("div", { className: "body-sm amount", style: { fontWeight: "700" } }, formatMoney(openingVolume, currency)),
        h("span", { className: "small muted" }, openingNonZero.length ? `${openingNonZero.length} member(s)` : "Fresh month")
      ),
      h("div", { className: "kpi-box" },
        h("div", { className: "kpi-label" }, "Confirmed Settled"),
        h("div", { className: "body-sm amount", style: { fontWeight: "700" } }, formatMoney(summary.totalConfirmedSettlementsPaise, currency)),
        h("span", { className: "small muted" }, summary.totalPendingSettlementsPaise > 0 ? `Pending: ${formatMoney(summary.totalPendingSettlementsPaise, currency)}` : "Zero-sum verified")
      )
    ),
    h("div", { className: "grid-2" },
      h("div", { className: "kpi-box" },
        h("div", { className: "kpi-label" }, "Top Category"),
        h("div", { className: "body-sm", style: { fontWeight: "700" } }, topCat ? topCat[0] : "—"),
        topCat ? h("span", { className: "small muted" }, formatMoney(topCat[1], currency)) : null
      ),
      h("div", { className: "kpi-box" },
        h("div", { className: "kpi-label" }, "Top Payer"),
        h("div", { className: "body-sm", style: { fontWeight: "700" } }, topPayerName),
        topPayerEntry ? h("span", { className: "small muted" }, formatMoney(topPayerEntry[1], currency)) : null
      )
    ),
    biggest ? h("div", { className: "card row-between" },
      h("div", { className: "col", style: { gap: "2px" } },
        h("span", { className: "small muted" }, "Biggest Expense"),
        h("strong", null, biggest.title)
      ),
      h("span", { className: "amount text-primary" }, formatMoney(biggest.amountPaise, currency))
    ) : null,
    cycleReversals.length > 0 ? h("div", { className: "card col", style: { gap: "6px" } },
      h("strong", { className: "body-sm" }, `Close-Cycle Reversals Captured (${cycleReversals.length})`),
      cycleReversals.map((adj) => h("div", { className: "row-between small" },
        h("span", { style: { flex: "1" } }, adj.reason || String(adj.type).replaceAll("_", " ")),
        h("strong", { className: "amount text-deficit" }, formatMoney(adj.amountPaise, currency, true))
      ))
    ) : null,
    h("div", { className: "card row-between" },
      h("div", { className: "col", style: { gap: "2px" } },
        h("span", { className: "body-sm" }, "My Net Closing"),
        h("span", { className: "small muted" }, "Includes carry-forward, settlements & reversals")
      ),
      h("strong", { className: `amount ${myClosing > 0 ? "text-credit" : myClosing < 0 ? "text-deficit" : ""}` },
        myClosing === 0 ? "All settled up" : formatMoney(myClosing, currency, true)
      )
    ),
    memberClosings.length > 0 ? h("div", { className: "card col", style: { gap: "6px" } },
      h("strong", { className: "body-sm" }, "Member Closing Balances"),
      memberClosings.map(([mId, bal]) => h("div", { className: "row-between small" },
        h("span", null, names[mId] || mId),
        h("strong", { className: `amount ${bal > 0 ? "text-credit" : bal < 0 ? "text-deficit" : ""}` },
          bal === 0 ? "Settled (₹0.00)" : formatMoney(bal, currency, true))
      ))
    ) : null,
    sortedCategories.length > 0 ? h("div", { className: "card col", style: { gap: "8px" } },
      h("strong", { className: "body-sm" }, "Category Breakdown"),
      sortedCategories.slice(0, 5).map(([cat, amt]) => {
        const pct = Math.round((amt / totalSpend) * 100);
        return h("div", { className: "col", style: { gap: "4px" } },
          h("div", { className: "row-between small" },
            h("span", null, cat),
            h("strong", { className: "amount" }, `${formatMoney(amt, currency)} (${pct}%)`)
          ),
          h("div", { style: { height: "8px", borderRadius: "999px", background: "var(--surface-var)", overflow: "hidden" } },
            h("div", { style: { width: `${Math.max(3, pct)}%`, height: "100%", borderRadius: "999px", background: "var(--primary)" } })
          )
        );
      })
    ) : null,
    effectiveDebts.length > 0 ? h("div", { className: "card col", style: { gap: "6px" } },
      h("strong", { className: "body-sm" }, `Settlement Plan (${effectiveDebts.length})`),
      effectiveDebts.map((debt) => h("div", { className: "row-between small" },
        h("span", { style: { flex: "1" } }, `${names[debt.fromMemberId] || debt.fromMemberId} → ${names[debt.toMemberId] || debt.toMemberId}`),
        h("strong", { className: "amount text-primary" }, formatMoney(debt.amountPaise, currency))
      ))
    ) : null,
    h("button", {
      type: "button",
      className: "btn btn-primary btn-full",
      onClick: async () => {
        try {
          const res = await shareMonthlyWrapImage(wrapDetail, shareText);
          if (res === "shared") showToast("Monthly Wrap image shared!", "success");
          else if (res === "downloaded") {
            await copyToClipboard(shareText);
            showToast("Wrap image saved & caption copied — share it on WhatsApp!", "success", 4500);
          }
        } catch (err) {
          showToast(err?.message || "Could not share Wrap image.", "error");
        }
      }
    }, "Share Wrap Image (WhatsApp / Apps)"),
    h("button", {
      type: "button",
      className: "btn btn-outline btn-full",
      onClick: async () => {
        try {
          const name = await exportMonthlyWrapImage(wrapDetail);
          showToast(`Wrap image saved: ${name}`, "success");
        } catch (err) {
          showToast(err?.message || "Could not save Wrap image.", "error");
        }
      }
    }, "Download Wrap Image (.png)")
  );
  openModal({ title: `${group.name} · Wrap`, subtitle: cycleLabel, content: body });
}
