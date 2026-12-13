/**
 * Chat riêng giữa hội viên và PT được phân công. Chỉ server ghi, chỉ hai người trong cuộc đọc (rules).
 * - conversations/{memberUid_trainerUid} = tên hai bên, tin cuối, readAt/{uid}
 * - messages/{conversationId}/{id}
 * Gửi được khi PT đang làm và hội viên còn gói được phân công cho PT đó; hết hạn/đổi PT thì chỉ xem lại.
 */
import { parseDay, timestamp, vnDay } from '../domain/dates.js';
import { MembershipStatus } from '../domain/models.js';
import { badRequest, HttpError } from '../errors.js';
import type { Ctx } from './context.js';

const KEY = /^[A-Za-z0-9-]{1,128}$/;
const MEDIA_PREFIX = 'https://res.cloudinary.com/lmt9bi0c/';
const MAX_TEXT = 2000;
const TYPES = ['text', 'image', 'video'];

type Raw = Record<string, unknown>;
const record = (value: unknown): Raw => (value && typeof value === 'object' ? (value as Raw) : {});

interface Pair {
  id: string;
  memberUid: string;
  trainerUid: string;
}

/** Tách mã cuộc chat và chắc chắn [uid] là một trong hai người. */
export function pairOf(uid: string, conversationId: string): Pair {
  const [memberUid, trainerUid, ...rest] = conversationId.split('_');
  if (rest.length || !KEY.test(memberUid ?? '') || !KEY.test(trainerUid ?? '') || memberUid === trainerUid) {
    throw badRequest('invalid_conversation', 'Cuộc trò chuyện không hợp lệ.');
  }
  if (uid !== memberUid && uid !== trainerUid) {
    throw new HttpError(403, 'not_participant', 'Bạn không thuộc cuộc trò chuyện này.');
  }
  return { id: conversationId, memberUid, trainerUid };
}

export async function canSend(ctx: Ctx, { memberUid, trainerUid }: Pair): Promise<boolean> {
  if ((await ctx.db.get(`users/${trainerUid}/isStaff`)) !== true) return false;
  const today = vnDay(ctx.now());
  return Object.values(await ctx.db.queryByChild('memberships', 'uid', memberUid)).map(record).some((m) => {
    if (m.status !== MembershipStatus.ACTIVE || m.trainerUid !== trainerUid) return false;
    const start = parseDay(m.startDate);
    const end = parseDay(m.endDate);
    const hasStarted = start === null ? m.startDate == null || m.startDate === '' : start <= today;
    const hasNotEnded = end === null ? m.endDate == null || m.endDate === '' : end >= today;
    return hasStarted && hasNotEnded;
  });
}

const nameOf = async (ctx: Ctx, uid: string) => String((await ctx.db.get(`users/${uid}/fullName`)) ?? '');

export async function openConversation(ctx: Ctx, uid: string, conversationId: string): Promise<{ canSend: boolean }> {
  const pair = pairOf(uid, conversationId);
  const allowed = await canSend(ctx, pair);
  const exists = Boolean(await ctx.db.get(`conversations/${pair.id}/memberUid`));
  if (!allowed && !exists) {
    throw new HttpError(403, 'chat_closed', 'Chỉ nhắn được với PT đang được phân công cho gói còn hạn.');
  }
  if (allowed) {
    const base = `conversations/${pair.id}`;
    await ctx.db.update({
      [`${base}/memberUid`]: pair.memberUid,
      [`${base}/trainerUid`]: pair.trainerUid,
      [`${base}/memberName`]: await nameOf(ctx, pair.memberUid),
      [`${base}/trainerName`]: await nameOf(ctx, pair.trainerUid)
    });
  }
  return { canSend: allowed };
}

export async function sendMessage(ctx: Ctx, uid: string, conversationId: string, body: unknown): Promise<{ messageId: string }> {
  const pair = pairOf(uid, conversationId);
  const input = record(body);
  const type = String(input.type ?? 'text');
  const text = typeof input.text === 'string' ? input.text.trim() : '';
  const url = typeof input.url === 'string' ? input.url : '';
  if (!TYPES.includes(type)) throw badRequest('invalid_type', 'Loại tin nhắn không hợp lệ.');
  if (text.length > MAX_TEXT) throw badRequest('too_long', `Tin nhắn tối đa ${MAX_TEXT} ký tự.`);
  if (type === 'text' && !text) throw badRequest('empty_message', 'Tin nhắn đang trống.');
  if (type !== 'text' && (!url.startsWith(MEDIA_PREFIX) || url.length > 500)) {
    throw badRequest('invalid_media', 'Tệp đính kèm không hợp lệ.');
  }
  if (!(await canSend(ctx, pair))) {
    throw new HttpError(403, 'chat_closed', 'Gói đã hết hạn hoặc PT đã đổi nên chỉ xem lại được tin nhắn.');
  }

  const now = ctx.now();
  const base = `conversations/${pair.id}`;
  const messageId = ctx.db.pushKey(`messages/${pair.id}`);
  const preview = type === 'image' ? '[Ảnh]' : type === 'video' ? '[Video]' : text.slice(0, 120);
  const senderName = await nameOf(ctx, uid);
  await ctx.db.update({
    [`messages/${pair.id}/${messageId}`]: {
      senderUid: uid,
      type,
      text: type === 'text' ? text : '',
      url: type === 'text' ? '' : url,
      sentAt: timestamp(now),
      createdAt: now
    },
    [`${base}/memberUid`]: pair.memberUid,
    [`${base}/trainerUid`]: pair.trainerUid,
    [`${base}/lastMessage`]: preview,
    [`${base}/lastAt`]: now,
    [`${base}/lastSenderUid`]: uid,
    [`${base}/readAt/${uid}`]: now
  });
  await pushNewMessage(ctx, uid === pair.memberUid ? pair.trainerUid : pair.memberUid, pair.id, senderName);
  return { messageId };
}

/** Đẩy FCM thẳng, không lưu vào hộp thư và không kèm nội dung tin (giữ riêng tư trên màn khoá). */
async function pushNewMessage(ctx: Ctx, to: string, conversationId: string, senderName: string) {
  try {
    const tokens = Object.keys(record(await ctx.db.get(`fcmTokens/${to}`)));
    if (!tokens.length) return;
    const { invalidTokens } = await ctx.push.send(tokens, {
      uid: to,
      notificationId: `chat_${conversationId}`,
      title: 'Tin nhắn mới',
      message: `${senderName || 'Người dùng KgyMs'} vừa nhắn cho bạn.`,
      category: 'transactions'
    });
    const updates: Raw = {};
    for (const token of invalidTokens) {
      updates[`fcmTokens/${to}/${token}`] = null;
      updates[`fcmTokenOwners/${token}`] = null;
    }
    if (invalidTokens.length) await ctx.db.update(updates);
  } catch (error) {
    ctx.logger.error(`[chat push] ${(error as Error)?.message ?? error}`);
  }
}

export async function markRead(ctx: Ctx, uid: string, conversationId: string): Promise<{ ok: true }> {
  const pair = pairOf(uid, conversationId);
  if (await ctx.db.get(`conversations/${pair.id}/memberUid`)) {
    await ctx.db.update({ [`conversations/${pair.id}/readAt/${uid}`]: ctx.now() });
  }
  return { ok: true };
}
