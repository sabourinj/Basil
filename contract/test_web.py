"""basil-web (basil/www/*.js): every API call the web app makes must be served by basil-server.

The calls are read from the source, so a new call in basil-web is checked without editing this file.
"""

import re
from pathlib import Path

from conftest import check_calls

WWW = Path(__file__).resolve().parents[2] / 'basil-web' / 'basil' / 'www'
HELPERS = {'get': 'GET', 'post': 'POST', 'put': 'PUT', 'del': 'DELETE'}
# get('/path'), post(`/path/${id}`, ...), raw('PUT', '/files/...' + name, ...)
HELPER_CALL = re.compile(r"\b(get|post|put|del)\(\s*['`](/[^'`]+)['`]")
RAW_CALL = re.compile(r"\braw\(\s*'([A-Z]+)',\s*['`](/[^'`]+)['`]")

# Calls the scan can't see: paths built in variables, or fetch() outside the helpers
EXTRA = [
	('GET', '/files/productpictures/eA=='),
	('GET', '/files/recipepictures/eA=='),
	('GET', '/files/userfiles/eA=='),
	('POST', '/admin/login'),
	# ai.js: Gemini through the server, when it lists the "gemini" feature
	('GET', '/basil/gemini/v1beta/models'),
	('POST', '/basil/gemini/v1beta/models/gemini-flash-latest:generateContent'),
]


HOLE = '\x00'  # where a ${...} was


def fill_holes(src: str) -> str:
	"""The source with every ${...} in a template literal made one HOLE, innermost first, so a template inside
	one (`/x${id ? `?id=${id}` : ''}`) doesn't end the path at its backtick."""
	while True:
		filled = re.sub(r'\$\{[^{}`]*\}', HOLE, src)
		filled = re.sub(r'\$\{[^{}]*?`[^`]*`[^{}]*?\}', HOLE, filled)
		if filled == src:
			return src
		src = filled


def normalize(path: str) -> str:
	path = re.sub(r'(?<=/)' + HOLE, '1', path)  # /stock/${id}: a path segment
	path = re.split('[?' + HOLE + ']', path)[0]  # /x${query}: what's after it is the query
	return path + 'x' if path.endswith('/') else path  # '/files/userfiles/' + name


def web_calls():
	calls = set()
	for js in WWW.glob('*.js'):
		if js.name in ('mock.js', 'config.js'):
			continue  # the demo's fake server, and settings
		src = fill_holes(js.read_text(encoding='utf-8'))
		calls |= {(HELPERS[m], normalize(p)) for m, p in HELPER_CALL.findall(src)}
		calls |= {(m, normalize(p)) for m, p in RAW_CALL.findall(src)}
	return sorted(calls)


def test_the_scan_finds_the_calls():
	assert WWW.is_dir(), f'basil-web is expected next to the hub, at {WWW}'
	assert len(web_calls()) > 60, 'the scan found too few calls: has basil-web changed how it calls the API?'


def test_every_call_is_served(app):
	check_calls(app, web_calls() + EXTRA)


def test_connect_screen(api):
	# The connect screen and the header read these
	assert api.get('/system/info')['grocy_version']
	assert api.get('/system/config')
	assert api.get('/user')


def test_act_as(api):
	# More > Account: an admin acts as another user with the BASIL-ACT-AS header, and
	# /admin/me says who is behind it
	assert 'act_as' in api.get('/system/info')['server']['features']
	api.post('/users', {'username': 'sam', 'password': 'samsamsam'}, expect=204)
	sam = next(u['id'] for u in api.get('/users') if u['username'] == 'sam')
	me = api.get('/admin/me', headers={'BASIL-ACT-AS': str(sam)})
	assert me['user']['username'] == 'sam'
	assert me['acting_by']['username'] == 'admin'


def test_connect_a_phone(api):
	# More > Account: any user makes an API key for their own phone, shown as a QR code
	key = api.post('/admin/api-keys', {'description': 'Phone'})
	assert key['api_key'] and key['id']
	assert 'public_url' in api.get('/admin/me')


def test_module_access(api):
	# Both apps read the caller's level for each module (None, View, Edit, Manage) to hide a module
	# or make it read-only, when the server lists "module_access"
	assert 'module_access' in api.get('/system/info')['server']['features']
	api.post('/users', {'username': 'kim', 'password': 'kimkimkim'}, expect=204)
	kim = next(u['id'] for u in api.get('/users') if u['username'] == 'kim')
	api.put(f'/admin/users/{kim}/modules', {'modules': {'chores': 'none', 'stock': 'view'}}, expect=200)
	mine = api.get('/basil/me/modules', headers={'BASIL-ACT-AS': str(kim)})
	assert mine['chores'] == 'none' and mine['stock'] == 'view' and mine['recipes'] == 'edit'
	assert api.get('/basil/me/modules')['stock'] == 'manage'


def test_user_options(api):
	# Both apps read what an admin set for the user: Scan only (the device can't turn it off) and
	# whether AI is allowed at all, when the server lists "user_options"
	assert 'user_options' in api.get('/system/info')['server']['features']
	api.post('/users', {'username': 'lee', 'password': 'leeleelee'}, expect=204)
	lee = next(u['id'] for u in api.get('/users') if u['username'] == 'lee')
	api.put(f'/admin/users/{lee}/modules', {'scan_only': True}, expect=200)
	api.put(f'/admin/users/{lee}/ai', {'allowed': False})
	assert api.get('/basil/me', headers={'BASIL-ACT-AS': str(lee)}) == {'scan_only': True, 'ai_allowed': False}
