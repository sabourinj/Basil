"""basil-bulk: the panel (hmi/basil-bulk.yaml, hmi/basil_bulk.h) and its tools (tools/grocy.py,
tools/setup_userfield.py)."""

from basil_server.services import devices
from conftest import Api, check_calls

CALLS = [
	('GET', '/objects/products'),
	('GET', '/stock/products/1'),
	('POST', '/stock/products/1/consume'),
	('POST', '/stock/products/1/inventory'),
	('POST', '/stock/shoppinglist/add-product'),
	('POST', '/objects/userfields'),
	# basil-bulk.yaml's pairing screen, heartbeat and config refetch
	('POST', '/basil/devices/pair'),
	('GET', '/basil/devices/me/config'),
	('POST', '/basil/devices/me/heartbeat'),
]


def test_every_call_is_served(app):
	check_calls(app, CALLS)


def test_bulk_flag_comes_inline_with_product_pages(api, product):
	# setup_userfield.py makes a checkbox userfield; the panel pages through products and
	# keeps rows whose userfields[...] is ticked, because grocy can't filter on userfields.
	api.post('/objects/userfields', {'entity': 'products', 'name': 'bulk', 'caption': 'Bulk', 'type': 'checkbox'})
	api.put(f"/userfields/products/{product['id']}", {'bulk': '1'})
	page = api.get('/objects/products', params={'order': 'name', 'limit': 20, 'offset': 0})
	row = next(r for r in page if r['id'] == product['id'])
	assert str(row['userfields']['bulk']) == '1'


def test_product_card_fields(api, product):
	pid = product['id']
	api.post(f'/stock/products/{pid}/add', {'amount': 48})
	d = api.get(f'/stock/products/{pid}')
	assert d['product']['name'] == 'Milk'
	assert 'min_stock_amount' in d['product'] and 'active' in d['product']
	assert d['quantity_unit_stock']['name'] and 'name_plural' in d['quantity_unit_stock']
	assert float(d['stock_amount']) == 48


def test_use_one_and_correct_the_count(api, product):
	pid = product['id']
	api.post(f'/stock/products/{pid}/add', {'amount': 10})
	api.post(f'/stock/products/{pid}/consume', {'amount': 1})
	rows = api.post(f'/stock/products/{pid}/inventory', {'new_amount': 7})
	assert rows and rows[0]['transaction_type']
	assert float(api.get(f'/stock/products/{pid}')['stock_amount']) == 7


def test_pairing(api, product):
	# What the admin page's Add a device makes; the panel's code field upper-cases what's typed
	code = devices.new_code(1)['code']
	res = api.client.post('/api/basil/devices/pair', json={'code': f'{code[:4]}-{code[4:]}', 'kind': 'bulk',
		'name': 'Basil Bulk', 'hostname': 'basil-bulk-reterminal', 'hardware_id': 'aa:bb:cc:dd:ee:ff',
		'version': 'Dec 19 2026, 10:00:00'})
	assert res.status_code == 200, res.text
	paired = res.json()
	# The panel reads api_key, device.kind (an older server ignores kind and says capture),
	# settings.shopping_list_id and config_version (which products: their bulk column, migration 9009)
	assert paired['api_key'] and paired['device']['kind'] == 'bulk'
	assert paired['settings'] == {'shopping_list_id': 1}
	assert paired['mqtt'] is None and paired['config_version'] == 1

	panel = Api(api.client, paired['api_key'])
	assert panel.post('/basil/devices/me/heartbeat', {'version': 'Dec 19 2026, 10:00:00', 'uptime_sec': 60,
		'item_count': 0, 'sync_age_sec': -1, 'last_result': ''})['config_version'] == 1
	assert panel.get('/basil/devices/me/config')['settings'] == {'shopping_list_id': 1}
	# The key works on the grocy calls above
	assert any(r['id'] == product['id'] for r in panel.get('/objects/products', params={'limit': 20, 'offset': 0}))
	# ...and each product carries the bulk column the panel filters on
	assert all('bulk' in r for r in panel.get('/objects/products', params={'limit': 20, 'offset': 0}))
	# A used code: the panel shows the server's error_message
	res = api.client.post('/api/basil/devices/pair', json={'code': code, 'kind': 'bulk'})
	assert res.status_code == 403 and res.json()['error_message']
