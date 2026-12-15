// Every call to the server goes through here.
const TOKEN = "careloop:token";
export const token = () => localStorage.getItem(TOKEN);
export const setToken = (t) => (t ? localStorage.setItem(TOKEN, t) : localStorage.removeItem(TOKEN));

export async function call(method, path, body) {
  const headers = {};
  if (token()) headers.Authorization = "Bearer " + token();
  if (body) headers["Content-Type"] = "application/json";
  let res;
  try {
    res = await fetch("/api" + path, { method, headers, body: body && JSON.stringify(body) });
  } catch {
    throw Object.assign(new Error("No connection. Check the network and try again"), { status: 0 });
  }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    const d = data.detail;
    const message = typeof d === "string" ? d : Array.isArray(d) ? "Please check what you typed" : "Something went wrong";
    throw Object.assign(new Error(message), { status: res.status });
  }
  return data;
}
export const get = (p) => call("GET", p);
export const post = (p, b) => call("POST", p, b || {});
export const del = (p) => call("DELETE", p);
