"""Turns `am instrument -r` output into PASS/FAIL lines. Usage: parse_instrument.py instrument.txt summary.txt"""
import re
import sys

lines = open(sys.argv[1]).read().splitlines()
results = {}
cls = tst = None
stack = []
instack = False
for line in lines:
    m = re.match(r'INSTRUMENTATION_STATUS: class=(\S+)', line)
    if m:
        cls = m.group(1).split('.')[-1]; instack = False; continue
    m = re.match(r'INSTRUMENTATION_STATUS: test=(\S+)', line)
    if m:
        tst = m.group(1); instack = False; continue
    m = re.match(r'INSTRUMENTATION_STATUS: stack=(.*)', line)
    if m:
        stack = [m.group(1)]; instack = True; continue
    if instack and not line.startswith('INSTRUMENTATION_'):
        stack.append(line); continue
    m = re.match(r'INSTRUMENTATION_STATUS_CODE: (-?\d+)', line)
    if m and cls and tst:
        instack = False
        code = m.group(1)
        key = f"{cls}.{tst}"
        if code == '1':
            results.setdefault(key, None); stack = []
        elif code == '0':
            results[key] = 'PASS'
        else:
            first = next((l for l in stack if l.strip()), '')
            results[key] = 'FAIL: ' + first.strip()[:220]
out = open(sys.argv[2], 'a')
p = f = 0
for k, v in results.items():
    line = f"{'PASS' if v == 'PASS' else 'FAIL'} {k}" + ('' if v == 'PASS' else f"  {v}")
    print(line); out.write(line + '\n')
    if v == 'PASS': p += 1
    else: f += 1
tail = re.search(r'INSTRUMENTATION_RESULT: shortMsg=(.*)', '\n'.join(lines))
if tail:
    print("runner:", tail.group(1)); out.write("runner: " + tail.group(1) + '\n')
open(sys.argv[2] + '.counts', 'w').write(f"{p} {f}")
