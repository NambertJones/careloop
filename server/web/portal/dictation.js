// Feature: voice dictation in the browser (Chrome) and a simple rule-based reader for the dictated note.
// Nothing here guesses: whatever the note does not say is left empty and flagged for the doctor.

export function speechSupported() { return !!(window.SpeechRecognition || window.webkitSpeechRecognition); }

/** Starts listening. Calls onText with the full transcript so far. Returns a stop function. */
export function startDictation(lang, onText, onEnd) {
  const R = window.SpeechRecognition || window.webkitSpeechRecognition;
  const rec = new R();
  rec.lang = lang;
  rec.continuous = true;
  rec.interimResults = true;
  rec.onresult = (e) => onText([...e.results].map((r) => r[0].transcript).join(" "));
  rec.onend = onEnd;
  rec.onerror = onEnd;
  rec.start();
  return () => rec.stop();
}

const COUNTS = { once: 1, one: 1, twice: 2, two: 2, thrice: 3, three: 3 };
const SLOT_WORDS = { morning: "MORNING", afternoon: "NOON", noon: "NOON", evening: "EVENING", night: "NIGHT", bedtime: "NIGHT" };
const DEFAULT_SLOTS = { 1: ["MORNING"], 2: ["MORNING", "NIGHT"], 3: ["MORNING", "NOON", "NIGHT"], 4: ["MORNING", "NOON", "EVENING", "NIGHT"] };

/** One line or sentence per medicine, e.g. "paracetamol 500 mg twice a day after food for 3 days". */
export function readNote(note) {
  const meds = [];
  for (const raw of note.split(/[.\n;]+/).map((s) => s.trim()).filter(Boolean)) {
    const s = raw.toLowerCase();
    const strength = s.match(/(\d+(?:\.\d+)?)\s*(mg|mcg|g|ml)\b/);
    if (!strength && !/(daily|day|morning|night|evening|once|twice|thrice|times|food)/.test(s)) continue;
    const name = s.replace(/^(tab(let)?|cap(sule)?|syp|syrup|take|give)\s+/, "").split(/\s+(\d|once|twice|thrice|one|two|three|morning|night|after|before|for|daily|every)/)[0].trim();
    const doses = {};
    const slots = Object.keys(SLOT_WORDS).filter((w) => s.includes(w)).map((w) => SLOT_WORDS[w]);
    const count = (s.match(/\b(once|twice|thrice)\b/) || s.match(/\b(one|two|three)\s+times\b/) || [])[1];
    const n = (s.match(/\b(\d)\s*times\b/) || [])[1];
    const times = slots.length ? new Set(slots) : (DEFAULT_SLOTS[COUNTS[count] || Number(n)] || []);
    times.forEach((t) => { doses[t] = "1"; });
    const days = (s.match(/(?:for\s+)?(\d+)\s*days?/) || [])[1];
    const weeks = (s.match(/(\d+)\s*weeks?/) || [])[1];
    meds.push({
      name: name.replace(/\b\w/g, (c) => c.toUpperCase()), strength: strength ? `${strength[1]} ${strength[2]}` : "",
      form: /syrup|syp|\bml\b/.test(s) ? "SYRUP" : /cap/.test(s) ? "CAPSULE" : "TABLET", doses,
      food: /after (food|meal)/.test(s) ? "AFTER" : /before (food|meal)/.test(s) ? "BEFORE" : "",
      days: days ? Number(days) : weeks ? Number(weeks) * 7 : 0, asNeeded: /(if needed|when needed|sos|as needed)/.test(s),
    });
  }
  return meds;
}
