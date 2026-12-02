/* Halaman "Kelas & Pengawas" (logika tampilan dari dosen-atur.js; data kini dari GET/PUT /api/dosen/atur).
   Dimuat setelah /common/api.js dan dosen.js. */
const $ = id => document.getElementById(id);
const HARI_KERJA = ["Senin", "Selasa", "Rabu", "Kamis", "Jumat"];
const NAMA_HARI = ["Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"];
const NAMA_BULAN = ["Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"];
const dateOf = iso => new Date(iso + "T00:00:00");
const hariOf = iso => NAMA_HARI[dateOf(iso).getDay()];
const tglPendek = iso => `${dateOf(iso).getDate()} ${NAMA_BULAN[dateOf(iso).getMonth()]}`;
const keMenit = t => { const [h, m] = t.split(":"); return +h * 60 + +m; };
const beririsan = (a1, a2, b1, b2) => a1 < b2 && b1 < a2;

let DATA = null;                 // dari GET /api/dosen/atur
let pilihKelas = new Set();      // id kelas yang dicentang
let pilihAwas = new Set();       // key sesi ujian yang diawasi

const bentrokAwas = s => DATA.sesiUjian.some(x => x.key !== s.key && pilihAwas.has(x.key) && x.tanggal === s.tanggal
  && beririsan(keMenit(x.mulai), keMenit(x.selesai), keMenit(s.mulai), keMenit(s.selesai)));

// kelompokkan kelas per mata kuliah: [[kelas A, kelas B], [kelas A, kelas B], ...]
const perMataKuliah = () => {
  const m = new Map();
  DATA.kelas.forEach(k => { if (!m.has(k.kode)) m.set(k.kode, []); m.get(k.kode).push(k); });
  return [...m.values()];
};

// Daftar dropdown dibuat SEKALI (centang ditangani browser), supaya tidak menutup / berkedip saat dicentang
function renderDaftarKelas() {
  $("ddList").innerHTML = perMataKuliah().map(g => `<div class="dd-group" role="group" aria-label="${esc(g[0].nama)}">
    <div class="dd-group-head"><span class="code-chip">${esc(g[0].kode)}</span><b>${esc(g[0].nama)}</b><small>${g[0].sks} SKS</small></div>
    ${g.map(k => `<label class="dd-opt"><input type="checkbox" data-kelas="${esc(k.idKelas)}" ${pilihKelas.has(k.idKelas) ? "checked" : ""}><span>Kelas ${esc(k.kelas)}</span></label>`).join("")}
  </div>`).join("");
}

// Tombol dropdown: ringkasan kelas yang sedang dicentang
function renderKelas() {
  const grup = perMataKuliah().map(g => g.filter(k => pilihKelas.has(k.idKelas))).filter(g => g.length);
  $("ddHead").innerHTML = (grup.length
    ? `<span class="dd-selected">${grup.map(g => `<span class="dd-course"><span><span class="code-chip">${esc(g[0].kode)}</span><small>${g[0].sks} SKS</small></span><b>${esc(g[0].nama)} · Kelas ${g.map(k => esc(k.kelas)).join(" &amp; ")}</b></span>`).join("")}</span>`
    : `<span class="dd-placeholder">Klik untuk memilih kelas yang Anda ajar</span>`) + `<i class="fa-solid fa-chevron-down caret"></i>`;
}

function renderUjian() {
  const j = $("fJenis").value, h = $("fHari").value;
  const list = DATA.sesiUjian.filter(s => (!j || s.jenis === j) && (!h || hariOf(s.tanggal) === h))
    .sort((a, b) => (a.tanggal + a.mulai).localeCompare(b.tanggal + b.mulai));
  $("examList").innerHTML = list.length ? list.map(s => {
    const on = pilihAwas.has(s.key), off = !on && bentrokAwas(s);
    return `<label class="exam-item ${on ? "on" : ""} ${off ? "off" : ""}" title="${off ? "Bentrok dengan sesi mengawas lain yang sudah dipilih" : ""}">
      <span class="exam-date"><small>${hariOf(s.tanggal).toUpperCase()}</small><b>${tglPendek(s.tanggal)}</b></span>
      <span class="exam-info"><b>${esc(s.jenis)} ${esc(s.nama)}</b><span>${s.mulai}–${s.selesai} WIB${off ? " · bentrok" : ""}</span></span>
      <input type="checkbox" data-awas="${esc(s.key)}" ${on ? "checked" : ""} ${off ? "disabled" : ""}></label>`;
  }).join("") : `<p class="empty">Tidak ada sesi ujian yang cocok. Ubah jenis ujian atau hari.</p>`;
}

