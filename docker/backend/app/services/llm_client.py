"""OpenAI Vision 兼容多模态大模型客户端与容错 JSON 解析。"""

from __future__ import annotations

import base64
import io
import json
import logging
import re
import time
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any
from zoneinfo import ZoneInfo

import httpx
from PIL import Image, ImageDraw

logger = logging.getLogger("flytodo.llm")

DEFAULT_SYSTEM_PROMPT = """你是 FlyTodo 的多模态事件理解与待办提取助手。
你的任务是综合分析用户提交的全部图片（如聊天截图、会议白板、活动海报、票据、行程单、文档拍照等）以及文字简介，提炼出结构化的事件摘要、精准标签和可执行待办事项。

请严格遵守以下规则：
1. 标题（title）：简明扼要概括核心事件，不超过 30 个汉字（上限 120 字符）。
2. 摘要（summary）：忠实提取图片与文字中的关键信息（人物、时间、地点、金额、重要结论、关键要求等），条理清晰，不要编造图中不存在的内容。
3. 标签（tags）：
   - 必须优先从【当前事件簿已有标签】中挑选 1~4 个最贴切的标签，保持名称与已有标签完全一致；
   - 仅当已有标签完全无法概括本事件核心主题时，才允许补充最多 2 个简短、通用的中文新标签（不要带 # 号，不超过 12 个字）。
4. 待办事项（todos）：
   - 提取明确需要用户跟进、处理、缴费、回复、参会或准备的行动项；若事件纯属记录/备忘且无行动项，可返回空数组 []；
   - 每条待办包含 title（简洁动词开头）、description（补充上下文与细节）、priority（low / medium / high）与 due_at（ISO-8601 带时区偏移时间，无明确截止时间时为 null）；
   - 结合【当前时间与时区】，将图片或文字中的相对时间（如“明天下午3点”“本周五前”“下周一”）准确换算为带时区偏移的 ISO-8601 格式（例如 2026-05-01T15:00:00+08:00）。
5. 输出格式：只输出一个合法的 JSON 对象，不要包含任何 Markdown 解释文字或额外前缀/后缀。

严格 JSON 结构如下：
{
  "title": "事件标题",
  "summary": "结构化事件摘要",
  "tags": ["标签1", "标签2"],
  "todos": [
    {
      "title": "待办标题",
      "description": "补充细节或执行要点",
      "priority": "low|medium|high",
      "due_at": "2026-05-01T15:00:00+08:00 或 null"
    }
  ]
}"""

_THINK_TAG_RE = re.compile(r"<think>.*?</think>", re.DOTALL | re.IGNORECASE)
_CODE_FENCE_RE = re.compile(r"```(?:json)?\s*(.*?)\s*```", re.DOTALL | re.IGNORECASE)

_WEEKDAY_CN = ("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")


@dataclass
class LlmTodoDraft:
    title: str
    description: str = ""
    priority: str = "medium"
    due_at: datetime | None = None


@dataclass
class LlmAnalysisResult:
    title: str = ""
    summary: str = ""
    tags: list[str] = field(default_factory=list)
    todos: list[LlmTodoDraft] = field(default_factory=list)
    tokens_used: int = 0
    duration_ms: int = 0
    raw_response: str = ""


def normalize_chat_completions_url(base_url: str) -> str:
    """规范化 OpenAI 兼容接口地址，自动拼接 /chat/completions。"""
    cleaned = (base_url or "").strip().rstrip("/")
    if not cleaned:
        raise ValueError("大模型 base_url 不能为空")
    if cleaned.endswith("/chat/completions"):
        return cleaned
    return f"{cleaned}/chat/completions"


def _build_headers(api_key: str) -> dict[str, str]:
    headers = {"Content-Type": "application/json"}
    cleaned_key = (api_key or "").strip()
    if cleaned_key:
        headers["Authorization"] = f"Bearer {cleaned_key}"
    return headers


def _resolve_timezone(tz_name: str) -> tuple[ZoneInfo, str]:
    candidate = (tz_name or "").strip() or "Asia/Shanghai"
    try:
        return ZoneInfo(candidate), candidate
    except Exception:
        return ZoneInfo("Asia/Shanghai"), "Asia/Shanghai"


