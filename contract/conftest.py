"""Contract tests: the calls each Basil client makes, checked against basil-server.

Each test_<client>.py lists the endpoints that client calls (CALLS) and checks the response fields it reads.
When a client starts calling something new, add it to that file's CALLS.

Run from the hub with basil-server's virtualenv:  ../basil-server/.venv/bin/pytest contract
"""

from pathlib import Path

import pytest
from fastapi.testclient import TestClient
from starlette.routing import Match

from basil_server import app as app_module
from basil_server.app import create_app
from basil_server.config import Config


HUB = Path(__file__).resolve().parent.parent


def sibling(repo: str) -> Path:
	"""A sibling repo's folder. Run from a hub worktree named for a branch (Basil-gs1-codes), the same branch's
	worktree of the repo (basil-web-gs1-codes) comes first when there is one, so a feature is checked across repos."""
	suffix = HUB.name[len('Basil'):] if HUB.name.startswith('Basil-') else ''
	if suffix and (HUB.parent / (repo + suffix)).is_dir():
		return HUB.parent / (repo + suffix)
	return HUB.parent / repo


class Api:
	"""Calls /api with the key, checks the status and returns parsed JSON."""

	def __init__(self, client: TestClient, key: str):
		self.client = client
		self.key = key

	def call(self, method, path, json=None, expect=200, **kw):
		headers = kw.pop('headers', {})
		headers.setdefault('GROCY-API-KEY', self.key)
		res = self.client.request(method, '/api' + path, json=json, headers=headers, **kw)
		if expect is not None:
			assert res.status_code == expect, f'{method} {path} -> {res.status_code}: {res.text}'
		return res.json() if res.content and 'json' in res.headers.get('content-type', '') else None

	def get(self, path, expect=200, **kw):
		return self.call('GET', path, expect=expect, **kw)

	def post(self, path, json=None, expect=200, **kw):
		return self.call('POST', path, json=json if json is not None else {}, expect=expect, **kw)

	def put(self, path, json=None, expect=204, **kw):
		return self.call('PUT', path, json=json if json is not None else {}, expect=expect, **kw)


@pytest.fixture
def config(tmp_path, monkeypatch):
	monkeypatch.delenv('BASIL_API_KEY', raising=False)
	return Config(tmp_path / 'data')


@pytest.fixture
def app(config):
	return create_app(config)


@pytest.fixture
def api(app, config) -> Api:
	with TestClient(app) as client:
		key = (config.data_dir / 'initial-api-key.txt').read_text().strip()
		yield Api(client, key)


@pytest.fixture
def product(api):
	"""A product with a barcode, in the first location, counted in the first quantity unit."""
	loc = api.get('/objects/locations')[0]['id']
	qu = api.get('/objects/quantity_units')[0]['id']
	pid = api.post('/objects/products', {
		'name': 'Milk', 'location_id': loc, 'qu_id_purchase': qu, 'qu_id_stock': qu,
		'qu_id_consume': qu, 'qu_id_price': qu, 'min_stock_amount': 2, 'default_best_before_days': 7,
	})['created_object_id']
	api.post('/objects/product_barcodes', {'product_id': pid, 'barcode': '4006381333931'})
	return {'id': pid, 'barcode': '4006381333931', 'location_id': loc, 'qu_id': qu}


def _route_for(routes, scope):
	"""The route that would answer this request, looking inside included routers."""
	for route in routes:
		included = getattr(route, 'original_router', None)  # FastAPI 0.16x wraps include_router()
		if included is not None:
			prefix = route.include_context.prefix
			if scope['path'].startswith(prefix):
				found = _route_for(included.routes, {**scope, 'path': scope['path'][len(prefix):]})
				if found is not None:
					return found
			continue
		match, _ = route.matches(scope)
		if match == Match.FULL:
			return route
	return None


def served(app, method: str, path: str) -> str:
	"""'ok' if basil-server has a real route for this call, else why not ('missing' or 'stub (501)')."""
	route = _route_for(app.routes, {'type': 'http', 'path': '/api' + path, 'method': method, 'root_path': ''})
	if route is None:
		return 'missing'
	return 'stub (501)' if getattr(route, 'endpoint', None) is app_module._not_implemented else 'ok'


def check_calls(app, calls):
	problems = [f'{m} /api{p}: {served(app, m, p)}' for m, p in calls if served(app, m, p) != 'ok']
	assert not problems, 'basil-server does not serve:\n  ' + '\n  '.join(problems)
