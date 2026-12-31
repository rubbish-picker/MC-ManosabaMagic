#!/usr/bin/env python3
import json
import math
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple


CACHE_PATH = Path(__file__).resolve().parent / "anan_command_cache.json"
CACHE_PATH.parent.mkdir(parents=True, exist_ok=True)
CACHE_FILE_ENCODING = "utf-8"
_LOCAL_EMBEDDER = None
_LOCAL_EMBEDDER_KEY = None


def log(msg: str) -> None:
    print(f"[anan-python] {msg}", file=sys.stderr)


def normalize_text(text: str) -> str:
    return (text or "").strip().lower()


def strip_lone_surrogates(text: str) -> str:
    if not isinstance(text, str):
        return str(text)
    return "".join(ch for ch in text if not (0xD800 <= ord(ch) <= 0xDFFF))


def sanitize_json_value(value: Any) -> Any:
    if isinstance(value, str):
        return strip_lone_surrogates(value)
    if isinstance(value, list):
        return [sanitize_json_value(v) for v in value]
    if isinstance(value, dict):
        return {str(k): sanitize_json_value(v) for k, v in value.items()}
    return value


def strip_code_fence(text: str) -> str:
    raw = (text or "").strip()
    if raw.startswith("```"):
        raw = re.sub(r"^```[a-zA-Z0-9]*\n?", "", raw)
        raw = re.sub(r"\n?```$", "", raw)
    return raw.strip()


def cosine(a: List[float], b: List[float]) -> float:
    if not a or not b or len(a) != len(b):
        return 0.0
    dot = 0.0
    na = 0.0
    nb = 0.0
    for i in range(len(a)):
        va = float(a[i])
        vb = float(b[i])
        dot += va * vb
        na += va * va
        nb += vb * vb
    if na <= 1e-12 or nb <= 1e-12:
        return 0.0
    return dot / (math.sqrt(na) * math.sqrt(nb))


def normalize_vector(v: List[float]) -> List[float]:
    if not v:
        return []
    norm = math.sqrt(sum(float(x) * float(x) for x in v))
    if norm <= 1e-12:
        return [0.0 for _ in v]
    return [float(x) / norm for x in v]


def ensure_embedding_endpoint(base_url: str) -> str:
    url = (base_url or "").strip()
    if not url:
        return "https://api.openai.com/v1/embeddings"
    if url.endswith("/responses"):
        return url[:-len("/responses")] + "/embeddings"
    return url


def api_post_json(endpoint: str, api_key: str, body: Dict[str, Any], timeout_sec: int) -> Dict[str, Any]:
    endpoint_text = (endpoint or "").strip().lower()
    headers = {
        "Content-Type": "application/json",
        "Authorization": f"Bearer {api_key}",
    }
    # OpenRouter commonly expects app-identifying headers.
    if "openrouter.ai" in endpoint_text:
        headers["HTTP-Referer"] = "https://localhost"
        headers["X-Title"] = "manosabamagic-anan"

    safe_body = sanitize_json_value(body)
    req = urllib.request.Request(
        endpoint,
        data=json.dumps(safe_body, ensure_ascii=False).encode("utf-8"),
        headers=headers,
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=max(1, timeout_sec)) as resp:
        return json.loads(resp.read().decode("utf-8"))


def format_http_error(ex: urllib.error.HTTPError) -> str:
    body = ""
    try:
        raw = ex.read()
        if raw:
            body = raw.decode("utf-8", errors="replace")
    except Exception:
        body = ""
    summary = f"HTTP {ex.code} {ex.reason}"
    if body:
        return f"{summary} body={body}"
    return summary


def is_chat_completions_endpoint(endpoint: str) -> bool:
    lowered = (endpoint or "").strip().lower()
    return "/chat/completions" in lowered


def extract_chat_content(payload: Dict[str, Any]) -> str:
    choices = payload.get("choices", [])
    if not isinstance(choices, list) or not choices:
        return ""
    first = choices[0] if isinstance(choices[0], dict) else {}
    message = first.get("message", {}) if isinstance(first, dict) else {}
    content = message.get("content", "") if isinstance(message, dict) else ""
    if isinstance(content, str):
        return content
    if isinstance(content, list):
        parts: List[str] = []
        for item in content:
            if isinstance(item, dict):
                text = item.get("text")
                if isinstance(text, str):
                    parts.append(text)
        return "".join(parts).strip()
    return ""


