/* =====================================================================
   dosen/js/jadwal.js  —  Halaman Dosen "Jadwal & Penjadwalan" (dashboard.html)

   Kalender memakai cara kerja yang sama dengan halaman Jadwal mahasiswa (mahasiswa/js/jadwal.js):
   sumbu waktu per 1 jam, kartu diposisikan sampai ke menit, kartu yang bertabrakan dibagi berdampingan.

   Isi kalender (per minggu, Senin–Jumat):
   - Jadwal Kelas     : jadwal mengajar Dosen sendiri
   - Slot Presentasi  : presentasi semua kelompok tugas besar ini ("Kel. N: 10.00 – 10.30")
   - Tidak Bisa       : arsiran biru = waktu bentrok untuk kelompok yang dipilih
                        (kuliah/ujian anggota, jadwal mengawas & mengajar Dosen, presentasi lain)
   - Area putih di kalender bisa diklik untuk memilih jam mulai presentasi
   Server tetap memeriksa ulang bentrok saat "Tetapkan Jadwal Presentasi" (lihat AturanJadwal.java).
   ===================================================================== */

const FILTER = { class: true, presentation: true, busy: true, extra: true };
const NAMA_HARI = ["Senin", "Selasa", "Rabu", "Kamis", "Jumat"];
const BULAN = ["Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"];
const BULAN_PENDEK = ["Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"];   // label minggu di toolbar

/* ----- Pengaturan kalender (sama dengan halaman mahasiswa) ----- */
const HOUR_PX = 72;
let START_H = 7, END_H = 18;
const MIN_CARD_PX = 30;
const COMPACT_PX = 56;
const SNAP_MIN = 1;          // klik di kalender dibulatkan ke kelipatan 1 menit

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
    ? groups.map(g => `<option value="${esc(g.id)}" ${g.id === selGroup ? "selected" : ""}>Kelompok ${esc(g.nomor)}${g.jadwal ? " ✓" : ""}</option>`).join("")
    : `<option>Belum ada kelompok</option>`;
  sel.disabled = !groups.length;

  document.getElementById("durationText").textContent = `${durasi()} menit`;
  const senin = JD.tanggal[0], jumat = JD.tanggal[4];
  // Label minggu dengan bulan 3 huruf, mis. "30 Nov – 4 Des 2026" (lebar kotaknya tetap, lihat jadwal.css)
  const pendek = iso => { const d = new Date(iso + "T00:00:00"); return `${d.getDate()} ${BULAN_PENDEK[d.getMonth()]}`; };
  // tahun di <span> supaya bisa disembunyikan saat toolbar sempit (tanggal lengkap tetap ada di judul kalender)
  document.getElementById("weekText").innerHTML = `${pendek(senin)} – ${pendek(jumat)}<span class="jd-year"> ${jumat.slice(0, 4)}</span>`;

  // Tombol hapus semua: hanya aktif bila tugas besar ini (semua kelas) sudah punya jadwal presentasi
  const hapusBtn = document.getElementById("hapusSemuaBtn");
  hapusBtn.disabled = !JD.jumlahPresentasi;
  hapusBtn.title = JD.jumlahPresentasi ? `Hapus ${JD.jumlahPresentasi} jadwal presentasi semua kelompok` : "Belum ada jadwal presentasi";

  // Input tanggal & jam mulai: menampilkan slot yang dipilih (dari klik kalender atau diketik),
  // atau jadwal kelompok yang sudah ada bila belum memilih slot baru
  const g = groupById(selGroup);
  const slot = document.getElementById("slotInput");
  const btn = document.getElementById("setBtn");
  if (pick) {
    slot.value = `${JD.tanggal[pick.day]}T${fmtMin(pick.start)}`;
    slot.title = `${NAMA_HARI[pick.day]}, ${fmtMin(pick.start)} – ${fmtMin(pick.start + durasi())} (belum disimpan)`;
  } else if (g && g.jadwal) {
    slot.value = `${isoDariDmy(g.jadwal.tanggal)}T${g.jadwal.mulai}`;
    slot.title = `Jadwal saat ini: ${g.jadwal.tanggal}, ${g.jadwal.mulai} – ${g.jadwal.selesai}`;
  } else {
    slot.value = "";
    slot.title = "Pilih tanggal dan jam mulai, atau klik jam kosong di kalender";
  }
  slot.disabled = !g;
  tandaiSlotKosong();

  // Ubah teks tombol sesuai kondisi kelompok
  // (ikon tetap ada; teks di <span> supaya bisa disembunyikan saat toolbar sempit)
  const label = g && g.jadwal ? "Ubah" : "Tetapkan";
  btn.innerHTML = `<i class="fa-regular fa-calendar-check"></i><span>${label}</span>`;
  btn.title = label + " jadwal presentasi";
  btn.setAttribute("aria-label", btn.title);

  // Tombol hanya aktif jika dosen sudah memilih waktu
  btn.disabled = !pick || !g;
  // (teks petunjuk di bawah filter sekarang statis, lihat #hintText di dashboard.html)
}

