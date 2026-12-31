#!/usr/bin/env python3
import argparse
import contextlib
import importlib.util
import io
import json
import sys
import time
from pathlib import Path
from typing import Any, Dict, List

try:
    import tomllib  # Python 3.11+
except ModuleNotFoundError:  # pragma: no cover
    import tomli as tomllib  # type: ignore


DEFAULT_CONFIG_PATH = Path("run/config/manosabamagic-server.toml")
DEFAULT_SERVICE_PATH = Path("src/main/python/anan_spell_service.py")
DEFAULT_CACHE_PATH = Path("run/config/manosabamagic/anan_python/anan_command_cache.test.json")


DEFAULT_AVAILABLE_FUNCTIONS: List[Dict[str, Any]] = [
    {
        "name": "apply_slow_field",
        "description": "Apply slowness in area.",
        "parameters": {
            "field_radius": "Radius in blocks. Optional.",
            "field_duration_ticks": "Total duration in ticks. Optional.",
            "slowness_amp": "Slowness amplifier 0..4. Optional.",
        },
    },
    {
        "name": "apply_weakness_field",
        "description": "Apply weakness in area.",
        "parameters": {
            "field_radius": "Radius in blocks. Optional.",
            "field_duration_ticks": "Total duration in ticks. Optional.",
            "weakness_amp": "Weakness amplifier 0..4. Optional.",
        },
    },
    {
        "name": "apply_push_field",
        "description": "Repel nearby players.",
        "parameters": {
            "field_radius": "Radius in blocks. Optional.",
            "field_duration_ticks": "Total duration in ticks. Optional.",
            "horizontal_strength": "Horizontal force 0.1..3.0. Optional.",
            "vertical_boost": "Vertical boost -1.0..1.0. Optional.",
        },
    },
]


PUSH_ONLY_FUNCTIONS: List[Dict[str, Any]] = [
    {
        "name": "apply_push_field",
        "description": "Repel nearby players.",
        "parameters": {
            "field_radius": "Radius in blocks. Optional.",
            "field_duration_ticks": "Total duration in ticks. Optional.",
            "horizontal_strength": "Horizontal force 0.1..3.0. Optional.",
            "vertical_boost": "Vertical boost -1.0..1.0. Optional.",
        },
    }
]


def load_module(service_script: Path):
    spec = importlib.util.spec_from_file_location("anan_spell_service_under_test", service_script)
    if spec is None or spec.loader is None:
        raise RuntimeError(f"Unable to load module from {service_script}")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def load_anan_config(config_path: Path) -> Dict[str, Any]:
    with config_path.open("rb") as f:
        raw = tomllib.load(f)
    anan = raw.get("anan")
    if not isinstance(anan, dict):
        raise RuntimeError(f"Missing [anan] section in {config_path}")
    return anan


def get_cfg(cfg: Dict[str, Any], key: str, default: Any) -> Any:
    value = cfg.get(key, default)
    return default if value is None else value


def build_base_request(cfg: Dict[str, Any], text: str, include_args: bool) -> Dict[str, Any]:
    return {
        "text": text,
        "available_functions": DEFAULT_AVAILABLE_FUNCTIONS,
        "vector_conf_threshold": float(get_cfg(cfg, "pythonVectorConfidenceThreshold", 0.85)),
        "llm_conf_threshold": float(get_cfg(cfg, "pythonLlmConfidenceThreshold", 0.75)),
        "llm_api_key": str(get_cfg(cfg, "pythonApiKey", "")),
        "embedding_api_key": str(get_cfg(cfg, "pythonEmbeddingApiKey", "")),
        "llm_model": str(get_cfg(cfg, "pythonModel", "gpt-4.1-mini")),
        "llm_base_url": str(get_cfg(cfg, "pythonBaseUrl", "https://api.openai.com/v1/responses")),
        "embedding_provider": str(get_cfg(cfg, "pythonEmbeddingProvider", "auto")),
        "embedding_model": str(get_cfg(cfg, "pythonEmbeddingModel", "text-embedding-3-small")),
        "embedding_base_url": str(get_cfg(cfg, "pythonEmbeddingBaseUrl", "https://api.openai.com/v1/embeddings")),
        "local_embedding_model": str(
            get_cfg(cfg, "pythonLocalEmbeddingModel", "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2")
        ),
        "local_embedding_device": str(get_cfg(cfg, "pythonLocalEmbeddingDevice", "cpu")),
        "llm_timeout_sec": int(get_cfg(cfg, "pythonLlmTimeoutSec", 8)),
        "llm_temperature": float(get_cfg(cfg, "pythonLlmTemperature", 0.2)),
        "require_function_args": include_args,
    }