def build_function_guide(available_functions: List[Dict[str, Any]], include_params: bool) -> str:
    lines: List[str] = []
    for fn in available_functions:
        if not isinstance(fn, dict):
            continue
        name = str(fn.get("name", "")).strip()
        if not name:
            continue
        desc = str(fn.get("description", "")).strip()
        lines.append(f"- method_name: {name}")
        lines.append(f"  method_description: {desc or 'no description'}")
        if not include_params:
            continue
        params = fn.get("parameters", {})
        if isinstance(params, dict) and params:
            lines.append("  parameters:")
            for key, meaning in params.items():
                k = str(key).strip()
                if not k:
                    continue
                m = str(meaning).strip() or "no description"
                lines.append(f"    - parameter_name: {k}")
                lines.append(f"      parameter_meaning: {m}")
    if not lines:
        return "No functions available."
    return "\n".join(lines)


def call_embedding(text: str, req: Dict[str, Any]) -> Tuple[bool, List[float], str]:
    provider = str(req.get("embedding_provider", "auto")).strip().lower()
    if provider not in ("auto", "remote", "local"):
        provider = "auto"

    if provider in ("auto", "local"):
        ok, vec, msg = call_embedding_local(text, req)
        if ok:
            return ok, vec, "local"
        if provider == "local":
            return False, [], msg
        log(f"local embedding unavailable, fallback remote: {msg}")

    return call_embedding_remote(text, req)


def call_embedding_remote(text: str, req: Dict[str, Any]) -> Tuple[bool, List[float], str]:
    api_key = str(req.get("embedding_api_key", "")).strip()
    if not api_key:
        # Backward-compatible fallback if user only configured llm api key.
        api_key = str(req.get("llm_api_key", "")).strip()
    if not api_key:
        return False, [], "embedding_api_key missing (and llm_api_key fallback missing)"

    model = str(req.get("embedding_model", "text-embedding-3-small")).strip() or "text-embedding-3-small"
    endpoint = ensure_embedding_endpoint(str(req.get("embedding_base_url", "https://api.openai.com/v1/embeddings")))
    timeout_sec = max(1, int(req.get("llm_timeout_sec", 8)))

    body = {
        "model": model,
        "input": text
    }
    try:
        payload = api_post_json(endpoint, api_key, body, timeout_sec)
        data = payload.get("data", [])
        if not isinstance(data, list) or not data:
            return False, [], "embedding response missing data"
        embedding = data[0].get("embedding", [])
        if not isinstance(embedding, list) or not embedding:
            return False, [], "embedding missing vector"
        vec = normalize_vector([float(x) for x in embedding])
        return True, vec, "remote"
    except urllib.error.HTTPError as ex:
        return False, [], f"embedding request failed: {format_http_error(ex)}"
    except (urllib.error.URLError, TimeoutError) as ex:
        return False, [], f"embedding request failed: {ex}"
    except Exception as ex:
        return False, [], f"embedding parse failed: {ex}"


def call_embedding_local(text: str, req: Dict[str, Any]) -> Tuple[bool, List[float], str]:
    global _LOCAL_EMBEDDER, _LOCAL_EMBEDDER_KEY

    model_name = str(
        req.get("local_embedding_model", "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2")
    ).strip()
    device = str(req.get("local_embedding_device", "cpu")).strip() or "cpu"
    if not model_name:
        return False, [], "local_embedding_model missing"

    try:
        if _LOCAL_EMBEDDER is None or _LOCAL_EMBEDDER_KEY != (model_name, device):
            from sentence_transformers import SentenceTransformer  # type: ignore
            _LOCAL_EMBEDDER = SentenceTransformer(model_name, device=device)
            _LOCAL_EMBEDDER_KEY = (model_name, device)
            log(f"local embedding model loaded: {model_name} ({device})")

        vec = _LOCAL_EMBEDDER.encode(
            text,
            normalize_embeddings=True
        )
        if vec is None:
            return False, [], "local embedding returned none"
        if hasattr(vec, "tolist"):
            vec = vec.tolist()
        if not isinstance(vec, list) or not vec:
            return False, [], "local embedding empty"
        return True, normalize_vector([float(x) for x in vec]), "ok"
    except ModuleNotFoundError as ex:
        return False, [], (
            "local embedding dependency missing: "
            f"{ex}. Install with: pip install sentence-transformers torch"
        )
    except Exception as ex:
        return False, [], f"local embedding failed: {ex}"


