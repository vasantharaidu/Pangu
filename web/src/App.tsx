import { useEffect, useMemo, useState } from "react";
import {
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signOut,
  type User,
} from "firebase/auth";
import {
  collection,
  doc,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  where,
} from "firebase/firestore";
import {
  ArrowDownLeft,
  ArrowLeft,
  ArrowUpRight,
  ChevronRight,
  Coins,
  Home,
  Activity,
  UserRound,
  ChartNoAxesCombined,
  MessageCircle,
  ContactRound,
  LogOut,
  Pencil,
  Plus,
  ShieldCheck,
  Share2,
  Users,
  Wallet,
} from "lucide-react";
import { auth, db, firebaseConfigReady, firebaseSetupHint } from "./firebase";
import ExpenseEditor, { type ExpenseInput } from "./ExpenseEditor";
import GroupCreator, { type NewGroupInput } from "./GroupCreator";

type Member = {
  memberId: string;
  name: string;
  phone?: string;
  email?: string;
  upiId?: string;
  uid?: string;
  active?: boolean;
};

type PanguGroup = {
  id: string;
  name: string;
  description?: string;
  currency?: string;
  memberUids?: string[];
  activeMemberIds?: string[];
  archived?: boolean;
  activeCycleId?: string;
  closedCycles?: string[];
  members?: Record<string, Partial<Member>>;
  memberBalancesPaise?: Record<string, number | string>;
};

type Expense = {
  id: string;
  title: string;
  category: string;
  amountPaise: number;
  paidByMemberId: string;
  cycleId: string;
  expenseDateMillis?: number;
  isLateEntry?: boolean;
  deleted?: boolean;
  splitType?: string;
  splitsPaise?: Record<string, number | string>;
  notes?: string;
  originalCycleId?: string;
  createdBy?: string;
  createdAt?: { toMillis?: () => number } | null;
};

type Reminder = {
  key: string;
  groupId: string;
  groupName: string;
  otherName: string;
  amountPaise: number;
  receive: boolean;
};

const money = (paise: number) =>
  new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 2 })
    .format((paise || 0) / 100);

const cycleLabel = (cycle?: string) => {
  if (!cycle || !/^\d{4}-\d{2}$/.test(cycle)) return "Current month";
  return new Date(Number(cycle.slice(0, 4)), Number(cycle.slice(5, 7)) - 1, 1)
    .toLocaleDateString("en-IN", { month: "long", year: "numeric" });
};

const readMembers = (group: PanguGroup): Member[] =>
  Object.entries(group.members || {}).map(([key, raw]) => ({
    memberId: raw.memberId || key,
    name: raw.name || "Member",
    phone: raw.phone || "",
    email: raw.email || "",
    upiId: raw.upiId || "",
    uid: raw.uid || "",
    active: raw.active !== false,
  }));

function remindersFor(groups: PanguGroup[], uid: string, email: string): Reminder[] {
  const result: Reminder[] = [];
  for (const group of groups) {
    const members = readMembers(group);
    const self = members.find((m) => m.uid === uid) ||
      (email ? members.find((m) => m.email?.toLowerCase() === email.toLowerCase()) : undefined);
    if (!self || self.active === false) continue;

    const balances = Object.entries(group.memberBalancesPaise || {})
      .map(([memberId, value]) => ({ memberId, amount: Math.round(Number(value) || 0) }))
      .filter((entry) => entry.amount !== 0);
    const creditors = balances.filter((entry) => entry.amount > 0).sort((a, b) => b.amount - a.amount);
    const debtors = balances.filter((entry) => entry.amount < 0).map((entry) => ({ ...entry, amount: -entry.amount }))
      .sort((a, b) => b.amount - a.amount);

    let ci = 0;
    let di = 0;
    while (ci < creditors.length && di < debtors.length) {
      const credit = creditors[ci];
      const debit = debtors[di];
      const amount = Math.min(credit.amount, debit.amount);
      if (credit.memberId === self.memberId) {
        const other = members.find((m) => m.memberId === debit.memberId);
        result.push({
          key: group.id + "-" + debit.memberId + "-receive",
          groupId: group.id,
          groupName: group.name,
          otherName: other?.name || "Member",
          amountPaise: amount,
          receive: true,
        });
      } else if (debit.memberId === self.memberId) {
        const other = members.find((m) => m.memberId === credit.memberId);
        result.push({
          key: group.id + "-" + credit.memberId + "-pay",
          groupId: group.id,
          groupName: group.name,
          otherName: other?.name || "Member",
          amountPaise: amount,
          receive: false,
        });
      }
      credit.amount -= amount;
      debit.amount -= amount;
      if (credit.amount === 0) ci += 1;
      if (debit.amount === 0) di += 1;
    }
  }
  return result;
}

