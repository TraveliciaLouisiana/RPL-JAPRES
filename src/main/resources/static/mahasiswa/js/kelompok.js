let pilihan = null;   // id kelompok yang sedang dipilih tapi belum disimpan (null = belum memilih)

const isFull = g => membersOf(g).length >= maxMembers();

function render() {
  refreshShell();
  const locked = isLocked();

  // Pilihan dibatalkan otomatis bila sudah dikunci, atau kelompok pilihan ternyata hilang / penuh
  if (pilihan) {
    const g = allGroups().find(x => x.id === pilihan);
    if (locked || !g || isFull(g)) pilihan = null;
  }

  // Keterangan tahap yang sedang berjalan
  document.getElementById("lockNotice").innerHTML = locked
    ? `<div class="info-bar warn"><span><b>Kelompok sudah dikunci oleh Dosen.</b> Anda tidak dapat pindah kelompok. Anda hanya dapat melihat nama &amp; NPM anggota serta jadwal presentasi.</span></div>`
    : `<div class="info-bar notice"><span><b>Pemilihan kelompok sedang dibuka.</b> Pilih satu kelompok lalu klik <b>Simpan</b>. Selama belum dikunci, Anda masih boleh pindah. Jadwal presentasi diumumkan setelah Dosen mengunci kelompok.</span></div>`;

  renderGroups(locked);
  renderSaveBar(locked);
}

// Sebelum dikunci: kolom [Pilih] ada, kolom jadwal TIDAK ada.  Setelah dikunci: kolom [Pilih] hilang, kolom jadwal muncul
function renderGroups(locked) {
  const box = document.getElementById("groupList");
  const myId = getMyGroupId();
  const groups = allGroups().sort((a, b) => Number(a.nomor) - Number(b.nomor));   // urut nomor kelompok

  if (!groups.length) {
    box.innerHTML = `<p class="empty">Dosen belum membuat kelompok untuk mata kuliah ini. Kelompok akan muncul di sini setelah Dosen menetapkan jumlah kelompok.</p>`;
    return;
  }

  const rows = groups.map(g => {
    const mine = g.id === myId, sel = g.id === pilihan, full = isFull(g);
    const n = membersOf(g).length;                               

    // Radio: tercentang bila dipilih; bila belum memilih, kelompok milik sendiri yang tercentang
    // Kelompok penuh (dan bukan milik sendiri) tidak bisa dipilih
    const checked = sel || (!pilihan && mine);
    const pickCell = locked ? "" : `<td class="c-pick"><input class="radio" type="radio" name="grup" data-pick="${esc(g.id)}"
        aria-label="Pilih Kelompok ${esc(g.nomor)}" ${checked ? "checked" : ""} ${full && !mine ? "disabled" : ""}></td>`;

    // Satu anggota per baris: NPM + nama
    const anggota = g.members.length
      ? `<ul class="m-list">${g.members.map(m => `<li><em>${esc(m.npm)}</em>${esc(m.name)}</li>`).join("")}</ul>`
      : `<span class="muted">Belum ada anggota</span>`;

    // Kolom jadwal presentasi (hanya setelah dikunci)
    const jadwalCell = locked
      ? `<td class="c-sched">${g.schedule ? `${esc(g.schedule.day)}, ${esc(g.schedule.date)}<br>${esc(g.schedule.start)}–${esc(g.schedule.end)} WIB · Ruang ${esc(g.schedule.room)}` : '<span class="muted">Belum ditetapkan Dosen</span>'}</td>` : "";

    return `<tr class="${full ? "f" : ""} ${mine ? "mine" : ""} ${sel ? "sel" : ""}">
      ${pickCell}
      <td class="c-name"><b>Kelompok ${esc(g.nomor)}</b>${full ? " <i>(Penuh)</i>" : ""}</td>
      <td class="c-count">${n} / ${maxMembers()}</td>
      <td class="c-members">${anggota}</td>
      ${jadwalCell}
    </tr>`;
  }).join("");

  box.innerHTML = `<table class="g-table">
    <thead><tr>${locked ? "" : "<th class=\"c-pick\">Pilih</th>"}<th>Kelompok</th><th>Anggota / Kuota</th><th>Anggota kelompok (NPM &amp; nama)</th>${locked ? "<th>Jadwal presentasi</th>" : ""}</tr></thead>
    <tbody>${rows}</tbody></table>`;
}

