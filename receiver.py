#!/usr/bin/env python3
"""Media Transfer laptop receiver. Python 3.8+, standard library only.
Run:  python receiver.py        (Windows: py receiver.py)
Phones on the same Wi-Fi upload straight to this laptop. Files are saved under
~/MediaTransfer/<device name>/ as normal files. Nothing is ever deleted by this program."""
import json, os, re, socket, sys, threading, time, shutil, urllib.request, urllib.parse
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler

PORT = int(os.environ.get("MT_PORT", "8765"))
ROOT = os.path.abspath(os.environ.get("MT_DIR", os.path.join(os.path.expanduser("~"), "MediaTransfer")))
HERE = os.path.dirname(os.path.abspath(__file__))
SITE = os.path.join(HERE, "site")
SITE_URL = "https://minasar326-rgb.github.io/media-transfer/"
STATIC = ["index.html", "style.css", "app.js", "manifest.webmanifest", "sw.js", "icon-192.png", "icon-512.png", "icon-maskable-512.png", "app/media-transfer.apk"]
ROOM_RE = re.compile(r"^[A-Z2-9]{8}$")
ID_RE = re.compile(r"^[a-f0-9]{16,40}$")
OBJ_RE = re.compile(r"^([A-Z2-9]{8})/([a-f0-9]{16,40})\.([0-9]{1,3}|t)$")
LOCK = threading.RLock()
DATA = os.path.join(ROOT, ".data")
META = os.path.join(DATA, "meta.json")
CONFIG_JS = 'window.MT={url:location.origin,key:"local",bucket:"transfers",chunk:1024*1024*1024,quota:1e15,local:true};\n'

def now(): return time.strftime("%Y-%m-%dT%H:%M:%S+00:00", time.gmtime())
def load():
    try:
        with open(META, encoding="utf-8") as f: return json.load(f)
    except Exception: return {"files": {}, "devices": {}}
M = load()
def save():
    os.makedirs(DATA, exist_ok=True)
    tmp = META + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f: json.dump(M, f, ensure_ascii=False)
    os.replace(tmp, META)

def safe_name(s, fallback="file"):
    s = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "_", s or "").strip(" .")
    return (s or fallback)[:120]

def dev_label(room, dev):
    d = M["devices"].get(room + "/" + dev, {})
    return d.get("display_name") or d.get("name") or "device"

def part_path(room, fid, idx): return os.path.join(DATA, "parts", room, "%s.%s" % (fid, idx))

def materialize(room, rec):
    """Build a normal, named file on disk from the uploaded parts."""
    folder = os.path.join(ROOT, safe_name(dev_label(room, rec.get("device") or "") if rec.get("device") else "browser-uploads"))
    os.makedirs(folder, exist_ok=True)
    base, ext = os.path.splitext(safe_name(rec["name"]))
    target = os.path.join(folder, base + ext); n = 1
    while os.path.exists(target):
        n += 1; target = os.path.join(folder, "%s (%d)%s" % (base, n, ext))
    try:
        if rec["parts"] == 1:
            try: os.link(part_path(room, rec["id"], 0), target)
            except Exception: shutil.copyfile(part_path(room, rec["id"], 0), target)
        else:
            with open(target, "wb") as out:
                for i in range(rec["parts"]):
                    with open(part_path(room, rec["id"], i), "rb") as p: shutil.copyfileobj(p, out)
        rec["path"] = os.path.relpath(target, ROOT)
    except Exception as e:
        print("could not save named copy:", e)

def lan_ips():
    ips = set()
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); s.connect(("10.255.255.255", 1)); ips.add(s.getsockname()[0]); s.close()
    except Exception: pass
    try:
        for i in socket.gethostbyname_ex(socket.gethostname())[2]: ips.add(i)
    except Exception: pass
    return sorted(i for i in ips if not i.startswith("127."))

def ensure_site():
    os.makedirs(os.path.join(SITE, "app"), exist_ok=True)
    for name in STATIC:
        dst = os.path.join(SITE, name)
        try:
            if os.environ.get("MT_SITE_SRC"):
                os.makedirs(os.path.dirname(dst), exist_ok=True); shutil.copyfile(os.path.join(os.environ["MT_SITE_SRC"], name), dst); continue
            req = urllib.request.Request(SITE_URL + name + "?t=%d" % time.time(), headers={"User-Agent": "mt-receiver"})
            with urllib.request.urlopen(req, timeout=60) as r, open(dst + ".tmp", "wb") as f: shutil.copyfileobj(r, f)
            os.replace(dst + ".tmp", dst)
        except Exception as e:
            if not os.path.exists(dst): print("WARNING: could not download", name, "-", e)
    with open(os.path.join(SITE, "config.js"), "w") as f: f.write(CONFIG_JS)

