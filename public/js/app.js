import {
  PANGU_THEMES,
  PANGU_LAYOUTS,
  PANGU_THEME_PACKS,
  PANGU_CURRENCIES,
  PANGU_BILLING_ENFORCED,
  PANGU_PREMIUM_PRICE_LABEL,
  PANGU_WEB_VERSION,
  PANGU_WEB_URL,
  PANGU_RELEASE_URL,
  PANGU_CREATOR_EMAIL
} from "./firebase-config.js";
import {
  isPackSoundsEnabled,
  setPackSoundsEnabled,
  isPackVoiceEnabled,
  setPackVoiceEnabled,
  isPackEffectsEnabled,
  setPackEffectsEnabled,
  getPackVoiceLanguage,
  setPackVoiceLanguage,
  getPackVoiceStyle,
  setPackVoiceStyle,
  VOICE_LANGUAGES,
  VOICE_STYLES,
  voicePhraseFor,
  soundProfileFor,
  SOUND_PROFILE_LABELS,
  playPanguSound,
  playToggleChime,
  speakToggleCue,
  triggerPackFeedback
} from "./sound-engine.js";
import { formatInr, formatMoney, formatCycleLabel } from "./accounting.js";
import {
  h,
  clear,
  showToast,
  openModal,
  copyToClipboard,
  buildAppShareMessage,
  buildWhatsAppUrl,
  shareAppText,
  parseJoinInput,
  isIosSafari,
  isStandalonePwa,
  formatTimestamp,
  initials,
  emailAvatarGradient,
  isSafeAvatarDataUrl
} from "./dom.js";
import { openImageCropModal } from "./image-crop.js";
import { initPullToRefresh } from "./pull-to-refresh.js";
import {
  subscribeAuth,
  signInWithGoogle,
  signOutPangu,
  deletePanguAccount,
  ensureUserProfile,
  observeUserProfile,
  updateUserProfile,
  updateGroupCurrency,
  observeGroups,
  observeSubcollection,
  parsedMembers,
  parsedBalances,
  claimInvitedGroup,
  isAppOwnerEmail,
  observeMyPremiumRequest,
  submitPremiumRequest,
  observeAllPremiumRequests,
  observeAllUsersForOwner,
  reviewPremiumRequest,
  updateUserPlanByOwner,
  submitAnonymousFeedback,
  syncFromServer
} from "./repository.js";
import { openCreateGroupModal, openJoinGroupModal } from "./modals.js";
import { renderGroupDetailScreen } from "./views-group.js";
import {
  buildBlankTemplateCsv,
  triggerCsvDownload,
  parseAndValidateCsv,
  importParsedCsvToFirestore
} from "./csv-importer.js";
import {
  PANGU_SEASONAL_THEMES,
  resolveActiveTheme,
  applyThemeCssVars,
  loadThemeAdminConfig,
  saveThemeAdminConfig,
  formatDateWindow,
  getFestivalsForYear,
  formatCustomFestivalDate
} from "./themes.js";
import {
  mountStartupSplash,
  hasSplashBeenShown
} from "./startup-splash.js";
import {
  mountChangelogVideo,
  CHANGELOG_REEL_CHAPTERS
} from "./changelog-video.js";

const appRoot = document.getElementById("app");

const state = {
  authReady: false,
  user: null,
  profile: null,
  groups: [],
  activeTab: "home", // home | groups | activity | profile
  selectedGroupId: null,
  detailTab: "overview",
  viewingCycleId: null,
  navHistory: [],
  auditFilter: "ALL",
  groupSearch: "",
  theme: localStorage.getItem("pangu_theme") || "LIQUID_GLASS",
  layout: localStorage.getItem("pangu_layout") || "PILL_MODERN",
  themeMode: localStorage.getItem("pangu_theme_mode") || "FOLLOW_PHONE", // FOLLOW_PHONE | LIGHT | DARK | CUSTOM
  expensesByGroup: {},
  settlementsByGroup: {},
  adjustmentsByGroup: {},
  messagesByGroup: {},
  auditsByGroup: {},
  expenseChangeRequestsByGroup: {},
  pendingJoinGroupId: null,
  deferredInstallPrompt: null,
  swRegistered: false,
  feedbackCategory: "Good",
  feedbackRating: 5,
  feedbackDraft: "",
  feedbackSubmitting: false,
  showSoundControls: false,
  showTechDiagnostics: false,
  teaTapCount: 0,
  csvImportProgress: null,
  packCategory: "ALL",
  packSoundsEnabled: isPackSoundsEnabled(),
  packVoiceEnabled: isPackVoiceEnabled(),
  packEffectsEnabled: isPackEffectsEnabled(),
  packVoiceLanguage: getPackVoiceLanguage(),
  packVoiceStyle: getPackVoiceStyle(),
  availableUpdate: null,
  updateDismissed: false,
  profileSection: "MENU", // MENU | PERSONAL_INFO | OWNER_ADMIN | THEME_PACKS | SETTINGS | DIAGNOSTICS | UPDATE | WHATS_NEW | FEEDBACK
  groupThemeOverrides: (() => { try { return JSON.parse(localStorage.getItem("pangu_group_themes") || "{}"); } catch { return {}; } })(),
  groupLayoutOverrides: (() => { try { return JSON.parse(localStorage.getItem("pangu_group_layouts") || "{}"); } catch { return {}; } })(),
  myPremiumRequest: null,
  ownerRequests: [],
  ownerUsers: [],
  ownerTab: "overview",
  ownerSearch: "",
  seasonalConfig: loadThemeAdminConfig(),
  festivalCalendarYear: new Date().getFullYear(),
  festivalCalendarScope: "ALL",
  festivalCalendarOpen: false
};

let unsubProfile = null;
let unsubGroups = null;
let unsubMyReq = null;
let unsubOwnerReqs = null;
let unsubOwnerUsers = null;
const groupSubs = new Map();

function applyVisualStyle(themeId, layoutId) {
  const theme = PANGU_THEMES.find((t) => t.id === themeId) || PANGU_THEMES[0];
  const layout = PANGU_LAYOUTS.find((l) => l.id === layoutId) || PANGU_LAYOUTS[0];
  document.body.dataset.theme = theme.id;
  document.body.dataset.layout = layout.id;
  document.getElementById("meta-theme-color")?.setAttribute("content", theme.primary);
  document.getElementById("meta-apple-status-bar")?.setAttribute("content", theme.isDark ? "black-translucent" : "default");
}

function resolveSystemThemeId() {
  const prefersDark = window.matchMedia?.("(prefers-color-scheme: dark)")?.matches;
  return prefersDark ? "AURORA_GLASS" : "LIQUID_GLASS";
}

function applyThemeMode(mode) {
  state.themeMode = mode;
  try { localStorage.setItem("pangu_theme_mode", mode); } catch {}
  if (mode === "FOLLOW_PHONE") {
    applyVisualStyle(resolveSystemThemeId(), state.layout);
  } else if (mode === "LIGHT") {
    applyVisualStyle("LIQUID_GLASS", state.layout);
  } else if (mode === "DARK") {
    applyVisualStyle("AURORA_GLASS", state.layout);
  } else {
    applyVisualStyle(state.theme, state.layout);
  }
}

window.matchMedia?.("(prefers-color-scheme: dark)")?.addEventListener?.("change", () => {
  if (state.themeMode === "FOLLOW_PHONE" && !state.selectedGroupId) {
    applyVisualStyle(resolveSystemThemeId(), state.layout);
  }
});

function applyThemeAndLayout(themeId, layoutId) {
  const theme = PANGU_THEMES.find((t) => t.id === themeId) || PANGU_THEMES[0];
  const layout = PANGU_LAYOUTS.find((l) => l.id === layoutId) || PANGU_LAYOUTS[0];
  state.theme = theme.id;
  state.layout = layout.id;
  state.themeMode = "CUSTOM";
  localStorage.setItem("pangu_theme", theme.id);
  localStorage.setItem("pangu_layout", layout.id);
  localStorage.setItem("pangu_theme_mode", "CUSTOM");
  applyVisualStyle(theme.id, layout.id);
}

function saveGroupStyleOverride(groupId, themeId, layoutId) {
  if (themeId) state.groupThemeOverrides[groupId] = themeId;
  else delete state.groupThemeOverrides[groupId];
  if (layoutId) state.groupLayoutOverrides[groupId] = layoutId;
  else delete state.groupLayoutOverrides[groupId];
  try {
    localStorage.setItem("pangu_group_themes", JSON.stringify(state.groupThemeOverrides));
    localStorage.setItem("pangu_group_layouts", JSON.stringify(state.groupLayoutOverrides));
  } catch {}
  showToast(!themeId && !layoutId ? "Group reset to global style" : "Group style updated!", "success");
  render();
}

function openGroupStyleModal(group) {
  let chosenTheme = state.groupThemeOverrides[group.id] || "";
  let chosenLayout = state.groupLayoutOverrides[group.id] || "";
  let chosenCurrency = (group.currency || "INR").toUpperCase();
  let close = () => {};

  const body = h("div", { className: "col", style: { gap: "12px" } },
    h("span", { className: "small muted" }, "Customize this group's currency, colors and layout. Leave Theme/Layout on Default to follow your Profile theme."),
    h("div", { className: "col", style: { gap: "6px" } },
      h("strong", { className: "body-sm" }, "Group Currency"),
      h("div", { className: "row", style: { flexWrap: "wrap", gap: "6px" } },
        PANGU_CURRENCIES.map((c) => h("button", {
          type: "button",
          className: `chip${chosenCurrency === c.code ? " active" : ""}`,
          onClick: (e) => { chosenCurrency = c.code; e.currentTarget.parentElement.querySelectorAll(".chip").forEach((ch) => ch.classList.remove("active")); e.currentTarget.classList.add("active"); }
        }, `${c.symbol} ${c.code}`))
      )
    ),
    h("div", { className: "col", style: { gap: "6px" } },
      h("strong", { className: "body-sm" }, "Group Layout"),
      h("div", { className: "row", style: { flexWrap: "wrap", gap: "6px" } },
        h("button", {
          type: "button",
          className: `chip${!chosenLayout ? " active" : ""}`,
          onClick: (e) => { chosenLayout = ""; e.currentTarget.parentElement.querySelectorAll(".chip").forEach((c) => c.classList.remove("active")); e.currentTarget.classList.add("active"); }
        }, "Default"),
        PANGU_LAYOUTS.map((l) => h("button", {
          type: "button",
          className: `chip${chosenLayout === l.id ? " active" : ""}`,
          onClick: (e) => { chosenLayout = l.id; e.currentTarget.parentElement.querySelectorAll(".chip").forEach((c) => c.classList.remove("active")); e.currentTarget.classList.add("active"); }
        }, l.name))
      )
    ),
    h("div", { className: "col", style: { gap: "6px" } },
      h("strong", { className: "body-sm" }, "Group Theme Palette"),
      h("div", { className: "row", style: { flexWrap: "wrap", gap: "6px" } },
        h("button", {
          type: "button",
          className: `chip${!chosenTheme ? " active" : ""}`,
          onClick: (e) => { chosenTheme = ""; e.currentTarget.parentElement.querySelectorAll(".chip").forEach((c) => c.classList.remove("active")); e.currentTarget.classList.add("active"); }
        }, "Use Global Profile Theme"),
        PANGU_THEMES.map((t) => h("button", {
          type: "button",
          className: `chip${chosenTheme === t.id ? " active" : ""}`,
          onClick: (e) => { chosenTheme = t.id; e.currentTarget.parentElement.querySelectorAll(".chip").forEach((c) => c.classList.remove("active")); e.currentTarget.classList.add("active"); }
        },
          h("span", { style: { display: "inline-block", width: "10px", height: "10px", borderRadius: "50%", background: t.primary, marginRight: "6px" } }),
          t.name
        ))
      )
    ),
    h("div", { className: "row-between", style: { gap: "8px", marginTop: "6px" } },
      h("button", {
        type: "button",
        className: "btn btn-outline btn-sm",
        onClick: () => { saveGroupStyleOverride(group.id, "", ""); close(); }
      }, "Reset"),
      h("button", {
        type: "button",
        className: "btn btn-primary btn-sm",
        onClick: async () => {
          saveGroupStyleOverride(group.id, chosenTheme, chosenLayout);
          if (chosenCurrency !== (group.currency || "INR").toUpperCase()) {
            try {
              await updateGroupCurrency(group.id, chosenCurrency);
              showToast(`Currency updated to ${chosenCurrency}`, "success");
            } catch (err) {
              showToast(err?.message || "Could not update currency.", "error");
            }
          }
          close();
        }
      }, "Apply Style")
    )
  );
  close = openModal({ title: `Style & Currency · ${group.name}`, content: body });
}

function captureDeepLink() {
  if (window.location.pathname.startsWith("/join") || window.location.search.includes("groupId=")) {
    const parsed = parseJoinInput(window.location.href);
    if (parsed?.groupId) {
      state.pendingJoinGroupId = parsed.groupId;
    }
  }
  const hash = window.location.hash.replace("#", "");
  if (["home", "groups", "activity", "profile"].includes(hash)) {
    state.activeTab = hash;
  }
}

function getNavSnapshot() {
  return {
    activeTab: state.activeTab || "home",
    selectedGroupId: state.selectedGroupId || null,
    detailTab: state.detailTab || "overview",
    viewingCycleId: state.viewingCycleId || null,
    profileSection: state.profileSection || "MENU"
  };
}

function isSameNav(a, b) {
  return a.activeTab === b.activeTab
    && a.selectedGroupId === b.selectedGroupId
    && a.detailTab === b.detailTab
    && a.viewingCycleId === b.viewingCycleId
    && a.profileSection === b.profileSection;
}

function applyNavSnapshot(snap) {
  if (!snap) return;
  state.activeTab = snap.activeTab || "home";
  state.selectedGroupId = snap.selectedGroupId || null;
  state.detailTab = snap.detailTab || "overview";
  state.viewingCycleId = snap.viewingCycleId || null;
  state.profileSection = snap.profileSection || "MENU";
}

function navHashFor(snap) {
  if (snap.selectedGroupId) return `/#group/${encodeURIComponent(snap.selectedGroupId)}`;
  if (snap.activeTab === "profile" && snap.profileSection && snap.profileSection !== "MENU") {
    return `/#profile/${snap.profileSection.toLowerCase()}`;
  }
  return `/#${snap.activeTab || "home"}`;
}

function navigateTo(patch, { push = true } = {}) {
  const prev = getNavSnapshot();
  const next = {
    activeTab: patch.activeTab !== undefined ? patch.activeTab : prev.activeTab,
    selectedGroupId: patch.selectedGroupId !== undefined ? patch.selectedGroupId : prev.selectedGroupId,
    detailTab: patch.detailTab !== undefined ? patch.detailTab : prev.detailTab,
    viewingCycleId: patch.viewingCycleId !== undefined ? patch.viewingCycleId : prev.viewingCycleId,
    profileSection: patch.profileSection !== undefined ? patch.profileSection : prev.profileSection
  };
  if (isSameNav(prev, next)) return;
  if (push) {
    state.navHistory.push(prev);
    if (state.navHistory.length > 40) state.navHistory.shift();
  }
  applyNavSnapshot(next);
  try {
    if (push) window.history.pushState(next, "", navHashFor(next));
    else window.history.replaceState(next, "", navHashFor(next));
  } catch {}
  render();
  try { window.scrollTo({ top: 0, behavior: "instant" }); } catch { window.scrollTo(0, 0); }
}

function goBack() {
  if (state.navHistory.length > 0) {
    const prev = state.navHistory.pop();
    applyNavSnapshot(prev);
    try { window.history.replaceState(prev, "", navHashFor(prev)); } catch {}
    render();
    try { window.scrollTo({ top: 0, behavior: "instant" }); } catch { window.scrollTo(0, 0); }
    return;
  }
  if (state.selectedGroupId) {
    navigateTo({ selectedGroupId: null, detailTab: "overview", viewingCycleId: null }, { push: false });
    return;
  }
  if (state.activeTab === "profile" && state.profileSection !== "MENU") {
    navigateTo({ profileSection: "MENU" }, { push: false });
    return;
  }
  if (state.activeTab !== "home") {
    navigateTo({ activeTab: "home", selectedGroupId: null, profileSection: "MENU" }, { push: false });
  }
}

