import { EXPENSE_CATEGORIES, PANGU_CURRENCIES } from "./firebase-config.js";
import { triggerPackFeedback } from "./sound-engine.js";
import {
  formatInr,
  formatMoney,
  toEditableRupees,
  parseRupeesToPaise,
  splitEqually,
  splitByPercentages,
  computeSettlementVariance,
  formatCycleLabel,
  buildCarryForwardSummaryBody,
  currentCycleId,
  compareCycles,
  countActiveCycleEntries
} from "./accounting.js";
import {
  h,
  openModal,
  showToast,
  copyToClipboard,
  parseJoinInput,
  buildGroupInviteUrl,
  buildGroupInviteMessage,
  buildWhatsAppUrl,
  buildUpiPayUrl,
  parsePhoneMembersInput
} from "./dom.js";
import {
  parseUpiQrPayload,
  suggestUpiCategory,
  smartSuggestExpenseCategory,
  scanUpiFromImageFile
} from "./upi-qr.js";
import {
  auth,
  createGroup,
  claimInvitedGroup,
  createExpense,
  correctExpense,
  initiateSettlement,
  confirmSettlement,
  correctSettlement,
  addGroupMember,
  updateGroupMember,
  closeMonthAndCarryForward,
  requestRevertCloseMonth,
  ownerArchiveAndCreateFreshGroup,
  ownerResetGroupFresh,
  parsedMembers
} from "./repository.js";
import {
  backupCsvFileName,
  buildReimportableCsv,
  triggerCsvDownload,
  parseAndValidateCsv,
  importParsedCsvIntoExistingGroup,
  importParsedCsvToFirestore
} from "./csv-importer.js";

function withBusy(btn, fn) {
  return async (ev) => {
    ev?.preventDefault?.();
    if (btn.disabled) return;
    const orig = btn.textContent;
    btn.disabled = true;
    btn.textContent = "Working…";
    try {
      await fn();
    } catch (err) {
      showToast(err?.message || "Something went wrong.", "error", 4500);
    } finally {
      btn.disabled = false;
      btn.textContent = orig;
    }
  };
}

export function openCreateGroupModal({ userProfile, onCreated }) {
  const nameInput = h("input", { className: "input", placeholder: "e.g., Chennai Flatmates", maxlength: 80, required: true });
  const descInput = h("input", { className: "input", placeholder: "Monthly rent, groceries & bills", maxlength: 240 });
  const currencySelect = h("select", { className: "input" },
    PANGU_CURRENCIES.map((c) => h("option", { value: c.code, selected: c.code === "INR" }, `${c.symbol} ${c.code} — ${c.name}`))
  );
  const phoneInput = h("input", { className: "input", placeholder: "+91 98765 43210", value: userProfile?.phone || "", inputmode: "tel" });
  const upiInput = h("input", { className: "input", placeholder: "yourname@okaxis", value: userProfile?.upiId || "" });
  const bulkInput = h("textarea", {
    className: "textarea",
    rows: 3,
    placeholder: "9876543210\nArun - +91 91234 56789\nPriya, 9988776655",
    "data-testid": "create-group-bulk-phones-input"
  });
  const bulkStatus = h("span", { className: "small muted hidden" });
  const membersListEl = h("div", { className: "col", style: { gap: "6px" } });
  const additionalMembers = [];

  const renderMembersList = () => {
    membersListEl.replaceChildren();
    if (additionalMembers.length === 0) return;
    membersListEl.appendChild(h("span", { className: "small muted" }, `Members to add (${additionalMembers.length})`));
    additionalMembers.forEach((m, idx) => {
      membersListEl.appendChild(
        h("div", { className: "row-between", style: { gap: "8px" } },
          h("span", { className: "body-sm" }, `${m.name} • ${m.phone}`),
          h("button", {
            type: "button",
            className: "btn btn-outline btn-sm",
            "aria-label": `Remove ${m.name}`,
            onClick: () => { additionalMembers.splice(idx, 1); renderMembersList(); }
          }, "×")
        )
      );
    });
  };

  const addNumbersBtn = h("button", {
    type: "button",
    className: "btn btn-tonal btn-sm",
    "data-testid": "create-group-add-phones-btn",
    onClick: () => {
      const existing = [phoneInput.value, ...additionalMembers.map((m) => m.phone)].filter(Boolean);
      const remaining = Math.max(0, 49 - additionalMembers.length);
      const res = parsePhoneMembersInput(bulkInput.value, existing, remaining);
      res.members.forEach((m) => additionalMembers.push({ name: m.name, phone: m.phone, email: "", upiId: "" }));
      const parts = [`Added ${res.members.length}`];
      if (res.duplicatesSkipped > 0) parts.push(`${res.duplicatesSkipped} duplicate(s) skipped`);
      if (res.invalidCount > 0) parts.push(`${res.invalidCount} invalid skipped`);
      bulkStatus.textContent = parts.join(" • ");
      bulkStatus.classList.remove("hidden");
      if (res.members.length > 0) bulkInput.value = "";
      renderMembersList();
    }
  }, "+ Add Numbers");

  const submitBtn = h("button", { type: "submit", className: "btn btn-primary btn-full" }, "Create Group");

  let close = () => {};
  const form = h("form", { className: "col-lg" },
    h("div", { className: "field" }, h("label", null, "Group Name *"), nameInput),
    h("div", { className: "field" }, h("label", null, "Description"), descInput),
    h("div", { className: "field" }, h("label", null, "Group Currency"), currencySelect),
    h("div", { className: "grid-2" },
      h("div", { className: "field" }, h("label", null, "Your Mobile"), phoneInput),
      h("div", { className: "field" }, h("label", null, "Your UPI ID"), upiInput)
    ),
    h("div", { className: "field" },
      h("label", null, "Quick Add from Phone Numbers (optional)"),
      bulkInput,
      h("div", { className: "row", style: { gap: "8px", marginTop: "4px", alignItems: "center" } },
        addNumbersBtn,
        bulkStatus
      )
    ),
    membersListEl,
    h("p", { className: "small muted", style: { margin: "0" } }, "Phone-only members can link their Google login later via invite link."),
    submitBtn
  );

  submitBtn.addEventListener("click", withBusy(submitBtn, async () => {
    if (!nameInput.value.trim()) throw new Error("Enter a group name.");
    const groupId = await createGroup({
      name: nameInput.value,
      description: descInput.value,
      selfPhone: phoneInput.value,
      selfUpiId: upiInput.value,
      additionalMembers,
      currency: currencySelect.value || "INR"
    });
    showToast("Group created!", "success");
    close();
    if (onCreated) onCreated(groupId);
  }));

  close = openModal({ title: "Create Group", subtitle: "Starts in the current monthly accounting cycle", content: form });
}

