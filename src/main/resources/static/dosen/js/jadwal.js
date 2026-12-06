/* =====================================================================
   dosen/js/jadwal.js  —  Halaman Dosen "Jadwal & Penjadwalan" (dashboard.html)

   Kalender memakai cara kerja yang sama dengan halaman Jadwal mahasiswa (mahasiswa/js/jadwal.js):
   sumbu waktu per 1 jam, kartu diposisikan sampai ke menit, kartu yang bertabrakan dibagi berdampingan.

   Isi kalender (per minggu, Senin–Jumat):
   - Jadwal Kelas     : jadwal mengajar Dosen sendiri
   - Slot Presentasi  : presentasi semua kelompok tugas besar ini ("Kel. N: 10.00 – 10.30")
   - Tidak Bisa       : arsiran biru = waktu bentrok untuk kelompok yang dipilih
                        (kuliah/ujian anggota, jadwal mengawas & mengajar Dosen, presentasi lain)
   - Waktu Kosong     : area putih yang bisa diklik untuk memilih jam mulai presentasi
   Server tetap memeriksa ulang bentrok saat "Tetapkan Jadwal Presentasi" (lihat AturanJadwal.java).
   ===================================================================== */

const FILTER = { class: true, presentation: true, free: true, busy: true };
const NAMA_HARI = ["Senin", "Selasa", "Rabu", "Kamis", "Jumat"];
const BULAN = ["Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"];

/* ----- Pengaturan kalender (sama dengan halaman mahasiswa) ----- */
const HOUR_PX = 72;
let START_H = 7, END_H = 18;
const MIN_CARD_PX = 30;
const COMPACT_PX = 56;
const SNAP_MIN = 15;          // klik di kalender dibulatkan ke kelipatan 15 menit

/* ----- Status halaman ----- */
let KEL = null;               // GET /api/dosen/kelompok?tb=...   (daftar kelompok + jadwal masing-masing)
let JD = null;                // GET /api/dosen/jadwal?...         (isi kalender satu minggu)
let selGroup = null;          // id kelompok yang sedang dijadwalkan
let weekRef = null;           // tanggal ISO di minggu yang ditampilkan
let pick = null;              // slot yang dipilih: { day: 0..4, start: menit }
let slotOpen = null;          // kelompok yang popup slot-nya sedang terbuka
let sibuk = false;            // cegah klik ganda saat menyimpan

/* ----- Fungsi bantu waktu & tanggal ----- */
const toMin = t => { const m = /(\d{1,2})[.:](\d{2})/.exec(t || ""); return m ? +m[1] * 60 + +m[2] : null; };
// "10:30–11:00" -> [630, 660] (sama dengan halaman Jadwal mahasiswa)
function parseRange(text) {
  const m = /(\d{1,2}[.:]\d{2})\s*[–\-]\s*(\d{1,2}[.:]\d{2})/.exec(text || "");
  return m ? [toMin(m[1]), toMin(m[2])] : null;
}

/* ----- Kegiatan tambahan pribadi ("New Schedule"), sama dengan halaman Jadwal mahasiswa -----
   Disimpan di browser per dosen (belum ada tabelnya), berulang tiap minggu pada hari yang dipilih.
   Hanya tampilan pribadi: tidak ikut dihitung sebagai waktu bentrok saat menetapkan presentasi. */
const extraKey = () => `jp_events:${DOSEN ? DOSEN.nid : ""}`;
const kegiatan = () => store.get(extraKey(), []);
const pad = n => String(n).padStart(2, "0");
const fmtMin = (min, sep = ":") => `${pad(Math.floor(min / 60))}${sep}${pad(min % 60)}`;
const isoDariDmy = s => { const m = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(s || ""); return m ? `${m[3]}-${m[2]}-${m[1]}` : null; };
const tglPanjang = iso => { const d = new Date(iso + "T00:00:00"); return `${d.getDate()} ${BULAN[d.getMonth()]} ${d.getFullYear()}`; };
const tglDmy = iso => iso.split("-").reverse().join("/");
const hariIni = () => { const d = new Date(); return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`; };
const geserHari = (iso, n) => { const d = new Date(iso + "T00:00:00"); d.setDate(d.getDate() + n); return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`; };