function goHome() {
  state.navHistory = [];
  const home = { activeTab: "home", selectedGroupId: null, detailTab: "overview", viewingCycleId: null, profileSection: "MENU" };
  applyNavSnapshot(home);
  try { window.history.replaceState(home, "", "/#home"); } catch {}
  render();
  try { window.scrollTo({ top: 0, behavior: "instant" }); } catch { window.scrollTo(0, 0); }
}

const PROFILE_SECTION_LABELS = {
  PERSONAL_INFO: "Personal Info",
  OWNER_ADMIN: "Owner Admin",
  THEME_PACKS: "Theme Packs",
  SETTINGS: "Settings",
  DIAGNOSTICS: "Diagnostics",
  UPDATE: "Update",
  WHATS_NEW: "What's New",
  FEEDBACK: "Feedback"
};

function getNavBreadcrumb(selectedGroup) {
  if (selectedGroup) {
    const tabMap = { overview: "Overview", activity: "Activity", members: "Member", chat: "Chat", chart: "Chart" };
    return `Groups › ${selectedGroup.name}${state.detailTab && state.detailTab !== "overview" ? ` › ${tabMap[state.detailTab] || ""}` : ""}`;
  }
  if (state.activeTab === "groups") return "Groups";
  if (state.activeTab === "activity") return "Audit Activity";
  if (state.activeTab === "profile") {
    if (state.profileSection && state.profileSection !== "MENU") {
      return `Profile › ${PROFILE_SECTION_LABELS[state.profileSection] || state.profileSection}`;
    }
    return "Profile";
  }
  return "";
}

window.addEventListener("popstate", (ev) => {
  if (ev.state && ev.state.activeTab) {
    if (state.navHistory.length > 0) state.navHistory.pop();
    applyNavSnapshot(ev.state);
    render();
    return;
  }
  const hash = window.location.hash.replace("#", "");
  if (["home", "groups", "activity", "profile"].includes(hash)) {
    applyNavSnapshot({ activeTab: hash, selectedGroupId: null, detailTab: "overview", viewingCycleId: null, profileSection: "MENU" });
    render();
  }
});

function cleanupUserSubscriptions() {
  if (unsubProfile) { unsubProfile(); unsubProfile = null; }
  if (unsubGroups) { unsubGroups(); unsubGroups = null; }
  if (unsubMyReq) { unsubMyReq(); unsubMyReq = null; }
  if (unsubOwnerReqs) { unsubOwnerReqs(); unsubOwnerReqs = null; }
  if (unsubOwnerUsers) { unsubOwnerUsers(); unsubOwnerUsers = null; }
  groupSubs.forEach((unsubs) => unsubs.forEach((fn) => fn()));
  groupSubs.clear();
  state.groups = [];
  state.expensesByGroup = {};
  state.settlementsByGroup = {};
  state.adjustmentsByGroup = {};
  state.messagesByGroup = {};
  state.auditsByGroup = {};
  state.expenseChangeRequestsByGroup = {};
  state.selectedGroupId = null;
  state.myPremiumRequest = null;
  state.ownerRequests = [];
  state.ownerUsers = [];
}

function syncGroupSubscriptions(groups) {
  const activeIds = new Set(groups.map((g) => g.id));
  for (const [gid, unsubs] of groupSubs.entries()) {
    if (!activeIds.has(gid)) {
      unsubs.forEach((fn) => fn());
      groupSubs.delete(gid);
      delete state.expensesByGroup[gid];
      delete state.settlementsByGroup[gid];
      delete state.adjustmentsByGroup[gid];
      delete state.messagesByGroup[gid];
      delete state.auditsByGroup[gid];
      delete state.expenseChangeRequestsByGroup[gid];
    }
  }
  for (const g of groups) {
    if (groupSubs.has(g.id)) continue;
    const onErr = (err) => console.warn("Listener warning:", g.id, err?.message);
    const unsubs = [
      observeSubcollection(g.id, "expenses", (items) => { state.expensesByGroup[g.id] = items; render(); }, onErr),
      observeSubcollection(g.id, "settlements", (items) => { state.settlementsByGroup[g.id] = items; render(); }, onErr),
      observeSubcollection(g.id, "adjustments", (items) => { state.adjustmentsByGroup[g.id] = items; render(); }, onErr),
      observeSubcollection(g.id, "messages", (items) => { state.messagesByGroup[g.id] = items; render(); }, onErr),
      observeSubcollection(g.id, "audit_logs", (items) => { state.auditsByGroup[g.id] = items; render(); }, onErr),
      observeSubcollection(g.id, "expense_change_requests", (items) => { state.expenseChangeRequestsByGroup[g.id] = items; render(); }, onErr)
    ];
    groupSubs.set(g.id, unsubs);
  }
}

async function handlePendingJoinIfReady() {
  const gid = state.pendingJoinGroupId;
  if (!gid || !state.user) return;
  state.pendingJoinGroupId = null;
  try {
    await claimInvitedGroup(gid);
    showToast("Joined group successfully!", "success");
    navigateTo({ selectedGroupId: gid, detailTab: "overview", viewingCycleId: null }, { push: false });
  } catch (err) {
    showToast(err?.message || "Could not join group.", "error", 4500);
    openJoinGroupModal({ initialText: gid, onJoined: (joinedId) => navigateTo({ selectedGroupId: joinedId, detailTab: "overview", viewingCycleId: null }) });
  }
}

function renderAuthScreen() {
  const signInBtn = h("button", {
    type: "button",
    className: "btn btn-primary btn-full",
    onClick: async () => {
      signInBtn.disabled = true;
      signInBtn.textContent = "Signing in…";
      try {
        await signInWithGoogle();
      } catch (err) {
        showToast(err?.message || "Google sign-in failed.", "error", 4500);
        signInBtn.disabled = false;
        signInBtn.textContent = "Continue with Google";
      }
    }
  }, "Continue with Google");

  const joinBanner = state.pendingJoinGroupId
    ? h("div", { className: "inline-banner banner-info", style: { marginBottom: "14px" } },
      "Sign in with Google to accept your Pangu group invitation.")
    : null;

  const iosHint = isIosSafari() && !isStandalonePwa()
    ? h("p", { className: "small muted", style: { marginTop: "14px" } },
      "iPhone tip: tap Share → Add to Home Screen to install Pangu free.")
    : null;

  return h("div", { className: "auth-screen" },
    h("div", { className: "auth-card" },
      h("img", { src: "/icons/icon-192.png", alt: "Pangu logo", className: "auth-logo" }),
      h("h1", null, "Pangu · பங்கு"),
      h("p", { className: "muted body-sm", style: { marginTop: "6px" } },
        "Shared group expenses, exact INR paise ledger & carry-forward settlements."),
      joinBanner,
      h("div", { className: "auth-features" },
        h("div", null, "✓ Same live groups & data as Android"),
        h("div", null, "✓ Equal, Exact & Percentage splits"),
        h("div", null, "✓ Variable UPI settlements & monthly rollover"),
        h("div", null, "✓ Free on iOS, Android & Desktop Web")
      ),
      signInBtn,
      state.pendingJoinGroupId ? h("a", {
        href: `pangu://join?groupId=${encodeURIComponent(state.pendingJoinGroupId)}`,
        className: "btn btn-outline btn-full",
        style: { marginTop: "10px" }
      }, "Open in Pangu Android App") : null,
      h("a", {
        href: PANGU_RELEASE_URL,
        target: "_blank",
        rel: "noopener noreferrer",
        className: "btn btn-ghost btn-full btn-sm",
        style: { marginTop: "8px" }
      }, "Download Android APK"),
      iosHint
    )
  );
}

function renderInstallBanner() {
  if (isStandalonePwa()) return null;
  if (state.deferredInstallPrompt) {
    return h("div", { className: "install-banner" },
      h("span", null, "Install Pangu on your home screen (free)"),
      h("button", {
        type: "button",
        className: "btn btn-primary btn-sm",
        onClick: async () => {
          state.deferredInstallPrompt.prompt();
          await state.deferredInstallPrompt.userChoice;
          state.deferredInstallPrompt = null;
          render();
        }
      }, "Install")
    );
  }
  if (isIosSafari()) {
    return h("div", { className: "install-banner" },
      h("span", null, "Install free on iPhone: tap Safari Share → Add to Home Screen")
    );
  }
  return null;
}

function computeUserNetBalance() {
  let owed = 0;
  let owe = 0;
  const pendingItems = [];
  for (const g of state.groups) {
    const me = parsedMembers(g).find((m) => m.active && m.uid === state.user.uid);
    const myBal = me ? (parsedBalances(g)[me.memberId] || 0) : 0;
    if (myBal > 0) owed += myBal;
    if (myBal < 0) owe += Math.abs(myBal);
    (state.settlementsByGroup[g.id] || [])
      .filter((s) => s.status === "PENDING_CONFIRMATION")
      .forEach((s) => pendingItems.push({ group: g, settlement: s }));
  }
  return { owed, owe, net: owed - owe, pendingItems };
}

