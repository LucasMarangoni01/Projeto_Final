"""Ponte USB serial -> MQTT para demonstração educacional.
Não gera leituras, não interpreta concentrações e não controla atuadores.
"""
import argparse
import json
import os
import re
import sys
import time
import uuid

def parse_sample(line):
    # Somente uma linha inteira, numérica, produzida pelo dispositivo.
    if not isinstance(line, bytes) or len(line) > 128 or not line.endswith(b'\n'):
        return None
    value = line.strip()
    if not re.fullmatch(rb'[0-9]{1,5}', value):
        return None
    number = int(value)
    return number if 0 <= number <= 65535 else None

def make_payload(value, token):
    return json.dumps({
        "token": token,
        "idMensagem": uuid.uuid4().hex,
        "valorBruto": value,
        "coletadaEmEpochMs": time.time_ns() // 1_000_000,
    }, separators=(",", ":"))

def main():
    parser = argparse.ArgumentParser(description="Ponte serial de amostras de bancada FlangeGuard")
    parser.add_argument("--porta", required=True, help="Porta serial do dispositivo")
    parser.add_argument("--sensor", required=True, help="Código cadastrado no FlangeGuard")
    parser.add_argument("--baud", type=int, default=9600)
    parser.add_argument("--broker", default="127.0.0.1")
    parser.add_argument("--mqtt-port", type=int, default=None)
    parser.add_argument("--tls", action="store_true")
    args = parser.parse_args()
    token = os.environ.get("FG_SENSOR_TOKEN", "")
    if not token or len(token) > 128 or not re.fullmatch(r'[A-Za-z0-9_-]{1,60}', args.sensor):
        parser.error("Informe código válido e FG_SENSOR_TOKEN no ambiente.")
    if not args.tls and args.broker not in ("127.0.0.1", "localhost", "::1"):
        parser.error("Broker remoto exige TLS.")
    user = os.environ.get("FG_MQTT_USERNAME")
    password = os.environ.get("FG_MQTT_PASSWORD")
    if bool(user) != bool(password):
        parser.error("Informe usuário e senha MQTT juntos, quando necessários.")
    import serial
    import paho.mqtt.client as mqtt
    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2,
                         client_id="fg-serial-" + uuid.uuid4().hex)
    if args.tls:
        client.tls_set()
    if user:
        client.username_pw_set(user, password)
    client.connect(args.broker, args.mqtt_port or (8883 if args.tls else 1883), keepalive=30)
    client.loop_start()
    try:
        with serial.Serial(args.porta, args.baud, timeout=1) as device:
            device.reset_input_buffer()
            discarding = False
            topic = "monitoramento/flanges/" + args.sensor + "/telemetria"
            print("Ponte aguardando amostras reais da porta serial.", flush=True)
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
                if value is None or not client.is_connected():
                    continue
                info = client.publish(topic, make_payload(value, token), qos=1, retain=False)
                if info.rc != mqtt.MQTT_ERR_SUCCESS:
                    continue
                try:
                    info.wait_for_publish(timeout=2)
                except (RuntimeError, ValueError):
                    pass
    except KeyboardInterrupt:
        return 0
    except serial.SerialException:
        print("Porta serial indisponível. Nenhum dado fictício foi enviado.", file=sys.stderr)
        return 1
    finally:
        client.disconnect()
        client.loop_stop()
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
