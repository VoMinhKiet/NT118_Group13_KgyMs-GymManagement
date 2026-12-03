import { Router, type RequestHandler } from 'express';
import { uidOf } from '../middleware/firebaseAuth.js';
import {
  cancelBooking, createBooking, decideBooking, releaseBookings, respondProposal, trainerDecide, trainerOverview
} from '../services/bookings.js';
import type { Ctx } from '../services/context.js';

/** Hội viên: /bookings...; PT: /trainer/... (service tự kiểm tra là PT); admin: /admin/bookings... */
export function bookingsRouter(ctx: Ctx, auth: RequestHandler, admin: RequestHandler): Router {
  const router = Router();
  router.post('/bookings', auth, async (req, res) => {
    res.json(await createBooking(ctx, uidOf(res.locals), req.body));
  });
  router.post('/bookings/:id/cancel', auth, async (req, res) => {
    res.json(await cancelBooking(ctx, uidOf(res.locals), String(req.params.id)));
  });
  router.post('/bookings/:id/respond', auth, async (req, res) => {
    res.json(await respondProposal(ctx, uidOf(res.locals), String(req.params.id), req.body));
  });
  router.post('/trainer/overview', auth, async (_req, res) => {
    res.json(await trainerOverview(ctx, uidOf(res.locals)));
  });
  router.post('/trainer/bookings/:uid/:id', auth, async (req, res) => {
    res.json(await trainerDecide(ctx, uidOf(res.locals), String(req.params.uid), String(req.params.id), req.body));
  });
  router.post('/admin/bookings/release', auth, admin, async (_req, res) => {
    res.json(await releaseBookings(ctx, uidOf(res.locals)));
  });
  router.post('/admin/bookings/:uid/:id', auth, admin, async (req, res) => {
    res.json(await decideBooking(ctx, uidOf(res.locals), String(req.params.uid), String(req.params.id), req.body));
  });
  return router;
}
