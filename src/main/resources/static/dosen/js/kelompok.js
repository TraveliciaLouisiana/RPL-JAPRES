// Halaman Dosen: Informasi Kelompok. Menampilkan semua kelompok tugas besar yang dipilih,
// menambah kelompok kosong, dan mengunci / membuka kunci kelompok.
let DATA = null;   // dari GET /api/dosen/kelompok?tb=... (null = belum dimuat)
let sibuk = false; // mencegah tombol ditekan dua kali selama permintaan berjalan

async function muat() {
  const c = getCourse();
  DATA = c ? await api("/dosen/kelompok?tb=" + encodeURIComponent(c.idTugasBesar) + "&kelas=" + encodeURIComponent(getKelas())) : null;
}

async function muatDanGambar() {
  try { await muat(); render(); }
  catch (e) {
    if (e.status === 401) { location.href = LOGIN_URL; return; }
    showLoadError(e.message);
  }
}

function render() {
  const box = document.getElementById("pageContent");
  const c = getCourse();
  if (!c) {
    box.innerHTML = `<section class="panel"><p class="empty">Anda belum mengampu mata kuliah yang memiliki tugas besar.</p></section>`;
    return;
  }
  const locked = DATA.dikunci;
  const groups = [...DATA.kelompok].sort((a, b) => Number(a.nomor) - Number(b.nomor));
  const terisi = groups.reduce((n, g) => n + g.anggota.length, 0);

  const head = `<section class="panel dk-head">
      <div class="dk-course"><span class="chip"><i class="fa-solid fa-book"></i><span><small>Mata Kuliah</small><b>${esc(activeLabel())}</b></span></span>
        <div class="dk-info"><span class="status-pill ${locked ? "pill-warn" : "pill-ok"}"><i class="fa-solid ${locked ? "fa-lock" : "fa-lock-open"}"></i> ${locked ? "Dikunci" : "Pemilihan dibuka"}</span>
          <span class="dk-stat">${groups.length} kelompok · ${terisi} mahasiswa · kuota ${DATA.kuota} per kelompok</span></div></div>
      <div class="dk-actions">
        <button class="soft-btn" id="kunciBtn">${locked ? '<i class="fa-solid fa-lock-open"></i> Buka Kunci' : '<i class="fa-solid fa-lock"></i> Kunci Kelompok'}</button>
        <button class="primary-btn" id="tambahBtn" ${locked ? "disabled title=\"Kelompok sudah dikunci\"" : ""}><i class="fa-solid fa-plus"></i> Tambah Kelompok</button>
      </div>
    </section>`;

  const list = groups.length ? groups.map(g => {
    const n = g.anggota.length, full = n >= DATA.kuota;
    const members = n
      ? g.anggota.map(a => `<div class="dk-member"><span class="dk-ava"><i class="fa-regular fa-circle-user"></i></span>
          <span><b>${esc(a.nama)}</b><small>NPM: ${esc(a.npm)}</small>${a.kelas ? `<small>Kelas ${esc(a.kelas)}</small>` : ""}</span></div>`).join("")
      : `<p class="muted">Belum ada anggota</p>`;
    const jadwal = g.jadwal
      ? `<small class="dk-sched"><i class="fa-regular fa-clock"></i> ${esc(g.jadwal.tanggal)}, ${esc(g.jadwal.mulai)}–${esc(g.jadwal.selesai)} WIB · R. ${esc(g.jadwal.ruangan)}</small>`
      : `<small class="dk-sched muted">Jadwal presentasi belum ditetapkan</small>`;
    return `<section class="panel dk-group">
        <div class="dk-label"><span class="chip"><i class="fa-solid fa-users"></i> Kelompok ${esc(g.nomor)}</span>
          <small class="${full ? "dk-full" : ""}">${n} / ${DATA.kuota} anggota${full ? " (penuh)" : ""}</small>${jadwal}</div>
        <div class="dk-members">${members}</div>
      </section>`;
  }).join("")
    : `<section class="panel"><p class="empty">Belum ada kelompok untuk mata kuliah ini. Klik <b>Tambah Kelompok</b> untuk membuat kelompok pertama; mahasiswa lalu memilih kelompok sendiri.</p></section>`;

  const catatan = locked
    ? `<p class="dk-note"><i class="fa-solid fa-lock"></i> Kelompok dikunci: anggota dan kelompok tidak dapat diubah. Klik <b>Buka Kunci</b> untuk mengubahnya.</p>` : "";
  box.innerHTML = head + catatan + list;
}

