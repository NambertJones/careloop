// Feature: the doctor writes (types or dictates), reviews and approves a prescription.
import { el, show, toast } from "./dom.js";
import { post } from "./api.js";
import { seal } from "./crypto.js";
import { SLOTS, ADVICE, formText } from "./rx-shared.js";
import { speechSupported, startDictation, readNote } from "./dictation.js";
import { templateNode } from "./rx-template.js";

const GROUPS = {
  dos: ["water", "rest", "walk", "light_food", "steam"],
  donts: ["oily", "spicy", "sugar", "salt", "cold", "alcohol", "smoking", "lifting"],
  redFlags: ["breath", "chest", "fever", "vomit", "rash", "bleed", "faint"],
};
const TITLES = { dos: "Do", donts: "Don't", redFlags: "Go to hospital at once if" };
const blank = () => ({ name: "", strength: "", form: "TABLET", doses: {}, food: "", days: 0, asNeeded: false });
let counter = 0;

/** What is still missing in one medicine. The doctor must fix these before approving. */
export function problems(m) {
  const list = [];
  if (!m.name.trim()) list.push("name");
  if (!Object.keys(m.doses).length && !m.asNeeded) list.push("when to take it");
  if (Object.values(m.doses).some((a) => !String(a).trim())) list.push("amount");
  if (!m.days && !m.asNeeded) list.push("number of days");
  return list;
}

