/* dashboard admin */

// ini card angka dan riwayat import, semuanya dari database
async function mulai() {
    if (!(await cekLogin())) return;

    try {
        const [ringkasan, riwayat] = await Promise.all([
            api("/admin/ringkasan"),
            api("/admin/riwayat-import"),
        ]);
        isiKartu(ringkasan);
        isiRiwayat(riwayat);
    } catch (e) {
        showToast(e.message);
    }
}

// angka di card naik pelan-pelan.
function naikkanAngka(el, akhir) {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
        el.textContent = akhir;
        return;
    }

    const awal = performance.now();
    const durasi = 700;

    const frame = now => {
        const t = Math.min((now - awal) / durasi, 1);
        const ease = 1 - Math.pow(1 - t, 3);   // ease-out: cepat di awal, pelan di akhir
        el.textContent = Math.round(akhir * ease);
        if (t < 1) requestAnimationFrame(frame);
    };
    requestAnimationFrame(frame);
}

function isiKartu(r) {
    naikkanAngka(document.getElementById("countMahasiswa"), r.mahasiswa);
    naikkanAngka(document.getElementById("countDosen"), r.dosen);
    naikkanAngka(document.getElementById("countMatakuliah"), r.mataKuliah);
    naikkanAngka(document.getElementById("countJadwal"), r.dataJadwal);
}

function isiRiwayat(daftar) {
    const body = document.getElementById("riwayatBody");

    if (!daftar.length) {
        body.innerHTML = `<tr><td class="empty-row" colspan="3">Belum ada data yang diimpor.</td></tr>`;
        return;
    }

    body.innerHTML = daftar.map(r => `
    <tr>
        <td>${esc(r.jenis)}</td>
        <td>${esc(r.tanggal)}</td>
        <td><span class="badge ${r.status === "Berhasil" ? "ok" : "gagal"}">${esc(r.status)}</span></td>
    </tr>`).join("");
}

mulai();