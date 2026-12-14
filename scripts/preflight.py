#!/usr/bin/env python3
"""
Static pre-flight check for the Kotlin sources. It is NOT a compiler - it only catches the cheap,
common breakages before a slow Gradle build (or when no Android SDK is at hand):

  1. unbalanced (), [], {} - string, raw-string, template, char-literal and comment aware
  2. `package` line that does not match the directory
  3. `import com.kestrel...` of a symbol that is declared nowhere in the project
  4. duplicate top-level type names inside one package
  5. tab characters / trailing merge-conflict markers

  6. coroutine safety: `catch (Throwable/Exception)` around a cancellable call (withLock, delay,
     withContext, await, join, ...) without a preceding `catch (CancellationException)` - such a
     catch turns a cancelled scan into a bogus "failed" result
  7. `!!`, GlobalScope and runBlocking in production code
  8. every R.string.<name> used in Kotlin exists in values/strings.xml
  9. versionPatch in app/build.gradle.kts equals the newest `## vNN` heading in CHANGES.md
 11. no production Kotlin file longer than MAX_FILE_LINES (keeps the big-file refactor from regressing)
 10. manifest hygiene: allowBackup=false, no unexpected exported components

Usage: python3 scripts/preflight.py        (exit code 1 when something is found)
"""
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
SRC = os.path.join(ROOT, "app", "src")
GENERATED = {"BuildConfig"}
MAX_FILE_LINES = 600
PAIRS = {")": "(", "]": "[", "}": "{"}
CHAR_RE = re.compile(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\\n])'")


def balance_errors(text):
    errs, stack = [], []
    i, n, line, mode = 0, len(text), 1, "code"
    while i < n:
        c = text[i]
        if c == "\n":
            line += 1
        if mode == "code":
            if text.startswith("//", i):
                j = text.find("\n", i)
                if j < 0:
                    break
                i = j
                continue
            if text.startswith("/*", i):
                j = text.find("*/", i + 2)
                if j < 0:
                    errs.append((line, "unterminated block comment"))
                    break
                line += text.count("\n", i, j)
                i = j + 2
                continue
            if text.startswith('"""', i):
                mode, i = "raw", i + 3
                continue
            if c == '"':
                mode, i = "str", i + 1
                continue
            if c == "'":
                m = CHAR_RE.match(text, i)
                if m:
                    i = m.end()
                    continue
            if c in "([{":
                stack.append((c, line, None))
            elif c in ")]}":
                if c == "}" and stack and stack[-1][0] == "T":
                    mode = stack.pop()[2]
                elif not stack or stack[-1][0] != PAIRS[c]:
                    errs.append((line, "unexpected '%s'" % c))
                else:
                    stack.pop()
        elif mode == "str":
            if c == "\\":
                i += 2
                continue
            if c == '"':
                mode = "code"
            elif c == "\n":
                errs.append((line - 1, "unterminated string literal"))
                mode = "code"
            elif c == "$" and text.startswith("{", i + 1):
                stack.append(("T", line, "str"))
                mode, i = "code", i + 2
                continue
        else:  # raw string
            if text.startswith('"""', i):
                while i < n and text[i] == '"':
                    i += 1
                mode = "code"
                continue
            if c == "$" and text.startswith("{", i + 1):
                stack.append(("T", line, "raw"))
                mode, i = "code", i + 2
                continue
        i += 1
    for ch, ln, _ in stack:
        errs.append((ln, "unclosed '%s'" % ch if ch != "T" else "unclosed string template"))
    if mode != "code":
        errs.append((line, "file ends inside a string"))
    return errs


CANCELLABLE = re.compile(r"\.withLock\b|\bdelay\(|\bwithContext\(|\.await\(|\.join\(\)|\bwithTimeout\w*\(|\bensureActive\(")
CATCH_RE = re.compile(r"\}\s*catch\s*\(\s*\w+\s*:\s*(?:kotlin\.)?(Throwable|Exception)\s*\)")


def _block_start(text, close):
    """Index of the `{` that matches the `}` at text[close]."""
    depth, i = 0, close
    while i >= 0:
        if text[i] == "}":
            depth += 1
        elif text[i] == "{":
            depth -= 1
            if depth == 0:
                return i
        i -= 1
    return -1


PRE_CATCH = re.compile(r"catch\s*\([^)]*\)\s*$")


def coroutine_catch_errors(text):
    """Heuristic (not a parser): see check 6 in the module docstring."""
    errs = []
    for m in CATCH_RE.finditer(text):
        close, clauses = m.start(), []
        body = None
        for _ in range(8):  # a try has only a handful of catch clauses
            start = _block_start(text, close)
            if start < 0:
                break
            head = text[max(0, start - 80):start]
            if re.search(r"\btry\s*$", head):
                body = text[start:close]
                break
            cm = PRE_CATCH.search(head)
            if not cm:
                break
            clauses.append(text[start - len(head) + cm.start():start])
            prev = text.rfind("}", 0, start - len(head) + cm.start())
            if prev < 0:
                break
            close = prev
        if body is None or not CANCELLABLE.search(body):
            continue
        if "CancellationException" in " ".join(clauses):
            continue
        line = text.count("\n", 0, m.start()) + 1
        errs.append((line, "catch (%s) around a cancellable call without a CancellationException catch" % m.group(1)))
    return errs


