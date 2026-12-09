
// data dari GET /api/portal/frs/pilihan: [{ kode, nama, sks, kelas: [{ idKelas, namaKelas }] }]
let daftarMk = [];

// kelas yang dipilih: kunci = kode mata kuliah, isi = idKelas  (contoh: { "AIF233101": "AIF233101-A" })
let pilihan = {};

const $ = id => document.getElementById(id);

// supaya teks dari database aman dimasukkan ke innerHTML
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

// ---------- Tampilan dropdown ----------

// teks di kanan kotak: "Pilih kelas" atau "Kelas A"
function ringkasan(mk) {
    const idDipilih = pilihan[mk.kode];
    const k = mk.kelas.find(x => x.idKelas === idDipilih);
    return k ? { teks: "Kelas " + esc(k.namaKelas), ok: true } : { teks: "Pilih kelas", ok: false };
}

function tampilkanDropdown() {
    const wadah = $("daftarMatkul");

    if (daftarMk.length === 0) {
        wadah.innerHTML = '<p class="ob-note">Belum ada mata kuliah yang diberikan admin untuk Anda.</p>';
        return;
    }

    wadah.innerHTML = daftarMk.map((mk, i) => {
        const r = ringkasan(mk);
        return `<div class="field" data-mk="${esc(mk.kode)}">
      <label class="field-label" id="lbl${i}">${esc(mk.kode)}</label>
      <button type="button" class="field-box" aria-haspopup="true" aria-expanded="false" aria-labelledby="lbl${i}">
        <span class="field-ico"><i class="fa-solid fa-book"></i></span>
        <span class="field-name">${esc(mk.nama)}</span>
        <span class="field-val ${r.ok ? "ok" : ""}">${r.teks}</span>
        <i class="fa-solid fa-chevron-down field-caret"></i>
      </button>
      <div class="field-list hidden" role="radiogroup" aria-label="Kelas ${esc(mk.nama)}">
        ${mk.kelas.map(k => `<label class="field-opt"><input type="radio" name="kelas-${esc(mk.kode)}" data-kelas="${esc(k.idKelas)}"><span>Kelas ${esc(k.namaKelas)}</span></label>`).join("")}
      </div>
    </div>`;
    }).join("");
}

// tutup semua dropdown, kecuali satu yang sedang dibuka
function tutupSemua(kecuali) {
    document.querySelectorAll(".field").forEach(f => {
        if (f === kecuali) return;
        f.classList.remove("open");
        f.querySelector(".field-list").classList.add("hidden");
        f.querySelector(".field-box").setAttribute("aria-expanded", "false");
    });
}

function pasangKlik() {
    const wadah = $("daftarMatkul");

    // buka / tutup dropdown (hanya satu terbuka sekali waktu)
    wadah.addEventListener("click", e => {
        const box = e.target.closest(".field-box");
        if (!box) return;
        const f = box.closest(".field");
        const list = f.querySelector(".field-list");
        const buka = list.classList.contains("hidden");
        tutupSemua(f);
        list.classList.toggle("hidden", !buka);
        f.classList.toggle("open", buka);
        box.setAttribute("aria-expanded", buka);
    });

    // pilih kelas: simpan pilihan, perbarui teks di kotak, lalu tutup dropdown-nya
    wadah.addEventListener("change", e => {
        const idKelas = e.target.dataset.kelas;
        if (!idKelas) return;
        const f = e.target.closest(".field");
        const mk = daftarMk.find(x => x.kode === f.dataset.mk);

        pilihan[mk.kode] = idKelas;

        const r = ringkasan(mk);
        const val = f.querySelector(".field-val");
        val.innerHTML = r.teks;
        val.classList.toggle("ok", r.ok);

        tutupSemua(null);
    });

    // klik di luar dropdown = tutup
    document.addEventListener("click", e => {
        if (!e.target.closest(".field")) tutupSemua(null);
    });
}

// ---------- Simpan ----------

// async karena ada await (menunggu jawaban server)
async function simpan() {
    // semua mata kuliah harus sudah dipilih kelasnya, karena setelah disimpan tidak bisa diisi ulang
    const belum = daftarMk.filter(mk => !pilihan[mk.kode]);
    if (belum.length > 0) {
        tampilkanPesan("Pilih kelas untuk: " + belum.map(mk => mk.nama).join(", ") + ".");
        return;
    }

    // ambil idKelas saja, hasilnya misalnya ["AIF233101-A", "AIF233201-B"]
    const idKelas = daftarMk.map(mk => pilihan[mk.kode]);

    const tombol = $("tombolSimpan");
    tombol.disabled = true;           // cegah klik dua kali
    try {
        await api("/portal/frs", { method: "POST", body: { idKelas: idKelas } });
    } catch (err) {
        if (err.status === 401 || err.status === 403) { window.location.href = "/login/login.html"; return; }
        tampilkanPesan(err.message);
        tombol.disabled = false;
        return;
    }

    tampilkanPesan("Pilihan kelas berhasil disimpan!", function () {
        window.location.href = "jadwal.html";
    });
}

// ---------- Popup, nama user, keluar ----------

function tampilkanPesan(teks, setelahTutup) {
    const popup = $("popup");
    $("popupTeks").textContent = teks;
    popup.style.display = "flex";
    $("popupTombol").onclick = function () {
        popup.style.display = "none";
        if (setelahTutup) setelahTutup();
    };
}

async function keluar() {
    try { await api("/auth/logout", { method: "POST" }); } catch { /* tetap lanjut ke login */ }
    sessionStorage.clear();
    window.location.href = "/login/login.html";
}

// ---------- Mulai ----------

document.addEventListener("DOMContentLoaded", async () => {
    $("tombolSimpan").addEventListener("click", simpan);
    $("tombolKeluar").addEventListener("click", keluar);

    // 1) cek sesi: harus login sebagai mahasiswa
    try {
        const user = await api("/auth/me");
        if (user.role !== "mahasiswa") { window.location.href = "/login/login.html"; return; }
        $("namaUser").textContent = user.nama;
    } catch (err) {
        if (err.status === 401 || err.status === 403) { window.location.href = "/login/login.html"; return; }
    }

    // 2) form hanya untuk pengisian pertama; kalau FRS sudah ada, langsung ke jadwal
    try {
        const frs = await api("/portal/frs/status");
        if (frs.sudahIsi) { window.location.href = "jadwal.html"; return; }
    } catch (err) {
        tampilkanPesan(err.message);
        return;
    }

    // 3) ambil daftar mata kuliah + kelasnya, lalu gambar dropdown
    try {
        daftarMk = await api("/portal/frs/pilihan");
    } catch (err) {
        if (err.status === 401 || err.status === 403) { window.location.href = "/login/login.html"; return; }
        $("daftarMatkul").innerHTML = "";
        tampilkanPesan(err.message);
        return;
    }
    tampilkanDropdown();
    pasangKlik();
});