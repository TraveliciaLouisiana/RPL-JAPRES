const DAYS = ["Senin", "Selasa", "Rabu", "Kamis", "Jumat"];
const BULAN_PANJANG = ["Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"];

const HOUR_PX = 72;
const MIN_CARD_PX = 34;
const COMPACT_PX = 56;
const PALETTE_COUNT = 10;
const PATTERN_COUNT = 4;

let START_H = 7;
let END_H = 18;
const FILTER = { class: true, presentation: true, extra: true, free: true };
const EVENTS = [];
const WARNA = {};

// Menyimpan seluruh jadwal dari backend
const CLASS_SCHEDULES = [];

const byId = id => document.getElementById(id);

// "14:50" atau "14.50" -> 890 (menit sejak 00:00). Format salah -> null.
const toMin = t => { const m = /(\d{1,2})[.:](\d{2})/.exec(t || ""); return m ? +m[1] * 60 + +m[2] : null; };
const pad = n => String(n).padStart(2, "0");

// "10:30–11:00" -> [630, 660]. Format salah -> null.
function parseRange(text) {
  const m = /(\d{1,2}[.:]\d{2})\s*[–\-]\s*(\d{1,2}[.:]\d{2})/.exec(text || "");
  return m ? [toMin(m[1]), toMin(m[2])] : null;
}

function buildTimeAxis() {
  const cal = byId("calendar");
  cal.style.setProperty("--hour", HOUR_PX + "px");           // dipakai jadwal.css
  cal.style.setProperty("--hours", END_H - START_H);
  const col = byId("timeCol");
  col.innerHTML = "";
  for (let h = START_H; h < END_H; h++) {
    const label = document.createElement("div");
    label.className = "time-label";
    label.textContent = `${pad(h)}:00`;
    col.appendChild(label);
  }
}

function ensureRange(startMin, endMin) {
  const s = Math.min(START_H, Math.floor(startMin / 60));
  const e = Math.max(END_H, Math.ceil(endMin / 60));
  if (s === START_H && e === END_H) return;
  START_H = s; END_H = Math.min(e, 24);
  buildTimeAxis();
}

function susunWarna(daftarJadwal) {
  [...new Set(daftarJadwal.map(j => j.mataKuliah))].forEach(nama => {
    WARNA[nama] = "subject-color-0";
  });
}
const warnaMataKuliah = nama => WARNA[nama] || "subject-color-0";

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

// Menaruh kartu di kolom hari. Mengembalikan false bila hari/jam tidak valid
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


function renderClassSchedule() {

  // Hapus kartu jadwal kuliah yang lama
  document.querySelectorAll(".class-event").forEach(el => el.remove());

  // Hapus data event kuliah sebelumnya
  for (let i = EVENTS.length - 1; i >= 0; i--) {
    if (EVENTS[i].kind === "class") {
      EVENTS.splice(i, 1);
    }
  }

  // Tampilkan seluruh jadwal mata kuliah yang diambil mahasiswa
  CLASS_SCHEDULES.forEach(addClass);

  // Susun ulang posisi kalender
  applyFilter();
}

function addExtra(ev) {
  const range = parseRange(ev.time);
  if (!range) return false;

  const card = makeCard({
    time: ev.time,
    title: ev.title,
    sub: ev.note
  });

  Object.assign(card.dataset, {
    kind: "extra",
    id: ev.id,
    title: ev.title,
    time: ev.time,
    day: ev.day,
    note: ev.note || ""
  });

  return addEvent("extra", ev.day, range[0], range[1], card);
}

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

// Memberi nomor kolom: tiap kartu menempati kolom pertama yang sudah kosong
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

// Menerapkan posisi & ukuran ke CSS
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

  const rows = [
    ["Hari", d.day],
    ["Tanggal", d.date],
    ["Waktu", d.time],
    ["Tempat", d.place || "Sesuai jadwal perkuliahan"],
    ["Keterangan", d.note]
  ]
    .filter(([, value]) => value)
    .map(([label, value]) =>
      `<p><strong>${label}:</strong> ${esc(value)}</p>`
    ).join("");

  byId("modalBody").innerHTML = rows;

  const deleteBtn = byId("deleteActivityBtn");
  deleteBtn.classList.toggle("hidden", d.kind !== "extra");
  deleteBtn.dataset.id = d.id || "";

  // Ubah warna popup hanya untuk jadwal presentasi
  const modal = document.querySelector("#scheduleModal .modal");

  modal.classList.toggle(
    "presentation-modal",
    d.kind === "presentation" || d.kind === "presentasi"
  );

  openModal("scheduleModal");
}

function deleteActivity(activityId) {

  if (!activityId) return;

  const yakin = confirm(
    "Apakah kamu yakin ingin menghapus kegiatan ini?"
  );

  if (!yakin) return;

  // Ambil seluruh kegiatan tersimpan
  const events = store.get(userKey("jp_events"), []);

  // Cari kegiatan berdasarkan ID
  const updatedEvents = events.filter(
    ev => String(ev.id) !== String(activityId)
  );

  // Simpan kembali tanpa kegiatan yang dihapus
  store.set(userKey("jp_events"), updatedEvents);

  // Hapus kartu kegiatan dari kalender
  const eventIndex = EVENTS.findIndex(
    e => e.kind === "extra" &&
      String(e.el.dataset.id) === String(activityId)
  );

  if (eventIndex !== -1) {
    EVENTS[eventIndex].el.remove();
    EVENTS.splice(eventIndex, 1);
  }

  // Tutup modal
  closeModal("scheduleModal");

  // Susun ulang kalender
  applyFilter();

  showToast("Kegiatan berhasil dihapus");
}

