"""basil-android (data/remote/GrocyApi.kt): every API call the app makes must be served by basil-server.

The calls are read from GrocyApi.kt, so a new call in the app is checked without editing this file.
"""

import re
from pathlib import Path

from conftest import check_calls

ANDROID = Path(__file__).resolve().parents[2] / 'basil-android'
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


def test_server_lists_its_features(api):
	# Both apps read server.features to decide what to offer: the server's Gemini (no key here), its
	# barcode lookup (on unless an admin turns it off), and the product columns grocy hasn't got
	assert api.get('/system/info')['server']['features'] == ['barcode_lookup', 'product_brand', 'product_flags', 'product_fields', 'key_names', 'nav_order', 'field_scan', 'field_lookup', 'item_labels', 'codes_on_cards', 'start_screen', 'view_prefs', 'device_pairing', 'act_as', 'module_access', 'user_options']


def test_scan_a_barcode(api, product):
	# The scan screen: barcode -> product details, then add/consume with a transaction to undo
	pid = product['id']
	found = api.get(f"/stock/products/by-barcode/{product['barcode']}")
	assert found['product']['id'] == pid
	added = api.post(f'/stock/products/{pid}/add', {'amount': 2})
	assert added[0]['transaction_id']
	api.post(f"/stock/transactions/{added[0]['transaction_id']}/undo", expect=204)
