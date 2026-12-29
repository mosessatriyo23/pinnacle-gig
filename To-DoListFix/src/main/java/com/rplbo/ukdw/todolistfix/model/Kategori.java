package com.rplbo.ukdw.todolistfix.model;

public class Kategori {
    private int id;
    private String namaKategori;
    private String deskripsi;
    private int userId;
    // Pinnacle Gig: data proyek klien (boleh kosong untuk proyek lama)
    private String clientName;
    private Long fee;
    private Integer revisiKuota;
    private int revisiTerpakai;
    private ProjectStatus status = ProjectStatus.BERJALAN;
    /** Kontak klien hanya dipakai saat pengguna mengirim pesan; tidak pernah dikirim ke Claude. */
    private String clientEmail;
    private String clientWhatsapp;
    private int jumlahTugas;
    private int jumlahTugasSelesai;

    public Kategori(int id, String namaKategori, String deskripsi, int userId) {
        this.id = id;
        this.namaKategori = namaKategori;
        this.deskripsi = deskripsi;
        this.userId = userId;
    }

    public Kategori(String namaKategori, String deskripsi, int userId) {
        this.namaKategori = namaKategori;
        this.deskripsi = deskripsi;
        this.userId = userId;
    }


    public Kategori(int id, String namaKategori, String deskripsi) {
        this.id = id;
        this.namaKategori = namaKategori;
        this.deskripsi = deskripsi;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getNamaKategori() { return namaKategori; }
    public void setNamaKategori(String namaKategori) { this.namaKategori = namaKategori; }

    public String getDeskripsi() { return deskripsi; }
    public void setDeskripsi(String deskripsi) { this.deskripsi = deskripsi; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getClientName() { return clientName; }
    public void setClientName(String clientName) { this.clientName = clientName; }

    public Long getFee() { return fee; }
    public void setFee(Long fee) { this.fee = fee; }

    public Integer getRevisiKuota() { return revisiKuota; }
    public void setRevisiKuota(Integer revisiKuota) { this.revisiKuota = revisiKuota; }
    public int getRevisiTerpakai() { return revisiTerpakai; }
    public void setRevisiTerpakai(int revisiTerpakai) { this.revisiTerpakai = revisiTerpakai; }
    public ProjectStatus getStatus() { return status; }
    public void setStatus(ProjectStatus status) { this.status = status; }
    public String getClientEmail() { return clientEmail; }
    public void setClientEmail(String clientEmail) { this.clientEmail = clientEmail; }
    public String getClientWhatsapp() { return clientWhatsapp; }
    public void setClientWhatsapp(String clientWhatsapp) { this.clientWhatsapp = clientWhatsapp; }
    public int getJumlahTugas() { return jumlahTugas; }
    public int getJumlahTugasSelesai() { return jumlahTugasSelesai; }
    public void setJumlahTugas(int jumlah, int selesai) {
        this.jumlahTugas = jumlah;
        this.jumlahTugasSelesai = selesai;
    }

    @Override
    public String toString() {
        return namaKategori;
    }
}