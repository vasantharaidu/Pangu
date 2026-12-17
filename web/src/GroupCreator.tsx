import { useState } from "react";
import { Plus, Trash2, X } from "lucide-react";

export type NewGroupMember = { name: string; phone: string; email: string; upiId: string };
export type NewGroupInput = { name: string; description: string; members: NewGroupMember[] };
type Props = { busy: boolean; onClose: () => void; onCreate: (input: NewGroupInput) => void };

export default function GroupCreator({ busy, onClose, onCreate }: Props) {
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [members, setMembers] = useState<NewGroupMember[]>([]);
  const [memberDraft, setMemberDraft] = useState<NewGroupMember>({ name: "", phone: "", email: "", upiId: "" });
  const [error, setError] = useState("");

  const addMember = () => {
    setError("");
    const clean = { name: memberDraft.name.trim(), phone: memberDraft.phone.trim(), email: memberDraft.email.trim().toLowerCase(), upiId: memberDraft.upiId.trim() };
    if (!clean.name) return setError("Enter the member's name.");
    if (!/^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$/.test(clean.email)) return setError("Enter a valid email address.");
    if (!/^\\+?[0-9]{10,13}$/.test(clean.phone.replace(/[\\s()-]/g, ""))) return setError("Enter a valid mobile number (10–13 digits).");
    clean.phone = clean.phone.replace(/[\\s()-]/g, "");
    if (members.length >= 49) return setError("A group can have up to 50 members, including you.");
    if (clean.email && members.some((m) => m.email.toLowerCase() === clean.email)) return setError("This email is already added.");
    if (clean.phone && members.some((m) => m.phone === clean.phone)) return setError("This phone number is already added.");
    setMembers((old) => [...old, clean]);
    setMemberDraft({ name: "", phone: "", email: "", upiId: "" });
  };

  const create = () => {
    setError("");
    if (!name.trim()) return setError("Enter a group name.");
    if (name.trim().length > 80) return setError("Group name must be 80 characters or fewer.");
    if (description.trim().length > 240) return setError("Description must be 240 characters or fewer.");
    onCreate({ name: name.trim(), description: description.trim(), members });
  };

  return (
    <div className="modal-backdrop" role="presentation">
      <section className="expense-editor glass group-creator" role="dialog" aria-modal="true" aria-labelledby="group-creator-title">
        <div className="editor-heading"><div><p className="eyebrow">NEW SHARED SPACE</p><h2 id="group-creator-title">Create a group</h2></div><button className="icon-button" onClick={onClose} disabled={busy} aria-label="Close"><X size={18} /></button></div>
        <label className="field-label">Group name<input value={name} onChange={(e) => setName(e.target.value)} maxLength={80} placeholder="e.g. Home expenses" /></label>
        <label className="field-label">Description (optional)<textarea rows={2} value={description} onChange={(e) => setDescription(e.target.value)} maxLength={240} placeholder="What is this group for?" /></label>
        <div className="group-creator-members">
          <div className="section-heading compact"><div><p className="eyebrow">OPTIONAL AT CREATION</p><h3>Add members</h3></div><span className="count-pill">{members.length + 1} / 50</span></div>
          <p className="muted group-creator-hint">You are automatically added as the first member. Other members can join later using the invitation link.</p>
          {members.map((member, index) => <div className="group-member-draft" key={member.email || member.phone}><span><strong>{member.name}</strong><small>{member.email || member.phone}</small></span><button className="expense-edit-button" onClick={() => setMembers((old) => old.filter((_, i) => i !== index))} aria-label={"Remove " + member.name}><Trash2 size={15} /></button></div>)}
          <div className="editor-two">
            <label className="field-label">Member name<input value={memberDraft.name} onChange={(e) => setMemberDraft((old) => ({ ...old, name: e.target.value }))} maxLength={80} placeholder="Full name" /></label>
            <label className="field-label">Phone<input value={memberDraft.phone} onChange={(e) => setMemberDraft((old) => ({ ...old, phone: e.target.value }))} maxLength={20} placeholder="Phone number" /></label>
          </div>
          <label className="field-label">Email<input type="email" value={memberDraft.email} onChange={(e) => setMemberDraft((old) => ({ ...old, email: e.target.value }))} maxLength={160} placeholder="name@example.com" /></label>
          <label className="field-label">UPI ID (optional)<input value={memberDraft.upiId} onChange={(e) => setMemberDraft((old) => ({ ...old, upiId: e.target.value }))} maxLength={120} placeholder="name@upi" /></label>
          <button className="secondary-button add-member-draft" type="button" onClick={addMember} disabled={busy}><Plus size={15} /> Add this member</button>
        </div>
        {error && <p className="error-text">{error}</p>}
        <div className="editor-actions"><button className="secondary-button" onClick={onClose} disabled={busy}>Cancel</button><button className="primary-button editor-save" onClick={create} disabled={busy}>{busy ? "Creating…" : "Create group"}</button></div>
        <p className="tiny-note"><span>Creates a group in your existing Pangu Firebase account. No paid services or SMS are used.</span></p>
      </section>
    </div>
  );
}