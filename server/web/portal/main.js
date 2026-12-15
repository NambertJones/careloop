// Starts the portal and routes between features. Each view lives in its own file.
import { el, show } from "./dom.js";
import { get, token, setToken, post } from "./api.js";
import { loginView, ROLE_NAMES } from "./auth-view.js";
import { groupsView } from "./groups-view.js";
import { groupView } from "./group-view.js";
import { joinView } from "./invite-view.js";

const signout = document.getElementById("signout");
const roleTag = document.getElementById("role");
const me = () => get("/auth/me");

function go(url) { history.pushState(null, "", url); route(); }
window.addEventListener("popstate", route);

signout.addEventListener("click", async () => {
  await post("/auth/logout").catch(() => {});
  setToken(null);
  route();
});

async function route() {
  const path = location.pathname;
  roleTag.textContent = "";
  signout.hidden = true;
  try {
    if (path.startsWith("/join/")) {
      return await joinView(path.split("/")[2], location.hash.slice(1), me, go);
    }
    let user = token() ? await me().catch(() => null) : null;
    if (!user) {
      user = await loginView({ demo: true });
      history.replaceState(null, "", location.pathname + location.search);
    }
    roleTag.textContent = ROLE_NAMES[user.role];
    signout.hidden = false;
    const gid = new URLSearchParams(location.search).get("g");
    if (gid) await groupView(user, gid, go);
    else await groupsView(user, go);
  } catch (err) {
    if (err.status === 401) { setToken(null); return route(); }
    show(el("h1", { textContent: "Something went wrong" }), el("p", { className: "error", textContent: err.message }),
      el("div", { className: "actions" }, el("button", { textContent: "Back to groups", onclick: () => go("/app") })));
  }
}

route();
