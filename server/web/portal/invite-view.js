// Feature: joining a group from an invite link (/join/<id>#<group key>).
import { el, show } from "./dom.js";
import { get, post, token } from "./api.js";
import { saveGroupKey } from "./crypto.js";
import { loginView, ROLE_NAMES } from "./auth-view.js";

export async function joinView(inviteId, key, me, go) {
  let info;
  try {
    info = await get("/invites/" + inviteId);
  } catch (err) {
    return show(el("h1", { textContent: "Can't use this invite" }), el("p", { className: "muted", textContent: err.message }));
  }
  if (!key) {
    return show(el("h1", { textContent: "This link is incomplete" }), el("p", { className: "muted", textContent: "Ask the doctor to send the full link again." }));
  }
  let user = token() ? await me().catch(() => null) : null;
  if (!user) {
    user = await loginView({ fixedRole: info.role, intro: `You are invited to “${info.group}” as ${ROLE_NAMES[info.role]}.` });
  }
  try {
    const { group } = await post(`/invites/${inviteId}/join`);
    saveGroupKey(group, key);
    history.replaceState(null, "", "/app");
    go("/app?g=" + group);
  } catch (err) {
    show(el("h1", { textContent: "Can't join" }), el("p", { className: "error", textContent: err.message }),
      el("div", { className: "actions" }, el("button", { textContent: "Go to my groups", onclick: () => go("/app") })));
  }
}
