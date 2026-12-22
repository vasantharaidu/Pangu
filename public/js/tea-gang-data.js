import { createGroup, createExpense, getGroupById, parsedMembers } from "./repository.js";

/**
 * Exact transactions extracted from the user's "Tea Gang" ExpenseCount PDF (Dec 2026).
 * Total: 40 transactions, 7 participants, ₹3,025.00 (Paid totals match PDF to the exact rupee).
 * Note: The PDF omits custom per-person split amounts; equal splits are used on import.
 */
export const TEA_GANG_PARTICIPANTS = [
  "Ega Boga",
  "KISHORE",
  "NARAYANA",
  "NAGARAJAN",
  "SAI KAPIL",
  "KARTHIKEYAN",
  "PEER MOHAMMED"
];

const allExcept = (...excluded) => TEA_GANG_PARTICIPANTS.filter((m) => !excluded.includes(m));

export const TEA_GANG_TRANSACTIONS = [
  // Page 1 (25 rows)
  { paidBy: "Ega Boga", title: "Tea at mazzi", amountPaise: 11000, day: 3, participants: allExcept("PEER MOHAMMED") },
  { paidBy: "Ega Boga", title: "Tea at mazzi", amountPaise: 8000, day: 3, participants: allExcept("NAGARAJAN", "PEER MOHAMMED") },
  { paidBy: "Ega Boga", title: "snacks", amountPaise: 7600, day: 4, participants: ["Ega Boga", "KISHORE", "NARAYANA"] },
  { paidBy: "Ega Boga", title: "tea at mazzi", amountPaise: 4000, day: 4, participants: ["Ega Boga", "NARAYANA"] },
  { paidBy: "Ega Boga", title: "Tea at mazzi", amountPaise: 5000, day: 8, participants: ["Ega Boga", "KISHORE", "NARAYANA"] },
  { paidBy: "Ega Boga", title: "Tea at mazzi", amountPaise: 7000, day: 15, participants: ["Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN"] },
  { paidBy: "KARTHIKEYAN", title: "Tea", amountPaise: 8800, day: 22, participants: allExcept("NAGARAJAN", "PEER MOHAMMED") },
  { paidBy: "KISHORE", title: "Mazi", amountPaise: 4500, day: 1, participants: ["Ega Boga", "KISHORE", "KARTHIKEYAN"] },
  { paidBy: "KISHORE", title: "Mazi", amountPaise: 12000, day: 2, participants: allExcept("PEER MOHAMMED") },
  { paidBy: "KISHORE", title: "Mazi", amountPaise: 7500, day: 2, participants: ["Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN"] },
  { paidBy: "KISHORE", title: "Mazi", amountPaise: 3000, day: 4, participants: ["Ega Boga", "KISHORE"] },
  { paidBy: "KISHORE", title: "juice", amountPaise: 5500, day: 4, participants: ["KISHORE", "NAGARAJAN"] },
  { paidBy: "KISHORE", title: "Sundal", amountPaise: 6000, day: 7, participants: ["KISHORE", "NARAYANA"] },
  { paidBy: "KISHORE", title: "Mazi", amountPaise: 7500, day: 7, participants: ["Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN"] },
  { paidBy: "KISHORE", title: "Mazi", amountPaise: 9000, day: 8, participants: allExcept("NAGARAJAN", "PEER MOHAMMED") },
  { paidBy: "KISHORE", title: "Samosa", amountPaise: 8400, day: 10, participants: ["KISHORE", "NAGARAJAN", "KARTHIKEYAN"] },
  { paidBy: "KISHORE", title: "Mazi", amountPaise: 3000, day: 10, participants: ["Ega Boga", "KISHORE"] },
  { paidBy: "KISHORE", title: "Tea", amountPaise: 9000, day: 16, participants: allExcept("SAI KAPIL", "PEER MOHAMMED") },
  { paidBy: "KISHORE", title: "Tea", amountPaise: 12000, day: 17, participants: allExcept("NAGARAJAN", "PEER MOHAMMED") },
  { paidBy: "KISHORE", title: "Tea", amountPaise: 3000, day: 21, participants: ["KISHORE", "NARAYANA"] },
  { paidBy: "NAGARAJAN", title: "Momos", amountPaise: 8000, day: 2, participants: ["KISHORE", "NARAYANA", "NAGARAJAN"] },
  { paidBy: "NAGARAJAN", title: "Tea", amountPaise: 11000, day: 8, participants: allExcept("PEER MOHAMMED") },
  { paidBy: "NAGARAJAN", title: "P.Paal", amountPaise: 7000, day: 8, participants: ["PEER MOHAMMED", "NAGARAJAN"] },
  { paidBy: "NAGARAJAN", title: "Tea", amountPaise: 5900, day: 9, participants: ["KARTHIKEYAN", "KISHORE", "NAGARAJAN"] },
  { paidBy: "NAGARAJAN", title: "Tea", amountPaise: 10100, day: 22, participants: allExcept("PEER MOHAMMED") },
  // Page 2 (15 rows)
  { paidBy: "NARAYANA", title: "Tea", amountPaise: 3000, day: 2, participants: ["KISHORE", "NARAYANA"] },
  { paidBy: "NARAYANA", title: "Mazi", amountPaise: 7000, day: 1, participants: ["Ega Boga", "KISHORE", "NARAYANA", "NAGARAJAN"] },
  { paidBy: "NARAYANA", title: "sundal", amountPaise: 9000, day: 3, participants: ["KISHORE", "NARAYANA"] },
  { paidBy: "NARAYANA", title: "Sundal", amountPaise: 7000, day: 8, participants: ["KISHORE", "NARAYANA"] },
  { paidBy: "NARAYANA", title: "Jayanthi tea", amountPaise: 7500, day: 14, participants: ["Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN"] },
  { paidBy: "NARAYANA", title: "Tea", amountPaise: 15800, day: 21, participants: allExcept("SAI KAPIL", "PEER MOHAMMED") },
  { paidBy: "NARAYANA", title: "Tea", amountPaise: 7800, day: 21, participants: ["Ega Boga", "KISHORE", "NARAYANA", "KARTHIKEYAN"] },
  { paidBy: "SAI KAPIL", title: "Maazi", amountPaise: 6000, day: 2, participants: ["Ega Boga", "SAI KAPIL", "KARTHIKEYAN"] },
  { paidBy: "SAI KAPIL", title: "Maazi", amountPaise: 3000, day: 3, participants: ["Ega Boga", "SAI KAPIL"] },
  { paidBy: "SAI KAPIL", title: "Maazi", amountPaise: 4500, day: 4, participants: ["Ega Boga", "SAI KAPIL", "KARTHIKEYAN"] },
  { paidBy: "SAI KAPIL", title: "tea", amountPaise: 7800, day: 10, participants: allExcept("NARAYANA", "PEER MOHAMMED") },
  { paidBy: "SAI KAPIL", title: "Maazi", amountPaise: 4500, day: 11, participants: ["Ega Boga", "SAI KAPIL", "KARTHIKEYAN"] },
  { paidBy: "SAI KAPIL", title: "SIP Lounge", amountPaise: 9500, day: 14, participants: allExcept("NAGARAJAN", "PEER MOHAMMED") },
  { paidBy: "SAI KAPIL", title: "SIP Tea", amountPaise: 21300, day: 15, participants: [...TEA_GANG_PARTICIPANTS] },
  { paidBy: "SAI KAPIL", title: "Maazi", amountPaise: 5000, day: 16, participants: ["KISHORE", "SAI KAPIL", "KARTHIKEYAN"] }
];