def call_llm(text: str, available_functions: List[Dict[str, Any]], req: Dict[str, Any]) -> Dict[str, Any]:
    api_key = str(req.get("llm_api_key", "")).strip()
    if not api_key:
        return {
            "ok": False,
            "source": "llm_error",
            "confidence": 0.0,
            "function_calls": [],
            "message": "llm_api_key missing"
        }

    model = str(req.get("llm_model", "gpt-4.1-mini")).strip() or "gpt-4.1-mini"
    endpoint = str(req.get("llm_base_url", "https://api.openai.com/v1/responses")).strip()
    timeout_sec = max(1, int(req.get("llm_timeout_sec", 8)))
    temperature = max(0.0, min(2.0, float(req.get("llm_temperature", 0.7))))
    require_function_args = bool(req.get("require_function_args", False))
    llm_accept_threshold = max(0.0, min(1.0, float(req.get("llm_conf_threshold", 0.75))))

    function_guide = build_function_guide(
        sanitize_json_value(available_functions),
        include_params=require_function_args
    )
    if require_function_args:
        system_prompt = (
            "你是一个“言灵”技能实现器，负责将用户的自然语言指令转换为技能函数调用。\n"
            "你要尽可能从可用函数列表中找到最符合用户意图的函数，即使函数和用户使用了不同的语言。\n"
            "请默认用户这句技能是对周围所有人说的。你施加技能的对象是周围所有人。\n"
            "Output ONLY compact JSON with keys: confidence (0-1), function_calls (array).\n"
            "Each function call must be: {\"name\": string, \"args\": object<string,string>}.\n"
            "Rules:\n"
            "- Use only method_name values listed below.\n"
            "- function_calls must be the exact execution order; if multiple steps are needed, split into an ordered sequence.\n"
            "- Do not invent any parameter outside the listed parameter_name set for that method.\n"
            f"- Only results with confidence >= {llm_accept_threshold:.2f} will be accepted by the caller.\n"
            "- If confidence is low or mapping is ambiguous, return low confidence and an empty function_calls array.\n"
            "Example (multi-step, ordered):\n"
            "User says: \"让周围人先变慢，再虚弱一会儿。\"\n"
            "Output: "
            "{\"confidence\":0.92,\"function_calls\":["
            "{\"name\":\"apply_slow_field\",\"args\":{\"field_radius\":\"10\"}},"
            "{\"name\":\"apply_weakness_field\",\"args\":{\"field_duration_ticks\":\"120\"}}]}\n"
            "Method catalog:\n"
            f"{function_guide}"
        )
    else:
        system_prompt = (
            "你是一个“言灵”技能实现器，负责将用户的自然语言指令转换为技能函数调用。\n"
            "你要尽可能从可用函数列表中找到最符合用户意图的函数，即使函数和用户使用了不同的语言。\n"
            "请默认用户这句技能是对周围所有人说的。你施加技能的对象是周围所有人。\n"
            "Output ONLY compact JSON with keys: confidence (0-1), function_calls (array).\n"
            "Each function call must be: {\"name\": string}.\n"
            "Rules:\n"
            "- Use only method_name values listed below.\n"
            "- Do not output any parameters or args fields.\n"
            "- function_calls must be the exact execution order; if multiple steps are needed, split into an ordered sequence.\n"
            f"- Only results with confidence >= {llm_accept_threshold:.2f} will be accepted by the caller.\n"
            "- If confidence is low or mapping is ambiguous, return low confidence and an empty function_calls array.\n"
            "Example (multi-step, ordered):\n"
            "User says: \"让周围人先变慢，再虚弱一会儿。\"\n"
            "Output: "
            "{\"confidence\":0.92,\"function_calls\":["
            "{\"name\":\"apply_slow_field\"},"
            "{\"name\":\"apply_weakness_field\"}]}\n"
            "Method catalog:\n"
            f"{function_guide}"
        )
    system_prompt = strip_lone_surrogates(system_prompt)
    log(f"llm system prompt:\n{system_prompt}")
    user_payload = {
        "instruction_text": strip_lone_surrogates(text),
    }
    user_payload = sanitize_json_value(user_payload)
    log(f"llm user payload: {json.dumps(user_payload, ensure_ascii=False)}")
    is_chat_endpoint = is_chat_completions_endpoint(endpoint)
    if is_chat_endpoint:
        req_body = {
            "model": model,
            "messages": [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": json.dumps(user_payload, ensure_ascii=False)}
            ],
            "response_format": {"type": "json_object"},
            "temperature": temperature
        }
    else:
        req_body = {
            "model": model,
            "input": [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": json.dumps(user_payload, ensure_ascii=False)}
            ],
            "temperature": temperature,
            "text": {"format": {"type": "text"}}
        }
    log(f"llm endpoint: {endpoint}")
    log(f"llm request body: {json.dumps(req_body, ensure_ascii=False)}")

    try:
        payload = api_post_json(endpoint, api_key, req_body, timeout_sec)
        output_text = extract_chat_content(payload) if is_chat_endpoint else payload.get("output_text", "")
        if not isinstance(output_text, str):
            output_text = json.dumps(output_text, ensure_ascii=False)
        log(f"llm raw output: {output_text}")
        candidate = json.loads(strip_code_fence(output_text))
        confidence = float(candidate.get("confidence", 0.0))
        function_calls = candidate.get("function_calls", [])
        if not isinstance(function_calls, list):
            function_calls = []
        return {
            "ok": True,
            "source": "llm",
            "confidence": max(0.0, min(1.0, confidence)),
            "function_calls": function_calls,
            "message": "ok"
        }
    except urllib.error.HTTPError as ex:
        return {
            "ok": False,
            "source": "llm_error",
            "confidence": 0.0,
            "function_calls": [],
            "message": f"llm request failed: {format_http_error(ex)}"
        }
    except (urllib.error.URLError, TimeoutError) as ex:
        return {
            "ok": False,
            "source": "llm_error",
            "confidence": 0.0,
            "function_calls": [],
            "message": f"llm request failed: {ex}"
        }
    except Exception as ex:
        return {
            "ok": False,
            "source": "llm_error",
            "confidence": 0.0,
            "function_calls": [],
            "message": f"llm parse failed: {ex}"
        }