const syncChips = () => document.querySelectorAll("#filters .filter-chip")
  .forEach(chip => chip.classList.toggle("off", !chip.querySelector("input").checked));

// Menyembunyikan jenis jadwal yang tidak dicentang, lalu menata ulang sisanya
function applyFilter() {
  const toggle = (selector, on) => document.querySelectorAll(selector).forEach(el => el.classList.toggle("hidden", !on));
  toggle(".class-event", FILTER.class);
  toggle(".presentation-event", FILTER.presentation);
  toggle(".extra-event", FILTER.extra);

  document.querySelectorAll(".calendar-head[data-day]").forEach(head => {
    head.classList.toggle(
      "today",
      FILTER.presentation && head.dataset.presentationDay === "true"
    );
  });
  document.querySelectorAll(".day-col").forEach(col => col.classList.toggle("free", FILTER.free));
  byId("resetFilter").classList.toggle("hidden", Object.values(FILTER).every(Boolean));
  layoutAll();
}

// Jadwal Presentasi 
function clearPresentation() {
  document.querySelectorAll(".presentation-event").forEach(el => el.remove());
  for (let i = EVENTS.length - 1; i >= 0; i--) if (EVENTS[i].kind === "presentation") EVENTS.splice(i, 1);
  document.querySelectorAll(".calendar-head[data-day]").forEach(head => {
    head.classList.remove("today");
    delete head.dataset.presentationDay;
  });
}

// Menaruh kartu presentasi di kalender dan menyorot hari presentasinya
function drawPresentation(group, course, s) {
  const title = `${course.short} Presentasi Kelompok ${group.nomor}`;
  const card = makeCard({ badge: "PRESENTASI", time: `${s.start}–${s.end}`, title, place: `Ruang ${s.room}` });
  Object.assign(card.dataset, { kind: "presentation", title, day: s.day, date: s.date, time: `${s.start}–${s.end} WIB`, place: `Ruang ${s.room}`, note: "" });
  addEvent("presentation", s.day, toMin(s.start), toMin(s.end), card);

  const head = document.querySelector(
    `.calendar-head[data-day="${s.day}"]`
  );

  if (!head) return;

  head.dataset.presentationDay = "true";
  head.classList.add("today");
}

function renderPresentation() {
  clearPresentation();
  const course = getCourse(), group = getMyGroup(), schedule = group && group.schedule;
  setWeekHeaders(schedule ? schedule.iso : null);          // tampilkan pekan presentasi (atau pekan ini bila belum ada)
  if (schedule) drawPresentation(group, course, schedule);
  applyFilter();
}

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
  // Event tombol hapus kegiatan
  byId("deleteActivityBtn").addEventListener("click", () => {
    const activityId = byId("deleteActivityBtn").dataset.id;

    deleteActivity(activityId);
  });

  byId("newScheduleBtn").addEventListener("click", () => openModal("newScheduleModal"));
  byId("newScheduleBtn").addEventListener("click", () => openModal("newScheduleModal"));
  byId("scheduleForm").addEventListener("submit", e => {
    e.preventDefault();
    const f = Object.fromEntries(new FormData(e.target));
    const ev = {
      id: Date.now().toString() + Math.random().toString(36).slice(2),
      title: f.title.trim(),
      day: f.day,
      time: f.time.trim(),
      note: f.note.trim()
    };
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

    // Ambil seluruh jadwal dari backend
    const jadwal = await api("/portal/jadwal-kuliah");

    // Simpan data jadwal
    CLASS_SCHEDULES.push(...jadwal);

    // Tentukan warna mata kuliah
    susunWarna(jadwal);

    // Tampilkan jadwal sesuai mata kuliah aktif
    renderClassSchedule();

  } catch (e) {
    showToast(e.message);
  }
  // Ambil kegiatan tambahan yang tersimpan
  const savedEvents = store.get(userKey("jp_events"), []);

  // Berikan ID pada kegiatan lama yang belum memiliki ID
  savedEvents.forEach(ev => {
    if (!ev.id) {
      ev.id = Date.now().toString() +
        Math.random().toString(36).slice(2);
    }
  });

  // Simpan kembali agar ID tetap tersedia setelah refresh
  store.set(userKey("jp_events"), savedEvents);

  // Tampilkan kegiatan tambahan
  savedEvents.forEach(addExtra);

  // Tampilkan jadwal presentasi kelompok
  renderPresentation();

  // Ketika mata kuliah diganti dari sidebar,
  // perbarui jadwal kuliah dan jadwal presentasi
  document.addEventListener("japres:change", () => {
    renderClassSchedule();
    renderPresentation();
  });
}

document.addEventListener("DOMContentLoaded", async () => {
  buildTimeAxis();
  setupFilters();
  setupNewScheduleForm();
  if (!(await appReady)) return;
  await loadSchedule();
});