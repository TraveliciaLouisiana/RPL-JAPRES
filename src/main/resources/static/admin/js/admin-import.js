/* halaman import data admin */

// tiap tab punya kolom wajibnya sendiri. nama kolom sama dengan header di template excel.
// key-nya sama dengan kode di JenisData (server).
const JENIS = {
    "mahasiswa": { label: "Data Mahasiswa", kolom: ["NPM", "Nama", "Email", "Password", "ID_Admin"] },
    "dosen": { label: "Data Dosen", kolom: ["NID", "Nama", "Email", "Password", "ID_Admin"] },
    "mata-kuliah": { label: "Data Mata Kuliah", kolom: ["Kode_MK", "Nama_MK", "SKS"] },
    "jadwal-ujian": { label: "Jadwal Ujian", kolom: ["ID_Jadwal_Ujian", "Jenis_Ujian", "Tanggal_Ujian", "Jam_Mulai", "Jam_Selesai", "ID_Kelas"] },
    "jadwal-kuliah": { label: "Jadwal Kuliah", kolom: ["ID_Jadwal_Kuliah", "Hari", "Ruangan", "Jam_Mulai", "Jam_Selesai", "ID_Kelas"] },
};

const MAX_BYTES = 10 * 1024 * 1024;   // batas file 10 MB

let jenis = "mahasiswa";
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
    reset();   // ganti tab = pilihan file dan hasil sebelumnya dihapus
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
    fileNama.textContent = file.name;
    tombolImport.disabled = false;
    hasilPanel.classList.add("hidden");
}

/* template */

// template cuma isinya baris header. admin tinggal ngisi di bawahnya.
document.getElementById("templateBtn").addEventListener("click", () => {
    const ws = XLSX.utils.aoa_to_sheet([JENIS[jenis].kolom]);
    const wb = XLSX.utils.book_new();
    XLSX.utils.book_append_sheet(wb, ws, "Sheet1");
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
        if (!hasil.errors.length) clearFile();   // kalau sukses, pilihan file dibersihin
        showToast(hasil.errors.length ? "Import dibatalkan" : "Import selesai");
    } catch (e) {
        tampilkanHasil({ berhasil: 0, duplikat: 0, errors: [e.message] });
    } finally {
        tombolImport.disabled = !fileDipilih;
    }
});

// baca sheet pertama jadi array of object. nama header diubah ke huruf kecil biar cocok sama database.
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
    hint.textContent = `Kolom wajib di sheet pertama: ${JENIS[jenis].kolom.join(", ")}`;
}

/* mulai */

async function mulai() {
    if (!(await cekLogin())) return;
    reset();
}

mulai();