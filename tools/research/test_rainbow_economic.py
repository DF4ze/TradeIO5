"""Contrôles du classement et de la comptabilité des relectures économiques."""
import unittest

from tools.research import rainbow_economic as eco


class EconomicsTest(unittest.TestCase):
    def test_dd_includes_prior_peak(self):
        self.assertAlmostEqual(eco.dd([100, 120, 90, 110]), 25)
        self.assertEqual(eco.dd([100, 100, 130]), 0)

    def test_incomplete_windows_excluded(self):
        meta = dict(venue="test", assets="ETH", start="2024-01-01", cash=1000, method="Mix")
        sample = dict(meta, delta30=-2, delta60="", delta90="", ddSaved30=.3, recovered90="", availableDays=50)
        other = dict(sample, delta30=4, ddSaved30=2)
        r, = eco.enrich([meta], [sample, other])
        self.assertEqual((r["n30"], r["costly30"], r["unprotectedLoss30"]), (2,1,1))
        self.assertEqual((r["grossLoss30"], r["grossBenefit30"], r["n60"]), (2,4,0))

    def test_recent_results_and_extra_short_runs_cannot_win(self):
        data=[]
        for a in ("BTC","ETH","PAXG"):
            base=dict(assets=a, start="2021-01-01", method="Mix", shortRuns=2, returnPct=10, maxDD=6, grossLoss60=20)
            data.extend([base,dict(base,method="Fast",shortRuns=3,grossLoss60=1),
                         dict(base,method="Later",start="2024-01-01",grossLoss60=0),
                         dict(base,method="Good",grossLoss60=10)])
        self.assertEqual(set(eco.pick(data).values()),{"Good"})


if __name__=="__main__":
    unittest.main()
