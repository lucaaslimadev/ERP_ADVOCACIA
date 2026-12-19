# Servidor falso da WhatsApp Cloud API (só para a auditoria): registra o que o ERP enviaria e responde como a Meta.
import json, os, time, uuid
from http.server import BaseHTTPRequestHandler, HTTPServer
LOG = os.environ.get("LOG", "/log/whatsapp.jsonl")
FAIL = os.environ.get("FAIL_EVERY", "")  # ex.: "3" faz 1 a cada 3 envios falhar com 500
count = 0
class H(BaseHTTPRequestHandler):
    def do_POST(self):
        global count
        count += 1
        body = self.rfile.read(int(self.headers.get("Content-Length", 0)) or 0)
        entry = {"t": time.strftime("%Y-%m-%dT%H:%M:%S"), "path": self.path,
                 "auth": bool(self.headers.get("Authorization")), "body": json.loads(body or b"{}")}
        with open(LOG, "a") as f: f.write(json.dumps(entry, ensure_ascii=False) + "\n")
        if FAIL and count % int(FAIL) == 0:
            self.send_response(500); self.end_headers(); self.wfile.write(b'{"error":{"message":"falha simulada"}}'); return
        out = json.dumps({"messaging_product": "whatsapp", "messages": [{"id": "wamid.FAKE-" + uuid.uuid4().hex[:12]}]}).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json"); self.end_headers(); self.wfile.write(out)
    def log_message(self, *a): pass
HTTPServer(("0.0.0.0", 8080), H).serve_forever()
