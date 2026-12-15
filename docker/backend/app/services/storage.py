"""图片存储、EXIF 方向校正、缩略图生成、安全路径解析与 LLM 图像编码。"""

from __future__ import annotations

import base64
import hashlib
import io
import logging
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from uuid import UUID, uuid4

from PIL import Image, ImageOps, UnidentifiedImageError

from app.config import settings

logger = logging.getLogger("flytodo.storage")

EVENT_THUMB_MAX_EDGE = 480
BOOK_COVER_MAX_EDGE = 1200
BOOK_COVER_THUMB_MAX_EDGE = 320


class ImageValidationError(ValueError):
    """图片校验或解析失败异常（继承自 ValueError 便于上层统一捕获）。"""


class AudioValidationError(ValueError):
    """音频校验失败异常。"""


@dataclass(frozen=True)
class StoredAudio:
    original_path: str
    mime_type: str
    file_size: int
    sha256: str
    original_filename: str


ALLOWED_AUDIO_EXT_MIME: dict[str, str] = {
    ".mp3": "audio/mpeg",
    ".wav": "audio/wav",
    ".m4a": "audio/mp4",
    ".mp4": "audio/mp4",
    ".aac": "audio/aac",
    ".ogg": "audio/ogg",
    ".oga": "audio/ogg",
    ".opus": "audio/opus",
    ".webm": "audio/webm",
    ".flac": "audio/flac",
    ".amr": "audio/amr",
}

AUDIO_MIME_TO_EXT: dict[str, str] = {
    "audio/mpeg": ".mp3",
    "audio/mp3": ".mp3",
    "audio/wav": ".wav",
    "audio/x-wav": ".wav",
    "audio/wave": ".wav",
    "audio/mp4": ".m4a",
    "audio/x-m4a": ".m4a",
    "audio/m4a": ".m4a",
    "audio/aac": ".aac",
    "audio/ogg": ".ogg",
    "audio/opus": ".opus",
    "audio/webm": ".webm",
    "audio/flac": ".flac",
    "audio/x-flac": ".flac",
    "audio/amr": ".amr",
}


@dataclass(frozen=True)
class StoredImage:
    original_path: str
    thumb_path: str
    mime_type: str
    file_size: int
    width: int
    height: int
    sha256: str
    original_filename: str


def ensure_upload_dir() -> Path:
    """确保上传根目录存在并返回其绝对路径。"""
    base = settings.upload_dir.resolve()
    base.mkdir(parents=True, exist_ok=True)
    return base


def resolve_upload_path(rel_path: str) -> Path:
    """安全解析上传目录下的相对路径，严格防止路径穿越。"""
    cleaned = (rel_path or "").strip()
    if not cleaned:
        raise ValueError("文件路径不能为空")
    if "\x00" in cleaned:
        raise ValueError("文件路径包含非法空字节")

    candidate = Path(cleaned)
    if candidate.is_absolute():
        raise ValueError("不允许使用绝对路径")

    base = ensure_upload_dir()
    resolved = (base / candidate).resolve()
    if resolved == base:
        raise ValueError("目标路径不能指向上传根目录")
    try:
        resolved.relative_to(base)
    except ValueError as exc:
        raise ValueError("检测到非法路径穿越") from exc
    return resolved


def _to_rgb_with_white_bg(img: Image.Image) -> Image.Image:
    """将含透明通道或非常规色彩模式的图片安全转换为 RGB。"""
    if img.mode == "RGB":
        return img
    if img.mode in ("RGBA", "LA") or (img.mode == "P" and "transparency" in img.info):
        rgba = img.convert("RGBA")
        background = Image.new("RGB", rgba.size, (255, 255, 255))
        background.paste(rgba, mask=rgba.split()[-1])
        return background
    return img.convert("RGB")


