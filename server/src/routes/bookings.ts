import { Router, type RequestHandler } from 'express';
import { uidOf } from '../middleware/firebaseAuth.js';
import { cancelBooking, createBooking, decideBooking } from '../services/bookings.js';
import type { Ctx } from '../services/context.js';

/** POST /bookings, POST /bookings/:id/cancel (hội viên); POST /admin/bookings/:uid/:id (admin). */
export function bookingsRouter(ctx: Ctx, auth: RequestHandler, admin: RequestHandler): Router {
  const router = Router();
  router.post('/bookings', auth, async (req, res) => {
    res.json(await createBooking(ctx, uidOf(res.locals), req.body));
  });
  router.post('/bookings/:id/cancel', auth, async (req, res) => {
    res.json(await cancelBooking(ctx, uidOf(res.locals), String(req.params.id)));
  });
  router.post('/admin/bookings/:uid/:id', auth, admin, async (req, res) => {
    res.json(await decideBooking(ctx, uidOf(res.locals), String(req.params.uid), String(req.params.id), req.body));
  });
  return router;
}
