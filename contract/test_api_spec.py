"""The published API description (docs/api/openapi.json) is basil-server's current one, and a valid
OpenAPI 3.1 document. Regenerate it with:  uv run --project ../basil-server/server python scripts/api_spec.py"""

import importlib.util
import json
from pathlib import Path

from openapi_spec_validator import validate

HUB = Path(__file__).resolve().parent.parent
PUBLISHED = HUB / 'docs' / 'api' / 'openapi.json'


def _script():
	spec = importlib.util.spec_from_file_location('api_spec', HUB / 'scripts' / 'api_spec.py')
	module = importlib.util.module_from_spec(spec)
	spec.loader.exec_module(module)
	return module


def test_published_spec_is_current():
	script = _script()
	built = script.render(script.build())
	assert PUBLISHED.exists(), 'docs/api/openapi.json is missing: run scripts/api_spec.py'
	assert PUBLISHED.read_text(encoding='utf-8') == built, \
		'docs/api/openapi.json is out of date with basil-server: run scripts/api_spec.py'


def test_published_spec_is_valid_openapi():
	validate(json.loads(PUBLISHED.read_text(encoding='utf-8')))