def _open_and_validate_image(content: bytes, max_size_mb: int) -> tuple[Image.Image, str | None, int]:
    """校验字节体积并用 Pillow 解码，返回 (校正方向后的图像, 原始格式, 原始 EXIF 方向值)。"""
    if not content:
        raise ImageValidationError("上传的图片文件为空")

    max_bytes = max(1, int(max_size_mb)) * 1024 * 1024
    if len(content) > max_bytes:
        raise ImageValidationError(f"图片体积超过限制（最大 {max_size_mb}MB）")

    try:
        with Image.open(io.BytesIO(content)) as raw_img:
            orig_format = (raw_img.format or "").upper() or None
            raw_img.load()
            exif = raw_img.getexif()
            orientation = int(exif.get(274, 1)) if exif else 1
            transposed = ImageOps.exif_transpose(raw_img)
            # 确保脱离原 BytesIO 独立持有像素数据
            transposed.load()
            result_img = transposed.copy()
    except Image.DecompressionBombError as exc:
        raise ImageValidationError("图片分辨率过大，已拒绝处理") from exc
    except (UnidentifiedImageError, OSError, ValueError) as exc:
        raise ImageValidationError("无法识别或已损坏的图片文件") from exc

    if result_img.width <= 0 or result_img.height <= 0:
        raise ImageValidationError("图片尺寸无效")

    return result_img, orig_format, orientation


def _encode_webp_thumbnail(img: Image.Image, max_edge: int, quality: int = 82) -> bytes:
    thumb = img.copy()
    if thumb.mode in ("RGBA", "LA") or (thumb.mode == "P" and "transparency" in thumb.info):
        thumb = thumb.convert("RGBA")
    elif thumb.mode != "RGB":
        thumb = thumb.convert("RGB")

    thumb.thumbnail((max_edge, max_edge), Image.Resampling.LANCZOS)
    buf = io.BytesIO()
    thumb.save(buf, format="WEBP", quality=quality, method=4)
    return buf.getvalue()


def _prepare_original_bytes(
    img: Image.Image,
    raw_content: bytes,
    orig_format: str | None,
    orientation: int,
) -> tuple[bytes, str, str]:
    """根据原图格式与色彩模式生成最终落盘原图，返回 (bytes, ext, mime_type)。"""
    needs_rewrite = orientation not in (0, 1)

    if orig_format == "JPEG" and img.mode in ("RGB", "L"):
        if not needs_rewrite:
            return raw_content, "jpg", "image/jpeg"
        buf = io.BytesIO()
        img.save(buf, format="JPEG", quality=92, optimize=True)
        return buf.getvalue(), "jpg", "image/jpeg"

    if orig_format == "PNG" and img.mode in ("RGB", "RGBA", "L", "LA", "P"):
        if not needs_rewrite:
            return raw_content, "png", "image/png"
        buf = io.BytesIO()
        img.save(buf, format="PNG", optimize=True)
        return buf.getvalue(), "png", "image/png"

    if orig_format == "WEBP" and img.mode in ("RGB", "RGBA"):
        if not needs_rewrite:
            return raw_content, "webp", "image/webp"
        buf = io.BytesIO()
        img.save(buf, format="WEBP", quality=90, method=4)
        return buf.getvalue(), "webp", "image/webp"

    # 其他格式或异常色彩模式统一转换为 RGB JPEG
    rgb_img = _to_rgb_with_white_bg(img)
    buf = io.BytesIO()
    rgb_img.save(buf, format="JPEG", quality=92, optimize=True)
    return buf.getvalue(), "jpg", "image/jpeg"