export function openJoinGroupModal({ initialText = "", onJoined } = {}) {
  const input = h("textarea", {
    className: "textarea",
    placeholder: "Paste WhatsApp invite message, link, or Group ID…"
  }, initialText);
  const errorBox = h("div", { className: "inline-banner banner-deficit hidden" });
  const pasteBtn = h("button", {
    type: "button",
    className: "btn btn-outline btn-sm",
    onClick: async () => {
      try {
        const text = await navigator.clipboard.readText();
        input.value = text;
        errorBox.classList.add("hidden");
      } catch {
        showToast("Tap inside the box and paste manually.", "info");
      }
    }
  }, "Paste from Clipboard");
  const joinBtn = h("button", { type: "button", className: "btn btn-primary btn-full" }, "Join Group");
  let close = () => {};

  joinBtn.addEventListener("click", withBusy(joinBtn, async () => {
    errorBox.classList.add("hidden");
    const parsed = parseJoinInput(input.value);
    if (!parsed) {
      errorBox.textContent = "Paste a valid Pangu invite link, WhatsApp invite message, or Group ID.";
      errorBox.classList.remove("hidden");
      return;
    }
    await claimInvitedGroup(parsed.groupId);
    showToast("Joined group!", "success");
    close();
    if (onJoined) onJoined(parsed.groupId);
  }));

  close = openModal({
    title: "Join Group",
    subtitle: "Paste an invite link, full WhatsApp message, or Group ID",
    content: h("div", { className: "col-lg" },
      h("div", { className: "field" }, h("label", null, "Invite Link or Group ID"), input),
      h("div", { className: "row" }, pasteBtn),
      errorBox,
      joinBtn
    )
  });
}

export function openInviteGroupModal(group) {
  const inviteUrl = buildGroupInviteUrl(group.id);
  const message = buildGroupInviteMessage(group.name, inviteUrl, group.id);
  const copiedBanner = h("div", { className: "inline-banner banner-credit hidden" }, "Copied!");

  const flashCopied = (text) => {
    copiedBanner.textContent = text;
    copiedBanner.classList.remove("hidden");
    window.setTimeout(() => copiedBanner.classList.add("hidden"), 2500);
  };

  const content = h("div", { className: "col-lg" },
    copiedBanner,
    h("div", { className: "kpi-box" },
      h("div", { className: "kpi-label" }, "Invite Link"),
      h("div", { className: "body-sm", style: { wordBreak: "break-all", marginTop: "4px" } }, inviteUrl),
      h("button", {
        type: "button",
        className: "btn btn-tonal btn-sm",
        style: { marginTop: "8px" },
        onClick: async () => { await copyToClipboard(inviteUrl); flashCopied("Invite link copied!"); }
      }, "Copy Link")
    ),
    h("div", { className: "kpi-box" },
      h("div", { className: "kpi-label" }, "Group ID"),
      h("div", { className: "body-sm amount", style: { wordBreak: "break-all", marginTop: "4px" } }, group.id),
      h("button", {
        type: "button",
        className: "btn btn-outline btn-sm",
        style: { marginTop: "8px" },
        onClick: async () => { await copyToClipboard(group.id); flashCopied("Group ID copied!"); }
      }, "Copy ID")
    ),
    h("a", {
      href: buildWhatsAppUrl("", message),
      target: "_blank",
      rel: "noopener noreferrer",
      className: "btn btn-whatsapp btn-full"
    }, "Share via WhatsApp"),
    navigator.share ? h("button", {
      type: "button",
      className: "btn btn-primary btn-full",
      onClick: async () => {
        try { await navigator.share({ title: `Join ${group.name} on Pangu`, text: message, url: inviteUrl }); }
        catch { /* user cancelled */ }
      }
    }, "Share with other apps") : null
  );

  openModal({ title: `Invite to ${group.name}`, subtitle: "Friends can open this link in iOS Safari, Android, or Web", content });
}

export function openReasonModal({ title, subtitle = "", label = "Reason", placeholder = "Enter reason…", confirmText = "Confirm", danger = false, requireReason = true, onConfirm }) {
  const input = h("textarea", { className: "textarea", placeholder, maxlength: 300 });
  const btn = h("button", { type: "button", className: `btn ${danger ? "btn-danger" : "btn-primary"} btn-full` }, confirmText);
  let close = () => {};
  btn.addEventListener("click", withBusy(btn, async () => {
    const reason = input.value.trim();
    if (requireReason && !reason) throw new Error("Please enter a reason.");
    await onConfirm(reason);
    close();
  }));
  close = openModal({
    title,
    subtitle,
    content: h("div", { className: "col-lg" },
      h("div", { className: "field" }, h("label", null, label), input),
      btn
    )
  });
}