MIME = {".html": "text/html; charset=utf-8", ".css": "text/css", ".js": "application/javascript", ".png": "image/png", ".webmanifest": "application/manifest+json", ".apk": "application/vnd.android.package-archive", ".json": "application/json"}

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def handle(self):
        try: BaseHTTPRequestHandler.handle(self)
        except (ConnectionError, TimeoutError, BrokenPipeError): pass
    def log_message(self, *a): pass
    def _send(self, code, body=b"", ctype="application/json", extra=None):
        if not isinstance(body, (bytes, str)): body = json.dumps(body, ensure_ascii=False).encode()
        if isinstance(body, str): body = body.encode()
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*"); self.send_header("Access-Control-Allow-Headers", "*"); self.send_header("Access-Control-Allow-Private-Network", "true")
        for k, v in (extra or {}).items(): self.send_header(k, v)
        self.end_headers()
        if self.command != "HEAD": self.wfile.write(body)
    def do_OPTIONS(self): self._send(204)
    do_HEAD = lambda self: self.do_GET()

    def do_GET(self):
        u = urllib.parse.urlparse(self.path); p = urllib.parse.unquote(u.path)
        if p == "/lan.json": return self._send(200, {"urls": ["http://%s:%d" % (ip, PORT) for ip in lan_ips()]})
        m = re.match(r"^/storage/v1/object/public/transfers/(.+)$", p)
        if m: return self.get_object(m.group(1), urllib.parse.parse_qs(u.query).get("download", [None])[0])
        if p == "/": p = "/index.html"
        fp = os.path.normpath(os.path.join(SITE, p.lstrip("/")))
        if not fp.startswith(SITE) or not os.path.isfile(fp): return self._send(404, b"not found", "text/plain")
        with open(fp, "rb") as f: data = f.read()
        self._send(200, data, MIME.get(os.path.splitext(fp)[1], "application/octet-stream"), {"Cache-Control": "no-cache"})

    def get_object(self, key, dl):
        m = OBJ_RE.match(key)
        if not m: return self._send(404, b"{}")
        room, fid, idx = m.groups()
        fp = part_path(room, fid, "t" if idx == "t" else int(idx))
        if not os.path.isfile(fp): return self._send(404, b"{}")
        size = os.path.getsize(fp); start, end, code = 0, size - 1, 200
        rg = self.headers.get("Range")
        if rg and re.match(r"bytes=\d*-\d*$", rg):
            a, b = rg[6:].split("-")
            if a == "" and b: start = max(0, size - int(b))
            else:
                start = int(a or 0)
                if b: end = min(size - 1, int(b))
            if start > end or start >= size: return self._send(416, b"", "text/plain", {"Content-Range": "bytes */%d" % size})
            code = 206
        rec = M["files"].get(fid, {})
        ctype = "image/jpeg" if idx == "t" else (rec.get("mime") if rec.get("parts") == 1 and rec.get("mime") else "application/octet-stream")
        h = {"Accept-Ranges": "bytes"}
        if code == 206: h["Content-Range"] = "bytes %d-%d/%d" % (start, end, size)
        if dl: h["Content-Disposition"] = "attachment; filename*=UTF-8''" + urllib.parse.quote(dl)
        n = end - start + 1
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(n))
        self.send_header("Access-Control-Allow-Origin", "*")
        for k, v in h.items(): self.send_header(k, v)
        self.end_headers()
        if self.command == "HEAD": return
        with open(fp, "rb") as f:
            f.seek(start); left = n
            while left > 0:
                chunk = f.read(min(1 << 20, left))
                if not chunk: break
                try: self.wfile.write(chunk)
                except Exception: return
                left -= len(chunk)

    def do_POST(self):
        u = urllib.parse.urlparse(self.path); p = urllib.parse.unquote(u.path)
        m = re.match(r"^/storage/v1/object/transfers/(.+)$", p)
        if m: return self.put_object(m.group(1))
        m = re.match(r"^/rest/v1/rpc/(\w+)$", p)
        if m:
            n = int(self.headers.get("Content-Length") or 0)
            try: body = json.loads(self.rfile.read(n) or b"{}")
            except Exception: return self._send(400, {"message": "bad json"})
            try:
                with LOCK: res = self.rpc(m.group(1), body)
                return self._send(200, res if res is not None else b"")
            except ValueError as e: return self._send(400, {"message": str(e)})
        self._send(404, b"{}")

    def put_object(self, key):
        m = OBJ_RE.match(key); n = int(self.headers.get("Content-Length") or 0)
        if not m:
            self.rfile.read(n); return self._send(400, {"error": "bad path"})
        room, fid, idx = m.groups(); fp = part_path(room, fid, "t" if idx == "t" else int(idx))
        if os.path.exists(fp):
            self.rfile.read(n); return self._send(400, {"statusCode": "409", "error": "Duplicate", "message": "The resource already exists"})
        os.makedirs(os.path.dirname(fp), exist_ok=True); tmp = fp + ".part"; left = n
        try:
            with open(tmp, "wb") as f:
                while left > 0:
                    chunk = self.rfile.read(min(1 << 20, left))
                    if not chunk: raise IOError("client closed")
                    f.write(chunk); left -= len(chunk)
            os.replace(tmp, fp)
        except Exception:
            try: os.remove(tmp)
            except Exception: pass
            self.close_connection = True; return
        self._send(200, {"Key": "transfers/" + key})

    def rpc(self, fn, b):
        room = b.get("p_room")
        if fn == "tf_usage": return sum(f["size"] for f in M["files"].values())
        if room is not None and not ROOM_RE.match(str(room)): raise ValueError("bad room")
        if fn == "tf_add":
            fid = b["p_id"]
            if not ID_RE.match(fid): raise ValueError("bad id")
            if fid in M["files"]: return None
            rec = {"id": fid, "room": room, "name": str(b["p_name"])[:200], "size": max(int(b["p_size"]), 0), "mime": str(b.get("p_mime") or "")[:100], "parts": int(b["p_parts"]), "has_thumb": bool(b.get("p_thumb")), "created_at": now(), "deleted_at": None, "device": (b.get("p_device") or None)}
            if not (1 <= rec["parts"] <= 200): raise ValueError("bad parts")
            M["files"][fid] = rec; materialize(room, rec); save(); return None
        if fn == "tf_list":
            rows = [dict(f) for f in M["files"].values() if f["room"] == room]
            rows.sort(key=lambda f: f["created_at"], reverse=True)
            for r in rows: r.pop("room", None); r.pop("path", None)
            return rows
        if fn in ("tf_trash", "tf_restore"):
            f = M["files"].get(b["p_id"])
            if f and f["room"] == room: f["deleted_at"] = now() if fn == "tf_trash" else None; save()
            return None
        if fn == "tf_device_hello":
            k = room + "/" + b["p_device"]; d = M["devices"].get(k)
            if not re.match(r"^[a-f0-9]{8,40}$", b["p_device"]): raise ValueError("bad")
            if not d: d = M["devices"][k] = {"room": room, "device": b["p_device"], "first_seen": now(), "display_name": None}
            d.update(name=str(b["p_name"])[:60], state=str(b["p_state"])[:20], done=max(int(b["p_done"]), 0), total=max(int(b["p_total"]), 0), last_seen=now())
            save(); return None
        if fn == "tf_device_rename":
            d = M["devices"].get(room + "/" + b["p_device"])
            if d: d["display_name"] = (str(b["p_name"]).strip()[:60] or None); save()
            return None
        if fn == "tf_devices":
            out = []
            for d in sorted((d for d in M["devices"].values() if d["room"] == room), key=lambda d: d["first_seen"]):
                cnt = sum(1 for f in M["files"].values() if f["room"] == room and f.get("device") == d["device"])
                out.append({"device": d["device"], "name": d.get("display_name") or d["name"], "state": d["state"], "done": d["done"], "total": d["total"], "first_seen": d["first_seen"], "last_seen": d["last_seen"], "files": cnt})
            return out
        raise ValueError("unknown function")

def main():
    os.makedirs(ROOT, exist_ok=True)
    print("Downloading the site files...")
    ensure_site()
    srv = ThreadingHTTPServer(("0.0.0.0", PORT), H); srv.daemon_threads = True
    print("\n  Media Transfer receiver is running.\n")
    print("  Open on THIS laptop:   http://localhost:%d" % PORT)
    for ip in lan_ips(): print("  Phones (same Wi-Fi):   http://%s:%d" % (ip, PORT))
    print("\n  Files are saved in:    %s\n  Press Ctrl+C to stop.\n" % ROOT)
    try: srv.serve_forever()
    except KeyboardInterrupt: print("bye")

if __name__ == "__main__": main()
