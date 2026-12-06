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

/* Pilihan aktif di dropdown sidebar = (mata kuliah / tugas besar, KELAS), disimpan per dosen sebagai "TB01|A".
   Tiap kelas yang diampu (A, B, ...) adalah satu pilihan sendiri. */
const courseKey = () => `jp_dosen_tb:${DOSEN ? DOSEN.nid : ""}`;
const getSel = () => {
  const [tb, kl] = String(store.get(courseKey()) ?? "").split("|");     // nilai lama hanya "TB01": kelas diambil yang pertama
  const course = COURSES.find(c => c.idTugasBesar === tb) || COURSES[0] || null;
  if (!course) return null;
  return { course, kelas: course.kelas.includes(kl) ? kl : course.kelas[0] };
};
const getCourse = () => getSel()?.course ?? null;     // mata kuliah / tugas besar aktif
const getKelas = () => getSel()?.kelas ?? null;       // kelas aktif, mis. "A"
const courseLabel = c => c ? `${c.singkatan} – Kelas ${c.kelas.join(" & ")}` : "Belum ada mata kuliah";   // semua kelas (modal profil)
const activeLabel = () => { const s = getSel(); return s ? `${s.course.singkatan} – Kelas ${s.kelas}` : "Belum ada mata kuliah"; };

/* Memuat data dari server */
async function initApp() {
  try {
    const me = await api("/auth/me");                     // cek sesi login di server
    if (me.role !== "dosen") { location.href = LOGIN_URL; return false; }

    // Penjaga konfirmasi kelas (sekali per semester):
    //  - halaman konfirmasi.html hanya boleh dibuka bila BELUM konfirmasi
    //  - halaman dosen lain hanya boleh dibuka bila SUDAH konfirmasi
    const st = await api("/dosen/atur/status");
    if (document.body.dataset.page === "konfirmasi") {
      if (st.sudahKonfirmasi) { location.href = "dashboard.html"; return false; }
    } else if (!st.sudahKonfirmasi) { location.href = "konfirmasi.html"; return false; }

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
  const c = getCourse(), kl = getKelas();
  const sel = document.getElementById("courseSelect");
  if (sel) {
    // Satu grup per mata kuliah; di dalamnya satu pilihan per kelas yang diampu (Kelas A, Kelas B, ...)
    sel.innerHTML = COURSES.length
      ? COURSES.map(x => `<optgroup label="${esc(x.nama)}">${x.kelas.map(k =>
          `<option value="${esc(x.idTugasBesar)}|${esc(k)}" ${c && x.idTugasBesar === c.idTugasBesar && k === kl ? "selected" : ""}>${esc(x.singkatan)} – Kelas ${esc(k)}</option>`).join("")}</optgroup>`).join("")
      : `<option>Belum ada mata kuliah</option>`;
    sel.disabled = !COURSES.length;
  }
  const line = document.getElementById("courseText");
  if (line) line.textContent = `Informatika UNPAR${c ? " • " + c.semester : ""}`;
  document.querySelectorAll(".profile-btn .who strong").forEach(el => el.textContent = DOSEN.nama);   // profil di kanan atas, sama seperti mahasiswa
}

/* Profil dosen (modal), dibuka dari tombol profil di kanan atas */
function showProfile() {
  if (!DOSEN) return;
  const mk = COURSES.length ? COURSES.map(x => esc(courseLabel(x))).join("<br>") : "Belum ada mata kuliah";
  document.getElementById("profileBody").innerHTML = `<button class="modal-close" data-close="profileModal" aria-label="Tutup">×</button>
    <div class="pf-head"><span class="pf-ava">${esc(initials(DOSEN.nama))}</span>
      <div><h2>${esc(DOSEN.nama)}</h2><span class="status-pill">Dosen</span></div></div>
    <div class="info-grid">
      <div class="full"><small>NID</small><b>${esc(DOSEN.nid)}</b></div>
      <div class="full"><small>Email</small><b>${esc(DOSEN.email)}</b></div>
      <div class="full"><small>Program Studi</small><b>Informatika UNPAR</b></div>
      <div class="full"><small>Mata kuliah yang diampu</small><b>${mk}</b></div>
    </div>
    <div class="modal-actions"><a class="soft-btn" href="atur.html">Atur Kelas &amp; Pengawas</a><button class="primary-btn" data-close="profileModal">Tutup</button></div>`;
  openModal("profileModal");
}

/* Sidebar bisa diperkecil (tersisa ikon). CSS-nya sudah ada di common/global.css; kunci simpan sama dengan mahasiswa */
function setupSidebarToggle() {
  const sidebar = document.querySelector(".sidebar");
  if (!sidebar) return;
  const toggle = document.createElement("button");
  toggle.type = "button"; toggle.className = "sidebar-toggle";
  sidebar.appendChild(toggle);
  const update = () => {
    const c = document.body.classList.contains("sidebar-collapsed");
    toggle.innerHTML = `<i class="fa-solid ${c ? "fa-angles-right" : "fa-angles-left"}"></i>`;
    toggle.setAttribute("aria-label", c ? "Buka sidebar" : "Tutup sidebar");
    toggle.setAttribute("title", c ? "Buka sidebar" : "Tutup sidebar");
  };
  document.body.classList.toggle("sidebar-collapsed", store.get("jp_sidebar_collapsed", false));
  update();
  toggle.addEventListener("click", () => {
    store.set("jp_sidebar_collapsed", document.body.classList.toggle("sidebar-collapsed"));
    update();
  });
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
  setupSidebarToggle();
  document.body.insertAdjacentHTML("beforeend", `
    <div class="modal-backdrop hidden" id="dialogModal"><div class="modal" role="dialog" aria-modal="true">
      <button class="modal-close" data-close="dialogModal" aria-label="Tutup">×</button>
      <h2 id="dlgTitle"></h2><div class="dlg-body" id="dlgBody"></div>
      <div class="modal-actions"><button class="soft-btn" id="dlgCancel" data-close="dialogModal">Batal</button><button class="primary-btn" id="dlgOk"></button></div>
    </div></div>
    <div class="modal-backdrop hidden" id="profileModal"><div class="modal profile-modal" role="dialog" aria-modal="true" id="profileBody"></div></div>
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
  if (e.target.closest("[data-action='profile']")) showProfile();
  if (e.target.closest("[data-action='logout']"))
    dialog({ title: "Keluar dari JAPRES?", body: "<p>Anda akan kembali ke halaman login.</p>", ok: "Ya, keluar", danger: true, onOk: logout });
});
document.addEventListener("keydown", e => { if (e.key === "Escape") document.querySelectorAll(".modal-backdrop").forEach(m => m.classList.add("hidden")); });