def test_cache(module, req: Dict[str, Any]) -> Dict[str, Any]:
    clear_resp = module.handle_request({"clear_cache": True, "text": "__clear_cache__", "available_functions": []})
    normalized_text = module.normalize_text(req["text"])
    fake_calls = [{"name": "apply_slow_field", "args": {"field_radius": "8"}}]

    cache = module.load_cache()
    buckets = cache.setdefault("buckets", {})
    entries = buckets.setdefault("manual-test", [])
    module.upsert_entry(entries, normalized_text, [], fake_calls, 0.99)
    module.save_cache(cache)

    hit_resp = module.handle_request(req)
    return {
        "clear": clear_resp,
        "hit": hit_resp,
        "pass": bool(hit_resp.get("ok")) and hit_resp.get("source") == "vector_cache" and bool(hit_resp.get("function_calls")),
    }


def test_embedding(module, req: Dict[str, Any]) -> Dict[str, Any]:
    ok, vec, source = module.call_embedding(module.normalize_text(req["text"]), req)
    return {
        "ok": bool(ok),
        "source": source,
        "dimension": len(vec) if isinstance(vec, list) else 0,
        "pass": bool(ok) and isinstance(vec, list) and len(vec) > 0,
    }


def test_llm(module, req: Dict[str, Any]) -> Dict[str, Any]:
    resp = module.call_llm(module.normalize_text(req["text"]), req["available_functions"], req)
    calls = module.sanitize_function_calls(resp.get("function_calls", []), req["available_functions"], req["require_function_args"])
    return {
        "ok": bool(resp.get("ok")),
        "source": resp.get("source"),
        "confidence": float(resp.get("confidence", 0.0)),
        "message": resp.get("message"),
        "function_calls": calls,
        "pass": bool(resp.get("ok")),
    }


def test_resolve(module, req: Dict[str, Any]) -> Dict[str, Any]:
    clear_resp = module.handle_request({"clear_cache": True, "text": "__clear_cache__", "available_functions": []})
    first = module.handle_request(req)
    second = module.handle_request(req)
    return {
        "clear": clear_resp,
        "first": first,
        "second": second,
        "pass": bool(first.get("ok")) and bool(second.get("ok")),
    }