function renderGroupCard(group) {
  const members = parsedMembers(group).filter((m) => m.active);
  const me = members.find((m) => m.uid === state.user.uid);
  const bal = me ? (parsedBalances(group)[me.memberId] || 0) : 0;
  const hasPhoto = isSafeAvatarDataUrl(group.photoDataUrl);
  return h("div", {
    className: "card card-interactive row-between",
    onClick: () => navigateTo({ selectedGroupId: group.id, detailTab: "overview", viewingCycleId: group.activeCycleId })
  },
    h("div", { className: "row", style: { minWidth: "0" } },
      hasPhoto
        ? h("div", { className: "group-avatar" }, h("img", { src: group.photoDataUrl, alt: `${group.name} photo`, className: "avatar-img" }))
        : h("div", { className: "avatar" }, initials(group.name)),
      h("div", { className: "col", style: { gap: "2px", minWidth: "0" } },
        h("strong", { style: { overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" } }, group.name),
        h("span", { className: "small muted" }, `${members.length} active · ${formatCycleLabel(group.activeCycleId)}`)
      )
    ),
    h("div", { className: "col", style: { alignItems: "flex-end", gap: "2px" } },
      h("span", { className: `amount ${bal > 0 ? "text-credit" : bal < 0 ? "text-deficit" : ""}` }, formatMoney(bal, group.currency, true)),
      h("span", { className: "small muted" }, bal > 0 ? "To receive" : bal < 0 ? "To pay" : "Settled")
    )
  );
}

function renderProfileCornerButton() {
  const displayName = state.profile?.displayName || state.user?.displayName || "Pangu";
  const email = state.user?.email || state.profile?.email || "";
  const photo = state.profile?.photoDataUrl;
  const hasPhoto = isSafeAvatarDataUrl(photo);
  return h("button", {
    type: "button",
    className: "profile-corner-btn",
    "aria-label": "Open Profile",
    title: displayName,
    onClick: () => navigateTo({ activeTab: "profile", selectedGroupId: null, profileSection: "MENU" })
  },
    hasPhoto
      ? h("span", { className: "profile-corner-avatar", style: { overflow: "hidden", padding: "0" } },
          h("img", { src: photo, alt: displayName, className: "avatar-img" }))
      : h("span", {
          className: "profile-corner-avatar",
          style: { background: emailAvatarGradient(email || displayName), color: "#ffffff", borderColor: "rgba(255,255,255,0.45)" }
        }, initials(displayName))
  );
}

function getProfileDaysLeft(profile) {
  if (!profile || profile.isFounder || profile.planStatus === "LIFETIME" || profile.planTier !== "PREMIUM") return null;
  const ms = profile.planExpiresAt?.toMillis?.() || (profile.planExpiresAt?.seconds ? profile.planExpiresAt.seconds * 1000 : null);
  if (!ms) return null;
  return Math.ceil((ms - Date.now()) / 86400000);
}

function renderHomeTab() {
  const { owed, owe, net, pendingItems } = computeUserNetBalance();
  const activeSeasonal = resolveActiveTheme(new Date(), state.seasonalConfig);
  applyThemeCssVars(activeSeasonal);
  const daysLeft = getProfileDaysLeft(state.profile);
  const expiryMs = state.profile?.planExpiresAt?.toMillis?.() || (state.profile?.planExpiresAt?.seconds ? state.profile.planExpiresAt.seconds * 1000 : null);
  const expiryDateStr = expiryMs ? new Date(expiryMs).toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" }) : "";

  return h("div", { className: "col-lg" },
    renderInstallBanner(),
    h("div", { className: "row-between" },
      h("div", { className: "col", style: { gap: "2px", minWidth: "0", flex: "1" } },
        h("span", { className: "small muted" }, "Welcome back"),
        h("h1", { style: { overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" } }, state.profile?.displayName || state.user.displayName || "Pangu Member")
      ),
      h("div", { className: "row", style: { gap: "6px" } },
        h("span", { className: "badge" }, `v${PANGU_WEB_VERSION}`),
        renderProfileCornerButton()
      )
    ),
    activeSeasonal.id !== "doomsday"
      ? h("div", { className: "seasonal-greeting-pill" },
          h("span", { className: "seasonal-dot" }),
          h("div", { className: "col", style: { gap: "1px", minWidth: "0" } },
            h("span", { className: "small", style: { color: "var(--accent-primary)", fontWeight: "800", letterSpacing: "0.06em", textTransform: "uppercase" } }, activeSeasonal.badgeLabel),
            h("span", { className: "body-sm", style: { fontWeight: "600", color: "var(--greeting-text)" } }, activeSeasonal.greetingText),
            activeSeasonal.tamilGreeting
              ? h("span", { className: "small", style: { opacity: "0.8", color: "var(--greeting-text)" } }, activeSeasonal.tamilGreeting)
              : null
          )
        )
      : null,
    daysLeft !== null && daysLeft <= 7 ? h("div", { className: `card ${daysLeft <= 0 ? "card-deficit" : "card-warn"} row-between`, style: { gap: "10px", alignItems: "center" } },
      h("div", { className: "col", style: { gap: "2px" } },
        h("strong", null, daysLeft <= 0 ? "Pangu Pro expired" : (daysLeft === 1 ? "Pangu Pro expires tomorrow" : `Pangu Pro expires in ${daysLeft} days`)),
        h("span", { className: "small muted" }, expiryDateStr ? `Plan end date: ${expiryDateStr} · Open Profile to renew` : "Open Profile → Plan to renew.")
      ),
      h("button", { type: "button", className: "btn btn-tonal btn-sm", onClick: () => navigateTo({ activeTab: "profile", selectedGroupId: null, profileSection: "PERSONAL_INFO" }) }, "Renew")
    ) : null,
    h("div", { className: "seasonal-hero col" },
      h("div", { className: `seasonal-overlay ${activeSeasonal.overlayEffect || "none"}` }),
      h("span", { className: "small", style: { opacity: "0.88", fontWeight: "700", letterSpacing: "0.04em" } }, "NET BALANCE ACROSS GROUPS"),
      h("div", { className: "amount-lg", style: { color: "#ffffff" } }, formatInr(net, true)),
      h("div", { className: "grid-2", style: { marginTop: "8px", gap: "10px" } },
        h("div", { className: "seasonal-stat-box" },
          h("div", { className: "small", style: { color: "#e2e8f0" } }, "You're owed"),
          h("strong", { className: "amount", style: { color: "#6ee7b7" } }, formatInr(owed))
        ),
        h("div", { className: "seasonal-stat-box" },
          h("div", { className: "small", style: { color: "#e2e8f0" } }, "You owe"),
          h("strong", { className: "amount", style: { color: "#fde68a" } }, formatInr(owe))
        )
      )
    ),
    h("div", { className: "grid-2" },
      h("button", {
        type: "button",
        className: "btn btn-primary",
        onClick: () => openCreateGroupModal({ userProfile: state.profile, onCreated: (id) => navigateTo({ selectedGroupId: id, detailTab: "overview", viewingCycleId: null }) })
      }, "+ Create Group"),
      h("button", {
        type: "button",
        className: "btn btn-tonal",
        onClick: () => openJoinGroupModal({ onJoined: (id) => navigateTo({ selectedGroupId: id, detailTab: "overview", viewingCycleId: null }) })
      }, "Join Group")
    ),
    pendingItems.length > 0 ? h("div", { className: "card card-warn col" },
      h("strong", null, `${pendingItems.length} settlement${pendingItems.length === 1 ? "" : "s"} awaiting confirmation`),
      pendingItems.slice(0, 3).map(({ group, settlement }) => h("button", {
        type: "button",
        className: "btn btn-outline btn-sm btn-full",
        onClick: () => navigateTo({ selectedGroupId: group.id, detailTab: "activity", viewingCycleId: group.activeCycleId })
      }, `${group.name}: ${formatInr(settlement.actualPaidPaise)} (Review)`))
    ) : null,
    h("div", { className: "row-between" },
      h("h2", null, `Active Groups (${state.groups.length})`),
      h("button", { type: "button", className: "btn btn-ghost btn-sm", onClick: () => navigateTo({ activeTab: "groups", selectedGroupId: null }) }, "See all")
    ),
    state.groups.length === 0
      ? h("div", { className: "card empty-state" }, "No groups yet. Create one or join with an invite link.")
      : state.groups.slice(0, 5).map(renderGroupCard)
  );
}

function renderGroupsTab() {
  const search = h("input", {
    className: "input",
    placeholder: "Search groups…",
    value: state.groupSearch,
    onInput: () => { state.groupSearch = search.value; renderGroupsList(); }
  });
  const listWrap = h("div", { className: "col" });

  function renderGroupsList() {
    clear(listWrap);
    const q = state.groupSearch.trim().toLowerCase();
    const filtered = state.groups.filter((g) => !q || g.name.toLowerCase().includes(q));
    if (filtered.length === 0) {
      listWrap.appendChild(h("div", { className: "card empty-state" }, "No matching groups."));
      return;
    }
    filtered.forEach((g) => listWrap.appendChild(renderGroupCard(g)));
  }
  renderGroupsList();

  return h("div", { className: "col-lg" },
    h("div", { className: "row-between" },
      h("h1", null, "Groups"),
      h("div", { className: "row", style: { gap: "6px" } },
        h("button", { type: "button", className: "btn btn-tonal btn-sm", onClick: () => openJoinGroupModal({ onJoined: (id) => navigateTo({ selectedGroupId: id, detailTab: "overview", viewingCycleId: null }) }) }, "Join"),
        h("button", { type: "button", className: "btn btn-primary btn-sm", onClick: () => openCreateGroupModal({ userProfile: state.profile, onCreated: (id) => navigateTo({ selectedGroupId: id, detailTab: "overview", viewingCycleId: null }) }) }, "+ Create"),
        renderProfileCornerButton()
      )
    ),
    search,
    listWrap
  );
}

function renderActivityTab() {
  const all = [];
  for (const g of state.groups) {
    (state.auditsByGroup[g.id] || []).forEach((log) => all.push({ group: g, log }));
  }
  all.sort((a, b) => (b.log.timestamp?.toMillis?.() || 0) - (a.log.timestamp?.toMillis?.() || 0));

  const filtered = all.filter(({ log }) => {
    if (state.auditFilter === "CORRECTIONS") return [
      "EXPENSE_CORRECTED",
      "EXPENSE_DELETED",
      "EXPENSE_CHANGE_REQUESTED",
      "EXPENSE_CHANGE_APPROVED",
      "EXPENSE_CHANGE_REJECTED",
      "EXPENSE_CHANGE_CANCELLED",
      "SETTLEMENT_UPDATED"
    ].includes(log.actionType);
    if (state.auditFilter === "SETTLEMENTS") return ["SETTLEMENT_INITIATED", "SETTLEMENT_CONFIRMED", "SETTLEMENT_UPDATED"].includes(log.actionType);
    if (state.auditFilter === "ROLLOVERS") return ["MONTHLY_ROLLOVER", "MONTHLY_ROLLOVER_REVERTED"].includes(log.actionType);
    return true;
  });

  return h("div", { className: "col-lg" },
    h("div", { className: "row-between" },
      h("div", { className: "col", style: { gap: "2px", minWidth: "0", flex: "1" } },
        h("h1", null, "Audit Activity"),
        h("span", { className: "small muted" }, "Immutable Before → After ledger trail across all groups")
      ),
      renderProfileCornerButton()
    ),
    h("div", { className: "scroll-x" },
      [
        ["ALL", `All (${all.length})`],
        ["CORRECTIONS", "Corrections"],
        ["SETTLEMENTS", "Settlements"],
        ["ROLLOVERS", "Rollovers"]
      ].map(([id, label]) => h("button", {
        type: "button",
        className: `chip${state.auditFilter === id ? " active" : ""}`,
        onClick: () => { state.auditFilter = id; render(); }
      }, label))
    ),
    filtered.length === 0
      ? h("div", { className: "card empty-state body-sm" }, "No audit events match this filter yet.")
      : filtered.slice(0, 80).map(({ group, log }) => h("div", { className: "card col" },
        h("div", { className: "row-between" },
          h("span", { className: "badge" }, log.actionType.replace(/_/g, " ")),
          h("span", { className: "small muted" }, formatTimestamp(log.timestamp))
        ),
        h("strong", null, `${group.name} · ${log.targetLabel}`),
        h("span", { className: "small muted" }, `By ${log.actorName}: ${log.reason}`),
        (Object.keys(log.beforeState || {}).length || Object.keys(log.afterState || {}).length)
          ? h("div", { className: "diff-box" },
            Object.keys(log.beforeState || {}).length
              ? h("div", null, h("strong", null, "Before: "), JSON.stringify(log.beforeState)) : null,
            Object.keys(log.afterState || {}).length
              ? h("div", null, h("strong", null, "After: "), JSON.stringify(log.afterState)) : null
          ) : null
      ))
  );
}

function renderProfileMenuRow({ icon, title, subtitle, badge = null, destructive = false, onClick }) {
  return h("button", {
    type: "button",
    className: `profile-menu-row${destructive ? " destructive" : ""}`,
    onClick
  },
    h("span", { className: `profile-menu-icon${destructive ? " destructive" : ""}` }, icon),
    h("div", { className: "col", style: { gap: "2px", minWidth: "0", flex: "1", textAlign: "left" } },
      h("div", { className: "row", style: { gap: "6px" } },
        h("strong", { className: "body-sm" }, title),
        badge ? h("span", { className: "badge" }, badge) : null
      ),
      h("span", { className: "small muted", style: { overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" } }, subtitle)
    ),
    h("span", { className: "profile-menu-chevron" }, "›")
  );
}

function renderProfileSubHeader(title, subtitle) {
  return h("div", { className: "col", style: { gap: "2px", minWidth: "0" } },
    h("h1", { style: { fontSize: "22px", margin: "0" } }, title),
    h("span", { className: "small muted" }, subtitle)
  );
}

function renderProfileTab() {
  const sec = state.profileSection || "MENU";
  const displayName = state.profile?.displayName || state.user.displayName || "Member";
  const email = state.user.email || state.profile?.email || "";
  const isOwner = isAppOwnerEmail(email);
  const myPhoto = state.profile?.photoDataUrl;
  const hasPhoto = isSafeAvatarDataUrl(myPhoto);
  const myReq = state.myPremiumRequest;
  const pendingReqCount = (state.ownerRequests || []).filter((r) => r.status === "PENDING").length;
  const planBadge = isOwner
    ? "OWNER · FULL ACCESS"
    : state.profile?.isFounder
      ? "FOUNDER"
      : myReq?.status === "PENDING"
        ? "REQUEST PENDING"
        : (!PANGU_BILLING_ENFORCED ? "FREE BETA" : (state.profile?.planTier === "PREMIUM" ? "PRO ACTIVE" : "FREE PLAN"));

  const photoInput = h("input", {
    type: "file",
    accept: "image/*",
    style: { display: "none" },
    onChange: async (ev) => {
      const file = ev.target.files?.[0];
      ev.target.value = "";
      if (!file) return;
      try {
        const dataUrl = await openImageCropModal(file, { title: "Crop Profile Photo", shape: "circle" });
        if (!dataUrl) return;
        await updateUserProfile(state.user.uid, { photoDataUrl: dataUrl });
        showToast("Profile photo updated!", "success");
      } catch (err) {
        showToast(err?.message || "Could not update photo.", "error");
      }
    }
  });

  if (sec === "MENU") {
    return h("div", { className: "col-lg" },
      photoInput,
      h("h1", null, "Profile"),
      h("div", { className: "card row", style: { gap: "14px", alignItems: "center" } },
        h("button", {
          type: "button",
          className: "profile-avatar-btn",
          title: "Change profile picture",
          "aria-label": "Change profile picture",
          onClick: () => photoInput.click()
        },
          hasPhoto
            ? h("img", { src: myPhoto, alt: displayName, className: "avatar-img" })
            : h("span", {
                className: "profile-avatar-lg",
                style: { background: emailAvatarGradient(email || displayName), color: "#ffffff" }
              }, initials(displayName)),
          h("span", { className: "profile-avatar-badge" }, "📷")
        ),
        h("div", { className: "col", style: { gap: "3px", minWidth: "0", flex: "1" } },
          h("strong", { style: { fontSize: "17px" } }, displayName),
          email ? h("span", { className: "small muted", style: { overflow: "hidden", textOverflow: "ellipsis" } }, email) : null,
          h("div", { className: "row", style: { gap: "6px", flexWrap: "wrap" } },
            h("span", { className: "badge" }, planBadge),
            h("span", { className: "small muted" }, `v${PANGU_WEB_VERSION}`)
          )
        )
      ),
      h("div", { className: "col", style: { gap: "10px" } },
        isOwner ? renderProfileMenuRow({
          icon: "🛡️",
          title: "Owner Admin Console",
          subtitle: "Approve, grant or revoke Premium requests",
          badge: pendingReqCount > 0 ? String(pendingReqCount) : "OWNER",
          onClick: () => navigateTo({ profileSection: "OWNER_ADMIN" })
        }) : null,
        renderProfileMenuRow({
          icon: "👤",
          title: "Personal Info",
          subtitle: "Photo, name, email, mobile, UPI ID & Pangu Plan",
          onClick: () => navigateTo({ profileSection: "PERSONAL_INFO" })
        }),
        renderProfileMenuRow({
          icon: "✨",
          title: "Theme Packs",
          subtitle: `${PANGU_THEME_PACKS.length} 1-tap theme packs, palettes & fonts`,
          onClick: () => navigateTo({ profileSection: "THEME_PACKS" })
        }),
        renderProfileMenuRow({
          icon: "⚙",
          title: "Settings",
          subtitle: "Share app links, CSV bulk import & credits",
          onClick: () => navigateTo({ profileSection: "SETTINGS" })
        }),
        renderProfileMenuRow({
          icon: "🛠",
          title: "Developer Diagnostics",
          subtitle: "Quick sync health & cache status",
          onClick: () => navigateTo({ profileSection: "DIAGNOSTICS" })
        }),
        renderProfileMenuRow({
          icon: "⬇",
          title: "Update",
          subtitle: `Pangu Web PWA v${PANGU_WEB_VERSION}`,
          badge: state.availableUpdate ? "NEW" : null,
          onClick: () => navigateTo({ profileSection: "UPDATE" })
        }),
        renderProfileMenuRow({
          icon: "🆕",
          title: "What's New",
          subtitle: "Recent releases & changelog archive",
          onClick: () => navigateTo({ profileSection: "WHATS_NEW" })
        }),
        renderProfileMenuRow({
          icon: "✉",
          title: "Feedback",
          subtitle: "Submit anonymous feedback or ideas",
          onClick: () => navigateTo({ profileSection: "FEEDBACK" })
        }),
        h("div", { style: { height: "4px" } }),
        renderProfileMenuRow({
          icon: "↪",
          title: "Sign Out",
          subtitle: "Sign out of your Google account on this device",
          onClick: async () => { await signOutPangu(); }
        }),
        renderProfileMenuRow({
          icon: "🗑",
          title: "Delete Account",
          subtitle: "Permanently remove your login and profile data",
          destructive: true,
          onClick: async () => {
            const answer = window.prompt("Type DELETE to permanently remove your Pangu login and personal profile (shared group history stays intact):");
            if (String(answer || "").trim().toUpperCase() !== "DELETE") {
              if (answer !== null) showToast("Deletion cancelled — type DELETE exactly.");
              return;
            }
            try {
              await deletePanguAccount();
              showToast("Account deleted.", "success");
            } catch (err) {
              showToast(err?.message || "Could not delete account.", "error", 5500);
            }
          }
        })
      )
    );
  }

  const nameInp = h("input", { className: "input", value: state.profile?.displayName || state.user.displayName || "" });
  const phoneInp = h("input", { className: "input", value: state.profile?.phone || "", placeholder: "+91 98765 43210", inputmode: "tel" });
  const upiInp = h("input", { className: "input", value: state.profile?.upiId || "", placeholder: "yourname@okaxis" });
  const saveBtn = h("button", {
    type: "button",
    className: "btn btn-primary btn-full",
    onClick: async () => {
      saveBtn.disabled = true;
      try {
        await updateUserProfile(state.user.uid, { displayName: nameInp.value, phone: phoneInp.value, upiId: upiInp.value });
        showToast("Profile & UPI ID saved!", "success");
      } catch (err) {
        showToast(err?.message || "Could not save profile.", "error");
      } finally {
        saveBtn.disabled = false;
      }
    }
  }, "Save Profile & UPI ID");

  const openRequestPremiumModal = () => {
    let close = () => {};
    const noteInp = h("textarea", {
      className: "input",
      rows: 3,
      maxLength: 300,
      placeholder: "Optional note (e.g. Testing group)"
    });
    const sendBtn = h("button", {
      type: "button",
      className: "btn btn-primary btn-full",
      onClick: async () => {
        sendBtn.disabled = true;
        try {
          await submitPremiumRequest({ displayName, email, note: noteInp.value });
          showToast("Premium request sent to owner!", "success");
          close();
        } catch (err) {
          showToast(err?.message || "Could not send request.", "error");
          sendBtn.disabled = false;
        }
      }
    }, "Send Request");
    close = openModal({
      title: "Request Premium Access",
      subtitle: "Testing mode — no payment charged. Goes to the app owner for manual approval.",
      content: h("div", { className: "col", style: { gap: "10px" } }, noteInp, sendBtn)
    });
  };

  const openGrantDateModal = ({ userId, displayName, email, isFromRequest = false, initialFromMs = Date.now(), initialToMs = Date.now() + 90 * 86400000 }) => {
    const toIso = (ms) => new Date(ms).toISOString().slice(0, 10);
    const fromInp = h("input", { type: "date", className: "input", value: toIso(initialFromMs) });
    const toInp = h("input", { type: "date", className: "input", value: toIso(initialToMs) });
    let close = () => {};
    const saveBtn = h("button", {
      type: "button",
      className: "btn btn-primary btn-full",
      onClick: async () => {
        const startsAtMs = new Date(`${fromInp.value}T12:00:00`).getTime();
        const expiresAtMs = new Date(`${toInp.value}T12:00:00`).getTime();
        if (!Number.isFinite(startsAtMs) || !Number.isFinite(expiresAtMs) || expiresAtMs <= startsAtMs) {
          showToast("End date must be after start date.", "error");
          return;
        }
        saveBtn.disabled = true;
        try {
          if (isFromRequest) {
            await reviewPremiumRequest(userId, "APPROVED", {
              isFounder: false,
              startsAtMs,
              expiresAtMs,
              adminNote: `Approved ${fromInp.value} → ${toInp.value}`
            });
          } else {
            await updateUserPlanByOwner(userId, {
              tier: "PREMIUM",
              isFounder: false,
              startsAtMs,
              expiresAtMs
            });
          }
          showToast(`Saved Premium window (${fromInp.value} → ${toInp.value})`, "success");
          close();
        } catch (err) {
          showToast(err?.message || "Could not update plan.", "error");
          saveBtn.disabled = false;
        }
      }
    }, "Confirm & Save Dates");
    close = openModal({
      title: isFromRequest ? "Approve Premium Access" : "Edit Premium Dates",
      subtitle: `${displayName || "Member"} • ${email || ""}`,
      content: h("div", { className: "col", style: { gap: "10px" } },
        h("div", { className: "row", style: { gap: "6px", flexWrap: "wrap" } },
          [30, 90, 180, 365].map((d) => h("button", {
            type: "button",
            className: "chip",
            onClick: () => {
              const s = new Date(`${fromInp.value}T12:00:00`).getTime() || Date.now();
              toInp.value = toIso(s + d * 86400000);
            }
          }, `${d === 365 ? "1 Year" : `${d}d`}`))
        ),
        h("label", { className: "small muted" }, "From Date"),
        fromInp,
        h("label", { className: "small muted" }, "To Date (Auto expiry alert at 7d, 1d & expiry)"),
        toInp,
        saveBtn
      )
    });
  };

  const renderOwnerAdminPanel = () => {
    const reqs = state.ownerRequests || [];
    const users = state.ownerUsers || [];
    const groups = state.groups || [];
    const q = state.ownerSearch.trim().toLowerCase();
    const filteredUsers = !q ? users : users.filter((u) =>
      String(u.displayName || "").toLowerCase().includes(q) ||
      String(u.email || "").toLowerCase().includes(q) ||
      String(u.userId || u.id || "").toLowerCase().includes(q)
    );
    const activeSeasonal = resolveActiveTheme(new Date(), state.seasonalConfig);
    applyThemeCssVars(activeSeasonal);
    const proCount = users.filter((u) => u.planTier === "PREMIUM" || u.isFounder).length;
    const totalPendingSettlements = Object.values(state.settlementsByGroup || {}).flat().filter((s) => s.status === "PENDING_CONFIRMATION").length;
    const totalVolumePaise = Object.values(state.expensesByGroup || {}).flat().reduce((acc, e) => acc + (Number(e.amountPaise) || 0), 0);
    const allAudits = Object.values(state.auditsByGroup || {}).flat().sort((a, b) => (b.timestamp?.toMillis?.() || 0) - (a.timestamp?.toMillis?.() || 0));

    const navItems = [
      ["overview", "Overview"],
      ["users", `Users (${users.length})`],
      ["groups", `Groups (${groups.length})`],
      ["themes", "Theme & Seasonal Engine"],
      ["analytics", "Analytics"],
      ["audit", "Audit Logs"],
      ["settings", "Settings"]
    ];
    const currentNav = navItems.some(([id]) => id === state.ownerTab) ? state.ownerTab : "overview";
    const fmtDate = (ts) => {
      const ms = ts?.toMillis?.() || (ts?.seconds ? ts.seconds * 1000 : null);
      return ms ? new Date(ms).toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" }) : null;
    };

    const renderSidebar = () => h("nav", { className: "admin-sidebar" },
      navItems.map(([id, label]) => h("button", {
        type: "button",
        className: `admin-nav-btn${currentNav === id ? " active" : ""}`,
        onClick: () => { state.ownerTab = id; render(); }
      }, label))
    );

    const renderTopbar = () => h("div", { className: "admin-topbar" },
      h("input", {
        className: "input",
        style: { maxWidth: "280px", background: "rgba(255,255,255,0.06)", color: "#f8fafc", borderColor: "rgba(255,255,255,0.14)" },
        value: state.ownerSearch,
        placeholder: "Search users, email, or UID…",
        onInput: (e) => { state.ownerSearch = e.target.value; render(); }
      }),
      h("div", { className: "row", style: { gap: "8px", flexWrap: "wrap" } },
        h("span", { className: "badge", style: { background: "var(--accent-glow)", color: "var(--accent-primary)", border: "1px solid var(--card-border)" } },
          `${activeSeasonal.badgeLabel} (${state.seasonalConfig.mode === "manual" ? "Manual" : "Auto"})`),
        h("span", { className: "small", style: { color: "#cbd5e1", fontWeight: "700" } }, PANGU_CREATOR_EMAIL)
      )
    );

    const renderKpiGrid = () => h("div", { className: "admin-kpi-grid" },
      h("div", { className: "admin-kpi-card" },
        h("span", { className: "small", style: { color: "#94a3b8" } }, "Active Groups"),
        h("span", { className: "admin-kpi-val" }, String(groups.length)),
        h("span", { className: "small", style: { color: "#38bdf8" } }, `${proCount} Pro / Founder`)
      ),
      h("div", { className: "admin-kpi-card" },
        h("span", { className: "small", style: { color: "#94a3b8" } }, "Total Volume"),
        h("span", { className: "admin-kpi-val" }, formatInr(totalVolumePaise)),
        h("span", { className: "small", style: { color: "#10b981" } }, `${users.length} users`)
      ),
      h("div", { className: "admin-kpi-card" },
        h("span", { className: "small", style: { color: "#94a3b8" } }, "Pending Settlements"),
        h("span", { className: "admin-kpi-val" }, String(totalPendingSettlements + pendingReqCount)),
        h("span", { className: "small", style: { color: "#f59e0b" } }, `${pendingReqCount} Pro requests`)
      ),
      h("div", { className: "admin-kpi-card" },
        h("span", { className: "small", style: { color: "#94a3b8" } }, "Active Theme"),
        h("span", { className: "admin-kpi-val", style: { fontSize: "15px" } }, activeSeasonal.badgeLabel),
        h("span", { className: "small", style: { color: "var(--accent-primary)" } }, state.seasonalConfig.mode === "manual" ? "Manual override" : "Date calendar")
      )
    );

    const renderRequestsList = () => reqs.length === 0
      ? h("div", { className: "admin-glass-card" }, h("span", { className: "small", style: { color: "#94a3b8" } }, "No pending approval requests right now."))
      : h("div", { className: "col", style: { gap: "10px" } }, reqs.map((req) => {
        const uid = req.userId || req.id;
        return h("div", { className: "admin-glass-card col", style: { gap: "8px" } },
          h("div", { className: "row-between" },
            h("div", { className: "col", style: { gap: "2px", minWidth: "0" } },
              h("strong", { style: { color: "#f8fafc" } }, req.displayName || "Member"),
              h("span", { className: "small", style: { color: "#94a3b8" } }, req.email || "")
            ),
            h("span", { className: "badge" }, req.status || "PENDING")
          ),
          req.note ? h("span", { className: "body-sm", style: { color: "#e2e8f0" } }, `"${req.note}"`) : null,
          h("div", { className: "row", style: { gap: "6px", flexWrap: "wrap" } },
            h("button", {
              type: "button",
              className: "btn btn-primary btn-sm",
              onClick: () => openGrantDateModal({ userId: uid, displayName: req.displayName, email: req.email, isFromRequest: true })
            }, "Approve (From/To)"),
            h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              style: { color: "#f8fafc", borderColor: "rgba(255,255,255,0.25)" },
              onClick: async () => { await reviewPremiumRequest(uid, "APPROVED", { approveDays: null, isFounder: true, adminNote: "Lifetime Founder" }); showToast("Granted Founder!", "success"); }
            }, "Founder"),
            req.status === "PENDING" ? h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              style: { color: "#fca5a5", borderColor: "rgba(248,113,113,0.4)" },
              onClick: async () => { await reviewPremiumRequest(uid, "REJECTED", { adminNote: "Not approved right now" }); showToast("Rejected request."); }
            }, "Reject") : null,
            req.status === "APPROVED" ? h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              style: { color: "#fca5a5", borderColor: "rgba(248,113,113,0.4)" },
              onClick: async () => { await reviewPremiumRequest(uid, "REVOKED", { adminNote: "Reverted to Free" }); showToast("Revoked to Free plan."); }
            }, "Revoke") : null
          )
        );
      }));

    const renderUsersList = () => h("div", { className: "col", style: { gap: "10px" } },
      filteredUsers.map((u) => {
        const uid = u.userId || u.id;
        const isFounderUser = u.isFounder || u.planStatus === "LIFETIME";
        const isProUser = u.planTier === "PREMIUM" || isFounderUser;
        const fromStr = fmtDate(u.planStartsAt);
        const toStr = fmtDate(u.planExpiresAt);
        const dLeft = getProfileDaysLeft(u);
        return h("div", { className: "admin-glass-card col", style: { gap: "8px" } },
          h("div", { className: "row-between" },
            h("div", { className: "row", style: { gap: "10px", minWidth: "0" } },
              isSafeAvatarDataUrl(u.photoDataUrl)
                ? h("div", { className: "group-avatar-sm" }, h("img", { src: u.photoDataUrl, alt: u.displayName || "User", className: "avatar-img" }))
                : h("div", {
                    className: "group-avatar-sm",
                    style: { background: emailAvatarGradient(u.email || u.displayName), color: "#ffffff", borderColor: "transparent" }
                  }, initials(u.displayName || "P")),
              h("div", { className: "col", style: { minWidth: "0", gap: "1px" } },
                h("strong", { style: { color: "#f8fafc" } }, u.displayName || "Pangu Member"),
                h("span", { className: "small", style: { color: "#94a3b8" } }, u.email || "")
              )
            ),
            h("span", { className: "badge" }, isFounderUser ? "FOUNDER" : (isProUser ? (dLeft !== null && dLeft <= 0 ? "EXPIRED" : "PRO") : "FREE"))
          ),
          isProUser && !isFounderUser && (fromStr || toStr)
            ? h("span", { className: "small", style: { color: dLeft !== null && dLeft <= 7 ? "#fbbf24" : "#6ee7b7" } },
              `From ${fromStr || "Active"} → To ${toStr || "∞"}${dLeft !== null ? (dLeft <= 0 ? " (Expired)" : ` (${dLeft}d left)`) : ""}`)
            : null,
          h("div", { className: "row", style: { gap: "6px", flexWrap: "wrap" } },
            h("button", {
              type: "button",
              className: "btn btn-primary btn-sm",
              onClick: () => openGrantDateModal({
                userId: uid,
                displayName: u.displayName,
                email: u.email,
                isFromRequest: false,
                initialFromMs: u.planStartsAt?.toMillis?.() || Date.now(),
                initialToMs: u.planExpiresAt?.toMillis?.() || (Date.now() + 90 * 86400000)
              })
            }, isProUser ? "Edit Dates" : "Grant Pro"),
            h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              style: { color: "#f8fafc", borderColor: "rgba(255,255,255,0.25)" },
              onClick: async () => { await updateUserPlanByOwner(uid, { tier: "PREMIUM", isFounder: true, days: null }); showToast("Granted Founder!", "success"); }
            }, "Founder"),
            isProUser ? h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              style: { color: "#fca5a5", borderColor: "rgba(248,113,113,0.4)" },
              onClick: async () => { await updateUserPlanByOwner(uid, { tier: "FREE", isFounder: false, days: null }); showToast("Reverted to Free."); }
            }, "Set Free") : null
          )
        );
      })
    );

    const renderThemeEngine = () => h("div", { className: "admin-glass-card col", style: { gap: "12px" } },
      h("div", { className: "row-between", style: { flexWrap: "wrap", gap: "8px" } },
        h("div", { className: "col", style: { gap: "2px" } },
          h("strong", { style: { fontSize: "15px", color: "#f8fafc" } }, "Theme & Seasonal Control Panel"),
          h("span", { className: "small", style: { color: "#94a3b8" } }, "Symbol-only heroic & festive backgrounds (strictly no faces). Auto-switches by date.")
        ),
        h("div", { className: "row", style: { gap: "6px" } },
          h("button", {
            type: "button",
            className: `chip${state.seasonalConfig.mode === "auto" ? " active" : ""}`,
            onClick: () => {
              state.seasonalConfig = { ...state.seasonalConfig, mode: "auto" };
              saveThemeAdminConfig(state.seasonalConfig);
              applyThemeCssVars(resolveActiveTheme(new Date(), state.seasonalConfig));
              showToast("Auto seasonal theme enabled", "success");
              render();
            }
          }, "Auto (Date/Region)"),
          h("button", {
            type: "button",
            className: `chip${state.seasonalConfig.mode === "manual" ? " active" : ""}`,
            onClick: () => {
              state.seasonalConfig = { ...state.seasonalConfig, mode: "manual", overrideThemeId: activeSeasonal.id };
              saveThemeAdminConfig(state.seasonalConfig);
              render();
            }
          }, "Manual Override")
        )
      ),
      Object.values(PANGU_SEASONAL_THEMES).map((t) => {
        const isCurrent = activeSeasonal.id === t.id;
        const win = state.seasonalConfig.customWindows?.[t.id] || t.dateWindow;
        return h("div", {
          className: `admin-theme-tile${isCurrent ? " active" : ""}`,
          style: { backgroundImage: `url('${t.backgroundImage}')` },
          onClick: () => {
            state.seasonalConfig = { ...state.seasonalConfig, mode: "manual", overrideThemeId: t.id };
            saveThemeAdminConfig(state.seasonalConfig);
            applyThemeCssVars(t);
            showToast(`Switched theme to ${t.name}`, "success");
            render();
          }
        },
          h("div", { className: "col", style: { gap: "2px" } },
            h("strong", { style: { color: "#ffffff" } }, t.name),
            h("span", { className: "small", style: { color: "#cbd5e1" } }, formatDateWindow(win)),
            h("span", { className: "small", style: { color: isCurrent ? t.cssVars["--accent-primary"] : "#94a3b8", fontWeight: "800" } },
              isCurrent ? "ACTIVE NOW" : "Click to preview & activate")
          ),
          t.dateWindow ? h("button", {
            type: "button",
            className: "btn btn-outline btn-sm",
            style: { color: "#fff", borderColor: "rgba(255,255,255,0.4)" },
            onClick: (e) => {
              e.stopPropagation();
              const cur = win || t.dateWindow;
              const curYear = new Date().getFullYear();
              const pad = (n) => String(n).padStart(2, "0");
              const toIso = (y, m, d) => `${y}-${pad(m)}-${pad(d)}`;
              const startDateInput = h("input", { type: "date", className: "input", value: toIso(curYear, cur.startMonth, cur.startDay) });
              const endDateInput = h("input", { type: "date", className: "input", value: toIso(curYear, cur.endMonth, cur.endDay) });
              let close = () => {};
              close = openModal({
                title: `Edit Window: ${t.badgeLabel}`,
                content: h("div", { className: "col", style: { gap: "10px" } },
                  h("span", { className: "small muted" }, "Pick start and end dates from the calendar (repeats every year):"),
                  h("label", { className: "small" }, "Start Date"),
                  startDateInput,
                  h("label", { className: "small" }, "End Date"),
                  endDateInput,
                  h("button", {
                    type: "button",
                    className: "btn btn-primary btn-full",
                    onClick: () => {
                      const [, smVal, sdVal] = (startDateInput.value || "").split("-").map(Number);
                      const [, emVal, edVal] = (endDateInput.value || "").split("-").map(Number);
                      state.seasonalConfig = {
                        ...state.seasonalConfig,
                        customWindows: {
                          ...(state.seasonalConfig.customWindows || {}),
                          [t.id]: {
                            startMonth: Math.max(1, Math.min(12, smVal || cur.startMonth)),
                            startDay: Math.max(1, Math.min(31, sdVal || cur.startDay)),
                            endMonth: Math.max(1, Math.min(12, emVal || cur.endMonth)),
                            endDay: Math.max(1, Math.min(31, edVal || cur.endDay))
                          }
                        }
                      };
                      saveThemeAdminConfig(state.seasonalConfig);
                      showToast(`Saved ${t.badgeLabel} dates`, "success");
                      close();
                      render();
                    }
                  }, "Save Window")
                )
              });
            }
          }, "Dates") : null
        );
      }),
      (() => {
        const selectedYr = state.festivalCalendarYear || new Date().getFullYear();
        const selectedScope = state.festivalCalendarScope || "ALL";
        const customList = Array.isArray(state.seasonalConfig.customFestivals) ? state.seasonalConfig.customFestivals : [];
        const items = getFestivalsForYear(selectedYr, selectedScope, customList);
        const openAddManualModal = () => {
          const pad = (n) => String(n).padStart(2, "0");
          const now = new Date();
          const defaultIso = `${selectedYr}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
          const nameInput = h("input", { type: "text", className: "input", placeholder: "e.g., Thai Pongal, Local Fair" });
          const greetInput = h("input", { type: "text", className: "input", placeholder: "Happy celebrations! (optional)" });
          const startInput = h("input", { type: "date", className: "input", value: defaultIso });
          const endInput = h("input", { type: "date", className: "input", value: defaultIso });
          const repeatInput = h("input", { type: "checkbox", checked: true });
          const scopeSelect = h("select", { className: "input" },
            ["ALL", "INR", "USD", "EUR", "GBP", "AED", "SGD", "MYR", "JPY", "AUD", "CAD"].map((c) => h("option", { value: c }, c))
          );
          let close = () => {};
          close = openModal({
            title: "Add Manual Festival",
            content: h("div", { className: "col", style: { gap: "10px" } },
              h("label", { className: "small" }, "Festival Name"),
              nameInput,
              h("label", { className: "small" }, "Greeting Message"),
              greetInput,
              h("label", { className: "small" }, "Start Date (Calendar)"),
              startInput,
              h("label", { className: "small" }, "End Date (Calendar)"),
              endInput,
              h("label", { className: "row", style: { gap: "8px", alignItems: "center", cursor: "pointer" } },
                repeatInput,
                h("span", { className: "small" }, "Repeat automatically every year")
              ),
              h("label", { className: "small" }, "Region / Currency"),
              scopeSelect,
              h("button", {
                type: "button",
                className: "btn btn-primary btn-full",
                onClick: () => {
                  const nm = nameInput.value.trim();
                  if (!nm) {
                    showToast("Enter a festival name", "error");
                    return;
                  }
                  const [sy, sm, sd] = (startInput.value || defaultIso).split("-").map(Number);
                  const [ey, em, ed] = (endInput.value || startInput.value || defaultIso).split("-").map(Number);
                  const entry = {
                    id: `custom_${Date.now()}`,
                    name: nm,
                    badgeLabel: nm,
                    greetingText: greetInput.value.trim() || `Happy ${nm}!`,
                    startYear: sy || selectedYr,
                    startMonth: sm || 1,
                    startDay: sd || 1,
                    endYear: ey || sy || selectedYr,
                    endMonth: em || sm || 1,
                    endDay: ed || sd || 1,
                    repeatYearly: Boolean(repeatInput.checked),
                    currencyScope: scopeSelect.value || "ALL",
                    overlayKey: "SPARKS"
                  };
                  state.seasonalConfig = {
                    ...state.seasonalConfig,
                    customFestivals: [...customList, entry]
                  };
                  saveThemeAdminConfig(state.seasonalConfig);
                  showToast(`Added ${nm}`, "success");
                  close();
                  render();
                }
              }, "Save Festival")
            )
          });
        };
        return h("div", {
          className: "col",
          style: {
            gap: "10px",
            marginTop: "6px",
            padding: "12px",
            borderRadius: "14px",
            background: "rgba(15,23,42,0.55)",
            border: "1px solid rgba(148,163,184,0.22)"
          }
        },
          h("div", { className: "row-between", style: { flexWrap: "wrap", gap: "8px" } },
            h("div", { className: "col", style: { gap: "2px" } },
              h("strong", { style: { fontSize: "14px", color: "#f8fafc" } }, "Perpetual Festival Calendar"),
              h("span", { className: "small", style: { color: "#94a3b8" } }, `${items.length} Indian & International festivals auto-computed for ${selectedYr}`)
            ),
            h("div", { className: "row", style: { gap: "6px" } },
              h("button", { type: "button", className: "btn btn-primary btn-sm", onClick: openAddManualModal }, "+ Add Manual"),
              h("button", {
                type: "button",
                className: "btn btn-outline btn-sm",
                style: { color: "#f8fafc", borderColor: "rgba(255,255,255,0.3)" },
                onClick: () => { state.festivalCalendarOpen = !state.festivalCalendarOpen; render(); }
              }, state.festivalCalendarOpen ? "Hide" : "Browse")
            )
          ),
          customList.length > 0 ? h("div", { className: "col", style: { gap: "6px" } },
            h("span", { className: "small", style: { color: "#fbbf24", fontWeight: "700" } }, `Custom Manual Dates (${customList.length})`),
            customList.map((entry) => h("div", {
              className: "row-between",
              style: { padding: "8px 10px", borderRadius: "10px", background: "rgba(251,191,36,0.08)", border: "1px solid rgba(251,191,36,0.25)" }
            },
              h("div", { className: "col", style: { gap: "2px" } },
                h("strong", { style: { color: "#fef3c7", fontSize: "12px" } }, entry.name),
                h("span", { className: "small", style: { color: "#cbd5e1", fontSize: "11px" } }, `${formatCustomFestivalDate(entry)} • ${entry.currencyScope || "ALL"}`)
              ),
              h("button", {
                type: "button",
                className: "btn btn-outline btn-sm",
                style: { color: "#fca5a5", borderColor: "rgba(248,113,113,0.4)" },
                onClick: () => {
                  state.seasonalConfig = {
                    ...state.seasonalConfig,
                    customFestivals: customList.filter((c) => c.id !== entry.id)
                  };
                  saveThemeAdminConfig(state.seasonalConfig);
                  render();
                }
              }, "Remove")
            ))
          ) : null,
          state.festivalCalendarOpen ? h("div", { className: "col", style: { gap: "8px" } },
            h("div", { className: "row-between", style: { alignItems: "center" } },
              h("button", { type: "button", className: "chip", onClick: () => { state.festivalCalendarYear = selectedYr - 1; render(); } }, "◀"),
              h("strong", { style: { color: "#f8fafc" } }, `Year ${selectedYr}`),
              h("button", { type: "button", className: "chip", onClick: () => { state.festivalCalendarYear = selectedYr + 1; render(); } }, "▶")
            ),
            h("div", { className: "row", style: { gap: "6px", flexWrap: "wrap" } },
              [["ALL", "All"], ["INDIAN", "Indian"], ["INTERNATIONAL", "International"], ["INR", "INR"], ["USD", "USD"]].map(([k, lbl]) =>
                h("button", {
                  type: "button",
                  className: `chip${selectedScope === k ? " active" : ""}`,
                  onClick: () => { state.festivalCalendarScope = k; render(); }
                }, lbl)
              )
            ),
            h("div", { className: "col", style: { gap: "5px", maxHeight: "260px", overflowY: "auto" } },
              items.map((item) => h("div", {
                className: "row-between",
                style: { padding: "6px 10px", borderRadius: "8px", background: "rgba(255,255,255,0.04)", gap: "8px" }
              },
                h("div", { className: "col", style: { gap: "1px", minWidth: 0 } },
                  h("span", { style: { color: "#f8fafc", fontSize: "12px", fontWeight: "600" } }, item.name),
                  h("span", { style: { color: "#94a3b8", fontSize: "10px", textTransform: "capitalize" } }, item.category)
                ),
                h("span", { style: { color: "#38bdf8", fontSize: "11px", fontWeight: "700", whiteSpace: "nowrap" } },
                  item.startDate === item.endDate ? item.startDate : `${item.startDate} – ${item.endDate}`
                )
              ))
            )
          ) : null
        );
      })()
    );

    const renderBody = () => {
      if (currentNav === "users") return renderUsersList();
      if (currentNav === "groups") {
        return h("div", { className: "col", style: { gap: "8px" } },
          groups.length === 0 ? h("div", { className: "admin-glass-card" }, "No groups loaded.") : groups.map((g) =>
            h("div", { className: "admin-glass-card row-between" },
              h("div", { className: "col", style: { gap: "2px" } },
                h("strong", { style: { color: "#f8fafc" } }, g.name),
                h("span", { className: "small", style: { color: "#94a3b8" } }, `${g.currency || "INR"} · ${(g.memberUids || []).length} members`)
              ),
              h("button", { type: "button", className: "btn btn-outline btn-sm", style: { color: "#f8fafc" }, onClick: () => navigateTo({ selectedGroupId: g.id, detailTab: "overview", viewingCycleId: g.activeCycleId }) }, "Open")
            )
          )
        );
      }
      if (currentNav === "themes") return renderThemeEngine();
      if (currentNav === "analytics") {
        return h("div", { className: "admin-glass-card col", style: { gap: "8px" } },
          h("strong", { style: { color: "#f8fafc" } }, "Platform Snapshot"),
          h("span", { className: "small", style: { color: "#cbd5e1" } }, `Total signed-in users: ${users.length}`),
          h("span", { className: "small", style: { color: "#cbd5e1" } }, `Pro / Founder accounts: ${proCount}`),
          h("span", { className: "small", style: { color: "#cbd5e1" } }, `Tracked expense volume: ${formatInr(totalVolumePaise)}`),
          h("span", { className: "small", style: { color: "#cbd5e1" } }, `Pending approval queue: ${pendingReqCount}`)
        );
      }
      if (currentNav === "audit") {
        return h("div", { className: "col", style: { gap: "8px" } },
          allAudits.length === 0
            ? h("div", { className: "admin-glass-card" }, "No recent audit entries.")
            : allAudits.slice(0, 15).map((a) => h("div", { className: "admin-glass-card col", style: { gap: "2px" } },
              h("strong", { style: { color: "#f8fafc", fontSize: "13px" } }, a.summary || a.actionType || "Activity"),
              h("span", { className: "small", style: { color: "#94a3b8" } }, `${a.actorName || "Member"} · ${formatTimestamp(a.timestamp)}`)
            ))
        );
      }
      if (currentNav === "settings") {
        return h("div", { className: "admin-glass-card col", style: { gap: "8px" } },
          h("strong", { style: { color: "#f8fafc" } }, "Owner Settings (Testing Mode)"),
          h("span", { className: "small", style: { color: "#cbd5e1" } }, `Billing enforced: ${PANGU_BILLING_ENFORCED ? "YES" : "NO (manual approval testing mode)"}`),
          h("span", { className: "small", style: { color: "#cbd5e1" } }, `Active version: v${PANGU_WEB_VERSION}`),
          h("span", { className: "small", style: { color: "#cbd5e1" } }, "Users automatically see renewal warnings at 7 days, 1 day & expiry.")
        );
      }
      // overview
      return h("div", { className: "col", style: { gap: "12px" } },
        h("strong", { style: { color: "#f8fafc" } }, `Approval Requests (${pendingReqCount} pending)`),
        renderRequestsList(),
        renderThemeEngine()
      );
    };

    return h("div", { className: "admin-shell" },
      renderSidebar(),
      h("div", { className: "admin-main" },
        renderTopbar(),
        renderKpiGrid(),
        renderBody()
      )
    );
  };

  return h("div", { className: "col-lg" },
    photoInput,
    sec === "PERSONAL_INFO" ? renderProfileSubHeader("Personal Info", "Photo, name, email, mobile, UPI ID & plan") : null,
    sec === "OWNER_ADMIN" ? renderProfileSubHeader("Owner Admin Console", "Approve, grant or revoke Premium access requests") : null,
    sec === "THEME_PACKS" ? renderProfileSubHeader("Theme Packs", `${PANGU_THEME_PACKS.length} packs, voices, FX, themes & layouts`) : null,
    sec === "SETTINGS" ? renderProfileSubHeader("Settings", "Share links, CSV bulk import & credits") : null,
    sec === "DIAGNOSTICS" ? renderProfileSubHeader("Developer Diagnostics", "Auth, Firestore, Service Worker & cache status") : null,
    sec === "UPDATE" ? renderProfileSubHeader("Update", "Current version & live update checker") : null,
    sec === "WHATS_NEW" ? renderProfileSubHeader("What's New", "Recent features, packs & improvements") : null,
    sec === "FEEDBACK" ? renderProfileSubHeader("Feedback", "Send bugs or ideas directly to the creator") : null,
    sec === "OWNER_ADMIN" && isOwner ? renderOwnerAdminPanel() : null,
    sec === "PERSONAL_INFO" ? h("div", { className: "card col" },
      h("div", { className: "row", style: { gap: "12px", alignItems: "center" } },
        h("button", {
          type: "button",
          className: "profile-avatar-btn",
          title: "Change profile picture",
          onClick: () => photoInput.click()
        },
          hasPhoto
            ? h("img", { src: myPhoto, alt: displayName, className: "avatar-img" })
            : h("span", {
                className: "profile-avatar-lg",
                style: { background: emailAvatarGradient(email || displayName), color: "#ffffff" }
              }, initials(displayName)),
          h("span", { className: "profile-avatar-badge" }, "📷")
        ),
        h("div", { className: "col", style: { gap: "6px" } },
          h("strong", null, "Profile Picture"),
          h("span", { className: "small muted" }, "Email color monogram by default — or upload any photo"),
          h("div", { className: "row", style: { gap: "8px", flexWrap: "wrap" } },
            h("button", { type: "button", className: "btn btn-outline btn-sm", onClick: () => photoInput.click() }, hasPhoto ? "Change" : "Add Photo"),
            hasPhoto ? h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              onClick: async () => { await updateUserProfile(state.user.uid, { photoDataUrl: "" }); showToast("Using email color monogram default."); }
            }, "Use Email Default") : null
          )
        )
      ),
      h("h2", null, "UPI & Contact Details"),
      h("span", { className: "small muted" }, email),
      h("div", { className: "field" }, h("label", null, "Display Name"), nameInp),
      h("div", { className: "field" }, h("label", null, "Indian Mobile (+91)"), phoneInp),
      h("div", { className: "field" }, h("label", null, "Your UPI ID"), upiInp),
      saveBtn
    ) : null,
    sec === "PERSONAL_INFO" ? h("div", { className: "card col" },
      h("div", { className: "row-between" },
        h("h2", null, "Pangu Plan"),
        h("span", { className: "badge" }, planBadge)
      ),
      h("span", { className: "small muted" },
        `Core ledger, splits, UPI settlements, QR scan & audit logs stay free forever. Payments are disabled during testing — request Premium access for owner approval (planned Pro: ${PANGU_PREMIUM_PRICE_LABEL}).`
      ),
      myReq && !isOwner ? h("span", { className: "body-sm", style: { fontWeight: "700", color: myReq.status === "APPROVED" ? "var(--credit)" : (myReq.status === "PENDING" ? "var(--amber)" : "var(--deficit)") } },
        `Last request: ${myReq.status}${myReq.adminNote ? ` — ${myReq.adminNote}` : ""}`
      ) : null,
      (!isOwner && !state.profile?.isFounder && state.profile?.planTier !== "PREMIUM") ? h("button", {
        type: "button",
        className: "btn btn-primary btn-full",
        onClick: openRequestPremiumModal
      }, myReq?.status === "PENDING" ? "Update Premium Request" : "Request Premium Access (Testing)") : null,
      h("div", { className: "diff-box" },
        h("div", null, h("strong", null, "FREE (₹0): "), "Unlimited joins, splits, settlements, QR scan, up to 5 created groups & starter themes."),
        h("div", null, h("strong", null, `PRO (${PANGU_PREMIUM_PRICE_LABEL}): `), `All ${PANGU_THEME_PACKS.length} Theme Packs, celebration FX, 4 voice styles across EN/Tanglish/Tamil/Hinglish/Hindi, unlimited created groups & future exports.`)
      )
    ) : null,
    sec === "DIAGNOSTICS" ? h("div", { className: "card col" },
      h("div", { className: "row-between" },
        h("h2", null, "Runtime Health"),
        h("span", { className: "badge badge-credit" }, "HEALTHY")
      ),
      h("div", { className: "diff-box" },
        h("div", null, h("strong", null, "Web Version: "), `v${PANGU_WEB_VERSION}`),
        h("div", null, h("strong", null, "Groups Synced: "), String(state.groups.length)),
        h("div", null, h("strong", null, "Offline Cache: "), state.swRegistered ? "Active" : "Pending")
      ),
      h("div", { className: "row", style: { gap: "8px", flexWrap: "wrap" } },
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm grow",
          onClick: () => applyWebUpdate()
        }, "Clear Cache & Reload"),
        h("button", {
          type: "button",
          className: "btn btn-ghost btn-sm",
          onClick: () => { state.showTechDiagnostics = !state.showTechDiagnostics; render(); }
        }, state.showTechDiagnostics ? "Hide Details" : "Technical Details")
      ),
      state.showTechDiagnostics ? h("div", { className: "diff-box" },
        h("div", null, h("strong", null, "User UID: "), state.user?.uid || "—"),
        h("div", null, h("strong", null, "Display Mode: "), isStandalonePwa() ? "Standalone PWA" : "Browser Tab")
      ) : null
    ) : null,
    sec === "WHATS_NEW" ? h("div", { className: "col", style: { gap: "12px" } },
      h("div", { className: "cv-banner-card" },
        h("div", { className: "cv-banner-top" },
          h("div", { className: "cv-banner-left" },
            h("div", { className: "cv-play-icon-box", "aria-hidden": "true" }, "▶"),
            h("div", { className: "col", style: { gap: "2px", minWidth: "0" } },
              h("div", { className: "cv-banner-title" }, "Release Changelog Video"),
              h("div", { className: "cv-banner-sub" }, "v1.0.44 → v1.0.63 • Animated reel with BGM")
            )
          ),
          h("span", { className: "cv-eq cv-active", "aria-hidden": "true" },
            h("span"), h("span"), h("span"), h("span")
          )
        ),
        h("div", { className: "cv-banner-actions" },
          h("button", {
            type: "button",
            className: "cv-banner-play-btn",
            "data-testid": "play-full-changelog-video-btn",
            onClick: () => mountChangelogVideo({ startIndex: 0, autoPlay: true })
          }, "▶ Play Full Reel"),
          h("button", {
            type: "button",
            className: "cv-banner-latest-btn",
            "data-testid": "play-latest-changelog-video-btn",
            onClick: () => mountChangelogVideo({ startIndex: CHANGELOG_REEL_CHAPTERS.length - 1, autoPlay: true })
          }, "62 → 63")
        )
      ),
      h("div", { className: "card col" },
        h("div", { className: "row-between" }, h("h2", null, "v1.0.63"), h("span", { className: "badge" }, "NEW")),
        h("span", { className: "body-sm" }, "• 2-column Member | Amount Exact split table with auto-residual on the last selected member & 1-tap 'Use total'"),
        h("span", { className: "body-sm" }, "• Silent background APK downloads on Android with archive validation, stale-APK cleanup & 1-tap Install"),
        h("span", { className: "body-sm" }, "• Silent Web PWA cache refresh & safe auto-reload when idle (never interrupts open forms or typing)")
      ),
      h("div", { className: "card col" },
        h("div", { className: "row-between" }, h("h2", null, "v1.0.62"), h("span", { className: "badge" }, "RELEASE")),
        h("span", { className: "body-sm" }, "• Back & Home quick navigation bar across Web (with browser history) and Android (with hardware Back support)"),
        h("span", { className: "body-sm" }, "• Pinned Activity Audit bottom bar inside Group Details plus generous bottom padding on audit lists"),
        h("span", { className: "body-sm" }, "• Simplified Add Expense sheet and offline Smart Category auto-detection aligned across group history and UPI QR scans")
      ),
      h("div", { className: "card col" },
        h("div", { className: "row-between" }, h("h2", null, "v1.0.61"), h("span", { className: "badge" }, "RELEASE")),
        h("span", { className: "body-sm" }, "• Group creators and the verified app admin can now confirm, reject, or cancel their own pending expense change requests with full audit trail"),
        h("span", { className: "body-sm" }, "• Regular members still cannot approve their own edits or deletions — another active member must review them"),
        h("span", { className: "body-sm" }, "• Updated confirmation cards and edit/delete notices to accurately exclude the requester from eligible reviewer labels")
      ),
      h("div", { className: "card col" },
        h("div", { className: "row-between" }, h("h2", null, "v1.0.60"), h("span", { className: "badge" }, "RELEASE")),
        h("span", { className: "body-sm" }, "• Option A peer confirmation for all multi-member expense edits and deletions before expenses, balances, or adjustments update"),
        h("span", { className: "body-sm" }, "• Any other active member (original payer, group admin, or peer apart from requester) can confirm or reject with a note"),
        h("span", { className: "body-sm" }, "• Pending change diff cards in Group Overview, requester cancel option, locked item controls, and full audit/notification logs")
      ),
      h("div", { className: "card col" },
        h("strong", { className: "body-sm" }, "Full Version Archive (v1.0.0 – v1.0.63)"),
        h("span", { className: "small muted" }, "Older release notes from v1.0.0 onward are stored cleanly in changelog/README.md inside the Pangu repository.")
      )
    ) : null,
    sec === "THEME_PACKS" ? h("div", { className: "card col" },
      h("div", { className: "row-between" },
        h("h2", null, "Default Theme Settings"),
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm",
          onClick: async () => {
            state.theme = "LIQUID_GLASS";
            state.layout = "PILL_MODERN";
            localStorage.setItem("pangu_theme", "LIQUID_GLASS");
            localStorage.setItem("pangu_layout", "PILL_MODERN");
            applyThemeMode("FOLLOW_PHONE");
            showToast("Reset to Default Theme (Follow Phone)", "success");
            render();
            try { await updateUserProfile(state.user.uid, { selectedTheme: "LIQUID_GLASS", selectedLayout: "PILL_MODERN" }); } catch {}
          }
        }, "Use Default")
      ),
      h("span", { className: "small muted" }, "Adopts your device's Light/Dark appearance automatically when set to Follow Phone."),
      h("div", { className: "row", style: { flexWrap: "wrap", gap: "6px" } },
        [
          { id: "FOLLOW_PHONE", label: "Follow Phone" },
          { id: "LIGHT", label: "Light" },
          { id: "DARK", label: "Dark" },
          { id: "CUSTOM", label: "Custom" }
        ].map((m) => h("button", {
          type: "button",
          className: `chip${state.themeMode === m.id ? " active" : ""}`,
          onClick: () => { applyThemeMode(m.id); render(); }
        }, m.label))
      ),
      h("div", { className: "row-between", style: { marginTop: "8px", paddingTop: "10px", borderTop: "1px solid var(--border)" } },
        h("div", { className: "col", style: { gap: "1px" } },
          h("strong", { className: "body-sm" }, "Replay Startup Animation"),
          h("span", { className: "small muted" }, "Preview the 6-scene intro with playback controls")
        ),
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm",
          "data-testid": "replay-startup-animation-btn",
          onClick: () => mountStartupSplash({ autoPlay: true, showDebugControls: true })
        }, "Replay")
      )
    ) : null,
    sec === "THEME_PACKS" ? h("div", { className: "card col" },
      h("div", { className: "row-between" },
        h("div", { className: "col", style: { gap: "2px" } },
          h("h2", null, `Theme Packs (${PANGU_THEME_PACKS.length} One-Tap)`),
          h("span", { className: "small muted" }, "Pick a style preset — colors, typography & card look")
        ),
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm",
          onClick: () => { state.showSoundControls = !state.showSoundControls; render(); }
        }, state.showSoundControls ? "Hide FX" : "Sound & FX")
      ),
      state.showSoundControls ? h("div", { className: "col", style: { gap: "6px", background: "var(--surface-var)", borderRadius: "14px", padding: "8px 12px" } },
        h("div", { className: "switch-row" },
          h("div", { className: "col", style: { gap: "1px" } },
            h("strong", { className: "body-sm" }, "Sound Effects"),
            h("span", { className: "small muted" }, "Chime on expense add & settlement confirm")
          ),
          h("input", {
            type: "checkbox",
            checked: state.packSoundsEnabled,
            "aria-label": "Enable pack sound effects",
            onChange: (e) => {
              const on = e.target.checked;
              playToggleChime(on);
              if (state.packVoiceEnabled) speakToggleCue("Sound", on);
              state.packSoundsEnabled = on;
              setPackSoundsEnabled(on);
              showToast(on ? "Sound effects enabled" : "Sound effects muted");
              render();
            }
          })
        ),
        h("div", { className: "switch-row" },
          h("div", { className: "col", style: { gap: "1px" } },
            h("strong", { className: "body-sm" }, "Voice Acknowledgements"),
            h("span", { className: "small muted" }, "Spoken e.g. \"Expense added — thank you!\"")
          ),
          h("input", {
            type: "checkbox",
            checked: state.packVoiceEnabled,
            "aria-label": "Enable voice acknowledgements",
            onChange: (e) => {
              const on = e.target.checked;
              if (state.packSoundsEnabled) playToggleChime(on);
              speakToggleCue("Voice", on);
              state.packVoiceEnabled = on;
              setPackVoiceEnabled(on);
              showToast(on ? "Voice cues enabled" : "Voice cues muted");
              render();
            }
          })
        ),
        state.packVoiceEnabled ? h("div", { className: "col", style: { gap: "6px", paddingBottom: "4px" } },
          h("span", { className: "small muted" }, "Language"),
          h("div", { className: "scroll-x" },
            VOICE_LANGUAGES.map(([code, label]) => h("button", {
              type: "button",
              className: `chip${state.packVoiceLanguage === code ? " active" : ""}`,
              onClick: () => {
                state.packVoiceLanguage = code;
                setPackVoiceLanguage(code);
                showToast(`Voice language: ${label}`);
                render();
              }
            }, label))
          ),
          h("span", { className: "small muted" }, "Voice Style"),
          h("div", { className: "scroll-x" },
            VOICE_STYLES.map((st) => h("button", {
              type: "button",
              className: `chip${state.packVoiceStyle === st.id ? " active" : ""}`,
              onClick: () => {
                state.packVoiceStyle = st.id;
                setPackVoiceStyle(st.id);
                showToast(`Voice style: ${st.label}`);
                render();
              }
            }, st.label))
          ),
          h("span", { className: "small text-primary", style: { fontWeight: "600" } },
            `Sample: "${voicePhraseFor(
              PANGU_THEME_PACKS.find((p) => p.themeId === state.theme && p.layoutId === state.layout)?.id || null,
              "EXPENSE_ADDED",
              state.packVoiceLanguage,
              state.packVoiceStyle
            )}"`)
        ) : null,
        h("div", { className: "switch-row" },
          h("div", { className: "col", style: { gap: "1px" } },
            h("strong", { className: "body-sm" }, "Special Celebration FX"),
            h("span", { className: "small muted" }, "Energy ring, pixel burst, gold diamond & comic pop")
          ),
          h("input", {
            type: "checkbox",
            checked: state.packEffectsEnabled,
            "aria-label": "Enable celebration effects",
            onChange: (e) => {
              const on = e.target.checked;
              playToggleChime(on);
              if (state.packVoiceEnabled) speakToggleCue("Effects", on);
              state.packEffectsEnabled = on;
              setPackEffectsEnabled(on);
              showToast(on ? "Celebration FX enabled" : "Celebration FX turned off");
              render();
            }
          })
        )
      ) : null,
      h("div", { className: "scroll-x" },
        [
          ["ALL", "All"],
          ["HEROIC", "Heroic"],
          ["FESTIVE", "Festive & Retro"],
          ["GLASS", "Glass"],
          ["CLASSIC", "Classic"]
        ].map(([id, label]) => h("button", {
          type: "button",
          className: `chip${state.packCategory === id ? " active" : ""}`,
          onClick: () => { state.packCategory = id; render(); }
        }, label))
      ),
      h("div", { className: "pack-list" },
        PANGU_THEME_PACKS
          .filter((p) => state.packCategory === "ALL" || p.category === state.packCategory)
          .map((p) => {
            const active = state.theme === p.themeId && state.layout === p.layoutId;
            const layoutDef = PANGU_LAYOUTS.find((l) => l.id === p.layoutId) || PANGU_LAYOUTS[0];
            const sfxLabel = SOUND_PROFILE_LABELS[soundProfileFor(p.themeId, p.layoutId)] || "Chime";
            return h("div", {
              className: `theme-swatch pack-card${active ? " active" : ""}`,
              role: "button",
              tabIndex: 0,
              onClick: () => {
                let close = () => {};
                close = openModal({
                  title: `Preview: ${p.name}`,
                  subtitle: `${p.tamil} • ${layoutDef.name}`,
                  content: h("div", { className: "col", style: { gap: "12px" } },
                    h("div", {
                      style: {
                        borderRadius: p.radius || "16px",
                        padding: "14px",
                        background: p.banner ? `linear-gradient(180deg, rgba(0,0,0,0.62), rgba(0,0,0,0.78)), url('${p.banner}') center/cover` : `linear-gradient(135deg, ${p.primary}, ${p.accent})`,
                        color: "#fff",
                        border: `${p.borderW || "1px"} solid ${p.border || "rgba(255,255,255,0.28)"}`
                      }
                    },
                      h("div", { className: "small", style: { opacity: "0.85", fontWeight: "700" } }, "NET BALANCE PREVIEW"),
                      h("div", { style: { fontSize: "24px", fontWeight: "800", margin: "4px 0" } }, "+₹4,820.00"),
                      h("div", { className: "small", style: { opacity: "0.85" } }, `${layoutDef.fontLabel} • ${p.fxLabel}`)
                    ),
                    h("span", { className: "body-sm muted" }, p.tagline || ""),
                    h("button", {
                      type: "button",
                      className: "btn btn-outline btn-full",
                      onClick: () => triggerPackFeedback("EXPENSE_ADDED", p, true)
                    }, `▶ Test Sound, Voice & ${p.fxLabel}`),
                    h("div", { className: "grid-2", style: { gap: "8px" } },
                      h("button", { type: "button", className: "btn btn-outline", onClick: () => close() }, "Cancel"),
                      h("button", {
                        type: "button",
                        className: "btn btn-primary",
                        onClick: async () => {
                          applyThemeAndLayout(p.themeId, p.layoutId);
                          triggerPackFeedback("PACK_APPLIED", p);
                          showToast(`Applied ${p.name} pack`, "success");
                          close();
                          render();
                          try {
                            await updateUserProfile(state.user.uid, { selectedTheme: p.themeId, selectedLayout: p.layoutId });
                          } catch {}
                        }
                      }, "Confirm & Apply")
                    )
                  )
                });
              },
              onKeyDown: (e) => {
                if (e.key === "Enter" || e.key === " ") {
                  e.preventDefault();
                  e.currentTarget.click();
                }
              }
            },
              h("div", { className: "row-between", style: { gap: "8px" } },
                h("div", { className: "row", style: { gap: "10px", minWidth: "0", flex: "1" } },
                  h("span", {
                    className: "swatch-dot",
                    style: { width: "28px", height: "28px", background: `linear-gradient(135deg, ${p.primary}, ${p.accent})` }
                  }),
                  h("div", { className: "col", style: { gap: "1px", minWidth: "0", flex: "1" } },
                    h("div", { className: "row", style: { gap: "6px", flexWrap: "wrap" } },
                      h("strong", { className: "body-sm" }, p.name),
                      h("span", { className: p.isPremiumTier ? "pack-pro-pill" : "pack-cat-pill" },
                        p.isPremiumTier ? "PRO · FREE BETA" : "FREE"),
                      active ? h("span", { className: "badge" }, "Active") : null
                    ),
                    h("span", { className: "small muted", style: { overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" } },
                      `${p.tamil} · ${p.fxLabel} · ${sfxLabel}`)
                  )
                ),
                h("button", {
                  type: "button",
                  className: "icon-btn pack-sound-btn",
                  "aria-label": `Preview ${p.name} sound, voice, and effect`,
                  title: "Preview Sound + Voice + FX",
                  onClick: (e) => {
                    e.stopPropagation();
                    triggerPackFeedback("EXPENSE_ADDED", p, true);
                  }
                }, "▶")
              ),
              p.banner
                ? h("div", {
                    className: "pack-banner-box",
                    style: {
                      backgroundImage: `url(${p.banner})`,
                      borderRadius: p.radius,
                      border: `${p.borderW} solid ${p.border}`,
                      boxShadow: p.shadow
                    }
                  },
                    h("div", { className: "pack-banner-scrim" }),
                    h("div", { className: "pack-banner-content" },
                      h("div", { style: { minWidth: "0" } },
                        h("div", {
                          className: "layout-sample-title",
                          style: { fontFamily: layoutDef.displayFont, color: "#ffffff" }
                        }, layoutDef.name),
                        h("div", {
                          className: "layout-sample-sub",
                          style: { fontFamily: layoutDef.bodyFont, color: "rgba(255,255,255,0.85)" }
                        }, layoutDef.fontLabel)
                      ),
                      h("div", {
                        className: "pack-amt-chip",
                        style: { fontFamily: layoutDef.displayFont, color: p.accent }
                      }, "₹2,450")
                    )
                  )
                : h("div", {
                    className: "pack-preview-wrap",
                    style: { background: p.bg, borderRadius: p.radius }
                  },
                    h("div", {
                      className: "pack-preview-inner",
                      style: {
                        background: p.card,
                        color: p.fg,
                        border: `${p.borderW} solid ${p.border}`,
                        borderRadius: p.radius,
                        boxShadow: p.shadow
                      }
                    },
                      h("div", { style: { minWidth: "0" } },
                        h("div", {
                          className: "layout-sample-title",
                          style: { fontFamily: layoutDef.displayFont, color: p.fg }
                        }, layoutDef.name),
                        h("div", {
                          className: "layout-sample-sub",
                          style: { fontFamily: layoutDef.bodyFont, color: p.fg, opacity: "0.7" }
                        }, layoutDef.fontLabel)
                      ),
                      h("div", {
                        className: "layout-sample-amt",
                        style: { fontFamily: layoutDef.displayFont, color: p.primary }
                      }, "₹2,450")
                    )
                  )
            );
          })
      )
    ) : null,
    sec === "THEME_PACKS" ? h("div", { className: "card col" },
      h("h2", null, `Pangu Themes (${PANGU_THEMES.length} Palettes)`),
      h("div", { className: "theme-grid" },
        PANGU_THEMES.map((t) => h("button", {
          type: "button",
          className: `theme-swatch${state.theme === t.id ? " active" : ""}`,
          onClick: async () => {
            applyThemeAndLayout(t.id, state.layout);
            render();
            try { await updateUserProfile(state.user.uid, { selectedTheme: t.id }); } catch {}
          }
        },
          h("span", {
            className: "swatch-dot",
            style: { background: `linear-gradient(135deg, ${t.primary}, ${t.accent || t.primary})` }
          }),
          h("div", { className: "col", style: { gap: "0", minWidth: "0" } },
            h("strong", { className: "small" }, t.name),
            h("span", { style: { fontSize: "10px", opacity: "0.75" } }, t.tamil)
          ),
          t.isGlass ? h("span", { className: "glass-pill" }, "Glass") : null
        ))
      )
    ) : null,
    sec === "THEME_PACKS" ? h("div", { className: "card col" },
      h("h2", null, `Layouts & Fonts (${PANGU_LAYOUTS.length} Styles)`),
      PANGU_LAYOUTS.map((l) => h("button", {
        type: "button",
        className: `theme-swatch layout-option${state.layout === l.id ? " active" : ""}`,
        onClick: async () => {
          applyThemeAndLayout(state.theme, l.id);
          render();
          try { await updateUserProfile(state.user.uid, { selectedLayout: l.id }); } catch {}
        }
      },
        h("div", { className: "row-between" },
          h("div", { className: "col", style: { gap: "2px" } },
            h("strong", { className: "body-sm" }, l.name),
            h("span", { className: "small muted" }, `${l.fontLabel} · ${l.desc}`)
          ),
          state.layout === l.id ? h("span", { className: "badge" }, "Active") : null
        ),
        h("div", {
          className: "layout-sample-card",
          style: {
            borderRadius: l.radius,
            borderWidth: l.borderW,
            borderColor: l.id === "COMIC_PANEL"
              ? "var(--fg)"
              : l.id === "STARK_HUD"
                ? "color-mix(in srgb, var(--primary) 75%, var(--outline))"
                : l.id === "COMMAND_GRID"
                  ? "color-mix(in srgb, var(--primary) 45%, var(--outline))"
                  : undefined,
            boxShadow: l.shadow
          }
        },
          h("div", null,
            h("div", { className: "layout-sample-title", style: { fontFamily: l.displayFont } }, "Weekend Trip"),
            h("div", { className: "layout-sample-sub", style: { fontFamily: l.bodyFont } }, l.fontLabel)
          ),
          h("div", { className: "layout-sample-amt", style: { fontFamily: l.displayFont } }, "₹2,450.00")
        )
      ))
    ) : null,
    sec === "SETTINGS" ? h("div", { className: "card col" },
      h("h2", null, "Share Pangu App"),
      h("span", { className: "body-sm muted" }, `Send the Pangu v${PANGU_WEB_VERSION} download link or web app link.`),
      h("button", {
        type: "button",
        className: "btn btn-outline btn-full",
        style: { minHeight: "48px", borderRadius: "14px" },
        onClick: () => {
          const shareOptionCard = ({ icon, title, subtitle, onClick }) =>
            h("button", {
              type: "button",
              className: "kpi-box row",
              style: { width: "100%", textAlign: "left", gap: "12px", padding: "14px", borderRadius: "16px", cursor: "pointer", alignItems: "center" },
              onClick
            },
              h("span", {
                style: {
                  width: "44px", height: "44px", borderRadius: "12px",
                  background: "var(--primary-soft)", color: "var(--primary-soft-fg)",
                  display: "inline-flex", alignItems: "center", justifyContent: "center",
                  fontSize: "20px", flexShrink: "0"
                }
              }, icon),
              h("span", { className: "col", style: { gap: "2px", minWidth: "0", flex: "1" } },
                h("strong", { style: { fontSize: "14px" } }, title),
                h("span", { className: "small muted", style: { wordBreak: "break-all", whiteSpace: "pre-line" } }, subtitle)
              )
            );
          openModal({
            title: "Share Pangu",
            body: h("div", { className: "col", style: { gap: "12px" } },
              h("span", { className: "small muted" }, `v${PANGU_WEB_VERSION} • Send the APK release or web app link`),
              shareOptionCard({
                icon: "📲",
                title: "Share Download Link",
                subtitle: `iOS & Web: ${PANGU_WEB_URL}\nAndroid: ${PANGU_RELEASE_URL}`,
                onClick: async () => {
                  const res = await shareAppText({
                    title: `Try Pangu v${PANGU_WEB_VERSION} (iOS, Web & Android)`,
                    text: `Pangu (பங்கு) v${PANGU_WEB_VERSION}\n\n${buildAppShareMessage(PANGU_WEB_URL, PANGU_RELEASE_URL)}`
                  });
                  if (res === "shared") showToast("Thanks for sharing Pangu!", "success");
                  else if (res === "copied") showToast("Share links copied!", "success");
                  else if (res === "failed") showToast("Could not share link.", "error");
                }
              }),
              shareOptionCard({
                icon: "🔗",
                title: "Share Web & iOS Link",
                subtitle: PANGU_WEB_URL,
                onClick: async () => {
                  const text = buildAppShareMessage(PANGU_WEB_URL, PANGU_RELEASE_URL);
                  const res = await shareAppText({ title: "Pangu (பங்கு) — Shared Expense Tracker", text });
                  if (res === "shared") showToast("Thanks for sharing Pangu!", "success");
                  else if (res === "copied") showToast("Share message copied!", "success");
                  else if (res === "failed") showToast("Could not share link.", "error");
                }
              })
            )
          });
        }
      }, "Share App (APK or Link)")
    ) : null,
    sec === "UPDATE" ? h("div", { className: "card col" },
      h("h2", null, "App Version & Install"),
      (() => {
        const easterUnlocked = state.teaTapCount >= 5;
        const hero = h("div", {
          className: "tea-kadai-card",
          role: "region",
          "aria-label": "Chai Kadai update showcase video"
        });
        const videoWrap = h("div", {
          className: "tea-kadai-video-wrap",
          onClick: () => {
            state.teaTapCount += 1;
            if (state.teaTapCount === 5) {
              showToast("Secret unlocked: Double Strong Meter Tea! ☕", "success", 4200);
            }
            const videoEl = videoWrap.querySelector("video");
            const nextRate = state.teaTapCount >= 5 ? 1.35 : 1.0;
            if (videoEl && videoEl.playbackRate !== nextRate) videoEl.playbackRate = nextRate;
            const badgeEl = hero.querySelector(".tea-kadai-badge");
            if (badgeEl) {
              badgeEl.textContent = state.teaTapCount >= 5
                ? "★ Secret Unlocked: Double Strong Meter Tea! ☕ ★"
                : `Chai Kadai • Snacks • Share (${5 - state.teaTapCount} more taps…)`;
            }
          }
        });
        const videoEl = h("video", {
          className: "tea-kadai-video",
          src: "/assets/update/pangu_tea_kadai_update.mp4?v=sync3",
          poster: "/assets/update/pangu_tea_kadai_poster.jpg",
          autoplay: true,
          muted: true,
          playsinline: true,
          preload: "metadata",
          "aria-label": "Tea master pouring meter tea while friends order chai"
        });
        videoEl.muted = true;
        videoEl.playsInline = true;
        videoEl.loop = false;
        const targetRate = easterUnlocked ? 1.35 : 1.0;
        if (videoEl.playbackRate !== targetRate) videoEl.playbackRate = targetRate;
        const replayBtn = h("button", {
          type: "button",
          className: "tea-kadai-mute-btn",
          style: { left: "8px", right: "auto", display: "none" },
          "aria-label": "Replay update video",
          title: "Replay video",
          onClick: (ev) => {
            ev.stopPropagation();
            replayBtn.style.display = "none";
            const rate = state.teaTapCount >= 5 ? 1.35 : 1.0;
            if (videoEl.playbackRate !== rate) videoEl.playbackRate = rate;
            videoEl.currentTime = 0;
            videoEl.play().catch(() => {});
          }
        }, "↻");
        videoEl.addEventListener("ended", () => {
          replayBtn.style.display = "inline-flex";
        });
        let syncBadgeEl = null;
        if (typeof state.updateProgress === "number") {
          const clamped = Math.max(0, Math.min(1, state.updateProgress));
          const pct = Math.round(clamped * 100);
          videoEl.autoplay = false;
          syncBadgeEl = h("span", {
            className: "badge",
            style: {
              position: "absolute",
              top: "8px",
              left: "8px",
              zIndex: "3",
              color: "#fde68a",
              background: "rgba(0,0,0,0.62)",
              borderColor: "rgba(251,191,36,0.35)",
              fontSize: "11px"
            }
          }, pct >= 100 ? "Ready • 100%" : `Sync • ${pct}%`);
          const applySeek = () => {
            if (videoEl.duration && Number.isFinite(videoEl.duration)) {
              videoEl.pause();
              const targetTime = clamped * videoEl.duration;
              if (clamped === 0 || clamped === 1 || Math.abs(videoEl.currentTime - targetTime) >= 0.12) {
                videoEl.currentTime = targetTime;
              }
              if (pct > 0 && pct < 100 && syncBadgeEl) {
                syncBadgeEl.textContent = `Sync • ${pct}% · ${targetTime.toFixed(1)}s / ${videoEl.duration.toFixed(1)}s`;
              }
              if (clamped >= 1) replayBtn.style.display = "inline-flex";
            }
          };
          if (videoEl.readyState >= 1) applySeek();
          else videoEl.addEventListener("loadedmetadata", applySeek, { once: true });
        }
        const muteBtn = h("button", {
          type: "button",
          className: "tea-kadai-mute-btn",
          "aria-label": "Unmute update video",
          title: "Toggle sound",
          onClick: (ev) => {
            ev.stopPropagation();
            videoEl.muted = !videoEl.muted;
            const canPlayWithSound = typeof state.updateProgress !== "number" || state.updateProgress >= 1;
            if (!videoEl.muted && canPlayWithSound) {
              if (videoEl.ended) {
                replayBtn.style.display = "none";
                videoEl.currentTime = 0;
              }
              if (videoEl.paused || videoEl.ended) {
                videoEl.play().catch(() => {});
              }
            }
            muteBtn.textContent = videoEl.muted ? "🔇" : "🔊";
            muteBtn.setAttribute("aria-label", videoEl.muted ? "Unmute update video" : "Mute update video");
          }
        }, "🔇");
        videoWrap.append(videoEl, ...(syncBadgeEl ? [syncBadgeEl] : []), replayBtn, muteBtn);
        hero.append(
          videoWrap,
          h("span", {
            className: "badge tea-kadai-badge",
            style: { color: "#fde68a", borderColor: "rgba(251,191,36,0.45)", background: "rgba(30,25,20,0.8)" }
          }, easterUnlocked
            ? "★ Secret Unlocked: Double Strong Meter Tea! ☕ ★"
            : `Chai Kadai • Snacks • Share`)
        );
        return hero;
      })(),
      h("span", { className: "body-sm muted" }, `Pangu PWA v${PANGU_WEB_VERSION} · ${isStandalonePwa() ? "Installed on Home Screen" : "Running in browser"}`),
      state.availableUpdate
        ? h("div", { className: "inline-banner banner-info" }, `New version v${state.availableUpdate.version} is available!`)
        : h("span", { className: "small muted" }, "Tap below to check for the latest web release."),
      h("button", {
        type: "button",
        className: "btn btn-primary btn-sm btn-full",
        onClick: async () => {
          if (state.availableUpdate) {
            await applyWebUpdate();
            return;
          }
          const found = await checkWebVersion(true);
          if (!found) showToast(`Pangu Web PWA is up to date (v${PANGU_WEB_VERSION}).`, "success");
        }
      }, state.availableUpdate ? `Update to v${state.availableUpdate.version}` : "Check for Updates"),
      renderInstallBanner(),
      h("a", { href: PANGU_RELEASE_URL, target: "_blank", rel: "noopener noreferrer", className: "btn btn-outline btn-sm btn-full" }, "Android APK Releases")
    ) : null,
    sec === "FEEDBACK" ? h("div", { className: "card col" },
      h("h2", null, "Anonymous Feedback"),
      h("span", { className: "body-sm muted" }, "Submitted anonymously — zero email, name, or user ID attached."),
      h("div", { className: "row-wrap", style: { gap: "6px" } },
        ...["Good", "Feature Idea", "Bug", "Other"].map((cat) =>
          h("button", {
            type: "button",
            className: `chip${state.feedbackCategory === cat ? " active" : ""}`,
            onClick: () => { state.feedbackCategory = cat; render(); }
          }, cat)
        )
      ),
      h("div", { className: "row", style: { gap: "6px", alignItems: "center" } },
        h("span", { className: "small muted", style: { fontWeight: "700" } }, "Rating:"),
        ...[1, 2, 3, 4, 5].map((star) => h("button", {
          type: "button",
          className: "icon-btn",
          style: { minWidth: "38px", minHeight: "38px", fontSize: "20px", color: star <= state.feedbackRating ? "var(--primary)" : "var(--muted)" },
          "aria-label": `${star} stars`,
          onClick: () => { state.feedbackRating = star; render(); }
        }, star <= state.feedbackRating ? "★" : "☆"))
      ),
      h("textarea", {
        className: "textarea",
        rows: 3,
        placeholder: "Share what's working well, a bug, or an idea…",
        value: state.feedbackDraft,
        onInput: (e) => { state.feedbackDraft = e.target.value; }
      }),
      h("button", {
        type: "button",
        className: "btn btn-primary btn-full",
        disabled: state.feedbackSubmitting,
        onClick: async () => {
          const msg = String(state.feedbackDraft || "").trim();
          if (!msg) {
            showToast("Please enter your feedback first.", "error");
            return;
          }
          state.feedbackSubmitting = true;
          render();
          try {
            await submitAnonymousFeedback({
              category: state.feedbackCategory,
              message: msg,
              rating: state.feedbackRating,
              appVersion: PANGU_WEB_VERSION
            });
            state.feedbackDraft = "";
            state.feedbackSubmitting = false;
            render();
            let closeThanks = () => {};
            closeThanks = openModal({
              title: "Thank You for Your Feedback!",
              subtitle: "Sent completely anonymously.",
              content: h("div", { className: "col", style: { gap: "12px" } },
                h("span", { className: "body-sm" }, "Zero email, name, or user ID was attached to your note."),
                h("span", { className: "small muted" }, `If you would like a personal reply, please write separately to ${PANGU_CREATOR_EMAIL}.`),
                h("div", { className: "grid-2" },
                  h("button", {
                    type: "button",
                    className: "btn btn-outline btn-sm",
                    onClick: async () => {
                      await copyToClipboard(PANGU_CREATOR_EMAIL);
                      showToast("Email copied!", "success");
                      closeThanks();
                    }
                  }, "Copy Email"),
                  h("button", {
                    type: "button",
                    className: "btn btn-primary btn-sm",
                    onClick: () => closeThanks()
                  }, "Done")
                )
              )
            });
          } catch (err) {
            state.feedbackSubmitting = false;
            render();
            showToast(err?.message || "Could not submit feedback.", "error");
          }
        }
      }, state.feedbackSubmitting ? "Submitting…" : "Submit Anonymously"),
      h("div", { className: "diff-box row-between", style: { gap: "8px" } },
        h("span", { className: "small muted", style: { flex: "1" } }, `Need a direct reply? Write separately to ${PANGU_CREATOR_EMAIL}`),
        h("button", {
          type: "button",
          className: "btn btn-outline btn-sm",
          onClick: async () => {
            const ok = await copyToClipboard(PANGU_CREATOR_EMAIL);
            showToast(ok ? "Email copied!" : "Could not copy email.", ok ? "success" : "error");
          }
        }, "Copy Email")
      )
    ) : null,
    sec === "SETTINGS" ? h("div", { className: "card col" },
      h("h2", null, "Credits"),
      h("div", { className: "row-between" },
        h("span", { className: "small muted" }, "Creator"),
        h("strong", { className: "body-sm" }, "Vasantharaidu")
      ),
      h("div", { className: "row-between" },
        h("span", { className: "small muted" }, "Name Courtesy"),
        h("strong", { className: "body-sm" }, "Karthikeyan Ramamurthy")
      ),
      h("div", { className: "row-between" },
        h("span", { className: "small muted" }, "Testing Courtesy"),
        h("strong", { className: "body-sm" }, "Kishore Kumar")
      ),
      h("div", { className: "col", style: { gap: "4px", marginTop: "4px" } },
        h("span", { className: "small muted" }, "Inspirations"),
        h("span", { className: "body-sm", style: { fontWeight: "600" } },
          "Narayana Sunder J · Nagarajan Vairaperumal · Sai Kapil · Peer Mohamed"
        )
      )
    ) : null,
    sec === "SETTINGS" ? h("div", { className: "card col" },
      h("h2", null, "CSV Template & Bulk Import"),
      h("span", { className: "small muted" }, "Fill group, members (email + phone) & expenses (EQUAL or EXACT)"),
      h("span", { className: "body-sm muted" }, "Download a template to edit in Excel or Google Sheets, fill real emails/phones and custom EXACT splits (e.g. Name:50.00;Name:70.00), then upload it as a synced group."),
      state.csvImportProgress
        ? h("div", { className: "col", style: { gap: "6px" } },
            h("div", { className: "bar-track" },
              h("div", {
                className: "bar-fill",
                style: { width: `${Math.round((state.csvImportProgress.done / state.csvImportProgress.total) * 100)}%` }
              })
            ),
            h("span", { className: "small text-primary", style: { fontWeight: "700" } },
              `Importing ${state.csvImportProgress.done} / ${state.csvImportProgress.total} transactions…`
            )
          )
        : h("div", { className: "grid-2" },
            h("button", {
              type: "button",
              className: "btn btn-outline btn-sm",
              onClick: () => {
                triggerCsvDownload("pangu_import_template.csv", buildBlankTemplateCsv());
                showToast("Blank CSV template downloaded!", "success");
              }
            }, "Blank CSV"),
            h("button", {
              type: "button",
              className: "btn btn-primary btn-sm",
              onClick: () => {
                const input = document.createElement("input");
                input.type = "file";
                input.accept = ".csv,text/csv";
                input.onchange = async () => {
                  const file = input.files?.[0];
                  if (!file) return;
                  try {
                    const text = await file.text();
                    const parsed = parseAndValidateCsv(text, file.name.replace(/\.csv$/i, ""));
                    state.csvImportProgress = { done: 0, total: parsed.expenses.length };
                    render();
                    const groupId = await importParsedCsvToFirestore(parsed, (done, total) => {
                      state.csvImportProgress = { done, total };
                      render();
                    });
                    state.csvImportProgress = null;
                    showToast(`Imported '${parsed.groupName}' (${parsed.expenses.length} txns · ₹${(parsed.totalPaise / 100).toFixed(2)})!`, "success", 4500);
                    navigateTo({ selectedGroupId: groupId, detailTab: "overview", viewingCycleId: parsed.cycleId });
                  } catch (err) {
                    state.csvImportProgress = null;
                    showToast(err?.message || "CSV import failed.", "error", 5500);
                    render();
                  }
                };
                input.click();
              }
            }, "Import CSV")
          )
    ) : null
  );
}

