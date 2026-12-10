#!/usr/bin/env python3
"""Run the Kepler integration test suite (see README.md).

usage: run_all.py [--no-build] [-j N] [-v] [--list] [--timeout S] [pattern ...]
  pattern: scenario name or glob, e.g. smoke, server/badges, 'web/*', groups (= server/groups and web/groups)
"""
import argparse, fnmatch, glob, os, subprocess, sys, tempfile, time
from concurrent.futures import ThreadPoolExecutor

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'harness'))
import v14client  # noqa: E402


def scenarios():
    found = {'smoke': os.path.join(HERE, 'harness', 'smoke.py')}
    for area in ('server', 'web', 'browser'):
        for p in sorted(glob.glob(os.path.join(HERE, area, '*.py'))):
            found['%s/%s' % (area, os.path.basename(p)[:-3])] = p
    return found


def run(name, path, logdir, timeout, verbose):
    log = os.path.join(logdir, name.replace('/', '_') + '.log')
    start = time.time()
    with open(log, 'w') as out:
        proc = subprocess.Popen([sys.executable, path], stdout=out, stderr=subprocess.STDOUT, cwd=HERE,
                                env=dict(os.environ, PYTHONDONTWRITEBYTECODE='1', PYTHONUNBUFFERED='1'))
        try:
            rc = proc.wait(timeout)
            result = {0: 'PASS', 77: 'SKIP'}.get(rc, 'FAIL')
        except subprocess.TimeoutExpired:
            proc.terminate()  # the scenario stops its servers and drops its DB on SIGTERM
            try:
                proc.wait(60)
            except subprocess.TimeoutExpired:
                proc.kill()
            result = 'TIMEOUT'
    text = open(log, errors='replace').read()
    fails = [l for l in text.splitlines() if l.rstrip().endswith(' FAIL') or ' FAIL ' in l]
    print('%-22s %-7s %5.0fs' % (name, result, time.time() - start), flush=True)
    if verbose or result in ('FAIL', 'TIMEOUT'):
        lines = text.splitlines()
        print('\n'.join('    | ' + l for l in (lines if verbose else lines[-60:])), flush=True)
    return name, result, time.time() - start, len(fails)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('patterns', nargs='*')
    ap.add_argument('--no-build', action='store_true', help='use the existing distZips')
    ap.add_argument('-j', '--jobs', type=int, default=1, help='scenarios in parallel (default 1)')
    ap.add_argument('-v', '--verbose', action='store_true', help='print the full output of every scenario')
    ap.add_argument('--list', action='store_true', help='list the scenarios and exit')
    ap.add_argument('--timeout', type=int, default=900, help='seconds per scenario (default 900)')
    a = ap.parse_args()

    allsc = scenarios()
    names = [n for n in allsc if not a.patterns or any(
        fnmatch.fnmatch(n, p) or fnmatch.fnmatch(n.split('/')[-1], p) for p in a.patterns)]
    if a.list or not names:
        print('\n'.join(names or ['no scenario matches %s' % a.patterns]))
        return 0 if names else 2
    if not a.no_build:
        print('building: ./gradlew distZip', flush=True)
        v14client.build_dist()
    logdir = tempfile.mkdtemp(prefix='kepler-tests-logs.')
    print('running %d scenario(s), logs in %s\n' % (len(names), logdir), flush=True)
    start = time.time()
    with ThreadPoolExecutor(max(1, a.jobs)) as ex:
        results = list(ex.map(lambda n: run(n, allsc[n], logdir, a.timeout, a.verbose), names))

    print('\n%-22s %-7s %6s  %s' % ('scenario', 'result', 'time', 'failed checks'))
    for name, result, secs, nfail in results:
        print('%-22s %-7s %5.0fs  %s' % (name, result, secs, nfail or ''))
    bad = [r for r in results if r[1] in ('FAIL', 'TIMEOUT')]
    print('\n%d passed, %d skipped, %d failed in %.0fs' % (sum(r[1] == 'PASS' for r in results),
                                                          sum(r[1] == 'SKIP' for r in results), len(bad), time.time() - start))
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