def test_witch_review(module) -> Dict[str, Any]:
    captured_bodies: List[Dict[str, Any]] = []
    responses = [
        {"delta": 4, "confidence": 0.91, "reason": "new line hits the listener's fear", "matched_trauma_tags": ["fear"], "evidence_message_ids": [21, 7]},
        {"delta": 4, "confidence": 0.91, "reason": "history-only evidence should not apply", "matched_trauma_tags": ["fear"], "evidence_message_ids": [7]},
    ]
    original_api_post_json = module.api_post_json

    def fake_api_post_json(endpoint: str, api_key: str, body: Dict[str, Any], timeout_sec: int) -> Dict[str, Any]:
        captured_bodies.append(body)
        response = responses[min(len(captured_bodies) - 1, len(responses) - 1)]
        return {
            "choices": [
                {
                    "message": {
                        "content": json.dumps(response, ensure_ascii=False),
                    }
                }
            ]
        }

    req = {
        "witch_factor_review": True,
        "review_schema_version": "rp_witch_review_v2",
        "llm_api_key": "test-key",
        "llm_model": "test-model",
        "llm_base_url": "https://api.openai.com/v1/chat/completions",
        "llm_timeout_sec": 1,
        "llm_temperature": 0.0,
        "confidence_threshold": 0.68,
        "listener": {
            "name": "Hanna",
            "role": "hanna",
            "current_score": 35,
            "profile_summary": "Fear of abandonment and hostile attention.",
        },
        "review_scope": {
            "target": "listener_only",
            "distance_chat": "Every message shown here is one this listener actually heard.",
        },
        "settlement_message_ids": [21],
        "context_only_messages": [
            {
                "id": 7,
                "game_time": 100,
                "speaker_name": "Coco",
                "speaker_role": "coco",
                "text_heard_by_listener": "Earlier context.",
                "to_settle": False,
            }
        ],
        "new_messages_to_settle": [
            {
                "id": 21,
                "game_time": 120,
                "speaker_name": "Ema",
                "speaker_role": "ema",
                "text_heard_by_listener": "Current settlement line.",
                "to_settle": True,
            }
        ],
        "context_messages": [
            {
                "id": 7,
                "game_time": 100,
                "speaker_name": "Coco",
                "speaker_role": "coco",
                "text_heard_by_listener": "Earlier context.",
                "to_settle": False,
            },
            {
                "id": 21,
                "game_time": 120,
                "speaker_name": "Ema",
                "speaker_role": "ema",
                "text_heard_by_listener": "Current settlement line.",
                "to_settle": True,
            },
        ],
        "conversation_transcript_for_model": {
            "order": "chronological",
            "listener_scope": "only messages this listener heard",
            "history_context": ["[context id=7 t=100 speaker=Coco/coco] Earlier context."],
            "new_settlement": ["[settle id=21 t=120 speaker=Ema/ema] Current settlement line."],
        },
    }

    try:
        module.api_post_json = fake_api_post_json
        valid = module.call_witch_factor_review(dict(req))
        invalid = module.call_witch_factor_review(dict(req))
    finally:
        module.api_post_json = original_api_post_json

    user_payload = {}
    if captured_bodies:
        messages = captured_bodies[0].get("messages", [])
        if isinstance(messages, list) and len(messages) >= 2 and isinstance(messages[1], dict):
            try:
                user_payload = json.loads(str(messages[1].get("content", "{}")))
            except Exception:
                user_payload = {}

    valid_filters_history_evidence = valid.get("evidence_message_ids") == [21]
    invalid_drops_history_evidence = invalid.get("evidence_message_ids") == []
    invalid_confidence_lowered = float(invalid.get("confidence", 1.0)) < float(req["confidence_threshold"])
    body_keeps_transcript = (
        isinstance(user_payload.get("conversation_transcript_for_model"), dict)
        and len(user_payload["conversation_transcript_for_model"].get("history_context", [])) == 1
        and len(user_payload["conversation_transcript_for_model"].get("new_settlement", [])) == 1
    )
    body_separates_message_sets = (
        len(user_payload.get("new_messages_to_settle", [])) == 1
        and len(user_payload.get("context_only_messages", [])) == 1
        and len(user_payload.get("all_heard_messages_for_reference", [])) == 2
    )

    return {
        "valid": valid,
        "invalid": invalid,
        "captured_calls": len(captured_bodies),
        "valid_filters_history_evidence": valid_filters_history_evidence,
        "invalid_drops_history_evidence": invalid_drops_history_evidence,
        "invalid_confidence_lowered": invalid_confidence_lowered,
        "body_keeps_transcript": body_keeps_transcript,
        "body_separates_message_sets": body_separates_message_sets,
        "pass": (
            bool(valid.get("ok"))
            and bool(invalid.get("ok"))
            and len(captured_bodies) == 2
            and valid_filters_history_evidence
            and invalid_drops_history_evidence
            and invalid_confidence_lowered
            and body_keeps_transcript
            and body_separates_message_sets
        ),
    }