def string_usage_errors(texts, defined):
    errs = []
    for path, text in texts.items():
        if os.sep + "main" + os.sep not in path:
            continue
        for name in set(re.findall(r"\bR\.string\.([A-Za-z0-9_]+)", text)):
            if name not in defined:
                errs.append("%s: R.string.%s is not defined in values/strings.xml" % (os.path.relpath(path, ROOT), name))
    return errs


def version_errors():
    errs = []
    try:
        gradle = open(os.path.join(ROOT, "app", "build.gradle.kts"), encoding="utf-8").read()
        changes = open(os.path.join(ROOT, "CHANGES.md"), encoding="utf-8").read()
    except OSError:
        return errs
    patch = re.search(r"val versionPatch\s*=\s*(\d+)", gradle)
    head = re.search(r"^#+\s*v(\d+)", changes, re.M)
    if patch and head and patch.group(1) != head.group(1):
        errs.append("version mismatch: versionPatch=%s but newest CHANGES.md entry is v%s" % (patch.group(1), head.group(1)))
    return errs


def manifest_errors():
    errs = []
    path = os.path.join(SRC, "main", "AndroidManifest.xml")
    try:
        text = open(path, encoding="utf-8").read()
    except OSError:
        return errs
    if 'android:allowBackup="false"' not in text:
        errs.append("AndroidManifest: allowBackup must be false")
    exported = re.findall(r'<(activity|service|receiver|provider)\b[^>]*?android:name="([^"]+)"[^>]*?android:exported="true"', text, re.S)
    allowed = {".ui.MainActivity", ".vpn.KestrelTileService"}
    for kind, name in exported:
        if name not in allowed:
            errs.append("AndroidManifest: unexpected exported %s %s" % (kind, name))
    return errs


def kotlin_files():
    for base, _, files in os.walk(SRC):
        for f in files:
            if f.endswith(".kt"):
                yield os.path.join(base, f)


def main():
    problems = []
    texts = {}
    for path in kotlin_files():
        with open(path, encoding="utf-8") as fh:
            texts[path] = fh.read()

    declared = set()
    decl_re = re.compile(r"\b(?:class|object|interface|typealias|fun|val|var)\s+(?:<[^>]*>\s*)?(?:[A-Za-z0-9_.]+\.)?([A-Za-z_][A-Za-z0-9_]*)")
    for text in texts.values():
        declared.update(decl_re.findall(text))
        declared.update(re.findall(r"^\s*([A-Z][A-Z0-9_]+)\b[,;(\s]", text, re.M))  # enum entries

    strings_path = os.path.join(SRC, "main", "res", "values", "strings.xml")
    defined_strings = set(re.findall(r'<string\s+name="([^"]+)"', open(strings_path, encoding="utf-8").read()))
    problems += string_usage_errors(texts, defined_strings)
    problems += version_errors()
    problems += manifest_errors()

    top_level = {}
    for path, text in sorted(texts.items()):
        rel = os.path.relpath(path, ROOT)
        for ln, msg in balance_errors(text):
            problems.append("%s:%d: %s" % (rel, ln, msg))
        if "\t" in text:
            problems.append("%s: contains tab characters" % rel)
        if os.sep + "main" + os.sep in path:
            if text.count("\n") + 1 > MAX_FILE_LINES:
                problems.append("%s: %d lines (limit %d) - split it, see docs/ARCHITECTURE.md" % (rel, text.count("\n") + 1, MAX_FILE_LINES))
            for ln, msg in coroutine_catch_errors(text):
                problems.append("%s:%d: %s" % (rel, ln, msg))
            code = re.sub(r"//[^\n]*", "", text)
            for token in ("!!", "GlobalScope", "runBlocking"):
                if re.search(r"(?<![A-Za-z0-9_!=])" + re.escape(token) + r"(?![=])" if token == "!!" else r"\b" + token + r"\b", code):
                    problems.append("%s: forbidden construct %s in production code" % (rel, token))
        if re.search(r"^(<<<<<<<|>>>>>>>)", text, re.M):
            problems.append("%s: merge conflict marker" % rel)
        m = re.search(r"^package\s+([\w.]+)", text, re.M)
        if not m:
            problems.append("%s: no package line" % rel)
            continue
        pkg = m.group(1)
        directory = os.path.dirname(path)
        expected = pkg.replace(".", os.sep)
        if not directory.endswith(expected):
            problems.append("%s: package %s does not match its directory" % (rel, pkg))
        for name in re.findall(r"^(?:data |sealed |enum |abstract |open |internal |private |annotation |value )*(?:class|object|interface)\s+([A-Z]\w*)", text, re.M):
            key = (pkg, name, "test" if os.sep + "test" + os.sep in path else "main")
            if key in top_level and top_level[key] != rel:
                problems.append("%s: %s also declared in %s" % (rel, name, top_level[key]))
            top_level.setdefault(key, rel)
        for imp in re.findall(r"^import\s+(com\.kestrel[\w.]*)", text, re.M):
            symbol = imp.split(".")[-1]
            if symbol != "*" and symbol not in declared and symbol not in GENERATED and not symbol.startswith("R"):
                problems.append("%s: import %s - '%s' is declared nowhere" % (rel, imp, symbol))

    if problems:
        print("\n".join(problems))
        print("\n%d problem(s) in %d files" % (len(problems), len(texts)))
        return 1
    print("preflight OK: %d Kotlin files checked" % len(texts))
    return 0


if __name__ == "__main__":
    sys.exit(main())
