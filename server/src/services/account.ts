/**
 * Xóa dữ liệu cá nhân của một hội viên. GIỮ lại sổ sách của phòng tập (payments, memberships,
 * bankTransactions, activityLogs) để doanh thu không bị sai; gói còn dở và hoá đơn đang chờ bị huỷ.
 */
import { MembershipStatus, PaymentStatus } from '../domain/models.js';
import { HttpError } from '../errors.js';
import { writeLog } from './activityLog.js';
import type { Ctx } from './context.js';

/** Các node có dạng <node>/{uid}. */
const OWNED_NODES = [
  'users',
  'notifications',
  'memberWorkoutPlans',
  'memberWorkoutAttempts',
  'memberWorkoutConfirmations',
  'memberNutritionPlans',
  'bob_chat_history',
  'workoutSessions',
  'fcmTokens',
  'ptBookings',
  'inbody',
  'coaching'
];

const record = (value: unknown): Record<string, unknown> =>
  value && typeof value === 'object' ? (value as Record<string, unknown>) : {};

export async function deleteAccountData(ctx: Ctx, uid: string): Promise<void> {
  const user = record(await ctx.db.get(`users/${uid}`));
  if (user.role === 'admin' || user.isStaff === true) {
    throw new HttpError(403, 'staff_account', 'Tài khoản quản trị/nhân viên không tự xóa được. Vui lòng liên hệ phòng tập.');
  }

  const updates: Record<string, unknown> = {};
  for (const node of OWNED_NODES) updates[`${node}/${uid}`] = null;

  for (const token of Object.keys(record(await ctx.db.get(`fcmTokens/${uid}`)))) {
    updates[`fcmTokenOwners/${token}`] = null;
  }
  for (const id of Object.keys(await ctx.db.queryByChild('checkIns', 'uid', uid))) updates[`checkIns/${id}`] = null;
  for (const id of Object.keys(await ctx.db.queryByChild('complaints', 'uid', uid))) updates[`complaints/${id}`] = null;
  for (const id of Object.keys(await ctx.db.queryByChild('conversations', 'memberUid', uid))) {
    updates[`conversations/${id}`] = null;
    updates[`messages/${id}`] = null;
  }
  // Giải phóng khung giờ PT đang giữ.
  for (const [id, value] of Object.entries(record(await ctx.db.get(`ptBookings/${uid}`)))) {
    const booking = record(value);
    const slot = `ptSlots/${String(booking.trainerUid)}/${String(booking.scheduledAt)}`;
    if ((await ctx.db.get(slot)) === id) updates[slot] = null;
  }
  for (const [trainerUid, byMember] of Object.entries(record(await ctx.db.get('reviews')))) {
    if (record(byMember)[uid] !== undefined) updates[`reviews/${trainerUid}/${uid}`] = null;
  }

  const open: string[] = [MembershipStatus.PENDING, MembershipStatus.ACTIVE, MembershipStatus.FROZEN];
  for (const [id, membership] of Object.entries(await ctx.db.queryByChild('memberships', 'uid', uid))) {
    if (open.includes(String(record(membership).status))) updates[`memberships/${id}/status`] = MembershipStatus.CANCELLED;
  }
  for (const [id, payment] of Object.entries(await ctx.db.queryByChild('payments', 'uid', uid))) {
    if (record(payment).status === PaymentStatus.PENDING) updates[`payments/${id}/status`] = PaymentStatus.CANCELLED;
  }

  // Ghi log trước khi xóa hồ sơ (cần tên); lần thử lại sau khi hồ sơ đã mất thì không ghi trùng.
  if (Object.keys(user).length > 0) await writeLog(ctx, uid, 'account', 'xóa tài khoản');
  await ctx.db.update(updates);
}
