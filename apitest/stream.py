import os
import json, urllib.request

DS = ("deepseek","https://api.deepseek.com",os.environ.get("DEEPSEEK_API_KEY", ""),"deepseek-flash")
QW = ("qwen","https://ws-k9ucu5o5s0xmc1wy.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
      os.environ.get("QWEN_API_KEY", ""),"qwen4-max")

def combo(thinking):
    return {"thinking":{"type":"enabled" if thinking else "disabled"},
            "enable_thinking": thinking,
            "chat_template_kwargs":{"enable_thinking": thinking},
            "reasoning_effort":"high" if thinking else "none"}

def stream(provider, thinking):
    name, base, key, model = provider
    body = {"model": model, "stream": True, "max_tokens": 96,
            "messages":[{"role":"user","content":"9.11 和 9.8 哪个大？只回答一个词。"}]}
    body.update(combo(thinking))
    req = urllib.request.Request(base.rstrip("/")+"/chat/completions",
        data=json.dumps(body).encode(), method="POST",
        headers={"Content-Type":"application/json","Authorization":f"Bearer {key}"})
    reason, content, chunks = 0, 0, 0
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            for raw in r:
                line = raw.decode("utf-8","ignore").strip()
                if not line.startswith("data:"): continue
                payload = line[5:].strip()
                if payload == "[DONE]": break
                try: j = json.loads(payload)
                except Exception: continue
                chunks += 1
                d = (j.get("choices") or [{}])[0].get("delta") or {}
                reason += len(d.get("reasoning_content") or "")
                content += len(d.get("content") or "")
        print(f"{name:9s} thinking={thinking!s:5s} chunks={chunks:4d} reasoning={reason:4d}ch content={content:3d}ch")
    except Exception as e:
        print(f"{name:9s} thinking={thinking!s:5s} ERROR {e}")

for p in (DS, QW):
    for t in (False, True):
        stream(p, t)