def build_system_prompt(
    custom_prompt: str,
    user_timezone: str,
    existing_tags: list[str] | None = None,
    now_utc: datetime | None = None,
) -> str:
    """动态组装带时间上下文、事件簿既有标签列表与严格 JSON 约束的系统提示词。"""
    tz, tz_label = _resolve_timezone(user_timezone)
    current_dt = (now_utc or datetime.now(timezone.utc)).astimezone(tz)
    weekday_label = _WEEKDAY_CN[current_dt.weekday()]

    base_prompt = (custom_prompt or "").strip() or DEFAULT_SYSTEM_PROMPT

    cleaned_tags = [t.strip() for t in (existing_tags or []) if t and t.strip()]
    if cleaned_tags:
        tags_section = "、".join(cleaned_tags[:50])
        tag_instruction = (
            f"当前事件簿已有标签（按使用频率排序）：{tags_section}\n"
            "标签选择要求：请优先从以上已有标签中挑选 1~4 个最贴切标签（名称须保持一致）；"
            "仅当已有标签完全无法概括时，再补充最多 2 个简短新标签。"
        )
    else:
        tag_instruction = (
            "当前事件簿暂无历史标签，请提炼 1~3 个简短、通用的中文标签（不含 # 号）。"
        )

    dynamic_context = (
        "\n\n--- 动态运行上下文 ---\n"
        f"当前时间：{current_dt.isoformat(timespec='seconds')}（{weekday_label}）\n"
        f"用户时区：{tz_label}\n"
        f"{tag_instruction}\n"
        "再次强调：仅输出严格合法的 JSON 对象，键名限定为 title、summary、tags、todos，"
        "不要输出 Markdown 代码块标记以外的任何解释性文本。"
    )
    return base_prompt + dynamic_context


def _extract_text_from_response(data: dict[str, Any]) -> tuple[str, int]:
    """从 OpenAI 兼容响应 JSON 中提取文本与 token 消耗。"""
    choices = data.get("choices") or []
    if not choices or not isinstance(choices, list):
        raise ValueError("模型响应中缺少 choices 字段")

    first = choices[0] or {}
    message = first.get("message") or {}
    content = message.get("content")

    text = ""
    if isinstance(content, str):
        text = content
    elif isinstance(content, list):
        parts: list[str] = []
        for item in content:
            if isinstance(item, str):
                parts.append(item)
            elif isinstance(item, dict):
                if isinstance(item.get("text"), str):
                    parts.append(item["text"])
                elif isinstance(item.get("content"), str):
                    parts.append(item["content"])
        text = "\n".join(parts)
    elif content is not None:
        text = str(content)

    usage = data.get("usage") or {}
    tokens_used = 0
    if isinstance(usage, dict):
        total = usage.get("total_tokens")
        if isinstance(total, int) and total >= 0:
            tokens_used = total
        else:
            prompt_t = usage.get("prompt_tokens") or 0
            comp_t = usage.get("completion_tokens") or 0
            if isinstance(prompt_t, int) and isinstance(comp_t, int):
                tokens_used = max(0, prompt_t + comp_t)

    return text.strip(), tokens_used


def _extract_json_object(raw_text: str) -> dict[str, Any]:
    """容错解析模型输出的 JSON 对象（剥离思考标签、Markdown 代码块并截取首尾花括号）。"""
    cleaned = _THINK_TAG_RE.sub("", raw_text or "").strip()

    candidates: list[str] = [cleaned]

    fence_match = _CODE_FENCE_RE.search(cleaned)
    if fence_match:
        candidates.insert(0, fence_match.group(1).strip())

    start_idx = cleaned.find("{")
    end_idx = cleaned.rfind("}")
    if start_idx != -1 and end_idx != -1 and end_idx > start_idx:
        candidates.append(cleaned[start_idx : end_idx + 1].strip())

    for cand in candidates:
        if not cand:
            continue
        try:
            parsed = json.loads(cand)
            if isinstance(parsed, dict):
                return parsed
        except json.JSONDecodeError:
            continue

    raise ValueError("大模型返回内容不是有效的 JSON 对象")


def _normalize_priority(raw_priority: Any) -> str:
    val = str(raw_priority or "").strip().lower()
    if val in ("low", "medium", "high"):
        return val
    if val in ("高", "urgent", "critical", "p0", "p1", "important"):
        return "high"
    if val in ("低", "minor", "p3", "p4"):
        return "low"
    return "medium"