// Bar di bawah tabel: penjelasan pilihan + tombol Simpan (hanya sebelum dikunci)
function renderSaveBar(locked) {
  const bar = document.getElementById("saveBar");
  bar.classList.toggle("hidden", locked || !allGroups().length);
  if (locked) return;

  const my = getMyGroup(), pg = pilihan && allGroups().find(x => x.id === pilihan);
  let msg;
  if (pg) msg = my ? `Anda memilih <b>Kelompok ${esc(pg.nomor)}</b>. Klik Simpan untuk pindah dari Kelompok ${esc(my.nomor)}.`
                   : `Anda memilih <b>Kelompok ${esc(pg.nomor)}</b>. Klik Simpan untuk bergabung.`;
  else if (my) msg = `Anda sudah tergabung di <b>Kelompok ${esc(my.nomor)}</b>. Pilih kelompok lain bila ingin pindah.`;
  else msg = `Anda belum bergabung. Pilih salah satu kelompok di atas, lalu klik Simpan.`;

  bar.innerHTML = `<p class="save-msg">${msg}</p>
    <div class="save-actions">
      ${pg ? `<button class="soft-btn" id="cancelPick">Batalkan pilihan</button>` : (my ? `<button class="leave-btn" data-leave="1">Keluar Kelompok</button>` : "")}
      <button class="primary-btn" id="saveBtn" ${pg ? "" : "disabled"}>Simpan</button>
    </div>`;
}

// Penolakan sistem: dialog satu tombol
const reject = (title, msg) => dialog({ title, body: `<p>${esc(msg)}</p>`, ok: "Mengerti", cancel: null });

// Dipanggil bila aksi ke server gagal (mis. kelompok baru saja penuh / baru dikunci): muat ulang data lalu tampilkan alasannya
async function gagal(judul, e) {
  pilihan = null;
  try { await loadGroups(); } catch {}
  render();
  reject(judul, e.message);
}

// Tombol Simpan
async function doSave() {
  if (!pilihan) return;
  const g = allGroups().find(x => x.id === pilihan); if (!g) return;
  try {
    await saveGroup(pilihan); // PUT /api/portal/kelompok/{id}/simpan
    pilihan = null; render();
    showToast(`Tersimpan. Anda tergabung di Kelompok ${g.nomor}`);
  } catch (e) { gagal("Tidak dapat menyimpan", e); }
}

// Tombol Keluar Kelompok (hanya sebelum dikunci)
function tryLeave() {
  const g = getMyGroup(); if (!g) return;
  if (isLocked()) return reject("Tidak dapat keluar kelompok", "Kelompok sudah dikunci oleh Dosen, sehingga Anda tidak dapat keluar dari kelompok.");
  dialog({ title: `Keluar dari Kelompok ${g.nomor}?`, ok: "Ya, keluar", danger: true,
    body: `<p>Keanggotaan Anda akan dihapus dan slot Anda terbuka untuk mahasiswa lain.</p>`,
    onOk: async () => {
      try { await leaveGroup(); pilihan = null; render(); showToast(`Anda keluar dari Kelompok ${g.nomor}`); }
      catch (e) { gagal("Tidak dapat keluar kelompok", e); }
    } });
}

document.addEventListener("DOMContentLoaded", async () => {
  document.addEventListener("click", e => {
    const pick = e.target.closest("[data-pick]");
    if (pick) { pilihan = pick.dataset.pick === getMyGroupId() ? null : pick.dataset.pick; render(); return; }   // pilih kelompok sendiri = batal pilih
    if (e.target.closest("#saveBtn")) doSave();
    if (e.target.closest("#cancelPick")) { pilihan = null; render(); }
    if (e.target.closest("[data-leave]")) tryLeave();
  });
  if (!(await appReady)) return;
  document.addEventListener("japres:change", () => { pilihan = null; render(); });
  render();
});