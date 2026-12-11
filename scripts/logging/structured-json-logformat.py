#!/usr/bin/env python3

#  SPDX-FileCopyrightText: 2026 INFO.nl
#  SPDX-License-Identifier: EUPL-1.2+

"""
Formats mixed JSON-structured and unstructured ZAC log output for human-readable terminal display.

Usage:
    tail -f <logfile> | python3 structured-json-logformat.py
    kubectl logs -f <pod> | python3 structured-json-logformat.py

Handles three types of lines:
  - JSON log entries (e.g. WildFly structured logging format):
      Rendered as a compact header line (timestamp, level, logger, thread),
      followed by the message. Embedded newlines in message strings (e.g. Java
      object toString() dumps) are expanded into real newlines.
      If a 'stackTrace' field is present (`exceptionOutputType=FORMATTED` of the JSON formatter),
      it is printed as the plain text stack trace that it already is.
      If an 'exception' field is present (the nested JSON of older logs), it is
      rendered as a traditional Java stack trace (ExceptionType: message /
      at Class.method(File.java:N)) with the full causedBy chain, instead of as
      a raw JSON object.
  - JVM GC log lines (e.g. from -Xlog:gc):
      Passed through unchanged.
  - Any other non-JSON lines:
      Passed through unchanged.
"""

import sys
import json
import os

# ANSI colors
FORCE_COLOR = os.environ.get('FORCE_COLOR', '').strip().lower() not in ('', '0', 'false', 'no')
USE_COLOR = FORCE_COLOR or (sys.stdout.isatty() and 'NO_COLOR' not in os.environ)
RESET  = '\033[0m' if USE_COLOR else ''
BOLD   = '\033[1m' if USE_COLOR else ''
DIM    = '\033[2m' if USE_COLOR else ''
RED    = '\033[31m' if USE_COLOR else ''
YELLOW = '\033[33m' if USE_COLOR else ''
GREEN  = '\033[32m' if USE_COLOR else ''
CYAN   = '\033[36m' if USE_COLOR else ''

LEVEL_COLORS = {
    'SEVERE':  RED + BOLD,
    'WARNING': YELLOW,
    'INFO':    GREEN,
    'DEBUG':   CYAN,
    'FINE':    DIM,
}

def format_exception(exc, depth=0):
    """Recursively render exception + causedBy chain as a traditional stack trace."""
    prefix = '' if depth == 0 else 'Caused by: '

    if not isinstance(exc, dict):
        return [f'{RED}{prefix}Exception{RESET}: {exc}']

    ex_type = exc.get('exceptionType', 'Exception')
    message  = exc.get('message', '')
    out = [f'{RED}{prefix}{ex_type}{RESET}: {message}']
    for f in exc.get('frames', []):
        if not isinstance(f, dict):
            out.append(f'{DIM}    at {f}{RESET}')
            continue
        cls     = f.get('class', '?')
        method  = f.get('method', '?')
        line_no = f.get('line')
        loc = f'{cls.split(".")[-1]}.java:{line_no}' if line_no else 'Unknown Source'
        out.append(f'{DIM}    at {cls}.{method}({loc}){RESET}')
    caused_by = exc.get('causedBy') or {}
    caused_by_exc = caused_by.get('exception') if isinstance(caused_by, dict) else caused_by
    if caused_by_exc:
        out.append('')
        out.extend(format_exception(caused_by_exc, depth + 1))
    return out

def format_stack_trace(stack_trace):
    # jboss-logmanager starts the formatted stack trace with ': ', as it is written to follow the message
    out = []
    for line in stack_trace.removeprefix(': ').rstrip('\n').split('\n'):
        if line.lstrip().startswith('at ') or line.lstrip().startswith('...'):
            out.append(f'{DIM}{line.replace(chr(9), "    ")}{RESET}')
        else:
            out.append(f'{RED}{line.replace(chr(9), "    ")}{RESET}')
    return out

def render_json(obj):
    ts     = obj.get('timestamp', '')
    level  = obj.get('level', 'INFO')
    logger = obj.get('loggerName', '')
    msg    = obj.get('message', '')
    thread = obj.get('threadName', '')

    level_color = LEVEL_COLORS.get(level, '')

    # Header line: timestamp  LEVEL  logger  [thread]
    print(f'{DIM}{ts}{RESET}  {level_color}{level:<8}{RESET}  {BOLD}{logger}{RESET}  {DIM}[{thread}]{RESET}')

    # Message — expand embedded \n (e.g. class Zaak { ... } toString dumps)
    if '\n' in msg:
        lines = msg.split('\n')
        print(f'  {lines[0]}')
        for l in lines[1:]:
            print(f'  {l}')
    else:
        print(f'  {msg}')

    # Exception — rendered as a traditional Java stack trace, not JSON
    stack_trace = obj.get('stackTrace')
    exc = obj.get('exception')
    if stack_trace:
        print()
        for line in format_stack_trace(stack_trace):
            print(f'  {line}')
    elif exc:
        print()
        for line in format_exception(exc):
            print(f'  {line}')

    print()
    sys.stdout.flush()

for raw in sys.stdin:
    raw = raw.rstrip('\r\n')
    try:
        render_json(json.loads(raw))
    except (json.JSONDecodeError, ValueError):
        print(raw)
        sys.stdout.flush()
