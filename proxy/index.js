/** Titik masuk Worker. Logikanya di worker.js dan limits.js, yang bisa diuji dengan Node tanpa Cloudflare. */
import { DurableObject } from "cloudflare:workers";
import { Limits } from "./limits.js";

export { default } from "./worker.js";

export class Usage extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.limits = new Limits(ctx.storage.kv);
  }

  async wrongCode() {
    const { count, until } = this.limits.current();
    const locked = this.limits.wrongCode();
    if (count === 0) await this.ctx.storage.setAlarm(until);
    return locked;
  }

  async blockedFor() { return this.limits.blockedFor(); }

  async takeDaily(max) { return this.limits.takeDaily(max); }

  /** Kunci IP sudah berakhir: datanya dihapus, bukan disimpan terus. */
  async alarm() { await this.ctx.storage.deleteAll(); }
}
