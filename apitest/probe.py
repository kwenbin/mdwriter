import os
import json, urllib.request, urllib.error, time

DS = ("deepseek", "https://api.deepseek.com", os.environ.get("DEEPSEEK_API_KEY", ""), "deepseek-flash")
QW = ("qwen", "https://ws-k9ucu5o5s0xmc1wy.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
      os.environ.get("QWEN_API_KEY", ""), "qwen4-max")

VARIANTS = {
    "baseline":      {},
    "thinking_off":  {"thinking": {"type": "disabled"}},
    "enable_off":    {"enable_thinking": False},
    "ctk_off":       {"chat_template_kwargs": {"enable_thinking": False}},
    "effort_none":   {"reasoning_effort": "none"},
    "combo_off":     {"thinking": {"type": "disabled"}, "enable_thinking": False,
                      "chat_template_kwargs": {"enable_thinking": False},
                      "reasoning_effort": "none"},
    "combo_on":      {"thinking": {"type": "enabled"}, "enable_thinking": True,
                      "chat_template_kwargs": {"enable_thinking": True},
                      "reasoning_effort": "high"},
}

def call(provider, extra, stream=False, prompt="9.11 和 9.8 哪个大？只回答一个词。"):
    name, base, key, model = provider
    body = {"model": model, "messages": [{"role": "user", "content": prompt}],
            "stream": stream, "max_tokens": 64}
    body.update(extra)
    req = urllib.request.Request(base.rstrip("/") + "/chat/completions",
        data=json.dumps(body).encode(), method="POST",
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {key}"})
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            raw = r.read().decode("utf-8", "ignore")
            status = r.status
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "ignore"); status = e.code
    except Exception as e:
        return {"status": None, "error": str(e)[:120], "t": round(time.time()-t0,1)}
    return {"status": status, "raw": raw, "t": round(time.time()-t0,1)}

for provider in (DS, QW):
    print(f"\n=== {provider[0]} / {provider[3]} ===")
    for label, extra in VARIANTS.items():
        res = call(provider, extra)
        if res["status"] == 200:
            try:
                data = json.loads(res["raw"])
                msg = data["choices"][0]["message"]
                rc = msg.get("reasoning_content") or msg.get("reasoning") or ""
                print(f"{label:12s} 200  reasoning={len(rc):4d}ch  content={str(msg.get('content'))[:28]!r}")
            except Exception as e:
                print(f"{label:12s} 200  (parse fail {e}) {res['raw'][:80]}")
        else:
            print(f"{label:12s} {res['status']}  {res.get('raw','')[:110]!r}")