const groupById = id => KEL && KEL.kelompok.find(g => g.id === id);
const durasi = () => (JD ? JD.durasi : 0);
const dayIndex = iso => (JD ? JD.tanggal.indexOf(iso) : -1);

/* ----- Sumbu waktu ----- */
function buildTimeAxis() {
  const cal = document.getElementById("calendar");
  cal.style.setProperty("--hour", HOUR_PX + "px");
  cal.style.setProperty("--hours", END_H - START_H);
  const col = document.getElementById("timeCol");
  col.innerHTML = "";
  for (let h = START_H; h < END_H; h++) {
    const l = document.createElement("div");
    l.className = "time-label"; l.textContent = `${pad(h)}:00`;
    col.appendChild(l);
  }
}
const topPx = min => (min - START_H * 60) / 60 * HOUR_PX;

/* ----- Memuat data ----- */
async function muat() {
  const c = getCourse();
  if (!c) { KEL = null; JD = null; return; }
  KEL = await api("/dosen/kelompok?tb=" + encodeURIComponent(c.idTugasBesar) + "&kelas=" + encodeURIComponent(getKelas()));
  const groups = urutKelompok();
  if (!groupById(selGroup)) {
    // default: kelompok pertama yang belum punya jadwal, atau kelompok pertama
    selGroup = (groups.find(g => !g.jadwal) || groups[0] || {}).id || null;
  }
  if (!weekRef) {
    const g = groupById(selGroup);
    weekRef = (g && g.jadwal && isoDariDmy(g.jadwal.tanggal)) || hariIni();
  }
  await muatJadwal();
}

async function muatJadwal() {
  const c = getCourse();
  const q = new URLSearchParams({ tb: c.idTugasBesar, tanggal: weekRef });
  if (selGroup) q.set("kelompok", selGroup);
  JD = await api("/dosen/jadwal?" + q);
}

async function muatDanGambar(fn = muat) {
  try { await fn(); render(); }
  catch (e) {
    if (e.status === 401) { location.href = LOGIN_URL; return; }
    showLoadError(e.message);
  }
}

const urutKelompok = () => (KEL ? [...KEL.kelompok].sort((a, b) => Number(a.nomor) - Number(b.nomor)) : []);

/* ----- Menggambar halaman ----- */
function render() {
  if (!getCourse()) {
    showPageMessage(`<section class="panel"><p class="empty">Anda belum mengampu mata kuliah yang memiliki tugas besar.</p></section>`);
    return;
  }
  clearPageMessage();          // pulih dari pesan "gagal dimuat" sebelumnya (isi halaman tetap utuh, hanya disembunyikan)
  renderToolbar();
  renderCalendar();
  applyFilter();
}

