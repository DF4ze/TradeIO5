"""Règles de confirmation des alertes D1, sur séries synthétiques."""
import unittest

from tools.research import trend_wick_alert as w


def series(prices, force=0, risk=0):
    return [dict(date=w.t.DAYS[i], means={30: 100}, close=c, high=h, low=l,
                 atr=4, regression=0, support={(d, 30): (force, risk) for d in (-1, 1)})
            for i, (c, h, l) in enumerate(prices)]


def replay(rows, rule="R5", mode="HL"):
    return w.replay(rows, 30, 30, mode, rule)


UP, DOWN, LOW, HIGH = (106, 107, 104), (94, 95, 92), (99, 101, 94), (101, 106, 99)


class WickTest(unittest.TestCase):
    def test_wait_depends_on_strength_and_opposition(self):
        prices = [UP] + [LOW] * 6
        self.assertEqual(replay(series(prices, 1, 0))[0], [1] * 6 + [-1])
        self.assertEqual(replay(series(prices, 1, 1))[0], [1, 1] + [-1] * 5)
        self.assertEqual(replay(series(prices, 1, 1), "S5")[0], [1] * 6 + [-1])

    def test_reassess_without_backdating(self):
        rows = series([UP, LOW, LOW, LOW], 1)
        rows[-1]["support"][-1, 30] = (0, 0)
        signal, log = replay(rows)
        self.assertEqual(signal, [1, 1, 1, -1])
        self.assertEqual((len(log), log[0]["wait"], log[0]["days"]), (1, 5, 2))
        self.assertEqual(replay(rows[:-1])[0], signal[:-1])

    def test_outer_close_takes_priority(self):
        signal, log = replay(series([UP, LOW, DOWN], 1))
        self.assertEqual(signal, [1, 1, -1])
        self.assertEqual(log[0]["outcome"], "outer")
        self.assertEqual(replay(series([UP, DOWN]))[1], [])

    def test_cancel_at_mean_and_start_fresh(self):
        signal, log = replay(series([UP, LOW, (100, 103, 99), LOW, LOW]))
        self.assertEqual(signal, [1, 1, 1, 1, -1])
        self.assertEqual([e["outcome"] for e in log], ["cancel", "inner"])

    def test_upper_wick_and_disabled_side(self):
        rows = series([DOWN, HIGH, HIGH])
        self.assertEqual(replay(rows, mode="HC")[0], [-1, -1, 1])
        self.assertEqual(replay(rows, mode="CL")[0], [-1] * 3)

    def test_price_distance_and_expiry(self):
        rows = series([UP] + [LOW] * 6, 1)
        signal, log = replay(rows, "D5")
        self.assertEqual(signal, [1] * 7)
        self.assertEqual(log[0]["outcome"], "expired")
        rows[-1]["support"][-1, 30] = (1, .9)
        self.assertEqual(replay(rows, "D5")[0][-1], -1)
        self.assertEqual(replay(rows, "C5")[0][-1], 1)

    def test_regression_priority(self):
        rows = series([UP, LOW, LOW])
        rows[-1]["regression"] = 1
        signal, log = replay(rows)
        self.assertEqual(signal, [1, 1, 1])
        self.assertEqual(log[0]["flip"], 0)

    def test_no_incomplete_follow_up(self):
        signal, log = replay(series([UP, LOW, LOW]))
        row = dict(firstPivot=w.t.DAYS[1], end=w.t.DAYS[2])
        self.assertEqual(w.outcomes(log, row)[0]["outcome"], "open")
        audit = w.audit(log[0], signal, [1] * 3, w.t.DAYS[3])
        self.assertEqual((audit["held7"], audit["held30"]), ("", ""))


if __name__ == "__main__":
    unittest.main()