export function openExpenseModal({ group, existing = null, currentMemberId }) {
  const activeMembers = parsedMembers(group).filter((m) => m.active);
  const splitMembers = [...activeMembers];
  if (existing) {
    parsedMembers(group).forEach((m) => {
      if (!splitMembers.some((x) => x.memberId === m.memberId) && (m.memberId === existing.paidByMemberId || existing.splitsPaise?.[m.memberId] !== undefined)) {
        splitMembers.push(m);
      }
    });
  }

  let splitType = existing?.splitType || "EQUAL";
  const selectedIds = new Set(
    existing ? Object.keys(existing.splitsPaise || {}) : splitMembers.map((m) => m.memberId)
  );
  const exactValues = {};
  const pctValues = {};
  splitMembers.forEach((m) => {
    exactValues[m.memberId] = existing?.splitsPaise?.[m.memberId] ? toEditableRupees(existing.splitsPaise[m.memberId]) : "";
    if (existing?.splitType === "PERCENTAGE" && existing.amountPaise > 0 && existing.splitsPaise?.[m.memberId]) {
      pctValues[m.memberId] = ((existing.splitsPaise[m.memberId] / existing.amountPaise) * 100).toFixed(2).replace(/\.00$/, "");
    } else {
      pctValues[m.memberId] = "";
    }
  });

  const titleInput = h("input", { className: "input", placeholder: "e.g., Chai, D-Mart, Auto, EB Bill", value: existing?.title || "", maxlength: 120 });
  const amountInput = h("input", { className: "input", placeholder: "0.00", inputmode: "decimal", value: existing ? toEditableRupees(existing.amountPaise) : "" });
  let categoryManuallyPicked = Boolean(existing);
  const autoCatBadge = h("span", { className: "badge hidden", style: { marginLeft: "6px", fontSize: "10px", padding: "2px 6px" } }, "✨ Auto");
  const catSelect = h("select", { className: "select", onChange: () => { categoryManuallyPicked = true; autoCatBadge.classList.add("hidden"); } },
    EXPENSE_CATEGORIES.map((c) => h("option", { value: c, selected: (existing?.category || "Groceries") === c }, c))
  );
  const maybeAutoSuggestCategory = () => {
    if (categoryManuallyPicked) return;
    const hit = smartSuggestExpenseCategory(titleInput.value, notesInput.value);
    if (hit && EXPENSE_CATEGORIES.includes(hit)) {
      catSelect.value = hit;
      autoCatBadge.textContent = "✨ Auto";
      autoCatBadge.classList.remove("hidden");
    } else {
      autoCatBadge.classList.add("hidden");
    }
  };
  const payerSelect = h("select", { className: "select" },
    splitMembers.map((m) => h("option", { value: m.memberId, selected: (existing?.paidByMemberId || currentMemberId) === m.memberId }, m.name))
  );
  const todayStr = new Date(existing?.expenseDateMillis || Date.now()).toISOString().slice(0, 10);
  const dateInput = h("input", { className: "input", type: "date", value: todayStr });
  const notesInput = h("input", { className: "input", placeholder: "Optional note", value: existing?.notes || "", maxlength: 300 });
  const reasonInput = existing ? h("input", { className: "input", placeholder: "Why are you correcting this?", maxlength: 300 }) : null;

  const splitContainer = h("div", { className: "col" });
  const previewBanner = h("div", { className: "inline-banner banner-info" });
  const upiBanner = h("div", { className: "kpi-box hidden", style: { background: "var(--credit-bg, rgba(16,185,129,0.12))", borderColor: "var(--credit, #10b981)" } });
  const upiBannerPayLink = h("a", { className: "btn btn-outline btn-sm hidden", target: "_blank", rel: "noopener noreferrer" }, "Pay via UPI");
  const scannerPanel = h("div", { className: "kpi-box hidden col", style: { gap: "10px" } });
  const scanVideo = h("video", { autoplay: true, playsinline: true, muted: true, className: "hidden", style: { width: "100%", maxHeight: "220px", borderRadius: "14px", objectFit: "cover", background: "#000" } });
  const scanStatus = h("div", { className: "small muted hidden" });
  const pasteInput = h("input", { className: "input", placeholder: "upi://pay?pa=shop@okaxis&pn=TeaShop&am=120" });
  const fileInput = h("input", { type: "file", accept: "image/*", className: "hidden" });
  let scannedUpi = null;
  let activeStream = null;
  let scanTimer = null;

  function stopCameraScan() {
    if (scanTimer) { clearInterval(scanTimer); scanTimer = null; }
    if (activeStream) {
      activeStream.getTracks().forEach((t) => t.stop());
      activeStream = null;
    }
  }

  function refreshPayUpiLink() {
    if (!scannedUpi) {
      upiBannerPayLink.classList.add("hidden");
      return;
    }
    const amt = parseRupeesToPaise(amountInput.value);
    if (amt && amt > 0) {
      const ref = scannedUpi.transactionRef || `PGU${String(Date.now()).slice(-8)}`;
      upiBannerPayLink.href = buildUpiPayUrl({
        upiId: scannedUpi.upiId,
        payeeName: scannedUpi.payeeName || scannedUpi.upiId,
        amountPaise: amt,
        txnRef: ref,
        note: titleInput.value.trim() || scannedUpi.transactionNote || "Pangu expense"
      });
      upiBannerPayLink.textContent = `Pay ${formatInr(amt)} via UPI App`;
      upiBannerPayLink.classList.remove("hidden");
    } else {
      upiBannerPayLink.classList.add("hidden");
    }
  }

  let exactSelectedOrder = [...selectedIds];
  let exactResidualMemberId = (!existing && exactSelectedOrder.length >= 2)
    ? exactSelectedOrder[exactSelectedOrder.length - 1]
    : null;
  const exactInputRefs = new Map();
  const exactBadgeRefs = new Map();
  const exactCheckboxRefs = new Map();

  function applyExactResidual(targetTotalPaise) {
    if (!exactResidualMemberId || !exactSelectedOrder.includes(exactResidualMemberId)) return;
    if (!targetTotalPaise || targetTotalPaise <= 0) {
      exactValues[exactResidualMemberId] = "";
    } else {
      let otherSum = 0;
      for (const id of exactSelectedOrder) {
        if (id === exactResidualMemberId) continue;
        otherSum += parseRupeesToPaise(exactValues[id] || "0") || 0;
      }
      const residual = targetTotalPaise - otherSum;
      exactValues[exactResidualMemberId] = residual > 0 ? toEditableRupees(residual) : "";
    }
    const targetInput = exactInputRefs.get(exactResidualMemberId);
    if (targetInput && document.activeElement !== targetInput) {
      targetInput.value = exactValues[exactResidualMemberId] || "";
    }
  }

  function refreshExactBadges() {
    const hasTotal = (parseRupeesToPaise(amountInput.value) || 0) > 0;
    splitMembers.forEach((m) => {
      const badge = exactBadgeRefs.get(m.memberId);
      if (!badge) return;
      const show = hasTotal && exactSelectedOrder.includes(m.memberId) && exactResidualMemberId === m.memberId;
      badge.classList.toggle("hidden", !show);
    });
  }

  function computeCurrentSplits() {
    const amt = parseRupeesToPaise(amountInput.value);
    if (!amt || amt <= 0) {
      if (splitType === "EXACT") {
        let sum = 0;
        for (const id of exactSelectedOrder) {
          sum += parseRupeesToPaise(exactValues[id] || "0") || 0;
        }
        if (sum > 0) return { error: `Shares total ${formatInr(sum)} — enter total above or tap Use.`, sumPaise: sum };
      }
      return { error: "Enter a positive amount in ₹." };
    }
    try {
      if (splitType === "EQUAL") {
        const ids = [...selectedIds];
        if (ids.length === 0) return { error: "Select at least one member." };
        return { amt, splits: splitEqually(amt, ids) };
      }
      if (splitType === "EXACT") {
        const splits = {};
        let sum = 0;
        for (const m of splitMembers) {
          if (!exactSelectedOrder.includes(m.memberId)) continue;
          const val = parseRupeesToPaise(exactValues[m.memberId] || "0") || 0;
          if (val > 0) { splits[m.memberId] = val; sum += val; }
        }
        if (sum !== amt) {
          const diff = amt - sum;
          return {
            error: diff > 0
              ? `Remaining to allocate: ${formatInr(diff)} (${formatInr(sum)} / ${formatInr(amt)}).`
              : `Over by ${formatInr(-diff)} (${formatInr(sum)} / ${formatInr(amt)}).`
          };
        }
        return { amt, splits };
      }
      const pcts = {};
      splitMembers.forEach((m) => { if (String(pctValues[m.memberId] || "").trim()) pcts[m.memberId] = pctValues[m.memberId]; });
      return { amt, splits: splitByPercentages(amt, pcts) };
    } catch (e) {
      return { error: e.message };
    }
  }

  function updatePreview() {
    const res = computeCurrentSplits();
    if (res.error) {
      previewBanner.className = "inline-banner banner-amber";
      previewBanner.replaceChildren(h("span", null, res.error));
      if (res.sumPaise && res.sumPaise > 0) {
        previewBanner.appendChild(h("button", {
          type: "button",
          className: "btn btn-outline btn-sm",
          style: { marginLeft: "8px", minHeight: "36px", padding: "0 10px" },
          onClick: () => {
            amountInput.value = toEditableRupees(res.sumPaise);
            updatePreview();
          }
        }, `Use ${formatInr(res.sumPaise)}`));
      }
    } else {
      previewBanner.className = "inline-banner banner-credit";
      const ids = Object.keys(res.splits);
      const eachText = splitType === "EQUAL" && ids.length > 0
        ? ` · ~${formatInr(res.splits[ids[0]])} each`
        : "";
      previewBanner.textContent = `Balanced: ${ids.length} members · Total ${formatInr(res.amt)}${eachText}`;
    }
    refreshExactBadges();
    refreshPayUpiLink();
  }

  function renderSplitControls() {
    while (splitContainer.firstChild) splitContainer.removeChild(splitContainer.firstChild);
    exactInputRefs.clear();
    exactBadgeRefs.clear();
    exactCheckboxRefs.clear();

    if (splitType === "EQUAL") {
      splitMembers.forEach((m) => {
        const cb = h("input", {
          type: "checkbox",
          checked: selectedIds.has(m.memberId),
          onChange: () => {
            if (cb.checked) selectedIds.add(m.memberId);
            else if (selectedIds.size > 1) selectedIds.delete(m.memberId);
            else { cb.checked = true; return; }
            exactSelectedOrder = splitMembers.map((x) => x.memberId).filter((id) => selectedIds.has(id));
            updatePreview();
          }
        });
        splitContainer.appendChild(h("label", { className: "switch-row body-sm" }, h("span", null, m.name), cb));
      });
    } else if (splitType === "EXACT") {
      const table = h("div", { className: "split-table", "data-testid": "exact-split-table" },
        h("div", { className: "split-table-header" },
          h("span", null, "Member"),
          h("span", null, "Amount (₹)")
        )
      );
      splitMembers.forEach((m) => {
        const isIncluded = () => exactSelectedOrder.includes(m.memberId);
        const autoPill = h("span", { className: "split-auto-pill hidden" }, "Auto");
        const cb = h("input", {
          type: "checkbox",
          checked: isIncluded(),
          "aria-label": `Include ${m.name}`,
          onChange: () => {
            if (cb.checked) {
              if (!exactSelectedOrder.includes(m.memberId)) exactSelectedOrder.push(m.memberId);
              exactResidualMemberId = exactSelectedOrder.length >= 2 ? m.memberId : null;
              selectedIds.add(m.memberId);
              applyExactResidual(parseRupeesToPaise(amountInput.value));
            } else if (exactSelectedOrder.length > 1) {
              exactSelectedOrder = exactSelectedOrder.filter((id) => id !== m.memberId);
              selectedIds.delete(m.memberId);
              exactValues[m.memberId] = "";
              inp.value = "";
              if (exactResidualMemberId === m.memberId) {
                exactResidualMemberId = exactSelectedOrder.length >= 2
                  ? exactSelectedOrder[exactSelectedOrder.length - 1]
                  : null;
              }
              applyExactResidual(parseRupeesToPaise(amountInput.value));
            } else {
              cb.checked = true;
              return;
            }
            updatePreview();
          }
        });
        const inp = h("input", {
          className: "input split-amount-input",
          inputmode: "decimal",
          placeholder: "0",
          value: isIncluded() ? (exactValues[m.memberId] || "") : "",
          "data-testid": `exact-member-amount-${m.memberId}`,
          onInput: () => {
            if (!exactSelectedOrder.includes(m.memberId)) {
              exactSelectedOrder.push(m.memberId);
              selectedIds.add(m.memberId);
              cb.checked = true;
            }
            exactValues[m.memberId] = inp.value;
            if (exactResidualMemberId === m.memberId || exactResidualMemberId === null) {
              const blankCandidates = exactSelectedOrder.filter(
                (id) => id !== m.memberId && !String(exactValues[id] || "").trim()
              );
              exactResidualMemberId = blankCandidates.length > 0
                ? blankCandidates[blankCandidates.length - 1]
                : null;
            }
            applyExactResidual(parseRupeesToPaise(amountInput.value));
            updatePreview();
          }
        });
        exactInputRefs.set(m.memberId, inp);
        exactBadgeRefs.set(m.memberId, autoPill);
        exactCheckboxRefs.set(m.memberId, cb);
        table.appendChild(
          h("div", { className: "split-table-row" },
            h("div", { className: "split-member-cell" },
              cb,
              h("span", { className: "split-member-name body-sm" }, m.name),
              autoPill
            ),
            inp
          )
        );
      });
      splitContainer.appendChild(table);
      applyExactResidual(parseRupeesToPaise(amountInput.value));
    } else {
      const table = h("div", { className: "split-table" },
        h("div", { className: "split-table-header" },
          h("span", null, "Member"),
          h("span", null, "Share (%)")
        )
      );
      splitMembers.forEach((m) => {
        const inp = h("input", {
          className: "input split-amount-input",
          inputmode: "decimal",
          placeholder: "%",
          value: pctValues[m.memberId] || "",
          onInput: () => { pctValues[m.memberId] = inp.value; updatePreview(); }
        });
        table.appendChild(
          h("div", { className: "split-table-row" },
            h("span", { className: "split-member-name body-sm" }, m.name),
            inp
          )
        );
      });
      splitContainer.appendChild(table);
    }
    updatePreview();
  }

  const modeBtns = ["EQUAL", "EXACT", "PERCENTAGE"].map((mode) =>
    h("button", {
      type: "button",
      className: `chip${splitType === mode ? " active" : ""}`,
      onClick: () => {
        splitType = mode;
        if (mode === "EXACT" && !existing && !exactResidualMemberId && exactSelectedOrder.length >= 2) {
          exactResidualMemberId = exactSelectedOrder[exactSelectedOrder.length - 1];
        }
        modeBtns.forEach((b, i) => b.classList.toggle("active", ["EQUAL", "EXACT", "PERCENTAGE"][i] === mode));
        renderSplitControls();
      }
    }, mode === "PERCENTAGE" ? "Percent %" : mode.charAt(0) + mode.slice(1).toLowerCase())
  );

  amountInput.addEventListener("input", () => {
    if (splitType === "EXACT") {
      applyExactResidual(parseRupeesToPaise(amountInput.value));
    }
    updatePreview();
  });
  renderSplitControls();

  const requiresPeerApproval = Boolean(existing && Array.isArray(group.memberUids) && group.memberUids.length > 1);
  const submitBtn = h("button", { type: "button", className: "btn btn-primary btn-full" },
    existing ? (requiresPeerApproval ? "Submit Edit for Confirmation" : "Save Correction") : "Add Expense");
  let close = () => {};
  submitBtn.addEventListener("click", withBusy(submitBtn, async () => {
    const res = computeCurrentSplits();
    if (res.error) throw new Error(res.error);
    if (!titleInput.value.trim()) throw new Error("Enter an expense title.");
    if (existing) {
      if (!reasonInput.value.trim()) throw new Error("Correction reason is required for the audit log.");
      const out = await correctExpense(group.id, existing.id, {
        title: titleInput.value,
        category: catSelect.value,
        amountPaise: res.amt,
        paidByMemberId: payerSelect.value,
        splitType,
        splitsPaise: res.splits,
        notes: notesInput.value,
        reason: reasonInput.value
      });
      if (out?.applied === false) {
        showToast("Edit submitted for confirmation — expenses & balances unchanged until approved.", "success", 4000);
      } else {
        triggerPackFeedback("EXPENSE_UPDATED", null, false, `${titleInput.value.trim()} • ${formatMoney(res.amt, group.currency)}`);
        showToast("Expense corrected & audited!", "success");
      }
    } else {
      const parsedDate = new Date(`${dateInput.value}T12:00:00`).getTime();
      await createExpense(group.id, {
        title: titleInput.value,
        category: catSelect.value,
        amountPaise: res.amt,
        paidByMemberId: payerSelect.value,
        splitType,
        splitsPaise: res.splits,
        notes: notesInput.value,
        expenseDateMillis: Number.isNaN(parsedDate) ? Date.now() : parsedDate
      });
      triggerPackFeedback("EXPENSE_ADDED", null, false, `${titleInput.value.trim()} • ${formatMoney(res.amt, group.currency)}`);
      showToast("Expense added!", "success");
    }
    close();
  }));

  function applyScannedUpi(parsed) {
    stopCameraScan();
    scanVideo.classList.add("hidden");
    scannerPanel.classList.add("hidden");
    scannedUpi = parsed;

    if (parsed.amountPaise && parsed.amountPaise > 0) {
      amountInput.value = toEditableRupees(parsed.amountPaise);
    }
    if (!titleInput.value.trim()) {
      titleInput.value = parsed.suggestedTitle;
    }
    const suggestedCat = suggestUpiCategory(parsed, catSelect.value);
    if (EXPENSE_CATEGORIES.includes(suggestedCat)) {
      catSelect.value = suggestedCat;
    }
    if (parsed.suggestedNotes && !notesInput.value.toLowerCase().includes(parsed.upiId.toLowerCase())) {
      notesInput.value = notesInput.value.trim()
        ? `${notesInput.value.trim()} • ${parsed.suggestedNotes}`.slice(0, 280)
        : parsed.suggestedNotes;
    }

    while (upiBanner.firstChild) upiBanner.removeChild(upiBanner.firstChild);
    const statusLine = !parsed.isInr
      ? `Currency ${parsed.currency} detected — verify INR amount below.`
      : parsed.amountPaise
        ? `Amount captured: ${formatInr(parsed.amountPaise)}. Review split below.`
        : "No fixed amount in QR — enter the Amount Paid below to split with members.";
    upiBanner.appendChild(h("div", { className: "row-between" },
      h("div", null,
        h("div", { className: "body-sm", style: { fontWeight: "700" } }, `UPI Captured: ${parsed.payeeName || "Payee"}`),
        h("div", { className: "small amount muted" }, parsed.upiId)
      ),
      h("button", {
        type: "button",
        className: "btn btn-ghost btn-sm",
        onClick: () => { scannedUpi = null; upiBanner.classList.add("hidden"); refreshPayUpiLink(); }
      }, "Clear")
    ));
    upiBanner.appendChild(h("div", { className: "small", style: { marginTop: "6px" } }, statusLine));
    upiBanner.appendChild(h("div", { style: { marginTop: "8px" } }, upiBannerPayLink));
    upiBanner.classList.remove("hidden");
    updatePreview();
  }

  async function startCameraScan() {
    scanStatus.classList.add("hidden");
    if (!navigator.mediaDevices?.getUserMedia || !("BarcodeDetector" in globalThis)) {
      scanStatus.textContent = "Live camera QR scan isn't supported in this browser. Use QR Photo or paste the upi://pay link.";
      scanStatus.classList.remove("hidden");
      return;
    }
    try {
      stopCameraScan();
      activeStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } });
      scanVideo.srcObject = activeStream;
      scanVideo.classList.remove("hidden");
      const detector = new globalThis.BarcodeDetector({ formats: ["qr_code"] });
      scanTimer = setInterval(async () => {
        if (scanVideo.readyState < 2) return;
        try {
          const codes = await detector.detect(scanVideo);
          for (const c of codes) {
            const parsed = parseUpiQrPayload(c.rawValue);
            if (parsed) {
              applyScannedUpi(parsed);
              showToast("UPI QR captured!", "success");
              return;
            }
          }
        } catch { /* ignore transient frame error */ }
      }, 300);
    } catch {
      scanStatus.textContent = "Camera access denied or unavailable. Use QR Photo or paste the upi://pay link.";
      scanStatus.classList.remove("hidden");
    }
  }

  fileInput.addEventListener("change", async () => {
    const file = fileInput.files?.[0];
    if (!file) return;
    scanStatus.classList.add("hidden");
    try {
      const parsed = await scanUpiFromImageFile(file);
      applyScannedUpi(parsed);
      showToast("UPI QR captured from photo!", "success");
    } catch (err) {
      scanStatus.textContent = err?.message || "Could not read QR from photo.";
      scanStatus.classList.remove("hidden");
    } finally {
      fileInput.value = "";
    }
  });

  const scanToggleBtn = !existing ? h("button", {
    type: "button",
    className: "btn btn-tonal btn-sm",
    onClick: () => {
      const willOpen = scannerPanel.classList.contains("hidden");
      scannerPanel.classList.toggle("hidden", !willOpen);
      if (!willOpen) stopCameraScan();
    }
  }, "Scan UPI QR") : null;

  scannerPanel.appendChild(h("div", { className: "row-between" },
    h("div", { className: "small", style: { fontWeight: "700" } }, "Scan or Paste UPI QR"),
    h("button", { type: "button", className: "btn btn-ghost btn-sm", onClick: () => { stopCameraScan(); scanVideo.classList.add("hidden"); scannerPanel.classList.add("hidden"); } }, "Close")
  ));
  scannerPanel.appendChild(scanVideo);
  scannerPanel.appendChild(h("div", { className: "row-wrap" },
    h("button", { type: "button", className: "btn btn-primary btn-sm", onClick: startCameraScan }, "Live Camera"),
    h("button", { type: "button", className: "btn btn-outline btn-sm", onClick: () => fileInput.click() }, "QR Photo"),
    fileInput
  ));
  scannerPanel.appendChild(h("div", { className: "row" },
    pasteInput,
    h("button", {
      type: "button",
      className: "btn btn-outline btn-sm",
      onClick: () => {
        const parsed = parseUpiQrPayload(pasteInput.value);
        if (!parsed) {
          scanStatus.textContent = "Enter a valid upi://pay?... link or UPI ID (e.g., shop@okaxis).";
          scanStatus.classList.remove("hidden");
          return;
        }
        applyScannedUpi(parsed);
        showToast("UPI details captured!", "success");
      }
    }, "Apply")
  ));
  scannerPanel.appendChild(scanStatus);

  titleInput.addEventListener("input", () => { refreshPayUpiLink(); maybeAutoSuggestCategory(); });
  notesInput.addEventListener("input", maybeAutoSuggestCategory);

  close = openModal({
    title: existing ? "Correct Expense" : "Add Expense",
    subtitle: `${group.name} · ${formatCycleLabel(group.activeCycleId)}`,
    wide: true,
    onClose: () => stopCameraScan(),
    content: h("div", { className: "col-lg" },
      requiresPeerApproval ? h("div", { className: "inline-banner banner-amber" },
        "Shared group rule: Submitting an edit creates a pending confirmation request. Expenses and balances stay unchanged until confirmed by another member (original payer, group admin, or any other active member apart from you)."
      ) : null,
      scanToggleBtn ? h("div", { className: "row-between" },
        h("span", { className: "small muted" }, "Scan merchant UPI QR to auto-fill amount & split"),
        scanToggleBtn
      ) : null,
      !existing ? scannerPanel : null,
      !existing ? upiBanner : null,
      h("div", { className: "field" }, h("label", null, "Title *"), titleInput),
      h("div", { className: "grid-2" },
        h("div", { className: "field" }, h("label", null, "Amount (₹) *"), amountInput),
        h("div", { className: "field" }, h("label", { className: "row", style: { alignItems: "center", gap: "2px" } }, "Category", autoCatBadge), catSelect)
      ),
      h("div", { className: "grid-2" },
        h("div", { className: "field" }, h("label", null, "Paid By"), payerSelect),
        !existing ? h("div", { className: "field" }, h("label", null, "Date"), dateInput) : null
      ),
      h("div", { className: "field" },
        h("label", null, "Split Mode"),
        h("div", { className: "row-wrap" }, modeBtns)
      ),
      splitContainer,
      previewBanner,
      h("div", { className: "field" }, h("label", null, "Notes"), notesInput),
      reasonInput ? h("div", { className: "field" }, h("label", null, "Correction Reason *"), reasonInput) : null,
      submitBtn
    )
  });
}

