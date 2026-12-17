import { useMemo, useState } from "react";

type Member = { memberId: string; name: string; active?: boolean };
type Group = { id: string; activeCycleId?: string; members?: Record<string, Partial<Member>> };
type Expense = {
  id: string; title: string; category: string; amountPaise: number; paidByMemberId: string;
  splitType?: string; splitsPaise?: Record<string, number | string>; notes?: string;
  expenseDateMillis?: number; cycleId: string; originalCycleId?: string; isLateEntry?: boolean;
  createdAt?: { toMillis?: () => number } | null;
};
export type ExpenseInput = {
  title: string; category: string; amountPaise: number; paidByMemberId: string;
  splitType: "EQUAL" | "EXACT"; splitsPaise: Record<string, number>; notes: string; expenseDateMillis: number;
};
type Props = {
  group: Group; expense?: Expense | null; busy: boolean; onClose: () => void;
  onSave: (input: ExpenseInput) => void;
};
const categories = ["Groceries", "Rent & Utilities", "Dining & Chai", "Travel & Auto", "Bills & Wi-Fi", "Shopping", "General"];
const rupees = (paise: number) => (paise / 100).toFixed(2);
const toPaise = (value: string) => Math.round(Number(value) * 100);
const localDate = (millis?: number) => {
  const d = millis ? new Date(millis) : new Date();
  return [d.getFullYear(), String(d.getMonth() + 1).padStart(2, "0"), String(d.getDate()).padStart(2, "0")].join("-");
};
const dateMillis = (value: string) => {
  const [y, m, d] = value.split("-").map(Number);
  return new Date(y, m - 1, d, 12, 0, 0, 0).getTime();
};
export default function ExpenseEditor({ group, expense, busy, onClose, onSave }: Props) {
  const members = useMemo(() => Object.entries(group.members || {})
    .map(([id, raw]) => ({ memberId: raw.memberId || id, name: raw.name || "Member", active: raw.active !== false }))
    .filter((m) => m.active), [group.members]);
  const [title, setTitle] = useState(expense?.title || "");
  const [category, setCategory] = useState(expense?.category || "Groceries");
  const [amount, setAmount] = useState(expense ? rupees(expense.amountPaise) : "");
  const [payer, setPayer] = useState(expense?.paidByMemberId || members[0]?.memberId || "");
  const [splitMode, setSplitMode] = useState<"EQUAL" | "EXACT">(expense?.splitType && expense.splitType !== "EQUAL" ? "EXACT" : "EQUAL");
  const [custom, setCustom] = useState<Record<string, string>>(() => Object.fromEntries(
    members.map((m) => [m.memberId, rupees(Number(expense?.splitsPaise?.[m.memberId] || 0))])
  ));
  const [notes, setNotes] = useState(expense?.notes || "");
  const [date, setDate] = useState(localDate(expense?.expenseDateMillis ?? expense?.createdAt?.toMillis?.()));
  const [formError, setFormError] = useState("");
  const amountPaise = toPaise(amount);
  const splits = useMemo(() => {
    if (splitMode === "EXACT") return Object.fromEntries(members.map((m) => [m.memberId, toPaise(custom[m.memberId] || "0")]));
    if (amountPaise <= 0 || members.length === 0) return {};
    const base = Math.floor(amountPaise / members.length);
    let remainder = amountPaise - base * members.length;
    return Object.fromEntries(members.map((m) => {
      const share = base + (remainder-- > 0 ? 1 : 0);
      return [m.memberId, share];
    }));
  }, [splitMode, amountPaise, members, custom]);
  const splitTotal = Object.values(splits).reduce((sum, value) => sum + value, 0);
  const cycle = date.slice(0, 7);
  const activeCycle = group.activeCycleId || "";
  const save = () => {
    setFormError("");
    if (!title.trim()) return setFormError("Enter an expense description.");
    if (!Number.isSafeInteger(amountPaise) || amountPaise <= 0) return setFormError("Enter a valid amount greater than ₹0.");
    if (!payer || !members.some((m) => m.memberId === payer)) return setFormError("Choose an active payer.");
    if (members.length === 0) return setFormError("This group has no active members.");
    if (splitTotal !== amountPaise) return setFormError("Split shares must add up exactly to the total amount.");
    if (Object.values(splits).some((share) => share < 0)) return setFormError("Split shares cannot be negative.");
    if (!date || !/^\d{4}-\d{2}-\d{2}$/.test(date)) return setFormError("Choose a valid expense date.");
    if (cycle > activeCycle) return setFormError("Future-dated expenses cannot be added. Choose today or an earlier date.");
    onSave({ title: title.trim(), category, amountPaise, paidByMemberId: payer, splitType: splitMode, splitsPaise: splits, notes: notes.trim(), expenseDateMillis: dateMillis(date) });
  };
  return (
    <div className="modal-backdrop" role="presentation">
      <section className="expense-editor glass" role="dialog" aria-modal="true" aria-labelledby="expense-editor-title">
        <div className="editor-heading"><div><p className="eyebrow">{expense ? "CORRECT EXPENSE" : "NEW GROUP EXPENSE"}</p><h2 id="expense-editor-title">{expense ? "Edit expense" : "Add expense"}</h2></div><button className="icon-button" onClick={onClose} disabled={busy} aria-label="Close">×</button></div>
        <label className="field-label">Description<input value={title} onChange={(e) => setTitle(e.target.value)} maxLength={120} placeholder="e.g. Monthly groceries" /></label>
        {cycle < activeCycle && <div className="late-entry-note" role="status">Late entry for {cycle}. It will keep this original date and be included in the group's current outstanding balances.</div>}
        <div className="editor-two">
          <label className="field-label">Amount (₹)<input inputMode="decimal" type="number" min="0.01" step="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="0.00" /></label>
          <label className="field-label">Date<input type="date" value={date} onChange={(e) => setDate(e.target.value)} /></label>
        </div>
        <div className="editor-two">
          <label className="field-label">Category<select value={category} onChange={(e) => setCategory(e.target.value)}>{categories.map((item) => <option key={item}>{item}</option>)}</select></label>
          <label className="field-label">Paid by<select value={payer} onChange={(e) => setPayer(e.target.value)}>{members.map((m) => <option key={m.memberId} value={m.memberId}>{m.name}</option>)}</select></label>
        </div>
        <div className="field-label">Split between members</div>
        <div className="split-toggle"><button type="button" className={splitMode === "EQUAL" ? "selected" : ""} onClick={() => setSplitMode("EQUAL")}>Equal split</button><button type="button" className={splitMode === "EXACT" ? "selected" : ""} onClick={() => setSplitMode("EXACT")}>Custom shares</button></div>
        <div className="split-list">
          {members.map((m) => <div className="split-line" key={m.memberId}><span>{m.name}</span>{splitMode === "EQUAL" ? <b>₹{rupees(splits[m.memberId] || 0)}</b> : <label className="split-input"><span>₹</span><input type="number" min="0" step="0.01" value={custom[m.memberId] ?? "0.00"} onChange={(e) => setCustom((old) => ({ ...old, [m.memberId]: e.target.value }))} /></label>}</div>)}
        </div>
        <div className={splitTotal === amountPaise && amountPaise > 0 ? "split-total valid" : "split-total"}><span>Split total</span><b>₹{rupees(splitTotal)} / ₹{rupees(Math.max(0, amountPaise))}</b></div>
        <label className="field-label">Notes (optional)<textarea rows={2} maxLength={300} value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="Add a note for the group" /></label>
        {formError && <p className="error-text">{formError}</p>}
        <div className="editor-actions"><button className="secondary-button" onClick={onClose} disabled={busy}>Cancel</button><button className="primary-button editor-save" onClick={save} disabled={busy}>{busy ? "Saving…" : expense ? "Save correction" : "Add expense"}</button></div>
        <p className="tiny-note"><span>Changes update the shared balance and append an activity audit record.</span></p>
      </section>
    </div>
  );
}
