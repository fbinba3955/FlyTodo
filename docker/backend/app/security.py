"""密码哈希、Opaque Token、Fernet 加密、图片短期签名与滑动窗口限流。"""

from __future__ import annotations

import base64
import hashlib
import hmac
import secrets
import time
from collections import defaultdict, deque

from cryptography.fernet import Fernet, InvalidToken
from pwdlib import PasswordHash

_password_hasher = PasswordHash.recommended()


def hash_password(plain_password: str) -> str:
    return _password_hasher.hash(plain_password)


def verify_password(plain_password: str, password_hash: str) -> bool:
    try:
        return _password_hasher.verify(plain_password, password_hash)
    except Exception:
        return False


API_TOKEN_PREFIX = "ftk_"


def create_opaque_token() -> str:
    """生成仅返回给客户端一次的高熵会话令牌。"""
    return secrets.token_urlsafe(48)


def create_api_token() -> tuple[str, str]:
    """生成个人 API Token Key，返回 (完整明文 token, 脱敏展示前缀)。"""
    raw = f"{API_TOKEN_PREFIX}{secrets.token_urlsafe(36)}"
    prefix = f"{raw[:12]}..."
    return raw, prefix


def hash_token(token: str) -> str:
    """计算令牌 SHA-256 摘要，数据库不保存令牌明文。"""
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def _derive_fernet_key(secret: str) -> bytes:
    digest = hashlib.sha256(f"flytodo-fernet:{secret}".encode("utf-8")).digest()
    return base64.urlsafe_b64encode(digest)


def encrypt_secret(secret_key: str, plaintext: str) -> str:
    fernet = Fernet(_derive_fernet_key(secret_key))
    return fernet.encrypt(plaintext.encode("utf-8")).decode("ascii")


def decrypt_secret(secret_key: str, ciphertext: str) -> str:
    if not ciphertext:
        return ""
    fernet = Fernet(_derive_fernet_key(secret_key))
    try:
        return fernet.decrypt(ciphertext.encode("ascii")).decode("utf-8")
    except InvalidToken:
        return ""


def mask_api_key(api_key: str) -> str:
    """对返回前端的大模型 API Key 做脱敏掩码。"""
    cleaned = api_key.strip()
    if not cleaned:
        return ""
    if len(cleaned) <= 8:
        return "*" * len(cleaned)
    return f"{cleaned[:4]}****{cleaned[-4:]}"


def sign_image_url(
    secret_key: str,
    kind: str,
    target_id: str,
    variant: str,
    ttl_seconds: int = 7200,
) -> str:
    """生成带有效期的短期签名图片访问路径。"""
    exp = int(time.time()) + ttl_seconds
    payload = f"{kind}:{target_id}:{variant}:{exp}".encode("utf-8")
    key = hashlib.sha256(f"flytodo-img:{secret_key}".encode("utf-8")).digest()
    sig = hmac.new(key, payload, hashlib.sha256).hexdigest()
    return f"/api/v1/images/{kind}/{target_id}/{variant}?exp={exp}&sig={sig}"


def verify_image_signature(
    secret_key: str,
    kind: str,
    target_id: str,
    variant: str,
    exp: int,
    sig: str,
) -> bool:
    if exp < int(time.time()):
        return False
    payload = f"{kind}:{target_id}:{variant}:{exp}".encode("utf-8")
    key = hashlib.sha256(f"flytodo-img:{secret_key}".encode("utf-8")).digest()
    expected = hmac.new(key, payload, hashlib.sha256).hexdigest()
    return hmac.compare_digest(expected, sig)


class SlidingWindowRateLimiter:
    """单进程内存滑动窗口限流。"""

    def __init__(self) -> None:
        self.request_times: defaultdict[str, deque[float]] = defaultdict(deque)

    def allow(self, key: str, limit: int, window_seconds: int) -> bool:
        now = time.monotonic()
        queue = self.request_times[key]
        while queue and queue[0] <= now - window_seconds:
            queue.popleft()
        if len(queue) >= limit:
            return False
        queue.append(now)
        return True
