/* halaman data master admin
form  = isian waktu tambah data (key = nama kolom di server)
ubah  = true berarti kolom ini ikut ada di form Ubah
   kunci = kolom identitas (NPM, NID, kode MK, id kelas, id jadwal). tidak pernah bisa diubah */

const JENIS = {
    "mahasiswa": {
        label: "Mahasiswa", kunci: "npm",
        view: [
            { key: "npm", label: "NPM" },
            { key: "nama", label: "Nama Mahasiswa" },
            { key: "email", label: "Email" },
            { key: "mk_diambil", label: "Mata Kuliah" },
            { key: "kelas_dipilih", label: "Kelas Dipilih" },
        ],
        form: [
            { key: "npm", label: "NPM", placeholder: "10 digit angka" },
            { key: "nama", label: "Nama", ubah: true },
            { key: "email", label: "Email", type: "email", ubah: true, placeholder: "nama@student.unpar.ac.id" },
            { key: "kode_mk", label: "Kode Mata Kuliah", placeholder: "AIF233101" },
        ],
    },
    "dosen": {
        label: "Dosen", kunci: "nid",
        view: [
            { key: "nid", label: "NID" },
            { key: "nama", label: "Nama Dosen" },
            { key: "email", label: "Email" },
        ],
        form: [
            { key: "nid", label: "NID" },
            { key: "nama", label: "Nama", ubah: true },
            { key: "email", label: "Email", type: "email", ubah: true, placeholder: "nama@unpar.ac.id" },
        ],
    },
    "mata-kuliah": {
        label: "Mata Kuliah", kunci: "kode_mk",
        view: [
            { key: "kode_mk", label: "Kode MK" },
            { key: "nama_mk", label: "Nama Mata Kuliah" },
            { key: "sks", label: "SKS" },
        ],
        form: [
            { key: "kode_mk", label: "Kode MK", placeholder: "AIF233101" },
            { key: "nama_mk", label: "Nama Mata Kuliah", ubah: true },
            { key: "sks", label: "SKS", placeholder: "1 sampai 9", ubah: true },
        ],
    },
    "kelas": {
        label: "Kelas", kunci: "id_kelas",
        view: [
            { key: "id_kelas", label: "ID Kelas" },
            { key: "kode_mk", label: "Kode MK" },
            { key: "nama_kelas", label: "Kelas" },
            { key: "semester", label: "Semester" },
            { key: "nama_dosen", label: "Dosen Pengampu" },
        ],
        form: [
            { key: "kode_mk", label: "Kode MK", placeholder: "AIF233101" },
            { key: "nama_kelas", label: "Nama Kelas", placeholder: "A atau B" },
            { key: "semester", label: "Semester", placeholder: "Ganjil 2026/2027", ubah: true },
            { key: "nid", label: "NID Dosen Pengampu", placeholder: "NID001", ubah: true },
        ],
    },
    "jadwal-kuliah": {
        label: "Jadwal Kuliah", kunci: "id_jadwal_kuliah",
        view: [
            { key: "id_jadwal_kuliah", label: "ID Jadwal" },
            { key: "hari", label: "Hari" },
            { key: "ruangan", label: "Ruangan" },
            { key: "jam_mulai", label: "Jam Mulai" },
            { key: "jam_selesai", label: "Jam Selesai" },
            { key: "id_kelas", label: "ID Kelas" },
        ],
        form: [
            { key: "id_jadwal_kuliah", label: "ID Jadwal", placeholder: "JK025" },
            { key: "hari", label: "Hari", placeholder: "Senin sampai Jumat", ubah: true },
            { key: "ruangan", label: "Ruangan", placeholder: "9211", ubah: true },
            { key: "jam_mulai", label: "Jam Mulai", placeholder: "HH:MM", ubah: true },
            { key: "jam_selesai", label: "Jam Selesai", placeholder: "HH:MM", ubah: true },
            { key: "id_kelas", label: "ID Kelas", placeholder: "AIF233101-A", ubah: true },
        ],
    },
    "jadwal-ujian": {
        label: "Jadwal Ujian", kunci: "id_jadwal_ujian",
        view: [
            { key: "id_jadwal_ujian", label: "ID Jadwal" },
            { key: "jenis_ujian", label: "Jenis" },
            { key: "tanggal_ujian", label: "Tanggal" },
            { key: "jam_mulai", label: "Jam Mulai" },
            { key: "jam_selesai", label: "Jam Selesai" },
            { key: "id_kelas", label: "ID Kelas" },
        ],
        form: [
            { key: "id_jadwal_ujian", label: "ID Jadwal", placeholder: "JU025" },
            { key: "jenis_ujian", label: "Jenis Ujian", placeholder: "UTS atau UAS", ubah: true },
            { key: "tanggal_ujian", label: "Tanggal", placeholder: "DD/MM/YYYY", ubah: true },
            { key: "jam_mulai", label: "Jam Mulai", placeholder: "HH:MM", ubah: true },
            { key: "jam_selesai", label: "Jam Selesai", placeholder: "HH:MM", ubah: true },
            { key: "id_kelas", label: "ID Kelas", placeholder: "AIF233101-A", ubah: true },
        ],
    },
};

let jenis = "mahasiswa";
let daftar = [];      // data dari server, dipakai buat search dan render ulang
let mode = "tambah";  // "tambah" atau "ubah"
let kunciUbah = null; // kunci baris yang sedang diubah

