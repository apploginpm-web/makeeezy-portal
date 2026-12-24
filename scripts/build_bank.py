"""NCERT question bank dheere-dheere banata hai. Jahan ruka tha wahin se chalta hai."""
import json, os, sys, time, pathlib, urllib.request, urllib.error
ROOT = pathlib.Path(__file__).resolve().parent.parent
BANK = ROOT / "data" / "bank"
KEY = os.environ.get("GEMINI_API_KEY", "")
MODEL = "gemini-3.5-flash-lite"
LIMIT = int(os.environ.get("MAX_CALLS", "400"))
calls = 0

def subjects(c):
    if c <= 2: return ["Hindi", "English", "Mathematics"]
    if c <= 5: return ["Hindi", "English", "Mathematics", "Environmental Studies (EVS)"]
    if c <= 10: return ["Hindi", "English", "Mathematics", "Science", "Social Science", "Sanskrit"]
    return ["Hindi", "English", "Mathematics", "Physics", "Chemistry", "Biology", "Accountancy", "Business Studies",
            "Economics", "History", "Geography", "Political Science", "Psychology", "Sociology", "Computer Science"]

def fnv(s):  # index.html ke hash() jaisa
    h = 2166136261
    for ch in s: h = ((h ^ ord(ch)) * 16777619) & 0xFFFFFFFF
    d, out = "0123456789abcdefghijklmnopqrstuvwxyz", ""
    while h: h, r = divmod(h, 36); out = d[r] + out
    return out or "0"

class Quota(Exception): pass

def ask(prompt):
    global calls
    if calls >= LIMIT: raise Quota("is run ki limit poori")
    calls += 1
    body = json.dumps({"contents": [{"parts": [{"text": prompt}]}], "generationConfig": {"responseMimeType": "application/json"}}).encode()
    req = urllib.request.Request(f"https://generativelanguage.googleapis.com/v1beta/models/{MODEL}:generateContent", body,
                                 {"Content-Type": "application/json", "x-goog-api-key": KEY})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=120) as r: data = json.load(r)
            time.sleep(5)
            return json.loads(data["candidates"][0]["content"]["parts"][0]["text"])
        except urllib.error.HTTPError as e:
            if e.code in (400, 401, 403, 404): sys.exit(f"API key / model check karein: {e.code} {e.read()[:300]}")
            if attempt == 2 and e.code == 429: raise Quota("free limit khatam")
            time.sleep(40)
        except Exception as e:
            print("retry:", e); time.sleep(10)
    return None

def good(q):
    return (isinstance(q, dict) and all(isinstance(q.get(k), list) and len(q[k]) == 5 and all(str(x).strip() for x in q[k]) for k in ("h", "e"))
            and type(q.get("a")) is int and 0 <= q["a"] < 4)

def save(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

def index():
    out = {}
    for f in BANK.glob("*.json"):
        d = json.loads(f.read_text(encoding="utf-8"))
        out.setdefault(str(d["cls"]), {})[d["sub"]] = [[c["name"], 1 if c["q"] else 0] for c in d["chapters"]]
    save(ROOT / "data" / "index.json", out)

def build():
    for cls in range(1, 13):
        for sub in subjects(cls):
            path = BANK / f"c{cls}_{fnv(sub)}.json"
            if path.exists(): d = json.loads(path.read_text(encoding="utf-8"))
            else:
                r = ask(f'List the chapter names, in order, of the latest NCERT textbook(s) for Class {cls} {sub} (India). Only real chapters. JSON: {{"chapters":["..."]}}')
                names = list(dict.fromkeys(str(x).strip()[:90] for x in (r or {}).get("chapters", []) if str(x).strip()))[:60]
                if not names: continue
                d = {"cls": cls, "sub": sub, "chapters": [{"name": n, "q": []} for n in names]}
                save(path, d)
            for ch in d["chapters"]:
                if ch["q"]: continue
                r = ask(f'Create 30 different multiple choice questions for Class {cls} {sub}, NCERT chapter "{ch["name"]}". Exactly one correct option; check every answer. '
                        'Give each in Hindi and English (for language subjects keep the tested text in that language). '
                        'JSON: {"q":[{"h":["question","opt1","opt2","opt3","opt4"],"e":["question","opt1","opt2","opt3","opt4"],"a":0,"t":"topic"}]} where a is the index 0-3 of the correct option.')
                qs = [q for q in (r or {}).get("q", []) if good(q)]
                if len(qs) >= 10:
                    ch["q"] = qs; save(path, d); print(f"OK class {cls} {sub}: {ch['name']}")

if __name__ == "__main__":
    if not KEY: sys.exit("GitHub Secret GEMINI_API_KEY nahi mila")
    try: build()
    except Quota as e: print("Ruk gaya:", e, "- agli baar yahin se chalega")
    finally: index()