def test_phrase_exact(module, cfg: Dict[str, Any], include_args: bool) -> Dict[str, Any]:
    req = build_base_request(cfg, "走开", include_args)
    req["available_functions"] = PUSH_ONLY_FUNCTIONS
    req["llm_api_key"] = ""
    req["llm_conf_threshold"] = 0.99

    clear_resp = module.handle_request({"clear_cache": True, "text": "__clear_cache__", "available_functions": []})
    cache = module.load_cache()
    buckets = cache.setdefault("buckets", {})
    entries = buckets.setdefault("phrase-exact-manual", [])
    module.upsert_entry(entries, module.normalize_text("走开"), [], [{"name": "apply_push_field"}], 1.0)
    module.save_cache(cache)

    resp = module.handle_request(req)
    return {
        "clear": clear_resp,
        "source": resp.get("source"),
        "confidence": resp.get("confidence"),
        "message": resp.get("message"),
        "function_calls": resp.get("function_calls"),
        "pass": resp.get("source") == "vector_cache" and bool(resp.get("function_calls")),
    }


def test_phrase_similarity(module, cfg: Dict[str, Any], include_args: bool, provider: str) -> Dict[str, Any]:
    req = build_base_request(cfg, "滚", include_args)
    req["available_functions"] = PUSH_ONLY_FUNCTIONS
    req["llm_api_key"] = ""
    req["llm_conf_threshold"] = 0.99
    req["embedding_provider"] = provider

    seed_text = "走开"
    query_text = "滚"
    seed_calls = [{"name": "apply_push_field"}]

    clear_resp = module.handle_request({"clear_cache": True, "text": "__clear_cache__", "available_functions": []})
    ok_seed, seed_vec, seed_source = module.call_embedding(module.normalize_text(seed_text), req)
    if not ok_seed:
        return {
            "clear": clear_resp,
            "provider": provider,
            "seed_text": seed_text,
            "query_text": query_text,
            "seed_embedding_ok": False,
            "seed_embedding_source": seed_source,
            "pass": False,
        }

    cache = module.load_cache()
    buckets = cache.setdefault("buckets", {})
    bucket_key = module.resolve_embedding_bucket(req, provider)
    entries = buckets.setdefault(bucket_key, [])
    module.upsert_entry(entries, module.normalize_text(seed_text), seed_vec, seed_calls, 1.0)
    module.save_cache(cache)

    resp = module.handle_request(req)
    ok_query, query_vec, query_source = module.call_embedding(module.normalize_text(query_text), req)
    cosine = module.cosine(seed_vec, query_vec) if ok_query else 0.0
    threshold = float(req.get("vector_conf_threshold", 0.85))
    expected_vector_hit = cosine >= threshold

    return {
        "clear": clear_resp,
        "provider": provider,
        "seed_text": seed_text,
        "query_text": query_text,
        "seed_embedding_ok": ok_seed,
        "seed_embedding_source": seed_source,
        "query_embedding_ok": ok_query,
        "query_embedding_source": query_source,
        "cosine": cosine,
        "threshold": threshold,
        "source": resp.get("source"),
        "confidence": resp.get("confidence"),
        "message": resp.get("message"),
        "function_calls": resp.get("function_calls"),
        "expected_vector_hit": expected_vector_hit,
        "pass": (
            ok_seed
            and ok_query
            and (
                (expected_vector_hit and str(resp.get("source", "")).startswith("vector_"))
                or ((not expected_vector_hit) and not str(resp.get("source", "")).startswith("vector_"))
            )
        ),
    }


def redact_request(req: Dict[str, Any]) -> Dict[str, Any]:
    out = dict(req)
    for key in ("llm_api_key", "embedding_api_key"):
        if out.get(key):
            out[key] = "***REDACTED***"
    return out


