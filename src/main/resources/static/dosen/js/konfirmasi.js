/* Halaman penuh "Konfirmasi kelas" dosen.
   - Muncul otomatis setelah login bila dosen BELUM konfirmasi semester ini (diatur login.js + penjaga di dosen.js).
   - Isinya HANYA kelas yang diajar (A / B / ...), berasal dari data master admin. Diisi SEKALI; setelah tersimpan kelas terkunci
     (hanya admin yang bisa mengubah) dan halaman ini tidak bisa dibuka lagi.
   - Jadwal mengawas TIDAK diisi di sini: jadwal ujian biasanya baru keluar belakangan, jadi dipilih nanti di menu "Kelas & Pengawas".
   Dimuat setelah /common/api.js dan dosen.js. */
const $ = id => document.getElementById(id);
let DATA = null;                 // dari GET /api/dosen/atur
let pilih = new Set();           // id kelas yang dicentang

// ---------- Kelas ----------

// kelompokkan kelas per mata kuliah: [[kelas A, kelas B], [kelas A, kelas B], ...]
const perMataKuliah = () => {
  const m = new Map();
  DATA.kelas.forEach(k => { if (!m.has(k.kode)) m.set(k.kode, []); m.get(k.kode).push(k); });
  return [...m.values()];
};

// teks di kanan kotak: "Pilih kelas" / "Kelas A & B"
function ringkasan(kodeMk) {
  const dipilih = DATA.kelas.filter(k => k.kode === kodeMk && pilih.has(k.idKelas));
  return dipilih.length
    ? { teks: `Kelas ${dipilih.map(k => esc(k.kelas)).join(" &amp; ")}`, ok: true }
    : { teks: "Pilih kelas", ok: false };
}

function renderFields() {
  $("fields").innerHTML = perMataKuliah().map((g, i) => {
    const r = ringkasan(g[0].kode);
    return `<div class="field" data-mk="${esc(g[0].kode)}">
      <label class="field-label" id="lbl${i}">${esc(g[0].kode)} · ${g[0].sks} SKS</label>
      <button type="button" class="field-box" aria-haspopup="true" aria-expanded="false" aria-labelledby="lbl${i}">
        <span class="field-ico"><i class="fa-solid fa-book"></i></span>
        <span class="field-name">${esc(g[0].nama)}</span>
        <span class="field-val ${r.ok ? "ok" : ""}">${r.teks}</span>
        <i class="fa-solid fa-chevron-down field-caret"></i>
      </button>
      <div class="field-list hidden" role="group" aria-label="Kelas ${esc(g[0].nama)}">
        ${g.map(k => `<label class="field-opt"><input type="checkbox" data-kelas="${esc(k.idKelas)}" ${pilih.has(k.idKelas) ? "checked" : ""}><span>Kelas ${esc(k.kelas)}</span></label>`).join("")}
      </div>
    </div>`;
  }).join("");
}

function tutupSemua(kecuali) {
  document.querySelectorAll(".field").forEach(f => {
    if (f === kecuali) return;
    f.classList.remove("open");
    f.querySelector(".field-list").classList.add("hidden");
    f.querySelector(".field-box").setAttribute("aria-expanded", "false");
  });
}

// ---------- Simpan ----------

async function simpan() {
  const btn = $("saveBtn");
  btn.disabled = true;
  try {
    await api("/dosen/atur/kelas", { method: "PUT", body: { kelas: [...pilih] } });
    location.href = "dashboard.html";
  } catch (e) {
    if (e.status === 401 || e.status === 403) { location.href = LOGIN_URL; return; }
    if (e.status === 409 && /sudah dikonfirmasi/i.test(e.message)) { location.href = "dashboard.html"; return; }
    showToast(e.message);
    btn.disabled = false;
  }
}

document.addEventListener("DOMContentLoaded", async () => {
  if (!(await appReady)) return;               // tunggu cek sesi + penjaga halaman (dosen.js)
  try {
    DATA = await api("/dosen/atur");
  } catch (e) {
    if (e.status === 401 || e.status === 403) { location.href = LOGIN_URL; return; }
    showLoadError(e.message);
    return;
  }

  pilih = new Set();           // konfirmasi pertama: belum ada yang tercentang

  $("hint").textContent = `Semester ${DATA.semester}: klik tiap mata kuliah, lalu centang kelas yang benar-benar Anda ajar (A, B, atau keduanya). Konfirmasi ini hanya dilakukan sekali; setelah disimpan, perubahan kelas hanya dapat dilakukan oleh admin.`;

  renderFields();

  const fields = $("fields");
  // buka / tutup dropdown (hanya satu terbuka sekali waktu)
  fields.addEventListener("click", e => {
    const box = e.target.closest(".field-box"); if (!box) return;
    const f = box.closest(".field"), list = f.querySelector(".field-list");
    const buka = list.classList.contains("hidden");
    tutupSemua(f);
    list.classList.toggle("hidden", !buka);
    f.classList.toggle("open", buka);
    box.setAttribute("aria-expanded", buka);
  });
  // centang / batalkan kelas: hanya ringkasan kotaknya yang diperbarui, supaya dropdown tidak menutup
  fields.addEventListener("change", e => {
    const id = e.target.dataset.kelas; if (!id) return;
    e.target.checked ? pilih.add(id) : pilih.delete(id);
    const f = e.target.closest(".field"), r = ringkasan(f.dataset.mk), val = f.querySelector(".field-val");
    val.innerHTML = r.teks;
    val.classList.toggle("ok", r.ok);
  });
  document.addEventListener("click", e => { if (!e.target.closest(".field")) tutupSemua(null); });

  $("saveBtn").addEventListener("click", () => {
    const ks = DATA.kelas.filter(k => pilih.has(k.idKelas));
    if (!ks.length) return showToast("Pilih minimal satu kelas yang Anda ajar.");
    dialog({
      title: "Konfirmasi kelas yang diampu",
      body: `<p>Anda mengonfirmasi mengajar:</p><ul>${ks.map(k => `<li>${esc(k.nama)} – Kelas ${esc(k.kelas)}</li>`).join("")}</ul>
             <p><b>Setelah disimpan, kelas tidak dapat diubah sendiri</b> (hanya oleh admin).</p>`,
      ok: "Ya, simpan",
      onOk: simpan
    });
  });
});