/**
 * Lịch hẹn PT. Chỉ server ghi:
 * - ptBookings/{uid}/{id}              chi tiết lịch hẹn (hội viên đọc của mình, admin đọc tất cả)
 * - ptSlots/{trainerUid}/{scheduledAt} = id lịch đang giữ khung giờ đó (chặn trùng giờ bằng transaction)
 *
 * Hội viên gửi yêu cầu (pending) → PT xác nhận (confirmed), từ chối (rejected) hoặc đề xuất giờ khác (proposed).
 * Sau giờ hẹn PT ghi nhận completed / absent và trừ 1 buổi.
 * Admin chỉ can thiệp khi PT không trả lời, ghi nhận thay và sửa ghi nhận nhầm.
 */
import { parseDay, timestamp, vnDay } from '../domain/dates.js';
import { MembershipStatus, toMembership } from '../domain/models.js';
import { badRequest, HttpError } from '../errors.js';
import { personName, systemLog, writeLog } from './activityLog.js';
import type { Ctx } from './context.js';
import { pushSafely } from './push.js';

export const BookingStatus = {
  PENDING: 'pending',
  PROPOSED: 'proposed',
  CONFIRMED: 'confirmed',
  COMPLETED: 'completed',
  ABSENT: 'absent',
  REJECTED: 'rejected',
  CANCELLED: 'cancelled',
  EXPIRED: 'expired'
} as const;

const HOUR = 3_600_000;
/** Giờ bắt đầu sớm nhất / muộn nhất trong ngày (giờ VN); khớp BookingSlots.kt. */
export const FIRST_HOUR = 6;
export const LAST_HOUR = 20;
export const MAX_DAYS_AHEAD = 14;
export const MIN_LEAD_MS = HOUR;
/** Admin được can thiệp khi PT chưa trả lời sau chừng này, hoặc khi sắp tới giờ hẹn. */
export const ADMIN_WAIT_MS = 12 * HOUR;
export const ADMIN_URGENT_MS = 3 * HOUR;
/** Hội viên huỷ lịch đã xác nhận khi còn dưới mức này thì vẫn bị trừ buổi. */
export const LATE_CANCEL_MS = 3 * HOUR;

const KEY = /^[A-Za-z0-9_-]{1,128}$/;
/** Các trạng thái đang giữ khung giờ và giữ chỗ 1 buổi của gói. */
const HOLDING: string[] = [BookingStatus.PENDING, BookingStatus.PROPOSED, BookingStatus.CONFIRMED];

type Raw = Record<string, unknown>;
const record = (value: unknown): Raw => (value && typeof value === 'object' ? (value as Raw) : {});
const text = (value: unknown) => (typeof value === 'string' ? value.trim().slice(0, 300) : '');

/** Giờ trong ngày theo giờ VN (UTC+7, không có giờ mùa hè). */
const vnHour = (millis: number) => new Date(millis + 7 * HOUR).getUTCHours();

const slotPath = (trainerUid: string, at: number) => `ptSlots/${trainerUid}/${at}`;

/** Kiểm tra khung giờ hợp lệ và nằm trong thời hạn gói. */
function checkTime(ctx: Ctx, scheduledAt: unknown, startDate: string, endDate: string): number {
  const now = ctx.now();
  if (typeof scheduledAt !== 'number' || !Number.isSafeInteger(scheduledAt) || scheduledAt % HOUR !== 0) {
    throw badRequest('invalid_time', 'Khung giờ không hợp lệ.');
  }
  const hour = vnHour(scheduledAt);
  if (hour < FIRST_HOUR || hour > LAST_HOUR) throw badRequest('invalid_time', `Chỉ đặt được từ ${FIRST_HOUR}:00 đến ${LAST_HOUR}:00.`);
  if (scheduledAt < now + MIN_LEAD_MS) throw badRequest('too_soon', 'Vui lòng đặt trước ít nhất 1 giờ.');
  const day = vnDay(scheduledAt);
  if (day - vnDay(now) > MAX_DAYS_AHEAD * 24 * HOUR) {
    throw badRequest('too_far', `Chỉ đặt trước tối đa ${MAX_DAYS_AHEAD} ngày.`);
  }
  const start = parseDay(startDate);
  const end = parseDay(endDate);
  if (start === null || end === null || day < start || day > end) {
    throw badRequest('outside_package', 'Ngày hẹn nằm ngoài thời hạn gói PT.');
  }
  return scheduledAt;
}