export function openSettlementModal({ group, fromMember, toMember, expectedAmountPaise }) {
  const paidInput = h("input", { className: "input", inputmode: "decimal", value: toEditableRupees(expectedAmountPaise) });
  const methodSelect = h("select", { className: "select" },
    h("option", { value: "UPI" }, "UPI Transfer"),
    h("option", { value: "MANUAL" }, "Cash / Bank / Manual")
  );
  const upiInput = h("input", { className: "input", placeholder: "recipient@okaxis", value: toMember.upiId || "" });
  const txnInput = h("input", { className: "input", placeholder: "UPI Ref / UTR (optional)" });
  const noteInput = h("input", { className: "input", placeholder: "Optional note" });
  const banner = h("div", { className: "inline-banner banner-credit" });

  const updateVariance = () => {
    const actual = parseRupeesToPaise(paidInput.value) || 0;
    const v = computeSettlementVariance(expectedAmountPaise, actual);
    banner.textContent = v.previewBannerText;
    banner.className = `inline-banner ${v.varianceType === "EXACT" ? "banner-credit" : v.varianceType === "DEFICIT" ? "banner-deficit" : "banner-excess"}`;
  };
  paidInput.addEventListener("input", updateVariance);
  updateVariance();

  const upiBtn = h("button", {
    type: "button",
    className: "btn btn-outline btn-full",
    onClick: () => {
      const actual = parseRupeesToPaise(paidInput.value) || 0;
      if (!upiInput.value.trim()) { showToast("Enter payee UPI ID first.", "error"); return; }
      window.location.href = buildUpiPayUrl({
        upiId: upiInput.value,
        payeeName: toMember.name,
        amountPaise: actual,
        note: `Pangu ${group.name}`
      });
    }
  }, "Open UPI App");

  const saveBtn = h("button", { type: "button", className: "btn btn-primary btn-full" }, "Log as Pending Confirmation");
  let close = () => {};
  saveBtn.addEventListener("click", withBusy(saveBtn, async () => {
    const actual = parseRupeesToPaise(paidInput.value);
    if (!actual || actual <= 0) throw new Error("Enter a positive paid amount.");
    await initiateSettlement(group.id, {
      fromMemberId: fromMember.memberId,
      toMemberId: toMember.memberId,
      expectedAmountPaise,
      actualPaidPaise: actual,
      paymentMethod: methodSelect.value,
      upiId: upiInput.value,
      upiTxnId: txnInput.value,
      note: noteInput.value
    });
    showToast("Settlement logged! Waiting for confirmation.", "success");
    close();
  }));

  close = openModal({
    title: "Record Settlement",
    subtitle: `${fromMember.name} → ${toMember.name} · Expected ${formatInr(expectedAmountPaise)}`,
    content: h("div", { className: "col-lg" },
      h("div", { className: "grid-2" },
        h("div", { className: "field" }, h("label", null, "Actual Paid (₹) *"), paidInput),
        h("div", { className: "field" }, h("label", null, "Method"), methodSelect)
      ),
      banner,
      h("div", { className: "field" }, h("label", null, `${toMember.name}'s UPI ID`), upiInput),
      h("div", { className: "field" }, h("label", null, "Transaction / UTR ID"), txnInput),
      h("div", { className: "field" }, h("label", null, "Note"), noteInput),
      upiBtn,
      saveBtn
    )
  });
}

