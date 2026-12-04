const DAYS = ["Senin", "Selasa", "Rabu", "Kamis", "Jumat"];
const BULAN_PANJANG = ["Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"];

const HOUR_PX = 72;          // tinggi 1 jam dalam piksel
const MIN_CARD_PX = 34;      // tinggi minimal kartu (presentasi 20 menit tetap terbaca & bisa diklik)
const COMPACT_PX = 56;       // kartu yang lebih pendek dari ini ditampilkan 1 baris saja
const PALETTE_COUNT = 10;    // jumlah warna di jadwal.css (.subject-color-0 ... 9)
const PATTERN_COUNT = 4;     // jumlah motif di jadwal.css (.pattern-0 ... 3)

let START_H = 7;             // jam awal kalender; melebar otomatis bila ada jadwal di luar rentang
let END_H = 18;              // jam akhir kalender

const FILTER = { class: true, presentation: true, extra: true, free: true };   // jenis jadwal yang sedang ditampilkan
const EVENTS = [];           // semua kartu di kalender: { kind, day, start, end, el }
const WARNA = {};            // nama mata kuliah -> "subject-color-N pattern-M"

const byId = id => document.getElementById(id);

/* ===== 2. FUNGSI BANTU WAKTU ===== */
// "14:50" atau "14.50" -> 890 (menit sejak 00:00). Format salah -> null.
const toMin = t => { const m = /(\d{1,2})[.:](\d{2})/.exec(t || ""); return m ? +m[1] * 60 + +m[2] : null; };
const pad = n => String(n).padStart(2, "0");

// "10:30–11:00" -> [630, 660]. Format salah -> null.
function parseRange(text) {
  const m = /(\d{1,2}[.:]\d{2})\s*[–\-]\s*(\d{1,2}[.:]\d{2})/.exec(text || "");
  return m ? [toMin(m[1]), toMin(m[2])] : null;
}

/* ===== 3. SUMBU WAKTU (kolom jam di kiri) ===== */
function buildTimeAxis() {
  const cal = byId("calendar");
  cal.style.setProperty("--hour", HOUR_PX + "px");           // dipakai jadwal.css
  cal.style.setProperty("--hours", END_H - START_H);
  const col = byId("timeCol");
  col.innerHTML = "";
  for (let h = START_H; h < END_H; h++) {
    const label = document.createElement("div");
    label.className = "time-label";
    label.textContent = `${pad(h)}.00`;
    col.appendChild(label);
  }
}

// Melebarkan kalender bila ada jadwal di luar rentang awal, supaya tidak ada jadwal yang hilang.
function ensureRange(startMin, endMin) {
  const s = Math.min(START_H, Math.floor(startMin / 60));
  const e = Math.max(END_H, Math.ceil(endMin / 60));
  if (s === START_H && e === END_H) return;
  START_H = s; END_H = Math.min(e, 24);
  buildTimeAxis();
}

/* ===== 4. WARNA PER MATA KULIAH ===== */
// Nama diurutkan abjad lalu diberi warna + motif berurutan: kombinasinya berbeda untuk tiap mata kuliah
// (sampai 20), dan mata kuliah yang sama selalu mendapat warna yang sama.
function susunWarna(daftarJadwal) {
  [...new Set(daftarJadwal.map(j => j.mataKuliah))].sort().forEach((nama, i) => {
    WARNA[nama] = `subject-color-${i % PALETTE_COUNT} pattern-${i % PATTERN_COUNT}`;
  });
}
const warnaMataKuliah = nama => WARNA[nama] || "subject-color-0 pattern-0";

/* ===== 5. MEMBUAT KARTU & MENARUHNYA DI KALENDER ===== */
// Isi kartu: lencana (opsional), jam, judul, tempat, keterangan. Memakai textContent agar aman dari karakter HTML.
function makeCard({ badge, time, title, place, sub }) {
  const card = document.createElement("button");
  card.type = "button";
  [["ev-badge", badge], ["ev-time", time], ["ev-title", title], ["ev-place", place], ["ev-sub", sub]].forEach(([cls, text]) => {
    if (!text) return;
    const row = document.createElement("div");
    row.className = cls;
    row.textContent = text;
    card.appendChild(row);
  });
  return card;
}

// Menaruh kartu di kolom hari. Mengembalikan false bila hari/jam tidak valid.
function addEvent(kind, day, startMin, endMin, card) {
  const col = document.querySelector(`.day-col[data-day="${day}"]`);
  if (!col || startMin === null || endMin === null || endMin <= startMin) return false;
  ensureRange(startMin, endMin);
  card.classList.add("event", `${kind}-event`);
  card.addEventListener("click", () => showDetail(card));
  col.appendChild(card);
  EVENTS.push({ kind, day, start: startMin, end: endMin, el: card });
  return true;
}

