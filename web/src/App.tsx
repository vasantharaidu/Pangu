import { useEffect, useMemo, useState } from "react";
import {
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithRedirect,
  signOut,
  getRedirectResult,
  type User,
} from "firebase/auth";
import {
  collection,
  onSnapshot,
  orderBy,
  query,
  where,
  type DocumentData,
} from "firebase/firestore";
import {
  ArrowDownLeft,
  ArrowLeft,
  ArrowUpRight,
  Check,
  ChevronRight,
  CircleHelp,
  Coins,
  LogOut,
  Plus,
  RefreshCw,
  ShieldCheck,
  Users,
  Wallet,
} from "lucide-react";
import { auth, db, firebaseConfigReady, firebaseSetupHint } from "./firebase";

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

export default function App() {
  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [groups, setGroups] = useState<PanguGroup[]>([]);
  const [groupsLoading, setGroupsLoading] = useState(false);
  const [selectedGroupId, setSelectedGroupId] = useState<string | null>(null);
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [expensesLoading, setExpensesLoading] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!auth) {
      setAuthReady(true);
      return;
    }
    void getRedirectResult(auth).catch((err: unknown) => {
      setError(err instanceof Error ? err.message : "Google sign-in could not be completed.");
    });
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

  async function handleGoogleSignIn() {
    if (!auth) return;
    setError("");
    try {
      const provider = new GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });
      await signInWithRedirect(auth, provider);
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
          <div className="brand-mark">ப</div>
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
          <div className="brand-mark">ப</div>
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
        <button className="brand-button" onClick={() => setSelectedGroupId(null)} aria-label="Pangu Home">
          <span className="brand-mark small">ப</span><span className="brand-word">Pangu</span>
        </button>
        <div className="topbar-right">
          <span className="user-chip"><span className="avatar">{initials(user.displayName || user.email || "P")}</span><span>{user.displayName || user.email}</span></span>
          <button className="icon-button" onClick={handleSignOut} aria-label="Sign out" title="Sign out"><LogOut size={18} /></button>
        </div>
      </header>

      <div className="content-wrap">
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
                <button className="reminder-card glass" key={item.key} onClick={() => setSelectedGroupId(item.groupId)}>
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

        <section className="section-block">
          <div className="section-heading"><div><p className="eyebrow">YOUR SHARED SPACES</p><h2>Groups</h2></div><span className="count-pill">{groups.length}</span></div>
          {groupsLoading ? <div className="loading-card glass"><div className="loader" /> Loading your groups…</div> :
            groups.length === 0 ? <div className="empty-card glass"><Users size={28} /><strong>No groups found</strong><span>Groups linked to this Google account will appear here.</span></div> :
            <div className="group-grid">
              {groups.map((group) => {
                const members = readMembers(group).filter((member) => member.active !== false);
                const net = Number(group.memberBalancesPaise?.[members.find((m) => m.uid === user.uid)?.memberId || ""] || 0);
                return (
                  <button className="group-card glass" key={group.id} onClick={() => setSelectedGroupId(group.id)}>
                    <div className="group-card-top"><span className="group-icon"><Wallet size={19} /></span><ChevronRight size={17} /></div>
                    <strong>{group.name}</strong>
                    <span className="muted">{members.length} members • {cycleLabel(group.activeCycleId)}</span>
                    <div className="group-card-bottom"><span>{net > 0 ? "You are owed" : net < 0 ? "You owe" : "All settled"}</span><b className={net > 0 ? "positive" : net < 0 ? "negative" : ""}>{money(Math.abs(net))}</b></div>
                  </button>
                );
              })}
            </div>
          }
        </section>

        {selectedGroup && (
          <section className="group-detail glass">
            <div className="detail-heading">
              <button className="back-button" onClick={() => setSelectedGroupId(null)}><ArrowLeft size={17} /> Back to groups</button>
              <div><p className="eyebrow">GROUP OVERVIEW</p><h2>{selectedGroup.name}</h2><p className="muted">{cycleLabel(selectedGroup.activeCycleId)} • {readMembers(selectedGroup).filter((m) => m.active !== false).length} active members</p></div>
            </div>
            <div className="member-row">
              {readMembers(selectedGroup).filter((m) => m.active !== false).map((member) => (
                <span className="member-pill" key={member.memberId}><span className="avatar tiny">{initials(member.name)}</span>{member.name}</span>
              ))}
            </div>
            <div className="section-heading compact"><div><p className="eyebrow">LATEST ACTIVITY</p><h3>Expenses</h3></div><span className="count-pill">{expenses.length}</span></div>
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
                    </div>
                  );
                })}
              </div>
            }
          </section>
        )}

        <footer className="footer-note"><ShieldCheck size={14} /> Your data stays in your existing Pangu Firebase project. This web version does not send notifications or SMS.</footer>
      </div>
    </main>
  );
}