export function rxFormView(user, group, key, go) {
  const meds = [blank()];
  const picked = { dos: new Set(), donts: new Set(), redFlags: new Set() };
  const consent = el("input", { type: "checkbox" });
  const diagnosis = el("input", { maxLength: 120 });
  const follow = el("input", { type: "number", min: 0, max: 365 });
  const note = el("textarea", { placeholder: "Type or dictate, one medicine per sentence. Example: Paracetamol 500 mg twice a day after food for 3 days." });
  const lang = el("select", {}, ...[["en-IN", "English"], ["ta-IN", "Tamil"], ["hi-IN", "Hindi"]].map(([v, t]) => el("option", { value: v, textContent: t })));
  const medBox = el("div", { className: "stack" });
  const summary = el("p", { className: "flag", role: "status" });
  const approve = el("button", { className: "primary", textContent: "Review and approve" });
  const back = el("button", { className: "back", textContent: "← Back to group", onclick: () => go("/app?g=" + group.id) });

  let stop = null;
  const mic = el("button", { type: "button", textContent: "🎤 Dictate", hidden: !speechSupported() });
  mic.addEventListener("click", () => {
    if (stop) { stop(); return; }
    const before = note.value ? note.value.trim() + ". " : "";
    mic.textContent = "■ Stop";
    stop = startDictation(lang.value, (t) => { note.value = before + t; }, () => { stop = null; mic.textContent = "🎤 Dictate"; });
  });
  const fill = el("button", { type: "button", textContent: "Fill medicines from note", onclick: () => {
    const found = readNote(note.value);
    if (!found.length) return toast("No medicine found in the note. Add it below by hand.");
    meds.splice(0, meds.length, ...found);
    drawMeds();
    toast("Check every line. Anything not said is left empty.");
  } });

  function medRow(m, i) {
    const bind = (props, key2, fn = (v) => v) => Object.assign(props, { oninput: (e) => { m[key2] = fn(e.target.value); check(); } });
    const slotInputs = Object.entries(SLOTS).map(([s, [label]]) => el("label", {}, label,
      el("input", { value: m.doses[s] || "", placeholder: "none", maxLength: 8, oninput: (e) => {
        const v = e.target.value.trim();
        if (v) m.doses[s] = v; else delete m.doses[s];
        check();
      } })));
    const form = el("select", { onchange: (e) => { m.form = e.target.value; } },
      ...["TABLET", "CAPSULE", "SYRUP", "INJECTION", "DROPS"].map((f) => el("option", { value: f, textContent: formText(f), selected: m.form === f })));
    const food = el("select", { onchange: (e) => { m.food = e.target.value; } },
      ...[["", "Food: not stated"], ["AFTER", "After food"], ["BEFORE", "Before food"]].map(([v, t]) => el("option", { value: v, textContent: t, selected: m.food === v })));
    return el("div", { className: "med" },
      el("div", { className: "grid" }, el("label", {}, "Medicine", el("input", bind({ value: m.name, maxLength: 60 }, "name"))),
        el("label", {}, "Strength", el("input", bind({ value: m.strength, maxLength: 20, placeholder: "500 mg" }, "strength"))), el("label", {}, "Form", form)),
      el("div", { className: "grid" }, ...slotInputs),
      el("div", { className: "grid" }, food,
        el("label", {}, "Days", el("input", bind({ type: "number", min: 0, max: 365, value: m.days || "" }, "days", Number))),
        el("label", { className: "check" }, el("input", { type: "checkbox", checked: m.asNeeded, onchange: (e) => { m.asNeeded = e.target.checked; check(); } }), "Only when needed")),
      el("div", { className: "actions" }, meds.length > 1 && el("button", { type: "button", textContent: "Remove", onclick: () => { meds.splice(i, 1); drawMeds(); } })));
  }

  function drawMeds() { medBox.replaceChildren(...meds.map(medRow)); check(); }

  function check() {
    const missing = meds.map((m, i) => ({ i, p: problems(m) })).filter((x) => x.p.length);
    summary.textContent = missing.map((x) => `Medicine ${x.i + 1} is missing: ${x.p.join(", ")}.`).join(" ");
    approve.disabled = !!missing.length || !consent.checked;
  }
  consent.addEventListener("change", check);

  function advicePicker(g) {
    return el("div", { className: "card" }, el("h2", { textContent: TITLES[g] }),
      ...GROUPS[g].map((code) => el("label", { className: "check" },
        el("input", { type: "checkbox", onchange: (e) => (e.target.checked ? picked[g].add(code) : picked[g].delete(code)) }), ADVICE[code])));
  }

  function build() {
    const id = () => "m" + (++counter);
    const list = (g) => [...picked[g]].map((code) => ({ code, text: ADVICE[code] }));
    return {
      patient: group.patient_name, diagnosis: diagnosis.value.trim(), doctor: user.name, regId: user.reg_id, approvedAt: Date.now(),
      medicines: meds.map((m) => ({ id: id(), name: m.name.trim(), strength: m.strength.trim(), form: m.form, doses: { ...m.doses },
        food: m.food || null, days: m.days || null, asNeeded: m.asNeeded })),
      dos: list("dos"), donts: list("donts"), redFlags: list("redFlags"), followUpDays: Number(follow.value) || 0,
    };
  }

  approve.addEventListener("click", () => {
    const rx = build();
    const confirmBtn = el("button", { className: "primary", textContent: "Approve and share with the group" });
    confirmBtn.addEventListener("click", async () => {
      confirmBtn.disabled = true;
      try {
        await post(`/groups/${group.id}/prescriptions`, { sealed: await seal(key, JSON.stringify(rx)), consent: true });
        toast("Approved. Everyone in the group can see it now.");
        go("/app?g=" + group.id);
      } catch (err) { toast(err.message); confirmBtn.disabled = false; }
    });
    show(el("h1", { textContent: "Check before approving" }),
      el("p", { className: "muted", textContent: "Nothing is shared until you approve. Everything here is exactly what the patient, pharmacy and nurse will see." }),
      templateNode(rx, group), el("div", { className: "actions noprint" }, confirmBtn,
        el("button", { textContent: "Edit", onclick: () => show(...page) }), el("button", { textContent: "Print", onclick: () => window.print() })));
  });

  const page = [back, el("h1", { textContent: "New prescription" }), el("p", { className: "muted", textContent: `For ${group.patient_name || group.name}` }),
    el("section", { className: "card" }, el("label", { className: "check" }, consent,
      el("span", {}, "The patient has agreed to this consultation being written down and shared with the people in this group."))),
    el("section", { className: "card" }, el("h2", { textContent: "Dictate or type the note" }), el("label", {}, "Language", lang), note,
      el("div", { className: "actions" }, mic, fill), el("p", { className: "muted small", textContent: "Voice uses your browser's speech service. The phone app does this on the device instead." })),
    el("section", { className: "card" }, el("label", {}, "Diagnosis", diagnosis)),
    el("h2", { textContent: "Medicines" }), medBox,
    el("div", { className: "actions" }, el("button", { type: "button", textContent: "+ Add medicine", onclick: () => { meds.push(blank()); drawMeds(); } })),
    advicePicker("dos"), advicePicker("donts"), advicePicker("redFlags"),
    el("section", { className: "card" }, el("label", {}, "See the doctor again after (days)", follow)),
    summary, el("div", { className: "actions" }, approve)];
  show(...page);
  drawMeds();
}
