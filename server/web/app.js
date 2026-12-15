"use strict";
// The prescription is decrypted here, in the browser, with the key from the link's #fragment.

const main = document.getElementById("main");
const linkId = location.pathname.split("/").pop();
const key = location.hash.slice(1);
const store = "careloop:" + linkId;
const SLOTS = { MORNING: ["Morning", 8], NOON: ["Afternoon", 13], EVENING: ["Evening", 17], NIGHT: ["Night", 21] };
const ROLE_NAMES = { pharmacy: "Pharmacy", nurse: "Nurse", patient: "Patient", caregiver: "Caregiver" };
const ADVICE = {
  water: "Drink plenty of water", rest: "Take rest", walk: "Walk every day", light_food: "Eat light, soft food", steam: "Take steam inhalation",
  oily: "Avoid oily food", spicy: "Avoid spicy food", sugar: "Avoid sugar and sweets", salt: "Reduce salt", cold: "Avoid cold drinks and ice cream",
  alcohol: "Do not drink alcohol", smoking: "Do not smoke", lifting: "Do not lift heavy things", breath: "Difficulty breathing", chest: "Chest pain",
  fever: "Fever that does not come down", vomit: "Repeated vomiting", rash: "Skin rash or swelling", bleed: "Bleeding", faint: "Fainting or severe dizziness",
};
let session = sessionStorage.getItem(store);
let role, rx, events = [], editing = null;

// Text always goes through textContent, so nothing in a prescription can inject markup.
function el(tag, props = {}, ...children) {
  const node = Object.assign(document.createElement(tag), props);
  node.append(...children.filter((c) => c !== null && c !== undefined && c !== false));
  return node;
}

function toast(text) {
  const t = document.getElementById("toast");
  t.textContent = text;
  t.classList.add("show");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => t.classList.remove("show"), 3500);
}

const bytes = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
const text64 = (b) => btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const aes = (use) => crypto.subtle.importKey("raw", bytes(key), "AES-GCM", false, [use]);

async function open(sealed) {
  const raw = bytes(sealed);
  const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv: raw.slice(0, 12) }, await aes("decrypt"), raw.slice(12));
  return new TextDecoder().decode(plain);
}

async function seal(plain) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const data = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, await aes("encrypt"), new TextEncoder().encode(plain));
  return text64(new Uint8Array([...iv, ...new Uint8Array(data)]));
}

async function api(path, body) {
  const headers = {};
  if (session) headers.Authorization = "Bearer " + session;
  if (body) headers["Content-Type"] = "application/json";
  let res;
  try {
    res = await fetch("/api/links/" + linkId + path, { method: body ? "POST" : "GET", headers, body: body && JSON.stringify(body) });
  } catch {
    throw Object.assign(new Error("No connection. Check the network and try again"), { status: 0 });
  }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    const message = typeof data.detail === "string" ? data.detail : "Enter the 6-digit code";
    throw Object.assign(new Error(message), { status: res.status });
  }
  return data;
}

async function load(data) {
  role = data.role;
  rx = JSON.parse(await open(data.sealed));
  await setEvents(data.events);
}

async function setEvents(list) {
  events = await Promise.all(list.map(async (e) => {
    let note = "";
    if (e.note) note = await open(e.note).catch(() => "");
    return { ...e, note };
  }));
}

function codeScreen(message = "") {
  document.getElementById("role").textContent = "";
  const input = el("input", { className: "code", id: "code", inputMode: "numeric", autocomplete: "one-time-code", maxLength: 6 });
  const error = el("p", { className: "error", role: "alert", textContent: message });
  const button = el("button", { className: "primary", type: "submit", textContent: "Open prescription" });
  const form = el("form", { className: "card" },
    el("label", {}, "6-digit code", input), error, button);
  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    button.disabled = true;
    error.textContent = "";
    try {
      const data = await api("/unlock", { code: input.value.trim() });
      session = data.session;
      sessionStorage.setItem(store, session);
      await load(data);
      render();
    } catch (err) {
      error.textContent = err.name === "OperationError" ? "This link is incomplete. Ask the doctor to send it again" : err.message;
      button.disabled = false;
      input.select();
    }
  });
  main.replaceChildren(el("h1", { textContent: "Enter the code from the doctor" }),
    el("p", { className: "muted", textContent: "The code opens this prescription once, on this device." }), form);
  input.focus();
}

async function record(item, status, slot = "", note = "") {
  try {
    const data = await api("/events", { item, status, slot, note: note ? await seal(note) : "" });
    await setEvents(data.events);
    editing = null;
    render();
    toast("Saved. The doctor can see this now");
  } catch (err) {
    if (err.status === 401) return signOut();
    toast(err.message);
  }
}

function signOut() {
  session = null;
  sessionStorage.removeItem(store);
  codeScreen("This link was opened on another device, or the session ended. Ask the doctor for a new code");
}

const amount = (m, a) => (a.includes("ml") ? a : `${a} ${m.form.toLowerCase()}`);

function facts(m) {
  const list = Object.keys(SLOTS).filter((s) => m.doses[s] !== undefined).map((s) => `${SLOTS[s][0]}: ${amount(m, m.doses[s])}`);
  if (m.asNeeded) list.push("Only when needed");
  if (m.food) list.push(m.food === "AFTER" ? "After food" : "Before food");
  list.push(m.days ? `${m.days} day${m.days === 1 ? "" : "s"}` : "Duration not stated");
  return el("div", { className: "facts" }, ...list.map((f) => el("span", { textContent: f })));
}

const title = (m) => el("p", { className: "name", textContent: `${m.name} ${m.strength}`.trim() });
const time = (at) => new Date(at * 1000).toLocaleString([], { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });

