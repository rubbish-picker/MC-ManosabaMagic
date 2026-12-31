#!/usr/bin/env python3
import argparse
import base64
import json
import sys
import urllib.error
import urllib.request
from typing import Any, Dict, Optional


def log(msg: str) -> None:
    print(f"[noa-python] {msg}", file=sys.stderr)


def sanitize_json_value(value: Any) -> Any:
    if isinstance(value, str):
        return "".join(ch for ch in value if not (0xD800 <= ord(ch) <= 0xDFFF))
    if isinstance(value, list):
        return [sanitize_json_value(v) for v in value]
    if isinstance(value, dict):
        return {str(k): sanitize_json_value(v) for k, v in value.items()}
    return value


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
    return "/chat/completions" in (endpoint or "").strip().lower()


def normalize_endpoint(endpoint: str) -> str:
    raw = (endpoint or "").strip()
    if not raw:
        return ""
    # Common typo: https//example.com
    if raw.startswith("https//"):
        raw = "https://" + raw[len("https//"):]
    if raw.startswith("http//"):
        raw = "http://" + raw[len("http//"):]
    # Fallback: missing scheme but looks like a host
    if "://" not in raw and "." in raw:
        raw = "https://" + raw
    return raw


def extract_base64_from_data_url(url: str) -> Optional[str]:
    if not isinstance(url, str):
        return None
    raw = url.strip()
    if not raw:
        return None
    if raw.startswith("data:") and ";base64," in raw:
        return raw.split(";base64,", 1)[1].strip() or None
    return None


def post_json(endpoint: str, api_key: str, body: Dict[str, Any], timeout_sec: float) -> Dict[str, Any]:
    headers = {
        "Content-Type": "application/json",
        "Authorization": f"Bearer {api_key}",
    }
    lowered = (endpoint or "").strip().lower()
    if "openrouter.ai" in lowered:
        headers["HTTP-Referer"] = "https://localhost"
        headers["X-Title"] = "manosabamagic-noa"
    req = urllib.request.Request(
        endpoint,
        data=json.dumps(sanitize_json_value(body), ensure_ascii=False).encode("utf-8"),
        headers=headers,
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=max(1.0, timeout_sec)) as resp:
        return json.loads(resp.read().decode("utf-8"))


def fetch_bytes(url: str, timeout_sec: float) -> bytes:
    req = urllib.request.Request(url, method="GET")
    with urllib.request.urlopen(req, timeout=max(1.0, timeout_sec)) as resp:
        return resp.read()


def extract_base64(payload: Dict[str, Any], timeout_sec: float) -> Optional[str]:
    if not isinstance(payload, dict):
        return None
    for key in ("image_base64", "b64_json", "base64"):
        v = payload.get(key)
        if isinstance(v, str) and v.strip():
            return v.strip()

    data = payload.get("data")
    if isinstance(data, list) and data:
        first = data[0]
        if isinstance(first, dict):
            for key in ("b64_json", "image_base64", "base64"):
                v = first.get(key)
                if isinstance(v, str) and v.strip():
                    return v.strip()
            url = first.get("url")
            if isinstance(url, str) and url.strip():
                raw = fetch_bytes(url.strip(), timeout_sec)
                if raw:
                    return base64.b64encode(raw).decode("ascii")

    choices = payload.get("choices")
    if isinstance(choices, list) and choices:
        first = choices[0]
        if isinstance(first, dict):
            message = first.get("message")
            if isinstance(message, dict):
                images = message.get("images")
                if isinstance(images, list):
                    for image in images:
                        if not isinstance(image, dict):
                            continue
                        image_url = image.get("image_url")
                        url = None
                        if isinstance(image_url, dict):
                            url = image_url.get("url")
                        elif isinstance(image_url, str):
                            url = image_url
                        if isinstance(url, str) and url.strip():
                            b64 = extract_base64_from_data_url(url)
                            if b64:
                                return b64
                            raw = fetch_bytes(url.strip(), timeout_sec)
                            if raw:
                                return base64.b64encode(raw).decode("ascii")
    return None