const NAV_ITEMS = [
  { id: "home", label: "Home", icon: "⌂" },
  { id: "groups", label: "Groups", icon: "◎" },
  { id: "activity", label: "Activity", icon: "◷" },
  { id: "profile", label: "Profile", icon: "☺" }
];

function render() {
  window.__PANGU_BOOTED__ = true;
  try { sessionStorage.removeItem("pangu_auto_repaired"); } catch {}
  clear(appRoot);
  if (!state.authReady) {
    appRoot.appendChild(h("div", { className: "boot-screen" },
      h("img", { src: "/icons/icon-192.png", alt: "Pangu", className: "boot-logo" }),
      h("div", { className: "boot-title" }, "Pangu · பங்கு"),
      h("div", { className: "boot-sub" }, "Connecting to your shared ledger…")
    ));
    return;
  }
  if (!state.user) {
    appRoot.appendChild(renderAuthScreen());
    return;
  }

  const goTab = (id) => {
    navigateTo({
      activeTab: id,
      selectedGroupId: null,
      detailTab: "overview",
      viewingCycleId: null,
      profileSection: id === "profile" ? "MENU" : state.profileSection
    });
  };

  const selectedGroup = state.groups.find((g) => g.id === state.selectedGroupId) || null;
  const globalThemeId = state.themeMode === "FOLLOW_PHONE"
    ? resolveSystemThemeId()
    : state.themeMode === "LIGHT"
      ? "LIQUID_GLASS"
      : state.themeMode === "DARK"
        ? "AURORA_GLASS"
        : state.theme;
  if (selectedGroup) {
    applyVisualStyle(
      state.groupThemeOverrides[selectedGroup.id] || globalThemeId,
      state.groupLayoutOverrides[selectedGroup.id] || state.layout
    );
  } else {
    applyVisualStyle(globalThemeId, state.layout);
  }
  const content = selectedGroup
    ? renderGroupDetailScreen({
      state: {
        group: selectedGroup,
        expenses: state.expensesByGroup[selectedGroup.id] || [],
        settlements: state.settlementsByGroup[selectedGroup.id] || [],
        adjustments: state.adjustmentsByGroup[selectedGroup.id] || [],
        messages: state.messagesByGroup[selectedGroup.id] || [],
        auditLogs: state.auditsByGroup[selectedGroup.id] || [],
        expenseChangeRequests: state.expenseChangeRequestsByGroup[selectedGroup.id] || [],
        user: state.user,
        currentUserPhotoDataUrl: state.profile?.photoDataUrl || "",
        detailTab: state.detailTab,
        viewingCycleId: state.viewingCycleId
      },
      actions: {
        onBack: () => goBack(),
        onTab: (t) => navigateTo({ detailTab: t }),
        onCycle: (c) => { state.viewingCycleId = c; render(); },
        onOpenGroupStyle: (grp) => openGroupStyleModal(grp),
        onSelectGroup: (gid) => navigateTo({ selectedGroupId: gid, detailTab: "overview", viewingCycleId: null })
      }
    })
    : state.activeTab === "groups" ? renderGroupsTab()
      : state.activeTab === "activity" ? renderActivityTab()
        : state.activeTab === "profile" ? renderProfileTab()
          : renderHomeTab();

  const rail = h("nav", { className: "side-rail", "aria-label": "Main navigation" },
    h("div", { className: "rail-brand" },
      h("img", { src: "/icons/icon-192.png", alt: "Pangu" }),
      h("span", null, "Pangu · பங்கு")
    ),
    NAV_ITEMS.map((item) => h("button", {
      type: "button",
      className: `rail-btn${!selectedGroup && state.activeTab === item.id ? " active" : ""}`,
      onClick: () => goTab(item.id)
    }, h("span", null, item.icon), h("span", null, item.label)))
  );

  const dock = h("nav", { className: "bottom-dock", "aria-label": "Bottom navigation" },
    NAV_ITEMS.map((item) => h("button", {
      type: "button",
      className: `dock-btn${!selectedGroup && state.activeTab === item.id ? " active" : ""}`,
      onClick: () => goTab(item.id)
    }, h("span", { className: "dock-icon" }, item.icon), h("span", null, item.label)))
  );

  const updateBanner = (state.availableUpdate && !state.updateDismissed)
    ? h("div", { className: "update-top-banner", role: "status" },
        h("div", { className: "col", style: { gap: "2px", minWidth: "0", flex: "1" } },
          h("strong", { className: "body-sm" }, `New version v${state.availableUpdate.version} available`),
          h("span", { className: "small" }, state.availableUpdate.notes || `You have v${PANGU_WEB_VERSION}. Tap Update to reload cleanly.`)
        ),
        h("div", { className: "row", style: { gap: "6px" } },
          h("button", {
            type: "button",
            className: "btn btn-primary btn-sm",
            onClick: () => applyWebUpdate()
          }, "Update"),
          h("button", {
            type: "button",
            className: "icon-btn",
            "aria-label": "Dismiss update banner",
            onClick: () => { state.updateDismissed = true; render(); }
          }, "✕")
        )
      )
    : null;

  const showQuickNav = Boolean(selectedGroup || state.activeTab !== "home" || state.profileSection !== "MENU");
  const quickNavBar = showQuickNav
    ? h("nav", { className: "quick-nav-bar", "aria-label": "Quick navigation" },
        h("button", {
          type: "button",
          className: "quick-nav-btn",
          "data-testid": "web-nav-back-btn",
          "aria-label": "Go back",
          onClick: () => goBack()
        }, "←", h("span", null, "Back")),
        h("span", { className: "quick-nav-crumb", "data-testid": "web-nav-crumb" }, getNavBreadcrumb(selectedGroup)),
        h("button", {
          type: "button",
          className: "quick-nav-btn",
          "data-testid": "web-nav-home-btn",
          "aria-label": "Go to Home",
          onClick: () => goHome()
        }, "⌂", h("span", null, "Home"))
      )
    : null;

  appRoot.appendChild(h("div", { className: "shell" },
    rail,
    h("main", { className: "main-col" },
      h("div", { className: "col-lg screen-animate" }, updateBanner, quickNavBar, content)
    ),
    dock
  ));
}

