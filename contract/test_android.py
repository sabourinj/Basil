"""basil-android (data/remote/GrocyApi.kt): every API call the app makes must be served by basil-server.

The calls are read from GrocyApi.kt, so a new call in the app is checked without editing this file.
"""

import re

from conftest import check_calls, sibling

ANDROID = sibling('basil-android')
# get("stock"), get<T>("objects/products", filters), send(HttpMethod.Post, "stock/products/$id/add", ...)
GET_CALL = re.compile(r'\bget(?:<[^>]*>)?\(\s*"([^"]+)"')
SEND_CALL = re.compile(r'\bsend\(\s*HttpMethod\.(\w+),\s*"([^"]+)"')


def normalize(path: str) -> str:
	path = re.sub(r'\$\{[^}]*\}|\$[A-Za-z_][A-Za-z0-9_]*', '1', path).split('?')[0]
	return '/' + path.lstrip('/')


def android_calls():
	src = next(ANDROID.glob('app/src/main/**/data/remote/GrocyApi.kt')).read_text(encoding='utf-8')
	calls = {('GET', normalize(p)) for p in GET_CALL.findall(src)}
	calls |= {(m.upper(), normalize(p)) for m, p in SEND_CALL.findall(src)}
	return sorted(calls)


def test_the_scan_finds_the_calls():
	assert ANDROID.is_dir(), f'basil-android is expected next to the hub, at {ANDROID}'
	assert len(android_calls()) > 30, 'the scan found too few calls: has GrocyApi.kt changed how it calls the API?'


# GeminiClient.kt, not GrocyApi.kt: Gemini through the server, when it lists the "gemini" feature
GEMINI = [
	('GET', '/basil/gemini/v1beta/models'),
	('POST', '/basil/gemini/v1beta/models/gemini-flash-latest:generateContent'),
]


def test_every_call_is_served(app):
	check_calls(app, android_calls() + GEMINI)


# server?.features.orEmpty().contains("nav_order")
FEATURE_CHECK = re.compile(r'\bfeatures\.orEmpty\(\)\.contains\(\s*"([a-z_]+)"\s*\)')
# Listed only once an admin sets them up, which the test server hasn't: a Gemini key (gemini, dashboard_insights)
# or an Open Food Facts account (off_contribute)
NEEDS_SETUP = {'gemini', 'dashboard_insights', 'off_contribute'}


def android_features():
	found = set()
	for kt in ANDROID.glob('app/src/main/**/*.kt'):
		found |= set(FEATURE_CHECK.findall(kt.read_text(encoding='utf-8')))
	return found


def test_server_lists_its_features(api):
	# The app reads server.features to decide what to offer, so the server must list every feature the app
	# looks for. Read from the app's source, like the calls; the server may list more (other apps' features).
	wanted = android_features()
	assert len(wanted) > 10, 'the scan found too few features: has the app changed how it reads them?'
	listed = set(api.get('/system/info')['server']['features'])
	assert sorted(wanted - NEEDS_SETUP - listed) == []


def test_scan_a_barcode(api, product):
	# The scan screen: barcode -> product details, then add/consume with a transaction to undo
	pid = product['id']
	found = api.get(f"/stock/products/by-barcode/{product['barcode']}")
	assert found['product']['id'] == pid
	added = api.post(f'/stock/products/{pid}/add', {'amount': 2})
	assert added[0]['transaction_id']
	api.post(f"/stock/transactions/{added[0]['transaction_id']}/undo", expect=204)