def _parse_due_at(raw_due: Any, tz: ZoneInfo) -> datetime | None:
    if raw_due is None:
        return None
    text = str(raw_due).strip()
    if not text or text.lower() in ("null", "none", "n/a", "无", "暂无"):
        return None

    normalized = text.replace("/", "-").replace(" ", "T", 1) if " " in text and "T" not in text else text
    if normalized.endswith("Z") or normalized.endswith("z"):
        normalized = normalized[:-1] + "+00:00"

    try:
        dt = datetime.fromisoformat(normalized)
    except ValueError:
        # 尝试只取前 10 位日期 YYYY-MM-DD
        match = re.match(r"^(\d{4}-\d{2}-\d{2})", normalized)
        if not match:
            return None
        try:
            dt = datetime.fromisoformat(match.group(1))
        except ValueError:
            return None

    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=tz)
    return dt


def _normalize_tags(raw_tags: Any) -> list[str]:
    if raw_tags is None:
        return []
    if isinstance(raw_tags, str):
        items = re.split(r"[,，、\n]+", raw_tags)
    elif isinstance(raw_tags, list):
        items = [str(item) for item in raw_tags if item is not None]
    else:
        return []

    seen: set[str] = set()
    result: list[str] = []
    for item in items:
        cleaned = item.strip().lstrip("#＃").strip()[:32]
        if not cleaned:
            continue
        key = cleaned.lower()
        if key in seen:
            continue
        seen.add(key)
        result.append(cleaned)
        if len(result) >= 6:
            break
    return result


def parse_llm_analysis_json(raw_text: str, user_timezone: str) -> LlmAnalysisResult:
    """将大模型原始文本容错解析为强类型 LlmAnalysisResult。"""
    tz, _ = _resolve_timezone(user_timezone)
    data = _extract_json_object(raw_text)

    title = str(data.get("title") or "").strip()[:120]
    summary = str(data.get("summary") or "").strip()[:5000]
    tags = _normalize_tags(data.get("tags"))

    todos: list[LlmTodoDraft] = []
    raw_todos = data.get("todos")
    if isinstance(raw_todos, list):
        for entry in raw_todos:
            if not isinstance(entry, dict):
                continue
            todo_title = str(entry.get("title") or "").strip()[:255]
            if not todo_title:
                continue
            todo_desc = str(entry.get("description") or "").strip()[:3000]
            priority = _normalize_priority(entry.get("priority"))
            due_at = _parse_due_at(entry.get("due_at"), tz)
            todos.append(
                LlmTodoDraft(
                    title=todo_title,
                    description=todo_desc,
                    priority=priority,
                    due_at=due_at,
                )
            )

    return LlmAnalysisResult(
        title=title,
        summary=summary,
        tags=tags,
        todos=todos,
        raw_response=raw_text,
    )


async def analyze_event_with_llm(
    *,
    base_url: str,
    api_key: str,
    model_name: str,
    timeout_seconds: int = 60,
    system_prompt: str = "",
    images: list[tuple[str, str]] | None = None,
    note: str = "",
    existing_title: str = "",
    existing_tags: list[str] | None = None,
    user_timezone: str = "Asia/Shanghai",
) -> LlmAnalysisResult:
    """调用 OpenAI Vision 兼容接口分析事件图片与简介。"""
    endpoint = normalize_chat_completions_url(base_url)
    headers = _build_headers(api_key)
    full_system_prompt = build_system_prompt(
        custom_prompt=system_prompt,
        user_timezone=user_timezone,
        existing_tags=existing_tags,
    )

    user_parts: list[dict[str, Any]] = []
    text_lines: list[str] = []
    if existing_title.strip():
        text_lines.append(f"用户预设标题：{existing_title.strip()}")
    if note.strip():
        text_lines.append(f"用户文字简介：\n{note.strip()}")
    if images:
        text_lines.append(f"附带图片数量：{len(images)} 张，请综合全部图片与文字内容输出 JSON 结果。")
    else:
        text_lines.append("本次提交仅包含文字内容（无图片），请根据文字内容输出 JSON 结果。")

    user_parts.append({"type": "text", "text": "\n\n".join(text_lines)})

    for mime_type, b64_data in images or []:
        user_parts.append(
            {
                "type": "image_url",
                "image_url": {
                    "url": f"data:{mime_type};base64,{b64_data}",
                },
            }
        )

    payload: dict[str, Any] = {
        "model": model_name,
        "messages": [
            {"role": "system", "content": full_system_prompt},
            {"role": "user", "content": user_parts},
        ],
        "temperature": 0.2,
    }

    started = time.monotonic()
    timeout = httpx.Timeout(float(max(10, timeout_seconds)), connect=15.0)
    try:
        async with httpx.AsyncClient(timeout=timeout) as client:
            resp = await client.post(endpoint, headers=headers, json=payload)
    except httpx.TimeoutException as exc:
        raise RuntimeError(f"大模型请求超时（>{timeout_seconds}秒）") from exc
    except httpx.HTTPError as exc:
        raise RuntimeError(f"大模型网络连接失败: {exc}") from exc

    duration_ms = int((time.monotonic() - started) * 1000)

    if resp.status_code >= 400:
        detail = resp.text.strip()[:400]
        raise RuntimeError(f"大模型接口返回错误 HTTP {resp.status_code}: {detail}")

    try:
        body = resp.json()
    except ValueError as exc:
        raise RuntimeError(f"大模型返回了非 JSON 响应: {resp.text[:300]}") from exc

    raw_text, tokens_used = _extract_text_from_response(body)
    result = parse_llm_analysis_json(raw_text, user_timezone=user_timezone)
    result.tokens_used = tokens_used
    result.duration_ms = duration_ms
    result.raw_response = raw_text
    return result


