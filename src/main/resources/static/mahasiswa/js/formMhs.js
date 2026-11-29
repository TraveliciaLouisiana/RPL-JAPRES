// Menyimpan semua mata kuliah yang sudah dipilih
let pilihanMatkul = [];


// 1. MEMBUKA DAN MENUTUP PILIHAN KELAS
function bukaKelas(elemen) {
    // Mencari kotak mata kuliah yang diklik
    let kartuMatkul = elemen.closest(".matkul");

    // Mencari bagian pilihan kelas
    let pilihan = kartuMatkul.querySelector(".pilihanKelas");

    // Mengecek apakah pilihan kelas sedang terbuka
    if (pilihan.style.display === "block") {
        pilihan.style.display = "none";
    } else {
        pilihan.style.display = "block";
    }
}

// 2. MEMILIH KELAS
function pilihKelas(elemen) {

    // Mencari kotak mata kuliah
    let kartuMatkul = elemen.closest(".matkul");

    // Mengambil informasi mata kuliah
    let kode = kartuMatkul.querySelector(".kodeMatkul").textContent;
    let nama = kartuMatkul.querySelector(".namaMatkul p").textContent;
    let sks = kartuMatkul.querySelector(".sksMatkul").textContent;

    // Mengambil nama kelas yang diklik
    let kelas = elemen.textContent;

    // Mengubah tulisan SKS menjadi angka
    let jumlahSKS = parseInt(sks);

    // Mengecek apakah mata kuliah ini sudah pernah dipilih
    let index = pilihanMatkul.findIndex(function(matkul) {
        return matkul.kode === kode;
    });

    // Membuat data mata kuliah yang dipilih
    let dataMatkul = {
        kode: kode,
        nama: nama,
        kelas: kelas,
        sks: jumlahSKS,
        idKelas: elemen.dataset.idKelas
    };

    // Jika sudah pernah dipilih, ganti kelasnya
    if (index !== -1) {
        pilihanMatkul[index] = dataMatkul;
    } else {
        // Jika belum pernah dipilih, masukkan ke daftar
        pilihanMatkul.push(dataMatkul);
    }


    // Menghilangkan tanda pilihan dari kelas sebelumnya
    let semuaKelas = kartuMatkul.querySelectorAll(".pilihanKelas p");

    semuaKelas.forEach(function(item) {
        item.classList.remove("terpilih");
    });

    // Memberikan tanda pada kelas yang dipilih
    elemen.classList.add("terpilih");


    // Menampilkan kelas yang sudah dipilih di bawah nama matkul
    let tulisanKelas = kartuMatkul.querySelector(".kelasTerpilih");

    if (tulisanKelas === null) {
        tulisanKelas = document.createElement("p");
        tulisanKelas.className = "kelasTerpilih";

        kartuMatkul.querySelector(".namaMatkul").after(tulisanKelas);
    }

    tulisanKelas.textContent = kelas;


    // Menutup pilihan kelas setelah memilih
    kartuMatkul.querySelector(".pilihanKelas").style.display = "none";


    // Memperbarui ringkasan
    updateRingkasan();
}

function hapusPilihan(kode) {

    // Mencari posisi mata kuliah dalam array
    let index = pilihanMatkul.findIndex(function(matkul) {
        return matkul.kode === kode;
    });

    // Menghapus mata kuliah dari array
    if (index !== -1) {
        pilihanMatkul.splice(index, 1);
    }

    // Mencari kartu mata kuliah di HTML
    let semuaMatkul = document.querySelectorAll(".matkul");

    semuaMatkul.forEach(function(kartu) {

        let kodeMatkul = kartu.querySelector(".kodeMatkul").textContent;

        if (kodeMatkul === kode) {

            // Menghapus tulisan kelas terpilih
            let tulisanKelas = kartu.querySelector(".kelasTerpilih");

            if (tulisanKelas !== null) {
                tulisanKelas.remove();
            }

            // Menghilangkan tanda kelas yang terpilih
            let semuaKelas = kartu.querySelectorAll(".pilihanKelas p");

            semuaKelas.forEach(function(item) {
                item.classList.remove("terpilih");
            });
        }
    });

    // Memperbarui ringkasan
    updateRingkasan();
}

function updateRingkasan() {

    // Mengambil elemen ringkasan dari HTML
    let daftarPilihan = document.getElementById("daftarPilihan");
    let totalSKS = document.getElementById("totalSKS");
    let totalMatkul = document.getElementById("totalMatkul");

    // Menghitung total SKS
    let jumlahSKS = 0;

    pilihanMatkul.forEach(function(matkul) {
        jumlahSKS += matkul.sks;
    });

    // Menampilkan total SKS dan jumlah mata kuliah
    totalSKS.textContent = jumlahSKS + " SKS";
    totalMatkul.textContent = pilihanMatkul.length;

    // Menghapus isi ringkasan sebelumnya
    daftarPilihan.innerHTML = "";

    // Jika belum ada mata kuliah yang dipilih
    if (pilihanMatkul.length === 0) {

        let pesan = document.createElement("p");
        pesan.id = "belumAdaPilihan";
        pesan.textContent = "Belum ada kelas yang dipilih";

        daftarPilihan.appendChild(pesan);

    } else {

        // Menampilkan setiap mata kuliah yang dipilih
        pilihanMatkul.forEach(function(matkul) {
            // Membuat kotak ringkasan
            let item = document.createElement("div");
            item.className = "itemPilihan";

            // Membuat bagian nama dan kelas
            let informasi = document.createElement("div");

            let nama = document.createElement("p");
            nama.textContent = matkul.nama;

            let kelas = document.createElement("p");
            kelas.textContent = matkul.kelas;

            informasi.appendChild(nama);
            informasi.appendChild(kelas);

            // Membuat tulisan SKS
            let sks = document.createElement("span");
            sks.textContent = matkul.sks + " SKS";

            // Membuat tombol hapus
            let tombolHapus = document.createElement("button");
            tombolHapus.textContent = "Hapus";
            tombolHapus.type = "button";

            tombolHapus.onclick = function() {
                hapusPilihan(matkul.kode);
            };

            // Memasukkan semuanya ke kotak ringkasan
            item.appendChild(informasi);
            item.appendChild(sks);
            item.appendChild(tombolHapus);

            daftarPilihan.appendChild(item);
        });
    }
}

