// Wording shared by the prescription views and the printable template.
export const SLOTS = { MORNING: ["Morning", 8], NOON: ["Afternoon", 13], EVENING: ["Evening", 17], NIGHT: ["Night", 21] };
export const ADVICE = {
  water: "Drink plenty of water", rest: "Take rest", walk: "Walk every day", light_food: "Eat light, soft food", steam: "Take steam inhalation",
  oily: "Avoid oily food", spicy: "Avoid spicy food", sugar: "Avoid sugar and sweets", salt: "Reduce salt", cold: "Avoid cold drinks and ice cream",
  alcohol: "Do not drink alcohol", smoking: "Do not smoke", lifting: "Do not lift heavy things", breath: "Difficulty breathing", chest: "Chest pain",
  fever: "Fever that does not come down", vomit: "Repeated vomiting", rash: "Skin rash or swelling", bleed: "Bleeding", faint: "Fainting or severe dizziness",
};
export const advice = (a) => ADVICE[a.code] || a.text;
export const formText = (f) => (f ? f[0] + f.slice(1).toLowerCase() : "Tablet");
export const amount = (m, a) => (a.includes("ml") ? a : `${a} ${formText(m.form).toLowerCase()}`);
export const doseList = (m) => {
  const list = Object.keys(SLOTS).filter((s) => m.doses[s] !== undefined).map((s) => `${SLOTS[s][0]}: ${amount(m, m.doses[s])}`);
  if (m.asNeeded) list.push("Only when needed");
  return list;
};
export const foodText = (m) => (m.food === "AFTER" ? "After food" : m.food === "BEFORE" ? "Before food" : "");
export const daysText = (m) => (m.days ? `${m.days} day${m.days === 1 ? "" : "s"}` : "Duration not stated");
export const today = () => { const d = new Date(); return [d.getFullYear(), d.getMonth() + 1, d.getDate()].map((n) => String(n).padStart(2, "0")).join("-"); };
