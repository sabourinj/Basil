"""basil-ha (custom_components/basil/api.py): Home Assistant's dashboard. Reads the shopping lists, stock,
recipes, the meal plan and chores; ticks, adds and removes shopping list items, marks chores and meals done, and
runs the actions grocy's own integration has (stock, barcodes, chores, recipes, any object)."""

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
	('GET', '/objects/chores'),
	('GET', '/objects/chores_log'),
	('POST', '/chores/1/execute'),
	('GET', '/stock'),
	('GET', '/recipes/fulfillment'),
	('GET', '/files/productpictures/1'),
	('POST', '/stock/products/1/add'),
	('POST', '/stock/products/1/consume'),
	('POST', '/stock/products/1/open'),
	('POST', '/stock/products/1/inventory'),
	('GET', '/stock/products/by-barcode/1'),
	('GET', '/stock/products/1'),
	('GET', '/userfields/products/1'),
	('DELETE', '/objects/products/1'),
	('POST', '/stock/products/by-barcode/1/add'),
	('POST', '/stock/products/by-barcode/1/consume'),
	('POST', '/stock/products/by-barcode/1/open'),
	('POST', '/recipes/1/consume'),
	('POST', '/stock/shoppinglist/add-missing-products'),
	('POST', '/stock/shoppinglist/remove-product'),
	('POST', '/objects/chores'),
	('PUT', '/objects/chores/1'),
	('PUT', '/objects/meal_plan/1'),
	('DELETE', '/objects/meal_plan/1'),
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


def test_stock_on_hand_and_actions(api: Api, product):
	pid = product['id']
	api.post(f'/stock/products/{pid}/add', {'amount': 3, 'best_before_date': '2030-01-01'})
	api.post(f'/stock/products/{pid}/open', {'amount': 1, 'allow_subproduct_substitution': False})
	row = next(r for r in api.get('/stock') if r['product_id'] == pid)
	for field in ('amount', 'amount_aggregated', 'amount_opened', 'best_before_date'):
		assert field in row, field
	assert row['product']['name'] == 'Milk' and 'picture_file_name' in row['product']
	found = api.get(f"/stock/products/by-barcode/{product['barcode']}")
	assert found['product']['id'] == pid and float(found['stock_amount']) == 3
	assert {'name', 'name_plural'} <= set(found['quantity_unit_stock']) and 'next_due_date' in found
	api.post(f"/stock/products/by-barcode/{product['barcode']}/consume", {'amount': 1, 'spoiled': False})
	api.post(f"/stock/products/by-barcode/{product['barcode']}/add", {'amount': 1})
	api.post(f"/stock/products/by-barcode/{product['barcode']}/open", {'amount': 1})
	api.post(f'/stock/products/{pid}/consume', {'amount': 1, 'spoiled': True, 'transaction_type': 'consume',
	                                            'allow_subproduct_substitution': False})
	api.post(f'/stock/products/{pid}/inventory', {'new_amount': 0})
	assert float(api.get(f'/stock/products/{pid}')['stock_amount']) == 0
	api.post('/stock/shoppinglist/add-missing-products', {'list_id': 1}, expect=204)
	api.post('/stock/shoppinglist/remove-product', {'product_id': pid, 'product_amount': 1, 'list_id': 1}, expect=204)


def test_recipes_and_meals_done(api: Api, product):
	recipe = api.post('/objects/recipes', {'name': 'Porridge', 'base_servings': 1})['created_object_id']
	api.post('/objects/recipes_pos', {'recipe_id': recipe, 'product_id': product['id'], 'amount': 1, 'qu_id': product['qu_id']})
	ful = next(f for f in api.get('/recipes/fulfillment') if f['recipe_id'] == recipe)
	assert 'need_fulfilled' in ful and 'missing_products_count' in ful
	api.post(f"/stock/products/{product['id']}/add", {'amount': 1})
	api.post(f'/recipes/{recipe}/consume', expect=204)
	meal = api.post('/objects/meal_plan', {'day': '2026-12-25', 'type': 'note', 'note': 'Tacos'})['created_object_id']
	api.put(f'/objects/meal_plan/{meal}', {'done': 1})
	assert int(api.get(f'/objects/meal_plan/{meal}')['done']) == 1
	api.call('DELETE', f'/objects/meal_plan/{meal}', expect=204)


def test_chore_skip_reschedule_and_make(api: Api):
	chore = api.post('/objects/chores', {'name': 'Descale', 'period_type': 'manually'})['created_object_id']
	daily = api.post('/objects/chores', {'name': 'Feed the cat', 'period_type': 'daily'})['created_object_id']
	api.post(f'/chores/{daily}/execute', {'skipped': True})
	api.put(f'/objects/chores/{daily}', {'rescheduled_date': '2030-01-02 08:00:00',
	                                     'rescheduled_next_execution_assigned_to_user_id': None})
	row = next(c for c in api.get('/chores') if c['chore_id'] == daily)
	assert row['next_estimated_execution_time'].startswith('2030-01-02')
	assert any(c['chore_id'] == chore for c in api.get('/chores'))
	# what automations moved over from grocy's integration read: the description, and when it was last done
	api.put(f'/objects/chores/{chore}', {'description': 'Both kettles'})
	assert next(c for c in api.get('/objects/chores') if c['id'] == chore)['description'] == 'Both kettles'
	assert 'last_tracked_time' in next(c for c in api.get('/chores') if c['chore_id'] == daily)
	api.post(f'/chores/{chore}/execute', {})
	# when each chore was last done, skips left out, as grocy's integration shows it
	done = api.get('/objects/chores_log', params=[('query[]', 'skipped=0'), ('query[]', 'undone=0'), ('query[]', 'tracked_time>=2000-01-01')])
	assert {int(r['chore_id']) for r in done} == {chore} and all(r['tracked_time'] for r in done)