// 4. TOMBOL SIMPAN
// async karena di dalamnya ada await (menunggu jawaban server)
async function submitPilihan() {

    // mengecek apakah sudah ada mata kuliah yang dipilih
    if (pilihanMatkul.length === 0) {
        tampilkanPesan("Silakan pilih mata kuliah terlebih dahulu!");
        return;
    }

    // ambil id kelas saja dari semua pilihan, hasilnya misalnya ["AIF233101-A", "AIF233201-B"]
    let idKelas = pilihanMatkul.map(function(matkul) {
        return matkul.idKelas;
    });

    // kirim ke backend untuk disimpan ke database
    try {
        await api("/portal/frs", { method: "POST", body: { idKelas: idKelas } });
    } catch (err) {
        // gagal (misalnya FRS sudah ada): tampilkan pesan dan tetap di halaman ini
        tampilkanPesan(err.message);
        return;
    }

    // berhasil: beri kabar lalu pindah ke halaman jadwal)
    tampilkanPesan("Pilihan kelas berhasil disimpan!", function() {
        // dijalankan setelah OK diklik
        window.location.href = "jadwal.html";
    });
}

// jalankan muatMatkul() otomatis begitu halaman selesai dimuat
document.addEventListener("DOMContentLoaded", muatMatkul);

// 5. MEMUAT DAFTAR MATA KULIAH DARI DATABASE
async function muatMatkul() {

    // tempat daftar mata kuliah akan ditaruh
    let wadah = document.getElementById("daftarMatkul");

    // ambil data dari backend (endpoint yang barusan kita buat)
    let daftar;
    try {
        daftar = await api("/portal/frs/pilihan");
    } catch (err) {
        // kalau belum login / sesi habis, kembali ke halaman login
        if (err.status === 401 || err.status === 403) {
            window.location.href = "/login/login.html";
            return;
        }
        tampilkanPesan(err.message);
        return;
    }

    // kosongkan tulisan "Memuat mata kuliah..."
    wadah.innerHTML = "";

    // buat satu bagian berjudul "Daftar Mata Kuliah"
    let bagian = document.createElement("section");
    bagian.className = "bagianMatkul";
    bagian.innerHTML = '<h2 class="judulBagian"><span class="nomor">01</span> Daftar Mata Kuliah</h2>';

    // untuk setiap mata kuliah dari database, buat satu kartu
    daftar.forEach(function(mk) {

        let kartu = document.createElement("div");
        kartu.className = "matkul";

        // baris atas kartu: kode dan SKS
        let info = document.createElement("div");
        info.className = "infoMatkul";

        let kode = document.createElement("span");
        kode.className = "kodeMatkul";
        kode.textContent = mk.kode;

        let sks = document.createElement("span");
        sks.className = "sksMatkul";
        sks.textContent = mk.sks + " SKS";

        info.appendChild(kode);
        info.appendChild(sks);

        // nama mata kuliah, kalau diklik membuka pilihan kelas
        let nama = document.createElement("div");
        nama.className = "namaMatkul";
        nama.innerHTML = "<p></p>";
        nama.querySelector("p").textContent = mk.nama;
        nama.onclick = function() {
            bukaKelas(nama);
        };

        // daftar kelas (A, B, ...) milik mata kuliah ini
        let pilihan = document.createElement("div");
        pilihan.className = "pilihanKelas";

        mk.kelas.forEach(function(k) {
            let p = document.createElement("p");
            p.textContent = "Kelas " + k.namaKelas;

            // simpan id kelas di elemen ini, nanti dipakai untuk menyimpan ke database
            p.dataset.idKelas = k.idKelas;

            p.onclick = function() {
                pilihKelas(p);
            };
            pilihan.appendChild(p);
        });

        // susun kartu lalu masukkan ke bagian
        kartu.appendChild(info);
        kartu.appendChild(nama);
        kartu.appendChild(pilihan);
        bagian.appendChild(kartu);
    });
    wadah.appendChild(bagian);
}

// menampilkan popup pesan
function tampilkanPesan(teks, setelahTutup) {

    let popup = document.getElementById("popup");

    // isi tulisan popup lalu tampilkan (flex supaya kotaknya ada di tengah)
    document.getElementById("popupTeks").textContent = teks;
    popup.style.display = "flex";

    // saat OK diklik: sembunyikan popup, lalu jalankan setelahTutup kalau ada
    document.getElementById("popupTombol").onclick = function() {
        popup.style.display = "none";
        if (setelahTutup) {
            setelahTutup();
        }
    };
}

// jalankan muatNama() otomatis begitu halaman selesai dimuat (berdampingan dengan muatMatkul)
document.addEventListener("DOMContentLoaded", muatNama);

// 6. MENAMPILKAN NAMA USER YANG SEDANG LOGIN
async function muatNama() {

    try {
        // tanya server: siapa yang sedang login di sesi ini?
        let user = await api("/auth/me");

        // taruh namanya di <span id="namaUser">
        document.getElementById("namaUser").textContent = user.nama;

    } catch (err) {
        // kalau sesi habis / belum login, kembali ke halaman login
        if (err.status === 401 || err.status === 403) {
            window.location.href = "/login/login.html";
        }
    }
}