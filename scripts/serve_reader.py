"""Loopback-only origin for Code Reader; only the static page and health are served."""
from __future__ import annotations

import argparse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
from urllib.parse import urlsplit


ROOT = Path(__file__).resolve().parents[1]
MARKER = b"leitor_codigos_mvp_v1"


def read_page(root: Path) -> bytes:
    page = root / "index.html"
    if page.is_symlink() or page.resolve().parent != root.resolve():
        raise ValueError("Invalid Code Reader page path.")
    with page.open("rb") as stream:
        content = stream.read(5 * 1024 * 1024 + 1)
    if len(content) > 5 * 1024 * 1024 or MARKER not in content:
        raise ValueError("Code Reader index.html missing or invalid.")
    return content


class CodeReaderHandler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        # The origin does not need request URLs/queries or scan data in logs.
        pass

    def _respond(self, *, body: bool):
        try:
            path = urlsplit(self.path).path
        except ValueError:
            self.send_error(400)
            return
        if path not in {"/", "/index.html", "/healthz"}:
            self.send_error(404)
            return
        try:
            content = read_page(self.server.reader_root)
        except (OSError, ValueError):
            self.send_error(503, "Code Reader unavailable")
            return
        if path == "/healthz":
            content = json.dumps({"status":"ok","application":"coder"}).encode("utf-8")
            content_type = "application/json"
        else:
            content_type = "text/html; charset=utf-8"
        self.send_response(200)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(content)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        if body:
            self.wfile.write(content)

    def do_GET(self):
        self._respond(body=True)

    def do_HEAD(self):
        self._respond(body=False)


def make_server(root: Path, port: int):
    read_page(root)
    server = ThreadingHTTPServer(("127.0.0.1", port), CodeReaderHandler)
    server.reader_root = root
    return server


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8200)
    args = parser.parse_args()
    if not 1024 <= args.port <= 65535:
        parser.error("port must be 1024–65535")
    with make_server(ROOT, args.port) as server:
        print(f"Code Reader listening at http://127.0.0.1:{args.port}/", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == "__main__":
    main()
