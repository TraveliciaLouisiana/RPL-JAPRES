/* halaman import data admin */

const JENIS = {
    "mata-kuliah": {
        label: "Data Mata Kuliah",
        kolom: ["Kode_MK", "Nama_MK", "SKS"],
        contoh: ["AIF233101", "Rekayasa Perangkat Lunak", "3"],
    },
    "dosen": {
        label: "Data Dosen",
        kolom: ["NID", "Nama", "Email"],
        contoh: ["NID001", "Dr. Haryanto Wijaya, M.T.", "haryanto.wijaya@unpar.ac.id"],
    },
    "kelas": {
        label: "Data Kelas",
        kolom: ["Kode_MK", "Nama_Kelas", "Semester"],
        contoh: ["AIF233101", "A", "Ganjil 2026/2027"],
    },
    "mahasiswa": {
        label: "Data Mahasiswa",
        kolom: ["NPM", "Nama", "Email", "Kode_MK"],
        contoh: ["6182401101", "Aditya Pratama", "aditya.pratama@student.unpar.ac.id", "AIF233101"],
    },
    "jadwal-kuliah": {
        label: "Jadwal Kuliah",
        kolom: ["ID_Jadwal_Kuliah", "Hari", "Ruangan", "Jam_Mulai", "Jam_Selesai", "ID_Kelas"],
        contoh: ["JK001", "Senin", "9211", "14:50", "16:30", "AIF233101-A"],
    },
    "jadwal-ujian": {
        label: "Jadwal Ujian",
        kolom: ["ID_Jadwal_Ujian", "Jenis_Ujian", "Tanggal_Ujian", "Jam_Mulai", "Jam_Selesai", "ID_Kelas"],
        contoh: ["JU001", "UTS", "12/10/2026", "08:00", "10:00", "AIF233101-A"],
    },
};

const MAX_BYTES = 10 * 1024 * 1024; // batas file 10 MB

let jenis = "mata-kuliah";
let fileDipilih = null;

const tabs = document.querySelectorAll(".tab");
const dropzone = document.getElementById("dropzone");
const fileInput = document.getElementById("fileInput");
const fileNama = document.getElementById("fileName");
const tombolImport = document.getElementById("importBtn");
const hasilPanel = document.getElementById("resultPanel");
const hint = document.getElementById("kolomHint");

/* pilih tab */

tabs.forEach(tab => tab.addEventListener("click", () => {
    jenis = tab.dataset.jenis;
    tabs.forEach(t => t.classList.toggle("active", t === tab));
    reset(); // ganti tab = pilihan file dan hasil sebelumnya dihapus
}));

/* pilih file */

document.getElementById("pilihFileBtn").addEventListener("click", () => fileInput.click());
fileInput.addEventListener("change", () => pilihFile(fileInput.files[0]));

// drag and drop. area nyala (warnanya berubah) waktu file lewat di atasnya.
dropzone.addEventListener("dragover", e => {
    e.preventDefault();
    dropzone.classList.add("dragover");
});
dropzone.addEventListener("dragleave", () => dropzone.classList.remove("dragover"));
dropzone.addEventListener("drop", e => {
    e.preventDefault();
    dropzone.classList.remove("dragover");
    pilihFile(e.dataTransfer.files[0]);
});

function pilihFile(file) {
    if (!file) return;
    if (!file.name.toLowerCase().endsWith(".xlsx")) return showToast("File harus berformat .xlsx");
    if (file.size > MAX_BYTES) return showToast("Ukuran file maksimal 10 MB");

    fileDipilih = file;
    fileNama.innerHTML = `
    <span class="file-chip">
      <i class="fa-solid fa-file-excel"></i>
      <span>${esc(file.name)}</span>
      <small>${ukuranFile(file.size)}</small>
      <button class="file-batal" type="button" id="batalFile" aria-label="Batalkan pilihan file" title="Batalkan">
        <i class="fa-solid fa-xmark"></i>
      </button>
    </span>
    <span class="file-ganti">Pilih file lain dengan tombol Pilih File</span>`;
    document.getElementById("batalFile").addEventListener("click", clearFile);
    tombolImport.disabled = false;
    hasilPanel.classList.add("hidden");
}

