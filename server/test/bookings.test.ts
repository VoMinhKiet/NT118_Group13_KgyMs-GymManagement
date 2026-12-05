import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { makeApp, NOW } from './helpers.js';
import { MemoryDb } from './memoryDb.js';

/** NOW = 10:00 19/11/2026 giờ VN; 15:00 ngày 20/11 giờ VN. */
const HOUR = 3_600_000;
const SLOT = NOW + 29 * HOUR;

const seed = (sessionsUsed = 0) => {
  const membership = { packageId: 'pt', trainerUid: 'pt1', status: 'active', startDate: '19/11/2026', endDate: '18/12/2026', sessionsUsed };
  return new MemoryDb({
    users: { pt1: { fullName: 'PT', role: 'user', isStaff: true }, u1: { fullName: 'A', role: 'user' }, u2: { fullName: 'B', role: 'user' }, boss: { fullName: 'C', role: 'admin' } },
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

  it('admin chỉ can thiệp khi PT không trả lời; từ chối giải phóng khung giờ', async () => {
    const db = seed();
    const { app, ctx } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    const decide = (uid: string, action: string) =>
      request(app).post(`/admin/bookings/u1/${id}`).set(as(uid)).send({ action, reason: 'PT bận' });

    expect((await decide('u1', 'confirm')).status).toBe(403);
    expect((await decide('boss', 'confirm')).body.error).toBe('trainer_first');
    ctx.setNow(NOW + 12 * HOUR);
    expect((await decide('boss', 'confirm')).status).toBe(200);
    expect(db.read(`ptBookings/u1/${id}/status`)).toBe('confirmed');
    expect(Object.keys(db.read('notifications/u1') as object)).toHaveLength(1);
    expect((await decide('boss', 'confirm')).status).toBe(409);
  });

  const trainer = (app: Parameters<typeof request>[0], id: string, body: object, uid = 'pt1') =>
    request(app).post(`/trainer/bookings/u1/${id}`).set(as(uid)).send(body);
  const used = (db: MemoryDb) => db.read('memberships/m1/sessionsUsed');

  it('PT xác nhận rồi hoàn thành thì trừ buổi; admin sửa nhầm thì trả lại', async () => {
    const db = seed();
    const { app, ctx } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    expect((await trainer(app, id, { action: 'confirm' }, 'u2')).status).toBe(403);
    expect((await trainer(app, id, { action: 'confirm' })).status).toBe(200);
    expect((await trainer(app, id, { action: 'complete' })).body.error).toBe('not_started');

    ctx.setNow(SLOT + HOUR);
    expect((await trainer(app, id, { action: 'complete' })).status).toBe(200);
    expect(used(db)).toBe(1);
    expect((await trainer(app, id, { action: 'absent' })).status).toBe(409);

    const revert = () => request(app).post(`/admin/bookings/u1/${id}`).set(as('boss')).send({ action: 'revert' });
    expect((await revert()).status).toBe(200);
    expect(used(db)).toBe(0);
    expect(db.read(`ptBookings/u1/${id}/status`)).toBe('confirmed');
    expect((await revert()).body.error).toBe('nothing_to_revert');
  });

  it('đề xuất giờ khác cần lý do và hội viên đồng ý', async () => {
    const db = seed();
    const { app } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    const next = SLOT + HOUR;
    expect((await trainer(app, id, { action: 'propose', proposedAt: next })).body.error).toBe('reason_required');
    expect((await trainer(app, id, { action: 'propose', proposedAt: next, reason: 'bận' })).status).toBe(200);
    expect(db.read(`ptSlots/pt1/${SLOT}`)).toBeNull();
    expect(db.read(`ptSlots/pt1/${next}`)).toBe(id);

    expect((await request(app).post(`/bookings/${id}/respond`).set(as('u1')).send({ accept: true })).status).toBe(200);
    expect(db.read(`ptBookings/u1/${id}/scheduledAt`)).toBe(next);
    expect(db.read(`ptBookings/u1/${id}/status`)).toBe('confirmed');
  });

  it('huỷ lịch đã xác nhận khi còn dưới 3 giờ thì trừ buổi', async () => {
    const db = seed();
    const { app, ctx } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    await trainer(app, id, { action: 'confirm' });
    ctx.setNow(SLOT - 2 * HOUR);
    const res = await request(app).post(`/bookings/${id}/cancel`).set(as('u1'));
    expect(res.body.charged).toBe(true);
    expect(used(db)).toBe(1);
  });

  it('yêu cầu quá giờ tự huỷ; PT chỉ thấy lịch và học viên của mình', async () => {
    const db = seed();
    const { app, ctx } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    ctx.setNow(SLOT);
    const res = await request(app).post('/trainer/overview').set(as('pt1'));
    expect(res.body.bookings[0].status).toBe('expired');
    expect(res.body.students).toHaveLength(2);
    expect(db.read(`ptSlots/pt1/${SLOT}`)).toBeNull();
    expect((await trainer(app, id, { action: 'confirm' })).status).toBe(409);
    expect((await request(app).post('/trainer/overview').set(as('u1'))).status).toBe(403);
  });

  it('đổi PT thì huỷ lịch sắp tới và không trừ buổi', async () => {
    const db = seed();
    const { app } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    const release = () => request(app).post('/admin/bookings/release').set(as('boss'));
    expect((await release()).body.cancelled).toBe(0);
    await db.update({ 'memberships/m1/trainerUid': 'pt2' });
    expect((await release()).body.cancelled).toBe(1);
    expect(db.read(`ptBookings/u1/${id}/status`)).toBe('cancelled');
    expect(used(db)).toBe(0);
  });

  it('ghi nhật ký có tên học viên: đặt, đề xuất giờ, trả lời, hết hạn', async () => {
    const db = seed();
    const { app, ctx } = makeApp(db);
    const id = (await book(app)).body.bookingId;
    expect((await trainer(app, id, { action: 'propose', reason: 'Bận', proposedAt: SLOT + HOUR })).status).toBe(200);
    expect((await request(app).post(`/bookings/${id}/respond`).set(as('u1')).send({ accept: true })).status).toBe(200);
    const second = (await book(app, 'u2', 'm2', SLOT + 3 * HOUR)).body.bookingId;
    ctx.setNow(SLOT + 4 * HOUR);
    await request(app).post('/trainer/overview').set(as('pt1'));
    const logs = Object.values(db.read('activityLogs') as object) as Array<{ title: string; action: string }>;
    const titles = logs.map((l) => l.title);
    expect(titles).toContain('A đặt lịch PT với PT lúc 15:00 20/11/2026');
    expect(titles.some((t) => t.startsWith('PT đề xuất đổi lịch PT của A từ 15:00 20/11/2026 sang 16:00 20/11/2026'))).toBe(true);
    expect(titles).toContain('A đồng ý giờ PT PT đề xuất lúc 16:00 20/11/2026');
    expect(titles).toContain('Hệ thống huỷ yêu cầu lịch PT lúc 18:00 20/11/2026 của B vì PT chưa trả lời trước giờ hẹn');
    expect(logs.every((l) => l.action === 'booking')).toBe(true);
    expect(second).toBeTruthy();
  });

  it('không cho đặt lịch với PT đã nghỉ', async () => {
    const db = seed();
    await db.update({ 'users/pt1/isStaff': false });
    const { app } = makeApp(db);
    const res = await book(app);
    expect(res.status).toBe(400);
    expect(res.body.error).toBe('no_trainer');
  });
});
