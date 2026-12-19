# Helper de auditoria: uso "source lib.sh"; login <jar> <email> <senha>; api <jar> METHOD path [json]
BASE=http://localhost:14201
ENVF=/Users/lucasmatheusdelima/Documents/Codex/2026-12-11/https-github-com-rafaelmpcaconde-alt-advocaciadanilo/outputs/advocaciaDanilo/auditoria/.env.auditoria
AE=$(grep ^ADMIN_EMAIL= $ENVF | cut -d= -f2-); AP=$(grep ^ADMIN_PASSWORD= $ENVF | cut -d= -f2-)
xsrf(){ awk '$6=="XSRF-TOKEN"{print $7}' "$1" | tail -1; }
login(){ rm -f "$1"; curl -s -c "$1" -b "$1" $BASE/api/session >/dev/null; curl -s -o /dev/null -w "login %{http_code} %{redirect_url}\n" -c "$1" -b "$1" -H "X-XSRF-TOKEN: $(xsrf $1)" --data-urlencode "username=$2" --data-urlencode "password=$3" $BASE/login; curl -s -c "$1" -b "$1" $BASE/api/session >/dev/null; }
api(){ local j=$1 m=$2 p=$3; shift 3; if [ -n "$1" ]; then curl -s -w " [HTTP %{http_code}]\n" -c $j -b $j -X $m -H "X-XSRF-TOKEN: $(xsrf $j)" -H 'Content-Type: application/json' --data "$1" $BASE$p; else curl -s -w " [HTTP %{http_code}]\n" -c $j -b $j -X $m -H "X-XSRF-TOKEN: $(xsrf $j)" $BASE$p; fi; }
psqlq(){ docker exec erp-auditoria-db-1 psql -U carreira -d carreira -Atc "$1"; }
