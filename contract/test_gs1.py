"""GS1 2D codes (sabourinj/Basil#46): basil-server, basil-web, basil-android and basil-ios each read GS1 Digital Link
QR codes and GS1 Data Matrix codes with their own copy of one reader, and gs1_cases.json holds the cases they must
agree on.

basil-server, basil-android and basil-ios test their readers against a copy of gs1_cases.json in their own repo (so
their tests run alone, as GitHub Actions runs the server's); these tests check the copies match. basil-web has no test
runner, so its gs1.js is run here, in V8 through mini-racer (uv fetches it)."""

import json
import shutil
import subprocess
import sys
from pathlib import Path

import pytest

from conftest import HUB, sibling

CASES_FILE = HUB / 'contract' / 'gs1_cases.json'
CASES = json.loads(CASES_FILE.read_text(encoding='utf-8'))
COPIES = {
	'basil-server': Path('server/tests/gs1_cases.json'),
	'basil-android': Path('app/src/test/resources/gs1_cases.json'),
	'basil-ios': Path('BasilKit/Tests/BasilKitTests/gs1_cases.json'),
}
GS1_JS = sibling('basil-web') / 'basil' / 'www' / 'gs1.js'

RUN_JS = r'''
import json, sys
from py_mini_racer import MiniRacer
source, cases = open(sys.argv[1], encoding='utf-8').read(), json.load(open(sys.argv[2], encoding='utf-8'))
js = MiniRacer()
js.eval(source)
js.eval('var CASES = ' + json.dumps(cases))
print(js.eval('JSON.stringify(CASES.cases.map(function (c) { return BasilGs1.parse(c.code, CASES.today); }))'))
'''


@pytest.mark.parametrize('repo', COPIES)
def test_each_copy_matches_the_hub(repo):
	copy = sibling(repo) / COPIES[repo]
	assert copy.is_file(), f'{repo} is expected to test its GS1 reader against {copy}'
	assert json.loads(copy.read_text(encoding='utf-8')) == CASES, f'{copy} differs from {CASES_FILE}: copy the hub\'s over it'


@pytest.fixture(scope='module')
def web_results():
	assert GS1_JS.is_file(), f'basil-web is expected to read GS1 codes in {GS1_JS}'
	try:
		from py_mini_racer import MiniRacer  # noqa: F401
		cmd = [sys.executable, '-c', RUN_JS]
	except ImportError:
		uv = shutil.which('uv')
		if not uv:
			pytest.skip('needs mini-racer, or uv to fetch it')
		cmd = [uv, 'run', '--no-project', '--with', 'mini-racer>=0.12', 'python', '-I', '-c', RUN_JS]
	out = subprocess.run(cmd + [str(GS1_JS), str(CASES_FILE)], capture_output=True, text=True, encoding='utf-8', timeout=300)
	assert out.returncode == 0, out.stderr
	return json.loads(out.stdout)


@pytest.mark.parametrize('index', range(len(CASES['cases'])), ids=[c['name'] for c in CASES['cases']])
def test_web_reader(web_results, index):
	case = CASES['cases'][index]
	assert web_results[index] == case['expected'], case['code']
