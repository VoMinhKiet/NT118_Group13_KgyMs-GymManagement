/**
 * Quyền lợi gói tập. Chỉ server đọc/ghi (rules mặc định chặn app):
 * - inbody/{uid}/{id}                    kết quả đo do admin nhập
 * - coaching/{memberUid}/{trainerUid}    giáo án và nhật ký tiến độ do PT viết
 * Bảo lưu ghi vào memberships/{id}: status, frozenAt, freezeUsedDays, endDate.
 */
import { addDays, formatDay, parseDay, timestamp, vnDay } from '../domain/dates.js';
import { MembershipStatus } from '../domain/models.js';
import { badRequest, HttpError } from '../errors.js';
import { personName, writeLog } from './activityLog.js';
import { releaseBookings } from './bookings.js';
import { canSend, pairOf } from './chat.js';
import type { Ctx } from './context.js';
import { pushSafely } from './push.js';

const KEY = /^[A-Za-z0-9_-]{1,128}$/;
const DAY_MS = 86_400_000;

type Raw = Record<string, unknown>;
const record = (value: unknown): Raw => (value && typeof value === 'object' ? (value as Raw) : {});
const num = (value: unknown) => (typeof value === 'number' && Number.isFinite(value) ? value : 0);
const text = (value: unknown, max: number) => (typeof value === 'string' ? value.trim().slice(0, max) : '');

async function notify(ctx: Ctx, uid: string, title: string, message: string) {
  const id = ctx.db.pushKey(`notifications/${uid}`);
  await ctx.db.update({
    [`notifications/${uid}/${id}`]: { title, message, type: 'general', isRead: false, createdAt: timestamp(ctx.now()) }
  });
  await pushSafely(ctx, [{ uid, id }]);
}

/* ------------------------------ Bảo lưu ------------------------------ */

/** Admin bảo lưu hoặc mở bảo lưu. Ngày bảo lưu (tối đa theo gói) được cộng vào hạn khi mở. */
export async function setFreeze(ctx: Ctx, adminUid: string, membershipId: string, body: unknown) {
  if (!KEY.test(membershipId)) throw badRequest('invalid_membership', 'Gói không hợp lệ.');
  const freeze = record(body).freeze === true;
  const path = `memberships/${membershipId}`;
  const m = record(await ctx.db.get(path));
  const uid = String(m.uid ?? '');
  if (!KEY.test(uid)) throw new HttpError(404, 'membership_not_found', 'Không tìm thấy gói.');
  const pkg = record(await ctx.db.get(`packages/${m.packageId}`));
  const allowance = num(pkg.freezeDays);
  const used = num(m.freezeUsedDays);
  const end = parseDay(m.endDate);
  const today = vnDay(ctx.now());

  if (freeze) {
    if (allowance <= 0) throw badRequest('no_freeze', 'Gói này không có quyền lợi bảo lưu.');
    if (m.status !== MembershipStatus.ACTIVE || end === null || end < today) {
      throw badRequest('not_active', 'Chỉ bảo lưu được gói đang còn hạn.');
    }
    if (used >= allowance) throw badRequest('freeze_used_up', 'Hội viên đã dùng hết số ngày bảo lưu.');
    await ctx.db.update({ [`${path}/status`]: MembershipStatus.FROZEN, [`${path}/frozenAt`]: ctx.now() });
    await releaseBookings(ctx, adminUid);
    await notify(ctx, uid, 'Gói tập đã được bảo lưu', `Còn được cộng tối đa ${allowance - used} ngày khi mở lại.`);
    await writeLog(ctx, adminUid, 'membership', `bảo lưu gói "${String(pkg.name ?? 'gói tập')}" của ${await personName(ctx, uid)}`);
    return { status: MembershipStatus.FROZEN, endDate: String(m.endDate) };
  }

  if (m.status !== MembershipStatus.FROZEN || end === null) throw badRequest('not_frozen', 'Gói không ở trạng thái bảo lưu.');
  const elapsed = Math.round((today - vnDay(num(m.frozenAt) || ctx.now())) / DAY_MS);
  const added = Math.max(0, Math.min(elapsed, allowance - used));
  const endDate = formatDay(addDays(end, added));
  await ctx.db.update({
    [`${path}/status`]: MembershipStatus.ACTIVE,
    [`${path}/endDate`]: endDate,
    [`${path}/freezeUsedDays`]: used + added,
    [`${path}/frozenAt`]: null
  });
  await notify(ctx, uid, 'Gói tập đã mở bảo lưu', `Được cộng ${added} ngày, hạn mới ${endDate}.`);
  await writeLog(ctx, adminUid, 'membership', `mở bảo lưu gói "${String(pkg.name ?? 'gói tập')}" của ${await personName(ctx, uid)}, cộng ${added} ngày (hạn mới ${endDate})`);
  return { status: MembershipStatus.ACTIVE, endDate };
}

/* ------------------------------- InBody ------------------------------- */

/** Số lần đo mỗi tháng của các gói đang chạy: 0 = không có, -1 = không giới hạn. */
async function inbodyLimit(ctx: Ctx, uid: string): Promise<number> {
  const today = vnDay(ctx.now());
  let limit = 0;
  for (const m of Object.values(await ctx.db.queryByChild('memberships', 'uid', uid)).map(record)) {
    const end = parseDay(m.endDate);
    if (m.status !== MembershipStatus.ACTIVE || (end !== null && end < today)) continue;
    const perMonth = num(record(await ctx.db.get(`packages/${m.packageId}`)).inbodyPerMonth);
    if (perMonth < 0) return -1;
    limit = Math.max(limit, perMonth);
  }
  return limit;
}

