/**
 * Lịch hẹn PT. Chỉ server ghi:
 * - ptBookings/{uid}/{id}              chi tiết lịch hẹn (hội viên đọc của mình, admin đọc tất cả)
 * - ptSlots/{trainerUid}/{scheduledAt} = id lịch đang giữ khung giờ đó (chặn trùng giờ bằng transaction)
 * Hội viên gửi yêu cầu (pending) → admin xác nhận (confirmed) hoặc từ chối (rejected).
 */
import { parseDay, timestamp, vnDay } from '../domain/dates.js';
import { MembershipStatus, toMembership } from '../domain/models.js';
import { badRequest, HttpError } from '../errors.js';
import { writeLog } from './activityLog.js';
import type { Ctx } from './context.js';
import { pushSafely } from './push.js';

export const BookingStatus = { PENDING: 'pending', CONFIRMED: 'confirmed', REJECTED: 'rejected', CANCELLED: 'cancelled' } as const;

const HOUR = 3_600_000;
/** Giờ bắt đầu sớm nhất / muộn nhất trong ngày (giờ VN); khớp BookingSlots.kt. */
export const FIRST_HOUR = 6;
export const LAST_HOUR = 20;
export const MAX_DAYS_AHEAD = 14;
export const MIN_LEAD_MS = HOUR;

const KEY = /^[A-Za-z0-9_-]{1,128}$/;
const HOLDING: string[] = [BookingStatus.PENDING, BookingStatus.CONFIRMED];

type Raw = Record<string, unknown>;
const record = (value: unknown): Raw => (value && typeof value === 'object' ? (value as Raw) : {});

/** Giờ trong ngày theo giờ VN (UTC+7, không có giờ mùa hè). */
const vnHour = (millis: number) => new Date(millis + 7 * HOUR).getUTCHours();

const slotPath = (trainerUid: string, at: number) => `ptSlots/${trainerUid}/${at}`;

export async function createBooking(ctx: Ctx, uid: string, body: unknown): Promise<{ bookingId: string; status: string }> {
  const { membershipId, scheduledAt, note } = record(body);
  if (typeof membershipId !== 'string' || !KEY.test(membershipId)) throw badRequest('invalid_membership', 'Gói PT không hợp lệ.');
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

  const rawMembership = record(await ctx.db.get(`memberships/${membershipId}`));
  const membership = toMembership(membershipId, rawMembership);
  if (membership.uid !== uid) throw badRequest('invalid_membership', 'Không tìm thấy gói PT của bạn.');
  const pkg = record(await ctx.db.get(`packages/${membership.packageId}`));
  if (membership.status !== MembershipStatus.ACTIVE || pkg.type !== 'pt') {
    throw badRequest('no_pt_package', 'Bạn cần gói PT đang hoạt động để đặt lịch.');
  }
  if (!KEY.test(membership.trainerUid)) throw badRequest('no_trainer', 'Gói chưa được phân công PT. Vui lòng liên hệ quầy.');
  const start = parseDay(membership.startDate);
  const end = parseDay(membership.endDate);
  if (start === null || end === null || day < start || day > end) {
    throw badRequest('outside_package', 'Ngày hẹn nằm ngoài thời hạn gói PT.');
  }

  const mine = Object.values(record(await ctx.db.get(`ptBookings/${uid}`))).map(record);
  const holding = mine.filter((b) => HOLDING.includes(String(b.status)));
  if (holding.some((b) => vnDay(Number(b.scheduledAt)) === day)) {
    throw badRequest('already_booked_day', 'Bạn đã có lịch hẹn trong ngày này.');
  }
  const sessions = typeof pkg.sessions === 'number' ? pkg.sessions : 0;
  if (sessions > 0) {
    const used = typeof rawMembership.sessionsUsed === 'number' ? rawMembership.sessionsUsed : 0;
    const upcoming = holding.filter((b) => b.membershipId === membershipId && Number(b.scheduledAt) > now).length;
    if (sessions - used - upcoming <= 0) throw badRequest('no_sessions', 'Gói PT đã hết buổi có thể đặt.');
  }

  const id = ctx.db.pushKey(`ptBookings/${uid}`);
  const slot = slotPath(membership.trainerUid, scheduledAt);
  const taken = await ctx.db.transaction(slot, (current) => (current === null || current === undefined ? id : undefined));
  if (!taken.committed || taken.value !== id) {
    throw new HttpError(409, 'slot_taken', 'Khung giờ này đã có người đặt, hãy chọn giờ khác.');
  }

  try {
    await ctx.db.update({
      [`ptBookings/${uid}/${id}`]: {
        membershipId,
        trainerUid: membership.trainerUid,
        scheduledAt,
        note: typeof note === 'string' ? note.trim().slice(0, 300) : '',
        status: BookingStatus.PENDING,
        reason: '',
        createdAt: timestamp(now),
        decidedAt: '',
        decidedBy: ''
      }
    });
  } catch (error) {
    await ctx.db.remove(slot);
    throw error;
  }
  await writeLog(ctx, uid, 'membership', `đặt lịch PT lúc ${timestamp(scheduledAt)}`);
  return { bookingId: id, status: BookingStatus.PENDING };
}

