import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { makeApp, NOW } from './helpers.js';
import { MemoryDb } from './memoryDb.js';

/** NOW = 10:00 19/11/2026 giờ VN; 15:00 ngày 20/11 giờ VN. */
const SLOT = NOW + 29 * 3_600_000;

const seed = (sessionsUsed = 0) => {
  const membership = { packageId: 'pt', trainerUid: 'pt1', status: 'active', startDate: '19/11/2026', endDate: '18/12/2026', sessionsUsed };
  return new MemoryDb({
    users: { u1: { fullName: 'A', role: 'user' }, u2: { fullName: 'B', role: 'user' }, boss: { fullName: 'C', role: 'admin' } },
    packages: { pt: { name: 'PT 2 buổi', type: 'pt', sessions: 2, durationDays: 30, price: 1, isActive: true } },
    memberships: { m1: { ...membership, uid: 'u1' }, m2: { ...membership, uid: 'u2' } }
  });
};
const as = (uid: string) => ({ Authorization: `Bearer token-${uid}` });

describe('lịch hẹn PT', () => {
  const book = (app: Parameters<typeof request>[0], uid = 'u1', membershipId = 'm1', scheduledAt = SLOT) =>
    request(app).post('/bookings').set(as(uid)).send({ membershipId, scheduledAt, note: 'tập chân' });

  it('đặt, chặn trùng khung giờ, huỷ thì giải phóng khung giờ', async () => {
    const db = seed();
    const { app } = makeApp(db);
    const first = await book(app);
    expect(first.status).toBe(200);
    const id = first.body.bookingId;
    expect(db.read(`ptBookings/u1/${id}/status`)).toBe('pending');
    expect(db.read(`ptSlots/pt1/${SLOT}`)).toBe(id);

    const clash = await book(app, 'u2', 'm2');
    expect(clash.status).toBe(409);
    expect(clash.body.error).toBe('slot_taken');

    expect((await request(app).post(`/bookings/${id}/cancel`).set(as('u1'))).status).toBe(200);
    expect(db.read(`ptSlots/pt1/${SLOT}`)).toBeNull();
    expect((await book(app, 'u2', 'm2')).status).toBe(200);
  });

  it('từ chối gói của người khác, giờ sai, trùng ngày và hết buổi', async () => {
    const { app } = makeApp(seed(1));
    expect((await book(app, 'u1', 'm2')).body.error).toBe('invalid_membership');
    expect((await book(app, 'u1', 'm1', NOW)).body.error).toBe('too_soon');
    expect((await book(app, 'u1', 'm1', SLOT + 1)).body.error).toBe('invalid_time');
    expect((await book(app)).status).toBe(200);
    expect((await book(app, 'u1', 'm1', SLOT + 3_600_000)).body.error).toBe('already_booked_day');
    expect((await book(app, 'u1', 'm1', SLOT + 24 * 3_600_000)).body.error).toBe('no_sessions');
  });

  it('chỉ admin duyệt; xác nhận gửi thông báo; từ chối giải phóng khung giờ', async () => {
    const db = seed();
    const { app } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    const decide = (uid: string, action: string) =>
      request(app).post(`/admin/bookings/u1/${id}`).set(as(uid)).send({ action, reason: 'PT bận' });

    expect((await decide('u1', 'confirm')).status).toBe(403);
    expect((await decide('boss', 'confirm')).status).toBe(200);
    expect(db.read(`ptBookings/u1/${id}/status`)).toBe('confirmed');
    expect(Object.keys(db.read('notifications/u1') as object)).toHaveLength(1);
    expect((await decide('boss', 'confirm')).status).toBe(409);
    expect((await decide('boss', 'reject')).status).toBe(200);
    expect(db.read(`ptSlots/pt1/${SLOT}`)).toBeNull();
  });
});