export function openConfirmSettlementModal({ group, settlement, fromName, toName }) {
  const paidInput = h("input", { className: "input", inputmode: "decimal", value: toEditableRupees(settlement.actualPaidPaise) });
  const noteInput = h("input", { className: "input", placeholder: "Confirmation note (optional)" });
  const banner = h("div", { className: "inline-banner banner-credit" });
  const update = () => {
    const val = parseRupeesToPaise(paidInput.value) || 0;
    const v = computeSettlementVariance(settlement.expectedAmountPaise, val);
    banner.textContent = v.previewBannerText;
    banner.className = `inline-banner ${v.varianceType === "EXACT" ? "banner-credit" : v.varianceType === "DEFICIT" ? "banner-deficit" : "banner-excess"}`;
  };
  paidInput.addEventListener("input", update);
  update();

  const btn = h("button", { type: "button", className: "btn btn-primary btn-full" }, "Confirm Receipt");
  let close = () => {};
  btn.addEventListener("click", withBusy(btn, async () => {
    const val = parseRupeesToPaise(paidInput.value);
    if (!val || val <= 0) throw new Error("Enter a positive confirmed amount.");
    await confirmSettlement(group.id, settlement.id, { actualPaidPaise: val, note: noteInput.value });
    triggerPackFeedback("SETTLEMENT_CONFIRMED", null, false, `${fromName} → ${toName} • ${formatMoney(val, group.currency)}`);
    showToast("Settlement confirmed!", "success");
    close();
  }));
  close = openModal({
    title: "Confirm Settlement",
    subtitle: `${fromName} → ${toName} · Ref ${settlement.upiTxnId}`,
    content: h("div", { className: "col-lg" },
      h("div", { className: "field" }, h("label", null, "Confirmed Amount (₹)"), paidInput),
      banner,
      h("div", { className: "field" }, h("label", null, "Note"), noteInput),
      btn
    )
  });
}

