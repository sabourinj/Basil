"""basil-ha (custom_components/basil/api.py): Home Assistant's dashboard. Reads the shopping lists, stock that
needs using up, the meal plan and chores; ticks, adds and removes shopping list items and marks chores done."""

from conftest import Api, check_calls

CALLS = [
	('GET', '/system/info'),
	('GET', '/user'),
	('GET', '/basil/me/modules'),
	('GET', '/objects/shopping_lists'),
	('GET', '/objects/uihelper_shopping_list'),
	('POST', '/objects/shopping_list'),
	('PUT', '/objects/shopping_list/1'),
	('DELETE', '/objects/shopping_list/1'),
	('GET', '/stock/volatile'),
	('GET', '/objects/locations'),
	('GET', '/objects/quantity_units'),
	('GET', '/objects/meal_plan'),
	('GET', '/objects/meal_plan_sections'),
	('GET', '/objects/recipes'),
	('GET', '/objects/products/1'),
	('GET', '/chores'),
	('POST', '/chores/1/execute'),
]


def test_every_call_is_served(app):
	check_calls(app, CALLS)


def test_connect(api: Api):
	info = api.get('/system/info')
	assert info['server']['name'] == 'basil-server' and info['server']['version']
	assert api.get('/user')[0]['id']  # grocy's shape: a list holding the one user
	modules = api.get('/basil/me/modules')
	for m in ('stock', 'shopping_list', 'meal_plan', 'chores'):
		assert modules[m] in ('none', 'view', 'edit', 'manage')


def test_shopping_list(api: Api, product):
	lst = api.get('/objects/shopping_lists')[0]
	assert lst['id'] and 'name' in lst
	api.post('/stock/shoppinglist/add-product', {'product_id': product['id'], 'product_amount': 2, 'note': 'oat'}, expect=204)
	note = api.post('/objects/shopping_list', {'shopping_list_id': lst['id'], 'note': 'Candles', 'amount': 1})['created_object_id']
	rows = {r['id']: r for r in api.get('/objects/uihelper_shopping_list')}
	milk = next(r for r in rows.values() if r['product_id'] == product['id'])
	for field in ('shopping_list_id', 'note', 'amount', 'done', 'product_name', 'qu_name', 'qu_name_plural', 'product_group_name'):
		assert field in milk, field
	assert milk['product_name'] == 'Milk' and milk['note'] == 'oat'
	assert rows[note]['product_id'] is None and rows[note]['note'] == 'Candles'

	api.put(f"/objects/shopping_list/{milk['id']}", {'done': 1})
	api.put(f'/objects/shopping_list/{note}', {'note': 'Birthday candles'})
	rows = {r['id']: r for r in api.get('/objects/uihelper_shopping_list')}
	assert int(rows[milk['id']]['done']) == 1 and rows[note]['note'] == 'Birthday candles'
	api.call('DELETE', f'/objects/shopping_list/{note}', expect=204)
	assert note not in {r['id'] for r in api.get('/objects/uihelper_shopping_list')}


def test_stock(api: Api, product):
	api.post(f"/stock/products/{product['id']}/add", {'amount': 1, 'best_before_date': '2020-01-01'})
	v = api.get('/stock/volatile', params={'due_soon_days': '5'})
	assert set(v) >= {'due_products', 'overdue_products', 'expired_products', 'missing_products'}
	row = next(r for r in v['overdue_products'] + v['expired_products'] if r['product_id'] == product['id'])
	assert row['best_before_date'] == '2020-01-01' and 'amount_aggregated' in row
	assert row['product']['name'] == 'Milk' and row['product']['location_id'] and row['product']['qu_id_stock']
	low = next(r for r in v['missing_products'] if r['id'] == product['id'])  # min stock 2, 1 in stock
	assert low['name'] == 'Milk' and float(low['amount_missing']) == 1 and low['product']['qu_id_stock']
	assert {'id', 'name'} <= set(api.get('/objects/locations')[0])
	assert {'id', 'name', 'name_plural'} <= set(api.get('/objects/quantity_units')[0])


def test_meal_plan(api: Api, product):
	recipe = api.post('/objects/recipes', {'name': 'Lasagna'})['created_object_id']
	section = api.post('/objects/meal_plan_sections', {'name': 'Dinner', 'sort_number': 30, 'time_info': '18:00'})['created_object_id']
	api.post('/objects/meal_plan', {'day': '2026-12-25', 'type': 'recipe', 'recipe_id': recipe, 'section_id': section, 'recipe_servings': 1})
	api.post('/objects/meal_plan', {'day': '2026-12-26', 'type': 'product', 'product_id': product['id'], 'section_id': section, 'product_amount': 1})
	rows = api.get('/objects/meal_plan', params=[('query[]', 'day>=2026-12-25'), ('query[]', 'day<=2026-12-25')])
	assert len(rows) == 1
	row = rows[0]
	for field in ('day', 'type', 'recipe_id', 'note', 'section_id', 'done', 'basil_school'):
		assert field in row, field
	sec = next(s for s in api.get('/objects/meal_plan_sections') if s['id'] == section)
	assert sec['name'] == 'Dinner' and sec['time_info'] == '18:00' and 'sort_number' in sec
	assert any(r['name'] == 'Lasagna' for r in api.get('/objects/recipes', params=[('query[]', 'type=normal')]))
	assert api.get(f"/objects/products/{product['id']}")['name'] == 'Milk'


def test_chores(api: Api):
	chore = api.post('/objects/chores', {'name': 'Feed the cat', 'period_type': 'daily'})['created_object_id']
	row = next(c for c in api.get('/chores') if c['chore_id'] == chore)
	for field in ('chore_name', 'next_estimated_execution_time', 'track_date_only', 'next_execution_assigned_to_user_id',
	              'is_paused', 'paused_until', 'next_execution_assigned_user'):
		assert field in row, field
	before = row['next_estimated_execution_time']
	api.post(f'/chores/{chore}/execute', {})
	after = next(c for c in api.get('/chores') if c['chore_id'] == chore)
	assert after['next_estimated_execution_time'] > before
