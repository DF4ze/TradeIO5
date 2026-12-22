"""Cas limites du benchmark SMA distinctes et mèches."""
import unittest

from tools.research import trend_dual_sma as d


def bars():
    return [dict(date=d.t.DAYS[i], means={30: 99, 50: 101}, regression=0,
                 high=high, low=low, close=close, atr=1)
            for i, (high, low, close) in enumerate([(104, 100, 103), (102, 97, 100),
                                                   (101, 96, 96), (103, 99, 100)])]


class DualSmaTest(unittest.TestCase):
    def test_wicks_are_independent(self):
        for mode, expected in [("CC", [1, 1, -1, -1]), ("CL", [1, -1, -1, -1]),
                               ("HC", [1, 1, -1, 1]), ("HL", [1, -1, -1, 1])]:
            self.assertEqual(d.replay(bars(), d.Config(50, 30, mode, 1.25, "F1"))[0], expected)

    def test_strict_thresholds_and_confirmation(self):
        data = bars()
        data[1]["low"] = 97.75
        self.assertEqual(d.replay(data, d.Config(50, 30, "CL", 1.25, "F1"))[0][1], 1)
        self.assertEqual(d.replay(data, d.Config(50, 30, "CL", 1.25, "F2"))[0], [1] * 4)

    def test_crossed_bands(self):
        self.assertEqual(d.decide(100, 99, 101, True, True), 1)
        self.assertEqual(d.decide(99.5, 99, 101, True, True), -1)
        self.assertEqual(d.decide(100, 99, 101, True, True, hold=True), 0)

    def test_regression_has_priority(self):
        data = bars()
        data[1]["regression"] = 1
        self.assertEqual(d.replay(data, d.Config(50, 30, "CL", 1.25, "F1"))[0], [1, 1, -1, -1])


if __name__ == "__main__":
    unittest.main()