function initials(name: string) {
  return name.trim().split(/\s+/).slice(0, 2).map((part) => part[0]?.toUpperCase() || "").join("") || "P";
}

function PanguLogo({ small = false }: { small?: boolean }) {
  return (
    <svg className={small ? "brand-mark small" : "brand-mark"} viewBox="0 0 512 512" role="img" aria-label="Pangu பங்கு" xmlns="http://www.w3.org/2000/svg">
      <defs><linearGradient id="pangu-logo-bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor="#0B4A46" /><stop offset="1" stopColor="#073E3C" /></linearGradient></defs>
      <rect width="512" height="512" rx="112" fill="url(#pangu-logo-bg)" />
      <circle cx="256" cy="226" r="142" fill="none" stroke="#E9A817" strokeWidth="16" />
      <path d="M180 168h105c48 0 78 27 78 70s-30 70-78 70h-35v48h-70V168zm70 58v54h29c17 0 27-10 27-27s-10-27-27-27h-29z" fill="#FFF5D8" />
      <path d="M150 390h212" stroke="#E9A817" strokeWidth="16" strokeLinecap="round" />
    </svg>
  );
}

export default function App() {
  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [groups, setGroups] = useState<PanguGroup[]>([]);
  const [groupsLoading, setGroupsLoading] = useState(false);
  const [selectedGroupId, setSelectedGroupId] = useState<string | null>(null);
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [expensesLoading, setExpensesLoading] = useState(false);
  const [error, setError] = useState("");
  const [editorOpen, setEditorOpen] = useState(false);
  const [editingExpense, setEditingExpense] = useState<Expense | null>(null);
  const [savingExpense, setSavingExpense] = useState(false);
  const [groupCreatorOpen, setGroupCreatorOpen] = useState(false);
  const [savingGroup, setSavingGroup] = useState(false);
  const [inviteMessage, setInviteMessage] = useState("");
  const [mainTab, setMainTab] = useState<"home" | "groups" | "activity" | "profile">("home");
  const [groupTab, setGroupTab] = useState<"overview" | "activity" | "members" | "chat" | "chart">("overview");

  useEffect(() => {
    if (!auth) {
      setAuthReady(true);
      return;
    }
    return onAuthStateChanged(auth, (nextUser) => {
      setUser(nextUser);
      setAuthReady(true);
    });
  }, []);

  useEffect(() => {
    if (!db || !user) {
      setGroups([]);
      return;
    }
    setGroupsLoading(true);
    const q = query(collection(db, "groups"), where("memberUids", "array-contains", user.uid));
    return onSnapshot(q, (snapshot) => {
      const next = snapshot.docs.map((doc) => ({ id: doc.id, ...doc.data() } as PanguGroup))
        .filter((group) => group.archived !== true)
        .sort((a, b) => a.name.localeCompare(b.name));
      setGroups(next);
      setGroupsLoading(false);
      setError("");
    }, (err) => {
      setGroupsLoading(false);
      setError(err.message || "Unable to load your groups.");
    });
  }, [user]);

  const selectedGroup = groups.find((group) => group.id === selectedGroupId) || null;

  useEffect(() => {
    if (!db || !selectedGroup) {
      setExpenses([]);
      return;
    }
    setExpensesLoading(true);
    const q = query(
      collection(db, "groups", selectedGroup.id, "expenses"),
      orderBy("createdAt", "desc"),
    );
    return onSnapshot(q, (snapshot) => {
      setExpenses(snapshot.docs.map((doc) => ({ id: doc.id, ...doc.data() } as Expense))
        .filter((expense) => expense.deleted !== true));
      setExpensesLoading(false);
    }, (err) => {
      setExpensesLoading(false);
      setError(err.message || "Unable to load group expenses.");
    });
  }, [selectedGroup?.id]);

  const reminders = useMemo(
    () => user ? remindersFor(groups, user.uid, user.email || "") : [],
    [groups, user],
  );
  const totalReceivable = reminders.filter((item) => item.receive).reduce((sum, item) => sum + item.amountPaise, 0);
  const totalPayable = reminders.filter((item) => !item.receive).reduce((sum, item) => sum + item.amountPaise, 0);


  async function saveExpense(input: ExpenseInput) {
    if (!db || !user || !selectedGroup) return;
    setSavingExpense(true);
    setError("");
    try {
      const groupRef = doc(db, "groups", selectedGroup.id);
      const expenseRef = editingExpense
        ? doc(db, "groups", selectedGroup.id, "expenses", editingExpense.id)
        : doc(collection(db, "groups", selectedGroup.id, "expenses"));
      const auditRef = doc(collection(db, "groups", selectedGroup.id, "audit_logs"));
      const messageRef = doc(collection(db, "groups", selectedGroup.id, "messages"));
      const cycleFromDate = new Date(input.expenseDateMillis);
      const dateCycle = cycleFromDate.getFullYear() + "-" + String(cycleFromDate.getMonth() + 1).padStart(2, "0");
      await runTransaction(db, async (tx) => {
        const groupSnap = await tx.get(groupRef);
        if (!groupSnap.exists()) throw new Error("Group not found.");
        const group = { id: groupSnap.id, ...groupSnap.data() } as PanguGroup;
        if (group.archived) throw new Error("This group is archived.");
        if (!group.memberUids?.includes(user.uid)) throw new Error("Your account is no longer an active group member.");
        if (!group.activeCycleId) throw new Error("This group has no open accounting month.");
        if (dateCycle > group.activeCycleId) throw new Error("Future-dated expenses cannot be added.");
        const isLateEntry = dateCycle < group.activeCycleId;
        const activeMembers = readMembers(group).filter((member) => member.active !== false);
        const activeIds = new Set(activeMembers.map((member) => member.memberId));
        if (!activeIds.has(input.paidByMemberId)) throw new Error("Choose an active group member as payer.");
        if (Object.keys(input.splitsPaise).some((id) => !activeIds.has(id))) throw new Error("A split refers to a member who is no longer active.");
        if (Object.values(input.splitsPaise).some((share) => !Number.isSafeInteger(share) || share < 0)) throw new Error("Split shares must be valid non-negative paise amounts.");
        if (Object.values(input.splitsPaise).reduce((sum, share) => sum + share, 0) !== input.amountPaise) throw new Error("Split shares must equal the expense amount.");

        const balances: Record<string, number> = Object.fromEntries(
          Object.entries(group.memberBalancesPaise || {}).map(([id, value]) => [id, Math.round(Number(value) || 0)])
        );
        const applyDelta = (amount: number, payer: string, splits: Record<string, number>, direction: 1 | -1) => {
          balances[payer] = (balances[payer] || 0) + amount * direction;
          Object.entries(splits).forEach(([id, share]) => {
            balances[id] = (balances[id] || 0) - share * direction;
          });
        };
        let beforeState: Record<string, string> = {};
        if (editingExpense) {
          const existingSnap = await tx.get(expenseRef);
          if (!existingSnap.exists()) throw new Error("Expense not found.");
          const existing = existingSnap.data() as Expense;
          if (existing.deleted) throw new Error("This expense was already removed.");
          if (existing.cycleId !== group.activeCycleId || existing.isLateEntry) {
            throw new Error("Only expenses in the currently open month can be edited here. Closed-month corrections need the late-entry workflow.");
          }
          const oldSplits = Object.fromEntries(Object.entries(existing.splitsPaise || {}).map(([id, value]) => [id, Math.round(Number(value) || 0)]));
          applyDelta(existing.amountPaise, existing.paidByMemberId, oldSplits, -1);
          beforeState = {
            title: existing.title || "",
            amount: money(existing.amountPaise || 0),
            category: existing.category || "General",
            paidBy: activeMembers.find((m) => m.memberId === existing.paidByMemberId)?.name || existing.paidByMemberId,
            splitType: existing.splitType || "EQUAL",
          };
        }
        applyDelta(input.amountPaise, input.paidByMemberId, input.splitsPaise, 1);
        if (Object.values(balances).reduce((sum, value) => sum + value, 0) !== 0) {
          throw new Error("Balance validation failed. No changes were saved.");
        }
        const memberNames = Object.fromEntries(activeMembers.map((member) => [member.memberId, member.name]));
        const actorName = (user.displayName || user.email || "Member").slice(0, 80);
        const originalCycleId = dateCycle;
        const payload = {
          groupId: selectedGroup.id,
          cycleId: group.activeCycleId,
          originalCycleId,
          expenseDateMillis: input.expenseDateMillis,
          isLateEntry,
          title: input.title,
          category: input.category,
          amountPaise: input.amountPaise,
          paidByMemberId: input.paidByMemberId,
          splitType: input.splitType,
          splitsPaise: input.splitsPaise,
          notes: input.notes,
          deleted: false,
          createdBy: editingExpense?.createdBy || user.uid,
          updatedBy: user.uid,
          memberUids: group.memberUids || [],
          ...(editingExpense ? {} : { createdAt: serverTimestamp() }),
          updatedAt: serverTimestamp(),
        };
        const afterState = {
          title: input.title,
          amount: money(input.amountPaise),
          category: input.category,
          paidBy: memberNames[input.paidByMemberId] || input.paidByMemberId,
          splitType: input.splitType,
          cycleId: group.activeCycleId || dateCycle,
          expenseDateMillis: String(input.expenseDateMillis),
        };
        tx.set(expenseRef, payload, { merge: Boolean(editingExpense) });
        tx.update(groupRef, { memberBalancesPaise: balances, updatedAt: serverTimestamp() });
        tx.set(auditRef, {
          groupId: selectedGroup.id,
          cycleId: group.activeCycleId,
          actionType: isLateEntry
            ? (editingExpense ? "LATE_EXPENSE_CORRECTED" : "LATE_EXPENSE_CREATED")
            : (editingExpense ? "EXPENSE_CORRECTED" : "EXPENSE_CREATED"),
          targetId: expenseRef.id,
          targetLabel: input.title.slice(0, 160),
          actorId: user.uid,
          actorName,
          reason: isLateEntry
            ? (editingExpense ? "Corrected late expense from Pangu Web" : "Added late expense from Pangu Web")
            : (editingExpense ? "Corrected expense from Pangu Web" : "Added expense from Pangu Web"),
          beforeState,
          afterState,
          memberUids: group.memberUids || [],
          timestamp: serverTimestamp(),
        });
        tx.set(messageRef, {
          groupId: selectedGroup.id,
          cycleId: group.activeCycleId,
          type: "EXPENSE_UPDATE",
          senderId: user.uid,
          senderName: actorName,
          body: (isLateEntry ? "Late expense" : "Expense") + (editingExpense ? " was corrected: " : " added: ") + "\"" + input.title + "\" (" + money(input.amountPaise) + ") dated " + dateCycle + ".",
          metadata: { expenseId: expenseRef.id, action: editingExpense ? "CORRECTED" : "CREATED" },
          memberUids: group.memberUids || [],
          createdAt: serverTimestamp(),
        });
      });
      setEditorOpen(false);
      setEditingExpense(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to save this expense.");
    } finally {
      setSavingExpense(false);
    }
  }

  async function createGroup(input: NewGroupInput) {
    if (!db || !user) return;
    setSavingGroup(true);
    setError("");
    try {
      const groupRef = doc(collection(db, "groups"));
      const cycle = new Date();
      const cycleId = cycle.getFullYear() + "-" + String(cycle.getMonth() + 1).padStart(2, "0");
      const members: Record<string, Record<string, unknown>> = {};
      const balances: Record<string, number> = {};
      const identityByEmail: Record<string, { memberId: string; uid: string }> = {};
      const selfId = user.uid;
      const selfEmail = (user.email || "").trim().toLowerCase();
      members[selfId] = {
        memberId: selfId,
        name: (user.displayName || user.email || "Member").trim().slice(0, 80),
        phone: "",
        email: selfEmail,
        upiId: "",
        uid: selfId,
        active: true,
      };
      balances[selfId] = 0;
      if (selfEmail) identityByEmail[selfEmail] = { memberId: selfId, uid: selfId };

      for (const member of input.members) {
        const email = member.email.trim().toLowerCase();
        const phone = member.phone.trim();
        if (Object.keys(members).length >= 50) throw new Error("A group can have up to 50 members.");
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) throw new Error("Enter a valid email address for " + member.name + ".");
        if (!/^\+?[0-9]{10,13}$/.test(phone)) throw new Error("Enter a valid 10–13 digit mobile number for " + member.name + ".");
        if (identityByEmail[email]) throw new Error("This email address is already used in the group.");
        if (Object.values(members).some((m) => m.phone === phone)) throw new Error("This mobile number is already used in the group.");
        const memberId = "mem_" + crypto.randomUUID().replace(/-/g, "").slice(0, 8);
        members[memberId] = {
          memberId,
          name: member.name.trim().slice(0, 80),
          phone,
          email,
          upiId: member.upiId.trim().slice(0, 120),
          uid: "",
          active: true,
        };
        balances[memberId] = 0;
        identityByEmail[email] = { memberId, uid: "" };
      }

      await runTransaction(db, async (tx) => {
        tx.set(groupRef, {
          name: input.name.trim(),
          description: input.description.trim(),
          currency: "INR",
          createdBy: user.uid,
          memberUids: [user.uid],
          activeMemberIds: Object.keys(members),
          memberEmails: Object.keys(identityByEmail).sort(),
          memberIdentityByEmail: identityByEmail,
          archived: false,
          members,
          activeCycleId: cycleId,
          closedCycles: [],
          processedTransactions: [],
          openingBalancesByCycle: { [cycleId]: {} },
          memberBalancesPaise: balances,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      });
      setGroupCreatorOpen(false);
      setSelectedGroupId(groupRef.id);
      setInviteMessage("Group created. You can copy its invitation link below.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to create this group.");
    } finally {
      setSavingGroup(false);
    }
  }

  async function copyGroupInvite(groupId: string) {
    const url = "https://gen-lang-client-0094084672.web.app/join?groupId=" + encodeURIComponent(groupId);
    try {
      await navigator.clipboard.writeText(url);
      setInviteMessage("Invitation link copied. Share it with your group members.");
    } catch {
      setInviteMessage("Copy was blocked by this browser. You can copy this link: " + url);
    }
  }

  async function handleGoogleSignIn() {
    if (!auth) return;
    setError("");
    try {
      const provider = new GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });
      await signInWithPopup(auth, provider);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to start Google sign-in.");
    }
  }

  async function handleSignOut() {
    if (auth) await signOut(auth);
    setSelectedGroupId(null);
  }

  if (!firebaseConfigReady) {
    return (
      <main className="setup-screen">
        <div className="setup-card glass">
          <PanguLogo />
          <p className="eyebrow">PANGU WEB</p>
          <h1>One Pangu. Every screen.</h1>
          <p className="muted">{firebaseSetupHint}</p>
          <div className="setup-note"><ShieldCheck size={18} /> Firebase client configuration is public app configuration. Never paste a service-account key here.</div>
        </div>
      </main>
    );
  }

  if (!authReady) {
    return <main className="center-screen"><div className="loader" /><span>Opening Pangu…</span></main>;
  }

  if (!user) {
    return (
      <main className="setup-screen">
        <div className="login-card glass">
          <PanguLogo />
          <p className="eyebrow">PANGU • பங்கு</p>
          <h1>Shared expenses, made simple.</h1>
          <p className="muted">Your groups, expenses and balances — synced with the same Pangu account you use on Android.</p>
          <button className="primary-button" onClick={handleGoogleSignIn}>
            <span className="google-g">G</span> Continue with Google
          </button>
          <p className="tiny-note"><ShieldCheck size={14} /> Secure sign-in • No subscription • No SMS charges</p>
          {error && <p className="error-text">{error}</p>}
        </div>
      </main>
    );
  }

  return (
    <main className="app-shell">
      <header className="topbar glass">
        <button className="brand-button" onClick={() => { setSelectedGroupId(null); setMainTab("home"); }} aria-label="Pangu Home">
          <PanguLogo small /><span className="brand-word">Pangu</span>
        </button>
        <div className="topbar-right">
          <span className="user-chip"><span className="avatar">{initials(user.displayName || user.email || "P")}</span><span>{user.displayName || user.email}</span></span>
          <button className="icon-button" onClick={handleSignOut} aria-label="Sign out" title="Sign out"><LogOut size={18} /></button>
        </div>
      </header>

      <div className="content-wrap">
        {mainTab === "home" && <>
        <section className="welcome-row">
          <div>
            <p className="eyebrow">YOUR MONEY, IN BALANCE</p>
            <h1>Hello, {(user.displayName || "there").split(" ")[0]}.</h1>
            <p className="muted">A clear view of what you share, owe and receive.</p>
          </div>
          <div className="sync-pill"><span className="live-dot" /> Live sync</div>
        </section>

        {error && <div className="error-banner">{error}</div>}

        <section className="summary-grid">
          <article className="summary-card glass receivable">
            <div className="summary-icon"><ArrowDownLeft size={20} /></div>
            <p>You will receive</p><strong>{money(totalReceivable)}</strong>
            <span>{reminders.filter((item) => item.receive).length} personal reminders</span>
          </article>
          <article className="summary-card glass payable">
            <div className="summary-icon"><ArrowUpRight size={20} /></div>
            <p>You need to pay</p><strong>{money(totalPayable)}</strong>
            <span>{reminders.filter((item) => !item.receive).length} personal reminders</span>
          </article>
          <article className="summary-card glass neutral">
            <div className="summary-icon"><Users size={20} /></div>
            <p>Your groups</p><strong>{groups.length}</strong>
            <span>Shared with your account</span>
          </article>
        </section>

        {reminders.length > 0 && (
          <section className="section-block">
            <div className="section-heading"><div><p className="eyebrow">ONLY VISIBLE TO YOU</p><h2>Your reminders</h2></div><span className="count-pill">{reminders.length}</span></div>
            <div className="reminder-grid">
              {reminders.map((item) => (
                <button className="reminder-card glass" key={item.key} onClick={() => { setSelectedGroupId(item.groupId); setGroupTab("overview"); setMainTab("groups"); }}>
                  <span className={item.receive ? "reminder-symbol receive" : "reminder-symbol pay"}>
                    {item.receive ? <ArrowDownLeft size={18} /> : <ArrowUpRight size={18} />}
                  </span>
                  <span className="reminder-copy"><strong>{item.receive ? "Receive from" : "Pay to"} {item.otherName}</strong><small>{item.groupName}</small></span>
                  <b className={item.receive ? "amount positive" : "amount negative"}>{money(item.amountPaise)}</b>
                  <ChevronRight size={16} className="chevron" />
                </button>
              ))}
            </div>
          </section>
        )}

        </>}
        {mainTab === "groups" && <section className="section-block groups-screen">
          <div className="section-heading"><div><p className="eyebrow">YOUR SHARED SPACES</p><h2>Groups</h2></div><div className="expense-heading-actions"><span className="count-pill">{groups.length}</span><button className="add-expense-button" onClick={() => { setError(""); setGroupCreatorOpen(true); }}><Plus size={15} /> Create group</button></div></div>
          {groupsLoading ? <div className="loading-card glass"><div className="loader" /> Loading your groups…</div> :
            groups.length === 0 ? <div className="empty-card glass"><Users size={28} /><strong>No groups found</strong><span>Groups linked to this Google account will appear here.</span></div> :
            <div className="group-grid">
              {groups.map((group) => {
                const members = readMembers(group).filter((member) => member.active !== false);
                const net = Number(group.memberBalancesPaise?.[members.find((m) => m.uid === user.uid)?.memberId || ""] || 0);
                return (
                  <button className="group-card glass" key={group.id} onClick={() => { setSelectedGroupId(group.id); setGroupTab("overview"); }}>
                    <div className="group-card-top"><span className="group-icon"><Wallet size={19} /></span><ChevronRight size={17} /></div>
                    <strong>{group.name}</strong>
                    <span className="muted">{members.length} members • {cycleLabel(group.activeCycleId)}</span>
                    <div className="group-card-bottom"><span>{net > 0 ? "You are owed" : net < 0 ? "You owe" : "All settled"}</span><b className={net > 0 ? "positive" : net < 0 ? "negative" : ""}>{money(Math.abs(net))}</b></div>
                  </button>
                );
              })}
            </div>
          }
        </section>}
        {mainTab === "groups" && selectedGroup && (
          <section className="group-detail glass">
            <div className="detail-heading">
              <button className="back-button" onClick={() => setSelectedGroupId(null)}><ArrowLeft size={17} /> Back to groups</button>
              <div><p className="eyebrow">GROUP OVERVIEW</p><h2>{selectedGroup.name}</h2><p className="muted">{cycleLabel(selectedGroup.activeCycleId)} • {readMembers(selectedGroup).filter((m) => m.active !== false).length} active members</p></div>
            </div>
            <div className="group-tabs" role="tablist" aria-label="Group sections">
              {([
                ["overview", "Overview", Wallet],
                ["activity", "Activity", Activity],
                ["members", "Member", ContactRound],
                ["chat", "Chat", MessageCircle],
                ["chart", "Chart", ChartNoAxesCombined],
              ] as const).map(([key, label, Icon]) => (
                <button key={key} className={groupTab === key ? "group-tab active" : "group-tab"} onClick={() => setGroupTab(key)} role="tab" aria-selected={groupTab === key}>
                  <Icon size={15} /><span>{label}</span>
                </button>
              ))}
            </div>
            {groupTab === "overview" && <>
              <div className="group-overview-grid">
                <article className="mini-stat"><span>Active members</span><strong>{readMembers(selectedGroup).filter((m) => m.active !== false).length}</strong></article>
                <article className="mini-stat"><span>Expenses</span><strong>{expenses.length}</strong></article>
                <article className="mini-stat"><span>Current cycle</span><strong>{cycleLabel(selectedGroup.activeCycleId)}</strong></article>
              </div>
              <div className="member-row">{readMembers(selectedGroup).filter((m) => m.active !== false).map((member) => <span className="member-pill" key={member.memberId}><span className="avatar tiny">{initials(member.name)}</span>{member.name}</span>)}</div>
              <div className="group-share-row"><button className="secondary-button" onClick={() => copyGroupInvite(selectedGroup.id)}><Share2 size={15} /> Copy invitation link</button>{inviteMessage && <span className="group-share-message">{inviteMessage}</span>}</div>
              <div className="section-heading compact"><div><p className="eyebrow">QUICK VIEW</p><h3>Recent expenses</h3></div><button className="text-link" onClick={() => setGroupTab("activity")}>See all activity <ChevronRight size={14}/></button></div>
              {expenses.slice(0, 3).map((expense) => <div className="expense-row" key={expense.id}><span className="expense-icon"><Coins size={17}/></span><span className="expense-copy"><strong>{expense.title || "Expense"}</strong><small>{expense.category || "General"}</small></span><b>{money(expense.amountPaise || 0)}</b></div>)}
            </>}
            {groupTab === "activity" && <div className="group-activity-panel">
              <div className="section-heading compact"><div><p className="eyebrow">GROUP LEDGER</p><h3>Expenses</h3></div><div className="expense-heading-actions"><span className="count-pill">{expenses.length}</span><button className="add-expense-button" onClick={() => { setEditingExpense(null); setError(""); setEditorOpen(true); }}><Plus size={15} /> Add expense</button></div></div>
            {expensesLoading ? <div className="loading-card"><div className="loader" /> Loading expenses…</div> :
              expenses.length === 0 ? <div className="empty-card"><Coins size={26} /><strong>No expenses yet</strong><span>Expenses in this group will appear here.</span></div> :
              <div className="expense-list">
                {expenses.slice(0, 30).map((expense) => {
                  const payer = readMembers(selectedGroup).find((member) => member.memberId === expense.paidByMemberId)?.name || "Member";
                  const when = expense.expenseDateMillis ? new Date(expense.expenseDateMillis) :
                    expense.createdAt?.toMillis ? new Date(expense.createdAt.toMillis()) : null;
                  return (
                    <div className="expense-row" key={expense.id}>
                      <span className="expense-icon"><Coins size={17} /></span>
                      <span className="expense-copy"><strong>{expense.title || "Expense"}</strong><small>{expense.category || "General"} • Paid by {payer}{when ? " • " + when.toLocaleDateString("en-IN") : ""}{expense.isLateEntry ? " • Late entry" : ""}</small></span>
                      <b>{money(expense.amountPaise || 0)}</b>
                      {expense.cycleId === selectedGroup.activeCycleId && !expense.isLateEntry && <button className="expense-edit-button" onClick={() => { setEditingExpense(expense); setEditorOpen(true); }} aria-label={"Edit " + expense.title} title="Edit expense"><Pencil size={15} /></button>}
                    </div>
                  );
                })}
              </div>
            }
            </div>}
            {groupTab === "members" && <div className="member-directory">{readMembers(selectedGroup).map((member) => <article className="member-card glass" key={member.memberId}><span className="avatar">{initials(member.name)}</span><div><strong>{member.name}</strong><small>{member.active === false ? "Inactive member" : "Active member"}</small><small>{member.email || "No email recorded"}</small></div></article>)}</div>}
            {groupTab === "chat" && <div className="empty-card group-placeholder"><MessageCircle size={25}/><strong>Group chat</strong><span>Web chat is planned for a later PWA update.</span></div>}
            {groupTab === "chart" && <div className="empty-card group-placeholder"><ChartNoAxesCombined size={25}/><strong>Group charts</strong><span>Detailed charts and monthly comparisons are planned for a later PWA update.</span></div>}
          </section>
        )}

        {mainTab === "activity" && <section className="section-block page-panel glass"><p className="eyebrow">YOUR GROUP LEDGER</p><h2>Activity</h2><p className="muted">{selectedGroup ? "Showing recent activity for " + selectedGroup.name + "." : "Choose a group to view its expense activity."}</p><div className="group-grid">{groups.map(group => <button className="group-card glass" key={group.id} onClick={() => { setSelectedGroupId(group.id); setMainTab("groups"); setGroupTab("activity"); }}><strong>{group.name}</strong><span className="muted">Open group activity</span></button>)}</div></section>}
        {mainTab === "profile" && <section className="section-block page-panel glass"><p className="eyebrow">YOUR ACCOUNT</p><h2>Profile</h2><div className="profile-card"><span className="avatar profile-avatar">{initials(user.displayName || user.email || "P")}</span><div><strong>{user.displayName || "Pangu member"}</strong><small>{user.email || "Google account"}</small></div></div><div className="profile-facts"><span>Groups joined<strong>{groups.length}</strong></span><span>Sign-in<strong>Google</strong></span><span>Sync<strong>Live</strong></span></div><button className="secondary-button signout-button" onClick={handleSignOut}><LogOut size={16}/> Sign out</button></section>}

        {groupCreatorOpen && <GroupCreator busy={savingGroup} onClose={() => { if (!savingGroup) setGroupCreatorOpen(false); }} onCreate={createGroup} />}
        {selectedGroup && editorOpen && <ExpenseEditor group={selectedGroup} expense={editingExpense} busy={savingExpense} onClose={() => { if (!savingExpense) { setEditorOpen(false); setEditingExpense(null); } }} onSave={saveExpense} />}

        <footer className="footer-note"><ShieldCheck size={14} /> Your data stays in your existing Pangu Firebase project. This web version does not send notifications or SMS.</footer>
      </div>
      <nav className="bottom-dock glass" aria-label="Main navigation">
        {([
          ["home", "Home", Home],
          ["groups", "Groups", Users],
          ["activity", "Activity", Activity],
          ["profile", "Profile", UserRound],
        ] as const).map(([key, label, Icon]) => <button key={key} className={mainTab === key ? "dock-item active" : "dock-item"} onClick={() => { setMainTab(key); if (key !== "groups") setSelectedGroupId(null); }} aria-current={mainTab === key ? "page" : undefined}><Icon size={19}/><span>{label}</span></button>)}
      </nav>
    </main>
  );
}