// ukuran file dalam KB atau MB, biar gampang dibaca
function ukuranFile(bytes) {
    return bytes >= 1024 * 1024
        ? `${(bytes / 1024 / 1024).toFixed(1)} MB`
        : `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

// cuma ngosongin pilihan file, panel hasil nggak ikut hilang
function clearFile() {
    fileDipilih = null;
    fileInput.value = "";
    dropzone.classList.remove("has-file");
    fileNama.textContent = "Belum ada file dipilih";
    tombolImport.disabled = true;
}

function reset() {
    clearFile();
    hasilPanel.classList.add("hidden");
    const cfg = JENIS[jenis];
    hint.innerHTML = `Kolom wajib: <b>${cfg.kolom.join(", ")}</b><br>Contoh baris: <span class="contoh">${cfg.contoh.join(" | ")}</span>`;
}

/* template */

// sheet "Data" isinya cuma header (ini yang diisi dan diimpor).
// sheet "Contoh" isinya header plus satu baris contoh, cuma buat dibaca.
document.getElementById("templateBtn").addEventListener("click", () => {
    const cfg = JENIS[jenis];
    const wb = XLSX.utils.book_new();
    XLSX.utils.book_append_sheet(wb, XLSX.utils.aoa_to_sheet([cfg.kolom]), "Data");
    XLSX.utils.book_append_sheet(wb, XLSX.utils.aoa_to_sheet([cfg.kolom, cfg.contoh]), "Contoh");
    XLSX.writeFile(wb, `template_${jenis}.xlsx`);
});

/* import */

tombolImport.addEventListener("click", async () => {
    if (!fileDipilih) return;
    tombolImport.disabled = true;

    try {
        const rows = await bacaExcel(fileDipilih);
        const hasil = await api(`/admin/${jenis}/impor`, { method: "POST", body: { rows } });

        tampilkanHasil(hasil);
        if (!hasil.errors.length) clearFile(); // kalau sukses, pilihan file dibersihin
        showToast(hasil.errors.length ? "Import dibatalkan" : "Import selesai");
    } catch (e) {
        tampilkanHasil({ berhasil: 0, duplikat: 0, errors: [e.message] });
    } finally {
        tombolImport.disabled = !fileDipilih;
    }
});

// baca sheet pertama ("Data") jadi array of object. nama header diubah ke huruf kecil biar cocok sama database
async function bacaExcel(file) {
    const wb = XLSX.read(await file.arrayBuffer(), { type: "array" });
    const aoa = XLSX.utils.sheet_to_json(wb.Sheets[wb.SheetNames[0]], { header: 1, raw: false, defval: "" });
    const header = (aoa[0] || []).map(h => String(h).trim().toLowerCase());

    // cek kolom wajib di browser dulu, biar pesannya langsung muncul
    const wajib = JENIS[jenis].kolom.map(k => k.toLowerCase());
    const kurang = wajib.filter(k => !header.includes(k));
    if (kurang.length) {
        throw new Error(`Struktur kolom nggak sesuai template. Kolom yang hilang: ${kurang.join(", ")}`);
    }

    // baris kosong ikut dikirim, biar nomor baris di pesan error sama kayak di excel
    return aoa.slice(1).map(baris => {
        const obj = {};
        header.forEach((k, i) => (obj[k] = String(baris[i] ?? "").trim()));
        return obj;
    });
}

/* hasil */

// kalau ada error, nggak ada data yang masuk (sesuai aturan import dibatalkan semua)
function tampilkanHasil(h) {
    if (h.errors.length) {
        const daftar = h.errors.slice(0, 20).map(e => `<li>${esc(e)}</li>`).join("");
        const sisa = h.errors.length > 20 ? `<p class="hint">dan ${h.errors.length - 20} masalah lainnya</p>` : "";

        hasilPanel.innerHTML = `
    <h2>Import dibatalkan</h2>
    <div class="error-box">
        <p>Ada ${h.errors.length} masalah di file ini, jadi nggak ada data yang disimpan. Perbaiki file lalu unggah lagi.</p>
        <ul>${daftar}</ul>${sisa}
    </div>`;
    } else {
        hasilPanel.innerHTML = `
    <h2>Laporan import</h2>
    <div class="result-grid">
        <div class="result-card ok"><small>Berhasil ditambahkan</small><strong>${h.berhasil}</strong></div>
        <div class="result-card warn"><small>Duplikat dilewati</small><strong>${h.duplikat}</strong></div>
        <div class="result-card bad"><small>Gagal</small><strong>0</strong></div>
    </div>
    <p class="result-note">${h.berhasil
                ? "Data udah tersimpan ke database."
                : "Semua data di file udah ada, jadi nggak ada yang ditambahkan."}</p>`;
    }
    hasilPanel.classList.remove("hidden");
}

/* reset */

// cuma ngosongin pilihan file, panel hasil nggak ikut hilang
function clearFile() {
    fileDipilih = null;
    fileInput.value = "";
    fileNama.textContent = "Belum ada file dipilih";
    tombolImport.disabled = true;
}

function reset() {
    clearFile();
    hasilPanel.classList.add("hidden");
    const cfg = JENIS[jenis];
    hint.innerHTML = `Kolom wajib: <b>${cfg.kolom.join(", ")}</b><br>Contoh baris: <span class="contoh">${cfg.contoh.join(" | ")}</span>`;
}

/* mulai */

async function mulai() {
    if (!(await cekLogin())) return;
    reset();
}

mulai();