def format_witch_review_message_line(msg: Dict[str, Any], phase: str) -> str:
    message_id = msg.get("id", "")
    game_time = msg.get("game_time", "")
    speaker = str(msg.get("speaker_name", "")).strip() or "unknown"
    role = str(msg.get("speaker_role", "")).strip() or "unknown"
    text = str(msg.get("text_heard_by_listener", msg.get("raw_text", ""))).strip()
    return f"[{phase} id={message_id} t={game_time} speaker={speaker}/{role}] {text}"


def build_witch_review_transcript(
        context_only_messages: List[Any],
        new_messages_to_settle: List[Any],
        provided: Any) -> Dict[str, Any]:
    if isinstance(provided, dict):
        history = provided.get("history_context", [])
        current = provided.get("new_settlement", [])
        if isinstance(history, list) and isinstance(current, list):
            return {
                "order": str(provided.get("order", "chronological")),
                "listener_scope": str(provided.get("listener_scope", "only messages this listener heard")),
                "history_context": [str(line) for line in history],
                "new_settlement": [str(line) for line in current],
            }

    history_lines: List[str] = []
    for msg in context_only_messages:
        if isinstance(msg, dict):
            history_lines.append(format_witch_review_message_line(msg, "context"))

    current_lines: List[str] = []
    for msg in new_messages_to_settle:
        if isinstance(msg, dict):
            current_lines.append(format_witch_review_message_line(msg, "settle"))

    return {
        "order": "chronological",
        "listener_scope": "only messages this listener heard",
        "history_context": history_lines,
        "new_settlement": current_lines,
    }