async function holdSlot(ctx: Ctx, slot: string, id: string) {
  const taken = await ctx.db.transaction(slot, (current) => (current === null || current === undefined ? id : undefined));
  if (!taken.committed || taken.value !== id) {
    throw new HttpError(409, 'slot_taken', 'Khung giờ này đã có người đặt, hãy chọn giờ khác.');
  }
}

/** Ghi thông báo trong app và đẩy FCM; lỗi push không làm hỏng nghiệp vụ. */
async function notify(ctx: Ctx, uid: string, title: string, message: string) {
  if (!KEY.test(uid)) return;
  const id = ctx.db.pushKey(`notifications/${uid}`);
  await ctx.db.update({
    [`notifications/${uid}/${id}`]: { title, message, type: 'general', isRead: false, createdAt: timestamp(ctx.now()) }
  });
  await pushSafely(ctx, [{ uid, id }]);
}

/** Cộng/trừ số buổi đã dùng của gói. */
async function adjustSessions(ctx: Ctx, membershipId: string, delta: 1 | -1) {
  if (!KEY.test(membershipId)) return;
  await ctx.db.transaction(`memberships/${membershipId}/sessionsUsed`, (current) =>
    typeof current === 'number' ? Math.max(0, current + delta) : Math.max(0, delta)
  );
}

export async function createBooking(ctx: Ctx, uid: string, body: unknown): Promise<{ bookingId: string; status: string }> {
  const { membershipId, scheduledAt, note } = record(body);
  if (typeof membershipId !== 'string' || !KEY.test(membershipId)) throw badRequest('invalid_membership', 'Gói PT không hợp lệ.');
  const now = ctx.now();

  const rawMembership = record(await ctx.db.get(`memberships/${membershipId}`));
  const membership = toMembership(membershipId, rawMembership);
  if (membership.uid !== uid) throw badRequest('invalid_membership', 'Không tìm thấy gói PT của bạn.');
  const pkg = record(await ctx.db.get(`packages/${membership.packageId}`));
  const includesPt = pkg.type === 'pt' || (typeof pkg.sessions === 'number' && pkg.sessions > 0);
  if (membership.status !== MembershipStatus.ACTIVE || !includesPt) {
    throw badRequest('no_pt_package', 'Bạn cần gói PT đang hoạt động để đặt lịch.');
  }
  if (!KEY.test(membership.trainerUid)) throw badRequest('no_trainer', 'Gói chưa được phân công PT. Vui lòng liên hệ quầy.');
  // PT đã nghỉ (hoặc không còn là PT) thì không nhận lịch mới, kể cả khi gói chưa kịp gỡ PT.
  if ((await ctx.db.get(`users/${membership.trainerUid}/isStaff`)) !== true) {
    throw badRequest('no_trainer', 'Huấn luyện viên của gói hiện không còn nhận lịch. Vui lòng chờ phòng tập phân công PT mới.');
  }
  const at = checkTime(ctx, scheduledAt, membership.startDate, membership.endDate);
  const day = vnDay(at);

  const mine = Object.entries(record(await ctx.db.get(`ptBookings/${uid}`)));
  await expireStale(ctx, mine.map(([id, value]) => ({ uid, id, booking: record(value) })));
  const holding = mine.map(([, value]) => record(value)).filter((b) => HOLDING.includes(String(b.status)) && !isStale(b, now));
  if (holding.some((b) => vnDay(Number(b.scheduledAt)) === day)) {
    throw badRequest('already_booked_day', 'Bạn đã có lịch hẹn trong ngày này.');
  }
  const sessions = typeof pkg.sessions === 'number' ? pkg.sessions : 0;
  if (sessions > 0) {
    const used = typeof rawMembership.sessionsUsed === 'number' ? rawMembership.sessionsUsed : 0;
    // Lịch đã xác nhận nhưng chưa ghi nhận vẫn giữ chỗ một buổi.
    const reserved = holding.filter((b) => b.membershipId === membershipId).length;
    if (sessions - used - reserved <= 0) throw badRequest('no_sessions', 'Gói PT đã hết buổi có thể đặt.');
  }

  const id = ctx.db.pushKey(`ptBookings/${uid}`);
  const slot = slotPath(membership.trainerUid, at);
  await holdSlot(ctx, slot, id);

  try {
    await ctx.db.update({
      [`ptBookings/${uid}/${id}`]: {
        membershipId,
        trainerUid: membership.trainerUid,
        scheduledAt: at,
        note: text(note),
        status: BookingStatus.PENDING,
        reason: '',
        createdAt: timestamp(now),
        createdAtMillis: now,
        decidedAt: '',
        decidedBy: ''
      }
    });
  } catch (error) {
    await ctx.db.remove(slot);
    throw error;
  }
  await writeLog(ctx, uid, 'booking', `đặt lịch PT với ${await personName(ctx, membership.trainerUid)} lúc ${timestamp(at)}`);
  await notify(ctx, membership.trainerUid, 'Có yêu cầu đặt lịch mới', `Học viên muốn tập lúc ${timestamp(at)}. Vào Hồ sơ → Quản lý lịch tập để trả lời.`);
  return { bookingId: id, status: BookingStatus.PENDING };
}