def save_event_image(
    user_id: UUID,
    content: bytes,
    filename: str,
    max_size_mb: int,
) -> StoredImage:
    """校验并保存事件原图与 480px WebP 缩略图。"""
    img, orig_format, orientation = _open_and_validate_image(content, max_size_mb)
    try:
        width, height = img.size
        orig_bytes, ext, mime_type = _prepare_original_bytes(img, content, orig_format, orientation)
        thumb_bytes = _encode_webp_thumbnail(img, EVENT_THUMB_MAX_EDGE, quality=82)
    finally:
        img.close()

    now = datetime.now(timezone.utc)
    file_id = uuid4().hex
    rel_dir = Path("events") / str(user_id) / f"{now.year:04d}" / f"{now.month:02d}"
    orig_rel = (rel_dir / f"{file_id}_orig.{ext}").as_posix()
    thumb_rel = (rel_dir / f"{file_id}_thumb.webp").as_posix()

    orig_abs = resolve_upload_path(orig_rel)
    thumb_abs = resolve_upload_path(thumb_rel)
    orig_abs.parent.mkdir(parents=True, exist_ok=True)

    try:
        orig_abs.write_bytes(orig_bytes)
        thumb_abs.write_bytes(thumb_bytes)
    except Exception:
        orig_abs.unlink(missing_ok=True)
        thumb_abs.unlink(missing_ok=True)
        raise

    clean_filename = Path(filename or "").name[:255] or f"{file_id}.{ext}"
    sha256_hex = hashlib.sha256(orig_bytes).hexdigest()

    return StoredImage(
        original_path=orig_rel,
        thumb_path=thumb_rel,
        mime_type=mime_type,
        file_size=len(orig_bytes),
        width=width,
        height=height,
        sha256=sha256_hex,
        original_filename=clean_filename,
    )


def save_book_cover(
    book_id: UUID,
    content: bytes,
    filename: str,
    max_size_mb: int | None = None,
) -> tuple[str, str]:
    """校验并保存事件簿封面原图（<= 1200px）与缩略图（<= 320px WebP）。"""
    _ = filename  # 保留参数签名以与调用方保持一致
    limit_mb = max_size_mb if max_size_mb is not None else settings.max_image_size_mb
    img, _, _ = _open_and_validate_image(content, limit_mb)
    try:
        cover_img = _to_rgb_with_white_bg(img)
        cover_img.thumbnail((BOOK_COVER_MAX_EDGE, BOOK_COVER_MAX_EDGE), Image.Resampling.LANCZOS)
        cover_buf = io.BytesIO()
        cover_img.save(cover_buf, format="JPEG", quality=88, optimize=True)
        cover_bytes = cover_buf.getvalue()

        thumb_bytes = _encode_webp_thumbnail(img, BOOK_COVER_THUMB_MAX_EDGE, quality=82)
    finally:
        img.close()

    file_id = uuid4().hex
    rel_dir = Path("books") / str(book_id)
    cover_rel = (rel_dir / f"{file_id}_cover.jpg").as_posix()
    thumb_rel = (rel_dir / f"{file_id}_thumb.webp").as_posix()

    cover_abs = resolve_upload_path(cover_rel)
    thumb_abs = resolve_upload_path(thumb_rel)
    cover_abs.parent.mkdir(parents=True, exist_ok=True)

    try:
        cover_abs.write_bytes(cover_bytes)
        thumb_abs.write_bytes(thumb_bytes)
    except Exception:
        cover_abs.unlink(missing_ok=True)
        thumb_abs.unlink(missing_ok=True)
        raise

    return cover_rel, thumb_rel


def encode_image_for_llm(rel_path: str, max_edge: int = 1536) -> tuple[str, str]:
    """读取本地原图，按 max_edge 等比缩放并编码为 JPEG Base64。"""
    abs_path = resolve_upload_path(rel_path)
    if not abs_path.is_file():
        raise FileNotFoundError(f"图片文件不存在: {rel_path}")

    edge = max(256, int(max_edge))
    with Image.open(abs_path) as raw_img:
        transposed = ImageOps.exif_transpose(raw_img)
        rgb_img = _to_rgb_with_white_bg(transposed)
        if max(rgb_img.size) > edge:
            rgb_img.thumbnail((edge, edge), Image.Resampling.LANCZOS)
        buf = io.BytesIO()
        rgb_img.save(buf, format="JPEG", quality=85, optimize=True)
        encoded = base64.b64encode(buf.getvalue()).decode("ascii")

    return "image/jpeg", encoded