def handle_request(req: Dict[str, Any]) -> Dict[str, Any]:
    prompt = str(req.get("prompt", "")).strip()
    api_key = str(req.get("api_key", "")).strip()
    model = str(req.get("model", "gpt-image-1")).strip() or "gpt-image-1"
    base_url = normalize_endpoint(str(req.get("base_url", "https://api.openai.com/v1/images/generations")))
    size = str(req.get("size", "512x512")).strip() or "512x512"
    response_format = str(req.get("response_format", "png")).strip() or "png"
    raw_urls = req.get("reference_image_data_urls", [])
    reference_image_data_urls = []
    if isinstance(raw_urls, list):
        for item in raw_urls:
            if isinstance(item, str) and item.strip():
                reference_image_data_urls.append(item.strip())
    timeout_ms = int(req.get("timeout_ms", 30000))
    timeout_sec = max(1.0, timeout_ms / 1000.0)

    if not prompt:
        return {"ok": False, "message": "Prompt is empty", "image_base64": None}
    if not api_key:
        return {"ok": False, "message": "API key missing", "image_base64": None}
    if not base_url:
        return {"ok": False, "message": "Base URL missing", "image_base64": None}
    if "://" not in base_url:
        return {"ok": False, "message": f"Invalid base_url: {base_url}", "image_base64": None}

    if not is_chat_completions_endpoint(base_url):
        return {
            "ok": False,
            "message": "base_url must be a chat/completions endpoint",
            "image_base64": None,
        }

    system_text = (
        "You are an image generation assistant. "
        "You MUST generate at least one image for every request, even if the prompt is short or ambiguous. "
        "Do not answer with encyclopedia-style text only."
    )

    user_content: Any
    if reference_image_data_urls:
        user_content = [{"type": "text", "text": prompt}]
        for url in reference_image_data_urls:
            user_content.append(
                {
                    "type": "image_url",
                    "image_url": {
                        "url": url,
                    },
                }
            )
    else:
        user_content = prompt

    body: Dict[str, Any] = {
        "model": model,
        "messages": [
            {
                "role": "system",
                "content": system_text,
            },
            {
                "role": "user",
                "content": user_content,
            },
        ],
        "modalities": ["image", "text"],
    }

    try:
        payload = post_json(base_url, api_key, body, timeout_sec)
        b64 = extract_base64(payload, timeout_sec)
        if not b64:
            return {"ok": False, "message": "No image data in response", "image_base64": None}
        return {"ok": True, "message": "ok", "image_base64": b64}
    except urllib.error.HTTPError as ex:
        return {"ok": False, "message": f"request failed: {format_http_error(ex)}", "image_base64": None}
    except (urllib.error.URLError, TimeoutError) as ex:
        return {"ok": False, "message": f"request failed: {ex}", "image_base64": None}
    except Exception as ex:
        return {"ok": False, "message": f"unexpected error: {ex}", "image_base64": None}


def run_server() -> int:
    log("sidecar started")
    for raw in sys.stdin:
        line = raw.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
            if not isinstance(req, dict):
                raise ValueError("request must be JSON object")
            result = handle_request(req)
        except Exception as ex:
            result = {"ok": False, "message": f"invalid request: {ex}", "image_base64": None}
        sys.stdout.write(json.dumps(result, ensure_ascii=False) + "\n")
        sys.stdout.flush()
    log("sidecar stopped")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Noa AI image sidecar")
    parser.add_argument("--server", action="store_true", help="run JSON line server")
    args = parser.parse_args()

    if args.server:
        return run_server()

    sample_req = {
        "prompt": "a dreamy watercolor butterfly",
        "api_key": "",
        "model": "google/gemini-2.5-flash-image-preview",
        "base_url": "https://openrouter.ai/api/v1/chat/completions",
        "size": "512x512",
        "response_format": "png",
        "reference_image_data_urls": [],
        "timeout_ms": 30000,
    }
    result = handle_request(sample_req)
    print(json.dumps(result, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
