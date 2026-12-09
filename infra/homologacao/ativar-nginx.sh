#!/bin/bash
set -Eeuo pipefail
root=/opt/rp-juridico-homologacao
config=/etc/nginx/sites-available/rpcaconde.com.br
limits=/etc/nginx/conf.d/rp-juridico-homologacao-limits.conf
nginx -t
if grep -Fq "include $root/nginx.conf;" "$config"; then
  nginx -t
  exit 0
fi
test ! -e "$limits"
copy="$root/nginx-pre-juridico-$(date -u +%Y%m%dT%H%M%SZ).conf"
cp -a "$config" "$copy"
restore() {
  cp -a "$copy" "$config"
  if test -f "$limits"; then unlink "$limits"; fi
  nginx -t && systemctl reload nginx
}
trap restore ERR
install -m 0644 "$root/nginx-limits.conf" "$limits"
python3 - "$config" "$root" <<'PY'
from pathlib import Path
import sys
path = Path(sys.argv[1])
root = sys.argv[2]
text = path.read_text()
canonical = '    location = /general-imoveis { return 308 https://www.rpcaconde.com.br/general-imoveis/; }'
anchor = '    include /opt/rp-imoveis-demo/infra/nginx-rp-imoveis.conf;'
assert text.count(anchor)==1 and text.count(canonical)==1
text = text.replace(anchor, anchor + '\n    include ' + root + '/nginx.conf;')
text = text.replace(canonical, '    include ' + root + '/nginx-canonical.conf;\n' + canonical)
path.write_text(text)
PY
nginx -t
systemctl reload nginx
trap - ERR
