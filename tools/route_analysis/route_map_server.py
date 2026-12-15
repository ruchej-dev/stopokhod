#!/usr/bin/env python3
"""Static server for route_map.html plus GET/POST /api/edits saving route_edits.json."""
import json, os, sys, time
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer

ROOT = os.path.dirname(os.path.abspath(__file__))
EDITS_FILE = os.path.join(ROOT, 'route_edits.json')
MAX_BODY = 5 * 1024 * 1024


class Handler(SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=ROOT, **kwargs)

    def log_message(self, fmt, *args):
        sys.stderr.write('[route-map] ' + fmt % args + '\n')

    def _json(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False).encode('utf-8')
        self.send_response(status)
        self.send_header('Content-Type', 'application/json; charset=utf-8')
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Cache-Control', 'no-store')
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path.split('?')[0] == '/api/edits':
            if not os.path.exists(EDITS_FILE):
                self._json(200, {'protocol': 'stopokhod.route-edits', 'protocolVersion': 1, 'edits': []})
                return
            with open(EDITS_FILE, encoding='utf-8') as f:
                data = json.load(f)
            self._json(200, data)
            return
        super().do_GET()

    def do_POST(self):
        if self.path.split('?')[0] != '/api/edits':
            self._json(404, {'error': 'not found'})
            return
        length = int(self.headers.get('Content-Length', '0') or '0')
        if length <= 0 or length > MAX_BODY:
            self._json(400, {'error': 'invalid body size'})
            return
        try:
            data = json.loads(self.rfile.read(length).decode('utf-8'))
        except Exception as exc:
            self._json(400, {'error': f'bad json: {exc}'})
            return
        if data.get('protocol') != 'stopokhod.route-edits':
            self._json(400, {'error': 'unknown protocol'})
            return
        edits = data.get('edits')
        if not isinstance(edits, list):
            self._json(400, {'error': 'edits must be a list'})
            return
        data.setdefault('updatedAtEpochMs', int(time.time() * 1000))
        tmp = EDITS_FILE + '.tmp'
        with open(tmp, 'w', encoding='utf-8') as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
        os.replace(tmp, EDITS_FILE)
        self._json(200, {'ok': True, 'count': len(edits), 'savedAtEpochMs': data['updatedAtEpochMs']})


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8088
    server = ThreadingHTTPServer(('127.0.0.1', port), Handler)
    print(f'Route map server: http://127.0.0.1:{port}/route_map.html  (edits -> {EDITS_FILE})', flush=True)
    server.serve_forever()


if __name__ == '__main__':
    main()
