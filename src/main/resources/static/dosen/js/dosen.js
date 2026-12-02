/* Inti bersama untuk halaman Dosen (pengganti common/global.js, yang khusus mahasiswa).
   Dimuat setelah /common/api.js dan sebelum script halaman. */
const LOGIN_URL = "/login/login.html";
const SESSION_MS = 30 * 60 * 1000;   // sesi berakhir setelah 30 menit tanpa aktivitas

let DOSEN = null;     // dari GET /api/dosen/profil
let COURSES = [];     // dari GET /api/dosen/mata-kuliah (tugas besar yang kelasnya diampu)
let appReady = null;  // Promise<boolean>; halaman menunggu ini sebelum menggambar tampilan

const store = {
  get(k, d = null) { try { const v = localStorage.getItem(k); return v === null ? d : JSON.parse(v); } catch { return d; } },
  set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch { } },
  del(k) { try { localStorage.removeItem(k); } catch { } }
};
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const initials = n => n.replace(/^(Dr|Ir|Prof)\.\s*/i, "").split(/[\s,]+/).filter(Boolean).slice(0, 2).map(w => w[0]).join("").toUpperCase();

/* Mata kuliah aktif (dipilih di dropdown sidebar), disimpan per dosen */
const courseKey = () => `jp_dosen_tb:${DOSEN ? DOSEN.nid : ""}`;
const getCourse = () => COURSES.find(c => c.idTugasBesar === store.get(courseKey())) || COURSES[0] || null;
const courseLabel = c => c ? `${c.singkatan} – Kelas ${c.kelas.join(", ")}` : "Belum ada mata kuliah";

/* Memuat data dari server */
async function initApp() {
  try {
    const me = await api("/auth/me");                     // cek sesi login di server
    if (me.role !== "dosen") { location.href = LOGIN_URL; return false; }
    const [profil, mk] = await Promise.all([api("/dosen/profil"), api("/dosen/mata-kuliah")]);
    DOSEN = profil; COURSES = mk;
    renderShell();
    return true;
  } catch (e) {
    if (e.status === 401 || e.status === 403) { location.href = LOGIN_URL; return false; }
    showLoadError(e.message);
    return false;
  }
}

/* Pesan pengganti isi halaman (gagal dimuat / belum ada data).
   Bila halaman punya #pageMessage, pesan ditaruh di sana dan #pageContent hanya DISEMBUNYIKAN (tidak dihapus),
   supaya halaman bisa menggambar ulang lagi nanti, mis. setelah Dosen mengganti mata kuliah.
   Halaman tanpa #pageMessage (Informasi Kelompok) menggambar ulang seluruh #pageContent, jadi pesan ditaruh di sana. */
function showPageMessage(html) {
  const msg = document.getElementById("pageMessage"), content = document.getElementById("pageContent");
  const box = msg || content;
  if (!box) return false;
  box.innerHTML = html;
  if (msg && content) content.classList.add("hidden");
  return true;
}
function clearPageMessage() {
  const msg = document.getElementById("pageMessage");
  if (msg) msg.innerHTML = "";
  document.getElementById("pageContent")?.classList.remove("hidden");
}

// Skenario abnormal "gagal dimuat": pesan + tombol Coba Lagi
function showLoadError(msg) {
  const ok = showPageMessage(`<section class="panel load-error">
      <p><b>Data gagal dimuat.</b> ${esc(msg)}</p>
      <button class="primary-btn" id="retryBtn"><i class="fa-solid fa-rotate-right"></i> Coba Lagi</button>
    </section>`);
  if (!ok) return showToast(msg);
  document.getElementById("retryBtn").onclick = () => location.reload();
}

