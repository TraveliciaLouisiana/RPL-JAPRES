/* Halaman "Kelas & Pengawas" (dosen), setelah dosen mengonfirmasi kelas.
   - Kelas yang diampu: tampil NON-AKTIF (terkunci); hanya admin yang bisa mengubahnya.
   - Jadwal mengawas: hanya sesi yang SUDAH dipilih yang tampil. Tombol Edit membuka halaman mengawas.html
     (daftar lengkap ujian untuk dipilih), supaya daftar ujian tidak terpampang langsung di sini.
   Dosen yang belum konfirmasi tidak sampai ke sini (dosen.js mengarahkan ke konfirmasi.html).
   Dimuat setelah /common/api.js dan dosen.js. */
const $ = id => document.getElementById(id);
const NAMA_HARI = ["Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"];
const NAMA_BULAN = ["Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"];
const dateOf = iso => new Date(iso + "T00:00:00");
const hariOf = iso => NAMA_HARI[dateOf(iso).getDay()];
const tglPendek = iso => `${dateOf(iso).getDate()} ${NAMA_BULAN[dateOf(iso).getMonth()]}`;

let DATA = null;                 // dari GET /api/dosen/atur

// kelas yang dikonfirmasi, dikelompokkan per mata kuliah: [[kelas A, kelas B], ...]
const kelasTerpilih = () => {
  const m = new Map();
  DATA.kelas.filter(k => k.dikonfirmasi).forEach(k => { if (!m.has(k.kode)) m.set(k.kode, []); m.get(k.kode).push(k); });
  return [...m.values()];
};

// Kelas yang sudah dikonfirmasi tampil NON-AKTIF (abu-abu, ikon gembok): tidak bisa diklik / diubah dosen.
function renderKelas() {
  $("kelasLocked").innerHTML = kelasTerpilih().map(g => `<div class="lock-field">
    <span class="lock-label">${esc(g[0].kode)} · ${g[0].sks} SKS</span>
    <div class="lock-box" aria-disabled="true">
      <span class="lock-ico"><i class="fa-solid fa-book"></i></span>
      <span class="lock-name">${esc(g[0].nama)}</span>
      <span class="lock-val">Kelas ${g.map(k => esc(k.kelas)).join(" &amp; ")}</span>
      <i class="fa-solid fa-lock lock-caret" title="Terkunci"></i>
    </div></div>`).join("");
}

// Hanya sesi yang sudah dipilih. Tiga keadaan: jadwal ujian belum ada / belum ada yang dipilih / sudah ada yang dipilih.
function renderAwas() {
  const dipilih = DATA.sesiUjian.filter(s => DATA.awas.includes(s.key))
    .sort((a, b) => (a.tanggal + a.mulai).localeCompare(b.tanggal + b.mulai));
  const edit = $("editAwasBtn");

  if (!DATA.sesiUjian.length) {                       // admin belum mengunggah jadwal ujian
    edit.classList.add("hidden");
    $("awasBox").innerHTML = `<div class="awas-empty"><i class="fa-regular fa-clock"></i>
      <p><b>Jadwal ujian belum tersedia.</b><br>Jadwal UTS / UAS akan muncul setelah diumumkan dan diunggah admin.</p></div>`;
  } else if (!dipilih.length) {                       // jadwal ada, tetapi dosen belum memilih
    edit.classList.add("hidden");
    $("awasBox").innerHTML = `<div class="awas-empty"><i class="fa-regular fa-calendar-check"></i>
      <p><b>Belum ada jadwal mengawas.</b><br>Pilih sesi ujian yang Anda awasi.</p>
      <a class="primary-btn" href="mengawas.html">Pilih jadwal mengawas</a></div>`;
  } else {                                            // tampilkan yang sudah dipilih saja
    edit.classList.remove("hidden");
    $("editAwasText").textContent = "Edit";
    $("awasBox").innerHTML = `<div class="awas-list">${dipilih.map(s => `<div class="awas-item">
      <span class="exam-date"><small>${hariOf(s.tanggal).toUpperCase()}</small><b>${tglPendek(s.tanggal)}</b></span>
      <span class="exam-info"><b>${esc(s.jenis)} ${esc(s.nama)}</b><span>${s.mulai}–${s.selesai} WIB</span></span></div>`).join("")}</div>`;
  }
}

function renderRingkasan() {
  const ks = DATA.kelas.filter(k => k.dikonfirmasi);
  // SKS dihitung per mata kuliah (kelas A & B dari mata kuliah yang sama tidak dihitung dua kali)
  const sks = [...new Map(ks.map(k => [k.kode, k.sks])).values()].reduce((t, x) => t + x, 0);
  const nAwas = DATA.sesiUjian.filter(s => DATA.awas.includes(s.key)).length;
  $("stats").innerHTML = [["Total beban", `${sks} SKS`, "wide"], ["Kelas diampu", `${ks.length} Kelas`, ""], ["Total mengawas", `${nAwas} Sesi`, ""]]
    .map(x => `<div class="stat ${x[2]}"><small>${x[0]}</small><b>${x[1]}</b></div>`).join("");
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
  if (!DATA.sudahKonfirmasi) { location.href = "konfirmasi.html"; return; }   // pengaman tambahan

  $("kelasHint").textContent = `Semester ${DATA.semester}: kelas berikut sudah dikonfirmasi dan tidak dapat diubah. Perubahan kelas hanya dapat dilakukan oleh admin.`;
  renderKelas(); renderAwas(); renderRingkasan();
});