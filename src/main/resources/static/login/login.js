const formLogin = document.getElementById("loginForm");

formLogin.addEventListener("submit", async function (event) {
    event.preventDefault();

    const email = document.getElementById("email").value.trim().toLowerCase();
    const password = document.getElementById("password").value;

    let user;
    try {
        // Dicek ke database lewat POST /api/auth/login
        user = await api("/auth/login", { method: "POST", body: { email, password } });
    } catch (err) {
        alert(err.message);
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
        // Cek apakah mahasiswa sudah mengisi form mengisi kelas atau belum
        let tujuan = "formMhs.html";
        try {
            const frs = await api("/portal/frs/status");
            if (frs.sudahIsi) tujuan = "jadwal.html";
        } catch (err) {
            alert(err.message);
            return;
        }
        window.location.href = tujuan;
        window.location.href = "/mahasiswa/pages/jadwal.html";
    }
    else if (user.role === "dosen") {
        window.location.href = "/dosen/pages/dashboard.html";
    }
});

// ----- TOMBOL MATA: tampilkan / sembunyikan kata sandi -----
const inputPassword = document.getElementById("password");
const tombolMata = document.getElementById("tombolMata");
const ikonMata = document.getElementById("ikonMata");

tombolMata.addEventListener("click", function () {

    if (inputPassword.type === "password") {
        // sedang tersembunyi -> ubah jadi teks biasa supaya terlihat, ikon jadi mata tercoret
        inputPassword.type = "text";
        ikonMata.className = "fa-regular fa-eye-slash";
    } else {
        // sedang terlihat -> sembunyikan lagi, ikon kembali jadi mata biasa
        inputPassword.type = "password";
        ikonMata.className = "fa-regular fa-eye";
    }
});