/** Đổi trạng thái bằng transaction để hai người bấm cùng lúc không ghi đè nhau. */
async function moveStatus(ctx: Ctx, path: string, from: string[], to: string) {
  const tx = await ctx.db.transaction(`${path}/status`, (current) => {
    if (current === null || current === undefined) return null; // chưa có cache: Firebase chạy lại với giá trị thật
    return typeof current === 'string' && from.includes(current) ? to : undefined;
  });
  if (!tx.committed || tx.value !== to) throw new HttpError(409, 'booking_changed', 'Lịch hẹn đã được xử lý trước đó.');
}

async function loadBooking(ctx: Ctx, uid: string, id: string): Promise<{ path: string; booking: Raw }> {
  if (!KEY.test(uid) || !KEY.test(id)) throw badRequest('invalid_id', 'Mã lịch hẹn không hợp lệ.');
  const path = `ptBookings/${uid}/${id}`;
  const booking = record(await ctx.db.get(path));
  if (!booking.status) throw new HttpError(404, 'booking_not_found', 'Không tìm thấy lịch hẹn.');
  return { path, booking };
}

/** Khung giờ lịch này đang giữ: giờ đề xuất nếu đang chờ hội viên trả lời. */
const heldAt = (booking: Raw) =>
  Number(booking.status === BookingStatus.PROPOSED ? booking.proposedAt : booking.scheduledAt);

/** Yêu cầu chưa ai trả lời mà đã tới giờ. */
const isStale = (booking: Raw, now: number) =>
  (booking.status === BookingStatus.PENDING || booking.status === BookingStatus.PROPOSED) && heldAt(booking) <= now;

/** Tự huỷ các yêu cầu đã tới giờ mà chưa được trả lời. Cập nhật luôn object truyền vào. */
async function expireStale(ctx: Ctx, items: { uid: string; id: string; booking: Raw }[]) {
  for (const { uid, id, booking } of items) {
    if (!isStale(booking, ctx.now())) continue;
    const at = heldAt(booking);
    const wasProposal = booking.status === BookingStatus.PROPOSED;
    await ctx.db.update({
      [`ptBookings/${uid}/${id}/status`]: BookingStatus.EXPIRED,
      [slotPath(String(booking.trainerUid), at)]: null
    });
    booking.status = BookingStatus.EXPIRED;
    await systemLog(ctx, 'booking', `huỷ yêu cầu lịch PT lúc ${timestamp(at)} của ${await personName(ctx, uid)} vì ${
      wasProposal ? 'hội viên chưa trả lời giờ PT đề xuất' : 'PT chưa trả lời'} trước giờ hẹn`);
  }
}