def call_witch_factor_review(req: Dict[str, Any]) -> Dict[str, Any]:
    api_key = str(req.get("llm_api_key", "")).strip()
    if not api_key:
        return {
            "ok": False,
            "source": "witch_factor_llm_error",
            "confidence": 0.0,
            "delta": 0,
            "reason": "llm_api_key missing",
            "matched_trauma_tags": [],
            "evidence_message_ids": [],
            "message": "llm_api_key missing",
        }

    model = str(req.get("llm_model", "gpt-4.1-mini")).strip() or "gpt-4.1-mini"
    endpoint = str(req.get("llm_base_url", "https://api.openai.com/v1/responses")).strip()
    timeout_sec = max(1, int(req.get("llm_timeout_sec", 8)))
    temperature = max(0.0, min(2.0, float(req.get("llm_temperature", 0.2))))
    confidence_threshold = max(0.0, min(1.0, float(req.get("confidence_threshold", 0.68))))
    listener = req.get("listener", {})
    if not isinstance(listener, dict):
        listener = {}
    context_messages = req.get("context_messages", [])
    if not isinstance(context_messages, list):
        context_messages = []
    new_messages_to_settle = req.get("new_messages_to_settle", [])
    if not isinstance(new_messages_to_settle, list):
        new_messages_to_settle = [msg for msg in context_messages if isinstance(msg, dict) and bool(msg.get("to_settle", False))]
    context_only_messages = req.get("context_only_messages", [])
    if not isinstance(context_only_messages, list):
        context_only_messages = [msg for msg in context_messages if isinstance(msg, dict) and not bool(msg.get("to_settle", False))]
    review_scope = req.get("review_scope", {})
    if not isinstance(review_scope, dict):
        review_scope = {}
    settlement_message_ids = req.get("settlement_message_ids", [])
    if not isinstance(settlement_message_ids, list):
        settlement_message_ids = []
    settlement_id_set = set()
    for item in settlement_message_ids:
        try:
            settlement_id_set.add(int(item))
        except Exception:
            pass
    conversation_transcript = build_witch_review_transcript(
        context_only_messages,
        new_messages_to_settle,
        req.get("conversation_transcript_for_model", {}),
    )

    system_prompt = (
        "你是 ManosabaMagic 的 RP 魔女化结算器。输入是一位 listener 实际听到的局部剧情案卷，"
        "目标是评估本轮新增剧情对这位 listener 的魔女化影响。\n"
        "阅读顺序：先读 conversation_transcript_for_model.history_context 理解最近故事、讽刺、指代、关系与情绪铺垫，"
        "再读 conversation_transcript_for_model.new_settlement 评估本轮新增影响；结构化消息用于核对 id、位置、时间和原文。\n"
        "结算范围：只结算 settlement_message_ids 中的新增消息；历史上下文只解释本轮含义。"
        "判定对象只有 listener，按 listener 的角色设定、创伤摘要、当前魔女化分数和阶段评估。\n"
        "表达形式本身不是豁免或触发理由；文字交流、笔谈和【】内容都按角色交流意图理解。\n"
        "升高来自创伤被命中、恐惧被强化、危险关系推进或角色核心伤口被揭开。"
        "降低来自明确安抚、理解、获得安全感、创伤被正面处理，幅度通常很小。"
        "同一段同时包含刺激和安慰时，按整体风险结算，安慰只作为抵消因素。\n"
        "证据 id 来自 new_messages_to_settle；历史线索可写进 reason 但不作为 evidence_message_ids。\n"
        "把握不足时使用 delta=0 和较低 confidence。\n"
        "输出必须是紧凑 JSON，不要解释，不要 Markdown。\n"
        "JSON keys: delta(integer), confidence(0-1), reason(string), "
        "matched_trauma_tags(array of string), evidence_message_ids(array of integer).\n"
        "delta 建议范围：严重触发 +4 到 +8，轻微触发 +1 到 +3；明确治疗 -1 到 -2；无关 0。\n"
        f"调用方只有 confidence >= {confidence_threshold:.2f} 才会应用 delta。"
    )
    user_payload = sanitize_json_value({
        "review_schema_version": req.get("review_schema_version", "rp_witch_review_v1"),
        "listener": listener,
        "review_scope": review_scope,
        "settlement_message_ids": settlement_message_ids,
        "conversation_transcript_for_model": conversation_transcript,
        "new_messages_to_settle": new_messages_to_settle,
        "context_only_messages": context_only_messages,
        "all_heard_messages_for_reference": context_messages,
    })
    is_chat_endpoint = is_chat_completions_endpoint(endpoint)
    if is_chat_endpoint:
        body = {
            "model": model,
            "messages": [
                {"role": "system", "content": strip_lone_surrogates(system_prompt)},
                {"role": "user", "content": json.dumps(user_payload, ensure_ascii=False)},
            ],
            "response_format": {"type": "json_object"},
            "temperature": temperature,
        }
    else:
        body = {
            "model": model,
            "input": [
                {"role": "system", "content": strip_lone_surrogates(system_prompt)},
                {"role": "user", "content": json.dumps(user_payload, ensure_ascii=False)},
            ],
            "temperature": temperature,
            "text": {"format": {"type": "text"}},
        }
    log(f"witch factor review listener={listener.get('name', '')} messages={settlement_message_ids}")
    try:
        payload = api_post_json(endpoint, api_key, body, timeout_sec)
        output_text = extract_chat_content(payload) if is_chat_endpoint else payload.get("output_text", "")
        if not isinstance(output_text, str):
            output_text = json.dumps(output_text, ensure_ascii=False)
        candidate = json.loads(strip_code_fence(output_text))
        delta = int(candidate.get("delta", 0))
        confidence = max(0.0, min(1.0, float(candidate.get("confidence", 0.0))))
        reason = str(candidate.get("reason", "")).strip()
        tags = candidate.get("matched_trauma_tags", [])
        evidence = candidate.get("evidence_message_ids", [])
        if not isinstance(tags, list):
            tags = []
        if not isinstance(evidence, list):
            evidence = []
        clean_evidence: List[int] = []
        for item in evidence:
            try:
                evidence_id = int(item)
                if evidence_id in settlement_id_set:
                    clean_evidence.append(evidence_id)
            except Exception:
                pass
        if delta != 0 and not clean_evidence:
            confidence = min(confidence, max(0.0, confidence_threshold - 0.01))
        return {
            "ok": True,
            "source": "witch_factor_llm",
            "confidence": confidence,
            "delta": delta,
            "reason": reason,
            "matched_trauma_tags": [str(x) for x in tags],
            "evidence_message_ids": clean_evidence,
            "message": "ok",
        }
    except urllib.error.HTTPError as ex:
        message = f"llm request failed: {format_http_error(ex)}"
    except (urllib.error.URLError, TimeoutError) as ex:
        message = f"llm request failed: {ex}"
    except Exception as ex:
        message = f"llm parse failed: {ex}"
    return {
        "ok": False,
        "source": "witch_factor_llm_error",
        "confidence": 0.0,
        "delta": 0,
        "reason": message,
        "matched_trauma_tags": [],
        "evidence_message_ids": [],
        "message": message,
    }


