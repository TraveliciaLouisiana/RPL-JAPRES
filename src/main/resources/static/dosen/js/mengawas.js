/* Halaman "Atur jadwal mengawas ujian" (dosen): daftar LENGKAP ujian untuk dipilih.
   Dibuka dari tombol Edit / "Pilih jadwal mengawas" di halaman Kelas & Pengawas; setelah Simpan kembali ke sana.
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
let pilihAwas = new Set();       // key sesi ujian yang diawasi

const bentrokAwas = s => DATA.sesiUjian.some(x => x.key !== s.key && pilihAwas.has(x.key) && x.tanggal === s.tanggal
  && beririsan(keMenit(x.mulai), keMenit(x.selesai), keMenit(s.mulai), keMenit(s.selesai)));

function renderUjian() {
  const j = $("fJenis").value, h = $("fHari").value;
  const list = DATA.sesiUjian.filter(s => (!j || s.jenis === j) && (!h || hariOf(s.tanggal) === h))
    .sort((a, b) => (a.tanggal + a.mulai).localeCompare(b.tanggal + b.mulai));
  // Warna biru diatur CSS dari centang kotaknya (:has(input:checked)), bukan dari class buatan JS
  $("examList").innerHTML = list.length ? list.map(s => {
    const on = pilihAwas.has(s.key), off = !on && bentrokAwas(s);
    return `<label class="exam-item ${off ? "off" : ""}" title="${off ? "Bentrok dengan sesi mengawas lain yang sudah dipilih" : ""}">
      <span class="exam-date"><small>${hariOf(s.tanggal).toUpperCase()}</small><b>${tglPendek(s.tanggal)}</b></span>
      <span class="exam-info"><b>${esc(s.jenis)} ${esc(s.nama)}</b><span>${s.mulai}–${s.selesai} WIB${off ? " · bentrok" : ""}</span></span>
      <input type="checkbox" data-awas="${esc(s.key)}" ${on ? "checked" : ""} ${off ? "disabled" : ""}></label>`;
  }).join("") : `<p class="empty">Tidak ada sesi ujian yang cocok. Ubah jenis ujian atau hari.</p>`;
  $("countLine").textContent = `${pilihAwas.size} sesi dipilih`;
}

async function simpan() {
  const btn = $("saveBtn");
  btn.disabled = true;
  try {
    await api("/dosen/atur/awas", { method: "PUT", body: { awas: [...pilihAwas] } });
    location.href = "atur.html";                // kembali ke halaman Kelas & Pengawas
  } catch (e) {
    if (e.status === 401 || e.status === 403) { location.href = LOGIN_URL; return; }
    showToast(e.message);                       // mis. "Sesi mengawas bentrok: ..." (409)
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

  if (!DATA.sesiUjian.length) {                // admin belum mengunggah jadwal ujian
    $("pickerBox").classList.add("hidden");
    $("belumAda").classList.remove("hidden");
    return;
  }

  pilihAwas = new Set(DATA.awas);
  $("fHari").insertAdjacentHTML("beforeend", HARI_KERJA.map(d => `<option>${d}</option>`).join(""));
  renderUjian();

  $("examList").addEventListener("change", e => {
    const k = e.target.dataset.awas; if (!k) return;
    e.target.checked ? pilihAwas.add(k) : pilihAwas.delete(k);
    renderUjian();
  });
  ["fJenis", "fHari"].forEach(id => $(id).addEventListener("change", renderUjian));   // filter otomatis, tanpa tombol
  $("saveBtn").addEventListener("click", simpan);
});