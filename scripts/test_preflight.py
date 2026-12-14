#!/usr/bin/env python3
"""Self-test for scripts/preflight.py: the checks must fire on known-bad code and stay quiet on good code."""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import preflight  # noqa: E402

BAD_CATCH = """
suspend fun f() {
    val x = try {
        lock.withLock { work() }
    } catch (e: CoreUnavailableException) {
        throw e
    } catch (t: Throwable) {
        null
    }
}
"""

GOOD_CATCH = """
suspend fun f() {
    val x = try {
        lock.withLock { work() }
    } catch (e: CoreUnavailableException) {
        throw e
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        null
    }
}
"""

NON_SUSPEND_CATCH = """
fun f() {
    try {
        work()
    } catch (t: Throwable) {
        null
    }
}
"""

SINGLE_CATCH_AFTER_CANCEL = """
suspend fun f() {
    try {
        delay(10)
    } catch (c: kotlinx.coroutines.CancellationException) {
        throw c
    } catch (t: Throwable) {
        1
    }
}
"""


class CoroutineCatchTest(unittest.TestCase):
    def test_flags_throwable_catch_around_withlock(self):
        self.assertEqual(1, len(preflight.coroutine_catch_errors(BAD_CATCH)))

    def test_accepts_cancellation_rethrow(self):
        self.assertEqual([], preflight.coroutine_catch_errors(GOOD_CATCH))

    def test_ignores_blocking_code(self):
        self.assertEqual([], preflight.coroutine_catch_errors(NON_SUSPEND_CATCH))

    def test_accepts_fully_qualified_cancellation(self):
        self.assertEqual([], preflight.coroutine_catch_errors(SINGLE_CATCH_AFTER_CANCEL))


class BalanceTest(unittest.TestCase):
    def test_balanced(self):
        self.assertEqual([], preflight.balance_errors('fun f() { val s = "${1 + (2)}" }'))

    def test_unclosed_brace(self):
        self.assertTrue(preflight.balance_errors("fun f() {"))

    def test_brace_in_string_is_ignored(self):
        self.assertEqual([], preflight.balance_errors('val s = "{"'))


if __name__ == "__main__":
    unittest.main()
