const formLogin = document.getElementById("loginForm");

// untuk peringatan email harus @unpar.ac.id
const inputEmail = document.getElementById("email");
const kotakEmail = document.getElementById("kotakEmail");
const pesanEmail = document.getElementById("pesanEmail");
const pesanLogin = document.getElementById("pesanLogin");
// pola email harus berakhiran @unpar.ac.id
// contoh : nama@unpar.ac.id (dosen & admin) atau nama@student.unpar.ac.id (mahasiswa)
const POLA_EMAIL_UNPAR = /^[^\s@]+@([a-z0-9-]+\.)*unpar\.ac\.id$/;

// return true kalau email valid, false kalau tidak 
function cekEmail() {
    const nilai = inputEmail.value.trim().toLowerCase();
    const benar = POLA_EMAIL_UNPAR.test(nilai);

    if (benar) {
        kotakEmail.classList.remove("error");
        pesanEmail.hidden = true;
    } else {
        kotakEmail.classList.add("error");
        pesanEmail.textContent = "Gunakan email UNPAR nama@unpar.ac.id";
        pesanEmail.hidden = false;
    }
    return benar;
}

// Selesai mengetik pindah dari kolom email lalu langsung dicek
inputEmail.addEventListener("blur", function () {
    // kalau kosong, jangan dicek dulu. Nanti kalau diketik baru dicek
    if (inputEmail.value.trim() === "") {
        return;
    }
    cekEmail();
});

// Kalau sedang mengetik, sembunyikan pesan error. Kalau sebelumnya sudah ada error, langsung dicek lagi
inputEmail.addEventListener("input", function () {
    pesanLogin.hidden = true;
    // kalau sebelumnya sudah ada error, langsung dicek lagi
    if (kotakEmail.classList.contains("error")) {
        cekEmail();
    }
});

formLogin.addEventListener("submit", async function (event) {
    event.preventDefault();

    // jika email tidak valid, hentikan proses login
    if (!cekEmail()) {
        return;
    }

    const email = document.getElementById("email").value.trim().toLowerCase();
    const password = document.getElementById("password").value;

    let user;
    try {
        // Dicek ke database lewat POST /api/auth/login
        user = await api("/auth/login", { method: "POST", body: { email, password } });
    } catch (err) {
        pesanLogin.textContent = err.message;
        pesanLogin.hidden = false;
        return;
    }

    sessionStorage.setItem("userRole", user.role);
    sessionStorage.setItem("userName", user.nama);
    sessionStorage.setItem("userEmail", user.email);

    // Arahkan berdasarkan role
    if (user.role === "admin") {
        window.location.href = "/admin/pages/admin-dashboard.html";
    }
    else if (user.role === "mahasiswa") {
        // tujuan awal: form pengisian kelas. Pakai alamat lengkap (diawali /) karena login.html sekarang ada di folder /login/, bukan satu folder dengan formMhs.html
        let tujuan = "/mahasiswa/pages/formMhs.html";
        try {
            const frs = await api("/portal/frs/status");
            // kalau FRS sudah terisi, langsung ke jadwal
            if (frs.sudahIsi) tujuan = "/mahasiswa/pages/jadwal.html";
        } catch (err) {
            alert(err.message);
            return;
        }
        // pindah halaman satu kali saja, sesuai tujuan di atas
        window.location.href = tujuan;
    }
    else if (user.role === "dosen") {
        // Belum konfirmasi kelas semester ini -> form konfirmasi dulu; sudah -> dasbor
        let tujuan = "/dosen/pages/konfirmasi.html";
        try {
            const st = await api("/dosen/atur/status");
            if (st.sudahKonfirmasi) tujuan = "/dosen/pages/dashboard.html";
        } catch (err) {
            alert(err.message);
            return;
        }
        window.location.href = tujuan;
    }
});

// TOMBOL MATA: tampilkan / sembunyikan kata sandi
const inputPassword = document.getElementById("password");
const tombolMata = document.getElementById("tombolMata");
const ikonMata = document.getElementById("ikonMata");

tombolMata.addEventListener("click", function () {

    if (inputPassword.type === "password") {
        // sedang tersembunyi -> ubah jadi teks biasa agar terlihat, ikon jadi mata tercoret
        inputPassword.type = "text";
        ikonMata.className = "fa-regular fa-eye-slash";
    } else {
        // sedang terlihat -> sembunyikan lagi, ikon kembali jadi mata biasa
        inputPassword.type = "password";
        ikonMata.className = "fa-regular fa-eye";
    }
});