def sanitize_function_calls(
        calls: List[Dict[str, Any]],
        available_functions: List[Dict[str, Any]],
        require_function_args: bool) -> List[Dict[str, Any]]:
    allowed_params_by_name: Dict[str, set] = {}
    for fn in available_functions:
        if not isinstance(fn, dict):
            continue
        name = fn.get("name")
        if not isinstance(name, str):
            continue
        params = fn.get("parameters", {})
        if isinstance(params, dict):
            allowed_params_by_name[name] = {str(k) for k in params.keys()}
        else:
            allowed_params_by_name[name] = set()
    out: List[Dict[str, Any]] = []
    for item in calls:
        if not isinstance(item, dict):
            continue
        name = item.get("name")
        if not isinstance(name, str) or name not in allowed_params_by_name:
            continue
        if not require_function_args:
            out.append({"name": name})
            continue
        args_raw = item.get("args", {})
        if not isinstance(args_raw, dict):
            args_raw = {}
        allowed_params = allowed_params_by_name.get(name, set())
        args = {str(k): str(v) for k, v in args_raw.items() if str(k) in allowed_params}
        out.append({"name": name, "args": args})
    return out


def load_cache() -> Dict[str, Any]:
    if not CACHE_PATH.exists():
        return {"version": 3, "buckets": {}}
    try:
        with CACHE_PATH.open("r", encoding=CACHE_FILE_ENCODING) as f:
            data = json.load(f)
        if not isinstance(data, dict):
            return {"version": 3, "buckets": {}}

        # Backward-compatible upgrade from old map format.
        if "entries" not in data and isinstance(data.get("map"), dict):
            entries: List[Dict[str, Any]] = []
            for text, v in data["map"].items():
                if not isinstance(v, dict):
                    continue
                calls = v.get("function_calls", [])
                if not isinstance(calls, list) or not calls:
                    continue
                entries.append({
                    "text": str(text),
                    "embedding": [],
                    "function_calls": calls,
                    "confidence": float(v.get("confidence", 0.0)),
                    "updated_at": int(v.get("updated_at", 0))
                })
            return {"version": 3, "buckets": {"legacy": entries}}

        if isinstance(data.get("buckets"), dict):
            buckets = {}
            for key, value in data["buckets"].items():
                if not isinstance(key, str):
                    continue
                if not isinstance(value, list):
                    continue
                buckets[key] = value
            return {"version": 3, "buckets": buckets}

        entries = data.get("entries", [])
        if not isinstance(entries, list):
            entries = []
        return {"version": 3, "buckets": {"legacy": entries}}
    except Exception as ex:
        log(f"load cache failed: {ex}")
        return {"version": 3, "buckets": {}}


def save_cache(cache: Dict[str, Any]) -> None:
    with CACHE_PATH.open("w", encoding=CACHE_FILE_ENCODING) as f:
        json.dump(cache, f, ensure_ascii=False, indent=2)
    buckets = cache.get("buckets", {})
    bucket_count = len(buckets) if isinstance(buckets, dict) else 0
    entry_count = 0
    if isinstance(buckets, dict):
        for entries in buckets.values():
            if isinstance(entries, list):
                entry_count += len(entries)
    log(f"cache saved: path={CACHE_PATH} buckets={bucket_count} entries={entry_count}")


