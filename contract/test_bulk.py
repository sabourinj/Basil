"""basil-bulk: the panel (hmi/basil_bulk.h) and its tools (tools/grocy.py, tools/setup_userfield.py)."""

from conftest import check_calls

CALLS = [
	('GET', '/objects/products'),
	('GET', '/stock/products/1'),
	('POST', '/stock/products/1/consume'),
	('POST', '/stock/products/1/inventory'),
	('POST', '/stock/shoppinglist/add-product'),
	('POST', '/objects/userfields'),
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