async function ensureNotStale(ctx: Ctx, uid: string, id: string, booking: Raw) {
  if (!isStale(booking, ctx.now())) return;
  await expireStale(ctx, [{ uid, id, booking }]);
  throw new HttpError(409, 'booking_expired', 'Yêu cầu đã quá giờ nên đã tự huỷ.');
}

export async function cancelBooking(ctx: Ctx, uid: string, id: string): Promise<{ status: string; charged: boolean }> {
  const { path, booking } = await loadBooking(ctx, uid, id);
  const at = Number(booking.scheduledAt);
  if (at <= ctx.now()) throw badRequest('booking_passed', 'Lịch hẹn đã qua, không huỷ được.');
  const held = heldAt(booking);
  const charged = booking.status === BookingStatus.CONFIRMED && at - ctx.now() < LATE_CANCEL_MS;
  await moveStatus(ctx, path, HOLDING, BookingStatus.CANCELLED);
  await ctx.db.update({
    [slotPath(String(booking.trainerUid), held)]: null,
    [`${path}/charged`]: charged,
    [`${path}/decidedAt`]: timestamp(ctx.now()),
    [`${path}/decidedBy`]: uid
  });
  if (charged) await adjustSessions(ctx, String(booking.membershipId), 1);
  await writeLog(ctx, uid, 'booking', `huỷ lịch PT lúc ${timestamp(at)} với ${await personName(ctx, String(booking.trainerUid))}${charged ? ' (huỷ sát giờ, trừ 1 buổi)' : ''}`);
  await notify(ctx, String(booking.trainerUid), 'Học viên đã huỷ lịch', `Lịch lúc ${timestamp(at)} đã được huỷ.`);
  return { status: BookingStatus.CANCELLED, charged };
}

/** Hội viên đồng ý hoặc không đồng ý giờ PT đề xuất. */
export async function respondProposal(ctx: Ctx, uid: string, id: string, body: unknown): Promise<{ status: string }> {
  const accept = record(body).accept === true;
  const { path, booking } = await loadBooking(ctx, uid, id);
  await ensureNotStale(ctx, uid, id, booking);
  if (booking.status !== BookingStatus.PROPOSED) throw new HttpError(409, 'booking_changed', 'Lịch hẹn đã được xử lý trước đó.');
  const proposedAt = Number(booking.proposedAt);
  const status = accept ? BookingStatus.CONFIRMED : BookingStatus.CANCELLED;
  await moveStatus(ctx, path, [BookingStatus.PROPOSED], status);
  const updates: Raw = { [`${path}/decidedAt`]: timestamp(ctx.now()), [`${path}/decidedBy`]: uid };
  if (accept) updates[`${path}/scheduledAt`] = proposedAt;
  else updates[slotPath(String(booking.trainerUid), proposedAt)] = null;
  await ctx.db.update(updates);
  await notify(ctx, String(booking.trainerUid), accept ? 'Học viên đồng ý giờ mới' : 'Học viên không đồng ý giờ mới',
    accept ? `Hẹn tập lúc ${timestamp(proposedAt)}.` : `Đề xuất lúc ${timestamp(proposedAt)} đã bị huỷ.`);
  await writeLog(ctx, uid, 'booking',
    `${accept ? 'đồng ý' : 'không đồng ý'} giờ PT ${await personName(ctx, String(booking.trainerUid))} đề xuất lúc ${timestamp(proposedAt)}`);
  return { status };
}

