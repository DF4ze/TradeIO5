"""L'état fragile prévient sans changer le sens et sans utiliser le futur."""
import unittest

from tools.research import trend_fragility as f


def sample(values):
    return [dict(mix=d, changed=not i or d != values[i-1][0], adverse=bad, score=score)
            for i, (d, bad, score) in enumerate(values)]


B = (1, False, .1)
W = (1, True, .8)
F = (1, True, .62)
D = (-1, False, .2)
CFG = f.Config(50, 30, .75, 2)


class FragilityTest(unittest.TestCase):
    def test_persistence_hysteresis_and_recovery(self):
        data = sample([B, W, B, W, W, F, B, F, B, B, W, W, D])
        states, eps = f.replay(data, CFG)
        self.assertEqual([(e["i"], e["stop"], e["reason"]) for e in eps],
                         [(4, 9, "recovery"), (11, 12, "switch")])
        self.assertEqual(states[4:9], ["Bull_fragile"] * 5)
        self.assertEqual(states[9:], ["Bull", "Bull", "Bull_fragile", "Bear"])
        for n in range(1, len(data)):
            self.assertEqual(f.replay(data[:n], CFG)[0], states[:n])

    def test_switch_day_is_not_a_warning(self):
        data = sample([B, W, (-1, True, .9), (-1, True, .9), (-1, True, .9)])
        states, eps = f.replay(data, CFG)
        self.assertEqual(states, ["Bull", "Bull", "Bear", "Bear", "Bear_fragile"])
        self.assertEqual(eps[0]["target"], 1)

    def test_switch_must_last_seven_days_and_fit_cutoff(self):
        ep = dict(i=1, stop=4, target=-1, reason="switch")
        mix = [1] * 4 + [-1] * 7
        self.assertEqual(f.outcome(ep, mix, 3, 11), "confirmed")
        self.assertEqual(f.outcome(ep, mix, 2, 11), "timeout")
        self.assertEqual(f.outcome(ep, mix, 3, 10), "censored")
        mix[-1] = 1
        self.assertEqual(f.outcome(ep, mix, 3, 11), "short")

    def test_recovery_before_durable_switch(self):
        ep = dict(i=1, stop=3, target=-1, reason="recovery")
        result = f.describe(ep, [1] * 4 + [-1] * 7, 30, 11)
        self.assertEqual((result["status"], result["relaxed"], result["lead"]), ("recovery", 1, ""))

    def test_unresolved_horizon(self):
        ep = dict(i=1, stop=None, target=-1, reason="open")
        self.assertEqual(f.outcome(ep, [1] * 10, 9, 10), "censored")
        self.assertEqual(f.outcome(ep, [1] * 10, 8, 10), "timeout")

    def test_remaining_in_both_directions(self):
        for prices in ([98, 100, 105, 120], [102, 100, 95, 80]):
            self.assertEqual(f.remaining(prices, 1, 3, 2), 75)
            self.assertEqual(f.remaining(prices, 1, 3, 0), 100)

    def test_separate_first_warning_from_durable_pair(self):
        days = f.t.DAYS
        event = dict(pivot=days[2], end=days[20], switch=days[10], lag=8,
                     status="on_time", side="Bear", sharePct=44.44)
        alerts = {3: dict(alert=days[3], pivot="", status="recovery", end=days[4], target="Bear"),
                  8: dict(alert=days[8], pivot="", status="confirmed", end=days[10], target="Bear")}
        item, = f.match([event], alerts, list(range(120, 99, -1)))
        self.assertEqual((item["hit"], item["alert"], item["pairedAlert"], item["pairedLead"]),
                         (1, days[3], days[8], 2))
        self.assertEqual(alerts[8]["pivot"], "")

    def test_first_external_level_and_censoring(self):
        prices = [100, 102, 94, 110]
        self.assertEqual(f.price_test(prices, 0, -1, 5, 4), ("expected", 2))
        self.assertEqual(f.price_test(prices, 0, 1, 5, 4), ("opposite", 2))
        self.assertEqual(f.price_test(prices, 0, 1, 5, 2), ("censored", ""))
        self.assertEqual(f.price_test(prices, 0, 1, 5, 2, 1), ("flat", ""))


if __name__ == "__main__":
    unittest.main()