// Jadwal kuliah dari database (jadwal_kuliah untuk kelas-kelas di FRS mahasiswa).
function addClass(j) {
  const time = `${j.mulai}–${j.selesai}`;
  const card = makeCard({ time, title: j.mataKuliah, place: `Ruang ${j.ruangan}`, sub: `Kelas ${j.kelas} · ${j.dosen}` });
  card.classList.add("class-event", ...warnaMataKuliah(j.mataKuliah).split(" "));
  Object.assign(card.dataset, { kind: "class", title: j.mataKuliah, time, day: j.hari, place: `Ruang ${j.ruangan}`, note: `Kelas ${j.kelas} · Dosen: ${j.dosen}` });
  return addEvent("class", j.hari, toMin(j.mulai), toMin(j.selesai), card);
}

// Kegiatan tambahan pribadi (disimpan di browser). ev = { title, day, time: "10:30–11:00", note }
function addExtra(ev) {
  const range = parseRange(ev.time);
  if (!range) return false;
  const card = makeCard({ time: ev.time, title: ev.title, sub: ev.note });
  Object.assign(card.dataset, { kind: "extra", title: ev.title, time: ev.time, day: ev.day, note: ev.note || "" });
  return addEvent("extra", ev.day, range[0], range[1], card);
}

/* ===== 6. TATA LETAK: posisi dari jam + pembagian kolom bila bertabrakan ===== */
// Mengelompokkan kartu yang saling tumpang tindih (list harus sudah urut jam mulai).
function clusterOverlaps(list) {
  const clusters = [];
  let current = [], currentEnd = -1;
  list.forEach(e => {
    if (current.length && e.start >= currentEnd) { clusters.push(current); current = []; currentEnd = -1; }
    current.push(e);
    currentEnd = Math.max(currentEnd, e.end);
  });
  if (current.length) clusters.push(current);
  return clusters;
}

// Memberi nomor kolom: tiap kartu menempati kolom pertama yang sudah kosong.
function assignColumns(cluster) {
  const colEnds = [];
  cluster.forEach(e => {
    let i = colEnds.findIndex(end => end <= e.start);
    if (i < 0) { i = colEnds.length; colEnds.push(0); }
    colEnds[i] = e.end;
    e.col = i;
  });
  cluster.forEach(e => { e.cols = colEnds.length; });
}

// Menerapkan posisi & ukuran ke CSS.
function placeCard(e) {
  const top = (e.start - START_H * 60) / 60 * HOUR_PX;
  const height = Math.max((e.end - e.start) / 60 * HOUR_PX, MIN_CARD_PX);
  const width = 100 / e.cols;
  Object.assign(e.el.style, {
    top: `${top + 1}px`, height: `${height - 2}px`,
    left: `calc(${width * e.col}% + 2px)`, width: `calc(${width}% - 4px)`
  });
  e.el.classList.toggle("compact", height < COMPACT_PX);
}

function layoutAll() {
  DAYS.forEach(day => {
    const visible = EVENTS.filter(e => e.day === day && FILTER[e.kind])      // hanya kartu yang lolos filter
      .sort((a, b) => a.start - b.start || b.end - a.end);
    clusterOverlaps(visible).forEach(assignColumns);
    visible.forEach(placeCard);
  });
}

/* ===== 7. HEADER TANGGAL & POPUP DETAIL ===== */
// Mengisi tanggal header (Senin-Jumat) untuk pekan yang memuat tanggal acuan "2026-12-16" (tanpa acuan = pekan ini).
function setWeekHeaders(iso) {
  const ref = iso ? new Date(iso + "T00:00:00") : new Date();
  const monday = new Date(ref);
  monday.setDate(ref.getDate() - ((ref.getDay() + 6) % 7));
  DAYS.forEach((day, i) => {
    const date = new Date(monday);
    date.setDate(monday.getDate() + i);
    const small = document.querySelector(`.calendar-head[data-day="${day}"] small:not(.head-note)`);
    if (small) small.textContent = `${date.getDate()} ${BULAN_PANJANG[date.getMonth()]}`;
  });
}

function showDetail(card) {
  const d = card.dataset;
  byId("modalTitle").textContent = d.title || "Detail Jadwal";
  const rows = [["Hari", d.day], ["Tanggal", d.date], ["Waktu", d.time], ["Tempat", d.place || "Sesuai jadwal perkuliahan"], ["Keterangan", d.note]]
    .filter(([, value]) => value)
    .map(([label, value]) => `<p><strong>${label}:</strong> ${esc(value)}</p>`).join("");
  const note = d.kind === "presentation"
    ? `<p class="modal-note">Jadwal presentasi ditetapkan oleh Dosen. Mahasiswa hanya dapat melihat dan tidak dapat mengubah atau memindahkannya.</p>` : "";
  byId("modalBody").innerHTML = rows + note;
  openModal("scheduleModal");
}

/* ===== 8. FILTER (legenda yang bisa dicentang) ===== */
const syncChips = () => document.querySelectorAll("#filters .filter-chip")
  .forEach(chip => chip.classList.toggle("off", !chip.querySelector("input").checked));

