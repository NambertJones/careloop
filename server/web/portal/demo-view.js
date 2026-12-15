// Feature: one-tap demo sign-in. Fictional people and a sample prescription; no typing needed.
import { el } from "./dom.js";
import { post, setToken } from "./api.js";
import { seal, saveGroupKey } from "./crypto.js";
import { ROLE_NAMES } from "./auth-view.js";

const SAMPLE = {
  patient: "Ravi K", diagnosis: "Type 2 diabetes and high blood pressure", doctor: "Dr Meena (demo)", regId: "DEMO-0001",
  medicines: [
    { id: "d1", name: "Metformin", strength: "500 mg", form: "TABLET", doses: { MORNING: "1", NIGHT: "1" }, food: "AFTER", days: 30, asNeeded: false },
    { id: "d2", name: "Amlodipine", strength: "5 mg", form: "TABLET", doses: { MORNING: "1" }, food: null, days: 30, asNeeded: false },
    { id: "d3", name: "Paracetamol", strength: "500 mg", form: "TABLET", doses: {}, food: "AFTER", days: null, asNeeded: true },
  ],
  dos: [{ code: "walk", text: "" }, { code: "water", text: "" }], donts: [{ code: "sugar", text: "" }, { code: "salt", text: "" }],
  redFlags: [{ code: "chest", text: "" }, { code: "breath", text: "" }, { code: "faint", text: "" }], followUpDays: 14,
};

async function enter(role) {
  let data = await post("/demo/login", { role });
  if (!data.seeded) {
    // The sample prescription is sealed here, in the browser, like any real one.
    const doctor = await post("/demo/login", { role: "doctor" });
    setToken(doctor.token);
    const { call } = await import("./api.js");
    await call("POST", `/groups/${doctor.group}/prescriptions`,
      { sealed: await seal(doctor.key, JSON.stringify({ ...SAMPLE, approvedAt: Date.now() })), consent: true });
    if (role !== "doctor") data = await post("/demo/login", { role });
    else data = doctor;
  }
  setToken(data.token);
  saveGroupKey(data.group, data.key);
  return { user: data.user, group: data.group };
}

/** A small "Try the demo" button that opens the role choices. onDone(user, groupId) is called after sign-in. */
export function demoPanel(onDone) {
  const error = el("p", { className: "error", role: "alert" });
  const buttons = Object.entries(ROLE_NAMES).map(([role, name]) => el("button", {
    textContent: name,
    onclick: async (e) => {
      e.target.disabled = true;
      try { const r = await enter(role); onDone(r.user, r.group); }
      catch (err) { error.textContent = err.message; e.target.disabled = false; }
    },
  }));
  return el("details", { className: "demo" }, el("summary", { textContent: "Try the demo" }),
    el("p", { className: "muted small", textContent: "One tap, no typing. Made-up people and a sample prescription. Pick who you want to be." }),
    el("div", { className: "actions" }, ...buttons), error);
}