function pharmacyCard(m) {
  const last = events.filter((e) => e.role === "pharmacy" && e.item === m.id).pop();
  const status = last && last.status !== "pending" ? last.status : null;
  const label = { dispensed: "Dispensed", out_of_stock: "Out of stock", substitute: `Substitute suggested: ${last ? last.note : ""}` }[status];
  const card = el("section", { className: "card" + (status === "dispensed" ? " done" : status ? " problem" : "") }, title(m), facts(m));
  if (label) card.append(el("p", { className: "status " + (status === "dispensed" ? "good" : "bad"), textContent: `${label}, ${time(last.at)}` }));
  if (editing === m.id) {
    const input = el("input", { maxLength: 100, value: "" });
    const form = el("form", { className: "card" }, el("label", {}, "Substitute name and strength", input),
      el("div", { className: "actions" }, el("button", { className: "primary", type: "submit", textContent: "Send suggestion" }),
        el("button", { type: "button", textContent: "Cancel", onclick: () => { editing = null; render(); } })));
    form.addEventListener("submit", (e) => { e.preventDefault(); if (input.value.trim()) record(m.id, "substitute", "", input.value.trim()); });
    card.append(el("p", { className: "muted", textContent: "The doctor must agree before you dispense a substitute." }), form);
    setTimeout(() => input.focus());
  } else if (status) {
    card.append(el("div", { className: "actions" }, el("button", { textContent: "Change", onclick: () => record(m.id, "pending") })));
  } else {
    card.append(el("div", { className: "actions" },
      el("button", { className: "primary", textContent: "Dispensed", onclick: () => record(m.id, "dispensed") }),
      el("button", { textContent: "Out of stock", onclick: () => record(m.id, "out_of_stock") }),
      el("button", { textContent: "Suggest substitute", onclick: () => { editing = m.id; render(); } })));
  }
  return card;
}

const today = () => { const d = new Date(); return [d.getFullYear(), d.getMonth() + 1, d.getDate()].map((n) => String(n).padStart(2, "0")).join("-"); };

function doseLabel(slot) {
  const [day, name] = slot.split("T");
  return `${SLOTS[name] ? SLOTS[name][0] : name}${day === today() ? " today" : ", " + day}`;
}

function nurseCard(m) {
  const card = el("section", { className: "card" }, title(m), facts(m));
  for (const s of Object.keys(SLOTS).filter((k) => m.doses[k] !== undefined)) {
    const slot = `${today()}T${s}`;
    const given = events.find((e) => e.role === "nurse" && e.item === m.id && e.slot === slot);
    const due = new Date().getHours() >= SLOTS[s][1];
    card.append(given
      ? el("p", { className: "status good", textContent: `${SLOTS[s][0]} dose given, ${time(given.at)}` })
      : el("div", { className: "actions" }, el("button", {
        className: due ? "primary" : "", textContent: `Mark ${SLOTS[s][0].toLowerCase()} dose given${due ? " (due)" : ""}`,
        onclick: () => record(m.id, "given", slot),
      })));
  }
  return card;
}

function readOnlyCard(m) {
  const card = el("section", { className: "card" }, title(m), facts(m));
  events.filter((e) => e.role === "patient" && e.item === m.id).slice(-6).reverse().forEach((e) =>
    card.append(el("p", { className: "status " + (e.status === "taken" ? "good" : "bad"), textContent: `${doseLabel(e.slot)}: ${e.status}` })));
  return card;
}

const advice = (a) => ADVICE[a.code] || a.text;

function render() {
  document.getElementById("role").textContent = ROLE_NAMES[role];
  const cardFor = { pharmacy: pharmacyCard, nurse: nurseCard }[role] || readOnlyCard;
  const parts = [
    el("h1", { textContent: rx.patient || "Patient" }),
    el("p", { className: "muted", textContent: [rx.diagnosis && role !== "pharmacy" ? rx.diagnosis : null, rx.doctor ? `Approved by ${rx.doctor}` : "Approved by the doctor", time(rx.approvedAt / 1000)].filter(Boolean).join(" · ") }),
    ...rx.medicines.map(cardFor),
  ];
  if (role !== "pharmacy") {
    const care = [...rx.dos, ...rx.donts];
    if (care.length) parts.push(el("section", { className: "card" }, el("h2", { textContent: "Care advice" }), el("ul", {}, ...care.map((a) => el("li", { textContent: advice(a) })))));
    if (rx.redFlags.length) parts.push(el("section", { className: "card flags" }, el("h2", { textContent: "Go to hospital at once if" }), el("ul", {}, ...rx.redFlags.map((a) => el("li", { textContent: advice(a) })))));
    if (rx.followUpDays) parts.push(el("p", { className: "card", textContent: `See the doctor again after ${rx.followUpDays} days` }));
  }
  main.replaceChildren(...parts);
}

async function start() {
  if (!key || !window.crypto || !crypto.subtle) {
    main.replaceChildren(el("h1", { textContent: key ? "This page needs a secure (https) connection" : "This link is incomplete" }),
      el("p", { className: "muted", textContent: "Ask the doctor to send the full link again." }));
    return;
  }
  if (!session) return codeScreen();
  try {
    await load(await api(""));
    render();
  } catch (err) {
    if (err.status === 401) codeScreen();
    else main.replaceChildren(el("h1", { textContent: "Can't open this prescription" }), el("p", { className: "muted", textContent: err.message }));
  }
}

setInterval(async () => {
  if (!rx || !session || editing || document.hidden) return;
  try {
    const before = JSON.stringify(events);
    await setEvents((await api("")).events);
    if (JSON.stringify(events) !== before) render();
  } catch (err) {
    if (err.status === 401) { rx = null; signOut(); }
  }
}, 8000);

start();
