from pathlib import Path
import tempfile
import threading
import unittest
from urllib.error import HTTPError
from urllib.request import urlopen
import json

from scripts.serve_reader import make_server

class OriginTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        (self.root / "index.html").write_text("<html>leitor_codigos_mvp_v1</html>",encoding="utf-8")
        (self.root / ".git").mkdir()
        (self.root / ".git" / "config").write_text("private",encoding="utf-8")
        (self.root / ".env").write_text("private",encoding="utf-8")
        (self.root / "secret.txt").write_text("private",encoding="utf-8")
        self.server = make_server(self.root, 0)
        self.thread = threading.Thread(target=self.server.serve_forever,daemon=True)
        self.thread.start()
        self.base = f"http://127.0.0.1:{self.server.server_port}"
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)

    def test_only_page_and_health_allowed(self):
        for path in ("/", "/index.html", "/?reload=1"):
            with urlopen(self.base + path, timeout=2) as response:
                self.assertIn(b"leitor_codigos_mvp_v1",response.read())
                self.assertEqual(response.headers["Cache-Control"],"no-store")
        with urlopen(self.base + "/healthz",timeout=2) as response:
            self.assertEqual(json.load(response),{"status":"ok","application":"coder"})
        for path in ("/.git/config","/.env","/secret.txt","/%2e%2e/.env","/scripts/serve_reader.py","/anything"):
            with self.assertRaises(HTTPError) as raised:
                urlopen(self.base+path,timeout=2)
            self.assertEqual(raised.exception.code,404)
        self.assertEqual(self.server.server_address[0],"127.0.0.1")

    def test_unhealthy_when_page_removed(self):
        (self.root/"index.html").unlink()
        with self.assertRaises(HTTPError) as raised:
            urlopen(self.base+"/healthz",timeout=2)
        self.assertEqual(raised.exception.code,503)

if __name__ == "__main__":
    unittest.main()
