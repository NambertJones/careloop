// The group key never leaves the browsers of the people invited. The server only sees ciphertext.
const keyName = (gid) => "careloop:gk:" + gid;
export const groupKey = (gid) => localStorage.getItem(keyName(gid));
export const saveGroupKey = (gid, key) => localStorage.setItem(keyName(gid), key);

export const bytes = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
export const text64 = (b) => btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
export const newKey = () => text64(crypto.getRandomValues(new Uint8Array(32)));
const aes = (key, use) => crypto.subtle.importKey("raw", bytes(key), "AES-GCM", false, [use]);

export async function seal(key, plain) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const data = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, await aes(key, "encrypt"), new TextEncoder().encode(plain));
  return text64(new Uint8Array([...iv, ...new Uint8Array(data)]));
}

export async function open(key, sealed) {
  const raw = bytes(sealed);
  const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv: raw.slice(0, 12) }, await aes(key, "decrypt"), raw.slice(12));
  return new TextDecoder().decode(plain);
}