def parse_args(argv: List[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Standalone tester for anan_spell_service.py")
    parser.add_argument("--config", type=Path, default=DEFAULT_CONFIG_PATH, help="Path to manosabamagic-server.toml")
    parser.add_argument(
        "--service-script",
        type=Path,
        default=DEFAULT_SERVICE_PATH,
        help="Path to anan_spell_service.py to test",
    )
    parser.add_argument(
        "--test",
        action="append",
        choices=[
            "cache",
            "embedding",
            "llm",
            "resolve",
            "phrase-exact",
            "phrase-local",
            "phrase-remote",
            "witch-review",
            "all",
        ],
        default=[],
        help="Which test(s) to run",
    )
    parser.add_argument("--text", default="slow then weaken nearby players", help="Instruction text to send to resolver")
    parser.add_argument(
        "--require-function-args",
        action="store_true",
        help="Set require_function_args=true in test request",
    )
    parser.add_argument(
        "--cache-path",
        type=Path,
        default=DEFAULT_CACHE_PATH,
        help="Dedicated cache file path for this tester",
    )
    parser.add_argument("--verbose", action="store_true", help="Show stderr logs from embedding/llm internals")
    return parser.parse_args(argv)


def resolve_test_set(tests: List[str]) -> List[str]:
    default_tests = ["cache", "embedding", "llm", "resolve"]
    all_tests = [
        "cache",
        "embedding",
        "llm",
        "resolve",
        "phrase-exact",
        "phrase-local",
        "phrase-remote",
        "witch-review",
    ]
    if not tests:
        return default_tests
    requested = set(tests)
    if "all" in requested:
        return all_tests
    return [name for name in all_tests if name in requested]


def main(argv: List[str]) -> int:
    args = parse_args(argv)
    selected_tests = resolve_test_set(args.test)

    if not args.config.exists():
        raise RuntimeError(f"Config not found: {args.config}")
    if not args.service_script.exists():
        raise RuntimeError(f"Service script not found: {args.service_script}")

    cfg = load_anan_config(args.config)
    req = build_base_request(cfg, args.text, args.require_function_args)

    module = load_module(args.service_script)
    module.CACHE_PATH = args.cache_path
    module.CACHE_PATH.parent.mkdir(parents=True, exist_ok=True)

    start = time.time()
    results: Dict[str, Any] = {
        "meta": {
            "config": str(args.config),
            "service_script": str(args.service_script),
            "cache_path": str(args.cache_path),
            "tests": selected_tests,
            "request": redact_request(req),
        },
        "results": {},
    }

    def run_selected_tests() -> None:
        for test_name in selected_tests:
            if test_name == "cache":
                results["results"][test_name] = test_cache(module, req)
            elif test_name == "embedding":
                results["results"][test_name] = test_embedding(module, req)
            elif test_name == "llm":
                results["results"][test_name] = test_llm(module, req)
            elif test_name == "resolve":
                results["results"][test_name] = test_resolve(module, req)
            elif test_name == "witch-review":
                results["results"][test_name] = test_witch_review(module)
            elif test_name == "phrase-exact":
                results["results"][test_name] = test_phrase_exact(module, cfg, args.require_function_args)
            elif test_name == "phrase-local":
                results["results"][test_name] = test_phrase_similarity(module, cfg, args.require_function_args, "local")
            elif test_name == "phrase-remote":
                results["results"][test_name] = test_phrase_similarity(module, cfg, args.require_function_args, "remote")

    if args.verbose:
        run_selected_tests()
    else:
        with contextlib.redirect_stderr(io.StringIO()):
            run_selected_tests()

    elapsed_ms = int((time.time() - start) * 1000)
    passes = [bool(results["results"][name].get("pass")) for name in selected_tests]
    results["summary"] = {
        "all_passed": all(passes),
        "pass_count": sum(1 for p in passes if p),
        "total": len(passes),
        "elapsed_ms": elapsed_ms,
    }

    print(json.dumps(results, ensure_ascii=False, indent=2))
    return 0 if results["summary"]["all_passed"] else 1


if __name__ == "__main__":
    try:
        raise SystemExit(main(sys.argv[1:]))
    except Exception as ex:
        error = {"ok": False, "error": str(ex)}
        print(json.dumps(error, ensure_ascii=False, indent=2))
        raise
