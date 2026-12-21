"""Writes docs/api/openapi.json, basil-server's whole API as an OpenAPI 3.1 document: grocy's spec for the
grocy-compatible routes, with Basil's own (/basil, /admin) merged in. basil-server builds it
(basil_server/apidoc.py: build_spec), and serves the same document at /api/openapi/specification.

Run it from the hub after any basil-server change to its API or version:

	uv run --project ../basil-server/server python scripts/api_spec.py

contract/test_api_spec.py fails while the file is out of date.
"""

from __future__ import annotations

import json
import logging
import sys
import tempfile
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / 'docs' / 'api' / 'openapi.json'


def build() -> dict:
	from basil_server.apidoc import build_spec
	from basil_server.app import create_app
	from basil_server.config import Config

	logging.getLogger('basil_server').setLevel(logging.ERROR)  # the throwaway database's new-key warning
	with tempfile.TemporaryDirectory() as tmp:
		return build_spec(create_app(Config(Path(tmp) / 'data')))


def render(spec: dict) -> str:
	return json.dumps(spec, indent=2, ensure_ascii=False) + '\n'


def main() -> int:
	OUT.parent.mkdir(parents=True, exist_ok=True)
	text = render(build())
	OUT.write_text(text, encoding='utf-8', newline='\n')
	print(f'Wrote {OUT} ({len(text) // 1024} KB)')
	return 0


if __name__ == '__main__':
	sys.exit(main())
