/* ini buat fungsi bareng2 buat halaman admin
dipake di admin-dashboard, admin-import, dan admin-master.
global.js itu khusus mahasiswa (dia langsung ngecek role mahasiswa),
jadi admin pake file ini aja. */

const LOGIN_URL = "/login/login.html";   // path absolut, soalnya halaman admin ada di /admin/pages/
const SESSION_MS = 30 * 60 * 1000;       // 30 menit nggak ada aktivitas = keluar, sama kayak mahasiswa

let ADMIN = null;   // data admin yang login, diambil dari /api/auth/me

// dialog konfirmasi dan toast ditaruh di sini biar tiap halaman nggak nulis ulang
document.body.insertAdjacentHTML("beforeend", `
<div class="modal-backdrop hidden" id="dialogModal">
    <div class="modal" role="dialog" aria-modal="true">
    <button class="modal-close" data-close="dialogModal" aria-label="Tutup">×</button>
    <h2 id="dlgTitle"></h2>
    <div class="dlg-body" id="dlgBody"></div>
    <div class="modal-actions">
        <button class="soft-btn" id="dlgCancel" data-close="dialogModal">Batal</button>
        <button class="primary-btn" id="dlgOk"></button>
    </div>
</div>
</div>
<div class="toast hidden" id="toast"></div>`);

/* helper umum */

// biar teks dari database atau excel nggak bisa nyelipin html
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
}[c]));

function openModal(id) { document.getElementById(id)?.classList.remove("hidden"); }
function closeModal(id) { document.getElementById(id)?.classList.add("hidden"); }

function showToast(msg) {
    const t = document.getElementById("toast");
    t.textContent = msg;
    t.classList.remove("hidden");
    clearTimeout(showToast.timer);
    showToast.timer = setTimeout(() => t.classList.add("hidden"), 2800);
}

// dialog konfirmasi. kalau cancel = null, tombol batal disembunyiin
function dialog({ title, body, ok = "Ya", cancel = "Batal", danger = false, onOk }) {
    document.getElementById("dlgTitle").textContent = title;
    document.getElementById("dlgBody").innerHTML = body;
    const okBtn = document.getElementById("dlgOk");
    const cancelBtn = document.getElementById("dlgCancel");
    okBtn.textContent = ok;
    okBtn.classList.toggle("danger", danger);
    cancelBtn.classList.toggle("hidden", cancel === null);
    if (cancel) cancelBtn.textContent = cancel;
    okBtn.onclick = () => { closeModal("dialogModal"); onOk && onOk(); };
    openModal("dialogModal");
}

/* sesi */

// cek sesi di browser. kalau lama nggak diklik, dianggap habis.
function cekSesiLokal() {
    const last = Number(localStorage.getItem("jp_last") || 0);
    if (last && Date.now() - last > SESSION_MS) return false;
    localStorage.setItem("jp_last", String(Date.now()));
    return true;
}

// dipanggil di awal tiap halaman admin. bukan admin = dilempar ke login.
async function cekLogin() {
    if (!cekSesiLokal()) { location.href = LOGIN_URL; return false; }

    try {
        ADMIN = await api("/auth/me");
    } catch (e) {
        if (e.status === 401 || e.status === 403) location.href = LOGIN_URL;
        else showToast(e.message);   // mungkin server mati, jadi cuma kasih tau
        return false;
    }

    if (ADMIN.role !== "admin") { location.href = LOGIN_URL; return false; }

    // isi nama admin di semua elemen yang punya data-admin-nama
    document.querySelectorAll("[data-admin-nama]").forEach(el => (el.textContent = ADMIN.nama));
    return true;
}

async function logout() {
    localStorage.removeItem("jp_last");
    try { await api("/auth/logout", { method: "POST" }); } catch { }   // hapus sesi di server
    location.href = LOGIN_URL;
}

/* klik dan keyboard */

document.addEventListener("click", e => {
    if (!cekSesiLokal()) { location.href = LOGIN_URL; return; }   // klik setelah 30 menit diam

    const tutup = e.target.closest("[data-close]");
    if (tutup) closeModal(tutup.dataset.close);
    if (e.target.classList.contains("modal-backdrop")) e.target.classList.add("hidden");

    if (e.target.closest("#logoutBtn")) {
        dialog({
            title: "Keluar dari JAPRES?",
            body: "<p>Anda akan kembali ke halaman login.</p>",
            ok: "Ya, keluar",
            danger: true,
            onOk: logout,
        });
    }
});

// tombol Escape nutup semua modal
document.addEventListener("keydown", e => {
    if (e.key === "Escape") {
        document.querySelectorAll(".modal-backdrop").forEach(m => m.classList.add("hidden"));
    }
});