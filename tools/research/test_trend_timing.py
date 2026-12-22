"""Contrôles hors ligne de la datation et des délais du benchmark."""
import unittest

from tools.research import trend_timing as t


class TimingTest(unittest.TestCase):
    def test_pivot_and_confirmation_differ(self):
        self.assertEqual(list(t.pivots([100, 120, 130, 125, 100, 90, 110], .2)),
                         [(0, 1, 1), (2, -1, 4), (5, 1, 6)])

    def test_no_credit_for_static_direction_or_short_bounce(self):
        prices = list(range(100, 140))
        self.assertEqual(t.evaluate([1] * 40, prices, 10, 30, 1)["status"], "already")
        self.assertEqual(t.evaluate([-1] * 10 + [1] * 6 + [-1] * 24, prices, 10, 30, 1)["status"], "miss")
        self.assertEqual(t.evaluate([-1] * 8 + [1] * 32, prices, 10, 30, 1)["lag"], -2)

    def test_lag_price_and_share(self):
        prices = list(range(200, 150, -1))
        e = t.evaluate([1] * 20 + [-1] * 30, prices, 10, 35, -1)
        self.assertEqual((e["lag"], e["movePct"], e["sharePct"]), (10, -5.263, 40))
        self.assertEqual(t.evaluate([1] * 25 + [-1] * 25, prices, 10, 35, -1)["status"], "late")

    def test_placebo_against_explicit_rotations(self):
        signal = [-1] * 9 + [1] * 18 + [-1] * 12 + [1] * 6
        prices = list(range(100, 145))
        events = [dict(pivot=t.DAYS[8], length=22, side="Bull")]
        hits = 0
        for offset in range(1, len(signal)):
            shifted = signal[offset:] + signal[:offset]
            hits += t.evaluate(shifted, prices, 8, 30, 1)["status"] == "on_time"
        self.assertEqual(t.placebo(signal, events), round(hits / (len(signal) - 1), 2))


if __name__ == "__main__":
    unittest.main()
