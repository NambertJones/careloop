// Feature: the printable prescription template (A4). Plain HTML, no logos or watermarks.
import { el } from "./dom.js";
import { advice, doseList, foodText, daysText, formText } from "./rx-shared.js";

export function templateNode(rx, group, createdSec) {
  const date = new Date(createdSec ? createdSec * 1000 : rx.approvedAt).toLocaleDateString([], { day: "numeric", month: "long", year: "numeric" });
  const rows = rx.medicines.map((m, i) => el("tr", {},
    el("td", { textContent: String(i + 1) }),
    el("td", {}, el("strong", { textContent: `${m.name} ${m.strength || ""}`.trim() }), el("div", { className: "fine", textContent: formText(m.form) })),
    el("td", { textContent: doseList(m).join("; ") || "As directed" }),
    el("td", { textContent: foodText(m) || "—" }),
    el("td", { textContent: daysText(m) })));
  const care = [...rx.dos, ...rx.donts];
  return el("article", { className: "sheet" },
    el("div", { className: "head" },
      el("div", {}, el("h2", { textContent: rx.doctor || "Doctor" }), el("div", { textContent: rx.regId ? `Reg. No. ${rx.regId}` : "" })),
      el("div", { className: "fine", textContent: date })),
    el("div", { className: "meta" },
      el("div", { textContent: `Patient: ${rx.patient || group.patient_name || "—"}` }),
      el("div", { textContent: `Diagnosis: ${rx.diagnosis || "—"}` })),
    el("div", { className: "rx", textContent: "Rx" }),
    el("table", {}, el("thead", {}, el("tr", {}, ...["#", "Medicine", "Dose", "Food", "For"].map((h) => el("th", { textContent: h })))), el("tbody", {}, ...rows)),
    care.length ? el("div", {}, el("h3", { textContent: "Advice" }), el("ul", {}, ...care.map((a) => el("li", { textContent: advice(a) })))) : null,
    rx.redFlags.length ? el("div", {}, el("h3", { textContent: "Go to hospital at once if" }), el("ul", {}, ...rx.redFlags.map((a) => el("li", { textContent: advice(a) })))) : null,
    rx.followUpDays ? el("p", { textContent: `Review after ${rx.followUpDays} days.` }) : null,
    el("div", { className: "sign", textContent: "Doctor's signature" }),
    el("p", { className: "fine", textContent: "Approved by the doctor in CareLoop. This prototype is not a certified medical device." }));
}