/** Xác nhận hoặc từ chối, dùng chung cho PT và admin. */
async function answer(ctx: Ctx, actor: string, uid: string, id: string, booking: Raw, action: 'confirm' | 'reject',
  reason: string, from: string[]): Promise<{ status: string }> {
  const at = Number(booking.scheduledAt);
  const confirm = action === 'confirm';
  if (!from.includes(String(booking.status))) throw new HttpError(409, 'booking_changed', 'Lịch hẹn đã được xử lý trước đó.');
  if (at <= ctx.now()) throw badRequest('booking_passed', 'Lịch hẹn đã qua giờ.');
  const held = heldAt(booking);
  const status = confirm ? BookingStatus.CONFIRMED : BookingStatus.REJECTED;
  const path = `ptBookings/${uid}/${id}`;
  await moveStatus(ctx, path, from, status);
  const updates: Raw = {
    [`${path}/decidedAt`]: timestamp(ctx.now()),
    [`${path}/decidedBy`]: actor,
    [`${path}/reason`]: confirm ? '' : reason
  };
  if (!confirm) updates[slotPath(String(booking.trainerUid), held)] = null;
  await ctx.db.update(updates);
  await notify(ctx, uid,
    confirm ? 'Lịch hẹn PT đã được xác nhận' : 'Lịch hẹn PT không được nhận',
    confirm ? `Hẹn gặp bạn lúc ${timestamp(at)}.` : `Lịch lúc ${timestamp(at)} đã bị từ chối.${reason ? ` Lý do: ${reason}` : ''}`);
  await writeLog(ctx, actor, 'booking',
    `${confirm ? 'xác nhận' : 'từ chối'} lịch PT của ${await personName(ctx, uid)} lúc ${timestamp(at)}${!confirm && reason ? ` (lý do: ${reason})` : ''}`);
  return { status };
}

/** Ghi nhận buổi đã diễn ra (hoàn thành hoặc học viên vắng): trừ 1 buổi. */
async function recordAttendance(ctx: Ctx, actor: string, uid: string, id: string, booking: Raw, status: string) {
  const at = Number(booking.scheduledAt);
  if (at > ctx.now()) throw badRequest('not_started', 'Chưa tới giờ hẹn.');
  const path = `ptBookings/${uid}/${id}`;
  await moveStatus(ctx, path, [BookingStatus.CONFIRMED], status);
  await ctx.db.update({
    [`${path}/charged`]: true,
    [`${path}/decidedAt`]: timestamp(ctx.now()),
    [`${path}/decidedBy`]: actor
  });
  await adjustSessions(ctx, String(booking.membershipId), 1);
  const done = status === BookingStatus.COMPLETED;
  await notify(ctx, uid, done ? 'Đã hoàn thành buổi tập' : 'Bạn đã vắng buổi tập',
    `Buổi lúc ${timestamp(at)} được tính 1 buổi trong gói.`);
  await writeLog(ctx, actor, 'booking', `ghi ${done ? 'hoàn thành' : 'vắng'} buổi PT của ${await personName(ctx, uid)} lúc ${timestamp(at)} (trừ 1 buổi)`);
  return { status };
}

/** PT: confirm | reject | propose | complete | absent trên lịch của chính mình. */
export async function trainerDecide(ctx: Ctx, trainerUid: string, uid: string, id: string, body: unknown): Promise<{ status: string }> {
  const { action, reason, proposedAt } = record(body);
  const { path, booking } = await loadBooking(ctx, uid, id);
  const isStaff = (await ctx.db.get(`users/${trainerUid}/isStaff`)) === true;
  if (!isStaff || booking.trainerUid !== trainerUid) throw new HttpError(403, 'not_your_booking', 'Lịch hẹn này không phải của bạn.');

  if (action === 'complete') return recordAttendance(ctx, trainerUid, uid, id, booking, BookingStatus.COMPLETED);
  if (action === 'absent') return recordAttendance(ctx, trainerUid, uid, id, booking, BookingStatus.ABSENT);

  await ensureNotStale(ctx, uid, id, booking);
  if (action === 'confirm') return answer(ctx, trainerUid, uid, id, booking, 'confirm', '', [BookingStatus.PENDING]);

  const why = text(reason);
  if (action !== 'reject' && action !== 'propose') throw badRequest('invalid_action', 'Thao tác không hợp lệ.');
  if (!why) throw badRequest('reason_required', 'Vui lòng ghi lý do cho học viên.');
  if (action === 'reject') return answer(ctx, trainerUid, uid, id, booking, 'reject', why, HOLDING);

  if (booking.status !== BookingStatus.PENDING) throw new HttpError(409, 'booking_changed', 'Lịch hẹn đã được xử lý trước đó.');
  const membership = toMembership(String(booking.membershipId), record(await ctx.db.get(`memberships/${booking.membershipId}`)));
  const next = checkTime(ctx, proposedAt, membership.startDate, membership.endDate);
  if (next === Number(booking.scheduledAt)) throw badRequest('same_time', 'Giờ đề xuất trùng giờ hiện tại.');
  const slot = slotPath(trainerUid, next);
  await holdSlot(ctx, slot, id);
  try {
    await moveStatus(ctx, path, [BookingStatus.PENDING], BookingStatus.PROPOSED);
  } catch (error) {
    await ctx.db.remove(slot);
    throw error;
  }
  await ctx.db.update({
    [`${path}/proposedAt`]: next,
    [`${path}/reason`]: why,
    [`${path}/decidedAt`]: timestamp(ctx.now()),
    [`${path}/decidedBy`]: trainerUid,
    [slotPath(trainerUid, Number(booking.scheduledAt))]: null
  });
  await notify(ctx, uid, 'PT đề xuất giờ khác', `Đề xuất ${timestamp(next)}. Lý do: ${why}. Mở Trang chủ → PT của tôi để trả lời.`);
  await writeLog(ctx, trainerUid, 'booking',
    `đề xuất đổi lịch PT của ${await personName(ctx, uid)} từ ${timestamp(Number(booking.scheduledAt))} sang ${timestamp(next)} (lý do: ${why})`);
  return { status: BookingStatus.PROPOSED };
}

