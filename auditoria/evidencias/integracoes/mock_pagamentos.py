# Servidores falsos do Asaas (/asaas/v3) e da ZapSign (/zapsign/api/v1), só para a auditoria. Nada sai da máquina.
import json, os, time, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
LOG = "/log/pagamentos.jsonl"
PDF = b"%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj 2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj 3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF"
DOCS = {}
def nid(p): return p + uuid.uuid4().hex[:10]
class H(BaseHTTPRequestHandler):
    def _send(self, code, obj=None, raw=None, ctype="application/json"):
        data = raw if raw is not None else json.dumps(obj or {}).encode()
        self.send_response(code); self.send_header("Content-Type", ctype); self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data)
    def _log(self, body):
        with open(LOG, "a") as f:
            f.write(json.dumps({"t": time.strftime("%H:%M:%S"), "m": self.command, "path": self.path,
                                "auth": bool(self.headers.get("access_token") or self.headers.get("Authorization")), "body": body}, ensure_ascii=False) + "\n")
    def _body(self):
        n = int(self.headers.get("Content-Length", 0) or 0)
        return json.loads(self.rfile.read(n) or b"{}") if n else {}
    def do_GET(self): self.route(None)
    def do_DELETE(self): self.route(None)
    def do_POST(self): self.route(self._body())
    def route(self, body):
        p = self.path
        logged = dict(body or {})
        if "base64_pdf" in logged: logged["base64_pdf"] = f"<{len(logged['base64_pdf'])} chars>"
        self._log(logged)
        if p == "/files/signed.pdf": return self._send(200, raw=PDF, ctype="application/pdf")
        if p.startswith("/asaas/v3/customers"): return self._send(200, {"id": nid("cus_")})
        if p.startswith("/asaas/v3/payments") and self.command == "POST":
            time.sleep(float(os.environ.get("PAYMENT_DELAY", "0.8")))  # latência realista: expõe clique duplo
            pid = nid("pay_")
            return self._send(200, {"id": pid, "status": "PENDING", "invoiceUrl": f"https://sandbox.asaas.test/i/{pid}", "bankSlipUrl": f"https://sandbox.asaas.test/b/{pid}"})
        # Busca por externalReference (idempotência): a API real responde lista vazia quando não há cobrança.
        if p.startswith("/asaas/v3/payments?") and self.command == "GET": return self._send(200, {"data": [], "totalCount": 0, "hasMore": False})
        if p.endswith("/pixQrCode"): return self._send(200, {"payload": "00020126-PIX-FALSO", "encodedImage": "iVBORw0KGgo="})
        if p.startswith("/asaas/v3/payments") and self.command == "DELETE": return self._send(200, {"deleted": True})
        if p.startswith("/asaas/v3/invoices"): return self._send(200, {"id": nid("inv_"), "status": "SCHEDULED"})
        if p.startswith("/zapsign/api/v1/docs/") and self.command == "POST":
            t = nid("doc_"); DOCS[t] = body
            signers = [{"name": s.get("name"), "email": s.get("email"), "status": "new", "sign_url": f"https://sandbox.zapsign.test/s/{nid('')}"} for s in body.get("signers", [])]
            return self._send(200, {"token": t, "status": "pending", "signers": signers})
        if p.startswith("/zapsign/api/v1/docs/") and self.command == "GET":
            t = p.rstrip("/").split("/")[-1]
            return self._send(200, {"token": t, "status": "signed", "signed_file": "http://pagamentos:8080/files/signed.pdf",
                                    "signers": [{"name": "Signatário", "status": "signed"}]})
        self._send(404, {"error": "rota falsa não implementada"})
    def log_message(self, *a): pass
ThreadingHTTPServer(("0.0.0.0", 8080), H).serve_forever()
