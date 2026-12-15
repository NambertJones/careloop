// Feature: reading a prescription and recording status, by role (pharmacy, nurse, patient; caregiver and doctor read only).
import { el, when } from "./dom.js";
import { get, post } from "./api.js";
import { open, seal } from "./crypto.js";
import { SLOTS, advice, doseList, foodText, daysText, today } from "./rx-shared.js";
import { templateNode } from "./rx-template.js";

async function decryptEvents(key, list) {
  return Promise.all(list.map(async (e) => ({ ...e, note: e.note ? await open(key, e.note).catch(() => "") : "" })));
}

export async function prescriptionsSection(g, gid, key, user) {
  const box = el("div", { className: "stack" });
  let editing = null;
  let busy = false;

  async function refresh() {
    if (busy) return;
    busy = true;
    try {
      const data = await get(`/groups/${gid}/prescriptions`);
      const events = await decryptEvents(key, data.events);
      const list = await Promise.all(data.prescriptions.map(async (p) => ({ ...p, rx: JSON.parse(await open(key, p.sealed)) })));
      draw(data.role, list, events);
    } catch (err) {
      box.replaceChildren(el("p", { className: "error", textContent: err.name === "OperationError" ? "This browser's group key does not match. Use the invite link again." : err.message }));
    } finally { busy = false; }
  }

  async function record(rxId, item, status, slot = "", note = "") {
    await post(`/groups/${gid}/prescriptions/${rxId}/events`, { item, status, slot, note: note ? await seal(key, note) : "" });
    editing = null;
    refresh();
  }

  function draw(role, list, events) {
    const parts = [el("h2", { textContent: "Prescription" })];
    if (!list.length) parts.push(el("p", { className: "muted", textContent: role === "doctor" ? "Nothing shared yet. Tap New prescription." : "The doctor has not shared a prescription yet." }));
    list.forEach((p, i) => {
      const mine = events.filter((e) => e.rx_id === p.id);
      const card = el("section", { className: "card" }, el("p", { className: "muted small", textContent: `${i === 0 ? "Current" : "Earlier"} · approved ${when(p.created)}` }));
      if (i === 0) {
        card.append(...p.rx.medicines.map((m) => medCard(role, p, m, mine)));
        const care = [...p.rx.dos, ...p.rx.donts];
        if (role !== "pharmacy") {
          if (care.length) card.append(el("div", {}, el("h2", { textContent: "Care advice" }), el("ul", {}, ...care.map((a) => el("li", { textContent: advice(a) })))));
          if (p.rx.redFlags.length) card.append(el("div", { className: "card flags" }, el("h2", { textContent: "Go to hospital at once if" }), el("ul", {}, ...p.rx.redFlags.map((a) => el("li", { textContent: advice(a) })))));
        }
      }
      if (role === "doctor" || role === "patient") {
        card.append(el("details", {}, el("summary", { textContent: "Printable prescription" }), templateNode(p.rx, g, p.created),
          el("div", { className: "actions noprint" }, el("button", { textContent: "Print / save as PDF", onclick: () => window.print() }))));
      }
      parts.push(card);
    });
    box.replaceChildren(...parts);
  }

  function title(m) { return el("p", { className: "name", textContent: `${m.name} ${m.strength || ""}`.trim() }); }
  function facts(m) {
    return el("div", { className: "facts" }, ...[...doseList(m), foodText(m), daysText(m)].filter(Boolean).map((f) => el("span", { textContent: f })));
  }

  function medCard(role, p, m, events) {
    const card = el("section", { className: "card" }, title(m), facts(m));
    if (role === "pharmacy") return pharmacy(card, p, m, events);
    if (role === "nurse") return nurse(card, p, m, events);
    if (role === "patient") return patient(card, p, m, events);
    events.filter((e) => e.item === m.id).slice(-6).reverse().forEach((e) =>
      card.append(el("p", { className: "status " + (["taken", "given", "dispensed"].includes(e.status) ? "good" : "bad"), textContent: `${e.name || e.role} (${e.role}): ${e.status.replace("_", " ")}${e.slot ? " · " + e.slot.replace("T", " ") : ""}${e.note ? " · " + e.note : ""} · ${when(e.at)}` })));
    return card;
  }

  function pharmacy(card, p, m, events) {
    const last = events.filter((e) => e.role === "pharmacy" && e.item === m.id).pop();
    const status = last && last.status !== "pending" ? last.status : null;
    if (status) card.append(el("p", { className: "status " + (status === "dispensed" ? "good" : "bad"), textContent: `${{ dispensed: "Dispensed", out_of_stock: "Out of stock", substitute: "Substitute suggested: " + last.note }[status]}, ${when(last.at)}` }));
    if (editing === m.id) {
      const input = el("input", { maxLength: 100 });
      const form = el("form", { className: "card" }, el("label", {}, "Substitute name and strength", input),
        el("p", { className: "muted small", textContent: "The doctor must agree before you dispense a substitute." }),
        el("div", { className: "actions" }, el("button", { className: "primary", type: "submit", textContent: "Send suggestion" }),
          el("button", { type: "button", textContent: "Cancel", onclick: () => { editing = null; refresh(); } })));
      form.addEventListener("submit", (e) => { e.preventDefault(); if (input.value.trim()) record(p.id, m.id, "substitute", "", input.value.trim()); });
      card.append(form);
      setTimeout(() => input.focus());
    } else if (status) {
      card.append(el("div", { className: "actions" }, el("button", { textContent: "Change", onclick: () => record(p.id, m.id, "pending") })));
    } else {
      card.append(el("div", { className: "actions" },
        el("button", { className: "primary", textContent: "Dispensed", onclick: () => record(p.id, m.id, "dispensed") }),
        el("button", { textContent: "Out of stock", onclick: () => record(p.id, m.id, "out_of_stock") }),
        el("button", { textContent: "Suggest substitute", onclick: () => { editing = m.id; refresh(); } })));
    }
    return card;
  }

  function slotButtons(card, p, m, events, role, status, verb) {
    for (const s of Object.keys(SLOTS).filter((k) => m.doses[k] !== undefined)) {
      const slot = `${today()}T${s}`;
      const done = events.find((e) => e.role === role && e.item === m.id && e.slot === slot && e.status === status);
      const due = new Date().getHours() >= SLOTS[s][1];
      card.append(done
        ? el("p", { className: "status good", textContent: `${SLOTS[s][0]} dose ${verb}, ${when(done.at)}` })
        : el("div", { className: "actions" }, el("button", { className: due ? "primary" : "",
          textContent: `Mark ${SLOTS[s][0].toLowerCase()} dose ${verb}${due ? " (due)" : ""}`, onclick: () => record(p.id, m.id, status, slot) })));
    }
    return card;
  }
  const nurse = (card, p, m, ev) => slotButtons(card, p, m, ev, "nurse", "given", "given");
  const patient = (card, p, m, ev) => slotButtons(card, p, m, ev, "patient", "taken", "taken");

  refresh();
  const timer = setInterval(() => { if (!box.isConnected) clearInterval(timer); else if (!editing && !document.hidden) refresh(); }, 8000);
  return box;
}
