"""Tests unitaires de la mémoire avant l'attaque."""
import unittest

from tools.research import trend_decay as td
from tools.research.test_trend_wick_alert import UP, DOWN, LOW, series

NEUTRAL = (101, 103, 99)
ATTACK = (99, 101, 96)


def history(prices, strengths, force=.2, pressure=.4):
    rows = series(prices, force, pressure)
    for row, strength in zip(rows, strengths, strict=True):
        row["dailyStrength"] = {(s, 30): strength for s in (-1, 1)}
    return rows


class DecayTest(unittest.TestCase):
    def test_freeze_prior_excludes_attack_and_earlier_regime(self):
        rows = history([UP, UP, NEUTRAL, ATTACK, LOW, LOW], [0, .8, .6, 0, 0, 0])
        entry = dict(index=4)
        policy = td.Policy(10, "price")
        policy(rows, 4, 1, -1, 30, entry)
        self.assertEqual((entry["history"], entry["prior"], entry["attack"]), (2, .7, rows[3]["date"]))
        self.assertEqual(td.before_attack(rows, 4, 1, -1, 30, 1), (3, 1, .6))
        self.assertEqual(policy(rows, 5, 1, -1, 30, entry), policy(rows[:6], 5, 1, -1, 30, dict(index=4)))
        self.assertEqual(entry["prior"], .7)

    def test_recovery_restarts_attack(self):
        rows = history([UP, ATTACK, NEUTRAL, LOW], [.9, .8, .6, 0])
        self.assertEqual(td.before_attack(rows, 3, 0, -1, 30, 1), (3, 1, .6))

    def test_no_history_falls_back_to_old_threshold(self):
        rows = history([ATTACK, LOW], [.9, 0])
        entry = dict(index=1)
        _, level = td.Policy(5, "price")(rows, 1, 0, -1, 30, entry)
        self.assertEqual((entry["history"], entry["prior"], entry["decay"]), (0, "", 0))
        self.assertAlmostEqual(level, td.w.fraction("D5", .2, .4))

    def test_erosion_accelerates_and_pressure_lowers_threshold(self):
        rows = history([UP] * 10 + [LOW], [.8] * 10 + [0])
        def level(variant):
            return td.Policy(10, "price", variant)(rows, 10, 0, -1, 30, dict(index=10))[1]
        self.assertLess(level("full"), level("noDecay"))
        self.assertLess(level("full"), level("noPressure"))
        self.assertGreater(level("noDecay"), level("current"))

    def test_force_recovery_is_not_decay(self):
        rows = history([UP, LOW], [.1, 0])
        entry = dict(index=1)
        td.Policy(10, "price")(rows, 1, 0, -1, 30, entry)
        self.assertEqual(entry["decay"], 0)

    def test_fast_rule_requires_price_confirmation_on_alert_day(self):
        for close, expected in [(99, -1), (101, 1)]:
            rows = history([UP, (close, 102, 94)], [1, 0], 0, .8)
            result, _ = td.w.replay(rows, 30, 30, "CL", "D5", td.Policy(5, "fast"))
            self.assertEqual(result[-1], expected)
            self.assertEqual(td.w.replay(rows, 30, 30, "CL", "D5", td.Policy(5, "price"))[0][-1], 1)

    def test_early_evaluation_respects_enabled_directions(self):
        for first, last, mode, sign in [(UP, ATTACK, "CL", -1), (DOWN, NEUTRAL, "HC", 1)]:
            rows = history([first, last], [1, .1], 0, .8)
            for active, expected in [(mode, sign), ("CC", -sign)]:
                result, _ = td.w.replay(rows, 30, 30, active, "D5", early=td.early_threshold("full"))
                self.assertEqual(result[-1], expected)


if __name__ == "__main__":
    unittest.main()
