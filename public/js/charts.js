import { h } from "./dom.js";
import { formatInr } from "./accounting.js";

const PALETTE = [
  "#0A66FF", "#0E9F6E", "#D97706", "#D9463E", "#6D28D9",
  "#0891B2", "#EC4899", "#4F46E5", "#14B8A6", "#F59E0B"
];

function svgEl(tag, attrs = {}) {
  const el = document.createElementNS("http://www.w3.org/2000/svg", tag);
  Object.entries(attrs).forEach(([k, v]) => el.setAttribute(k, String(v)));
  return el;
}

export function renderCategoryDonut(expenses = []) {
  const totals = {};
  let grandTotal = 0;
  expenses.filter((e) => !e.deleted).forEach((e) => {
    const cat = e.category || "Other";
    const amt = Math.round(Number(e.amountPaise) || 0);
    if (amt <= 0) return;
    totals[cat] = (totals[cat] || 0) + amt;
    grandTotal += amt;
  });

  if (grandTotal === 0) {
    return h("div", { className: "empty-state body-sm" }, "No expenses recorded in this cycle yet.");
  }

  const slices = Object.entries(totals).sort((a, b) => b[1] - a[1]);
  const r = 64;
  const cx = 86;
  const cy = 86;
  const circ = 2 * Math.PI * r;
  let offset = 0;

  const svg = svgEl("svg", { width: "172", height: "172", viewBox: "0 0 172 172", role: "img", "aria-label": "Spend by category donut chart" });
  svg.appendChild(svgEl("circle", { cx, cy, r, fill: "none", stroke: "var(--surface-var)", "stroke-width": "22" }));

  slices.forEach(([, val], idx) => {
    const frac = val / grandTotal;
    const seg = frac * circ;
    svg.appendChild(svgEl("circle", {
      cx, cy, r,
      fill: "none",
      stroke: PALETTE[idx % PALETTE.length],
      "stroke-width": "22",
      "stroke-dasharray": `${seg} ${circ - seg}`,
      "stroke-dashoffset": String(-offset),
      transform: `rotate(-90 ${cx} ${cy})`
    }));
    offset += seg;
  });

  const label = svgEl("text", { x: cx, y: cy - 4, "text-anchor": "middle", fill: "var(--muted)", "font-size": "11", "font-weight": "700" });
  label.textContent = "TOTAL";
  svg.appendChild(label);

  const amtText = svgEl("text", { x: cx, y: cy + 16, "text-anchor": "middle", fill: "var(--fg)", "font-size": "13", "font-weight": "800" });
  amtText.textContent = formatInr(grandTotal);
  svg.appendChild(amtText);

  const legend = h("div", { className: "col", style: { minWidth: "180px", flex: "1" } },
    slices.map(([cat, val], idx) => {
      const pct = Math.round((val / grandTotal) * 100);
      return h("div", { className: "row-between body-sm" },
        h("div", { className: "row", style: { gap: "8px" } },
          h("span", { style: { width: "10px", height: "10px", borderRadius: "50%", background: PALETTE[idx % PALETTE.length], flexShrink: "0" } }),
          h("span", null, `${cat} (${pct}%)`)
        ),
        h("span", { className: "amount" }, formatInr(val))
      );
    })
  );

  return h("div", { className: "donut-wrap" }, svg, legend);
}

export function renderMemberSpendBars(members = [], breakdowns = {}) {
  let maxVal = 0;
  const rows = members.map((m) => {
    const b = breakdowns[m.memberId] || { paidInMonthPaise: 0, shareInMonthPaise: 0 };
    maxVal = Math.max(maxVal, b.paidInMonthPaise, b.shareInMonthPaise);
    return { name: m.name, paid: b.paidInMonthPaise, share: b.shareInMonthPaise };
  });

  if (maxVal === 0) {
    return h("div", { className: "empty-state body-sm" }, "Add an expense to compare Paid vs Share.");
  }

  return h("div", { className: "col-lg" },
    rows.map((r) => h("div", { className: "col", style: { gap: "4px" } },
      h("div", { className: "row-between body-sm" },
        h("strong", null, r.name),
        h("span", { className: "muted small" }, `Paid ${formatInr(r.paid)} · Share ${formatInr(r.share)}`)
      ),
      h("div", { className: "bar-track" },
        h("div", { className: "bar-fill", style: { width: `${Math.max(2, (r.paid / maxVal) * 100)}%`, background: "var(--credit)" } })
      ),
      h("div", { className: "bar-track" },
        h("div", { className: "bar-fill", style: { width: `${Math.max(2, (r.share / maxVal) * 100)}%`, background: "var(--primary)" } })
      )
    )),
    h("div", { className: "row small muted", style: { gap: "14px" } },
      h("span", null, "■ Green: Paid"),
      h("span", null, "■ Blue: Share")
    )
  );
}