/**
 * Admin: confirm/reject khi PT không trả lời; complete/absent ghi thay;
 * revert sửa ghi nhận nhầm và trả lại buổi.
 */
export async function decideBooking(ctx: Ctx, adminUid: string, uid: string, id: string, body: unknown): Promise<{ status: string }> {
  const { action, reason } = record(body);
  const { path, booking } = await loadBooking(ctx, uid, id);

  if (action === 'complete') return recordAttendance(ctx, adminUid, uid, id, booking, BookingStatus.COMPLETED);
  if (action === 'absent') return recordAttendance(ctx, adminUid, uid, id, booking, BookingStatus.ABSENT);

  if (action === 'revert') {
    if (booking.charged !== true) throw badRequest('nothing_to_revert', 'Lịch này chưa trừ buổi nào.');
    const attended = booking.status === BookingStatus.COMPLETED || booking.status === BookingStatus.ABSENT;
    // Transaction trên cờ charged để không trả buổi hai lần.
    const tx = await ctx.db.transaction(`${path}/charged`, (current) =>
      current === null || current === undefined ? null : current === true ? false : undefined);
    if (!tx.committed || tx.value !== false) throw new HttpError(409, 'booking_changed', 'Lịch hẹn đã được xử lý trước đó.');
    if (attended) await moveStatus(ctx, path, [BookingStatus.COMPLETED, BookingStatus.ABSENT], BookingStatus.CONFIRMED);
    await adjustSessions(ctx, String(booking.membershipId), -1);
    await writeLog(ctx, adminUid, 'booking', `trả lại 1 buổi PT cho ${await personName(ctx, uid)} (lịch lúc ${timestamp(Number(booking.scheduledAt))})`);
    return { status: attended ? BookingStatus.CONFIRMED : String(booking.status) };
  }

  if (action !== 'confirm' && action !== 'reject') throw badRequest('invalid_action', 'Thao tác không hợp lệ.');
  await ensureNotStale(ctx, uid, id, booking);
  const waited = ctx.now() - (typeof booking.createdAtMillis === 'number' ? booking.createdAtMillis : 0);
  const urgent = Number(booking.scheduledAt) - ctx.now() < ADMIN_URGENT_MS;
  if (booking.status === BookingStatus.PENDING && waited < ADMIN_WAIT_MS && !urgent) {
    throw badRequest('trainer_first', 'Đang chờ PT trả lời. Admin can thiệp được sau 12 giờ hoặc khi còn dưới 3 giờ tới hẹn.');
  }
  return answer(ctx, adminUid, uid, id, booking, action, text(reason), [BookingStatus.PENDING]);
}

async function allBookings(ctx: Ctx): Promise<{ uid: string; id: string; booking: Raw }[]> {
  return Object.entries(record(await ctx.db.get('ptBookings'))).flatMap(([uid, items]) =>
    Object.entries(record(items)).map(([id, value]) => ({ uid, id, booking: record(value) })));
}

