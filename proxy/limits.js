/**
 * Hitungan yang harus sama di semua lokasi Cloudflare. Disimpan di Durable Object `Usage` (index.js):
 * satu objek untuk setiap IP yang salah kode, dan satu untuk setiap kode akses.
 *
 * Semua method sinkron. Tidak ada `await` di antara membaca dan menulis, jadi dua permintaan
 * bersamaan tidak bisa membaca hitungan yang sama.
 */
export const WRONG_CODES = 10;
export const LOCK_MS = 10 * 60_000;

const DAY_MS = 24 * 60 * 60_000;
const WIB_MS = 7 * 60 * 60_000;

export class Limits {
  /** @param store {get(key), put(key, value)} yang sinkron, seperti `ctx.storage.kv` */
  constructor(store, now = Date.now) {
    this.store = store;
    this.now = now;
  }

  /** Mencatat satu kode salah. Hasilnya sisa kunci dalam milidetik; 0 bila belum terkunci. */
  wrongCode() {
    const locked = this.blockedFor();
    if (locked > 0) return locked; // tidak menulis lagi, supaya banjir tebakan tidak menghabiskan kuota
    const seen = this.current();
    this.store.put("wrong", { count: seen.count + 1, until: seen.until });
    return 0;
  }

  blockedFor() {
    const seen = this.current();
    return seen.count >= WRONG_CODES ? seen.until - this.now() : 0;
  }

  /** Kode salah dalam 10 menit sejak kesalahan pertama. */
  current() {
    const seen = this.store.get("wrong");
    return seen && seen.until > this.now() ? seen : { count: 0, until: this.now() + LOCK_MS };
  }

  /** Memakai satu jatah hari ini. Hasilnya 0 bila boleh, atau milidetik sampai tengah malam WIB. */
  takeDaily(max) {
    const local = this.now() + WIB_MS;
    const day = Math.floor(local / DAY_MS);
    const saved = this.store.get("daily");
    const used = saved && saved.day === day ? saved.used : 0;
    if (used >= max) return (day + 1) * DAY_MS - local;
    this.store.put("daily", { day, used: used + 1 });
    return 0;
  }
}

/** Penyimpanan di memori: untuk pengujian, dan cadangan bila binding belum dipasang. */
export function memoryStore() {
  const values = new Map();
  return { get: (key) => values.get(key), put: (key, value) => { values.set(key, value); } };
}
