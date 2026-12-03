import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { makeApp, NOW } from './helpers.js';
import { MemoryDb } from './memoryDb.js';

const DAY = 86_400_000;
const seed = () => new MemoryDb({
  users: { u1: { fullName: 'A' }, pt1: { fullName: 'PT', isStaff: true }, boss: { fullName: 'C', role: 'admin' } },
  packages: {
    elite: { type: 'membership', freezeDays: 30, inbodyPerMonth: -1 },
    premium: { type: 'membership', inbodyPerMonth: 1 },
    std: { type: 'membership', sessions: 1 }
  },
  memberships: { m1: { uid: 'u1', packageId: 'premium', trainerUid: '', status: 'active', startDate: '19/11/2026', endDate: '18/12/2026' } }
});
const as = (uid: string) => ({ Authorization: `Bearer token-${uid}` });

describe('quyền lợi gói', () => {
  it('bảo lưu cộng ngày vào hạn, tối đa theo gói', async () => {
    const db = seed();
    await db.update({ 'memberships/m1/packageId': 'elite' });
    const { app, ctx } = makeApp(db);
    const freeze = (value: boolean) => request(app).post('/admin/memberships/m1/freeze').set(as('boss')).send({ freeze: value });
    expect((await freeze(true)).status).toBe(200);
    expect(db.read('memberships/m1/status')).toBe('frozen');
    ctx.setNow(NOW + 40 * DAY);
    expect((await freeze(false)).body.endDate).toBe('17/01/2027');
    expect(db.read('memberships/m1/freezeUsedDays')).toBe(30);
  });

  it('InBody theo hạn mức mỗi tháng của gói', async () => {
    const { app } = makeApp(seed());
    const add = () => request(app).post('/admin/inbody/u1').set(as('boss')).send({ weightKg: 60, bodyFatPct: 18, muscleKg: 28 });
    expect((await add()).status).toBe(200);
    expect((await add()).body.error).toBe('inbody_used_up');
    expect((await request(app).post('/inbody').set(as('u1'))).body.records).toHaveLength(1);
  });

  it('Standard đặt được đúng 1 buổi PT; PT viết giáo án, hội viên chỉ đọc', async () => {
    const db = seed();
    await db.update({ 'memberships/m1/packageId': 'std', 'memberships/m1/trainerUid': 'pt1' });
    const { app } = makeApp(db);
    const book = (hours: number) => request(app).post('/bookings').set(as('u1')).send({ membershipId: 'm1', scheduledAt: NOW + hours * 3_600_000 });
    expect((await book(29)).status).toBe(200);
    expect((await book(53)).body.error).toBe('no_sessions');

    const plan = (uid: string) => request(app).post('/coaching/u1_pt1/plan').set(as(uid)).send({ text: 'Thứ 2: chân' });
    expect((await plan('u1')).status).toBe(403);
    expect((await plan('pt1')).status).toBe(200);
    const got = await request(app).post('/coaching/u1_pt1/get').set(as('u1'));
    expect(got.body.plan).toBe('Thứ 2: chân');
    expect(got.body.canWrite).toBe(false);
  });
});
