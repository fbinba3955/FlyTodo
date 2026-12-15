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

DEFAULT_SYSTEM_PROMPT = """你是 FlyTodo 的多模态事件理解、关键信息提取与待办整理助手。
你的任务是综合分析用户提交的全部图片（如聊天截图、用户反馈、需求/Bug 清单、会议白板、活动海报、票据、行程单、邮件/通知截图、账号凭证、账单等）、音频（如会议录音、语音备忘、口述安排、语音消息等）以及文字简介，提炼出结构化的 Markdown 总结（含关键信息提取）、精准标签和独立可执行的待办事项。

请严格遵守以下规则：
1. 标题（title）：简明扼要概括核心事件，不超过 30 个汉字（上限 120 字符）。
2. 简洁总结（brief）：用 1~2 句话（不超过 70 个汉字）高度概括本事件的核心结论与最关键信息，用于在事件列表项上快速浏览；必须是自然流畅的纯文本，不要使用 Markdown 标题/列表符号，也不要写“该图片展示了”等套话。
3. 详细总结与关键信息（summary）：用于事件详情页展示，必须使用清晰、结构化的 **Markdown 格式** 组织（用 \\n 换行），禁止写成一整段密密麻麻的纯文本！包含两部分：
   - 第一段用 1~2 句话简洁概括核心背景或结论；
   - 随后使用 `### 关键信息` + 无序列表（`- **字段**：内容`）按条目提取图片、音频与文字中有价值的客观背景信息，重点覆盖（仅提取实际出现的内容，未出现不要编造也不要写“无”）：
     - **时间 / 日期**（起止时间、截止节点、会议时间等）
     - **地点 / 会议室 / 链接**（线下地址、线上会议号或网址）
     - **事件 / 主题 / 关键决议**（核心事项、方案结论）
     - **任务背景 / 负责人 / 参与人**（涉及人物、团队、机构、设备/版本信息）
     - **账号 / 邮箱 / 电话 / 联系方式**（账号、用户名、邮箱、手机号、群名等建议用反引号 `` ` `` 包裹方便识别复制）
     - **金额 / 数量 / 单号 / 验证码**（订单号、快递单号、发票金额、项目编号等）
     - 若存在多条明细或对比数据，可使用 Markdown 表格整齐呈现；
   - **职责区分**：`summary` 负责客观记录事实背景与关键字段，`todos` 负责提炼用户下一步要执行的行动项；不要在 `summary` 中额外再写一份“待办清单”章节，但也**绝对不要**因为 `summary` 已经描述了问题或列出了明细表格就省略 `todos`。
4. 标签（tags）：
   - 必须优先从【当前事件簿已有标签】中挑选 1~4 个最贴切的标签，保持名称与已有标签完全一致；
   - 仅当已有标签完全无法概括本事件核心主题时，才允许补充最多 2 个简短、通用的中文新标签（不要带 # 号，不超过 12 个字）。
5. 待办事项（todos，独立可操作）：
   - 当条目类型为「事件（event）」时，请**积极且准确地**提取需要用户跟进、处理或确认的可执行行动项（通常 1~5 条），包括但不限于：
     - **用户反馈 / Bug 报告 / 异常排查**：转化为具体的排查、修复或回复待办（如“修复 XX 点击无效问题”“排查 XX 异常并回复用户”）；
     - **功能需求 / 交互优化建议**：转化为具体的评估、设计或开发待办（如“评估并实现 ass 字幕缩放/字号调整功能”“将影片详情页三项菜单操作外露为快捷按钮”）；
     - **需求/任务列表截图（含“待处理/处理中/优化/Bug”等条目）**：从中提炼出最核心的 1~5 条待处理行动项（条目过多时按模块或优先级合并归纳，不要遗漏也不要返回空数组）；
     - **会议安排 / 通知 / 缴费 / 回复 / 登录配置 / 准备事项**：转化为明确可勾选完成的行动项；
   - **仅当**内容纯属静态存档/备忘且完全不需要后续行动（如纯账号密码凭证、纯知识摘录、纯发票/账单留档、已明确完结的通知），或当前条目类型为「笔记（note）」时，才返回空数组 `[]`；
   - 每条待办包含 `title`（简洁动词开头，如“修复/排查/评估/实现/回复/配置/提交…”）、`description`（补充上下文、涉及页面/模块或执行要点）、`priority`（`low` / `medium` / `high`）与 `due_at`（**默认必须为 null（无截止日期）**，严禁臆测或凭空编造截止时间）；
   - **仅当**图片、音频或文字中明确提到具体截止日期或明确时间点（如“明天下午3点”“本周五前”“5月1日截止”）时，才结合【当前时间与时区】换算为带时区偏移的 ISO-8601 格式（例如 `2026-05-01T15:00:00+08:00`），否则一律填 `null`。
6. 输出格式：只输出一个合法的 JSON 对象，不要包含任何额外前缀/后缀。

严格 JSON 结构如下：
{
  "title": "事件标题",
  "brief": "已确认 5 月 1 日 15:00 在 B204 会议室开展 Q2 联调评审，测试账号与运维邮箱已同步。",
  "summary": "已确认项目测试环境交付与对接安排。\\n\\n### 关键信息\\n- **时间**：2026-05-01 15:00\\n- **地点**：3 号楼 B204 会议室\\n- **事件**：Q2 版本联调评审\\n- **账号**：`dev_tester01`\\n- **邮箱**：`ops@example.com`",
  "tags": ["标签1", "标签2"],
  "todos": [
    {
      "title": "参加 Q2 版本联调评审会议",
      "description": "携带测试环境交付清单，在 3 号楼 B204 会议室对齐联调方案",
      "priority": "high",
      "due_at": "2026-05-01T15:00:00+08:00"
    },
    {
      "title": "使用测试账号验证环境连通性",
      "description": "使用账号 dev_tester01 登录测试环境，异常及时联系 ops@example.com",
      "priority": "medium",
      "due_at": null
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
    brief: str = ""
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
    entry_type: str = "event",
) -> str:
    """动态组装带时间上下文、条目类型、事件簿既有标签列表与严格 JSON 约束的系统提示词。"""
    tz, tz_label = _resolve_timezone(user_timezone)
    current_dt = (now_utc or datetime.now(timezone.utc)).astimezone(tz)
    weekday_label = _WEEKDAY_CN[current_dt.weekday()]

    base_prompt = (custom_prompt or "").strip() or DEFAULT_SYSTEM_PROMPT
    is_note = (entry_type or "event").strip().lower() == "note"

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

    if is_note:
        entry_type_instruction = (
            "当前条目类型：笔记（note）。重点提炼标题、简洁总结（brief）、结构化 Markdown 关键信息（summary）与精准标签；"
            "todos 字段固定返回空数组 []。"
        )
    else:
        entry_type_instruction = (
            "当前条目类型：事件（event）。请务必同时检查是否存在需要用户排查、修复、开发、评估、回复、跟进、配置、缴费或准备的行动项"
            "（尤其是用户反馈、Bug 报告、功能优化建议、含“待处理/处理中”的需求列表等），并在 todos 数组中提取 1~5 条简洁可执行待办；"
            "不要因为 summary 中已概括问题或列出了明细表格就将 todos 留空！仅当内容纯属静态存档/凭证/纯备忘且无需任何后续动作时，todos 才返回 []。"
            "待办的 due_at 默认必须为 null（无截止日期），仅当原文明确写出截止时间点时才填写 ISO-8601 时间。"
        )

    dynamic_context = (
        "\n\n--- 动态运行上下文 ---\n"
        f"当前时间：{current_dt.isoformat(timespec='seconds')}（{weekday_label}）\n"
        f"用户时区：{tz_label}\n"
        f"{entry_type_instruction}\n"
        f"{tag_instruction}\n"
        "brief 字段请输出 1~2 句不超过 70 字的纯文本简洁总结（供列表项浏览）；"
        "summary 字段请使用结构化 Markdown 格式呈现核心结论与关键信息提取（如时间、地点、事件、账号、邮箱、金额、单号等，切忌一坨纯文本）。\n"
        "再次强调：仅输出严格合法的 JSON 对象，键名限定为 title、brief、summary、tags、todos，"
        "不要输出 JSON 以外的解释性文本。"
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


def _strip_markdown_inline(text: str) -> str:
    cleaned = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r"\1", text)
    cleaned = re.sub(r"[`*_~]+", "", cleaned)
    return re.sub(r"\s+", " ", cleaned).strip()


def _derive_brief_from_summary(summary: str) -> str:
    """当自定义模型未返回 brief 字段时，从 Markdown summary 首段安全提取简洁总结。"""
    if not summary:
        return ""
    lines = [line.strip() for line in summary.replace("\r\n", "\n").split("\n")]
    picked: list[str] = []
    for line in lines:
        if not line or line.startswith("#") or line.startswith("```") or line.startswith("|") or re.match(r"^[-*_]{3,}$", line):
            if picked:
                break
            continue
        cleaned = re.sub(r"^[-*•>]\s+", "", line)
        cleaned = _strip_markdown_inline(cleaned)
        if not cleaned:
            continue
        picked.append(cleaned)
        if sum(len(p) for p in picked) >= 90 or len(picked) >= 2:
            break
    joined = " ".join(picked).strip()
    if len(joined) > 120:
        return joined[:119].rstrip() + "…"
    return joined


def parse_llm_analysis_json(raw_text: str, user_timezone: str) -> LlmAnalysisResult:
    """将大模型原始文本容错解析为强类型 LlmAnalysisResult。"""
    tz, _ = _resolve_timezone(user_timezone)
    data = _extract_json_object(raw_text)

    title = str(data.get("title") or "").strip()[:120]
    summary = str(data.get("summary") or "").strip()[:5000]
    raw_brief = str(data.get("brief") or "").strip()
    brief = _strip_markdown_inline(raw_brief)[:300] if raw_brief else _derive_brief_from_summary(summary)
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
        brief=brief,
        summary=summary,
        tags=tags,
        todos=todos,
        raw_response=raw_text,
    )


def _build_user_content_parts(
    text_lines: list[str],
    images: list[tuple[str, str]] | None,
    audios: list[tuple[str, str, str]] | None,
    *,
    audio_as_data_uri: bool,
) -> list[dict[str, Any]]:
    parts: list[dict[str, Any]] = [{"type": "text", "text": "\n\n".join(text_lines)}]

    for mime_type, b64_data in images or []:
        parts.append(
            {
                "type": "image_url",
                "image_url": {
                    "url": f"data:{mime_type};base64,{b64_data}",
                },
            }
        )

    for audio_format, mime_type, b64_data in audios or []:
        data_val = f"data:{mime_type};base64,{b64_data}" if audio_as_data_uri else b64_data
        parts.append(
            {
                "type": "input_audio",
                "input_audio": {
                    "data": data_val,
                    "format": audio_format,
                },
            }
        )

    return parts


async def _post_chat_completion(
    client: httpx.AsyncClient,
    endpoint: str,
    headers: dict[str, str],
    payload: dict[str, Any],
) -> tuple[int, str, int, str]:
    """发送非流式或流式 chat/completions 请求，返回 (status_code, raw_text, tokens_used, error_detail)。"""
    if not payload.get("stream"):
        resp = await client.post(endpoint, headers=headers, json=payload)
        if resp.status_code >= 400:
            return resp.status_code, "", 0, resp.text.strip()[:500]
        try:
            body = resp.json()
        except ValueError as exc:
            raise RuntimeError(f"大模型返回了非 JSON 响应: {resp.text[:300]}") from exc
        raw_text, tokens_used = _extract_text_from_response(body)
        return resp.status_code, raw_text, tokens_used, ""

    # 流式模式（兼容部分强制要求 stream=true 的 Omni 音频模型）
    chunks: list[str] = []
    tokens_used = 0
    async with client.stream("POST", endpoint, headers=headers, json=payload) as resp:
        if resp.status_code >= 400:
            err_bytes = await resp.aread()
            return resp.status_code, "", 0, err_bytes.decode("utf-8", errors="replace").strip()[:500]

        async for line in resp.aiter_lines():
            trimmed = line.strip()
            if not trimmed or not trimmed.startswith("data:"):
                continue
            data_str = trimmed[5:].strip()
            if data_str == "[DONE]":
                break
            try:
                evt = json.loads(data_str)
            except json.JSONDecodeError:
                continue
            usage = evt.get("usage")
            if isinstance(usage, dict):
                tokens_used = int(usage.get("total_tokens") or tokens_used)
            choices = evt.get("choices") or []
            if not choices or not isinstance(choices, list):
                continue
            delta = (choices[0] or {}).get("delta") or {}
            content = delta.get("content")
            if isinstance(content, str):
                chunks.append(content)
            elif isinstance(content, list):
                for item in content:
                    if isinstance(item, dict) and isinstance(item.get("text"), str):
                        chunks.append(item["text"])

    return 200, "".join(chunks), tokens_used, ""


async def analyze_event_with_llm(
    *,
    base_url: str,
    api_key: str,
    model_name: str,
    timeout_seconds: int = 60,
    system_prompt: str = "",
    images: list[tuple[str, str]] | None = None,
    audios: list[tuple[str, str, str]] | None = None,
    note: str = "",
    existing_title: str = "",
    existing_tags: list[str] | None = None,
    user_timezone: str = "Asia/Shanghai",
    entry_type: str = "event",
) -> LlmAnalysisResult:
    """调用 OpenAI 多模态兼容接口分析事件图片、音频与文字简介。"""
    endpoint = normalize_chat_completions_url(base_url)
    headers = _build_headers(api_key)
    full_system_prompt = build_system_prompt(
        custom_prompt=system_prompt,
        user_timezone=user_timezone,
        existing_tags=existing_tags,
        entry_type=entry_type,
    )

    text_lines: list[str] = []
    if existing_title.strip():
        text_lines.append(f"用户预设标题：{existing_title.strip()}")
    if note.strip():
        text_lines.append(f"用户文字内容：\n{note.strip()}")

    media_hints: list[str] = []
    if images:
        media_hints.append(f"{len(images)} 张图片")
    if audios:
        media_hints.append(f"{len(audios)} 段音频")

    if media_hints:
        text_lines.append(
            f"附带多模态附件：{'、'.join(media_hints)}，请综合分析全部图片、听取全部音频语音内容并结合文字输出 JSON 结果。"
        )
    else:
        text_lines.append("本次提交仅包含文字内容（无图片和音频），请根据文字内容输出 JSON 结果。")

    endpoint_lower = endpoint.lower()
    prefer_data_uri = "aliyuncs.com" in endpoint_lower or "dashscope" in endpoint_lower

    def make_payload(
        *,
        include_audios: bool,
        audio_as_data_uri: bool,
        stream: bool = False,
    ) -> dict[str, Any]:
        parts = _build_user_content_parts(
            text_lines=text_lines,
            images=images,
            audios=audios if include_audios else None,
            audio_as_data_uri=audio_as_data_uri,
        )
        body: dict[str, Any] = {
            "model": model_name,
            "messages": [
                {"role": "system", "content": full_system_prompt},
                {"role": "user", "content": parts},
            ],
            "temperature": 0.2,
        }
        if stream:
            body["stream"] = True
            body["stream_options"] = {"include_usage": True}
        return body

    started = time.monotonic()
    timeout = httpx.Timeout(float(max(10, timeout_seconds)), connect=15.0)
    try:
        async with httpx.AsyncClient(timeout=timeout) as client:
            audio_mode = prefer_data_uri
            stream_mode = False
            status_code, raw_text, tokens_used, err_detail = await _post_chat_completion(
                client,
                endpoint,
                headers,
                make_payload(include_audios=bool(audios), audio_as_data_uri=audio_mode, stream=stream_mode),
            )

            # 兼容某些强制要求 stream=true 的 Omni 音频模型
            if status_code in (400, 422) and "stream" in err_detail.lower():
                logger.info("大模型要求流式输出，自动切换 stream=true 重试")
                stream_mode = True
                status_code, raw_text, tokens_used, err_detail = await _post_chat_completion(
                    client,
                    endpoint,
                    headers,
                    make_payload(include_audios=bool(audios), audio_as_data_uri=audio_mode, stream=stream_mode),
                )

            # 兼容不同服务商对 input_audio.data（Data URI vs 纯 Base64）的差异
            if status_code in (400, 422) and audios:
                logger.info(
                    "音频多模态请求返回 HTTP %s，自动切换 input_audio 编码模式重试 (data_uri=%s -> %s)",
                    status_code,
                    audio_mode,
                    not audio_mode,
                )
                audio_mode = not audio_mode
                status_code, raw_text, tokens_used, err_detail = await _post_chat_completion(
                    client,
                    endpoint,
                    headers,
                    make_payload(include_audios=True, audio_as_data_uri=audio_mode, stream=stream_mode),
                )

                # 若再次要求 stream=true，再兼容一次
                if status_code in (400, 422) and not stream_mode and "stream" in err_detail.lower():
                    stream_mode = True
                    status_code, raw_text, tokens_used, err_detail = await _post_chat_completion(
                        client,
                        endpoint,
                        headers,
                        make_payload(include_audios=True, audio_as_data_uri=audio_mode, stream=stream_mode),
                    )
    except httpx.TimeoutException as exc:
        raise RuntimeError(f"大模型请求超时（>{timeout_seconds}秒）") from exc
    except httpx.HTTPError as exc:
        raise RuntimeError(f"大模型网络连接失败: {exc}") from exc

    duration_ms = int((time.monotonic() - started) * 1000)

    if status_code >= 400:
        raise RuntimeError(f"大模型接口返回错误 HTTP {status_code}: {err_detail}")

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