// --- Boot ---
applyThemeMode(state.themeMode);
captureDeepLink();

window.addEventListener("beforeinstallprompt", (ev) => {
  ev.preventDefault();
  state.deferredInstallPrompt = ev;
  render();
});

function compareVersions(a, b) {
  const pa = String(a || "").replace(/^v/, "").split(".").map((n) => parseInt(n, 10) || 0);
  const pb = String(b || "").replace(/^v/, "").split(".").map((n) => parseInt(n, 10) || 0);
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const diff = (pa[i] || 0) - (pb[i] || 0);
    if (diff !== 0) return diff;
  }
  return 0;
}

function canAutoApplyWebUpdate(targetVersion) {
  try {
    if (!targetVersion) return false;
    if (sessionStorage.getItem("pangu_auto_reloaded_for") === String(targetVersion)) return false;
    if (document.querySelector("#modal-root .modal-backdrop")) return false;
    const tag = (document.activeElement?.tagName || "").toUpperCase();
    if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return false;
    return true;
  } catch {
    return false;
  }
}

async function silentRefreshWebCaches() {
  try {
    if ("caches" in window) {
      const keys = await caches.keys();
      await Promise.all(keys.map((k) => caches.delete(k)));
    }
    if ("serviceWorker" in navigator) {
      const reg = await navigator.serviceWorker.getRegistration();
      if (reg) await reg.update().catch(() => {});
    }
  } catch {}
}