export function openCorrectSettlementModal({ group, settlement }) {
  const paidInput = h("input", { className: "input", inputmode: "decimal", value: toEditableRupees(settlement.actualPaidPaise) });
  const reasonInput = h("input", { className: "input", placeholder: "Reason for adjustment *" });
  const btn = h("button", { type: "button", className: "btn btn-primary btn-full" }, "Post Adjustment");
  let close = () => {};
  btn.addEventListener("click", withBusy(btn, async () => {
    const val = parseRupeesToPaise(paidInput.value);
    if (!val || val <= 0) throw new Error("Enter a positive amount.");
    await correctSettlement(group.id, settlement.id, val, reasonInput.value);
    showToast("Append-only correction posted!", "success");
    close();
  }));
  close = openModal({
    title: "Correct Settlement",
    subtitle: "Original record stays immutable; delta posts as an adjustment",
    content: h("div", { className: "col-lg" },
      h("div", { className: "field" }, h("label", null, "Corrected Amount (₹)"), paidInput),
      h("div", { className: "field" }, h("label", null, "Reason *"), reasonInput),
      btn
    )
  });
}

export function openMemberModal({ group, member = null }) {
  const nameInput = h("input", { className: "input", value: member?.name || "", placeholder: "Full name", maxlength: 60 });
  const phoneInput = h("input", { className: "input", value: member?.phone || "", placeholder: "+91 98765 43210", inputmode: "tel" });
  const emailInput = h("input", { className: "input", value: member?.email || "", placeholder: "friend@gmail.com", type: "email" });
  const upiInput = h("input", { className: "input", value: member?.upiId || "", placeholder: "friend@okaxis" });
  const btn = h("button", { type: "button", className: "btn btn-primary btn-full" }, member ? "Save Member" : "Add Member");
  let close = () => {};
  btn.addEventListener("click", withBusy(btn, async () => {
    const data = { name: nameInput.value, phone: phoneInput.value, email: emailInput.value, upiId: upiInput.value };
    if (member) {
      await updateGroupMember(group.id, member.memberId, data);
      showToast("Member updated!", "success");
    } else {
      await addGroupMember(group.id, data);
      showToast("Member added!", "success");
    }
    close();
  }));
  close = openModal({
    title: member ? "Edit Member Details" : "Add Member",
    subtitle: member ? `Member ID: ${member.memberId}` : "Email & phone prevent duplicate members",
    content: h("div", { className: "col-lg" },
      h("div", { className: "field" }, h("label", null, "Name *"), nameInput),
      h("div", { className: "field" }, h("label", null, "Email *"), emailInput),
      h("div", { className: "field" }, h("label", null, "Mobile (+91) *"), phoneInput),
      h("div", { className: "field" }, h("label", null, "UPI ID (optional)"), upiInput),
      btn
    )
  });
}