const tabs = document.querySelectorAll(".tab");
const cari = document.getElementById("searchInput");
const judul = document.getElementById("masterTitle");
const thead = document.getElementById("masterHead");
const tbody = document.getElementById("masterBody");
const formTambah = document.getElementById("addForm");
const fieldsWrap = document.getElementById("addFields");
const formMsg = document.getElementById("addMsg");

/* pilih tab */

tabs.forEach(tab => tab.addEventListener("click", () => {
    jenis = tab.dataset.jenis;
    tabs.forEach(t => t.classList.toggle("active", t === tab));
    cari.value = "";
    muatData();
}));

/* ambil dan tampilkan data */

async function muatData() {
    tbody.innerHTML = `<tr><td class="empty-row" colspan="9">Memuat data...</td></tr>`;
    try {
        daftar = await api(`/admin/${jenis}`);
        render();
    } catch (e) {
        showToast(e.message);
    }
}

// search jalan di browser, nggak perlu nanya server tiap ngetik
cari.addEventListener("input", render);

function render() {
    const cfg = JENIS[jenis];
    const kata = cari.value.trim().toLowerCase();
    const tampil = daftar.filter(row => Object.values(row).join(" ").toLowerCase().includes(kata));

    judul.textContent = `Data ${cfg.label}`;
    thead.innerHTML = `<tr>${cfg.view.map(c => `<th>${esc(c.label)}</th>`).join("")}<th></th></tr>`;

    if (!tampil.length) {
        tbody.innerHTML = `<tr><td class="empty-row" colspan="${cfg.view.length + 1}">Data nggak ketemu.</td></tr>`;
        return;
    }

    tbody.innerHTML = tampil.map(row => `
    <tr>
      ${cfg.view.map(c => `<td>${esc(row[c.key])}</td>`).join("")}
      <td class="aksi">
        <button class="link-btn edit-link" type="button" data-ubah="${esc(row[cfg.kunci])}">Ubah</button>
        <button class="link-btn danger-link" type="button" data-hapus="${esc(row[cfg.kunci])}">Hapus</button>
      </td>
    </tr>`).join("");
}

/* klik Ubah dan Hapus (satu listener untuk semua baris) */

tbody.addEventListener("click", e => {
    const ubahBtn = e.target.closest("[data-ubah]");
    if (ubahBtn) {
        bukaUbah(ubahBtn.dataset.ubah);
        return;
    }

    const hapusBtn = e.target.closest("[data-hapus]");
    if (hapusBtn) {
        const kunci = hapusBtn.dataset.hapus;
        dialog({
            title: "Hapus data?",
            body: `<p>Data <b>${esc(kunci)}</b> bakal dihapus dan nggak bisa dikembalikan.</p>`,
            ok: "Ya, hapus",
            danger: true,
            onOk: () => hapusData(kunci),
        });
    }
});

async function hapusData(kunci) {
    try {
        await api(`/admin/${jenis}/${encodeURIComponent(kunci)}`, { method: "DELETE" });
        showToast("Data berhasil dihapus");
        await muatData();
    } catch (e) {
        showToast(e.message); // misal: data masih dipakai tabel lain
    }
}

/* form: tambah dan ubah pakai modal yang sama */

function renderFields(fields, nilai = {}) {
    fieldsWrap.innerHTML = fields.map(f => `
    <label>${esc(f.label)}
      <input name="${f.key}" type="${f.type || "text"}"
             placeholder="${esc(f.placeholder || "")}"
             value="${esc(nilai[f.key] ?? "")}" required>
    </label>`).join("");
}

// tombol Tambah Data: semua kolom muncul, kosong
document.getElementById("addBtn").addEventListener("click", () => {
    const cfg = JENIS[jenis];
    mode = "tambah";
    kunciUbah = null;
    document.getElementById("addTitle").textContent = `Tambah ${cfg.label}`;
    formMsg.classList.add("hidden");
    renderFields(cfg.form);
    openModal("addModal");
});

// tombol Ubah: cuma kolom yang boleh diubah, diisi dari data baris itu
function bukaUbah(kunci) {
    const cfg = JENIS[jenis];
    const baris = daftar.find(r => String(r[cfg.kunci]) === String(kunci));
    if (!baris) {
        showToast("Data nggak ditemukan. Muat ulang halaman.");
        return;
    }
    mode = "ubah";
    kunciUbah = kunci;
    document.getElementById("addTitle").textContent = `Ubah ${cfg.label}`;
    formMsg.classList.add("hidden");
    renderFields(cfg.form.filter(f => f.ubah), baris);
    openModal("addModal");
}

formTambah.addEventListener("submit", async e => {
    e.preventDefault();

    const cfg = JENIS[jenis];
    const fields = mode === "ubah" ? cfg.form.filter(f => f.ubah) : cfg.form;
    const data = new FormData(formTambah);
    const isian = {};
    fields.forEach(f => (isian[f.key] = String(data.get(f.key) ?? "").trim()));

    try {
        if (mode === "ubah") {
            await api(`/admin/${jenis}/${encodeURIComponent(kunciUbah)}`, { method: "PUT", body: isian });
            showToast("Perubahan tersimpan");
        } else {
            await api(`/admin/${jenis}`, { method: "POST", body: isian });
            showToast("Data berhasil ditambahkan");
        }
        closeModal("addModal");
        formTambah.reset();
        await muatData();
    } catch (err) {
        formMsg.textContent = err.message; // pesan error tampil di dalam modal
        formMsg.classList.remove("hidden");
    }
});

/* mulai */

async function mulai() {
    if (!(await cekLogin())) return;
    muatData();
}

mulai();