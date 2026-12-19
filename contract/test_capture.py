"""basil-capture (pi/basil_capture/grocy_client.py): scan to consume, undo, open, label, shopping list."""

import httpx

from conftest import check_calls

CALLS = [
	('GET', '/stock/products/by-barcode/4006381333931'),
	('POST', '/stock/products/by-barcode/4006381333931/consume'),
	('POST', '/stock/products/1/open'),
	('POST', '/stock/transactions/abc/undo'),
	('GET', '/stock/products/1/printlabel'),
	('POST', '/stock/shoppinglist/add-product'),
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


def test_errors_carry_error_message(api, product):
	# The Pi shows error_message on the display for 400s
	err = api.post(f"/stock/products/by-barcode/{product['barcode']}/consume", {'amount': 5}, expect=400)
	assert err['error_message']
	assert api.get('/stock/products/by-barcode/0000', expect=400)['error_message']
