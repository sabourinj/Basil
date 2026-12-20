"""basil-capture (pi/basil_capture/grocy_client.py): scan to consume, undo, open, label, shopping list.
And pairing with Basil Server (pi/basil_capture/pairing.py)."""

import httpx

from basil_server.services import devices
from conftest import Api, check_calls

CALLS = [
	('GET', '/stock/products/by-barcode/4006381333931'),
	('POST', '/stock/products/by-barcode/4006381333931/consume'),
	('POST', '/stock/products/1/open'),
	('POST', '/stock/transactions/abc/undo'),
	('GET', '/stock/products/1/printlabel'),
	('POST', '/stock/shoppinglist/add-product'),
	# A consume that finishes a leftover deletes the product: the flag is the product's own column on Basil
	# Server, a userfield on grocy
	('GET', '/objects/products/1'),
	('GET', '/userfields/products/1'),
	('DELETE', '/objects/products/1'),
	# pairing.py
	('POST', '/basil/devices/pair'),
	('GET', '/basil/devices/me/config'),
	('POST', '/basil/devices/me/heartbeat'),
]


def test_every_call_is_served(app):
	check_calls(app, CALLS)


def test_scan_consume_and_undo(api, product):
	pid, bc = product['id'], product['barcode']
	api.post(f'/stock/products/{pid}/add', {'amount': 3})

	# Lookup: reads product.id, product.name and stock_amount
	found = api.get(f'/stock/products/by-barcode/{bc}')
	assert found['product']['id'] == pid and found['product']['name'] == 'Milk'
	assert float(found['stock_amount']) == 3

	# Consume: reads each booking's amount and transaction_id
	bookings = api.post(f'/stock/products/by-barcode/{bc}/consume', {'amount': 1, 'spoiled': False})
	assert bookings and all('amount' in b and b.get('transaction_id') for b in bookings)
	assert abs(sum(b['amount'] for b in bookings)) == 1

	api.post(f"/stock/transactions/{bookings[0]['transaction_id']}/undo", expect=204)
	assert float(api.get(f'/stock/products/by-barcode/{bc}')['stock_amount']) == 3


def test_open_label_and_shopping_list(api, product, config):
	pid = product['id']
	api.post(f'/stock/products/{pid}/add', {'amount': 2})
	assert api.post(f'/stock/products/{pid}/open', {'amount': 1})
	# No printer set up: a 400 with error_message, which the display shows as "No label printer"
	assert api.get(f'/stock/products/{pid}/printlabel', expect=400)['error_message']
	# With one, a 200
	config.label_http_client = httpx.Client(transport=httpx.MockTransport(lambda r: httpx.Response(200, text='OK')))
	config.settings['LABEL_PRINTER_WEBHOOK'] = 'http://printer.test:8000/print'
	api.get(f'/stock/products/{pid}/printlabel')
	api.post('/stock/shoppinglist/add-product', {'product_id': pid, 'list_id': 1, 'product_amount': 1}, expect=204)


def test_finished_leftover_is_deleted(api, product):
	qu = product['qu_id']
	pid = api.post('/objects/products', {'name': 'Chili', 'location_id': product['location_id'], 'qu_id_purchase': qu,
		'qu_id_stock': qu, 'qu_id_consume': qu, 'qu_id_price': qu, 'leftover': 1})['created_object_id']
	# Reads the leftover column from the product, then deletes it
	assert api.get(f'/objects/products/{pid}')['leftover'] == 1
	api.call('DELETE', f'/objects/products/{pid}', expect=204)
	api.get(f'/objects/products/{pid}', expect=404)


def test_errors_carry_error_message(api, product):
	# The Pi shows error_message on the display for 400s
	err = api.post(f"/stock/products/by-barcode/{product['barcode']}/consume", {'amount': 5}, expect=400)
	assert err['error_message']
	assert api.get('/stock/products/by-barcode/0000', expect=400)['error_message']


def test_pairing(api):
	# What the admin page's Add a Capture makes
	code = devices.new_code(1)['code']
	# The scanner types lowercase; pairing sends no key
	res = api.client.post('/api/basil/devices/pair', json={'code': code.lower(), 'hostname': 'pantry-pi',
		'hardware_id': 'b8:27:eb:00:00:01', 'version': 'abc1234'})
	assert res.status_code == 200, res.text
	paired = res.json()
	# pairing.pair reads api_key and device.id; effective_config reads settings and mqtt
	assert paired['api_key'] and paired['device']['id'] and paired['device']['name'] == 'pantry-pi'
	assert {'consume_amount', 'spoil_on_consume', 'shopping_list_id', 'shopping_list_amount',
		'consume_timeout_sec', 'result_display_sec', 'beeps'} <= set(paired['settings'])
	assert paired['mqtt'] is None  # no broker set on the server
	assert paired['config_version'] == 1

	device = Api(api.client, paired['api_key'])
	assert device.get('/basil/devices/me/config')['device']['id'] == paired['device']['id']
	assert device.post('/basil/devices/me/heartbeat', {'version': 'abc1234', 'queue_depth': 0})['config_version'] == 1
	# The device's key works on the grocy calls above
	assert device.get('/system/info')['server']['name'] == 'basil-server'
	# A wrong code and a key that's no device's: what pairing.py reads as PairError and Unpaired
	assert api.client.post('/api/basil/devices/pair', json={'code': code}).status_code == 403
	api.get('/basil/devices/me/config', expect=404)