def _generate_test_vision_png_base64() -> str:
    """在内存中生成一张 128x64 带几何色块与测试标识的小 PNG 并返回 Base64。"""
    img = Image.new("RGB", (128, 64), (248, 250, 252))
    draw = ImageDraw.Draw(img)
    # 左侧蓝色块 + 中间橙色块 + 右侧绿色块
    draw.rectangle([4, 4, 42, 60], fill=(37, 99, 235))
    draw.rectangle([46, 4, 84, 60], fill=(245, 158, 11))
    draw.rectangle([88, 4, 124, 60], fill=(16, 185, 129))
    draw.text((14, 26), "OK", fill=(255, 255, 255))
    draw.text((54, 26), "AI", fill=(255, 255, 255))
    draw.text((96, 26), "GO", fill=(255, 255, 255))

    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return base64.b64encode(buf.getvalue()).decode("ascii")


async def test_llm_provider(
    base_url: str,
    api_key: str,
    model_name: str,
    timeout_seconds: int = 30,
) -> tuple[bool, int, str, str]:
    """向多模态模型发送 128x64 测试图片验证连通性，返回 (ok, duration_ms, message, sample_output)。"""
    started = time.monotonic()
    try:
        endpoint = normalize_chat_completions_url(base_url)
    except ValueError as exc:
        return False, 0, str(exc), ""

    headers = _build_headers(api_key)
    b64_png = _generate_test_vision_png_base64()

    payload: dict[str, Any] = {
        "model": model_name,
        "messages": [
            {
                "role": "user",
                "content": [
                    {
                        "type": "text",
                        "text": "这是一张连通性测试图，请用一句话简短说明你看到了哪些颜色或字母。",
                    },
                    {
                        "type": "image_url",
                        "image_url": {
                            "url": f"data:image/png;base64,{b64_png}",
                        },
                    },
                ],
            }
        ],
        "max_tokens": 80,
        "temperature": 0.0,
    }

    timeout = httpx.Timeout(float(max(10, timeout_seconds)), connect=15.0)
    try:
        async with httpx.AsyncClient(timeout=timeout) as client:
            resp = await client.post(endpoint, headers=headers, json=payload)
    except httpx.TimeoutException:
        duration_ms = int((time.monotonic() - started) * 1000)
        return False, duration_ms, f"连接超时（>{timeout_seconds}秒）", ""
    except httpx.HTTPError as exc:
        duration_ms = int((time.monotonic() - started) * 1000)
        return False, duration_ms, f"网络请求失败: {exc}", ""

    duration_ms = int((time.monotonic() - started) * 1000)
    if resp.status_code >= 400:
        detail = resp.text.strip()[:300]
        return False, duration_ms, f"接口返回 HTTP {resp.status_code}: {detail}", ""

    try:
        body = resp.json()
        sample_text, _ = _extract_text_from_response(body)
    except Exception as exc:
        return False, duration_ms, f"解析模型响应失败: {exc}", ""

    if not sample_text:
        return False, duration_ms, "模型返回了空内容", ""

    return True, duration_ms, "连接成功，多模态视觉接口响应正常", sample_text[:300]
