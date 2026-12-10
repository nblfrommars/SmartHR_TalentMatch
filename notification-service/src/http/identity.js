import { unauthorized } from './errors.js';

/**
 * Xác định người gọi REST bằng access token Keycloak trong header Authorization.
 *
 * Service tự verify token (chữ ký JWKS, iss, exp) chứ không tin X-User-Id: gateway có gắn header này,
 * nhưng nếu ai đó gọi thẳng vào cổng của service thì tự gửi X-User-Id của người khác được.
 * Gateway vẫn chuyển tiếp nguyên header Authorization nên client không phải đổi gì.
 *
 * @param verifyToken hàm trả về { userId } hoặc throw khi token không hợp lệ (xem token-verifier.js)
 */
export function requireUser(verifyToken) {
  return async function requireUserMiddleware(req, _res, next) {
    const header = req.get('Authorization') ?? '';
    const match = /^Bearer\s+(\S+)$/i.exec(header);
    if (!match) return next(unauthorized('Thiếu access token (Authorization: Bearer ...)'));
    try {
      const { userId } = await verifyToken(match[1]);
      req.userId = userId;
      return next();
    } catch (err) {
      (req.log ?? console).debug?.({ err: err.message }, 'Access token không hợp lệ');
      return next(unauthorized('Access token không hợp lệ hoặc đã hết hạn'));
    }
  };
}