function renderRingkasan() {
  const ks = DATA.kelas.filter(k => pilihKelas.has(k.idKelas));
  const aw = DATA.sesiUjian.filter(s => pilihAwas.has(s.key)).sort((a, b) => (a.tanggal + a.mulai).localeCompare(b.tanggal + b.mulai));
  // SKS dihitung per mata kuliah (kelas A & B dari mata kuliah yang sama tidak dihitung dua kali)
  const sks = [...new Map(ks.map(k => [k.kode, k.sks])).values()].reduce((t, x) => t + x, 0);
  $("stats").innerHTML = [["Total beban", `${sks} SKS`, "wide"], ["Kelas diampu", `${ks.length} Kelas`, ""], ["Total mengawas", `${aw.length} Sesi`, ""]]
    .map(x => `<div class="stat ${x[2]}"><small>${x[0]}</small><b>${x[1]}</b></div>`).join("");
  $("sumKelas").innerHTML = ks.length
    ? ks.map(k => `<div class="sum-item"><div><b>${esc(k.nama)}</b><small>Kelas ${esc(k.kelas)}</small></div><span>${k.sks} SKS</span></div>`).join("")
    : `<p class="empty">Belum ada kelas dipilih.</p>`;
  $("sumAwas").innerHTML = aw.length
    ? aw.map(s => `<div class="sum-item"><div><b>${esc(s.jenis)} ${esc(s.nama)}</b><small>${hariOf(s.tanggal)} ${tglPendek(s.tanggal)} · ${s.mulai}–${s.selesai}</small></div></div>`).join("")
    : `<p class="empty">Belum ada sesi dipilih.</p>`;
}
const renderAll = () => { renderKelas(); renderUjian(); renderRingkasan(); };

async function simpan() {
  const btn = $("saveBtn");
  btn.disabled = true;
  try {
    await api("/dosen/atur", { method: "PUT", body: { kelas: [...pilihKelas], awas: [...pilihAwas] } });
    location.href = "dashboard.html";
  } catch (e) {
    if (e.status === 401 || e.status === 403) { location.href = LOGIN_URL; return; }
    showToast(e.message);                       // mis. "Sesi mengawas bentrok: ..." (409)
    btn.disabled = false;
  }
}

document.addEventListener("DOMContentLoaded", async () => {
  if (!(await appReady)) return;               // tunggu cek sesi (dosen.js)
  try {
    DATA = await api("/dosen/atur");
  } catch (e) {
    if (e.status === 401 || e.status === 403) { location.href = LOGIN_URL; return; }
    showLoadError(e.message);
    return;
  }
  // Belum pernah konfirmasi = belum ada yang tercentang; setelah disimpan, centang mengikuti data tersimpan
  pilihKelas = new Set(DATA.kelas.filter(k => k.dikonfirmasi).map(k => k.idKelas));
  pilihAwas = new Set(DATA.awas);

  const dd = $("ddList"), head = $("ddHead");
  $("kelasHint").textContent = `Semester ${DATA.semester}: berikut mata kuliah yang diberikan kepada Anda. Centang kelas yang benar-benar Anda ajar (A, B, atau keduanya).`;
  $("fHari").insertAdjacentHTML("beforeend", HARI_KERJA.map(d => `<option>${d}</option>`).join(""));

  const toggleDd = open => { dd.classList.toggle("hidden", !open); head.setAttribute("aria-expanded", open); };
  head.addEventListener("click", () => toggleDd(dd.classList.contains("hidden")));
  dd.addEventListener("change", e => {          // centang / batalkan kelas
    const id = e.target.dataset.kelas; if (!id) return;
    e.target.checked ? pilihKelas.add(id) : pilihKelas.delete(id);
    renderAll();
  });
  document.addEventListener("click", e => { if (!e.target.closest("#kelasDd")) toggleDd(false); });

  $("examList").addEventListener("change", e => {
    const k = e.target.dataset.awas; if (!k) return;
    e.target.checked ? pilihAwas.add(k) : pilihAwas.delete(k);
    renderAll();
  });
  ["fJenis", "fHari"].forEach(id => $(id).addEventListener("change", renderUjian));   // filter otomatis, tanpa tombol

  $("saveBtn").addEventListener("click", () => {
    const ks = DATA.kelas.filter(k => pilihKelas.has(k.idKelas));
    if (!ks.length) return showToast("Pilih minimal satu kelas yang Anda ajar.");
    dialog({
      title: "Konfirmasi kelas yang diampu",
      body: `<p>Anda mengonfirmasi mengajar:</p><ul>${ks.map(k => `<li>${esc(k.nama)} – Kelas ${esc(k.kelas)}</li>`).join("")}</ul>`,
      ok: "Ya, simpan",
      onOk: simpan
    });
  });

  renderDaftarKelas(); renderAll();
});