function renderToolbar() {
  const groups = urutKelompok();
  const sel = document.getElementById("groupSelect");
  sel.innerHTML = groups.length
    ? groups.map(g => `<option value="${esc(g.id)}" ${g.id === selGroup ? "selected" : ""}>Kelompok ${esc(g.nomor)} (${g.anggota.length} Mahasiswa)${g.jadwal ? " ✓" : ""}</option>`).join("")
    : `<option>Belum ada kelompok</option>`;
  sel.disabled = !groups.length;

  // Dropdown durasi: kelipatan 5 menit (5–240), ditambah durasi saat ini bila bukan kelipatan 5.
  // Hanya bisa diubah selama belum ada jadwal presentasi di tugas besar ini (aturan sama dengan server).
  const durSel = document.getElementById("durationSelect"), terkunciDur = JD.jumlahPresentasi > 0;
  const pilihanDur = [...new Set([...Array(DURASI_MAKS / 5)].map((_, i) => (i + 1) * 5).concat(durasi()))].sort((a, b) => a - b);
  durSel.innerHTML = pilihanDur.map(m =>
    `<option value="${m}" ${m === durasi() ? "selected" : ""}>${m % 60 === 0 ? `${m / 60} jam` : m > 60 ? `${Math.floor(m / 60)} jam ${m % 60} menit` : `${m} menit`}</option>`).join("");
  durSel.disabled = terkunciDur;
  const hapusBtn = document.getElementById("hapusSemuaBtn");
  hapusBtn.disabled = !terkunciDur;               // tidak ada jadwal = tidak ada yang dihapus
  hapusBtn.title = terkunciDur ? `Hapus ${JD.jumlahPresentasi} jadwal presentasi semua kelompok` : "Belum ada jadwal presentasi";
  durSel.title = terkunciDur
    ? `Durasi tidak dapat diubah: sudah ada ${JD.jumlahPresentasi} jadwal presentasi. Hapus jadwal tersebut dulu.`
    : "Durasi presentasi, berlaku untuk semua kelompok";
  const senin = JD.tanggal[0], jumat = JD.tanggal[4];
  document.getElementById("weekText").textContent = `${tglPanjang(senin).replace(/ \d{4}$/, "")} – ${tglPanjang(jumat)}`;

  const g = groupById(selGroup);
  const picked = document.getElementById("pickedText"), btn = document.getElementById("setBtn");
  if (pick) {
    picked.textContent = `${NAMA_HARI[pick.day]}, ${fmtMin(pick.start)} – ${fmtMin(pick.start + durasi())}`;
  } else if (g && g.jadwal) {
    picked.textContent = `${g.jadwal.tanggal}, ${g.jadwal.mulai} – ${g.jadwal.selesai}`;
  } else {
    picked.textContent = "Belum dipilih";
  }
  btn.disabled = !pick || !g;

  const hint = document.getElementById("hintText");
  if (!g) hint.innerHTML = `Belum ada kelompok untuk mata kuliah ini. Buat kelompok di halaman <a href="kelompok.html">Informasi Kelompok</a>.`;
  else if (pick) hint.innerHTML = `Klik <b>Tetapkan Jadwal Presentasi</b> untuk menyimpan, atau klik jam lain untuk mengganti pilihan.`;
  else if (g.jadwal) hint.innerHTML = `Kelompok ${esc(g.nomor)} sudah dijadwalkan. Klik jam kosong di kalender untuk memindahkan jadwalnya.`;
  else hint.innerHTML = `Klik jam kosong (putih) di kalender untuk memilih jam mulai presentasi <b>Kelompok ${esc(g.nomor)}</b>. Arsiran biru = ada anggota atau Anda yang tidak bisa.`;
}