/** Đổi trạng thái bằng transaction để huỷ và duyệt cùng lúc không ghi đè nhau. */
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

export async function cancelBooking(ctx: Ctx, uid: string, id: string): Promise<{ status: string }> {
  const { path, booking } = await loadBooking(ctx, uid, id);
  const at = Number(booking.scheduledAt);
  if (at <= ctx.now()) throw badRequest('booking_passed', 'Lịch hẹn đã qua, không huỷ được.');
  await moveStatus(ctx, path, HOLDING, BookingStatus.CANCELLED);
  await ctx.db.update({
    [slotPath(String(booking.trainerUid), at)]: null,
    [`${path}/decidedAt`]: timestamp(ctx.now()),
    [`${path}/decidedBy`]: uid
  });
  await writeLog(ctx, uid, 'membership', `huỷ lịch PT lúc ${timestamp(at)}`);
  return { status: BookingStatus.CANCELLED };
}

/** Admin: confirm (chỉ lịch đang chờ) hoặc reject (từ chối yêu cầu / huỷ lịch đã xác nhận). */
export async function decideBooking(ctx: Ctx, adminUid: string, uid: string, id: string, body: unknown): Promise<{ status: string }> {
  const { action, reason } = record(body);
  if (action !== 'confirm' && action !== 'reject') throw badRequest('invalid_action', 'Thao tác không hợp lệ.');
  const text = typeof reason === 'string' ? reason.trim().slice(0, 300) : '';
  const { path, booking } = await loadBooking(ctx, uid, id);
  const at = Number(booking.scheduledAt);
  const confirm = action === 'confirm';
  if (confirm && at <= ctx.now()) throw badRequest('booking_passed', 'Lịch hẹn đã qua giờ, hãy từ chối.');

  const status = confirm ? BookingStatus.CONFIRMED : BookingStatus.REJECTED;
  await moveStatus(ctx, path, confirm ? [BookingStatus.PENDING] : HOLDING, status);

  const stamp = timestamp(ctx.now());
  const notificationId = ctx.db.pushKey(`notifications/${uid}`);
  const updates: Raw = {
    [`${path}/decidedAt`]: stamp,
    [`${path}/decidedBy`]: adminUid,
    [`${path}/reason`]: confirm ? '' : text,
    [`notifications/${uid}/${notificationId}`]: {
      title: confirm ? 'Lịch hẹn PT đã được xác nhận' : 'Lịch hẹn PT không được nhận',
      message: confirm
        ? `Hẹn gặp bạn lúc ${timestamp(at)}.`
        : `Lịch lúc ${timestamp(at)} đã bị từ chối.${text ? ` Lý do: ${text}` : ''}`,
      type: 'general',
      isRead: false,
      createdAt: stamp
    }
  };
  if (!confirm) updates[slotPath(String(booking.trainerUid), at)] = null;
  await ctx.db.update(updates);
  await pushSafely(ctx, [{ uid, id: notificationId }]);
  await writeLog(ctx, adminUid, 'membership', `${confirm ? 'xác nhận' : 'từ chối'} lịch PT lúc ${timestamp(at)}`);
  return { status };
}
