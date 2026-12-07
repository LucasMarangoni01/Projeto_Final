"""Ponte USB -> HTTP local, exclusivamente para amostras de bancada."""
import argparse
import getpass
import os
import re
import sys
from urllib import request, error
from arduino_bridge import parse_sample, make_payload

class NoRedirect(request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

def main():
    parser = argparse.ArgumentParser(description="FlangeGuard - ponte HTTP local")
    parser.add_argument("--porta", required=True)
    parser.add_argument("--sensor", default="SENSOR-0001")
    parser.add_argument("--baud", type=int, default=9600)
    parser.add_argument("--http-port", type=int, default=80)
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9_-]{1,60}", args.sensor) or not 1 <= args.http_port <= 65535:
        parser.error("Código ou porta HTTP inválidos.")
    token = os.environ.get("FG_SENSOR_TOKEN") or getpass.getpass("Token do sensor: ")
    if not token or len(token) > 128:
        parser.error("Token ausente ou inválido.")
    try:
        import serial
    except ImportError:
        print("pyserial indisponível. Use a ponte PowerShell se permitida pelo SENAI.", file=sys.stderr)
        return 1
    opener = request.build_opener(request.ProxyHandler({}), NoRedirect())
    url = f"http://127.0.0.1:{args.http_port}/api/telemetria/leituras?codigo={args.sensor}"
    try:
        with serial.Serial(args.porta, args.baud, timeout=1) as device:
            device.reset_input_buffer()
            discarding = True
            print("Aguardando leituras numéricas do Arduino. Ctrl+C para sair.", flush=True)
            while True:
                line = device.read_until(b'\n', size=128)
                if not line:
                    continue
                if discarding:
                    discarding = not line.endswith(b'\n')
                    continue
                if not line.endswith(b'\n'):
                    discarding = True
                    continue
                value = parse_sample(line)
                if value is None or value > 1023:
                    continue
                body = make_payload(value, token).encode("utf-8")
                req = request.Request(url, data=body, headers={"Content-Type": "application/json"}, method="POST")
                try:
                    with opener.open(req, timeout=2) as response:
                        if response.status != 204:
                            print(f"Resposta inesperada: HTTP {response.status}", flush=True)
                        else:
                            print(f"Leitura {value} recebida pelo FlangeGuard.", flush=True)
                except error.HTTPError as exc:
                    print(f"HTTP {exc.code}: verifique configuração, sensor e token.", flush=True)
                    exc.close()
                    device.reset_input_buffer()
                    discarding = True
                except (error.URLError, TimeoutError, OSError):
                    print("Servidor local indisponível. Verifique o Spring Boot.", flush=True)
                    device.reset_input_buffer()
                    discarding = True
    except KeyboardInterrupt:
        return 0
    except serial.SerialException:
        print("Porta serial indisponível. Feche o Monitor Serial e confira a COM.", file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