function renderCalendar() {
  // header tanggal
  JD.tanggal.forEach((iso, i) => {
    const small = document.querySelector(`.calendar-head[data-day="${i}"] small`);
    const d = new Date(iso + "T00:00:00");
    if (small) small.textContent = `${d.getDate()} ${BULAN[d.getMonth()]}`;
    document.querySelector(`.calendar-head[data-day="${i}"]`).classList.toggle("today", iso === hariIni());
  });

  // rentang jam: lebarkan bila ada jadwal di luar 07:00–18:00
  START_H = 7; END_H = 18;
  [...JD.kelasDosen, ...JD.presentasi, ...JD.sibuk].forEach(x => {
    START_H = Math.min(START_H, Math.floor(toMin(x.mulai) / 60));
    END_H = Math.min(24, Math.max(END_H, Math.ceil(toMin(x.selesai) / 60)));
  });
  buildTimeAxis();

  document.querySelectorAll(".day-col").forEach(c => c.innerHTML = "");
  const items = [];   // kartu yang ikut ditata berdampingan: { day, start, end, el }

  // 1) arsiran "tidak bisa" (digabung per hari supaya tidak bertumpuk)
  for (let i = 0; i < 5; i++) {
    const list = JD.sibuk.filter(s => s.tanggal === JD.tanggal[i])
      .map(s => ({ start: toMin(s.mulai), end: toMin(s.selesai) })).sort((a, b) => a.start - b.start);
    const merged = [];
    list.forEach(r => {
      const last = merged[merged.length - 1];
      if (last && r.start <= last.end) last.end = Math.max(last.end, r.end); else merged.push({ ...r });
    });
    const col = document.querySelector(`.day-col[data-day="${i}"]`);
    merged.forEach(r => {
      const b = document.createElement("div");
      b.className = "busy-block";
      b.style.top = topPx(r.start) + "px";
      b.style.height = (r.end - r.start) / 60 * HOUR_PX + "px";
      col.appendChild(b);
    });
  }

  // 2) jadwal mengajar Dosen
  // Warna + motif per mata kuliah, sama dengan halaman Jadwal mahasiswa (mahasiswa/js/jadwal.js susunWarna):
  // nama mata kuliah diurutkan abjad, lalu diberi .subject-color-N dan .pattern-N dari /mahasiswa/css/jadwal.css
  const urutMk = [...new Set(JD.kelasDosen.map(k => k.mataKuliah))].sort();
  JD.kelasDosen.forEach(k => {
    const day = dayIndex(k.tanggal); if (day < 0) return;
    const card = makeCard({ badge: "JADWAL KELAS", time: `${k.mulai}–${k.selesai}`, title: k.mataKuliah, sub: `Kelas ${k.kelas} · Ruang ${k.ruangan}` });
    const i = urutMk.indexOf(k.mataKuliah);
    card.classList.add("event", "class-event", "dosen-class", `subject-color-${i % 10}`, `pattern-${i % 4}`);
    card.addEventListener("click", e => {
      e.stopPropagation();
      dialog({ title: k.mataKuliah, ok: "Tutup", cancel: null,
        body: `<p><b>Jadwal mengajar Anda</b></p><p>${esc(k.hari)}, ${esc(tglPanjang(k.tanggal))}<br>${esc(k.mulai)}–${esc(k.selesai)} WIB · Ruang ${esc(k.ruangan)} · Kelas ${esc(k.kelas)}</p>` });
    });
    place(card, day, toMin(k.mulai), toMin(k.selesai), items);
  });

  // 2b) kegiatan tambahan pribadi ("New Schedule")
  kegiatan().forEach(ev => {
    const day = NAMA_HARI.indexOf(ev.day), range = parseRange(ev.time);
    if (day < 0 || !range || range[1] <= range[0]) return;
    const card = makeCard({ time: ev.time, title: ev.title, sub: ev.note });
    card.classList.add("event", "extra-event");
    Object.assign(card.dataset, { kind: "extra", title: ev.title, time: ev.time, day: ev.day, note: ev.note || "" });
    card.addEventListener("click", e => { e.stopPropagation(); showDetail(card); });
    place(card, day, range[0], range[1], items);
  });

  // 3) slot presentasi semua kelompok
  JD.presentasi.forEach(p => {
    const day = dayIndex(p.tanggal); if (day < 0) return;
    const pill = document.createElement("button");
    pill.type = "button";
    pill.className = "slot-pill" + (p.idKelompok === selGroup ? " mine" : "");
    pill.innerHTML = `<span>Kel. ${esc(p.nomor)}: ${esc(p.mulai.replace(":", "."))} – ${esc(p.selesai.replace(":", "."))}</span>`;
    pill.title = `Kelompok ${p.nomor} · Ruang ${p.ruangan}`;
    pill.addEventListener("click", e => { e.stopPropagation(); openSlot(p); });
    place(pill, day, toMin(p.mulai), toMin(p.selesai), items);
  });

  layout(items);

  // 4) slot yang sedang dipilih (belum disimpan)
  if (pick) {
    const g = groupById(selGroup);
    const b = document.createElement("div");
    b.className = "pick-block";
    b.style.top = topPx(pick.start) + 1 + "px";
    b.style.height = Math.max(durasi() / 60 * HOUR_PX, MIN_CARD_PX) - 2 + "px";
    b.innerHTML = `<span>Kelompok ${esc(g ? g.nomor : "")} · ${fmtMin(pick.start)}–${fmtMin(pick.start + durasi())}</span>`;
    document.querySelector(`.day-col[data-day="${pick.day}"]`).appendChild(b);
  }
}