let lastWebVersionCheck = 0;
async function checkWebVersion(force = false) {
  if (!force && Date.now() - lastWebVersionCheck < 15 * 60 * 1000) return false;
  lastWebVersionCheck = Date.now();
  try {
    const res = await fetch(`/version.json?t=${Date.now()}`, { cache: "no-store" });
    if (!res.ok) return false;
    const data = await res.json();
    if (data?.version && compareVersions(data.version, PANGU_WEB_VERSION) > 0) {
      await silentRefreshWebCaches();
      if (canAutoApplyWebUpdate(data.version)) {
        try { sessionStorage.setItem("pangu_auto_reloaded_for", String(data.version)); } catch {}
        window.location.reload();
        return true;
      }
      state.availableUpdate = { version: data.version, notes: data.notes || "" };
      state.updateDismissed = false;
      render();
      return true;
    }
  } catch {}
  return false;
}

async function applyWebUpdate() {
  await silentRefreshWebCaches();
  window.location.reload();
}

checkWebVersion(true);
document.addEventListener("visibilitychange", () => {
  if (document.visibilityState === "visible") checkWebVersion(false);
});
setInterval(() => checkWebVersion(false), 30 * 60 * 1000);

if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    const hadController = Boolean(navigator.serviceWorker.controller);
    navigator.serviceWorker.addEventListener("controllerchange", async () => {
      if (!hadController) return;
      const versionKey = `sw-${Date.now()}`;
      if (canAutoApplyWebUpdate("sw-update")) {
        try { sessionStorage.setItem("pangu_auto_reloaded_for", "sw-update"); } catch {}
        await silentRefreshWebCaches();
        window.location.reload();
        return;
      }
      if (!state.availableUpdate) {
        state.availableUpdate = {
          version: "New",
          notes: `Updated version ready (current: v${PANGU_WEB_VERSION}). Tap Update to refresh.`,
          key: versionKey
        };
        state.updateDismissed = false;
        render();
      }
    });
    navigator.serviceWorker.register("/sw.js")
      .then((reg) => {
        state.swRegistered = true;
        reg.update().catch(() => {});
        document.addEventListener("visibilitychange", () => {
          if (document.visibilityState === "visible") {
            reg.update().catch(() => {});
          }
        });
      })
      .catch((err) => console.warn("SW register failed:", err));
  });
}

