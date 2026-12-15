// Feature: one care group: members, invites (doctor), access log (doctor), and the prescriptions.
import { el, show, when } from "./dom.js";
import { get, post, del } from "./api.js";
import { groupKey } from "./crypto.js";
import { ROLE_NAMES } from "./auth-view.js";
import { prescriptionsSection } from "./rx-view.js";
import { rxFormView } from "./rx-form.js";

export async function groupView(user, gid, go) {
  const g = await get("/groups/" + gid);
  const key = groupKey(gid);
  const parts = [
    el("button", { className: "back", textContent: "← All groups", onclick: () => go("/app") }),
    el("h1", { textContent: g.name }),
    el("p", { className: "muted", textContent: [g.patient_name, `Doctor: ${g.doctor.name}`, g.closed ? "Closed" : null].filter(Boolean).join(" · ") }),
  ];
  if (!key) {
    parts.push(el("p", { className: "card muted", textContent: "This browser does not have the group's key, so prescriptions can't be opened here. Use the browser you joined with, or ask the doctor for a new invite." }));
  }
  parts.push(membersCard(g, gid, go, user));
  if (g.my_role === "doctor" && !g.closed) parts.push(invitesCard(g, gid, key, () => go("/app?g=" + gid)));
  if (key) {
    if (g.my_role === "doctor" && !g.closed) {
      parts.push(el("div", { className: "actions" }, el("button", { className: "primary", textContent: "New prescription", onclick: () => rxFormView(user, g, key, go) })));
    }
    parts.push(await prescriptionsSection(g, gid, key, user));
  }
  if (g.my_role === "doctor") parts.push(await logCard(gid), closeCard(gid, g, go));
  show(...parts);
}

function membersCard(g, gid, go, user) {
  const rows = g.members.map((m) => el("div", { className: "row" },
    el("span", { textContent: m.name }), el("span", { className: "pill", textContent: ROLE_NAMES[m.role] }),
    g.my_role === "doctor" && !g.closed && el("button", { textContent: "Remove", onclick: async () => {
      if (confirm(`Remove ${m.name} from this group?`)) { await del(`/groups/${gid}/members/${m.id}`); go("/app?g=" + gid); }
    } })));
  return el("section", { className: "card" }, el("h2", { textContent: "People in this group" }),
    el("div", { className: "row" }, el("span", { textContent: g.doctor.name }), el("span", { className: "pill", textContent: "Doctor" })),
    ...rows, !rows.length && el("p", { className: "muted", textContent: "Nobody has joined yet." }));
}

function invitesCard(g, gid, key, refresh) {
  const out = el("div", { className: "card", hidden: true });
  const make = (role) => async () => {
    if (!key) return;
    const inv = await post(`/groups/${gid}/invites`, { role });
    const link = `${location.origin}/join/${inv.id}#${key}`;
    out.hidden = false;
    out.replaceChildren(el("p", { textContent: `Invite for the ${ROLE_NAMES[role].toLowerCase()} (works once, expires ${when(inv.expires)})` }),
      el("p", { className: "linkbox", textContent: link }),
      el("div", { className: "actions" }, el("button", { className: "primary", textContent: "Copy link",
        onclick: async () => { await navigator.clipboard.writeText(link).catch(() => {}); out.querySelector(".linkbox").classList.add("copied"); } })));
  };
  const open = g.invites || [];
  return el("section", { className: "card" }, el("h2", { textContent: "Invite someone" }),
    el("p", { className: "muted small", textContent: "Each link is for one person in one role. The key is inside the link and never reaches the server." }),
    el("div", { className: "actions" }, ...["patient", "pharmacy", "nurse", "caregiver"].map((r) =>
      el("button", { textContent: ROLE_NAMES[r], onclick: make(r) }))),
    out, open.length ? el("p", { className: "muted small", textContent: `${open.length} invite${open.length === 1 ? "" : "s"} not used yet` }) : null);
}

async function logCard(gid) {
  const log = await get(`/groups/${gid}/log`);
  return el("section", { className: "card" }, el("h2", { textContent: "Access log" }),
    ...log.slice(0, 20).map((l) => el("p", { className: "small", textContent: `${when(l.at)} · ${l.name || "—"} (${l.role || "—"}) · ${l.action}` })));
}

function closeCard(gid, g, go) {
  if (g.closed) return null;
  return el("div", { className: "actions" }, el("button", { textContent: "Close this group", onclick: async () => {
    if (confirm("Close this group? Nobody will be able to record anything more.")) { await post(`/groups/${gid}/close`); go("/app?g=" + gid); }
  } }));
}
