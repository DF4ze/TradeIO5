"""Tests synthétiques des délais adaptatifs, sans historique de marché."""
import unittest

from tools.research import trend_adaptive as a
from tools.research import trend_sma_adaptive as sma


def sample(day, score=0., delta=0., fast=0., er=0., breakout=0, sma=0):
    return dict(date=a.t.DAYS[day], score=score, priceInAtr=delta, fastScore=fast,
                er10Signed=er, breakout=breakout, SMA=sma, enter=.3, exit=.1)


class AdaptiveTest(unittest.TestCase):
    def test_force_risk_and_symmetry(self):
        for side in (-1, 1):
            strong = sample(0, .6 * side, 2.5 * side)
            shock = sample(0, .6 * side, 2.5 * side, -.5 * side, -.5 * side, -side)
            self.assertEqual(a.confirmation(strong, side, "A10"), (10, 1., 0.))
            self.assertEqual(a.confirmation(shock, side, "A10"), (1, 1., 1.))
            self.assertEqual(a.confirmation(strong, side, "Asym")[0], 5 if side == 1 else 10)
            self.assertLess(a.confirmation(sample(0), side, "A10")[0], 10)

    def test_short_conflict_resets_streak(self):
        features = [sample(i) for i in range(6)]
        signal, audit = a.replay(features, "ST2", "F3", [1, -1, 1, -1, -1, -1])
        self.assertEqual(signal, [1, 1, 1, 1, 1, -1])
        self.assertEqual([x["streak"] for x in audit], [0, 1, 0, 1, 2, 3])

    def test_new_risk_can_reduce_delay_without_backdating(self):
        features = [sample(i, .6, 2.5) for i in range(3)] + [sample(3, fast=-.6, er=-.6, breakout=-1)]
        proposal = [1, -1, -1, -1]
        signal, audit = a.replay(features, "ST2", "A10", proposal)
        self.assertEqual(signal, [1, 1, 1, -1])
        self.assertEqual(a.replay(features[:3], "ST2", "A10", proposal[:3])[0], signal[:3])
        self.assertEqual(audit[-1]["required"], 1)

    def test_mix_keeps_sma_switch_and_hysteresis(self):
        features = [sample(0, .4, sma=1), sample(1, .4, sma=-1), sample(2, -.5, sma=-1)]
        signal, audit = a.replay(features, "Mix", "A10")
        self.assertEqual(signal, [1, -1, -1])
        self.assertEqual(audit[1]["trigger"], "SMA")
        self.assertEqual(audit[2]["requested"], 0)

    def test_fixed_mix_mismatch_fails(self):
        with self.assertRaises(ValueError):
            a.replay([dict(sample(0, .4, sma=1), ref10="-1")], "Mix", "F10")

    def test_wick_and_dual_hit(self):
        self.assertEqual(sma.band_hit(0, -1.5, 1.25), -1)
        self.assertEqual(sma.band_hit(1.5, -2, 1.25), 1)
        self.assertEqual(sma.band_hit(1.25, -1.25, 1.25), 0)

    def test_sma_requires_consecutive_breaches(self):
        values = [2, -2, 0, -2, -2, -2]
        history = [dict(sample(i, delta=v), lowInAtr=v, k=1.25, confirm="10")
                   for i, v in enumerate(values)]
        signal, audit = sma.simulate(history, "Original", "F3")
        self.assertEqual(signal, [1, 1, 1, 1, 1, -1])
        self.assertEqual(audit[-1]["cause"], "cross")
        self.assertEqual(audit[-1]["streak"], 3)

    def test_regression_return_to_sma_is_not_a_breakout(self):
        history = [dict(sample(i, score=.5 if i < 10 else 0., delta=-2),
                        lowInAtr=-2, k=1.25, confirm="10", SMA=-1) for i in range(20)]
        _, audit = sma.simulate(history, "Original", "F1")
        self.assertEqual(audit[9]["cause"], "regression")
        self.assertEqual(audit[19]["cause"], "fallback")


if __name__ == "__main__":
    unittest.main()
