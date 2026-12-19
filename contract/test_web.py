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


def normalize(path: str) -> str:
	path = re.sub(r'\$\{[^}]*\}', '1', path).split('?')[0]
	return path + 'x' if path.endswith('/') else path  # '/files/userfiles/' + name


def web_calls():
	calls = set()
	for js in WWW.glob('*.js'):
		if js.name in ('mock.js', 'config.js'):
			continue  # the demo's fake server, and settings
		src = js.read_text(encoding='utf-8')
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
