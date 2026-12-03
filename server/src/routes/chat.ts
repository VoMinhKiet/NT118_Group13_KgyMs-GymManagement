import { Router, type RequestHandler } from 'express';
import { uidOf } from '../middleware/firebaseAuth.js';
import { markRead, openConversation, sendMessage } from '../services/chat.js';
import type { Ctx } from '../services/context.js';

/** Chat hội viên ↔ PT; service tự kiểm tra người gọi thuộc cuộc trò chuyện. */
export function chatRouter(ctx: Ctx, auth: RequestHandler): Router {
  const router = Router();
  router.post('/chat/:id/open', auth, async (req, res) => {
    res.json(await openConversation(ctx, uidOf(res.locals), String(req.params.id)));
  });
  router.post('/chat/:id/messages', auth, async (req, res) => {
    res.json(await sendMessage(ctx, uidOf(res.locals), String(req.params.id), req.body));
  });
  router.post('/chat/:id/read', auth, async (req, res) => {
    res.json(await markRead(ctx, uidOf(res.locals), String(req.params.id)));
  });
  return router;
}