/**
 * PT nghỉ việc hoặc bị đổi: huỷ các lịch chưa diễn ra không còn đúng PT, không trừ buổi, báo hội viên.
 * App gọi sau khi admin đổi trạng thái nhân sự hoặc phân công lại PT.
 */
export async function releaseBookings(ctx: Ctx, adminUid: string): Promise<{ cancelled: number }> {
  let cancelled = 0;
  for (const { uid, id, booking } of await allBookings(ctx)) {
    if (!HOLDING.includes(String(booking.status)) || heldAt(booking) <= ctx.now()) continue;
    const trainerUid = String(booking.trainerUid);
    const membership = record(await ctx.db.get(`memberships/${booking.membershipId}`));
    const active = (await ctx.db.get(`users/${trainerUid}/isStaff`)) === true;
    const frozen = membership.status === MembershipStatus.FROZEN;
    if (active && !frozen && membership.trainerUid === trainerUid) continue;
    const path = `ptBookings/${uid}/${id}`;
    const held = heldAt(booking);
    await moveStatus(ctx, path, HOLDING, BookingStatus.CANCELLED);
    await ctx.db.update({
      [slotPath(trainerUid, held)]: null,
      [`${path}/reason`]: frozen ? 'Gói đang bảo lưu' : 'Huấn luyện viên thay đổi',
      [`${path}/decidedAt`]: timestamp(ctx.now()),
      [`${path}/decidedBy`]: adminUid
    });
    await notify(ctx, uid, 'Lịch hẹn PT đã huỷ',
      `Lịch lúc ${timestamp(held)} đã huỷ (${frozen ? 'gói bảo lưu' : 'đổi huấn luyện viên'}) và không bị trừ buổi.`);
    cancelled++;
  }
  if (cancelled > 0) {
    await writeLog(ctx, adminUid, 'booking', `huỷ ${cancelled} lịch PT sắp tới do đổi huấn luyện viên hoặc bảo lưu gói (không trừ buổi)`);
  }
  return { cancelled };
}

/** Dữ liệu cho màn "Quản lý lịch tập" của PT: chỉ lịch và học viên của chính họ. */
export async function trainerOverview(ctx: Ctx, trainerUid: string) {
  if ((await ctx.db.get(`users/${trainerUid}/isStaff`)) !== true) {
    throw new HttpError(403, 'not_trainer', 'Tài khoản này không phải huấn luyện viên.');
  }
  const mine = (await allBookings(ctx)).filter((b) => b.booking.trainerUid === trainerUid);
  await expireStale(ctx, mine);

  const memberships = Object.values(await ctx.db.queryByChild('memberships', 'trainerUid', trainerUid)).map(record);
  const names = new Map<string, string>();
  const nameOf = async (uid: string) => {
    if (!names.has(uid)) names.set(uid, String((await ctx.db.get(`users/${uid}/fullName`)) ?? '') || 'Học viên');
    return names.get(uid)!;
  };

  const students = [];
  for (const m of memberships) {
    if (m.status !== MembershipStatus.ACTIVE) continue;
    const end = parseDay(String(m.endDate ?? ''));
    if (end !== null && end < vnDay(ctx.now())) continue;
    const pkg = record(await ctx.db.get(`packages/${m.packageId}`));
    students.push({
      uid: String(m.uid),
      name: await nameOf(String(m.uid)),
      packageName: String(pkg.name ?? ''),
      sessions: typeof pkg.sessions === 'number' ? pkg.sessions : 0,
      sessionsUsed: typeof m.sessionsUsed === 'number' ? m.sessionsUsed : 0,
      endDate: String(m.endDate ?? '')
    });
  }

  const bookings = [];
  for (const { uid, id, booking } of mine) {
    bookings.push({
      uid,
      id,
      memberName: await nameOf(uid),
      scheduledAt: Number(booking.scheduledAt),
      proposedAt: Number(booking.proposedAt ?? 0),
      status: String(booking.status),
      note: String(booking.note ?? ''),
      reason: String(booking.reason ?? '')
    });
  }
  bookings.sort((a, b) => a.scheduledAt - b.scheduledAt);
  return { bookings, students };
}