subscribeAuth(async (user) => {
  cleanupUserSubscriptions();
  state.authReady = true;
  state.user = user;
  render();
  if (user) {
    ensureUserProfile(user).catch((err) => console.warn("Profile init:", err?.message));
    unsubProfile = observeUserProfile(user.uid, (prof) => {
      state.profile = prof;
      if (prof?.selectedTheme || prof?.selectedLayout) {
        if (state.themeMode === "CUSTOM") {
          applyThemeAndLayout(prof.selectedTheme || state.theme, prof.selectedLayout || state.layout);
        } else {
          if (prof.selectedTheme) state.theme = prof.selectedTheme;
          if (prof.selectedLayout) state.layout = prof.selectedLayout;
        }
      }
      render();
    }, (err) => console.warn("Profile watch:", err?.message));
    unsubGroups = observeGroups(user.uid, (groups) => {
      state.groups = groups;
      syncGroupSubscriptions(groups);
      render();
    }, (err) => {
      showToast(err?.message || "Could not load groups.", "error", 4500);
    });
    unsubMyReq = observeMyPremiumRequest(user.uid, (req) => {
      state.myPremiumRequest = req;
      render();
    }, () => {});
    if (isAppOwnerEmail(user.email)) {
      unsubOwnerReqs = observeAllPremiumRequests((reqs) => {
        state.ownerRequests = reqs;
        render();
      }, (err) => console.warn("Owner reqs:", err?.message));
      unsubOwnerUsers = observeAllUsersForOwner((users) => {
        state.ownerUsers = users;
        render();
      }, (err) => console.warn("Owner users:", err?.message));
    }
    await handlePendingJoinIfReady();
  }
  render();
});

// Auto-play the 6-scene startup splash once per cold session unless opening a join/invite deep link.
(function maybeShowColdLaunchSplash() {
  try {
    const search = window.location.search || "";
    const hash = window.location.hash || "";
    const isDeepLink = /[?&](?:join|invite)=/i.test(search) || /#join/i.test(hash);
    if (!isDeepLink && !hasSplashBeenShown()) {
      mountStartupSplash({ autoPlay: true, showDebugControls: false });
    }
  } catch {}
})();

initPullToRefresh({
  isBlocked: () => !state.authReady || !state.user,
  onRefresh: async () => {
    try {
      const res = await syncFromServer(state.user.uid, state.selectedGroupId);
      render();
      showToast(
        res?.scope === "group" ? "Refreshed latest group data" : "Refreshed latest data",
        "success",
        1600
      );
    } catch {
      showToast("Could not refresh right now — showing saved data", "warning", 2200);
    }
  }
});