/* Input tanggal & jam kosong -> tampilkan "Belum terpilih" (lihat .jd-when-box di jadwal.css) */
function tandaiSlotKosong() {
  const slot = document.getElementById("slotInput");
  document.getElementById("slotBox").classList.toggle("kosong", !slot.value);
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
  const rentangKegiatan = kegiatan().map(ev => parseRange(ev.time)).filter(r => r && r[1] > r[0])
    .map(r => ({ mulai: fmtMin(r[0]), selesai: fmtMin(r[1]) }));
  [...JD.kelasDosen, ...JD.presentasi, ...JD.sibuk, ...rentangKegiatan].forEach(x => {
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
  JD.kelasDosen.forEach(k => {
    const day = dayIndex(k.tanggal); if (day < 0) return;
    const card = makeCard({ badge: "JADWAL KELAS", time: `${k.mulai}–${k.selesai}`, title: k.mataKuliah, sub: `Kelas ${k.kelas} · Ruang ${k.ruangan}` });
    card.classList.add("event", "class-event", "dosen-class");
    // kartu tidak punya aksi klik sendiri: klik di atasnya diteruskan ke kolom hari, jadi jam kuliah juga bisa dipilih
    card.title = `${k.mataKuliah} · Kelas ${k.kelas} · Ruang ${k.ruangan} · ${k.mulai}–${k.selesai}`;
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
}

/* ----- Memilih slot dengan klik di kalender ----- */
function alasanBentrok(day, start) {
  const end = start + durasi(), tgl = JD.tanggal[day];
  return JD.sibuk.filter(s => s.tanggal === tgl && start < toMin(s.selesai) && toMin(s.mulai) < end)   // [mulai, selesai)
    .map(s => `${s.alasan} (${s.mulai}–${s.selesai})`);
}

// Cara 1: klik jam kosong di kalender
function klikKalender(e) {
  const col = e.target.closest(".day-col");
  if (!col || e.target.closest(".slot-pill, .extra-event")) return;
  if (!groupById(selGroup)) return;
  const y = e.clientY - col.getBoundingClientRect().top;
  pilihSlot(Number(col.dataset.day), START_H * 60 + Math.floor(y / HOUR_PX * 60 / SNAP_MIN) * SNAP_MIN);
}

// Cara 2: ketik tanggal & jam mulai yang tepat di toolbar ("2026-12-09T10:15")
async function pilihDariInput(nilai) {
  const m = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})/.exec(nilai || "");
  if (!m) { pick = null; render(); return; }            // input dikosongkan = batal memilih
  const [, iso, jam] = m;
  const hari = new Date(iso + "T00:00:00").getDay();
  if (hari === 0 || hari === 6) {
    render();                                           // kembalikan isi input
    return tolak("Tanggal tidak dapat dipilih", "Presentasi hanya dapat dijadwalkan pada hari Senin–Jumat.");
  }
  if (!JD.tanggal.includes(iso)) {                      // tanggal di minggu lain: kalender pindah ke minggu itu
    weekRef = iso; pick = null;
    try { await muatJadwal(); } catch (e) { return showLoadError(e.message); }
  }
  pilihSlot(JD.tanggal.indexOf(iso), toMin(jam));
}

// Pemeriksaan bersama untuk kedua cara: batas jam kalender, lalu bentrok
function pilihSlot(day, start) {
  const tolakSlot = (judul, isi) => { render(); return dialog({ title: judul, body: isi, ok: "Mengerti", cancel: null }); };
  if (start < START_H * 60 || start + durasi() > END_H * 60) {
    return tolakSlot("Slot tidak dapat dipilih",
      `<p>Presentasi ${durasi()} menit yang dimulai ${fmtMin(start)} berada di luar jam kalender (${pad(START_H)}:00–${pad(END_H)}:00).</p>`);
  }
  const alasan = alasanBentrok(day, start);
  if (alasan.length) {
    return tolakSlot(`${NAMA_HARI[day]}, ${fmtMin(start)}–${fmtMin(start + durasi())} tidak bisa dipilih`,
      `<p>Slot ini bentrok dengan:</p><ul class="jd-reasons">${[...new Set(alasan)].map(a => `<li>${esc(a)}</li>`).join("")}</ul>`);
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
    title: g.jadwal
      ? `Ubah jadwal Kelompok ${g.nomor}?`
      : `Tetapkan jadwal Kelompok ${g.nomor}?`,

    ok: g.jadwal ? "Ya, ubah jadwal" : "Tetapkan",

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
    
    if (g.jadwal) {
      showToast(`Jadwal Kelompok ${g.nomor} berhasil diperbarui`);
    } else {
      showToast(`Jadwal Kelompok ${g.nomor} berhasil ditetapkan`);
    }

  } catch (e) {
    // ditolak server (mis. bentrok dengan jadwal yang baru ditambahkan): muat ulang lalu tampilkan alasannya
    try { await muat(); render(); } catch { }
    tolak("Jadwal tidak dapat ditetapkan", e.message);
  } finally { sibuk = false; }
}

/* ----- Atur durasi presentasi (berlaku untuk SEMUA kelompok mata kuliah ini) ----- */
function ubahDurasi() {
  const c = getCourse();
  if (!c || !JD) return;
  dialog({
    title: "Atur durasi presentasi",
    ok: "Simpan",
    body: `<p>Durasi ini berlaku untuk <b>semua kelompok</b> ${esc(c.singkatan)}.</p>
      <div class="edit-form"><label>Durasi (menit, kelipatan 5, antara 10 dan 120)
        <input id="durInput" type="number" min="10" max="120" step="5" value="${durasi()}"></label></div>
      <p class="hint">Jadwal yang sudah ditetapkan harus dihapus dulu (Remove Slot) sebelum durasi diubah.</p>`,
    onOk: () => simpanDurasi(c, Number(document.getElementById("durInput").value))
  });
  setTimeout(() => document.getElementById("durInput")?.select(), 30);
}

async function simpanDurasi(c, menit) {
  if (!Number.isInteger(menit) || menit < 10 || menit > 120 || menit % 5 !== 0)
    return tolak("Durasi tidak valid", "Isi durasi antara 10 dan 120 menit, dalam kelipatan 5.");
  if (menit === durasi()) return;
  try {
    await api(`/dosen/tugas-besar/${encodeURIComponent(c.idTugasBesar)}/durasi`, { method: "PUT", body: { menit } });
    pick = null;                       // slot yang sempat dipilih dihitung dari durasi lama
    await muat(); render();
    showToast(`Durasi presentasi diubah menjadi ${menit} menit`);
  } catch (e) {
    if (e.status === 401) { location.href = LOGIN_URL; return; }
    tolak("Durasi tidak dapat diubah", e.message);
  }
}

  /* ----- Popup slot: Edit Slot / Remove Slot ----- */
  function openSlot(p) {
    slotOpen = p;

    const g = groupById(p.idKelompok);
    const c = getCourse();

    document.getElementById("slotTime").textContent =
      `${p.mulai} - ${p.selesai}`;

    document.getElementById("slotTitle").textContent =
      `${c.singkatan} - Presentasi Kelompok ${p.nomor}`;

    document.getElementById("slotBody").innerHTML = `
      <div class="slot-detail-row">
        <div>
          <small>Tanggal</small>
          <p>${esc(p.hari)}, ${esc(tglPanjang(p.tanggal))}</p>
        </div>
      </div>

      <div class="slot-detail-row">
        <div>
          <small>Tempat</small>
          <p>Ruang ${esc(p.ruangan)}</p>
        </div>
      </div>

      <div class="slot-detail-row">
        <div>
          <small>Anggota Kelompok</small>
          <p>${g && g.anggota.length
            ? g.anggota.map(a => esc(a.nama)).join(", ")
            : "Belum ada anggota"}</p>
        </div>
      </div>
    `;

    openModal("slotModal");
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

/* ----- Detail kartu kegiatan + form "New Schedule" (sama dengan halaman Jadwal mahasiswa) ----- */
function showDetail(card) {
  const d = card.dataset;
  document.getElementById("modalTitle").textContent = d.title || "Detail Jadwal";
  const rows = [["Hari", d.day], ["Waktu", d.time], ["Keterangan", d.note]]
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
  document.getElementById("durationBtn").addEventListener("click", ubahDurasi);
  document.getElementById("slotInput").addEventListener("change", e => pilihDariInput(e.target.value));
  document.getElementById("slotInput").addEventListener("input", tandaiSlotKosong);
  document.getElementById("hapusSemuaBtn").addEventListener("click", hapusSemua);
  setupNewScheduleForm();

  document.getElementById("removeSlot").addEventListener("click", removeSlot);
  document.getElementById("groupSelect").addEventListener("change", e => { selGroup = e.target.value; pick = null; muatDanGambar(muatJadwal); });
  document.getElementById("prevWeek").addEventListener("click", () => { weekRef = geserHari(JD.tanggal[0], -7); pick = null; muatDanGambar(muatJadwal); });
  document.getElementById("nextWeek").addEventListener("click", () => { weekRef = geserHari(JD.tanggal[0], 7); pick = null; muatDanGambar(muatJadwal); });

  if (!(await appReady)) return;
  document.addEventListener("japres:change", () => { selGroup = null; weekRef = null; pick = null; muatDanGambar(); });
  muatDanGambar();
});