const kelompokById = id => DATA && DATA.kelompok.find(k => k.id === id);

// Kirim satu perubahan ke server, lalu muat ulang dan tampilkan pesan
async function ubah(judulGagal, permintaan, pesanBerhasil) {
  if (sibuk) return;
  sibuk = true;
  try {
    await permintaan();
    await muat(); render();
    showToast(pesanBerhasil);
  } catch (e) { gagal(judulGagal, e); }
  finally { sibuk = false; }
}

/* ----- Kuota (dropdown di kepala halaman) ----- */
function ubahKuota(nilai) {
  const kuota = Number(nilai);
  if (!DATA || kuota === DATA.kuota) return;
  ubah("Kuota tidak dapat diubah",
    () => api(`/dosen/tugas-besar/${encodeURIComponent(DATA.idTugasBesar)}/kuota`, { method: "PUT", body: { kuota } }),
    `Kuota diubah menjadi ${kuota} anggota per kelompok`);
}

/* ----- Hapus kelompok (dengan peringatan apa saja yang ikut hilang) ----- */
function hapusKelompok(id) {
  const g = kelompokById(id); if (!g) return;
  const hilang = [];
  if (g.anggota.length) hilang.push(`<li>${g.anggota.length} anggota (${g.anggota.map(a => esc(a.nama)).join(", ")}) menjadi <b>belum berkelompok</b></li>`);
  if (g.jadwal) hilang.push(`<li>jadwal presentasi ${esc(g.jadwal.tanggal)}, ${esc(g.jadwal.mulai)}–${esc(g.jadwal.selesai)} <b>ikut terhapus</b></li>`);
  dialog({
    title: `Hapus Kelompok ${g.nomor}?`, ok: "Ya, hapus", danger: true,
    body: `<p>Kelompok ini akan dihapus permanen.</p>${hilang.length ? `<ul class="dk-loss">${hilang.join("")}</ul>` : ""}`,
    onOk: () => ubah("Kelompok tidak dapat dihapus",
      () => api(`/dosen/kelompok/${encodeURIComponent(id)}`, { method: "DELETE" }), `Kelompok ${g.nomor} dihapus`)
  });
}

/* ----- Keluarkan anggota ----- */
function keluarkan(id, npm) {
  const g = kelompokById(id), a = g && g.anggota.find(x => x.npm === npm); if (!a) return;
  dialog({
    title: `Keluarkan ${a.nama}?`, ok: "Ya, keluarkan", danger: true,
    body: `<p>${esc(a.nama)} (${esc(a.npm)}) akan dikeluarkan dari Kelompok ${esc(g.nomor)} dan dapat memilih kelompok lain.</p>`,
    onOk: () => ubah("Anggota tidak dapat dikeluarkan",
      () => api(`/dosen/kelompok/${encodeURIComponent(id)}/anggota/${encodeURIComponent(npm)}`, { method: "DELETE" }),
      `${a.nama} dikeluarkan dari Kelompok ${g.nomor}`)
  });
}

/* ----- Tambah / pindahkan anggota: pilih dari mahasiswa yang mengambil mata kuliah ini ----- */
async function tambahAnggota(id) {
  const g = kelompokById(id); if (!g || sibuk) return;
  let peserta;
  try { peserta = await api("/dosen/peserta?tb=" + encodeURIComponent(DATA.idTugasBesar)); }
  catch (e) { return tolak("Daftar mahasiswa gagal dimuat", e.message); }

  const calon = peserta.filter(p => p.idKelompok !== id);
  const opsi = p => `<option value="${esc(p.npm)}">${esc(p.nama)} · ${esc(p.npm)} · Kelas ${esc(p.kelas)}</option>`;
  const bebas = calon.filter(p => !p.idKelompok), pindah = calon.filter(p => p.idKelompok);
  if (!calon.length) return tolak("Tidak ada mahasiswa", "Semua mahasiswa yang mengambil mata kuliah ini sudah ada di kelompok ini.");

  dialog({
    title: `Tambah anggota Kelompok ${g.nomor}`, ok: "Tambahkan",
    body: `<p>Sisa tempat: <b>${DATA.kuota - g.anggota.length}</b> dari kuota ${DATA.kuota}. Mahasiswa yang sudah di kelompok lain akan <b>dipindahkan</b>.</p>
      <div class="edit-form"><label>Mahasiswa
        <select id="pesertaSelect">
          ${bebas.length ? `<optgroup label="Belum berkelompok">${bebas.map(opsi).join("")}</optgroup>` : ""}
          ${pindah.length ? `<optgroup label="Pindahkan dari kelompok lain">${pindah.map(p =>
            `<option value="${esc(p.npm)}">${esc(p.nama)} · ${esc(p.npm)} · Kelas ${esc(p.kelas)} (sekarang ${esc(p.namaKelompok)})</option>`).join("")}</optgroup>` : ""}
        </select></label></div>`,
    onOk: () => {
      const npm = document.getElementById("pesertaSelect").value;
      const p = calon.find(x => x.npm === npm);
      ubah("Anggota tidak dapat ditambahkan",
        () => api(`/dosen/kelompok/${encodeURIComponent(id)}/anggota/${encodeURIComponent(npm)}`, { method: "PUT" }),
        p && p.idKelompok ? `${p.nama} dipindahkan ke Kelompok ${g.nomor}` : `${p ? p.nama : "Mahasiswa"} masuk Kelompok ${g.nomor}`);
    }
  });
}

