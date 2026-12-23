import os
import json, urllib.request, urllib.error

DS=("deepseek","https://api.deepseek.com",os.environ.get("DEEPSEEK_API_KEY", ""),"deepseek-flash")
QW=("qwen","https://ws-k9ucu5o5s0xmc1wy.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
    os.environ.get("QWEN_API_KEY", ""),"qwen4-max")

TOOLS=[{"type":"function","function":{"name":"get_date","description":"获取今天的日期",
        "parameters":{"type":"object","properties":{}}}}]

def fields(thinking):
    return {"thinking":{"type":"enabled" if thinking else "disabled"},
            "enable_thinking":thinking,
            "chat_template_kwargs":{"enable_thinking":thinking},
            "reasoning_effort":"high" if thinking else "none"}

def post(provider, body):
    name, base, key, model = provider
    body = dict(body); body["model"]=model
    req=urllib.request.Request(base.rstrip("/")+"/chat/completions",
        data=json.dumps(body).encode(),method="POST",
        headers={"Content-Type":"application/json","Authorization":f"Bearer {key}"})
    try:
        with urllib.request.urlopen(req,timeout=90) as r:
            return r.status, json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()[:220]

def run(provider, thinking):
    name = provider[0]
    body={"messages":[{"role":"system","content":"你是助手，需要日期时调用工具。"},
                      {"role":"user","content":"今天是几号？"}],
          "tools":TOOLS,"stream":False,"max_tokens":400}
    body.update(fields(thinking))
    st,data=post(provider,body)
    if st!=200:
        print(f"{name:9s} thinking={thinking!s:5s} REQ1 {st} {data}"); return
    msg=data["choices"][0]["message"]
    rc=msg.get("reasoning_content") or ""
    tc=msg.get("tool_calls") or []
    print(f"{name:9s} thinking={thinking!s:5s} REQ1 200 tool_calls={len(tc)} reasoning={len(rc)}ch")
    if not tc: return
    call=tc[0]
    assistant={"role":"assistant","content":msg.get("content") or "","tool_calls":tc}
    if rc: assistant["reasoning_content"]=rc
    body2={"messages":[
        {"role":"system","content":"你是助手，需要日期时调用工具。"},
        {"role":"user","content":"今天是几号？"},
        assistant,
        {"role":"tool","tool_call_id":call["id"],"content":"2026-12-08"}],
        "tools":TOOLS,"stream":False,"max_tokens":400}
    body2.update(fields(thinking))
    st2,data2=post(provider,body2)
    if st2==200:
        m2=data2["choices"][0]["message"]
        print(f"{name:9s} thinking={thinking!s:5s} REQ2 200 content={str(m2.get('content'))[:40]!r}")
    else:
        print(f"{name:9s} thinking={thinking!s:5s} REQ2 {st2} {data2}")

for p in (DS,QW):
    for t in (False,True):
        run(p,t)