// Kerangka isi kartu (sama dengan halaman mahasiswa). textContent = aman dari karakter HTML.
function makeCard({ time, title, place, sub, badge }) {
  const card = document.createElement("button");
  card.type = "button";
  const rows = [["ev-time", time], ["ev-title", title], ["ev-place", place], ["ev-sub", sub]];
  if (badge) rows.unshift(["ev-badge", badge]);
  rows.forEach(([cls, txt]) => {
    if (!txt) return;
    const d = document.createElement("div"); d.className = cls; d.textContent = txt; card.appendChild(d);
  });
  return card;
}

function place(el, day, start, end, items) {
  document.querySelector(`.day-col[data-day="${day}"]`).appendChild(el);
  items.push({ day, start, end, el });
}

// Tata letak berdampingan untuk kartu yang bertabrakan (algoritme yang sama dengan halaman mahasiswa)
function layout(items) {
  for (let day = 0; day < 5; day++) {
    const list = items.filter(e => e.day === day && !e.el.classList.contains("hidden")).sort((a, b) => a.start - b.start || b.end - a.end);
    const clusters = []; let cur = [], curEnd = -1;
    list.forEach(e => {
      if (cur.length && e.start >= curEnd) { clusters.push(cur); cur = []; curEnd = -1; }
      cur.push(e); curEnd = Math.max(curEnd, e.end);
    });
    if (cur.length) clusters.push(cur);
    clusters.forEach(cl => {
      const colEnds = [];
      cl.forEach(e => {
        let i = colEnds.findIndex(end => end <= e.start);
        if (i < 0) { i = colEnds.length; colEnds.push(0); }
        colEnds[i] = e.end; e.col = i;
      });
      cl.forEach(e => { e.cols = colEnds.length; });
    });
    list.forEach(e => {
      const h = Math.max((e.end - e.start) / 60 * HOUR_PX, MIN_CARD_PX);
      const w = 100 / e.cols;
      Object.assign(e.el.style, {
        top: `${topPx(e.start) + 1}px`, height: `${h - 2}px`,
        left: `calc(${w * e.col}% + 3px)`, width: `calc(${w}% - 6px)`
      });
      e.el.classList.toggle("compact", h < COMPACT_PX);
    });
  }
}

/* ----- Filter ----- */
function applyFilter() {
  const toggle = (sel, on) => document.querySelectorAll(sel).forEach(e => e.classList.toggle("hidden", !on));
  toggle(".dosen-class", FILTER.class);
  toggle(".slot-pill", FILTER.presentation);
  toggle(".busy-block", FILTER.busy);
  toggle(".extra-event", FILTER.extra);
  document.querySelectorAll(".day-col").forEach(c => c.classList.toggle("free", FILTER.free));
  document.querySelectorAll("#filters .filter-chip").forEach(l => l.classList.toggle("off", !l.querySelector("input").checked));
}

/* ----- Memilih slot dengan klik di kalender ----- */
function alasanBentrok(day, start) {
  const end = start + durasi(), tgl = JD.tanggal[day];
  return JD.sibuk.filter(s => s.tanggal === tgl && start < toMin(s.selesai) && toMin(s.mulai) < end)   // [mulai, selesai)
    .map(s => `${s.alasan} (${s.mulai}–${s.selesai})`);
}

function klikKalender(e) {
  const col = e.target.closest(".day-col");
  if (!col || e.target.closest(".event, .slot-pill")) return;
  const g = groupById(selGroup);
  if (!g) return;
  const day = Number(col.dataset.day);
  const y = e.clientY - col.getBoundingClientRect().top;
  const start = START_H * 60 + Math.floor(y / HOUR_PX * 60 / SNAP_MIN) * SNAP_MIN;
  if (start + durasi() > END_H * 60) return tolak("Slot tidak dapat dipilih", `Presentasi ${durasi()} menit yang dimulai ${fmtMin(start)} melewati batas kalender (${pad(END_H)}:00).`);

  const alasan = alasanBentrok(day, start);
  if (alasan.length) {
    return dialog({ title: `${NAMA_HARI[day]}, ${fmtMin(start)}–${fmtMin(start + durasi())} tidak bisa dipilih`, ok: "Mengerti", cancel: null,
      body: `<p>Slot ini bentrok dengan:</p><ul class="jd-reasons">${[...new Set(alasan)].map(a => `<li>${esc(a)}</li>`).join("")}</ul>` });
  }
  pick = { day, start };
  render();
}