def find_exact_entry(text: str, entries: List[Dict[str, Any]]) -> Optional[Dict[str, Any]]:
    for entry in entries:
        if not isinstance(entry, dict):
            continue
        if normalize_text(str(entry.get("text", ""))) == text:
            return entry
    return None


def find_exact_entry_all_buckets(text: str, buckets: Dict[str, List[Dict[str, Any]]]) -> Optional[Dict[str, Any]]:
    for entries in buckets.values():
        if not isinstance(entries, list):
            continue
        hit = find_exact_entry(text, entries)
        if hit is not None:
            return hit
    return None


def best_vector_match(query_vec: List[float], entries: List[Dict[str, Any]]) -> Tuple[float, List[Dict[str, Any]]]:
    best_score = 0.0
    best_calls: List[Dict[str, Any]] = []
    for entry in entries:
        if not isinstance(entry, dict):
            continue
        emb = entry.get("embedding", [])
        calls = entry.get("function_calls", [])
        if not isinstance(emb, list) or not emb:
            continue
        if not isinstance(calls, list) or not calls:
            continue
        try:
            score = cosine(query_vec, [float(x) for x in emb])
        except Exception:
            continue
        if score > best_score:
            best_score = score
            best_calls = calls
    return best_score, best_calls


def resolve_embedding_bucket(req: Dict[str, Any], emb_source: str) -> str:
    if emb_source == "local":
        model = str(req.get("local_embedding_model", "")).strip().lower() or "default"
        device = str(req.get("local_embedding_device", "")).strip().lower() or "default"
        return f"local|{model}|{device}"

    model = str(req.get("embedding_model", "")).strip().lower() or "default"
    base_url = ensure_embedding_endpoint(str(req.get("embedding_base_url", "")).strip()).lower() or "default"
    return f"remote|{model}|{base_url}"


def upsert_entry(entries: List[Dict[str, Any]], text: str, embedding: List[float], calls: List[Dict[str, Any]], conf: float) -> None:
    now = int(time.time())
    existing = find_exact_entry(text, entries)
    if existing is None:
        entries.append({
            "text": text,
            "embedding": embedding,
            "function_calls": calls,
            "confidence": conf,
            "updated_at": now
        })
    else:
        existing["embedding"] = embedding
        existing["function_calls"] = calls
        existing["confidence"] = conf
        existing["updated_at"] = now


def clear_cache_file() -> Tuple[bool, str]:
    try:
        if CACHE_PATH.exists():
            CACHE_PATH.unlink()
            return True, f"cache removed: {CACHE_PATH}"
        return True, f"cache not found: {CACHE_PATH}"
    except Exception as ex:
        return False, f"cache clear failed: {ex}"


