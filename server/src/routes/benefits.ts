import { Router, type RequestHandler } from 'express';
import { uidOf } from '../middleware/firebaseAuth.js';
import { addInbody, addProgress, getCoaching, listInbody, savePlan, setFreeze } from '../services/benefits.js';
import type { Ctx } from '../services/context.js';

/** Quyền lợi gói: InBody, giáo án/tiến độ (hội viên và PT); bảo lưu, nhập InBody (admin). */
export function benefitsRouter(ctx: Ctx, auth: RequestHandler, admin: RequestHandler): Router {
  const router = Router();
  router.post('/inbody', auth, async (_req, res) => {
    res.json(await listInbody(ctx, uidOf(res.locals)));
  });
  router.post('/coaching/:id/get', auth, async (req, res) => {
    res.json(await getCoaching(ctx, uidOf(res.locals), String(req.params.id)));
  });
  router.post('/coaching/:id/plan', auth, async (req, res) => {
    res.json(await savePlan(ctx, uidOf(res.locals), String(req.params.id), req.body));
  });
  router.post('/coaching/:id/progress', auth, async (req, res) => {
    res.json(await addProgress(ctx, uidOf(res.locals), String(req.params.id), req.body));
  });
  router.post('/admin/memberships/:id/freeze', auth, admin, async (req, res) => {
    res.json(await setFreeze(ctx, uidOf(res.locals), String(req.params.id), req.body));
  });
  router.post('/admin/inbody/:uid/list', auth, admin, async (req, res) => {
    res.json(await listInbody(ctx, String(req.params.uid)));
  });
  router.post('/admin/inbody/:uid', auth, admin, async (req, res) => {
    res.json(await addInbody(ctx, uidOf(res.locals), String(req.params.uid), req.body));
  });
  return router;
}