/* ----- Tetapkan jadwal (simpan ke server) ----- */
const tolak = (title, msg) => dialog({ title, body: `<p>${esc(msg)}</p>`, ok: "Mengerti", cancel: null });

function tetapkan() {
  const g = groupById(selGroup);
  if (!pick || !g || sibuk) return;
  const tgl = JD.tanggal[pick.day], mulai = fmtMin(pick.start), selesai = fmtMin(pick.start + durasi());
  const lama = g.jadwal
    ? `<p class="hint warn">Kelompok ${esc(g.nomor)} sudah punya jadwal <b>${esc(g.jadwal.tanggal)}, ${esc(g.jadwal.mulai)}–${esc(g.jadwal.selesai)}</b>. Jadwal lama akan diganti.</p>` : "";
  dialog({
    title: `Tetapkan jadwal Kelompok ${g.nomor}?`,
    ok: g.jadwal ? "Ya, ganti jadwal" : "Tetapkan",
    body: `<p>${esc(NAMA_HARI[pick.day])}, ${esc(tglDmy(tgl))} · ${mulai}–${selesai} WIB (${durasi()} menit)</p>${lama}
      <div class="edit-form"><label>Ruangan (kode, maks. 10 karakter)
        <input id="roomInput" maxlength="10" placeholder="Contoh: 9018" value="${esc(g.jadwal ? g.jadwal.ruangan : "")}"></label></div>`,
    onOk: () => simpan(g, tgl, mulai, document.getElementById("roomInput").value.trim())
  });
  setTimeout(() => document.getElementById("roomInput")?.focus(), 30);
}

async function simpan(g, tgl, mulai, ruangan) {
  if (!ruangan) return tolak("Ruangan belum diisi", "Isi kode ruangan presentasi, lalu klik Tetapkan lagi.");
  if (ruangan.length > 10) return tolak("Kode ruangan terlalu panjang", "Kode ruangan maksimal 10 karakter.");
  sibuk = true;
  try {
    await api(`/dosen/kelompok/${encodeURIComponent(g.id)}/presentasi`, { method: "PUT", body: { tanggal: tgl, mulai, ruangan } });
    pick = null;
    await muat(); render();
    showToast(`Jadwal Kelompok ${g.nomor} ditetapkan`);
  } catch (e) {
    // ditolak server (mis. bentrok dengan jadwal yang baru ditambahkan): muat ulang lalu tampilkan alasannya
    try { await muat(); render(); } catch { }
    tolak("Jadwal tidak dapat ditetapkan", e.message);
  } finally { sibuk = false; }
}

/* ----- Ubah durasi presentasi lewat dropdown (sama untuk semua kelompok) -----
   Hanya selama belum ada jadwal presentasi; server memeriksa ulang (AturanJadwal.cekDurasi). */
const DURASI_MIN = 1, DURASI_MAKS = 240;

async function simpanDurasi(teks) {
  const menit = Number(teks);
  if (!JD || sibuk || menit === durasi()) return;
  if (!Number.isInteger(menit) || menit < DURASI_MIN || menit > DURASI_MAKS) {
    render();                                         // kembalikan dropdown ke nilai yang tersimpan
    return tolak("Durasi tidak valid", `Durasi harus antara ${DURASI_MIN} dan ${DURASI_MAKS} menit.`);
  }
  sibuk = true;
  try {
    await api(`/dosen/tugas-besar/${encodeURIComponent(getCourse().idTugasBesar)}/durasi`, { method: "PUT", body: { durasi: menit } });
    pick = null;                                        // slot yang sudah dipilih memakai durasi lama
    await muat(); render();
    showToast(`Durasi presentasi diubah menjadi ${menit} menit`);
  } catch (e) {
    try { await muat(); render(); } catch { }
    tolak("Durasi tidak dapat diubah", e.message);
  } finally { sibuk = false; }
}