export async function listInbody(ctx: Ctx, uid: string) {
  if (!KEY.test(uid)) throw badRequest('invalid_uid', 'Hội viên không hợp lệ.');
  const records = Object.entries(record(await ctx.db.get(`inbody/${uid}`)))
    .map(([id, value]) => ({ id, ...record(value) }) as Raw)
    .sort((a, b) => num(b.createdAt) - num(a.createdAt));
  return { perMonth: await inbodyLimit(ctx, uid), records };
}

export async function addInbody(ctx: Ctx, adminUid: string, uid: string, body: unknown) {
  const { perMonth, records } = await listInbody(ctx, uid);
  if (perMonth === 0) throw badRequest('no_inbody', 'Gói đang dùng của hội viên không có quyền lợi đo InBody.');
  const month = (millis: number) => timestamp(millis).slice(-7);
  if (perMonth > 0 && records.filter((r) => month(num(r.createdAt)) === month(ctx.now())).length >= perMonth) {
    throw badRequest('inbody_used_up', `Hội viên đã đo đủ ${perMonth} lần trong tháng này.`);
  }
  const input = record(body);
  const weightKg = num(input.weightKg);
  const bodyFatPct = num(input.bodyFatPct);
  const muscleKg = num(input.muscleKg);
  if (weightKg < 20 || weightKg > 300 || bodyFatPct < 0 || bodyFatPct > 80 || muscleKg < 0 || muscleKg > weightKg) {
    throw badRequest('invalid_measurement', 'Số đo không hợp lệ.');
  }
  const id = ctx.db.pushKey(`inbody/${uid}`);
  await ctx.db.update({
    [`inbody/${uid}/${id}`]: {
      weightKg, bodyFatPct, muscleKg, note: text(input.note, 300), date: timestamp(ctx.now()), createdAt: ctx.now()
    }
  });
  await notify(ctx, uid, 'Có kết quả InBody mới', 'Mở Hồ sơ → Kết quả InBody để xem.');
  await writeLog(ctx, adminUid, 'membership', `nhập kết quả InBody cho ${await personName(ctx, uid)}`);
  return { id };
}

/* ------------------------- Giáo án & tiến độ ------------------------- */

export async function getCoaching(ctx: Ctx, uid: string, conversationId: string) {
  const pair = pairOf(uid, conversationId);
  const data = record(await ctx.db.get(`coaching/${pair.memberUid}/${pair.trainerUid}`));
  const progress = Object.entries(record(data.progress))
    .map(([id, value]) => ({ id, ...record(value) }) as Raw)
    .sort((a, b) => num(b.createdAt) - num(a.createdAt));
  return {
    canWrite: uid === pair.trainerUid && (await canSend(ctx, pair)),
    plan: String(data.plan ?? ''),
    planUpdatedAt: String(data.planUpdatedAt ?? ''),
    progress
  };
}

async function writable(ctx: Ctx, uid: string, conversationId: string) {
  const pair = pairOf(uid, conversationId);
  if (uid !== pair.trainerUid || !(await canSend(ctx, pair))) {
    throw new HttpError(403, 'coaching_closed', 'Chỉ PT đang phụ trách mới được cập nhật.');
  }
  return { pair, base: `coaching/${pair.memberUid}/${pair.trainerUid}` };
}

export async function savePlan(ctx: Ctx, uid: string, conversationId: string, body: unknown) {
  const { pair, base } = await writable(ctx, uid, conversationId);
  const plan = text(record(body).text, 5000);
  if (!plan) throw badRequest('empty_plan', 'Giáo án đang trống.');
  await ctx.db.update({ [`${base}/plan`]: plan, [`${base}/planUpdatedAt`]: timestamp(ctx.now()) });
  await notify(ctx, pair.memberUid, 'PT đã cập nhật giáo án', 'Mở Trang chủ → PT của tôi → Giáo án để xem.');
  await writeLog(ctx, uid, 'booking', `cập nhật giáo án cho ${await personName(ctx, pair.memberUid)}`);
  return { ok: true };
}

export async function addProgress(ctx: Ctx, uid: string, conversationId: string, body: unknown) {
  const { pair, base } = await writable(ctx, uid, conversationId);
  const input = record(body);
  const note = text(input.note, 1000);
  const weightKg = num(input.weightKg);
  if (!note) throw badRequest('empty_progress', 'Vui lòng ghi nhận xét.');
  if (weightKg !== 0 && (weightKg < 20 || weightKg > 300)) throw badRequest('invalid_measurement', 'Cân nặng không hợp lệ.');
  const id = ctx.db.pushKey(`${base}/progress`);
  await ctx.db.update({
    [`${base}/progress/${id}`]: { note, weightKg, date: timestamp(ctx.now()), createdAt: ctx.now() }
  });
  await notify(ctx, pair.memberUid, 'PT đã ghi tiến độ mới', 'Mở Trang chủ → PT của tôi → Giáo án để xem.');
  await writeLog(ctx, uid, 'booking', `ghi tiến độ tuần cho ${await personName(ctx, pair.memberUid)}${weightKg ? ` (${weightKg} kg)` : ''}`);
  return { id };
}