export function openCloseMonthModal({ group, summary, memberNames }) {
  const preview = buildCarryForwardSummaryBody(summary, memberNames);
  const isEarlyClose = compareCycles(summary.cycleId, currentCycleId()) >= 0;
  const btn = h("button", { type: "button", className: "btn btn-primary btn-full" }, `Close ${formatCycleLabel(summary.cycleId)} & Start ${formatCycleLabel(summary.nextCycleId)}`);
  let close = () => {};
  btn.addEventListener("click", withBusy(btn, async () => {
    await closeMonthAndCarryForward(group.id, summary.cycleId);
    showToast(`Rolled over to ${formatCycleLabel(summary.nextCycleId)}!`, "success");
    close();
  }));
  close = openModal({
    title: "Close Month & Carry Forward",
    subtitle: `${formatCycleLabel(summary.cycleId)} → ${formatCycleLabel(summary.nextCycleId)}`,
    content: h("div", { className: "col-lg" },
      isEarlyClose ? h("div", { className: "inline-banner banner-amber" },
        `Early Close Notice: ${formatCycleLabel(summary.cycleId)} has not ended on the calendar yet. New expenses dated this month will carry into ${formatCycleLabel(summary.nextCycleId)} as Late Entries. If closed accidentally, use Revert Close Month (2-member confirmation) before adding new entries.`
      ) : null,
      h("div", { className: "diff-box", style: { whiteSpace: "pre-wrap", fontSize: "13px" } }, preview),
      h("p", { className: "small muted", style: { margin: "0" } }, "Non-zero balances carry forward automatically as opening balances for the next month. Historical entries stay locked."),
      btn
    )
  });
}

export function openRevertCloseMonthModal({ group, targetCycleId, expenses = [], settlements = [], adjustments = [] }) {
  const targetLabel = formatCycleLabel(targetCycleId);
  const activeLabel = formatCycleLabel(group.activeCycleId);
  const isOwner = group.createdBy === auth.currentUser?.uid;
  const linkedCount = parsedMembers(group).filter((m) => m.active && m.uid).length;
  const counts = countActiveCycleEntries(group.activeCycleId, expenses, settlements, adjustments);

  const reasonInput = h("textarea", {
    className: "input",
    rows: 3,
    maxlength: 300,
    placeholder: "e.g. Closed accidentally before adding electricity bill or removing wrong Dec entry"
  });
  let close = () => {};

  const migrationSummaryParts = [];
  if (counts.expenses > 0) migrationSummaryParts.push(`${counts.expenses} expense(s)`);
  if (counts.settlements > 0) migrationSummaryParts.push(`${counts.settlements} settlement(s)`);
  if (counts.adjustments > 0) migrationSummaryParts.push(`${counts.adjustments} adjustment(s)`);

  const runRevert = (directOwnerRevert) => async () => {
    const executedNow = await requestRevertCloseMonth(group.id, targetCycleId, reasonInput.value, directOwnerRevert);
    if (executedNow) {
      triggerPackFeedback("MONTH_REVERTED", null, false, `${activeLabel} ↩ ${targetLabel}`);
      showToast(`Reopened ${targetLabel} & restored carry-forward balances!`, "success", 4200);
    } else {
      showToast("Revert request sent — posted in Group Chat for owner/member confirmation.", "success", 4200);
    }
    close();
  };

  let actionsBlock;
  if (isOwner && linkedCount > 1) {
    const ownerNowBtn = h("button", { type: "button", className: "btn btn-primary btn-full" }, `Revert Now (Owner)`);
    const sendReqBtn = h("button", { type: "button", className: "btn btn-outline btn-full" }, "Send Request to Members");
    ownerNowBtn.addEventListener("click", withBusy(ownerNowBtn, runRevert(true)));
    sendReqBtn.addEventListener("click", withBusy(sendReqBtn, runRevert(false)));
    actionsBlock = h("div", { className: "col", style: { gap: "8px" } }, ownerNowBtn, sendReqBtn);
  } else {
    const btn = h("button", { type: "button", className: "btn btn-primary btn-full" },
      linkedCount <= 1 ? `Revert Close Month (${targetLabel})` : "Send Revert Request");
    btn.addEventListener("click", withBusy(btn, runRevert(false)));
    actionsBlock = btn;
  }

  close = openModal({
    title: `Revert Close Month: ${targetLabel}`,
    subtitle: `${activeLabel} ↩ ${targetLabel}${isOwner ? " (Owner / Member Approval)" : " (Owner or Member Approval)"}`,
    content: h("div", { className: "col-lg" },
      migrationSummaryParts.length > 0
        ? h("div", { className: "inline-banner banner-amber" },
            `${activeLabel} currently has ${migrationSummaryParts.join(", ")}. Reverting will cleanly move them back into ${targetLabel} and fold any same-cycle reversals without losing data.`)
        : h("p", { className: "small muted", style: { margin: "0" } },
            `Reopens ${targetLabel} and removes the empty ${activeLabel} rollover snapshot so balances return strictly to ${targetLabel}.`),
      h("div", { className: "field" }, h("label", null, "Reason for reverting *"), reasonInput),
      actionsBlock
    )
  });
}

function buildBackupExportBox({ group, members = [], expenses = [], settlements = [], cycleId }) {
  const activeCycles = [...new Set((expenses || []).filter((e) => !e.deleted).map((e) => e.cycleId))].sort();
  let exportAll = false;
  const statusEl = h("span", { className: "small muted" },
    "Export a re-importable CSV before archiving or erasing so you can fix data and import it back cleanly.");
  const countLabel = () => (expenses || []).filter((e) => !e.deleted && (exportAll || e.cycleId === cycleId)).length;
  const exportBtn = h("button", { type: "button", className: "btn btn-outline btn-sm btn-full" },
    `Export Backup CSV (${countLabel()} txns)`);
  const box = h("div", { className: "card col", style: { gap: "8px", padding: "12px", background: "var(--surface-variant, rgba(148,163,184,0.12))" } });

  exportBtn.addEventListener("click", () => {
    try {
      const scope = exportAll ? null : cycleId;
      const csvText = buildReimportableCsv({
        groupName: group.name,
        currency: group.currency || "INR",
        cycleFilter: scope,
        members,
        expenses,
        settlements
      });
      const fileName = backupCsvFileName(group.name, scope);
      triggerCsvDownload(fileName, csvText);
      statusEl.textContent = `✓ Exported ${fileName} — edit in Excel/Sheets and re-import anytime.`;
      statusEl.style.color = "var(--credit, #059669)";
      box.style.background = "rgba(16, 185, 129, 0.12)";
      showToast(`Backup CSV saved: ${fileName}`, "success");
    } catch (err) {
      showToast(err?.message || "Could not export backup CSV.", "error");
    }
  });

  box.appendChild(statusEl);
  if (activeCycles.length > 1) {
    const curBtn = h("button", { type: "button", className: "btn btn-primary btn-sm" }, formatCycleLabel(cycleId));
    const allBtn = h("button", { type: "button", className: "btn btn-outline btn-sm" }, "All Months");
    const syncScope = () => {
      curBtn.className = `btn btn-sm ${!exportAll ? "btn-primary" : "btn-outline"}`;
      allBtn.className = `btn btn-sm ${exportAll ? "btn-primary" : "btn-outline"}`;
      exportBtn.textContent = `Export Backup CSV (${countLabel()} txns)`;
    };
    curBtn.addEventListener("click", () => { exportAll = false; syncScope(); });
    allBtn.addEventListener("click", () => { exportAll = true; syncScope(); });
    box.appendChild(h("div", { className: "grid-2" }, curBtn, allBtn));
  }
  box.appendChild(exportBtn);
  return box;
}