// Menyembunyikan jenis jadwal yang tidak dicentang, lalu menata ulang sisanya.
function applyFilter() {
  const toggle = (selector, on) => document.querySelectorAll(selector).forEach(el => el.classList.toggle("hidden", !on));
  toggle(".class-event", FILTER.class);
  toggle(".presentation-event", FILTER.presentation);
  toggle(".extra-event", FILTER.extra);

  document.querySelectorAll(".calendar-head[data-day]").forEach(head => {      // sorotan "Hari Presentasi" ikut filter
    const note = head.querySelector(".head-note");
    head.classList.toggle("today", FILTER.presentation && !!note);
    note?.classList.toggle("hidden", !FILTER.presentation);
  });
  document.querySelectorAll(".day-col").forEach(col => col.classList.toggle("free", FILTER.free));   // "Slot Kosong": area tanpa kartu diberi warna biru muda
  byId("resetFilter").classList.toggle("hidden", Object.values(FILTER).every(Boolean));
  layoutAll();
}

/* ===== 9. JADWAL PRESENTASI KELOMPOK ===== */
// Membuang kartu presentasi & sorotan hari yang lama (dipanggil saat ganti mata kuliah).
function clearPresentation() {
  document.querySelectorAll(".presentation-event").forEach(el => el.remove());
  for (let i = EVENTS.length - 1; i >= 0; i--) if (EVENTS[i].kind === "presentation") EVENTS.splice(i, 1);
  document.querySelectorAll(".calendar-head[data-day]").forEach(head => {
    head.classList.remove("today");
    head.querySelector(".head-note")?.remove();
  });
}

// Menaruh kartu presentasi di kalender dan menyorot hari presentasinya.
function drawPresentation(group, course, s) {
  const title = `${course.short} Presentasi Kelompok ${group.nomor}`;
  const card = makeCard({ badge: "PRESENTASI", time: `${s.start}–${s.end}`, title, place: `Ruang ${s.room}` });
  Object.assign(card.dataset, { kind: "presentation", title, day: s.day, date: s.date, time: `${s.start}–${s.end} WIB`, place: `Ruang ${s.room}`, note: "" });
  addEvent("presentation", s.day, toMin(s.start), toMin(s.end), card);

  const head = document.querySelector(`.calendar-head[data-day="${s.day}"]`);
  if (!head) return;
  head.classList.add("today");
  head.insertAdjacentHTML("beforeend", `<small class="head-note">Hari Presentasi</small>`);
}

function renderPresentation() {
  clearPresentation();
  const course = getCourse(), group = getMyGroup(), schedule = group && group.schedule;
  setWeekHeaders(schedule ? schedule.iso : null);          // tampilkan pekan presentasi (atau pekan ini bila belum ada)
  if (schedule) drawPresentation(group, course, schedule);
  applyFilter();
}

/* ===== 10. INISIALISASI HALAMAN ===== */
function setupFilters() {
  document.querySelectorAll("#filters input").forEach(input => input.addEventListener("change", () => {
    FILTER[input.dataset.filter] = input.checked;
    syncChips(); applyFilter();
  }));
  byId("resetFilter").addEventListener("click", () => {
    Object.keys(FILTER).forEach(k => FILTER[k] = true);
    document.querySelectorAll("#filters input").forEach(input => { input.checked = true; });
    syncChips(); applyFilter();
  });
}

function setupNewScheduleForm() {
  byId("newScheduleBtn").addEventListener("click", () => openModal("newScheduleModal"));
  byId("scheduleForm").addEventListener("submit", e => {
    e.preventDefault();
    const f = Object.fromEntries(new FormData(e.target));
    const ev = { title: f.title.trim(), day: f.day, time: f.time.trim(), note: f.note.trim() };
    if (!addExtra(ev)) return showToast("Waktu tidak valid. Contoh: 10:30–11:00 (jam selesai harus setelah jam mulai)");

    store.set(userKey("jp_events"), [...store.get(userKey("jp_events"), []), ev]);
    FILTER.extra = true;                                    // kegiatan baru langsung terlihat
    document.querySelector('[data-filter="extra"]').checked = true;
    syncChips(); applyFilter();
    closeModal("newScheduleModal"); e.target.reset();
    showToast("Kegiatan ditambahkan ke kalender");
  });
}

async function loadSchedule() {
  try {
    const jadwal = await api("/portal/jadwal-kuliah");
    susunWarna(jadwal);                                     // tentukan warna tiap mata kuliah SEBELUM kartu dibuat
    jadwal.forEach(addClass);
  } catch (e) { showToast(e.message); }
  store.get(userKey("jp_events"), []).forEach(addExtra);   // kegiatan tambahan pribadi: masih di browser (belum ada tabelnya)
  renderPresentation();
  document.addEventListener("japres:change", renderPresentation);
}

document.addEventListener("DOMContentLoaded", async () => {
  buildTimeAxis();               // gambar label jam dulu
  setupFilters();                // filter & tombol tidak butuh data, jadi dipasang dulu
  setupNewScheduleForm();
  if (!(await appReady)) return;
  await loadSchedule();
});