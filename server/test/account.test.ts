import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { makeApp, NOW, seedPendingInvoice } from './helpers.js';
import { MemoryDb } from './memoryDb.js';

const user = (uid: string) => ({ Authorization: `Bearer token-${uid}` });
const TOKEN = 'token_'.padEnd(40, 'a');

describe('POST /account/delete', () => {
  it('xóa dữ liệu cá nhân, giữ sổ sách và huỷ gói/hoá đơn còn dở', async () => {
    const db = new MemoryDb({
      ...seedPendingInvoice(),
      notifications: { u1: { n1: { title: 'x' } }, u2: { n2: { title: 'y' } } },
      checkIns: { c1: { uid: 'u1' }, c2: { uid: 'u2' } },
      reviews: { pt1: { u1: { rating: 5 }, u2: { rating: 4 } } },
      fcmTokens: { u1: { [TOKEN]: 1 } },
      fcmTokenOwners: { [TOKEN]: 'u1' }
    });
    const { app } = makeApp(db);

    expect((await request(app).post('/account/delete').set(user('u1'))).status).toBe(200);

    expect(db.read('users/u1')).toBeNull();
    expect(db.read('notifications/u1')).toBeNull();
    expect(db.read('notifications/u2/n2')).not.toBeNull();
    expect(db.read('checkIns/c1')).toBeNull();
    expect(db.read('checkIns/c2')).not.toBeNull();
    expect(db.read('reviews/pt1/u1')).toBeNull();
    expect(db.read('reviews/pt1/u2')).not.toBeNull();
    expect(db.read(`fcmTokenOwners/${TOKEN}`)).toBeNull();
    expect(db.read('memberships/m1/status')).toBe('cancelled');
    expect(db.read('payments/KGAB23CDEF/status')).toBe('cancelled');
    expect(db.read('payments/KGAB23CDEF/amount')).toBe(1000000);
  });

  it('chưa đăng nhập hoặc xác thực đã quá lâu ⇒ 401, không xóa', async () => {
    const db = new MemoryDb(seedPendingInvoice());
    const { app, ctx } = makeApp(db);
    expect((await request(app).post('/account/delete')).status).toBe(401);
    ctx.setNow(NOW + 6 * 60_000);
    const stale = await request(app).post('/account/delete').set(user('u1'));
    expect(stale.body.error).toBe('recent_login_required');
    expect(db.read('users/u1')).not.toBeNull();
  });

  it('admin và nhân viên không tự xóa được', async () => {
    const db = new MemoryDb({ users: { a: { role: 'admin' }, s: { role: 'user', isStaff: true } } });
    const { app } = makeApp(db);
    for (const uid of ['a', 's']) {
      expect((await request(app).post('/account/delete').set(user(uid))).status).toBe(403);
      expect(db.read(`users/${uid}`)).not.toBeNull();
    }
  });
});