export function openOwnerArchiveFreshModal({ group, members = [], expenses = [], settlements = [], cycleId = group.activeCycleId, onArchived }) {
  const reasonInput = h("textarea", {
    className: "input",
    rows: 3,
    maxlength: 240,
    placeholder: "e.g. Settled old cycles & starting fresh 2027 clean slate"
  });
  const btn = h("button", { type: "button", className: "btn btn-primary btn-full" }, "Archive Old & Start Fresh (₹0.00)");
  let close = () => {};
  btn.addEventListener("click", withBusy(btn, async () => {
    const newGroupId = await ownerArchiveAndCreateFreshGroup(group.id, reasonInput.value);
    triggerPackFeedback("GROUP_RESET", null, false, `${group.name} • Fresh Copy`);
    showToast("Old group archived! Opened fresh ₹0.00 group.", "success", 4200);
    close();
    if (onArchived) onArchived(newGroupId);
  }));
  close = openModal({
    title: "Archive & Start Fresh Copy",
    subtitle: `${group.name} · Keeps old data archived safely`,
    content: h("div", { className: "col-lg" },
      h("div", { className: "inline-banner banner-info" },
        "Archives this group in read-only history and creates a brand-new ₹0.00 group keeping the same name, currency, and active members."),
      buildBackupExportBox({ group, members, expenses, settlements, cycleId }),
      h("div", { className: "field" }, h("label", null, "Reason *"), reasonInput),
      btn
    )
  });
}

export function openOwnerResetFreshModal({ group, members = [], expenses = [], settlements = [], cycleId = group.activeCycleId, onResetDone }) {
  const reasonInput = h("textarea", {
    className: "input",
    rows: 2,
    maxlength: 300,
    placeholder: "e.g. Clear test entries and start accurate balances"
  });
  const confirmInput = h("input", {
    className: "input",
    placeholder: "Type RESET to confirm erasing all entries",
    maxlength: 20
  });
  const btn = h("button", { type: "button", className: "btn btn-danger btn-full" }, "Erase & Reset to ₹0.00");
  let close = () => {};
  btn.addEventListener("click", withBusy(btn, async () => {
    if (String(confirmInput.value || "").trim().toUpperCase() !== "RESET") {
      throw new Error("Type RESET exactly to confirm erasing this group's entries.");
    }
    await ownerResetGroupFresh(group.id, reasonInput.value);
    triggerPackFeedback("GROUP_RESET", null, false, `${group.name} • ₹0.00`);
    showToast("Group reset cleanly to ₹0.00!", "success", 4200);
    close();
    if (onResetDone) onResetDone();
  }));
  close = openModal({
    title: "Erase & Reset Same Group",
    subtitle: `${group.name} · Resets cycles & balances to ₹0.00`,
    content: h("div", { className: "col-lg" },
      h("div", { className: "inline-banner banner-deficit" },
        "Warning: Permanently deletes all expenses, settlements, adjustments, and chat messages in this group, resets closed cycles, and sets every member's balance to ₹0.00 (Audit Log keeps a permanent GROUP_RESET entry)."),
      buildBackupExportBox({ group, members, expenses, settlements, cycleId }),
      h("div", { className: "field" }, h("label", null, "Reason *"), reasonInput),
      h("div", { className: "field" }, h("label", null, "Confirmation (type RESET) *"), confirmInput),
      btn
    )
  });
}

export function openImportCorrectedCsvModal({ group, csvText, onImportedNewGroup }) {
  let parsed;
  try {
    parsed = parseAndValidateCsv(csvText, group.name, { allowMissingContacts: true, allowMultiCycle: true });
  } catch (err) {
    showToast(err?.message || "Invalid CSV file.", "error", 5500);
    return;
  }
  const activeCycle = group.activeCycleId;
  const closedSet = new Set(group.closedCycles || []);
  const hasCycleMismatch = parsed.expenses.some(
    (e) => e.cycleId > activeCycle || (e.cycleId < activeCycle && !closedSet.has(e.cycleId))
  );
  const progressBar = h("div", { className: "bar-fill", style: { width: "0%" } });
  const progressWrap = h("div", { className: "col", style: { gap: "6px", display: "none" } },
    h("div", { className: "bar-track" }, progressBar),
    h("span", { className: "small muted" }, "Importing transactions…")
  );
  const intoCurrentBtn = !hasCycleMismatch
    ? h("button", { type: "button", className: "btn btn-primary btn-full" }, `Import Into "${group.name}"`)
    : null;
  const asNewBtn = h("button", { type: "button", className: "btn btn-outline btn-full" }, "Import As New Group");
  let close = () => {};

  const updateProgress = (done, total) => {
    progressWrap.style.display = "flex";
    const pct = total > 0 ? Math.round((done / total) * 100) : 0;
    progressBar.style.width = `${pct}%`;
    progressWrap.lastChild.textContent = `Importing ${done} / ${total} transaction(s)…`;
  };

  if (intoCurrentBtn) {
    intoCurrentBtn.addEventListener("click", withBusy(intoCurrentBtn, async () => {
      asNewBtn.disabled = true;
      const count = await importParsedCsvIntoExistingGroup(group, parsed, updateProgress);
      triggerPackFeedback("EXPENSE_ADDED", null, false, `${count} CSV txns imported`);
      showToast(`Imported ${count} corrected transaction(s) into ${group.name}!`, "success", 4500);
      close();
    }));
  }
  asNewBtn.addEventListener("click", withBusy(asNewBtn, async () => {
    if (intoCurrentBtn) intoCurrentBtn.disabled = true;
    const strictParsed = parseAndValidateCsv(csvText, group.name);
    const newGroupId = await importParsedCsvToFirestore(strictParsed, updateProgress);
    triggerPackFeedback("EXPENSE_ADDED", null, false, `${strictParsed.expenses.length} txns imported`);
    showToast(`Imported '${strictParsed.groupName}' as a new group!`, "success", 4500);
    close();
    if (onImportedNewGroup) onImportedNewGroup(newGroupId);
  }));

  close = openModal({
    title: "Import Corrected CSV",
    subtitle: `${parsed.expenses.length} txn(s) · ${formatMoney(parsed.totalPaise, group.currency)} · ${(parsed.distinctCycles || [parsed.cycleId]).join(", ")}`,
    content: h("div", { className: "col-lg" },
      h("p", { className: "small muted", style: { margin: "0" } },
        `Members in file: ${parsed.members.length}. Importing into "${group.name}" matches existing members automatically by email or name.`),
      hasCycleMismatch
        ? h("div", { className: "inline-banner banner-amber" },
            `Some rows are dated outside this group's open cycle (${activeCycle}). Import as a New Group instead, or update those dates in the CSV.`)
        : null,
      progressWrap,
      intoCurrentBtn,
      asNewBtn
    )
  });
}
