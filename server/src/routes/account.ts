import { Router, type RequestHandler } from 'express';
import type { AuthVerifier } from '../db.js';
import { HttpError } from '../errors.js';
import { uidOf } from '../middleware/firebaseAuth.js';
import { deleteAccountData } from '../services/account.js';
import type { Ctx } from '../services/context.js';

/** Người dùng phải vừa nhập lại mật khẩu / chọn lại Google trong khoảng này. */
const RECENT_LOGIN_MS = 5 * 60_000;

/** POST /account/delete: người đang đăng nhập tự xóa tài khoản của mình. */
export function accountRouter(ctx: Ctx, auth: AuthVerifier, requireUser: RequestHandler): Router {
  const router = Router();

  router.post('/account/delete', requireUser, async (_req, res) => {
    const authTime = res.locals.authTime as number | undefined;
    if (!authTime || ctx.now() - authTime * 1000 > RECENT_LOGIN_MS) {
      throw new HttpError(401, 'recent_login_required', 'Vui lòng xác thực lại trước khi xóa tài khoản.');
    }
    const uid = uidOf(res.locals);
    // Xóa dữ liệu trước: nếu bước xóa đăng nhập lỗi, người dùng vẫn đăng nhập được để thử lại.
    await deleteAccountData(ctx, uid);
    await auth.deleteUser(uid);
    res.json({ deleted: true });
  });

  return router;
}
