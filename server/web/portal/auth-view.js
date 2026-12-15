// Feature: sign in or create an account (phone + one-time code, one role per account).
import { el, show } from "./dom.js";
import { post, setToken } from "./api.js";
import { demoPanel } from "./demo-view.js";

export const ROLE_NAMES = { doctor: "Doctor", patient: "Patient", pharmacy: "Pharmacy", nurse: "Nurse", caregiver: "Caregiver" };

/** The front page: art, name, sign up or sign in, and a small demo button underneath.
 *  fixedRole: set when the person came from an invite for that role. Resolves with the signed-in user. */
export function loginView({ fixedRole = null, intro = "", demo = false } = {}) {
  return new Promise((resolve0) => {
    let resolve = resolve0;
    let signUp = true;
    const phone = el("input", { type: "tel", inputMode: "numeric", autocomplete: "tel", placeholder: "10-digit mobile number" });
    const code = el("input", { className: "code", inputMode: "numeric", maxLength: 6, autocomplete: "one-time-code" });
    const name = el("input", { autocomplete: "name", maxLength: 80 });
    const reg = el("input", { maxLength: 40, placeholder: "Medical council registration number" });
    const role = el("select", {}, ...Object.entries(ROLE_NAMES).map(([v, t]) => el("option", { value: v, textContent: t })));
    if (fixedRole) { role.value = fixedRole; role.disabled = true; }
    const regLabel = el("label", {}, "Registration number", reg);
    const newBits = el("div", { className: "stack" }, el("label", {}, "I am a", role), el("label", {}, "Your name", name), regLabel);
    const heading = el("h2", { className: "big" });
    const toggle = el("button", { type: "button", className: "link" });
    const note = el("span", { className: "muted small" });
    const error = el("p", { className: "error", role: "alert" });
    const button = el("button", { className: "primary", type: "submit", textContent: "Next" });
    const sync = () => {
      heading.textContent = signUp ? "Sign up" : "Sign in";
      newBits.hidden = !signUp;
      regLabel.hidden = role.value !== "doctor";
      toggle.textContent = signUp ? "Sign in." : "Sign up.";
      note.textContent = signUp ? "Already have an account?" : "New here?";
    };
    role.addEventListener("change", sync);
    toggle.addEventListener("click", () => { signUp = !signUp; sync(); });
    sync();
    const form = el("form", { className: "sheet-card" }, heading,
      newBits, el("label", {}, "Mobile number", phone), el("label", {}, "6-digit code", code),
      el("p", { className: "muted small", textContent: "Prototype: no SMS is sent. Use code 123456." }), error, button,
      el("div", { className: "center" }, note, toggle));
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      button.disabled = true;
      error.textContent = "";
      try {
        const data = await post("/auth/login", {
          phone: phone.value.replace(/[\s-]/g, ""), code: code.value.trim(),
          role: role.value, name: signUp ? name.value : "", reg_id: reg.value,
        });
        setToken(data.token);
        resolve(data.user);
      } catch (err) {
        error.textContent = err.status === 404 ? "No account for this number yet. Choose Sign up, pick your role and enter your name" : err.message;
        button.disabled = false;
      }
    });
    const demoBox = demo ? demoPanel((user, group) => { history.replaceState(null, "", "/app?g=" + group); leave(); resolve(user); }) : null;
    const badge = () => el("div", { className: "iqoo" }, el("img", { src: "/web/portal/iqoo-logo.svg", alt: "iQOO" }), el("span", { textContent: "Builders Cup" }));
    const art = (src) => el("img", { className: "art", src, alt: "" });

    // Page 1: the landing page. Skipped when someone arrives from an invite.
    const landing = () => {
      document.body.classList.add("gate", "landing");
      document.body.classList.remove("signup");
      show(badge(),
        el("div", { className: "title" }, el("p", { textContent: "Welcome to" }), el("h1", { className: "brandline", textContent: "CareLoop" })),
        art("/web/portal/landing_art.png"),
        el("p", { className: "tagline", textContent: "The doctor speaks, approves and shares. The patient understands, follows and can repeat it back." }),
        el("button", { className: "primary pill-btn", type: "button", textContent: "Get Started", onclick: formPage }),
        demoBox);
    };
    // Page 2: sign up or sign in, a white card rising over the illustration.
    const formPage = () => {
      document.body.classList.add("gate", "signup");
      document.body.classList.remove("landing");
      show(el("div", { className: "top" }, el("button", { className: "back-btn", type: "button", textContent: "Back", hidden: !!(fixedRole || intro), onclick: landing }), badge()),
        art("/web/portal/signup_art.png"),
        el("div", { className: "card-up" }, intro && el("p", { className: "muted", textContent: intro }), form, demoBox));
      phone.focus();
    };
    const leave = () => document.body.classList.remove("gate", "landing", "signup");
    const original = resolve;
    resolve = (u) => { leave(); original(u); };
    if (fixedRole || intro) formPage(); else landing();
  });
}