function equalSplitsPaise(amountPaise, participantIds) {
  const count = participantIds.length;
  const base = Math.floor(amountPaise / count);
  const rem = amountPaise % count;
  const out = {};
  participantIds.forEach((id, idx) => {
    out[id] = base + (idx < rem ? 1 : 0);
  });
  return out;
}

function dec2026EpochMillis(day) {
  return Date.parse(`2026-12-${String(day).padStart(2, "0")}T12:00:00+05:30`);
}

export async function importTeaGangTestData(onProgress = () => {}) {
  const groupId = await createGroup({
    name: "Tea Gang (Test Compare)",
    description: "Imported from ExpenseCount PDF (Dec 2026 · 40 txns · ₹3,025.00)",
    initialCycleId: "2026-12",
    additionalMembers: TEA_GANG_PARTICIPANTS.map((name, idx) => ({
      name,
      phone: `900000000${idx + 1}`,
      email: `${name.toLowerCase().replace(/[^a-z0-9]+/g, ".").replace(/^\.+|\.+$/g, "")}@teagang.example`,
      upiId: ""
    }))
  });
  const grp = await getGroupById(groupId);
  if (!grp) throw new Error("Could not load newly created group.");
  const nameToId = {};
  parsedMembers(grp).forEach((m) => { nameToId[m.name] = m.memberId; });
  const missing = TEA_GANG_PARTICIPANTS.filter((n) => !nameToId[n]);
  if (missing.length > 0) {
    throw new Error(`Could not resolve member IDs for: ${missing.join(", ")}`);
  }
  const total = TEA_GANG_TRANSACTIONS.length;
  for (let i = 0; i < total; i++) {
    const tx = TEA_GANG_TRANSACTIONS[i];
    const paidByMemberId = nameToId[tx.paidBy];
    const participantIds = tx.participants.map((n) => nameToId[n]);
    const splitsPaise = equalSplitsPaise(tx.amountPaise, participantIds);
    await createExpense(groupId, {
      title: tx.title,
      category: "Food & Dining",
      amountPaise: tx.amountPaise,
      paidByMemberId,
      splitType: "EQUAL",
      splitsPaise,
      notes: `ExpenseCount PDF import (${tx.day} Dec 2026)`,
      expenseDateMillis: dec2026EpochMillis(tx.day)
    });
    onProgress(i + 1, total);
  }
  return groupId;
}
