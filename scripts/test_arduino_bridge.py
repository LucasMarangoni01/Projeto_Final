import json
import unittest
from unittest.mock import patch
from arduino_bridge import parse_sample, make_payload

class PonteTest(unittest.TestCase):
    def test_apenas_linhas_numericas_completas(self):
        self.assertEqual(parse_sample(b"0\r\n"), 0)
        self.assertEqual(parse_sample(b"123\n"), 123)
        self.assertEqual(parse_sample(b"65535\n"), 65535)
        for line in (b"", b"123", b"65536\n", b"-1\n", b"alarme:1\n", b"NaN\n", b"1.0\n", b"12\n34\n", b"9"*128+b"\n"):
            self.assertIsNone(parse_sample(line))

    def test_contrato_autenticado_sem_campos_de_alarme(self):
        with patch("arduino_bridge.time.time_ns", return_value=1_800_000_000_000_000_000):
            first = json.loads(make_payload(123, "fixture"))
            second = json.loads(make_payload(123, "fixture"))
        self.assertEqual(first["valorBruto"], 123)
        self.assertEqual(first["coletadaEmEpochMs"], 1_800_000_000_000)
        self.assertEqual(first["token"], "fixture")
        self.assertNotEqual(first["idMensagem"], second["idMensagem"])
        self.assertNotIn("vazamentoDetectado", first)
        self.assertNotIn("temperaturaC", first)

if __name__ == "__main__":
    unittest.main()