/* Sidebar: dropdown mata kuliah + kartu dosen */
function renderShell() {
  const c = getCourse();
  const sel = document.getElementById("courseSelect");
  if (sel) {
    sel.innerHTML = COURSES.length
      ? COURSES.map(x => `<option value="${esc(x.idTugasBesar)}" ${c && x.idTugasBesar === c.idTugasBesar ? "selected" : ""}>${esc(courseLabel(x))}</option>`).join("")
      : `<option>Belum ada mata kuliah</option>`;
    sel.disabled = !COURSES.length;
  }
  const line = document.getElementById("courseText");
  if (line) line.textContent = `Informatika UNPAR • ${c ? c.semester : "-"}`;
  const card = document.getElementById("dosenCard");
  if (card) card.innerHTML = `<span class="avatar-small">${esc(initials(DOSEN.nama))}</span>
    <span class="who"><strong>${esc(DOSEN.nama)}</strong><small>Dosen</small></span>`;
}

/* Modal, dialog, toast */
function openModal(id) { document.getElementById(id)?.classList.remove("hidden"); }
function closeModal(id) { document.getElementById(id)?.classList.add("hidden"); }
function showToast(msg) {
  const t = document.getElementById("toast"); if (!t) return;
  t.textContent = msg; t.classList.remove("hidden");
  clearTimeout(showToast.t); showToast.t = setTimeout(() => t.classList.add("hidden"), 2800);
}
// cancel = null berarti hanya satu tombol (untuk pesan penolakan)
function dialog({ title, body, ok = "Ya, lanjutkan", cancel = "Batal", danger = false, onOk }) {
  document.getElementById("dlgTitle").textContent = title;
  document.getElementById("dlgBody").innerHTML = body;
  const okBtn = document.getElementById("dlgOk"), cancelBtn = document.getElementById("dlgCancel");
  okBtn.textContent = ok; okBtn.classList.toggle("danger", danger);
  cancelBtn.classList.toggle("hidden", cancel === null); if (cancel) cancelBtn.textContent = cancel;
  okBtn.onclick = () => { closeModal("dialogModal"); onOk && onOk(); };
  openModal("dialogModal");
}

/* Sesi & logout */
function checkSession() {
  const last = store.get("jp_last");
  if (last && Date.now() - last > SESSION_MS) { store.del("jp_last"); location.href = LOGIN_URL; return false; }
  store.set("jp_last", Date.now()); return true;
}
async function logout() {
  store.del("jp_last");
  try { await api("/auth/logout", { method: "POST" }); } catch { }
  location.href = LOGIN_URL;
}

document.addEventListener("DOMContentLoaded", () => {
  document.body.insertAdjacentHTML("beforeend", `
    <div class="modal-backdrop hidden" id="dialogModal"><div class="modal" role="dialog" aria-modal="true">
      <button class="modal-close" data-close="dialogModal" aria-label="Tutup">×</button>
      <h2 id="dlgTitle"></h2><div class="dlg-body" id="dlgBody"></div>
      <div class="modal-actions"><button class="soft-btn" id="dlgCancel" data-close="dialogModal">Batal</button><button class="primary-btn" id="dlgOk"></button></div>
    </div></div>
    <div class="toast hidden" id="toast"></div>`);

  // Ganti mata kuliah dari dropdown sidebar -> halaman menggambar ulang lewat event japres:change
  document.getElementById("courseSelect")?.addEventListener("change", e => {
    store.set(courseKey(), e.target.value);
    renderShell();
    document.dispatchEvent(new CustomEvent("japres:change"));
  });

  if (!checkSession()) { appReady = Promise.resolve(false); return; }
  appReady = initApp();
});

document.addEventListener("click", e => {
  checkSession();
  const close = e.target.closest("[data-close]");
  if (close) closeModal(close.dataset.close);
  if (e.target.classList.contains("modal-backdrop")) e.target.classList.add("hidden");
  if (e.target.closest("[data-action='logout']"))
    dialog({ title: "Keluar dari JAPRES?", body: "<p>Anda akan kembali ke halaman login.</p>", ok: "Ya, keluar", danger: true, onOk: logout });
});
document.addEventListener("keydown", e => { if (e.key === "Escape") document.querySelectorAll(".modal-backdrop").forEach(m => m.classList.add("hidden")); });