const tolak = (title, msg) => dialog({ title, body: `<p>${esc(msg)}</p>`, ok: "Mengerti", cancel: null });

// Aksi ke server gagal (mis. baru saja dikunci di tab lain): muat ulang lalu tampilkan alasannya
async function gagal(judul, e) {
  try { await muat(); render(); } catch { }
  tolak(judul, e.message);
}

async function tambah() {
  if (sibuk || !DATA) return;
  if (DATA.dikunci) return tolak("Tidak dapat menambah kelompok", "Kelompok sudah dikunci, sehingga tidak dapat menambah kelompok baru.");
  sibuk = true;
  try {
    const res = await api("/dosen/kelompok", { method: "POST", body: { idTugasBesar: DATA.idTugasBesar } });
    await muat(); render();
    const g = DATA.kelompok.find(k => k.id === res.id);
    showToast(`${g ? g.nama : "Kelompok baru"} ditambahkan`);
  } catch (e) { gagal("Tidak dapat menambah kelompok", e); }
  finally { sibuk = false; }
}

function kunci() {
  if (sibuk || !DATA) return;
  const jadi = !DATA.dikunci;
  dialog({
    title: jadi ? "Kunci kelompok?" : "Buka kunci kelompok?",
    body: jadi
      ? "<p>Setelah dikunci, mahasiswa tidak dapat lagi masuk, pindah, atau keluar kelompok, dan jadwal presentasi mulai terlihat oleh mahasiswa.</p>"
      : "<p>Mahasiswa akan dapat masuk, pindah, dan keluar kelompok lagi. Jadwal presentasi disembunyikan dari mahasiswa sampai dikunci kembali.</p>",
    ok: jadi ? "Ya, kunci" : "Ya, buka kunci", danger: !jadi,
    onOk: async () => {
      sibuk = true;
      try {
        await api(`/dosen/tugas-besar/${encodeURIComponent(DATA.idTugasBesar)}/kunci`, { method: "PUT", body: { dikunci: jadi } });
        await muat(); render();
        showToast(jadi ? "Kelompok dikunci" : "Kunci kelompok dibuka");
      } catch (e) { gagal("Tidak dapat mengubah status kunci", e); }
      finally { sibuk = false; }
    }
  });
}

document.addEventListener("DOMContentLoaded", async () => {
  document.addEventListener("click", e => {
    if (e.target.closest("#tambahBtn")) tambah();
    if (e.target.closest("#kunciBtn")) kunci();
    const t = e.target.closest("[data-tambah-anggota], [data-hapus-kelompok], [data-keluarkan]");
    if (!t || t.disabled) return;
    if (t.dataset.tambahAnggota) tambahAnggota(t.dataset.tambahAnggota);
    if (t.dataset.hapusKelompok) hapusKelompok(t.dataset.hapusKelompok);
    if (t.dataset.keluarkan) keluarkan(t.dataset.keluarkan, t.dataset.npm);
  });
  document.addEventListener("change", e => { if (e.target.id === "kuotaSelect") ubahKuota(e.target.value); });
  if (!(await appReady)) return;
  document.addEventListener("japres:change", muatDanGambar);
  muatDanGambar();
});