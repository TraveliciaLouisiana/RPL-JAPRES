# JAPRES
## Anggota kelompok

| Nama | NPM |
|---|---|
| Vilya Anggi Salvina | 6182301036 |
| Audrianna | 6182401005 |
| Travelicia L. S. | 6182401012 |
| Sheryl Kimora | 6182401060 |
| Rayzan Wirayuda | 6182401085 |

## Peran pengguna

- **Admin** mengimpor data (mahasiswa, dosen, jadwal kuliah, jadwal ujian) dari file `.xlsx` dan mengelola data master.
- **Dosen** melihat ketersediaan kelompok dalam kalender mingguan, menetapkan jadwal presentasi, lalu mengunci kelompok.
- **Mahasiswa** memilih kelompok, melihat jadwal kuliah dan jadwal presentasinya. Mahasiswa hanya bisa melihat, tidak bisa mengubah jadwal presentasi.

## Teknologi

- Java 21 dan Spring Boot 4.2 (Gradle)
- PostgreSQL
- Tampilan memakai HTML, CSS, dan JavaScript biasa (tanpa framework)

## Yang perlu dipasang

1. JDK 21
2. PostgreSQL
3. Git

Gradle tidak perlu dipasang, proyek ini sudah membawa `gradlew`.

## Cara menjalankan

**1. Mengambil Kode**

```bash
git clone https://github.com/TraveliciaLouisiana/RPL-JAPRES.git
cd RPL-JAPRES
```

**2. Buat database**

Nama database harus persis `JAPRES` (huruf besar semua), jadi pakai tanda kutip:

```sql
CREATE DATABASE "JAPRES";
```

**3. Isi database**

Jalankan file di folder `database/` sesuai urutan ini:

| Urutan | File | Isi |
|---|---|---|
| 1 | `skema.sql` | Membuat tabel |
| 2 | `data.sql` | Data contoh (admin, dosen, mahasiswa, kelompok, jadwal) |
| 3 | `tambahan.sql` | Kolom kunci jadwal dan tabel konfirmasi kelas |
| 4 | `admin.sql` | Tabel riwayat import dan mata kuliah mahasiswa |
| 5 | `mk_dosen.sql` | Pembagian mata kuliah antar dosen |


Bisa juga lewat Query Tool di pgAdmin. Catatan: `skema.sql` menghapus tabel lama sebelum membuat ulang, jadi jangan dijalankan di database yang datanya masih dipakai.

**4. Buat file konfigurasi**

File `application.properties` sengaja tidak ikut di Git karena berisi password. Buat sendiri di `src/main/resources/application.properties`:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/JAPRES
spring.datasource.username=postgres
spring.datasource.password=ISI_PASSWORD_POSTGRES_ANDA
spring.datasource.driver-class-name=org.postgresql.Driver

server.port=8080
```

**5. Jalankan**

```bash
./gradlew bootRun
```

Tunggu sampai muncul tulisan `Started JapresApplication`, lalu buka http://localhost:8080. Halaman akan diarahkan ke login.

## Akun untuk mencoba

Semua dari `data.sql`.

| Peran | Email | Password |
|---|---|---|
| Admin | lina@unpar.ac.id | admin123 |
| Dosen | haryanto.wijaya@unpar.ac.id | dosen123 |
| Mahasiswa | aditya.pratama@student.unpar.ac.id | mhs123 |

Daftar lengkapnya ada di `database/data.sql`.

## Menjalankan white-box testing

test white-box ada di folder `src/test/java/com/example/japres/`.
sebagian besar test itu unit test murni (pakai fake JDBC / objek langsung) jadi **ga butuh database** dan ga perlu nyalain postgres.

### yang dibutuhin
- JDK 21 (sama kayak yang buat jalanin app)

### jalanin semua test
dari root project:

```bash
# windows (powershell / cmd)
.\gradlew.bat test

# mac / linux
./gradlew test
```

### jalanin test bagian tertentu (berguna pas ngerjain bagian sendiri)
```bash
# semua test admin (punya aku)
.\gradlew.bat test --tests "com.example.japres.admin.*"

# test session/auth (dipake buat cek akses admin)
.\gradlew.bat test --tests "com.example.japres.auth.*"

# test aturan jadwal dosen
.\gradlew.bat test --tests "com.example.japres.dosen.AturanJadwalTest"

# test aturan kelompok dosen
.\gradlew.bat test --tests "com.example.japres.dosen.AturanKelompokTest"

# test service portal/mahasiswa
.\gradlew.bat test --tests "com.example.japres.portal.*"
```

kalau mau lebih detail pas gagal, tambah `--info` atau `--stacktrace`:
```bash
.\gradlew.bat test --tests "com.example.japres.admin.*" --console=plain --stacktrace
```

### lihat laporan hasil test
setelah jalan, laporan HTML otomatis kebentuk di:
- `build/reports/tests/test/index.html` (buka di browser)

hasil xml per kelas test juga ada di:
- `build/test-results/test/`

### catatan penting
- test `JapresApplicationTests` (`contextLoads`) itu test integrasi spring boot, dia **butuh database postgres nyala** dan konfigurasi `application.properties` bener. jadi kalau mau jalanin semua termasuk ini, pastiin db `JAPRES` udah dibuat dan `application.properties` udah diisi.
- kalau cuma mau ngecek white-box unit test (yang ga butuh db), jalanin pake filter `--tests` kayak contoh di atas (admin/dosen/portal/auth) biar `contextLoads` ga ikut.
- di CI (GitHub Actions) semua test dijalanin otomatis, dan CI udah nyediain postgres sementara + env datasource, jadi aman.