/* ----- Hapus semua jadwal presentasi (semua kelompok, semua kelas) ----- */
async function hapusSemua() {
  const c = getCourse();
  if (!c || !JD || sibuk || !JD.jumlahPresentasi) return;
  // Halaman ini hanya memuat kelompok kelas yang dipilih, jadi daftar untuk peringatan diambil untuk semua kelas
  let daftar = [];
  try {
    const semua = await api("/dosen/kelompok?tb=" + encodeURIComponent(c.idTugasBesar));
    daftar = semua.kelompok.filter(k => k.jadwal).sort((a, b) => Number(a.nomor) - Number(b.nomor));
  } catch (e) { return tolak("Daftar jadwal gagal dimuat", e.message); }
  if (!daftar.length) { await muatDanGambar(); return; }

  const terkunci = KEL && KEL.dikunci;
  dialog({
    title: `Hapus semua jadwal presentasi ${c.singkatan}?`, ok: `Ya, hapus ${daftar.length} jadwal`, danger: true,
    body: `<p><b>${daftar.length} jadwal presentasi</b> dari semua kelompok (semua kelas) akan dihapus permanen dan tidak dapat dikembalikan:</p>
      <ul class="jd-reasons">${daftar.map(k => `<li>Kelompok ${esc(k.nomor)}: ${esc(k.jadwal.tanggal)}, ${esc(k.jadwal.mulai)}–${esc(k.jadwal.selesai)} · R. ${esc(k.jadwal.ruangan)}</li>`).join("")}</ul>
      <p class="hint warn">Semua kelompok perlu dijadwalkan ulang.${terkunci ? " Kelompok sedang dikunci, jadi mahasiswa akan langsung melihat bahwa jadwalnya belum ditetapkan." : ""}</p>`,
    onOk: async () => {
      sibuk = true;
      try {
        const res = await api(`/dosen/tugas-besar/${encodeURIComponent(c.idTugasBesar)}/presentasi`, { method: "DELETE" });
        pick = null;
        await muat(); render();
        showToast(`${res.dihapus} jadwal presentasi dihapus`);
      } catch (e) {
        try { await muat(); render(); } catch { }
        tolak("Jadwal tidak dapat dihapus", e.message);
      } finally { sibuk = false; }
    }
  });
}

/* ----- Popup slot: Edit Slot / Remove Slot ----- */
function openSlot(p) {
  slotOpen = p;
  const g = groupById(p.idKelompok);
  const c = getCourse();
  document.getElementById("slotTime").textContent = `${p.mulai}–${p.selesai}`;
  document.getElementById("slotTitle").textContent = `${c.singkatan} Presentasi Kelompok ${p.nomor}`;
  document.getElementById("slotBody").innerHTML =
    `<p>Tanggal: ${esc(p.hari)}, ${esc(tglPanjang(p.tanggal))}</p><p>Tempat: Ruang ${esc(p.ruangan)}</p>` +
    (g ? `<p>Anggota: ${g.anggota.length ? g.anggota.map(a => esc(a.nama)).join(", ") : "belum ada"}</p>` : "");
  openModal("slotModal");
}

async function editSlot() {
  const p = slotOpen; closeModal("slotModal"); if (!p) return;
  selGroup = p.idKelompok; pick = null;
  await muatDanGambar(muatJadwal);
  showToast(`Pilih jam baru untuk Kelompok ${p.nomor}`);
}