def handle_request(req: Dict[str, Any]) -> Dict[str, Any]:
    if bool(req.get("witch_factor_review", False)):
        return call_witch_factor_review(req)

    text = str(req.get("text", ""))
    available_functions = req.get("available_functions", [])
    vector_threshold = float(req.get("vector_conf_threshold", 0.85))
    llm_threshold = float(req.get("llm_conf_threshold", 0.75))
    llm_cache_threshold = float(req.get("llm_cache_conf_threshold", 0.70))
    llm_cache_threshold = max(0.0, min(1.0, llm_cache_threshold))
    require_function_args = bool(req.get("require_function_args", False))
    normalized = normalize_text(text)

    if bool(req.get("clear_cache", False)):
        ok, msg = clear_cache_file()
        return {
            "ok": ok,
            "source": "cache_clear",
            "confidence": 1.0 if ok else 0.0,
            "function_calls": [],
            "message": msg
        }

    if bool(req.get("warmup_local_embedding", False)):
        ok, _, message = call_embedding_local("warmup", req)
        return {
            "ok": ok,
            "source": "warmup_local_embedding",
            "confidence": 1.0 if ok else 0.0,
            "function_calls": [],
            "message": "ok" if ok else message
        }

    if not isinstance(available_functions, list):
        available_functions = []
    if not normalized:
        return {
            "ok": True,
            "source": "none",
            "confidence": 0.0,
            "function_calls": [],
            "message": "blank text"
        }

    cache = load_cache()
    buckets = cache.get("buckets", {})
    if not isinstance(buckets, dict):
        buckets = {}
        cache["buckets"] = buckets

    # Fast path: exact text cache.
    exact = find_exact_entry_all_buckets(normalized, buckets)
    if exact is not None:
        calls = sanitize_function_calls(exact.get("function_calls", []), available_functions, require_function_args)
        if calls:
            return {
                "ok": True,
                "source": "vector_cache",
                "confidence": 1.0,
                "function_calls": calls,
                "message": "exact cache hit"
            }

    # 1) Embedding + vector retrieval over local cache.
    emb_ok, query_vec, emb_source = call_embedding(normalized, req)
    if emb_ok and query_vec:
        bucket_key = resolve_embedding_bucket(req, emb_source)
        entries = buckets.setdefault(bucket_key, [])
        if not isinstance(entries, list):
            entries = []
            buckets[bucket_key] = entries
        best_score, best_calls = best_vector_match(query_vec, entries)
        if best_score >= vector_threshold and best_calls:
            return {
                "ok": True,
                "source": f"vector_{emb_source}",
                "confidence": best_score,
                "function_calls": sanitize_function_calls(best_calls, available_functions, require_function_args),
                "message": "vector hit"
            }
        log(
            f"vector miss: provider={emb_source}, best_score={best_score:.4f}, "
            f"threshold={vector_threshold:.4f}, bucket={bucket_key}, cache_entries={len(entries)}"
        )
    else:
        log(f"embedding unavailable, fallback llm: {emb_source}")

    # 2) Fallback to LLM.
    llm = call_llm(normalized, available_functions, req)
    calls = sanitize_function_calls(llm.get("function_calls", []), available_functions, require_function_args)
    conf = float(llm.get("confidence", 0.0))

    # Cache threshold is intentionally independent from acceptance threshold.
    if llm.get("ok") and calls and conf >= llm_cache_threshold:
        cache_bucket = None
        if not emb_ok or not query_vec:
            emb_ok, query_vec, emb_source = call_embedding(normalized, req)
        if emb_ok and query_vec:
            cache_bucket = resolve_embedding_bucket(req, emb_source)
            entries = buckets.setdefault(cache_bucket, [])
            if not isinstance(entries, list):
                entries = []
                buckets[cache_bucket] = entries
            upsert_entry(entries, normalized, query_vec, calls, conf)
            try:
                save_cache(cache)
                log(f"cache updated for instruction: {normalized} (bucket={cache_bucket})")
            except Exception as ex:
                log(f"save cache failed: {ex}")
        else:
            log("cache skip: llm cache-eligible but embedding unavailable for storage")
    elif llm.get("ok") and calls:
        log(
            f"cache skip: confidence={conf:.4f} below cache_threshold={llm_cache_threshold:.4f}"
        )

    if not calls or conf < llm_threshold:
        reason = llm.get("message", "low confidence")
        log(
            f"llm rejected: confidence={conf:.4f}, threshold={llm_threshold:.4f}, "
            f"calls={len(calls)}, reason={reason}"
        )
        return {
            "ok": True,
            "source": "llm_low_conf",
            "confidence": conf,
            "function_calls": [],
            "message": reason
        }

    return {
        "ok": True,
        "source": "llm",
        "confidence": conf,
        "function_calls": calls,
        "message": "llm hit"
    }


def main_once() -> None:
    raw = sys.stdin.read()
    if not raw:
        print(json.dumps({
            "ok": False,
            "source": "error",
            "confidence": 0.0,
            "function_calls": [],
            "message": "empty stdin"
        }, ensure_ascii=False))
        return
    req = json.loads(raw)
    print(json.dumps(handle_request(req), ensure_ascii=False))


def main_server() -> None:
    log(f"python runtime: {sys.executable}")
    log(f"cache path: {CACHE_PATH}")
    for line in sys.stdin:
        raw = line.strip()
        if not raw:
            continue
        try:
            req = json.loads(raw)
            resp = handle_request(req)
        except Exception as ex:
            resp = {
                "ok": False,
                "source": "error",
                "confidence": 0.0,
                "function_calls": [],
                "message": f"request error: {ex}"
            }
        print(json.dumps(resp, ensure_ascii=False), flush=True)


if __name__ == "__main__":
    try:
        if "--server" in sys.argv:
            main_server()
        else:
            main_once()
    except Exception as ex:
        print(json.dumps({
            "ok": False,
            "source": "error",
            "confidence": 0.0,
            "function_calls": [],
            "message": f"fatal: {ex}"
        }, ensure_ascii=False))