def save_event_audio(
    user_id: UUID,
    content: bytes,
    filename: str,
    content_type: str | None = None,
    max_size_mb: int = 30,
) -> StoredAudio:
    """校验并持久化保存事件音频附件。"""
    if not content:
        raise AudioValidationError("上传的音频文件为空")

    limit_mb = max(30, int(max_size_mb))
    if len(content) > limit_mb * 1024 * 1024:
        raise AudioValidationError(f"音频体积超过限制（最大 {limit_mb}MB）")

    safe_name = Path((filename or "").strip()).name[:255] or "audio.mp3"
    ext = Path(safe_name).suffix.lower()
    raw_mime = (content_type or "").split(";")[0].strip().lower()

    if ext in ALLOWED_AUDIO_EXT_MIME:
        resolved_ext = ext
        resolved_mime = raw_mime if raw_mime.startswith("audio/") else ALLOWED_AUDIO_EXT_MIME[ext]
    elif raw_mime in AUDIO_MIME_TO_EXT:
        resolved_ext = AUDIO_MIME_TO_EXT[raw_mime]
        resolved_mime = raw_mime
    elif raw_mime.startswith("audio/"):
        resolved_ext = ext if ext and len(ext) <= 8 else ".audio"
        resolved_mime = raw_mime
    else:
        raise AudioValidationError("不支持的音频格式，支持 MP3/WAV/M4A/AAC/OGG/WEBM/FLAC 等常见格式")

    now = datetime.now(timezone.utc)
    file_id = uuid4().hex
    rel_dir = Path("events") / str(user_id) / f"{now.year:04d}" / f"{now.month:02d}"
    audio_rel = (rel_dir / f"{file_id}_audio{resolved_ext}").as_posix()
    audio_abs = resolve_upload_path(audio_rel)
    audio_abs.parent.mkdir(parents=True, exist_ok=True)
    audio_abs.write_bytes(content)

    return StoredAudio(
        original_path=audio_rel,
        mime_type=resolved_mime,
        file_size=len(content),
        sha256=hashlib.sha256(content).hexdigest(),
        original_filename=safe_name,
    )


def encode_audio_for_llm(
    rel_path: str,
    mime_type: str = "",
    original_filename: str = "",
    max_bytes: int = 20 * 1024 * 1024,
) -> tuple[str, str, str]:
    """读取本地音频文件并编码为 Base64，返回 (audio_format, mime_type, base64_data)。"""
    abs_path = resolve_upload_path(rel_path)
    if not abs_path.is_file():
        raise FileNotFoundError(f"音频文件不存在: {rel_path}")

    raw_bytes = abs_path.read_bytes()
    if not raw_bytes:
        raise AudioValidationError(f"音频文件为空: {rel_path}")
    if len(raw_bytes) > max_bytes:
        raise AudioValidationError(f"音频文件超过大模型单文件传输上限（{max_bytes // (1024 * 1024)}MB）")

    ext = abs_path.suffix.lower() or Path(original_filename or "").suffix.lower()
    raw_mime = (mime_type or "").split(";")[0].strip().lower()
    if not ext and raw_mime in AUDIO_MIME_TO_EXT:
        ext = AUDIO_MIME_TO_EXT[raw_mime]

    resolved_mime = raw_mime if raw_mime.startswith("audio/") else ALLOWED_AUDIO_EXT_MIME.get(ext, "audio/mpeg")
    fmt = ext.lstrip(".")
    if fmt == "mp4":
        fmt = "m4a"
    elif fmt == "oga":
        fmt = "ogg"
    elif not fmt:
        fmt = AUDIO_MIME_TO_EXT.get(resolved_mime, ".mp3").lstrip(".")

    encoded = base64.b64encode(raw_bytes).decode("ascii")
    return fmt, resolved_mime, encoded


def delete_relative_file(rel_path: str | None) -> None:
    """安全删除上传目录下的指定相对路径文件，忽略不存在与非法路径错误。"""
    if not rel_path:
        return
    try:
        target = resolve_upload_path(rel_path)
    except ValueError as exc:
        logger.warning("忽略非法删除路径 %r: %s", rel_path, exc)
        return

    try:
        target.unlink(missing_ok=True)
    except OSError as exc:
        logger.warning("删除文件失败 %s: %s", target, exc)