function removeSlot() {
  const p = slotOpen; closeModal("slotModal"); if (!p) return;
  dialog({
    title: `Hapus jadwal Kelompok ${p.nomor}?`, ok: "Ya, hapus", danger: true,
    body: `<p>Jadwal ${esc(p.hari)}, ${esc(tglDmy(p.tanggal))} · ${esc(p.mulai)}–${esc(p.selesai)} di Ruang ${esc(p.ruangan)} akan dihapus. Kelompok ini perlu dijadwalkan ulang.</p>`,
    onOk: async () => {
      try {
        await api(`/dosen/kelompok/${encodeURIComponent(p.idKelompok)}/presentasi`, { method: "DELETE" });
        if (p.idKelompok === selGroup) pick = null;
        await muat(); render();
        showToast(`Jadwal Kelompok ${p.nomor} dihapus`);
      } catch (e) {
        try { await muat(); render(); } catch { }
        tolak("Jadwal tidak dapat dihapus", e.message);
      }
    }
  });
}

/* ----- Detail kartu kegiatan + form "New Schedule" (sama dengan halaman Jadwal mahasiswa) ----- */
function showDetail(card) {
  const d = card.dataset;
  document.getElementById("modalTitle").textContent = d.title || "Detail Jadwal";
  const rows = [["Hari", d.day], ["Tanggal", d.date], ["Waktu", d.time], ["Tempat", d.place || "Sesuai jadwal perkuliahan"], ["Keterangan", d.note]]
    .filter(([, value]) => value)
    .map(([label, value]) => `<p><strong>${label}:</strong> ${esc(value)}</p>`).join("");
  document.getElementById("modalBody").innerHTML = rows;
  openModal("scheduleModal");
}

function setupNewScheduleForm() {
  document.getElementById("newScheduleBtn").addEventListener("click", () => openModal("newScheduleModal"));
  document.getElementById("scheduleForm").addEventListener("submit", e => {
    e.preventDefault();
    const f = Object.fromEntries(new FormData(e.target));
    const ev = { title: f.title.trim(), day: f.day, time: f.time.trim(), note: f.note.trim() };
    const range = parseRange(ev.time);
    if (!range || range[1] <= range[0]) return showToast("Waktu tidak valid. Contoh: 10:30–11:00 (jam selesai harus setelah jam mulai)");

    store.set(extraKey(), [...kegiatan(), ev]);
    FILTER.extra = true;                                    // kegiatan baru langsung terlihat
    document.querySelector('[data-filter="extra"]').checked = true;
    if (JD) render();
    closeModal("newScheduleModal"); e.target.reset();
    showToast("Kegiatan ditambahkan ke kalender");
  });
}

/* ----- Pasang event ----- */
document.addEventListener("DOMContentLoaded", async () => {
  buildTimeAxis();
  document.querySelectorAll("#filters input").forEach(i => i.addEventListener("change", () => { FILTER[i.dataset.filter] = i.checked; applyFilter(); }));
  document.querySelector(".cal-body").addEventListener("click", klikKalender);
  document.getElementById("setBtn").addEventListener("click", tetapkan);
  document.getElementById("slotInput").addEventListener("change", e => pilihDariInput(e.target.value));
  setupNewScheduleForm();
  document.getElementById("durationSelect").addEventListener("change", e => simpanDurasi(e.target.value));
  document.getElementById("hapusSemuaBtn").addEventListener("click", hapusSemua);
  document.getElementById("editSlot").addEventListener("click", editSlot);
  document.getElementById("removeSlot").addEventListener("click", removeSlot);
  document.getElementById("groupSelect").addEventListener("change", e => { selGroup = e.target.value; pick = null; muatDanGambar(muatJadwal); });
  document.getElementById("prevWeek").addEventListener("click", () => { weekRef = geserHari(JD.tanggal[0], -7); pick = null; muatDanGambar(muatJadwal); });
  document.getElementById("nextWeek").addEventListener("click", () => { weekRef = geserHari(JD.tanggal[0], 7); pick = null; muatDanGambar(muatJadwal); });

  if (!(await appReady)) return;
  document.addEventListener("japres:change", () => { selGroup = null; weekRef = null; pick = null; muatDanGambar(); });
  muatDanGambar();
});