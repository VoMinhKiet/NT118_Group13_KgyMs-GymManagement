import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { FakePush, makeApp, NOW } from './helpers.js';
import { MemoryDb } from './memoryDb.js';

const token = 't'.repeat(30);
const seed = () => new MemoryDb({
  users: { u1: { fullName: 'A' }, u2: { fullName: 'B' }, pt1: { fullName: 'PT', isStaff: true }, boss: { role: 'admin' } },
  memberships: { m1: { uid: 'u1', trainerUid: 'pt1', status: 'active', endDate: '18/12/2026' } },
  fcmTokens: { pt1: { [token]: NOW } }
});
const as = (uid: string) => ({ Authorization: `Bearer token-${uid}` });

describe('chat hội viên và PT', () => {
  it('chỉ cặp được phân công mới mở và gửi được; PT nhận push không kèm nội dung', async () => {
    const db = seed();
    const push = new FakePush();
    const { app } = makeApp(db, NOW, push);
    const send = (uid: string, id: string, body: object) => request(app).post(`/chat/${id}/messages`).set(as(uid)).send(body);

    expect((await request(app).post('/chat/u1_pt1/open').set(as('u1'))).body.canSend).toBe(true);
    expect((await request(app).post('/chat/u2_pt1/open').set(as('u2'))).status).toBe(403);
    expect((await send('boss', 'u1_pt1', { text: 'x' })).body.error).toBe('not_participant');

    expect((await send('u1', 'u1_pt1', { type: 'text', text: 'bí mật' })).status).toBe(200);
    expect(db.read('conversations/u1_pt1/lastSenderUid')).toBe('u1');
    expect(push.sent).toHaveLength(1);
    expect(JSON.stringify(push.sent[0].data)).not.toContain('bí mật');
  });

  it('chặn tệp ngoài Cloudinary; hết hạn thì chỉ xem lại', async () => {
    const db = seed();
    const { app } = makeApp(db);
    const send = (body: object) => request(app).post('/chat/u1_pt1/messages').set(as('pt1')).send(body);
    expect((await send({ type: 'image', url: 'https://evil.example/a.jpg' })).body.error).toBe('invalid_media');
    expect((await send({ type: 'image', url: 'https://res.cloudinary.com/lmt9bi0c/image/upload/a.jpg' })).status).toBe(200);

    await db.update({ 'memberships/m1/status': 'expired' });
    expect((await send({ text: 'còn đó không' })).body.error).toBe('chat_closed');
    expect((await request(app).post('/chat/u1_pt1/open').set(as('u1'))).body.canSend).toBe(false);
    expect((await request(app).post('/chat/u1_pt1/read').set(as('u1'))).status).toBe(200);
  });

  it('chỉ cho nhắn khi ngày hiện tại nằm trong thời hạn gói', async () => {
    const db = seed();
    const { app } = makeApp(db);
    const send = () => request(app).post('/chat/u1_pt1/messages').set(as('u1')).send({ text: 'Chào PT' });

    await db.update({ 'memberships/m1/startDate': '20/11/2026' });
    expect((await send()).body.error).toBe('chat_closed');

    await db.update({ 'memberships/m1/startDate': '19/11/2026', 'memberships/m1/endDate': '31/11/2026' });
    expect((await send()).body.error).toBe('chat_closed');

    await db.update({ 'memberships/m1/endDate': '19/11/2026' });
    expect((await send()).status).toBe(200);
  });
});
