// Feature: the list of care groups, and creating one (doctors only).
import { el, show, when } from "./dom.js";
import { get, post } from "./api.js";
import { newKey, saveGroupKey } from "./crypto.js";
import { ROLE_NAMES } from "./auth-view.js";

export async function groupsView(user, go) {
  const groups = await get("/groups");
  const parts = [el("h1", { textContent: `Hello, ${user.name}` }), el("p", { className: "muted", textContent: ROLE_NAMES[user.role] })];
  if (user.role === "doctor") parts.push(newGroupForm(user, go));
  parts.push(el("h2", { textContent: "Care groups" }));
  if (!groups.length) {
    parts.push(el("p", { className: "muted", textContent: user.role === "doctor"
      ? "No groups yet. Create one above, then invite the patient, pharmacy and nurse."
      : "You are not in any group yet. Open the invite link your doctor sent." }));
  }
  for (const g of groups) {
    parts.push(el("section", { className: "card" },
      el("p", { className: "name", textContent: g.name }),
      el("div", { className: "row" }, el("span", { className: "pill", textContent: ROLE_NAMES[g.my_role] }),
        g.patient_name && el("span", { className: "pill", textContent: g.patient_name }),
        g.closed && el("span", { className: "pill", textContent: "Closed" }),
        el("span", { className: "muted small", textContent: when(g.created) })),
      el("div", { className: "actions" }, el("button", { className: "primary", textContent: "Open", onclick: () => go("/app?g=" + g.id) }))));
  }
  show(...parts.filter(Boolean));
}

function newGroupForm(user, go) {
  if (!user.verified) {
    return el("p", { className: "card muted", textContent: "Your doctor registration is waiting for verification. You can create groups once it is approved." });
  }
  const name = el("input", { maxLength: 80, placeholder: "e.g. Ravi K, after discharge" });
  const patient = el("input", { maxLength: 80, placeholder: "Patient's name" });
  const error = el("p", { className: "error", role: "alert" });
  const form = el("form", { className: "card" }, el("h2", { textContent: "New care group" }),
    el("label", {}, "Group name", name), el("label", {}, "Patient name", patient), error,
    el("button", { className: "primary", type: "submit", textContent: "Create group" }));
  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      const { id } = await post("/groups", { name: name.value, patient_name: patient.value });
      saveGroupKey(id, newKey());
      go("/app?g=" + id);
    } catch (err) { error.textContent = err.message; }
  });
  return form;
}
